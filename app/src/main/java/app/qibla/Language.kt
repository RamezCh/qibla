package app.qibla

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The app's own language choice. Android 13 and newer store it; older versions need our own copy. */
object Language {
    fun isArabic(c: Context) = c.resources.configuration.locales[0].language == "ar"

    fun toggle(a: Activity) {
        val tag = if (isArabic(a)) "en" else "ar"
        if (Build.VERSION.SDK_INT >= 33) a.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        else { store(a).edit().putString("tag", tag).apply(); a.recreate() }
    }

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val locale = Locale.forLanguageTag(store(base).getString("tag", null) ?: return base)
        Locale.setDefault(locale)
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) })
    }

    private fun store(c: Context) = c.getSharedPreferences("language", Context.MODE_PRIVATE)
}
