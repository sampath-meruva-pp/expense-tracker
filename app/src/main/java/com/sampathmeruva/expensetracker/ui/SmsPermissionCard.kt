package com.sampathmeruva.expensetracker.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sampathmeruva.expensetracker.sms.SmsTracker

private val PERMISSIONS = buildList {
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.RECEIVE_SMS)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

/** Explains SMS tracking and asks for it. Shown until permission is given. */
@Composable
fun SmsPermissionCard(onGranted: () -> Unit) {
    val activity = LocalActivity.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        if (activity != null) {
            if (SmsTracker.hasPermission(activity)) {
                onGranted()
            } else {
                // Android won't show its question again, so settings is the only way left.
                blocked = !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
            }
        }
    }

    Card(Modifier.fillMaxWidth().padding(16.dp, 8.dp)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Track bank SMS automatically", style = MaterialTheme.typography.titleMedium)
            if (blocked) {
                Text(
                    "Android blocked SMS access. Open the app settings, tap ⋮ and choose " +
                        "\"Allow restricted settings\" if it's there. Then allow SMS under Permissions.",
                )
                Button(onClick = { activity?.let(::openAppSettings) }) { Text("Open app settings") }
            } else {
                Text(
                    "Finds debits in bank SMS from 1 November 2026. Messages are read on this " +
                        "phone only, and their text is never saved.",
                )
                Button(onClick = { request.launch(PERMISSIONS) }) { Text("Allow SMS") }
            }
        }
    }
}

private fun openAppSettings(activity: Activity) = activity.startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
)
