package com.xiomiao.box.i18n

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

enum class AppLanguage(val tag: String, val nativeName: String?) {

    System("", null),
    ZhHans("zh-Hans", "简体中文"),
    ZhHant("zh-Hant", "繁體中文"),
    En("en", "English"),
    Ja("ja", "日本語");

    companion object {
        fun current(context: Context): AppLanguage {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) return System
            val l = locales.get(0)
            return when (l.language) {
                "zh" -> {
                    val simplified = l.script == "Hans" ||
                        (l.script.isEmpty() && (l.country == "CN" || l.country == "SG"))
                    if (simplified) ZhHans else ZhHant
                }
                "ja" -> Ja
                "en" -> En
                else -> System
            }
        }

        fun apply(context: Context, language: AppLanguage) {
            val manager = context.getSystemService(LocaleManager::class.java)
            manager.applicationLocales =
                if (language == System) LocaleList.getEmptyLocaleList()
                else LocaleList.forLanguageTags(language.tag)
        }
    }
}
