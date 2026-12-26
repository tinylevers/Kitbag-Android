package dev.kosuke.kitbag.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.kosuke.kitbag.R

/** The home screen icons to choose from, those of the iOS app. Each is a launcher alias in the manifest. */
enum class AppIconChoice(
    val alias: String,
    @param:DrawableRes val preview: Int,
    @param:StringRes val labelRes: Int,
) {
    CAP("LauncherCap", R.drawable.app_icon_art_cap, R.string.app_icon_cap),
    BOOK("LauncherBook", R.drawable.app_icon_art_book, R.string.app_icon_book),
    PENCIL("LauncherPencil", R.drawable.app_icon_art_pencil, R.string.app_icon_pencil),
    MONOGRAM("LauncherMonogram", R.drawable.app_icon_art_monogram, R.string.app_icon_monogram),
    BAG("LauncherBag", R.drawable.app_icon_art_bag, R.string.app_name),
}

/**
 * Switches the launcher icon by enabling one alias and disabling the others. Android may close an app whose launcher
 * entry changes while it is on screen, so a new choice is applied when Kitbag is left.
 */
object AppIcons {
    private var pending: AppIconChoice? = null

    /** The choice to show as selected: the one waiting to be applied, else the one in use. */
    fun selected(context: Context): AppIconChoice = pending ?: inUse(context)

    fun choose(context: Context, choice: AppIconChoice) {
        pending = choice.takeIf { it != inUse(context) }
    }

    fun applyPending(context: Context) {
        val choice = pending ?: return
        pending = null
        // The new entry first, so that there is never a moment without one.
        setEnabled(context, choice, true)
        for (other in AppIconChoice.entries) {
            if (other != choice) setEnabled(context, other, false)
        }
    }

    private fun inUse(context: Context): AppIconChoice =
        AppIconChoice.entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(component(context, it)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIconChoice.CAP

    private fun setEnabled(context: Context, choice: AppIconChoice, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            component(context, choice),
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP,
        )
    }

    private fun component(context: Context, choice: AppIconChoice) =
        ComponentName(context.packageName, "dev.kosuke.kitbag.${choice.alias}")
}
