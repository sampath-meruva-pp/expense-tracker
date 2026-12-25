package com.sampathmeruva.expensetracker.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sampathmeruva.expensetracker.data.Expense
import com.sampathmeruva.expensetracker.util.Money

/**
 * The small box behind the home screen icon: amount, category, save. It opens without the
 * app lock so adding stays quick, which is why it must never show saved expenses.
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { QuickAdd(onClose = ::finish) } }
    }
}

@Composable
private fun QuickAdd(onClose: () -> Unit, model: ExpenseViewModel = viewModel()) {
    val context = LocalContext.current
    val categories by model.categories.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var saving by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(error) { if (error != null) saving = false }

    val paise = Money.parse(amount)
    val category = categories?.find { it.id == categoryId }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .safeDrawingPadding()
            .padding(16.dp),
    ) {
        Surface(
            // Takes its own taps, so only a tap outside the box closes it.
            onClick = {},
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 480.dp),
        ) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Text("Add expense", style = MaterialTheme.typography.titleLarge)
                AmountField(amount, { amount = it }, Modifier.focusRequester(focus))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    CategoryPicker(categories.orEmpty(), categoryId) { categoryId = it }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    Button(
                        enabled = paise != null && category != null && !saving,
                        onClick = {
                            if (paise != null && category != null) {
                                saving = true
                                model.clearError()
                                val now = System.currentTimeMillis()
                                model.save(Expense(amountPaise = paise, categoryId = category.id, spentAt = now)) {
                                    val text = "Saved ${Money.format(paise)} in ${category.name}"
                                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                                    onClose()
                                }
                            }
                        },
                    ) { Text("Save") }
                }
            }
        }
    }
}
