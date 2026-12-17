#!/usr/bin/env python3
"""
Seed-скрипт для наполнения БД тестовыми данными.

ДЕМО-АККАУНТЫ (пароль у всех: password123):
  - volunteer@example.com  — волонтёр (role=volunteer)
  - organizer@example.com  — организатор (role=organizer), владеет орг. #1 «Зелёный город»
  - admin@example.com      — админ (is_admin=True)
  - owner@example.com      — организатор, владеет орг. #2 «Помощь детям»
  - organizer2@example.com — организатор в орг. #1 (не владелец)
  - volunteer2@example.com — второй волонтёр

Для защиты:
  - Волонтёр:    volunteer@example.com / password123
  - Организатор: organizer@example.com / password123
                 (POST /api/v1/events с org_id=1 пройдёт require_organizer,
                  GET /api/v1/organizations/my вернёт организацию #1)
"""

import asyncio
import os
from datetime import datetime, timedelta, timezone

from sqlalchemy import select, text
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

engine = create_async_engine(DATABASE_URL, echo=False)
session_maker = async_sessionmaker(engine, expire_on_commit=False)

# Таблицы, в которые сид вставляет явные id. После вставки нужно
# подвинуть serial-последовательности, иначе следующий INSERT без id
# упадёт с duplicate key.
_SEED_TABLES_WITH_EXPLICIT_IDS = [
    ("users", "id"),
    ("organizer_applications", "id"),
    ("categories", "id"),
    ("organizations", "id"),
    ("events", "id"),
    ("event_roles", "id"),
    ("chats", "id"),
]


async def reset_sequences(session: AsyncSession) -> None:
    """Синхронизирует serial-последовательности с MAX(id) после явных вставок."""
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


async def seed_all() -> None:
    async with session_maker() as session:
        await seed_users(session)
        await seed_organizer_applications(session)
        await seed_categories(session)
        await seed_organizations(session)
        await seed_organization_organizers(session)
        await seed_events(session)
        await seed_event_roles(session)
        await seed_participations(session)
        await seed_subscriptions(session)
        await seed_chats(session)
        await seed_analytics(session)
        await reset_sequences(session)
        await session.commit()
    print("База данных успешно наполнена тестовыми данными")
    print("=" * 60)
    print("ДЕМО-АККАУНТЫ (пароль: password123)")
    print("  Волонтёр:    volunteer@example.com")
    print("  Организатор: organizer@example.com  (орг. #1 «Зелёный город»)")
    print("  Админ:       admin@example.com")
    print("=" * 60)


# Далее все функции seed_* без изменений
# (копируются из исходного seed_database.py, но используют единую сессию вместо двух отдельных движков)


async def seed_users(session: AsyncSession) -> None:
    password_hash = hash_password("password123")
    specs = [
        (1, "volunteer@example.com", "Иван Волонтёров", UserRoleEnum.VOLUNTEER, False),
        (
            2,
            "organizer@example.com",
            "Ольга Организаторова",
            UserRoleEnum.ORGANIZER,
            False,
        ),
        (3, "admin@example.com", "Админ Модераторов", UserRoleEnum.VOLUNTEER, True),
        (4, "owner@example.com", "Пётр Владелец", UserRoleEnum.ORGANIZER, False),
        (
            5,
            "organizer2@example.com",
            "Сергей Помощников",
            UserRoleEnum.ORGANIZER,
            False,
        ),
        (
            6,
            "volunteer2@example.com",
            "Мария Добровольцева",
            UserRoleEnum.VOLUNTEER,
            False,
        ),
    ]
    for user_id, email, full_name, role, is_admin in specs:
        existing = (
            await session.execute(select(User).where(User.email == email))
        ).scalar_one_or_none()
        if existing:
            existing.role = role
            existing.is_admin = is_admin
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
    session.add_all(
        [
            OrganizerApplication(
                id=1,
                user_id=2,
                status=OrganizerApplicationStatus.APPROVED,
                created_at=now - timedelta(days=2),
                reviewed_by=3,
                reviewed_at=now - timedelta(days=2) + timedelta(hours=1),
            ),
            OrganizerApplication(
                id=2,
                user_id=1,
                status=OrganizerApplicationStatus.REJECTED,
                created_at=now - timedelta(days=1),
                reviewed_by=3,
                reviewed_at=now - timedelta(days=1),
                rejection_reason="Недостаточно информации о деятельности",
            ),
            OrganizerApplication(
                id=3,
                user_id=5,
                status=OrganizerApplicationStatus.APPROVED,
                created_at=now - timedelta(days=3),
                reviewed_by=3,
                reviewed_at=now - timedelta(days=3) + timedelta(hours=2),
            ),
        ]
    )
    await session.flush()


async def seed_categories(session: AsyncSession) -> None:
    session.add_all(
        [
            Category(id=1, name="Экология"),
            Category(id=2, name="Образование"),
            Category(id=3, name="Социальная помощь"),
        ]
    )
    await session.flush()


