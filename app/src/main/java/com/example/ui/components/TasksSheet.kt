package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.AutomationEntity
import com.example.data.models.AutomationFrequency

/**
 * Clean slide-up Tasks sheet opened from the top-right Tasks icon.
 * Users can toggle, run, remove, or edit basic task settings — or tap "Edit with AI"
 * to reshape complex task logic using natural voice or text commands.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TasksSheet(
    tasks: List<AutomationEntity>,
    onToggle: (AutomationEntity, Boolean) -> Unit,
    onSave: (AutomationEntity) -> Unit,
    onRunNow: (AutomationEntity) -> Unit,
    onDelete: (AutomationEntity) -> Unit,
    onAskAiToEdit: (AutomationEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var editingTask by remember { mutableStateOf<AutomationEntity?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        AnimatedContent(
            targetState = editingTask,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
            label = "tasksSheetTransition"
        ) { currentEdit ->
        if (currentEdit == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tasks",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${tasks.count { it.enabled }} active",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            editingTask = AutomationEntity(
                                id = java.util.UUID.randomUUID().toString(),
                                name = "",
                                prompt = "",
                                providerId = "",
                                frequency = AutomationFrequency.DAILY.name,
                                enabled = true,
                                requireWifi = false,
                                requireBatteryNotLow = true
                            )
                        },
                        modifier = Modifier.testTag("sheet_add_task_button")
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "New task",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (tasks.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No scheduled tasks yet.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Just ask Airdeck — for example, \"Set a daily task to give me a 3-point morning plan.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                    ) {
                        items(tasks, key = { it.id }) { task ->
                            val freq = AutomationFrequency.entries.find { it.name == task.frequency }
                                ?: AutomationFrequency.DAILY
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingTask = task }
                                    .testTag("task_row_${task.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(freq.displayName)
                                                if (task.requireWifi) append(" · Wi-Fi")
                                                task.lastRunStatus?.let { append(" · $it") }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRunNow(task) },
                                        modifier = Modifier.testTag("run_task_${task.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = "Run now",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = task.enabled,
                                        onCheckedChange = { onToggle(task, it) }
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    Text(
                        text = "Tap any task to adjust basics, delete it, or ask AI to make bigger changes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        } else {
            // Basic task settings editor
            var name by remember(currentEdit.id) { mutableStateOf(currentEdit.name) }
            var prompt by remember(currentEdit.id) { mutableStateOf(currentEdit.prompt) }
            var frequency by remember(currentEdit.id) {
                mutableStateOf(
                    AutomationFrequency.entries.find { it.name == currentEdit.frequency }
                        ?: AutomationFrequency.DAILY
                )
            }
            var requireWifi by remember(currentEdit.id) { mutableStateOf(currentEdit.requireWifi) }
            var requireBatteryNotLow by remember(currentEdit.id) { mutableStateOf(currentEdit.requireBatteryNotLow) }
            var requireCharging by remember(currentEdit.id) { mutableStateOf(currentEdit.requireCharging) }
            val isNewTask = tasks.none { it.id == currentEdit.id }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isNewTask) "New task" else "Edit task",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isNewTask) {
                        IconButton(
                            onClick = {
                                onDelete(currentEdit)
                                editingTask = null
                            },
                            modifier = Modifier.testTag("delete_task_button")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete task",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Task name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("What should Airdeck do?") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutomationFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.displayName) }
                        )
                    }
                }

                SimpleSwitchRow("Wi-Fi only", requireWifi) { requireWifi = it }
                SimpleSwitchRow("Wait when battery is low", requireBatteryNotLow) { requireBatteryNotLow = it }
                SimpleSwitchRow("Only while charging", requireCharging) { requireCharging = it }

                OutlinedButton(
                    onClick = {
                        editingTask = null
                        onDismiss()
                        onAskAiToEdit(currentEdit)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_ai_edit_task_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Ask AI to change this task")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { editingTask = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = {
                            onSave(
                                currentEdit.copy(
                                    name = name.trim().ifBlank { prompt.trim().take(32).ifBlank { "Task" } },
                                    prompt = prompt.trim().ifBlank { name.trim() },
                                    frequency = frequency.name,
                                    requireWifi = requireWifi,
                                    requireBatteryNotLow = requireBatteryNotLow,
                                    requireCharging = requireCharging
                                )
                            )
                            editingTask = null
                        },
                        enabled = prompt.isNotBlank() || name.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SimpleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
