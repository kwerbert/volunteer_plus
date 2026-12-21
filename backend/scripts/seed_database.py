#!/usr/bin/env python3
"""
Seed-скрипт для наполнения БД тестовыми данными.

Особенности:
- Идемпотентность: повторный запуск обновляет существующие записи (upsert),
  а не падает на duplicate key. Даты мероприятий пересчитываются от ТЕКУЩЕГО
  момента, поэтому лента и фильтры («сегодня», «завтра», «выходные», «7 дней»)
  всегда получают непустую выдачу, а «прошедшие» события остаются прошедшими.
  ВАЖНО: якоря «сегодня/завтра/суббота» фиксируются в момент запуска —
  перезапускайте сид, если меняли дату или хотите освежить ленту.
- Геоданные: событиям проставляются координаты (если в таблице есть колонки),
  а волонтёру сохраняется геолокация через PATCH /users/{id}/location —
  без этого фильтр радиуса на сервере не может ничего отсечь.
- Сообщения и заявки для демо-чатов пересоздаются при каждом запуске.
- Контент сфокусирован на двух демо-ролях:
  volunteer@example.com и organizer@example.com (орг. #1 «Зелёный город»).

ДЕМО-АККАУНТЫ (пароль у всех: password123):
- volunteer@example.com  — волонтёр (role=volunteer)
- organizer@example.com  — организатор (role=organizer), владеет орг. #1 «Зелёный город»
- admin@example.com      — админ (is_admin=True)
- owner@example.com      — организатор, владеет орг. #2 «Помощь детям»
- organizer2@example.com — организатор в орг. #1 (не владелец)
- volunteer2@example.com — второй волонтёр
"""
import asyncio
import json
import os
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone

from sqlalchemy import delete, select, text
from sqlalchemy.ext.asyncio import (
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)

from app.services.analytics_service.db.models import (
    MonthlyStats,
    PreferredRole,
    VolunteerStats,
)
from app.services.chat_service.db.models import Chat, ChatMember, ChatTypeEnum, Message
from app.services.event_service.db.models import (
    Event,
    EventRole,
    EventStatus,
    Participation,
    ParticipationStatus,
)
from app.services.organization_service.db.models import (
    Category,
    Organization,
    OrganizationOrganizer,
    OrgOrganizerRole,
)
from app.services.subscription_service.db.models import Subscription
from app.services.user_service.core.security import hash_password
from app.services.user_service.db.models import (
    OrganizerApplication,
    OrganizerApplicationStatus,
    User,
    UserRoleEnum,
    UserSettings,
)

DATABASE_URL = os.getenv(
    "DATABASE_URL",
    "postgresql+asyncpg://volunteer:volunteer_secret_change_me@localhost:5432/volunteer_plus",
)
API_BASE_URL = os.getenv("SEED_API_BASE_URL", "http://localhost/").rstrip("/")

engine = create_async_engine(DATABASE_URL, echo=False)
session_maker = async_sessionmaker(engine, expire_on_commit=False)

DEMO_PASSWORD = "password123"
DEMO_EMAILS = {"volunteer@example.com", "organizer@example.com"}

_SEED_TABLES_WITH_EXPLICIT_IDS = [
    ("users", "id"),
    ("organizer_applications", "id"),
    ("categories", "id"),
    ("organizations", "id"),
    ("events", "id"),
    ("event_roles", "id"),
    ("chats", "id"),
]

# Разброс ~0.5…20 км от центра, чтобы ползунок радиуса реально менял выдачу.
VOLUNTEER_LOCATION = (55.7558, 37.6173)
EVENT_COORDS = {
    1: (55.7900, 37.6800),
    2: (55.7360, 37.5180),
    3: (55.6800, 37.5500),
    4: (55.7700, 37.6500),
    5: (55.7600, 37.6300),
    6: (55.6800, 37.5500),
    7: (55.7600, 37.6300),
    8: (55.7420, 37.6560),
    9: (55.8000, 37.7500),
    10: (55.8450, 37.6380),
    11: (55.7000, 37.5500),
    12: (55.6800, 37.5500),
    13: (55.6600, 37.5000),
    14: (55.7570, 37.6200),
    15: (55.8800, 37.7200),
    16: (55.9200, 37.8000),
}