async def seed_organizations(session: AsyncSession) -> None:
    session.add_all(
        [
            Organization(
                id=1,
                name="Зелёный город",
                description="Экологическая организация",
                is_verified=True,
                rating=4.8,
                category_id=1,
                owner_user_id=2,
                is_active=True,
                created_at=now_utc(),
            ),
            Organization(
                id=2,
                name="Помощь детям",
                description="Социальная помощь",
                is_verified=True,
                rating=4.5,
                category_id=3,
                owner_user_id=4,
                is_active=True,
                created_at=now_utc(),
            ),
        ]
    )
    await session.flush()


async def seed_organization_organizers(session: AsyncSession) -> None:
    session.add_all(
        [
            OrganizationOrganizer(
                organization_id=1,
                user_id=2,
                role_in_org=OrgOrganizerRole.OWNER,
                added_by=2,
                added_at=now_utc() - timedelta(days=5),
                is_active=True,
            ),
            OrganizationOrganizer(
                organization_id=1,
                user_id=5,
                role_in_org=OrgOrganizerRole.ORGANIZER,
                added_by=2,
                added_at=now_utc() - timedelta(days=3),
                is_active=True,
            ),
            OrganizationOrganizer(
                organization_id=2,
                user_id=4,
                role_in_org=OrgOrganizerRole.OWNER,
                added_by=4,
                added_at=now_utc() - timedelta(days=4),
                is_active=True,
            ),
        ]
    )
    await session.flush()


async def seed_events(session: AsyncSession) -> None:
    now = now_utc()
    session.add_all(
        [
            Event(
                id=1,
                org_id=1,
                title="Уборка парка",
                description="Субботник в центральном парке",
                start_date=now + timedelta(days=3),
                end_date=now + timedelta(days=3, hours=4),
                location="Центральный парк",
                max_participants=50,
                qr_secret="qr_secret_1",
                has_custom_roles=True,
                image_url="https://example.com/img/park.jpg",
            ),
            Event(
                id=2,
                org_id=1,
                title="Посадка деревьев",
                description="Высадка саженцев",
                start_date=now + timedelta(days=7),
                end_date=now + timedelta(days=7, hours=3),
                location="Парк Победы",
                max_participants=30,
                qr_secret="qr_secret_2",
                has_custom_roles=False,
            ),
            Event(
                id=3,
                org_id=2,
                title="Помощь в детском доме",
                description="Проведение мастер-классов",
                start_date=now + timedelta(days=5),
                end_date=now + timedelta(days=5, hours=5),
                location="Детский дом №1",
                max_participants=20,
                qr_secret="qr_secret_3",
                has_custom_roles=False,
            ),
            Event(
                id=4,
                org_id=1,
                title="Отменённый субботник (старый)",
                description="Кандидат на автоочистку",
                start_date=now + timedelta(days=2),
                end_date=now + timedelta(days=2, hours=3),
                location="Сквер",
                max_participants=20,
                qr_secret="qr_secret_4",
                status=EventStatus.CANCELLED.value,
                cancelled_at=now - timedelta(days=31),
            ),
            Event(
                id=5,
                org_id=1,
                title="Отменённая лекция (свежая)",
                description="Отменена 2 дня назад",
                start_date=now + timedelta(days=4),
                end_date=now + timedelta(days=4, hours=2),
                location="Библиотека",
                max_participants=40,
                qr_secret="qr_secret_5",
                status=EventStatus.CANCELLED.value,
                cancelled_at=now - timedelta(days=2),
            ),
            Event(
                id=6,
                org_id=2,
                title="Прошедший мастер-класс",
                description="Завершённое мероприятие",
                start_date=now - timedelta(days=10),
                end_date=now - timedelta(days=10) + timedelta(hours=3),
                location="Детский дом №1",
                max_participants=15,
                qr_secret="qr_secret_6",
                status=EventStatus.COMPLETED.value,
            ),
        ]
    )
    await session.flush()


async def seed_event_roles(session: AsyncSession) -> None:
    session.add_all(
        [
            EventRole(
                id=1,
                event_id=1,
                name="Уборка",
                description="Сбор мусора",
                hours_value=4.0,
                max_participants=20,
            ),
            EventRole(
                id=2,
                event_id=1,
                name="Координация",
                description="Управление командами",
                hours_value=6.0,
                max_participants=5,
            ),
            EventRole(
                id=3,
                event_id=1,
                name="Посадка",
                description="Высадка растений",
                hours_value=3.0,
                max_participants=None,
            ),
            EventRole(
                id=4,
                event_id=2,
                name="Участник",
                hours_value=4.0,
                max_participants=None,
            ),
            EventRole(
                id=5,
                event_id=3,
                name="Участник",
                hours_value=4.0,
                max_participants=None,
            ),
        ]
    )
    await session.flush()


