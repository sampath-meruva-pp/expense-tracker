package com.sampathmeruva.expensetracker.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.sampathmeruva.expensetracker.R

object HomeShortcut {
    /** Asks the launcher to place the quick-add icon. False if it doesn't support that. */
    fun request(context: Context): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val shortcut = ShortcutInfoCompat.Builder(context, "quick_add_home")
            .setShortLabel(context.getString(R.string.add_expense))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_quick_add))
            .setIntent(Intent(context, QuickAddActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
