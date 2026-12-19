package com.ridepilot.app.core.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.ridepilot.app.domain.model.AppLanguage
import java.util.Locale

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources not provided")
}

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int): String {
    return LocalAppResources.current.getString(id)
}

@Composable
@ReadOnlyComposable
fun appString(@StringRes id: Int, vararg formatArgs: Any): String {
    return LocalAppResources.current.getString(id, *formatArgs)
}

object LocaleHelper {

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun localizedResources(context: Context, language: AppLanguage): Resources {
        return wrapContext(context, language).resources
    }
}
