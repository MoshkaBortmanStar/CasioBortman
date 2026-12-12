package com.example.casiobortman.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogActivityZoneDuration
import com.example.casiobortman.protocol.WorkoutHrZone
import com.example.casiobortman.protocol.WorkoutSportType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val label: String,
    val locale: Locale
) {
    EN("en", "EN", Locale.ENGLISH),
    RU("ru", "RU", Locale.forLanguageTag("ru"));

    fun pick(en: String, ru: String): String = when (this) {
        EN -> en
        RU -> ru
    }

    fun toggled(): AppLanguage = when (this) {
        EN -> RU
        RU -> EN
    }

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: EN
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.EN }

@Composable
fun tr(en: String, ru: String): String = LocalAppLanguage.current.pick(en, ru)

interface KeyValueStringStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

class SharedPrefsStringStore(private val prefs: SharedPreferences) : KeyValueStringStore {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}

/**
 * Persists UI preferences such as the selected [AppLanguage] (`en` default when unset).
 */
class UiPrefs(private val store: KeyValueStringStore) {
    constructor(context: Context) : this(
        SharedPrefsStringStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val _language = MutableStateFlow(readLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        store.putString(KEY_APP_LANGUAGE, language.code)
        _language.value = language
    }

    fun toggleLanguage(): AppLanguage {
        val next = _language.value.toggled()
        setLanguage(next)
        return next
    }

    private fun readLanguage(): AppLanguage =
        AppLanguage.fromCode(store.getString(KEY_APP_LANGUAGE))

    companion object {
        const val PREFS_NAME = "casio_ui_prefs"
        const val KEY_APP_LANGUAGE = "app_language"
    }
}

// ---------------------------------------------------------------------------
// Localized UI formatters (keeping protocol / casio-mcp JSON fields untouched)
// ---------------------------------------------------------------------------

fun formatLocalizedDate(date: LocalDate, lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    AppLanguage.RU -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy 'г.'", Locale.forLanguageTag("ru")))
}

fun formatLocalizedShortDate(date: LocalDate, lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> date.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
    AppLanguage.RU -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("ru")))
}

fun formatLocalizedGroupedNumber(value: Int, lang: AppLanguage): String =
    String.format(lang.locale, "%,d", value)

fun formatLocalizedPace(paceSecPerKm: Int, lang: AppLanguage): String {
    val safe = paceSecPerKm.coerceAtLeast(0)
    val min = safe / 60
    val sec = safe % 60
    val unit = lang.pick("/km", "/км")
    return String.format(Locale.US, "%d'%02d\" %s", min, sec, unit)
}

fun formatLocalizedWorkoutTimestamp(workout: DecodedWorkout, lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> workout.startLocalTime.format(
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy, HH:mm", Locale.ENGLISH)
    )
    AppLanguage.RU -> workout.startLocalTime.format(
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy 'г.', HH:mm", Locale.forLanguageTag("ru"))
    )
}

fun localizedWorkoutTitle(workout: DecodedWorkout, lang: AppLanguage): String = when (lang) {
    AppLanguage.RU -> workout.title.ifBlank { workout.sportType.titleRu }
    AppLanguage.EN -> when (workout.rawActivityTypeCode) {
        0x84 -> "Trail Running"
        0x88 -> "Cycling"
        0x89 -> "Pool Swimming"
        0x8A -> "Open Water Swimming"
        0x8C -> "Trekking"
        else -> when (workout.sportType) {
            WorkoutSportType.GYM_WORKOUT -> "Gym Workout"
            WorkoutSportType.RUNNING -> "Running"
            WorkoutSportType.WALKING -> "Walking"
            WorkoutSportType.INTERVAL_TIMER -> "Interval Timer"
            WorkoutSportType.OTHER -> "Workout"
        }
    }
}

fun localizedSportBadge(sportType: WorkoutSportType, lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> sportType.badgeEn
    AppLanguage.RU -> when (sportType) {
        WorkoutSportType.GYM_WORKOUT -> "СПОРТЗАЛ"
        WorkoutSportType.RUNNING -> "БЕГ"
        WorkoutSportType.WALKING -> "ХОДЬБА"
        WorkoutSportType.INTERVAL_TIMER -> "ИНТЕРВАЛЫ"
        WorkoutSportType.OTHER -> "ТРЕНИРОВКА"
    }
}

