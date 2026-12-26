package com.sampathmeruva.expensetracker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.backup.PasswordLock
import java.time.LocalDate

@Composable
fun BackupSettings(model: ExpenseViewModel) {
    val auto by model.autoBackup.collectAsStateWithLifecycle()
    val working by model.working.collectAsStateWithLifecycle()
    var askPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }

    val save = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) model.export(uri, password)
        password = ""
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
        // MainActivity asks for the password, because the app may lock in between.
        if (uri != null) model.importing.value = uri
    }

    Text(
        "Backup of monthly totals",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(16.dp, 8.dp),
    )
    ListItem(
        headlineContent = { Text("Automatic Google backup") },
        supportingContent = {
            Text("Finished months only: month, category and amount. Never expenses, merchants or SMS. Android picks the time, and skips it if it can't be encrypted.")
        },
        trailingContent = {
            Switch(checked = auto == true, enabled = auto != null, onCheckedChange = model::setAutoBackup)
        },
    )
    ListItem(
        headlineContent = { Text("Changing phones") },
        supportingContent = {
            Column {
                Text(if (working) "Working…" else "Export a password-locked file of the same totals, then import it on the new phone.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !working, onClick = { askPassword = true }) { Text("Export") }
                    TextButton(enabled = !working, onClick = { open.launch(arrayOf("*/*")) }) { Text("Import") }
                }
            }
        },
    )

    if (askPassword) {
        PasswordDialog(
            title = "Choose a password",
            text = "You'll need it on the new phone. It can't be recovered if you forget it.",
            confirm = true,
            onDone = {
                password = it
                askPassword = false
                save.launch("expense-totals-${LocalDate.now()}.expenses")
            },
            onClose = { askPassword = false },
        )
    }
}

/** Shown over any screen once a file has been picked for import. */
@Composable
fun ImportPasswordDialog(model: ExpenseViewModel) {
    val file = model.importing.collectAsStateWithLifecycle().value ?: return
    PasswordDialog(
        title = "Import totals",
        text = "Enter the password you chose when you exported this file.",
        confirm = false,
        onDone = {
            model.importing.value = null
            model.import(file, it)
        },
        onClose = { model.importing.value = null },
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    text: String,
    confirm: Boolean,
    onDone: (String) -> Unit,
    onClose: () -> Unit,
) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val short = first.length < PasswordLock.MIN_PASSWORD
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                PasswordField("Password", first, { first = it }, if (confirm) "At least ${PasswordLock.MIN_PASSWORD} characters" else null)
                if (confirm) {
                    PasswordField("Same password again", second, { second = it }, if (second.isNotEmpty() && first != second) "Doesn't match" else null)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = if (confirm) !short && first == second else first.isNotEmpty(),
                onClick = { onDone(first) },
            ) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, hint: String?) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    singleLine = true,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    supportingText = hint?.let { { Text(it) } },
)
