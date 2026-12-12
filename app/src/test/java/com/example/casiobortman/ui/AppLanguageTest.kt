package com.example.casiobortman.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    private class InMemoryStringStore : KeyValueStringStore {
        private val map = LinkedHashMap<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) {
            map[key] = value
        }
    }

    @Test
    fun uiPrefs_defaultsToEnglishWhenNothingSaved() {
        val store = InMemoryStringStore()
        val prefs = UiPrefs(store)

        assertEquals(AppLanguage.EN, prefs.language.value)
        assertEquals("Dashboard", CasioMainTab.DASHBOARD.title(prefs.language.value))
    }

    @Test
    fun uiPrefs_persistsLanguageAcrossRestartsAfterSwitch() {
        val store = InMemoryStringStore()
        val firstSession = UiPrefs(store)
        assertEquals(AppLanguage.EN, firstSession.language.value)

        firstSession.toggleLanguage()
        assertEquals(AppLanguage.RU, firstSession.language.value)
        assertEquals("ru", store.getString(UiPrefs.KEY_APP_LANGUAGE))

        // Simulate a fresh app launch backed by the same SharedPreferences storage
        val restartedSession = UiPrefs(store)
        assertEquals(AppLanguage.RU, restartedSession.language.value)
        assertEquals("Дашборд", CasioMainTab.DASHBOARD.title(restartedSession.language.value))

        restartedSession.setLanguage(AppLanguage.EN)
        val thirdSession = UiPrefs(store)
        assertEquals(AppLanguage.EN, thirdSession.language.value)
    }

    @Test
    fun appLanguage_fromCodeFallsBackToEnglishOnInvalidValues() {
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(""))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("de"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode("RU"))
        assertEquals(AppLanguage.RU, AppLanguage.fromCode(" ru "))
    }

    @Test
    fun appLanguage_pickReturnsMatchingTranslation() {
        assertEquals("Art", AppLanguage.EN.pick("Art", "Арт"))
        assertEquals("Арт", AppLanguage.RU.pick("Art", "Арт"))
    }
}