async def reset_sequences(session: AsyncSession) -> None:
    for table, col in _SEED_TABLES_WITH_EXPLICIT_IDS:
        max_id = await session.scalar(text(f"SELECT MAX({col}) FROM {table}"))
        if max_id is not None:
            await session.execute(
                text(
                    f"SELECT setval(pg_get_serial_sequence('{table}', '{col}'), "
                    f":max_id, true)"
                ),
                {"max_id": max_id},
            )


def now_utc() -> datetime:
    return datetime.now(timezone.utc)


def at(days: int, hour: int, minute: int = 0) -> datetime:
    return (now_utc() + timedelta(days=days)).replace(
        hour=hour, minute=minute, second=0, microsecond=0
    )


def today_evening() -> datetime:
    now = now_utc()
    evening = now.replace(hour=18, minute=0, second=0, microsecond=0)
    return max(evening, now + timedelta(hours=2))


def next_saturday() -> datetime:
    now = now_utc()
    days = (5 - now.weekday()) % 7
    candidate = (now + timedelta(days=days)).replace(
        hour=10, minute=0, second=0, microsecond=0
    )
    if candidate <= now:
        candidate += timedelta(days=7)
    return candidate


async def upsert(session: AsyncSession, model, lookup: dict, defaults=None):
    obj = (
        await session.execute(select(model).filter_by(**lookup))
    ).scalar_one_or_none()
    if obj is None:
        obj = model(**lookup, **(defaults or {}))
        session.add(obj)
    else:
        for key, value in (defaults or {}).items():
            setattr(obj, key, value)
    return obj