async def seed_participations(session: AsyncSession) -> None:
    session.add_all(
        [
            Participation(
                role_id=1,
                event_id=1,
                user_id=1,
                status=ParticipationStatus.CHECKED_IN,
                registered_at=now_utc() - timedelta(days=2),
                checked_in_at=now_utc(),
            ),
            Participation(
                role_id=2,
                event_id=1,
                user_id=6,
                status=ParticipationStatus.REGISTERED,
                registered_at=now_utc() - timedelta(days=1),
            ),
            Participation(
                role_id=4,
                event_id=2,
                user_id=6,
                status=ParticipationStatus.REGISTERED,
                registered_at=now_utc() - timedelta(hours=6),
            ),
            Participation(
                role_id=4,
                event_id=2,
                user_id=1,
                status=ParticipationStatus.REGISTERED,
                registered_at=now_utc() - timedelta(days=1),
            ),
            Participation(
                role_id=5,
                event_id=3,
                user_id=1,
                status=ParticipationStatus.REGISTERED,
                registered_at=now_utc() - timedelta(hours=12),
            ),
        ]
    )
    await session.flush()


async def seed_subscriptions(session: AsyncSession) -> None:
    session.add_all(
        [
            Subscription(
                user_id=1,
                org_id=1,
                role="volunteer",
                active=True,
                created_at=now_utc() - timedelta(days=30),
            ),
            Subscription(
                user_id=1,
                org_id=2,
                role="volunteer",
                active=True,
                created_at=now_utc() - timedelta(days=15),
            ),
            Subscription(
                user_id=6,
                org_id=1,
                role="volunteer",
                active=True,
                created_at=now_utc() - timedelta(days=7),
            ),
        ]
    )
    await session.flush()


async def seed_chats(session: AsyncSession) -> None:
    session.add_all(
        [
            Chat(
                id=1,
                chat_type=ChatTypeEnum.ORGANIZER,
                organization_id=1,
                is_active=True,
                created_at=now_utc(),
            ),
            Chat(
                id=2,
                chat_type=ChatTypeEnum.EVENT,
                title="Чат: Уборка парка",
                event_id=1,
                organization_id=1,
                is_active=True,
                created_at=now_utc(),
            ),
            ChatMember(chat_id=1, user_id=1, role="member", joined_at=now_utc()),
            ChatMember(chat_id=1, user_id=2, role="admin", joined_at=now_utc()),
            ChatMember(chat_id=2, user_id=1, role="member", joined_at=now_utc()),
            ChatMember(chat_id=2, user_id=2, role="organizer", joined_at=now_utc()),
            ChatMember(chat_id=2, user_id=5, role="organizer", joined_at=now_utc()),
            ChatMember(chat_id=2, user_id=6, role="member", joined_at=now_utc()),
            Message(
                chat_id=1,
                sender_id=1,
                content="Привет! Как дела?",
                is_read=True,
                created_at=now_utc() - timedelta(hours=2),
            ),
            Message(
                chat_id=1,
                sender_id=2,
                content="Всё отлично, спасибо!",
                is_read=True,
                created_at=now_utc() - timedelta(hours=1),
            ),
            Message(
                chat_id=2,
                sender_id=2,
                content="Добро пожаловать в чат мероприятия!",
                is_read=False,
                created_at=now_utc() - timedelta(minutes=30),
            ),
        ]
    )
    await session.flush()


async def seed_analytics(session: AsyncSession) -> None:
    session.add_all(
        [
            VolunteerStats(
                user_id=1,
                organization_id=1,
                organization_name_snapshot="Зелёный город",
                role="Уборка",
                hours_worked=12.5,
                events_completed=3,
                last_activity=now_utc(),
            ),
            VolunteerStats(
                user_id=1,
                organization_id=2,
                organization_name_snapshot="Помощь детям",
                role="Помощник",
                hours_worked=8.0,
                events_completed=2,
                last_activity=now_utc() - timedelta(days=5),
            ),
            VolunteerStats(
                user_id=6,
                organization_id=1,
                organization_name_snapshot="Зелёный город",
                role="Координация",
                hours_worked=6.0,
                events_completed=1,
                last_activity=now_utc() - timedelta(days=1),
            ),
        ]
    )
    base = now_utc().replace(day=1, hour=0, minute=0, second=0, microsecond=0)
    for i in range(6):
        month_date = base - timedelta(days=30 * i)
        hours = 8.0 * (6 - i)
        session.add(
            MonthlyStats(
                user_id=1,
                year=month_date.year,
                month=month_date.month,
                hours_worked=hours,
                events_completed=int(hours / 4),
            )
        )
    session.add_all(
        [
            PreferredRole(user_id=1, role="Уборка", score=15.0, events_count=4),
            PreferredRole(user_id=1, role="Координатор", score=8.5, events_count=2),
            PreferredRole(user_id=6, role="Координация", score=6.0, events_count=1),
        ]
    )
    await session.flush()


if __name__ == "__main__":
    asyncio.run(seed_all())
