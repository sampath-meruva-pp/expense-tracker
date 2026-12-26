package com.sampathmeruva.expensetracker.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sampathmeruva.expensetracker.data.ExpenseRow
import com.sampathmeruva.expensetracker.security.AppLock

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep amounts out of the recent-apps preview.
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(false)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (AppLock.unlocked) AppScreens() else LockScreen(this@MainActivity)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppLock.onLeave()
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity) {
    val hasLock = AppLock.phoneHasLock(activity)
    var message by remember { mutableStateOf<String?>(null) }
    if (hasLock) LaunchedEffect(Unit) { AppLock.prompt(activity) { message = it } }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Expense Tracker", style = MaterialTheme.typography.headlineMedium)
        if (hasLock) {
            message?.let { Text(it, textAlign = TextAlign.Center) }
            Button(onClick = { AppLock.prompt(activity) { message = it } }) { Text("Unlock") }
        } else {
            Text(
                "This phone has no screen lock. Set a PIN or fingerprint to keep your expenses private.",
                textAlign = TextAlign.Center,
            )
            Button(onClick = { activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
                Text("Open security settings")
            }
            TextButton(onClick = { AppLock.continueWithoutLock(activity) }) {
                Text("Continue without a lock")
            }
        }
    }
}

private enum class Screen { Month, Edit, Settings, Review, Charts, Category, Search }

@Composable
private fun AppScreens(model: ExpenseViewModel = viewModel()) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Month) }
    // Where the edit screen goes back to.
    var editedFrom by rememberSaveable { mutableStateOf(Screen.Month) }
    val error by model.error.collectAsStateWithLifecycle()

    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            model.clearError()
        }
    }
    val addShortcut = {
        if (!HomeShortcut.request(context)) {
            val text = "Press and hold the app icon, then drag Add expense to your home screen."
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }
    val back = {
        screen = when (screen) {
            Screen.Edit -> editedFrom
            Screen.Category -> Screen.Charts
            else -> Screen.Month
        }
    }
    val edit = { row: ExpenseRow?, from: Screen ->
        model.editing = row
        editedFrom = from
        screen = Screen.Edit
    }
    BackHandler(enabled = screen != Screen.Month) { back() }
    ImportPasswordDialog(model)

    when (screen) {
        Screen.Month -> MonthScreen(
            model = model,
            onAdd = { edit(null, Screen.Month) },
            onEdit = { edit(it, Screen.Month) },
            onCharts = { screen = Screen.Charts },
            onSearch = { screen = Screen.Search },
            onSettings = { screen = Screen.Settings },
            onReview = { screen = Screen.Review },
            onAddShortcut = addShortcut,
        )
        Screen.Edit -> EditScreen(model, model.editing, onClose = back)
        Screen.Charts -> ChartsScreen(
            model = model,
            onOpenCategory = { model.openCategory.value = it; screen = Screen.Category },
            onClose = back,
        )
        Screen.Category -> CategoryScreen(model, onEdit = { edit(it, Screen.Category) }, onClose = back)
        Screen.Search -> SearchScreen(model, onEdit = { edit(it, Screen.Search) }, onClose = back)
        Screen.Review -> ReviewScreen(model, onClose = back)
        Screen.Settings -> SettingsScreen(model, addShortcut, onClose = back)
    }
}