def api_request(method: str, path: str, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(
        API_BASE_URL + path, data=data, headers=headers, method=method
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        raw = resp.read()
        return json.loads(raw) if raw else None


def register_volunteer_location() -> None:
    """Геолокация волонтёра через документированный эндпоинт user_service."""
    try:
        tokens = api_request(
            "POST",
            "/api/v1/auth/login",
            {"email": "volunteer@example.com", "password": DEMO_PASSWORD},
        )
        api_request(
            "PATCH",
            f"/api/v1/users/{tokens['user_id']}/location",
            {
                "latitude": VOLUNTEER_LOCATION[0],
                "longitude": VOLUNTEER_LOCATION[1],
                "accuracy": 50,
            },
            token=tokens["access_token"],
        )
        print(f"Геолокация волонтёра сохранена: {VOLUNTEER_LOCATION}")
    except (urllib.error.URLError, urllib.error.HTTPError, KeyError, OSError) as e:
        print(f"[warn] Не удалось сохранить геолокацию волонтёра через API: {e}")
        print("       Радиус-фильтр будет работать только после ручного PATCH location.")


async def seed_all() -> None:
    async with session_maker() as session:
        await seed_users(session)
        await seed_organizer_applications(session)
        await seed_categories(session)
        await seed_organizations(session)
        await seed_organization_organizers(session)
        await seed_events(session)
        await seed_event_roles(session)
        await seed_event_coords(session)
        await seed_participations(session)
        await seed_subscriptions(session)
        await seed_chats(session)
        await seed_analytics(session)
        await reset_sequences(session)
        await session.commit()
    register_volunteer_location()
    print("База данных успешно наполнена тестовыми данными")
    print(f"Даты мероприятий пересчитаны от {now_utc():%Y-%m-%d %H:%M} UTC")
    print("=" * 60)
    print("ДЕМО-АККАУНТЫ (пароль: password123)")
    print("  Волонтёр:    volunteer@example.com")
    print("  Организатор: organizer@example.com  (орг. #1 «Зелёный город»)")
    print("  Админ:       admin@example.com")
    print("=" * 60)


async def seed_users(session: AsyncSession) -> None:
    password_hash = hash_password(DEMO_PASSWORD)
    specs = [
        (1, "volunteer@example.com", "Иван Волонтёров", UserRoleEnum.VOLUNTEER, False),
        (2, "organizer@example.com", "Ольга Организаторова", UserRoleEnum.ORGANIZER, False),
        (3, "admin@example.com", "Админ Модераторов", UserRoleEnum.VOLUNTEER, True),
        (4, "owner@example.com", "Пётр Владелец", UserRoleEnum.ORGANIZER, False),
        (5, "organizer2@example.com", "Сергей Помощников", UserRoleEnum.ORGANIZER, False),
        (6, "volunteer2@example.com", "Мария Добровольцева", UserRoleEnum.VOLUNTEER, False),
    ]
    for user_id, email, full_name, role, is_admin in specs:
        existing = (
            await session.execute(select(User).where(User.email == email))
        ).scalar_one_or_none()
        if existing:
            existing.role = role
            existing.is_admin = is_admin
            if email in DEMO_EMAILS:
                existing.password_hash = password_hash
                existing.full_name = full_name
                existing.is_verified = True
            continue
        session.add(
            User(
                id=user_id,
                email=email,
                password_hash=password_hash,
                full_name=full_name,
                role=role,
                is_admin=is_admin,
                is_active=True,
                is_verified=True,
                created_at=now_utc(),
            )
        )
        session.add(UserSettings(user_id=user_id))
    await session.flush()


async def seed_organizer_applications(session: AsyncSession) -> None:
    now = now_utc()
    rows = [
        dict(
            id=1, user_id=2, status=OrganizerApplicationStatus.APPROVED,
            created_at=now - timedelta(days=2), reviewed_by=3,
            reviewed_at=now - timedelta(days=2) + timedelta(hours=1),
        ),
        dict(
            id=2, user_id=1, status=OrganizerApplicationStatus.REJECTED,
            created_at=now - timedelta(days=1), reviewed_by=3,
            reviewed_at=now - timedelta(days=1),
            rejection_reason="Недостаточно информации о деятельности",
        ),
        dict(
            id=3, user_id=5, status=OrganizerApplicationStatus.APPROVED,
            created_at=now - timedelta(days=3), reviewed_by=3,
            reviewed_at=now - timedelta(days=3) + timedelta(hours=2),
        ),
    ]
    for row in rows:
        await upsert(session, OrganizerApplication, {"id": row.pop("id")}, row)
    await session.flush()


async def seed_categories(session: AsyncSession) -> None:
    for cat_id, name in [
        (1, "Экология"),
        (2, "Образование"),
        (3, "Социальная помощь"),
        (4, "Культура и досуг"),
        (5, "Спорт"),
        (6, "Помощь животным"),
    ]:
        await upsert(session, Category, {"id": cat_id}, {"name": name})
    await session.flush()


async def seed_organizations(session: AsyncSession) -> None:
    orgs = [
        dict(
            id=1, name="Зелёный город",
            description=(
                "Городские экологические проекты: субботники, раздельный сбор отходов, "
                "озеленение дворов и просветительские лекции для жителей."
            ),
            is_verified=True, rating=4.8, category_id=1, owner_user_id=2, is_active=True,
        ),
        dict(
            id=2, name="Помощь детям",
            description=(
                "Поддержка детей и подростков: мастер-классы, наставничество "
                "и адресная помощь семьям в трудной ситуации."
            ),
            is_verified=True, rating=4.5, category_id=3, owner_user_id=4, is_active=True,
        ),
    ]
    for org in orgs:
        await upsert(session, Organization, {"id": org.pop("id")}, org)
    await session.flush()


async def seed_organization_organizers(session: AsyncSession) -> None:
    rows = [
        dict(organization_id=1, user_id=2, role_in_org=OrgOrganizerRole.OWNER,
             added_by=2, added_at=now_utc() - timedelta(days=5), is_active=True),
        dict(organization_id=1, user_id=5, role_in_org=OrgOrganizerRole.ORGANIZER,
             added_by=2, added_at=now_utc() - timedelta(days=3), is_active=True),
        dict(organization_id=2, user_id=4, role_in_org=OrgOrganizerRole.OWNER,
             added_by=4, added_at=now_utc() - timedelta(days=4), is_active=True),
    ]
    for row in rows:
        lookup = {"organization_id": row.pop("organization_id"), "user_id": row.pop("user_id")}
        await upsert(session, OrganizationOrganizer, lookup, row)
    await session.flush()


async def seed_events(session: AsyncSession) -> None:
    now = now_utc()
    evening = today_evening()
    saturday = next_saturday()

    events = [
        dict(
            id=1, org_id=1, title="Уборка парка «Сокольники»",
            description="Субботник в центральном парке: сбор мусора по секторам, "
                        "раздельная сортировка и установка информационных табличек.",
            start_date=at(3, 10), end_date=at(3, 14),
            location="Центральный парк, главный вход",
            max_participants=50, qr_secret="qr_secret_1", has_custom_roles=True,
        ),
        dict(
            id=2, org_id=1, title="Посадка деревьев в Парке Победы",
            description="Высадка саженцев липы и рябины совместно с городским лесничеством. "
                        "Инвентарь и саженцы выдаём на месте.",
            start_date=at(7, 11), end_date=at(7, 14),
            location="Парк Победы, аллея у ротонды",
            max_participants=30, qr_secret="qr_secret_2", has_custom_roles=False,
        ),
        dict(
            id=7, org_id=1, title="Эко-лекция: осознанное потребление",
            description="Открытая лекция о том, как сократить бытовой мусор: "
                        "разбор реальных кейсов и ответы на вопросы жителей.",
            start_date=at(10, 18, 30), end_date=at(10, 20, 30),
            location="Библиотека №12, лекционный зал",
            max_participants=40, qr_secret="qr_secret_7", has_custom_roles=False,
        ),
        dict(
            id=8, org_id=1, title="Субботник на набережной",
            description="Уборка набережной после паводка: две бригады на уборку "
                        "и одна на сортировку собранного вторсырья.",
            start_date=at(14, 10), end_date=at(14, 15),
            location="Набережная, причал №2",
            max_participants=40, qr_secret="qr_secret_8", has_custom_roles=True,
        ),
        dict(
            id=9, org_id=1, title="Мастер-класс по компостированию",
            description="Практическое занятие для волонтёров: как организовать "
                        "компостер во дворе и что можно в него отправлять.",
            start_date=at(21, 12), end_date=at(21, 14),
            location="Экоцентр «Зелёный город», двор",
            max_participants=15, qr_secret="qr_secret_9", has_custom_roles=False,
        ),
        dict(
            id=14, org_id=1, title="Вечерний сбор макулатуры",
            description="Приём макулатуры у экоцентра: взвешивание, прессование "
                        "и оформление актов для управляющих компаний.",
            start_date=evening, end_date=evening + timedelta(hours=2),
            location="Экоцентр «Зелёный город»",
            max_participants=10, qr_secret="qr_secret_14", has_custom_roles=False,
        ),
        dict(
            id=15, org_id=1, title="Сортировка вторсырья на станции",
            description="Работа на сортировочной станции: разделение фракций "
                        "и подготовка партий к отправке переработчикам.",
            start_date=at(1, 10), end_date=at(1, 13),
            location="Сортировочная станция, корпус Б",
            max_participants=12, qr_secret="qr_secret_15", has_custom_roles=False,
        ),
        dict(
            id=16, org_id=1, title="Субботник в парке «Зелёный город»",
            description="Плановая уборка парка: дорожки, газоны и берег пруда. "
                        "После уборки — чай и подведение итогов недели.",
            start_date=saturday, end_date=saturday + timedelta(hours=4),
            location="Парк «Зелёный город», центральная аллея",
            max_participants=35, qr_secret="qr_secret_16", has_custom_roles=False,
        ),
        dict(
            id=4, org_id=1, title="Субботник в сквере у метро",
            description="Отменён из-за работ по благоустройству сквера.",
            start_date=at(2, 10), end_date=at(2, 13),
            location="Сквер у станции метро",
            max_participants=20, qr_secret="qr_secret_4",
            status=EventStatus.CANCELLED.value,
            cancelled_at=now - timedelta(days=31),
        ),
        dict(
            id=5, org_id=1, title="Эко-лекция: раздельный сбор отходов",
            description="Отменена: спикер заболел, переносим на следующую неделю.",
            start_date=at(4, 18), end_date=at(4, 20),
            location="Библиотека №12",
            max_participants=40, qr_secret="qr_secret_5",
            status=EventStatus.CANCELLED.value,
            cancelled_at=now - timedelta(days=2),
        ),
        dict(
            id=10, org_id=1, title="Зимний субботник в Ботаническом саду",
            description="Уборка территории и укрытие розария на зиму.",
            start_date=now - timedelta(days=12),
            end_date=now - timedelta(days=12) + timedelta(hours=4),
            location="Ботанический сад, служебный вход",
            max_participants=25, qr_secret="qr_secret_10",
            status=EventStatus.COMPLETED.value,
        ),
        dict(
            id=11, org_id=1, title="Эко-квест для школьников",
            description="Игровые станции про раздельный сбор и экономию воды "
                        "для учащихся 5–7 классов.",
            start_date=now - timedelta(days=26),
            end_date=now - timedelta(days=26) + timedelta(hours=3),
            location="Школа №48, актовый зал",
            max_participants=20, qr_secret="qr_secret_11",
            status=EventStatus.COMPLETED.value,
        ),
        dict(
            id=3, org_id=2, title="Мастер-классы в детском доме №1",
            description="Проведение творческих мастер-классов: рисование, "
                        "аппликация и настольные игры для воспитанников.",
            start_date=at(5, 15), end_date=at(5, 20),
            location="Детский дом №1, игровой корпус",
            max_participants=20, qr_secret="qr_secret_3", has_custom_roles=False,
        ),
        dict(
            id=12, org_id=2, title="Праздничный мастер-класс в детском доме",
            description="Подготовка праздничного представления и изготовление "
                        "подарков своими руками для младших групп.",
            start_date=at(12, 14), end_date=at(12, 17),
            location="Детский дом №1, актовый зал",
            max_participants=15, qr_secret="qr_secret_12", has_custom_roles=False,
        ),
        dict(
            id=13, org_id=2, title="Репетиторство для подростков",
            description="Индивидуальные занятия по математике и русскому языку "
                        "для воспитанников 8–9 классов перед экзаменами.",
            start_date=at(16, 17), end_date=at(16, 19),
            location="Детский дом №1, учебный класс",
            max_participants=8, qr_secret="qr_secret_13", has_custom_roles=False,
        ),
        dict(
            id=6, org_id=2, title="Осенний мастер-класс по рисованию",
            description="Завершённое занятие по акварели для старшей группы.",
            start_date=now - timedelta(days=10),
            end_date=now - timedelta(days=10) + timedelta(hours=3),
            location="Детский дом №1",
            max_participants=15, qr_secret="qr_secret_6",
            status=EventStatus.COMPLETED.value,
        ),
    ]
    for event in events:
        await upsert(session, Event, {"id": event.pop("id")}, event)
    await session.flush()


async def seed_event_coords(session: AsyncSession) -> None:
    """Координаты событий — только если колонки реально есть в схеме."""
    cols = {
        row[0]
        for row in (
            await session.execute(
                text(
                    "SELECT column_name FROM information_schema.columns "
                    "WHERE table_name = 'events'"
                )
            )
        ).all()
    }
    if not {"location_lat", "location_lon"} <= cols:
        print("[warn] В таблице events нет location_lat/location_lon — радиус-фильтр не заработает.")
        return
    for event_id, (lat, lon) in EVENT_COORDS.items():
        await session.execute(
            text(
                "UPDATE events SET location_lat = :lat, location_lon = :lon "
                "WHERE id = :id"
            ),
            {"lat": lat, "lon": lon, "id": event_id},
        )
    await session.flush()


async def seed_event_roles(session: AsyncSession) -> None:
    roles = [
        dict(id=1, event_id=1, name="Уборка", description="Сбор мусора по секторам",
             hours_value=4.0, max_participants=20),
        dict(id=2, event_id=1, name="Координация", description="Управление бригадами и выдача инвентаря",
             hours_value=6.0, max_participants=5),
        dict(id=3, event_id=1, name="Посадка", description="Высадка растений и полив",
             hours_value=3.0, max_participants=None),
        dict(id=4, event_id=2, name="Участник", hours_value=4.0, max_participants=None),
        dict(id=5, event_id=3, name="Участник", hours_value=4.0, max_participants=None),
        dict(id=6, event_id=7, name="Участник", hours_value=2.0, max_participants=None),
        dict(id=7, event_id=8, name="Уборка", description="Уборка береговой линии",
             hours_value=5.0, max_participants=25),
        dict(id=8, event_id=8, name="Сортировка", description="Разделение собранного вторсырья",
             hours_value=3.0, max_participants=15),
        dict(id=9, event_id=9, name="Участник", hours_value=2.0, max_participants=None),
        dict(id=10, event_id=10, name="Уборка", hours_value=4.0, max_participants=None),
        dict(id=11, event_id=11, name="Наставник", description="Ведущий игровой станции",
             hours_value=3.0, max_participants=None),
        dict(id=12, event_id=12, name="Участник", hours_value=3.0, max_participants=None),
        dict(id=13, event_id=13, name="Наставник", hours_value=2.0, max_participants=None),
        dict(id=14, event_id=4, name="Участник", hours_value=3.0, max_participants=None),
        dict(id=15, event_id=5, name="Участник", hours_value=2.0, max_participants=None),
        dict(id=16, event_id=6, name="Помощник", hours_value=3.0, max_participants=None),
        dict(id=17, event_id=14, name="Участник", hours_value=2.0, max_participants=None),
        dict(id=18, event_id=15, name="Сортировка", hours_value=3.0, max_participants=None),
        dict(id=19, event_id=16, name="Участник", hours_value=4.0, max_participants=None),
    ]
    for role in roles:
        await upsert(session, EventRole, {"id": role.pop("id")}, role)
    await session.flush()


async def seed_participations(session: AsyncSession) -> None:
    now = now_utc()
    rows = [
        dict(event_id=1, user_id=1, role_id=1, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=2), checked_in_at=None),
        dict(event_id=2, user_id=1, role_id=4, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=1), checked_in_at=None),
        dict(event_id=3, user_id=1, role_id=5, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(hours=12), checked_in_at=None),
        dict(event_id=8, user_id=1, role_id=7, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(hours=3), checked_in_at=None),
        dict(event_id=12, user_id=1, role_id=12, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=1), checked_in_at=None),
        dict(event_id=1, user_id=6, role_id=2, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=1), checked_in_at=None),
        dict(event_id=2, user_id=6, role_id=4, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(hours=6), checked_in_at=None),
        dict(event_id=10, user_id=1, role_id=10, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=20), checked_in_at=now - timedelta(days=12)),
        dict(event_id=10, user_id=6, role_id=10, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=20), checked_in_at=now - timedelta(days=12)),
        dict(event_id=11, user_id=1, role_id=11, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=30), checked_in_at=now - timedelta(days=26)),
        dict(event_id=6, user_id=1, role_id=16, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=15), checked_in_at=now - timedelta(days=10)),
        dict(event_id=6, user_id=6, role_id=16, status=ParticipationStatus.REGISTERED,
             registered_at=now - timedelta(days=15), checked_in_at=now - timedelta(days=10)),
    ]
    for row in rows:
        lookup = {"event_id": row.pop("event_id"), "user_id": row.pop("user_id")}
        await upsert(session, Participation, lookup, row)
    await session.flush()


