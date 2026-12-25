package com.sampathmeruva.expensetracker.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.sampathmeruva.expensetracker.R

object HomeShortcut {
    // The icon this app places, and the one dragged out of its long-press menu.
    private const val PLACED_ID = "quick_add_home"
    private val IDS = setOf(PLACED_ID, "quick_add")

    /** Whether a quick-add icon is on the home screen, as far as the launcher reports it. */
    fun isPlaced(context: Context): Boolean =
        ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id in IDS }

    /** Asks the launcher to place the quick-add icon. False if it doesn't support that. */
    fun request(context: Context): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val shortcut = ShortcutInfoCompat.Builder(context, PLACED_ID)
            .setShortLabel(context.getString(R.string.add_expense))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_quick_add))
            .setIntent(Intent(context, QuickAddActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
