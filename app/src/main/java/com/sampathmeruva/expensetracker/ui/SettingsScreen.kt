package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.Category

@Composable
fun SettingsScreen(model: ExpenseViewModel, onAddShortcut: () -> Unit, onClose: () -> Unit) {
    val categories = model.categories.collectAsStateWithLifecycle().value.orEmpty()
    var editing by remember { mutableStateOf<Category?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onClose) { Text("Back") }
        }
        LazyColumn(Modifier.testTag("settings")) {
            item {
                // Always here, because some launchers misreport whether the icon is still placed.
                ListItem(
                    headlineContent = { Text("Home screen icon") },
                    supportingContent = { Text("Removed it by accident? Add it again.") },
                    trailingContent = { TextButton(onClick = onAddShortcut) { Text("Add icon") } },
                )
                BackupSettings(model)
                Row(
                    Modifier.fillMaxWidth().padding(16.dp, 8.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    Text("Categories", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { editing = Category(name = "", icon = "🏷️") }) { Text("New") }
                }
                Text(
                    "Tap to rename. Switch off the ones you don't use; old expenses keep them.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            items(categories, key = { it.id }) { category ->
                ListItem(
                    leadingContent = { Text(category.icon, style = MaterialTheme.typography.titleLarge) },
                    headlineContent = { Text(category.name) },
                    trailingContent = {
                        Switch(
                            checked = !category.hidden,
                            // The last visible category stays on, or nothing could be saved.
                            enabled = category.hidden || categories.count { !it.hidden } > 1,
                            onCheckedChange = { model.save(category.copy(hidden = !it)) },
                        )
                    },
                    modifier = Modifier.clickable { editing = category },
                )
            }
        }
    }

    editing?.let { category ->
        CategoryDialog(
            category = category,
            taken = categories.filter { it.id != category.id }.map { it.name.lowercase() }.toSet(),
            onSave = { model.save(it); editing = null },
            onClose = { editing = null },
        )
    }
}

@Composable
private fun CategoryDialog(
    category: Category,
    taken: Set<String>,
    onSave: (Category) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf(category.name) }
    var icon by remember { mutableStateOf(category.icon) }
    val clean = name.trim()
    val duplicate = clean.lowercase() in taken

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (category.id == 0L) "New category" else "Edit category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = duplicate,
                    supportingText = if (duplicate) ({ Text("You already have this one") }) else null,
                )
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it },
                    label = { Text("Emoji") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = clean.isNotEmpty() && !duplicate && icon.isNotBlank() && icon.length <= 12,
                onClick = { onSave(category.copy(name = clean, icon = icon.trim())) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