async def seed_subscriptions(session: AsyncSession) -> None:
    rows = [
        dict(user_id=1, org_id=1, role="volunteer", active=True,
             created_at=now_utc() - timedelta(days=30)),
        dict(user_id=1, org_id=2, role="volunteer", active=True,
             created_at=now_utc() - timedelta(days=15)),
        dict(user_id=6, org_id=1, role="volunteer", active=True,
             created_at=now_utc() - timedelta(days=7)),
    ]
    for row in rows:
        lookup = {"user_id": row.pop("user_id"), "org_id": row.pop("org_id")}
        await upsert(session, Subscription, lookup, row)
    await session.flush()


async def seed_chats(session: AsyncSession) -> None:
    now = now_utc()
    chats = [
        dict(id=1, chat_type=ChatTypeEnum.ORGANIZER, organization_id=1,
             is_active=True, created_at=now - timedelta(days=3)),
        dict(id=2, chat_type=ChatTypeEnum.EVENT, title="Чат: Уборка парка «Сокольники»",
             event_id=1, organization_id=1, is_active=True,
             created_at=now - timedelta(days=2)),
        dict(id=3, chat_type=ChatTypeEnum.ORGANIZER, organization_id=2,
             is_active=True, created_at=now - timedelta(days=4)),
        dict(id=4, chat_type=ChatTypeEnum.EVENT, title="Чат: Мастер-классы в детском доме №1",
             event_id=3, organization_id=2, is_active=True,
             created_at=now - timedelta(days=1)),
    ]
    for chat in chats:
        await upsert(session, Chat, {"id": chat.pop("id")}, chat)

    members = [
        (1, 1, "member"), (1, 2, "admin"),
        (2, 1, "member"), (2, 2, "organizer"), (2, 5, "organizer"), (2, 6, "member"),
        (3, 1, "member"), (3, 4, "admin"),
        (4, 1, "member"), (4, 4, "organizer"),
    ]
    for chat_id, user_id, role in members:
        await upsert(
            session, ChatMember,
            {"chat_id": chat_id, "user_id": user_id},
            {"role": role, "joined_at": now - timedelta(days=2)},
        )

    await session.execute(delete(Message).where(Message.chat_id.in_([1, 2, 3, 4])))
    messages = [
        (1, 1, "Добрый день! Подскажите, нужна ли своя форма одежды на субботнике в парке?",
         True, now - timedelta(days=2)),
        (1, 2, "Здравствуйте! Перчатки и мешки выдаём на месте. Достаточно удобной обуви по погоде.",
         True, now - timedelta(days=2) + timedelta(hours=1)),
        (1, 1, "Понял, спасибо. Зарегистрировался на роль «Уборка», буду к началу.",
         True, now - timedelta(days=1)),
        (1, 2, "Отлично. Сбор у главного входа, ориентир — фургон с логотипом. "
               "Распределение по секторам в 09:45.",
         False, now - timedelta(hours=3)),
        (2, 2, "Коллеги, напоминаю: в субботу уборка парка. Инвентарь и вода будут на точке сбора.",
         True, now - timedelta(minutes=30)),
        (2, 5, "Принято. Подготовлю схему секторов и список бригадиров к пятнице.",
         True, now - timedelta(minutes=20)),
        (2, 6, "Буду вовремя. Подскажите, где парковка для волонтёров?",
         True, now - timedelta(minutes=10)),
        (2, 2, "Парковка со стороны северного входа, оставлю пропуск на охране.",
         False, now - timedelta(minutes=5)),
        (3, 1, "Здравствуйте! Хочу записаться на мастер-классы в детском доме. "
               "Есть ли возрастные ограничения для волонтёров?",
         True, now - timedelta(days=4)),
        (3, 4, "Добрый день! Берём волонтёров от 16 лет, для занятий с детьми "
               "достаточно документа на входе.",
         True, now - timedelta(days=4) + timedelta(hours=2)),
        (3, 1, "Спасибо, заявку отправил. Могу подготовить материалы для рисования.",
         True, now - timedelta(days=3)),
        (3, 4, "Отлично, передам координатору. Список детей и расписание пришлю накануне.",
         False, now - timedelta(days=2)),
        (4, 4, "Напоминаю про занятие в четверг. Сбор в холле первого этажа "
               "за 15 минут до начала.",
         True, now - timedelta(days=1)),
        (4, 1, "Принято, буду. Материалы беру на себя.",
         False, now - timedelta(hours=20)),
    ]
    for chat_id, sender_id, content, is_read, created_at in messages:
        session.add(
            Message(
                chat_id=chat_id,
                sender_id=sender_id,
                content=content,
                is_read=is_read,
                created_at=created_at,
            )
        )
    await session.flush()


