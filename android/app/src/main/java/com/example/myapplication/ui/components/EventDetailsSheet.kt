package com.example.myapplication.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.EventRole
import com.example.myapplication.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailsSheet(
    event: EventItem,
    onDismiss: () -> Unit,
    onWriteClick: (Long, String) -> Unit,
    roles: List<EventRole> = emptyList(),
    onActionClick: (Long?) -> Unit = {},
    onCancelClick: () -> Unit = {},
    showActionButtons: Boolean = true
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedRoleId by remember(event.id, roles) {
        mutableStateOf(roles.firstOrNull()?.id)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = event.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "📅 ${DateUtils.pretty(event.startTime)}",
                fontSize = 16.sp,
                color = Color(0xFF6200EE),
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(24.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = event.organization.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "${event.organization.rating}", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                    OutlinedButton(onClick = {
                        // фид: organization.id; деталь events: org_id
                        onWriteClick(event.orgId ?: event.organization.id, event.organization.name)
                    }) {
                        Text("Написать")
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = "Описание", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = event.descriptionPreview ?: "Подробное описание появится позже.",
                fontSize = 15.sp,
                color = Color.DarkGray,
                lineHeight = 22.sp
            )
            if (roles.size > 1) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(text = "Выберите роль", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    roles.forEach { role ->
                        val isSelected = selectedRoleId == role.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedRoleId = role.id },
                            label = { Text("${role.name} • ${role.hoursValue}ч") }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
            if (showActionButtons) {
                if (event.isApplied) {
                    Text(
                        text = "🟡 Ваша заявка рассматривается организатором",
                        color = Color(0xFFFFA000),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Button(
                        onClick = {
                            onCancelClick()
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Отказаться от участия", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            onActionClick(if (roles.size > 1) selectedRoleId else roles.firstOrNull()?.id)
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                    ) {
                        Text("Подать заявку", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}