fun localizedWorkoutCardioStatus(statusRu: String?, lang: AppLanguage): String? {
    if (statusRu == null) return null
    if (lang == AppLanguage.RU) return statusRu
    return when (statusRu) {
        "Очень низкий" -> "Very Low"
        "Низкий" -> "Low"
        "Средний" -> "Medium"
        "Высокий" -> "High"
        "Очень высокий" -> "Very High"
        else -> statusRu
    }
}

fun localizedHrZoneLabel(zone: WorkoutHrZone, lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> zone.label
    AppLanguage.RU -> when (zone.zone) {
        5 -> "5 МАКСИМУМ"
        4 -> "4 ТЯЖЕЛО"
        3 -> "3 УМЕРЕННО"
        2 -> "2 ЛЁГКАЯ"
        1 -> "1 ОЧЕНЬ ЛЁГКАЯ"
        else -> zone.label
    }
}

fun localizedActivityZoneLabel(zone: LifelogActivityZoneDuration, lang: AppLanguage): String = when (lang) {
    AppLanguage.RU -> zone.labelRu
    AppLanguage.EN -> when (zone.zoneIndex) {
        0 -> "High intensity"
        1 -> "Walking / moderate"
        2 -> "Running / cardio"
        3 -> "Cycling / other"
        4 -> "Light activity"
        5 -> "Rest / wearing"
        6 -> "Not worn / sleep"
        else -> zone.labelRu
    }
}

fun localizeBleStatusText(raw: String, lang: AppLanguage): String {
    if (lang == AppLanguage.RU) return raw
    return when {
        raw == "Не подключено" -> "Not connected"
        raw == "Готово к выгрузке" -> "Ready to download"
        raw == "Готово к выгрузке тренировок" -> "Ready to download workouts"
        raw == "Подключено" -> "Connected"
        raw == "Спарено и подключено" -> "Paired and connected"
        raw == "Ожидание системного спаривания Bluetooth..." -> "Waiting for Android Bluetooth pairing..."
        raw == "Подготовка к выгрузке Lifelog..." -> "Preparing Lifelog download..."
        raw == "Запрос транзакции Lifelog..." -> "Requesting Lifelog transaction..."
        raw == "Согласование параметров CONVOY..." -> "Negotiating CONVOY parameters..."
        raw == "Скачивание секторов Lifelog..." -> "Downloading Lifelog sectors..."
        raw == "Открытие сессии Activity Log (cat=28)..." -> "Opening Activity Log session (cat=28)..."
        raw == "Чтение каталога слотов (cat=29)..." -> "Reading workout slot directory (cat=29)..."
        raw == "В памяти часов нет сохранённых тренировок" -> "No saved workouts in watch memory"
        raw.startsWith("Подключение к ") -> "Connecting to ${raw.removePrefix("Подключение к ")}"
        raw.startsWith("Пейринг с ") -> "Pairing with ${raw.removePrefix("Пейринг с ")}"
        raw.startsWith("Скачано ") -> "Downloaded ${raw.removePrefix("Скачано ").replace(" Б", " B")}"
        raw.startsWith("Сохранено: ") -> "Saved: ${raw.removePrefix("Сохранено: ").replace(" Б", " B")}"
        raw.startsWith("Ошибка: ") -> "Error: ${raw.removePrefix("Ошибка: ")}"
        raw.startsWith("CRC OK: ") -> raw.replace(" Б", " B")
        raw.startsWith("Слот #") -> raw.replace("Слот #", "Slot #").replace(" Б", " B")
        raw.startsWith("Чтение заголовка слота #") ->
            "Reading slot header #${raw.removePrefix("Чтение заголовка слота #")}"
        raw.startsWith("Часы готовят Activity Log") ->
            raw.replace("Часы готовят Activity Log", "Watch preparing Activity Log")
        raw.startsWith("Часы заняты (код 4), сброс транзакции") ->
            raw.replace("Часы заняты (код 4), сброс транзакции", "Watch busy (code 4), resetting transaction")
        else -> raw
    }
}