async def seed_analytics(session: AsyncSession) -> None:
    now = now_utc()
    for model in (VolunteerStats, MonthlyStats, PreferredRole):
        await session.execute(delete(model).where(model.user_id.in_([1, 6])))

    session.add_all(
        [
            VolunteerStats(
                user_id=1, organization_id=1,
                organization_name_snapshot="Зелёный город",
                role="Уборка", hours_worked=7.0, events_completed=2,
                last_activity=now - timedelta(days=12),
            ),
            VolunteerStats(
                user_id=1, organization_id=2,
                organization_name_snapshot="Помощь детям",
                role="Помощник", hours_worked=3.0, events_completed=1,
                last_activity=now - timedelta(days=10),
            ),
            VolunteerStats(
                user_id=6, organization_id=1,
                organization_name_snapshot="Зелёный город",
                role="Уборка", hours_worked=4.0, events_completed=1,
                last_activity=now - timedelta(days=12),
            ),
        ]
    )

    base = now.replace(day=1, hour=0, minute=0, second=0, microsecond=0)
    monthly_hours = [3.0, 4.0, 3.0, 0.0, 0.0, 0.0]
    for i, hours in enumerate(monthly_hours):
        month = base.month - i
        year = base.year
        while month <= 0:
            month += 12
            year -= 1
        session.add(
            MonthlyStats(
                user_id=1, year=year, month=month,
                hours_worked=hours,
                events_completed=int(hours // 3),
            )
        )

    session.add_all(
        [
            PreferredRole(user_id=1, role="Уборка", score=12.0, events_count=3),
            PreferredRole(user_id=1, role="Наставник", score=6.0, events_count=2),
            PreferredRole(user_id=6, role="Уборка", score=4.0, events_count=1),
        ]
    )
    await session.flush()


if __name__ == "__main__":
    asyncio.run(seed_all())