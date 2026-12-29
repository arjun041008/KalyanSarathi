/** A Context whose resources follow the in-app language toggle instead of the phone language. */
package com.example.kalyansarathi.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import com.example.kalyansarathi.data.Language
import java.util.Locale

/**
 * The language toggle is inside the app (not the phone setting), so strings are read through a context whose
 * resources use the chosen locale. A ContextWrapper (not a plain configuration context) keeps the Activity
 * reachable for activity-result launchers.
 */
fun Context.withLanguage(language: Language): Context {
    val config = Configuration(resources.configuration)
    config.setLocale(Locale(if (language == Language.HINDI) "hi" else "en"))
    val localizedResources = createConfigurationContext(config).resources
    return object : ContextWrapper(this) {
        override fun getResources() = localizedResources
    }
}
