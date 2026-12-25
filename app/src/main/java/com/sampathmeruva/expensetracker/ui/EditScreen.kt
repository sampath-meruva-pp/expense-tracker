package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.util.Dates
import com.sampathmeruva.expensetracker.util.Money
import java.time.LocalDate

@Composable
fun EditScreen(model: ExpenseViewModel, original: ExpenseRow?, onClose: () -> Unit) {
    val categories by model.categories.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf(original?.let { Money.toInput(it.amountPaise) }.orEmpty()) }
    var categoryId by rememberSaveable { mutableStateOf(original?.categoryId) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var spentAt by rememberSaveable { mutableLongStateOf(original?.spentAt ?: System.currentTimeMillis()) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val paise = Money.parse(amount)
    val chosen = categoryId

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Text(
                if (original == null) "Add expense" else "Edit expense",
                style = MaterialTheme.typography.headlineSmall,
            )
            AmountField(amount, { amount = it })
            CategoryPicker(categories.orEmpty(), chosen) { categoryId = it }
            original?.source()?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { pickingDate = true }) { Text(Dates.toDate(spentAt).format(DAY)) }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Outside the scrolling part, so Save stays in view above the keyboard.
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.End) {
            if (original != null) TextButton(onClick = { confirmingDelete = true }) { Text("Delete") }
            TextButton(onClick = onClose) { Text("Cancel") }
            Button(
                enabled = paise != null && chosen != null,
                onClick = {
                    if (paise != null && chosen != null) {
                        val expense = Expense(
                            id = original?.id ?: 0,
                            amountPaise = paise,
                            categoryId = chosen,
                            spentAt = spentAt,
                            note = note.trim(),
                            merchant = original?.merchant,
                            bank = original?.bank,
                            last4 = original?.last4,
                        )
                        model.save(expense, onSaved = onClose)
                    }
                },
            ) { Text("Save") }
        }
    }

    if (pickingDate) {
        PastDatePicker(
            initial = Dates.toDate(spentAt),
            onPick = { spentAt = Dates.withDate(spentAt, it) },
            onClose = { pickingDate = false },
        )
    }
    if (confirmingDelete && original != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete this expense?") },
            text = { Text("${Money.format(original.amountPaise)} in ${original.categoryName}. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { model.delete(original.id, onDeleted = onClose) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(initial: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val today = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Dates.toPicker(initial),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = Dates.fromPicker(utcTimeMillis) <= today
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(Dates.fromPicker(it)) }
                    onClose()
                },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    ) { DatePicker(state) }
}
