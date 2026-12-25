package com.sampathmeruva.expensetracker.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sampathmeruva.expensetracker.sms.ExpenseNotifier

/**
 * Opens from the notification and offers every category. It skips the app lock, so it shows
 * only the one expense that the notification already showed.
 */
class CategoriseActivity : ComponentActivity() {
    private var pendingId by mutableLongStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingId = intent.getLongExtra(ExpenseNotifier.EXTRA_PENDING_ID, 0)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                val model = viewModel<ExpenseViewModel>()
                val categories by model.categories.collectAsStateWithLifecycle()
                val pending by model.pending.collectAsStateWithLifecycle()
                val item = pending?.find { it.id == pendingId }
                // Already sorted from the app or another button.
                LaunchedEffect(pending, pendingId) { if (pending != null && item == null) finish() }
                if (item != null) {
                    FloatingBox(::finish) {
                        CategoriseContent(
                            items = listOf(item),
                            categories = categories.orEmpty(),
                            onPick = { model.categorise(listOf(item), it, ::finish) },
                            onDismiss = { model.dismiss(listOf(item), ::finish) },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingId = intent.getLongExtra(ExpenseNotifier.EXTRA_PENDING_ID, 0)
    }
}
