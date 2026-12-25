package com.sampathmeruva.expensetracker

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Saves what the emulator shows. Gradle copies it into the phone-test-report download. */
fun saveScreenshot(name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    SystemClock.sleep(1_000)
    val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
