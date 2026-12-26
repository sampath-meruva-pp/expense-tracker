package com.sampathmeruva.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sampathmeruva.expensetracker.util.Money
import com.sampathmeruva.expensetracker.util.MonthTotal
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private const val MONTHS_SHOWN = 6
private val SHORT = DateTimeFormatter.ofPattern("MMM")

@Composable
fun ChartsScreen(model: ExpenseViewModel, onClose: () -> Unit) {
    val month by model.month.collectAsStateWithLifecycle()
    val totals by model.totals.collectAsStateWithLifecycle()
    var category by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text("Charts", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onClose) { Text("Back") }
        }
        val all = totals ?: return@Column
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 24.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            val shown = all.filter { category == null || it.category == category }
            Headline(month, shown)
            category?.let {
                InputChip(selected = true, onClick = { category = null }, label = { Text("$it only  ✕") })
            }
            MonthColumns(month, shown, onSelect = { model.month.value = it })
            HorizontalDivider()
            Text("By category", style = MaterialTheme.typography.titleMedium)
            CategoryBars(all.filter { it.month == month }, category) { category = if (category == it) null else it }
        }
    }
}

@Composable
private fun Headline(month: YearMonth, totals: List<MonthTotal>) {
    fun spent(of: YearMonth) = totals.filter { it.month == of }.sumOf { it.amountPaise }
    val now = spent(month)
    val previous = month.minusMonths(1)
    val before = spent(previous)
    val previousName = previous.format(DateTimeFormatter.ofPattern("MMMM"))
    Column {
        Text(month.format(MONTH), style = MaterialTheme.typography.titleMedium)
        Text(Money.format(now), style = MaterialTheme.typography.displaySmall)
        Text(
            when {
                before == 0L -> "Nothing recorded in $previousName to compare with"
                // A month in progress can't be fairly compared with a whole one.
                month == YearMonth.now() -> "So far this month. All of $previousName was ${Money.format(before)}."
                now == before -> "Same as $previousName"
                now > before -> "${Money.format(now - before)} more than $previousName"
                else -> "${Money.format(before - now)} less than $previousName"
            },
        )
    }
}

/** Six months side by side. Tapping one selects it and shows its amount. */
@Composable
private fun MonthColumns(selected: YearMonth, totals: List<MonthTotal>, onSelect: (YearMonth) -> Unit) {
    val byMonth = totals.groupBy { it.month }.mapValues { (_, rows) -> rows.sumOf { it.amountPaise } }
    // Go back in whole windows, so the columns don't shift under the finger.
    val age = ChronoUnit.MONTHS.between(selected, YearMonth.now()).coerceAtLeast(0)
    val last = YearMonth.now().minusMonths(age / MONTHS_SHOWN * MONTHS_SHOWN)
    val months = (MONTHS_SHOWN - 1 downTo 0).map { last.minusMonths(it.toLong()) }
    val top = months.maxOf { byMonth[it] ?: 0 }.coerceAtLeast(1)

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            months.forEach { month ->
                val amount = byMonth[month] ?: 0
                val isSelected = month == selected
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onSelect(month) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${month.format(MONTH)}, ${Money.format(amount)}"
                            this.selected = isSelected
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(140.dp), contentAlignment = Alignment.BottomCenter) {
                        if (amount > 0) {
                            Box(
                                Modifier
                                    .width(24.dp)
                                    .fillMaxHeight((amount.toFloat() / top).coerceAtLeast(0.02f))
                                    .background(
                                        barColor(isSelected),
                                        RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                    ),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth()) {
            months.forEach { month ->
                Text(
                    month.format(SHORT),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (month == selected) FontWeight.Bold else null,
                    color = if (month == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable { onSelect(month) }.padding(vertical = 8.dp),
                )
            }
        }
    }
}

/** Largest first. Tapping one filters the month chart to that category. */
@Composable
private fun CategoryBars(rows: List<MonthTotal>, selected: String?, onSelect: (String) -> Unit) {
    if (rows.isEmpty()) {
        Text("No expenses this month")
        return
    }
    val sum = rows.sumOf { it.amountPaise }
    val top = rows.maxOf { it.amountPaise }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.sortedByDescending { it.amountPaise }.forEach { row ->
            Column(Modifier.fillMaxWidth().clickable { onSelect(row.category) }.padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("${row.icon} ${row.category}", Modifier.weight(1f))
                    Text("${Money.format(row.amountPaise)} · ${percent(row.amountPaise, sum)}")
                }
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth((row.amountPaise.toFloat() / top).coerceAtLeast(0.01f))
                        .height(8.dp)
                        .background(
                            barColor(selected == null || selected == row.category),
                            RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                        ),
                )
            }
        }
    }
}

/** One hue: the chosen bars at full strength, the rest as a pale tint. */
@Composable
private fun barColor(strong: Boolean) =
    MaterialTheme.colorScheme.primary.copy(alpha = if (strong) 1f else 0.35f)

private fun percent(part: Long, whole: Long): String {
    val value = Math.round(part * 100.0 / whole)
    return if (value == 0L) "<1%" else "$value%"
}
