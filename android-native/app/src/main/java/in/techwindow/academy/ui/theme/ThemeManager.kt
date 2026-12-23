package `in`.techwindow.academy.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AppTheme { LIGHT, DARK, SYSTEM }

private const val PREFS = "tw_prefs"
private const val KEY_THEME = "theme"

/** App-wide Light/Dark preference (Settings tab), persisted across launches. */
object ThemeManager {
    private val _theme = MutableStateFlow(AppTheme.SYSTEM)
    val theme: StateFlow<AppTheme> = _theme

    fun init(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null)
        _theme.value = saved?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.SYSTEM
    }

    fun set(context: Context, value: AppTheme) {
        _theme.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, value.name).apply()
    }
}
