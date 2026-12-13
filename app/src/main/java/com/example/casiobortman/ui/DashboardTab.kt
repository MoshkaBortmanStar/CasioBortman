package com.example.casiobortman.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogDecoder
import com.example.casiobortman.protocol.LifelogNightlyRecharge
import com.example.casiobortman.protocol.LifelogSleepSession
import com.example.casiobortman.protocol.LifelogSleepStageType
import com.example.casiobortman.ui.theme.CrimsonSashRed
import com.example.casiobortman.ui.theme.EnmaDeepSleepTeal
import com.example.casiobortman.ui.theme.EnmaFrameViolet
import com.example.casiobortman.ui.theme.EnmaLightSleepIndigo
import com.example.casiobortman.ui.theme.EnmaRemViolet
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.TrackDarkMuted
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroEmeraldContainer
import com.example.casiobortman.ui.theme.ZoroFrostedCard
import com.example.casiobortman.ui.theme.ZoroFrostedCardElevated
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner
import com.example.casiobortman.ui.theme.ZoroKimonoEmerald
import com.example.casiobortman.ui.theme.ZoroObsidian
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DEFAULT_STEP_GOAL = 10_000
private const val DEFAULT_CALORIE_GOAL = 2_600
private const val DEFAULT_SLEEP_BASELINE = 76

@Composable
fun DashboardTab(
    mergedDailyDigests: Map<LocalDate, LifelogDailyDigest>,
    mergedDumpCountByDate: Map<LocalDate, Int>,
    selectedDate: LocalDate,
    workouts: List<DecodedWorkout>,
    showAllWorkouts: Boolean,
    transferState: LifelogTransferState,
    canSyncWatch: Boolean,
    bottomContentPadding: Dp,
    onRefreshFromWatch: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onToggleShowAllWorkouts: (Boolean) -> Unit,
    onSelectWorkout: (DecodedWorkout) -> Unit
) {
    val today = LocalDate.now()
    val workoutDates = workouts.map { it.workoutDate }.toSet()
    val latestAvailableDate = DashboardCalendarNavigator.latestAvailableDate(
        lifelogDates = mergedDailyDigests.keys,
        workoutDates = workoutDates
    )
    val maxDate = DashboardCalendarNavigator.resolveMaxDate(
        lifelogDates = mergedDailyDigests.keys,
        workoutDates = workoutDates,
        today = today
    )

    // Strict per-day Lifelog lookup — never substitute another day's report
    val activeDigest = DashboardCalendarNavigator.strictLifelogReportForDate(
        reportsByDate = mergedDailyDigests,
        selectedDate = selectedDate
    )
    val mergedCountForDay = mergedDumpCountByDate[selectedDate] ?: 0
    val hasAnySavedLifelog = mergedDailyDigests.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LifeLogFloatingHeader(
            selectedDate = selectedDate,
            today = today,
            latestAvailableDate = latestAvailableDate,
            maxDate = maxDate,
            hasDataForSelectedDate = activeDigest != null,
            mergedCountForDay = mergedCountForDay,
            transferState = transferState,
            canSyncWatch = canSyncWatch,
            onRefreshFromWatch = onRefreshFromWatch,
            onSelectDate = onSelectDate
        )

        if (activeDigest == null) {
            EmptyDayLifelogCard(
                selectedDate = selectedDate,
                hasAnySavedLifelog = hasAnySavedLifelog,
                latestLifelogDate = mergedDailyDigests.keys.maxOrNull(),
                onJumpToDate = onSelectDate
            )
        } else {
            StepsAndEnergyRingsCard(digest = activeDigest)
            DailyActivitiesOverlayCard(digest = activeDigest)
            CardioLoadCard(digest = activeDigest)
            NightlyRechargeCard(nightlyRecharge = activeDigest.nightlyRecharge)
            SleepHypnogramCard(sleep = activeDigest.sleep)
        }

        WorkoutsFeedSection(
            allWorkouts = workouts,
            selectedDate = selectedDate,
            showAllWorkouts = showAllWorkouts,
            onToggleShowAllWorkouts = onToggleShowAllWorkouts,
            onSelectWorkout = onSelectWorkout
        )
    }
}

// ---------------------------------------------------------------------------
// Workouts Feed Section (DW-H5600-1 Activity Log) — strict per-day filtering
// ---------------------------------------------------------------------------
@Composable
private fun WorkoutsFeedSection(
    allWorkouts: List<DecodedWorkout>,
    selectedDate: LocalDate,
    showAllWorkouts: Boolean,
    onToggleShowAllWorkouts: (Boolean) -> Unit,
    onSelectWorkout: (DecodedWorkout) -> Unit
) {
    val workoutsForDate = DashboardCalendarNavigator.strictWorkoutsForDate(allWorkouts, selectedDate)
    val displayedWorkouts = if (showAllWorkouts) allWorkouts else workoutsForDate

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = tr("Workouts", "Тренировки"),
                    style = MaterialTheme.typography.titleMedium.copy(
                        shadow = ZoroFloatingTextShadow
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = IvoryTextPrimary
                )
                if (allWorkouts.isNotEmpty()) {
                    Surface(
                        color = ZoroFrostedCard,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, KatanaGoldBorder)
                    ) {
                        Text(
                            text = if (showAllWorkouts) {
                                "${allWorkouts.size}"
                            } else {
                                "${workoutsForDate.size}/${allWorkouts.size}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = KatanaGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (allWorkouts.isNotEmpty()) {
                FilterChip(
                    selected = showAllWorkouts,
                    onClick = { onToggleShowAllWorkouts(!showAllWorkouts) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ZoroEmeraldContainer,
                        selectedLabelColor = ZoroEmerald,
                        containerColor = ZoroFrostedCard,
                        labelColor = IvoryTextPrimary.copy(alpha = 0.90f)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = showAllWorkouts,
                        borderColor = KatanaGoldBorder,
                        selectedBorderColor = ZoroEmerald
                    ),
                    label = {
                        val chipText = if (showAllWorkouts) {
                            tr("All saved (${allWorkouts.size})", "Все из памяти (${allWorkouts.size})")
                        } else {
                            tr("Show all saved (${allWorkouts.size})", "Показать все из памяти (${allWorkouts.size})")
                        }
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
            }
        }

        if (displayedWorkouts.isEmpty()) {
            ZoroGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("No workouts for this day", "За этот день тренировок нет"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = if (allWorkouts.isEmpty()) {
                            tr(
                                "Go to the Sync tab and tap \"Download new workouts\" to load sessions from your watch.",
                                "Перейдите на вкладку «Синхронизация» и нажмите «Скачать новые тренировки»."
                            )
                        } else {
                            tr(
                                "Tap \"Show all saved (${allWorkouts.size})\" above to view workouts recorded on other days.",
                                "Нажмите «Показать все из памяти (${allWorkouts.size})» выше, чтобы посмотреть тренировки за другие дни."
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
                    )
                }
            }
        } else {
            displayedWorkouts.forEach { workout ->
                WorkoutFeedCard(
                    workout = workout,
                    onClick = { onSelectWorkout(workout) }
                )
            }
        }
    }
}

@Composable
private fun WorkoutFeedCard(
    workout: DecodedWorkout,
    onClick: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val accent = workoutSportAccentColor(workout.sportType)

    ZoroGlassCard(
        borderColor = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(142.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.35f))
                        )
                    )
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkoutSportIcon(
                            sportType = workout.sportType,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = localizedSportBadge(workout.sportType, lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = accent
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (workout.hrAvgBpm != null || workout.hrMaxBpm != null) {
                            Surface(
                                color = ZoroFrostedSurfaceInner,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, CrimsonSashRed.copy(alpha = 0.40f))
                            ) {
                                Text(
                                    text = "♥ ${workout.hrAvgBpm ?: "—"}/${workout.hrMaxBpm ?: "—"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IvoryTextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "›",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = KatanaGold
                        )
                    }
                }

                ZoroInnerPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tr("Duration", "Время"),
                                style = MaterialTheme.typography.bodySmall,
                                color = IvoryTextSecondary
                            )
                            Text(
                                text = ActivityLog3515Decoder.formatDurationCasio(workout.durationSeconds),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = IvoryTextPrimary
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tr("Energy", "Энергия"),
                                style = MaterialTheme.typography.bodySmall,
                                color = IvoryTextSecondary
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = workout.caloriesKcal.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = KatanaGold
                                )
                                Text(
                                    text = "kcal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IvoryTextSecondary,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }
                        workout.distanceMeters?.let { meters ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = tr("Distance", "Дистанция"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IvoryTextSecondary
                                )
                                val paceSuffix = workout.avgPaceSecPerKm?.let {
                                    "  •  ${formatLocalizedPace(it, lang)}"
                                }.orEmpty()
                                val distUnit = tr("km", "км")
                                Text(
                                    text = String.format(Locale.US, "%.2f %s%s", meters / 1000.0, distUnit, paceSuffix),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ZoroEmerald
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = localizedWorkoutTitle(workout, lang),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = formatLocalizedWorkoutTimestamp(workout, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary
                    )
                }
            }
        }
    }
}

/**
 * Open-air floating LIFE LOG header with active calendar-day `<` / `>` navigation.
 * `<` is always enabled; `>` is enabled whenever `selectedDate < maxDate`; tapping the date pill
 * jumps right back to the latest available date (or today) when viewing another day.
 */
@Composable
private fun LifeLogFloatingHeader(
    selectedDate: LocalDate,
    today: LocalDate,
    latestAvailableDate: LocalDate?,
    maxDate: LocalDate,
    hasDataForSelectedDate: Boolean,
    mergedCountForDay: Int,
    transferState: LifelogTransferState,
    canSyncWatch: Boolean,
    onRefreshFromWatch: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val lang = LocalAppLanguage.current
    val canStepPrev = DashboardCalendarNavigator.canStepPrevious()
    val canStepNext = DashboardCalendarNavigator.canStepNext(selectedDate, maxDate)
    val jumpTargetDate = latestAvailableDate ?: today
    val canJumpBackToLatest = selectedDate != jumpTargetDate

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "LIFE LOG",
                    style = MaterialTheme.typography.titleMedium.copy(
                        shadow = ZoroFloatingTextShadow
                    ),
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp,
                    color = IvoryTextPrimary
                )
                if (mergedCountForDay > 1) {
                    Surface(
                        color = ZoroFrostedCard,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, ZoroEmerald.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = tr("Merged: $mergedCountForDay", "Склеено: $mergedCountForDay"),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZoroEmerald,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onRefreshFromWatch,
                enabled = canSyncWatch,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZoroEmerald,
                    contentColor = Color(0xFF051A0F),
                    disabledContainerColor = ZoroFrostedCardElevated,
                    disabledContentColor = IvoryTextSecondary.copy(alpha = 0.75f)
                )
            ) {
                Text(
                    text = if (transferState.isRunning) "${transferState.progressPercent}%" else tr("From watch", "С часов"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Calendar-day < Dec 12, 2026 > switcher floating cleanly over Zoro
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            DateArrowButton(
                symbol = "‹",
                enabled = canStepPrev,
                onClick = { onSelectDate(DashboardCalendarNavigator.stepPrevious(selectedDate)) }
            )

            Surface(
                color = if (canJumpBackToLatest) ZoroFrostedCard else Color.Transparent,
                shape = RoundedCornerShape(999.dp),
                border = if (canJumpBackToLatest) BorderStroke(1.dp, KatanaGoldBorder) else null,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = canJumpBackToLatest) { onSelectDate(jumpTargetDate) }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = formatLocalizedDate(selectedDate, lang),
                        style = MaterialTheme.typography.titleMedium.copy(
                            shadow = ZoroFloatingTextShadow
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = IvoryTextPrimary
                    )
                    val subtitle = when {
                        canJumpBackToLatest && !hasDataForSelectedDate ->
                            tr("No data • Tap for latest", "Нет данных • к последнему")
                        canJumpBackToLatest ->
                            tr("Tap to jump to latest", "Нажмите — к последнему")
                        selectedDate == today && hasDataForSelectedDate ->
                            tr("Today", "Сегодня")
                        selectedDate == today ->
                            tr("Today • No dump yet", "Сегодня • нет дампа")
                        else -> null
                    }
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                shadow = ZoroFloatingTextShadow
                            ),
                            color = if (canJumpBackToLatest) KatanaGold else IvoryTextPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            DateArrowButton(
                symbol = "›",
                enabled = canStepNext,
                onClick = {
                    if (canStepNext) {
                        onSelectDate(DashboardCalendarNavigator.stepNext(selectedDate, maxDate))
                    }
                }
            )
        }

        if (transferState.isRunning) {
            ZoroGlassCard(contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { (transferState.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = ZoroEmerald,
                        trackColor = TrackDarkMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = localizeBleStatusText(transferState.statusText, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = ZoroEmerald
                    )
                }
            }
        }
    }
}

@Composable
private fun DateArrowButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (enabled) ZoroFrostedCard else Color(0x520C121C),
        border = BorderStroke(1.dp, if (enabled) KatanaGoldBorder else Color(0x26E5B84B)),
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) IvoryTextPrimary else IvoryTextSecondary.copy(alpha = 0.40f)
            )
        }
    }
}

@Composable
private fun EmptyDayLifelogCard(
    selectedDate: LocalDate,
    hasAnySavedLifelog: Boolean,
    latestLifelogDate: LocalDate?,
    onJumpToDate: (LocalDate) -> Unit
) {
    val lang = LocalAppLanguage.current
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("No Lifelog data for this day", "Нет данных Lifelog за этот день"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )

            // Clean zeroed daily metrics strip so empty days never display stale numbers
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ZoroInnerPanel(modifier = Modifier.weight(1f)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = ZoroEmerald
                        )
                        Text(
                            text = tr("steps", "шагов"),
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                    }
                }
                ZoroInnerPanel(modifier = Modifier.weight(1f)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = KatanaGold
                        )
                        Text(
                            text = "kcal",
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                    }
                }
            }

            Text(
                text = if (!hasAnySavedLifelog) {
                    tr(
                        "Connect to DW-H5600-1 on the Watch tab and tap \"From watch\" to view steps, heart rate, cardio load, sleep, and Nightly Recharge.",
                        "Подключитесь к DW-H5600-1 на вкладке «Часы» и нажмите «С часов», чтобы увидеть шаги, пульс, кардионагрузку, сон и ночную подзарядку."
                    )
                } else {
                    tr(
                        "No watch Lifelog dump was recorded for ${formatLocalizedDate(selectedDate, lang)}.",
                        "За ${formatLocalizedDate(selectedDate, lang)} не сохранено ни одного дампа Lifelog."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = IvoryTextSecondary
            )

            if (latestLifelogDate != null && latestLifelogDate != selectedDate) {
                OutlinedButton(
                    onClick = { onJumpToDate(latestLifelogDate) },
                    border = BorderStroke(1.dp, KatanaGold.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = tr(
                            "Jump to latest (${formatLocalizedShortDate(latestLifelogDate, lang)})",
                            "К последним данным (${formatLocalizedShortDate(latestLifelogDate, lang)})"
                        ),
                        color = KatanaGold
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 1. Twin Circular Ring Gauges (Steps & Energy)
// ---------------------------------------------------------------------------
@Composable
private fun StepsAndEnergyRingsCard(digest: LifelogDailyDigest) {
    val lang = LocalAppLanguage.current
    val stepGoal = digest.stepGoal?.takeIf { it > 0 } ?: DEFAULT_STEP_GOAL
    val calorieGoal = DEFAULT_CALORIE_GOAL
    val stepFraction = (digest.totalSteps.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1f)
    val calorieFraction = (digest.totalCaloriesKcal.toFloat() / calorieGoal.toFloat()).coerceIn(0f, 1f)
    val stepPct = ((digest.totalSteps.toFloat() / stepGoal.toFloat()) * 100f).roundToInt().coerceAtLeast(0)
    val caloriePct = ((digest.totalCaloriesKcal.toFloat() / calorieGoal.toFloat()) * 100f).roundToInt().coerceAtLeast(0)

    ZoroGlassCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CircularMetricRing(
                title = tr("Steps", "Шаги"),
                formattedValue = formatLocalizedGroupedNumber(digest.totalSteps, lang),
                unit = tr("steps", "шагов"),
                percentText = "$stepPct%",
                goalText = "${tr("Goal:", "Цель:")} ${formatLocalizedGroupedNumber(stepGoal, lang)}",
                progress = stepFraction,
                accentColor = ZoroEmerald,
                isStepsIcon = true,
                modifier = Modifier.weight(1f)
            )
            CircularMetricRing(
                title = tr("Energy", "Энергия"),
                formattedValue = formatLocalizedGroupedNumber(digest.totalCaloriesKcal, lang),
                unit = "kcal",
                percentText = "$caloriePct%",
                goalText = "${tr("Goal:", "Цель:")} ${formatLocalizedGroupedNumber(calorieGoal, lang)}",
                progress = calorieFraction,
                accentColor = KatanaGold,
                isStepsIcon = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CircularMetricRing(
    title: String,
    formattedValue: String,
    unit: String,
    percentText: String,
    goalText: String,
    progress: Float,
    accentColor: Color,
    isStepsIcon: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = IvoryTextPrimary
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(134.dp)
        ) {
            Canvas(modifier = Modifier.size(134.dp)) {
                val strokeWidth = 9.dp.toPx()
                val pad = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(pad, pad)

                drawArc(
                    color = TrackDarkMuted,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                if (progress > 0f) {
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = (progress * 360f).coerceAtLeast(6f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                if (isStepsIcon) {
                    FootprintsIcon(tint = accentColor, modifier = Modifier.size(20.dp))
                } else {
                    FlameIcon(tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formattedValue,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = IvoryTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = IvoryTextSecondary
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            )
            Text(
                text = goalText,
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary
            )
        }
    }
}

@Composable
private fun FootprintsIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.12f),
            size = Size(w * 0.26f, h * 0.44f),
            style = stroke
        )
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.20f, h * 0.62f),
            size = Size(w * 0.20f, h * 0.24f),
            style = stroke
        )
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.56f, h * 0.22f),
            size = Size(w * 0.26f, h * 0.44f),
            style = stroke
        )
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.58f, h * 0.70f),
            size = Size(w * 0.20f, h * 0.22f),
            style = stroke
        )
    }
}

@Composable
private fun FlameIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outer = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            cubicTo(w * 0.80f, h * 0.36f, w * 0.86f, h * 0.68f, w * 0.50f, h * 0.92f)
            cubicTo(w * 0.14f, h * 0.68f, w * 0.20f, h * 0.36f, w * 0.50f, h * 0.08f)
            close()
        }
        val inner = Path().apply {
            moveTo(w * 0.50f, h * 0.48f)
            cubicTo(w * 0.64f, h * 0.60f, w * 0.64f, h * 0.78f, w * 0.50f, h * 0.86f)
            cubicTo(w * 0.36f, h * 0.78f, w * 0.36f, h * 0.60f, w * 0.50f, h * 0.48f)
            close()
        }
        drawPath(outer, color = tint, style = stroke)
        drawPath(inner, color = tint.copy(alpha = 0.65f))
    }
}

// ---------------------------------------------------------------------------
// 2. Daily Activity — Combined 24h Hourly Steps + HR Overlay
// ---------------------------------------------------------------------------
@Composable
private fun DailyActivitiesOverlayCard(digest: LifelogDailyDigest) {
    val lang = LocalAppLanguage.current
    val maxHourlySteps = (digest.hourlySteps.maxOrNull() ?: 0).coerceAtLeast(1)

    val sampledHrByHour: Map<Int, List<Int>> = digest.heartRateSamples
        .mapNotNull { s -> s.bpm?.let { s.localTime.hour to it } }
        .groupBy({ it.first }, { it.second })

    val hourlyHrAvg: List<Int?> = (0 until 24).map { hour ->
        val samples = sampledHrByHour[hour]
        if (!samples.isNullOrEmpty()) {
            samples.average().roundToInt()
        } else {
            val pair = digest.hourlyMinMaxHr.getOrNull(hour)
            val lo = pair?.first
            val hi = pair?.second
            when {
                lo != null && hi != null -> (lo + hi) / 2
                lo != null -> lo
                hi != null -> hi
                else -> null
            }
        }
    }

    val hourlyHrRange: List<Pair<Int, Int>?> = (0 until 24).map { hour ->
        val samples = sampledHrByHour[hour]
        val pair = digest.hourlyMinMaxHr.getOrNull(hour)
        val lo = listOfNotNull(samples?.minOrNull(), pair?.first).minOrNull()
        val hi = listOfNotNull(samples?.maxOrNull(), pair?.second).maxOrNull()
        if (lo != null && hi != null) lo to hi else null
    }

    val allHrValues = buildList {
        hourlyHrAvg.filterNotNull().forEach(::add)
        hourlyHrRange.filterNotNull().forEach { (lo, hi) -> add(lo); add(hi) }
        digest.minHeartRateBpm?.let(::add)
        digest.maxHeartRateBpm?.let(::add)
    }
    val minHrScale = ((allHrValues.minOrNull() ?: 45) - 10).coerceAtLeast(35)
    val maxHrScale = ((allHrValues.maxOrNull() ?: 155) + 12).coerceAtLeast(minHrScale + 30)
    val midHrScale = (minHrScale + maxHrScale) / 2

    val hrSummaryText = if (digest.minHeartRateBpm != null || digest.maxHeartRateBpm != null) {
        "${digest.minHeartRateBpm ?: "—"} / ${digest.avgHeartRateBpm ?: "—"} / ${digest.maxHeartRateBpm ?: "—"} bpm"
    } else {
        tr("no readings", "нет замеров")
    }

    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("Daily Activity", "Ежедневные занятия"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ChartLegendBlock(
                    accentColor = ZoroEmerald,
                    title = tr("Steps", "Шаги"),
                    subtitle = if (digest.hourlySteps.any { it > 0 }) {
                        tr(
                            "max ${formatLocalizedGroupedNumber(maxHourlySteps, lang)} steps/h",
                            "макс. ${formatLocalizedGroupedNumber(maxHourlySteps, lang)} шагов/ч"
                        )
                    } else {
                        tr(
                            "total ${formatLocalizedGroupedNumber(digest.totalSteps, lang)} steps",
                            "итого ${formatLocalizedGroupedNumber(digest.totalSteps, lang)} шаг."
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                ChartLegendBlock(
                    accentColor = KatanaGold,
                    title = tr("Energy", "Энергия"),
                    subtitle = "${formatLocalizedGroupedNumber(digest.totalCaloriesKcal, lang)} kcal • ${digest.activeMinutes} ${tr("min", "мин")}",
                    modifier = Modifier.weight(1f)
                )
            }
            ChartLegendBlock(
                accentColor = CrimsonSashRed,
                title = tr("HR (min / avg / max)", "ЧСС (мин / сред / макс)"),
                subtitle = "$hrSummaryText${digest.restingHeartRateBpm?.let { " • ${tr("rest", "покой")} $it" }.orEmpty()}",
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(172.dp)
                ) {
                    val chartBottom = size.height - 6.dp.toPx()
                    val chartTop = 8.dp.toPx()
                    val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
                    val slotWidth = size.width / 24f
                    val barGap = 2.dp.toPx()
                    val barWidth = (slotWidth - barGap).coerceAtLeast(3.dp.toPx())

                    drawLine(
                        color = TrackDarkMuted,
                        start = Offset(0f, chartBottom),
                        end = Offset(size.width, chartBottom),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = TrackDarkMuted.copy(alpha = 0.55f),
                        start = Offset(0f, chartTop + chartHeight * 0.5f),
                        end = Offset(size.width, chartTop + chartHeight * 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )

                    fun bpmToY(bpm: Int): Float {
                        val norm = ((bpm - minHrScale).toFloat() / (maxHrScale - minHrScale).toFloat()).coerceIn(0f, 1f)
                        return chartBottom - norm * chartHeight
                    }

                    for (hour in 0 until 24) {
                        val x = hour * slotWidth + barGap / 2f
                        val centerX = hour * slotWidth + slotWidth / 2f
                        val pillW = (barWidth * 0.55f).coerceAtLeast(3.dp.toPx())

                        drawRoundRect(
                            color = TrackDarkMuted.copy(alpha = 0.30f),
                            topLeft = Offset(centerX - pillW / 2f, chartTop + chartHeight * 0.12f),
                            size = Size(pillW, chartHeight * 0.88f),
                            cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
                        )

                        val hrRange = hourlyHrRange[hour]
                        if (hrRange != null) {
                            val yTop = bpmToY(hrRange.second)
                            val yBot = bpmToY(hrRange.first)
                            val pillHeight = (yBot - yTop).coerceAtLeast(pillW)
                            drawRoundRect(
                                color = IvoryTextSecondary.copy(alpha = 0.24f),
                                topLeft = Offset(centerX - pillW / 2f, yTop),
                                size = Size(pillW, pillHeight),
                                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
                            )
                        }

                        val steps = digest.hourlySteps.getOrElse(hour) { 0 }
                        if (steps > 0) {
                            val ratio = (steps.toFloat() / maxHourlySteps.toFloat()).coerceIn(0f, 1f)
                            val h = (chartHeight * 0.86f * ratio).coerceAtLeast(4.dp.toPx())
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(ZoroEmerald, ZoroKimonoEmerald.copy(alpha = 0.85f)),
                                    startY = chartBottom - h,
                                    endY = chartBottom
                                ),
                                topLeft = Offset(x, chartBottom - h),
                                size = Size(barWidth, h),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }

                    val hrPoints = mutableListOf<Pair<Int, Offset>>()
                    for (hour in 0 until 24) {
                        val bpm = hourlyHrAvg[hour] ?: continue
                        val cx = hour * slotWidth + slotWidth / 2f
                        val cy = bpmToY(bpm)
                        hrPoints.add(hour to Offset(cx, cy))
                    }

                    if (hrPoints.size > 1) {
                        val path = Path()
                        var prevHour = -10
                        hrPoints.forEach { (hour, pt) ->
                            if (hour - prevHour > 2) {
                                path.moveTo(pt.x, pt.y)
                            } else {
                                path.lineTo(pt.x, pt.y)
                            }
                            prevHour = hour
                        }
                        drawPath(
                            path = path,
                            color = CrimsonSashRed,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    val dotRadius = 3.2.dp.toPx()
                    hrPoints.forEach { (_, pt) ->
                        drawCircle(
                            color = ZoroObsidian,
                            radius = dotRadius,
                            center = pt
                        )
                        drawCircle(
                            color = CrimsonSashRed,
                            radius = dotRadius,
                            center = pt,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .width(34.dp)
                        .height(172.dp)
                        .padding(start = 4.dp, top = 4.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = "$maxHrScale",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = CrimsonSashRed
                    )
                    Text(
                        text = "$midHrScale",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = IvoryTextSecondary
                    )
                    Text(
                        text = "$minHrScale",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = IvoryTextSecondary
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 34.dp)
            ) {
                listOf("0", "4", "8", "12", "16", "20", "24").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = IvoryTextSecondary
                    )
                }
            }

            val nonZeroZones = digest.zoneDurations.filter { it.durationSeconds > 0L }
            if (nonZeroZones.isNotEmpty()) {
                HorizontalDivider(color = KatanaGoldBorder.copy(alpha = 0.45f))
                Text(
                    text = tr("Daily activity zones (block 0x62)", "Зоны активности дня (блок 0x62)"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = IvoryTextSecondary
                )
                val totalZoneSec = nonZeroZones.sumOf { it.durationSeconds }.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    nonZeroZones.forEach { zone ->
                        val frac = (zone.durationSeconds.toFloat() / totalZoneSec.toFloat()).coerceIn(0f, 1f)
                        val zoneColor = when (zone.zoneIndex) {
                            0 -> CrimsonSashRed
                            1 -> ZoroEmerald
                            2 -> KatanaGold
                            3 -> EnmaFrameViolet
                            4 -> EnmaDeepSleepTeal
                            5 -> EnmaLightSleepIndigo
                            else -> IvoryTextSecondary.copy(alpha = 0.6f)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = localizedActivityZoneLabel(zone, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IvoryTextPrimary
                                )
                                Text(
                                    text = formatZoneDuration(zone.durationSeconds, lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = zoneColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                color = zoneColor,
                                trackColor = TrackDarkMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendBlock(
    accentColor: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Cardio Load Card
// ---------------------------------------------------------------------------
@Composable
private fun CardioLoadCard(digest: LifelogDailyDigest) {
    val lang = LocalAppLanguage.current
    val cardio = digest.cardioStatus
    val statusCode = cardio?.statusCode ?: 0
    val (statusLabel, statusColor, coachingText, barFill) = when (statusCode) {
        1 -> CardioVisualSpec(
            label = lang.pick("Detraining", "Детренированность"),
            color = KatanaGold,
            coaching = lang.pick(
                "You have trained less than usual lately. Continuing at this level may reduce your fitness.",
                "Вы тренировались меньше обычного. Если продолжите так же, ваш уровень физической подготовки снизится."
            ),
            fillFraction = 0.28f
        )
        2 -> CardioVisualSpec(
            label = lang.pick("Maintaining", "Поддержание"),
            color = EnmaRemViolet,
            coaching = lang.pick(
                "Your cardio load matches your usual level — your current fitness is steadily maintained.",
                "Ваша кардионагрузка соответствует привычному уровню — текущая физическая форма стабильно поддерживается."
            ),
            fillFraction = 0.56f
        )
        3 -> CardioVisualSpec(
            label = lang.pick("Productive", "Продуктивная"),
            color = ZoroEmerald,
            coaching = lang.pick(
                "Great balance of training load and recovery. Workouts in this range effectively build endurance.",
                "Отличный баланс нагрузки и восстановления. Тренировки в этом диапазоне эффективно повышают выносливость."
            ),
            fillFraction = 0.80f
        )
        4 -> CardioVisualSpec(
            label = lang.pick("Overreaching", "Перегрузка"),
            color = CrimsonSashRed,
            coaching = lang.pick(
                "Load is higher than usual. Consider a recovery day or light walk to avoid fatigue.",
                "Нагрузка выше обычной. Добавьте восстановительный день или лёгкую прогулку, чтобы избежать переутомления."
            ),
            fillFraction = 1.0f
        )
        else -> CardioVisualSpec(
            label = lang.pick("No rating", "Нет оценки"),
            color = IvoryTextSecondary,
            coaching = lang.pick(
                "Wear your watch regularly during workouts and walks — your cardio load status will appear once enough data is collected.",
                "Носите часы регулярно во время тренировок и прогулок — после накопления данных появится оценка кардионагрузки."
            ),
            fillFraction = 0.10f
        )
    }

    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("Cardio Load", "Кардионагрузка"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            ZoroInnerPanel(
                borderColor = statusColor.copy(alpha = 0.48f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("Cardio Load Status", "Статус кардионагрузки"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvoryTextSecondary
                        )
                        Text(
                            text = cardio?.let { String.format(Locale.US, "%.1f", it.cardioLoad) } ?: "—",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = IvoryTextPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { barFill },
                        color = statusColor,
                        trackColor = TrackDarkMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Text(
                text = coachingText,
                style = MaterialTheme.typography.bodySmall,
                color = IvoryTextPrimary.copy(alpha = 0.90f),
                lineHeight = 19.sp
            )

            Surface(
                color = TrackDarkMuted.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr("Daily Total", "Всего за день"),
                    style = MaterialTheme.typography.labelMedium,
                    color = IvoryTextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            val bpmUnit = tr("bpm", "уд/мин")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cardio != null) {
                    SummaryMetricRow(tr("Strain", "Напряжение (Strain)"), cardio.strain.toString())
                    HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                    SummaryMetricRow(tr("Tolerance", "Выносливость (Tolerance)"), cardio.tolerance.toString())
                    HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                }
                SummaryMetricRow(
                    tr("Cardio Load", "Кардионагрузка"),
                    cardio?.let { String.format(Locale.US, "%.1f", it.cardioLoad) } ?: "—"
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                SummaryMetricRow(
                    tr("Resting HR", "Пульс покоя"),
                    digest.restingHeartRateBpm?.let { "$it $bpmUnit" } ?: "—"
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                val hrRangeText = if (digest.minHeartRateBpm != null && digest.maxHeartRateBpm != null) {
                    "${digest.minHeartRateBpm}–${digest.maxHeartRateBpm} $bpmUnit"
                } else {
                    "—"
                }
                SummaryMetricRow(tr("HR Range", "Диапазон ЧСС"), hrRangeText)
            }
        }
    }
}

private data class CardioVisualSpec(
    val label: String,
    val color: Color,
    val coaching: String,
    val fillFraction: Float
)

@Composable
private fun SummaryMetricRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = IvoryTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = IvoryTextPrimary
        )
    }
}

// ---------------------------------------------------------------------------
// 4. Nightly Recharge Card — 12-segment horseshoe + twin needle dials
// ---------------------------------------------------------------------------
@Composable
private fun NightlyRechargeCard(
    nightlyRecharge: LifelogNightlyRecharge?
) {
    val lang = LocalAppLanguage.current
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("Nightly Recharge", "Ночная подзарядка"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            if (nightlyRecharge == null) {
                Text(
                    text = tr(
                        "Morning recovery data (block 0x5A) is not present in this day's dump. Your watch calculates Nightly Recharge after overnight sleep.",
                        "Утренние данные восстановления (блок 0x5A) ещё не поступили в этом дневном дампе. Часы рассчитывают Nightly Recharge после ночного сна."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
                return@Column
            }

            val litSegments = when (nightlyRecharge.rechargeStatusCode) {
                1 -> 2
                2 -> 4
                3 -> 6
                4 -> 8
                5 -> 10
                6 -> 12
                else -> 6
            }
            val rechargeTitle = when (nightlyRecharge.rechargeStatusCode) {
                1 -> tr("Very Poor", "Очень низкое")
                2 -> tr("Poor", "Низкое")
                3 -> tr("Compromised", "Компромиссное")
                4 -> tr("OK", "Хорошее")
                5 -> tr("Good", "Отличное")
                6 -> tr("Very Good", "Превосходное")
                else -> tr("No Status", nightlyRecharge.rechargeStatusLabelRu)
            }
            val rechargeColor = when (nightlyRecharge.rechargeStatusCode) {
                1, 2 -> KatanaGold
                3 -> EnmaRemViolet
                4, 5, 6 -> ZoroEmerald
                else -> IvoryTextPrimary
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp)
            ) {
                Canvas(modifier = Modifier.size(196.dp, 166.dp)) {
                    val segmentCount = 12
                    val startAngleDeg = 158f
                    val totalSweepDeg = 224f
                    val gapDeg = 3.6f
                    val segSweep = (totalSweepDeg - gapDeg * (segmentCount - 1)) / segmentCount

                    val outerStroke = 11.dp.toPx()
                    val innerGuideStroke = 2.dp.toPx()
                    val diameter = size.width - outerStroke - 8.dp.toPx()
                    val topLeft = Offset((size.width - diameter) / 2f, 10.dp.toPx())
                    val arcSize = Size(diameter, diameter)

                    val innerPad = 12.dp.toPx()
                    val innerTopLeft = Offset(topLeft.x + innerPad, topLeft.y + innerPad)
                    val innerSize = Size(diameter - innerPad * 2f, diameter - innerPad * 2f)

                    for (i in 0 until segmentCount) {
                        val segStart = startAngleDeg + i * (segSweep + gapDeg)
                        val segColor = when {
                            i < 4 -> KatanaGold
                            i < 8 -> EnmaRemViolet
                            else -> ZoroEmerald
                        }
                        val isLit = i < litSegments

                        drawArc(
                            color = if (isLit) segColor else TrackDarkMuted.copy(alpha = 0.65f),
                            startAngle = segStart,
                            sweepAngle = segSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = outerStroke, cap = StrokeCap.Butt)
                        )
                        drawArc(
                            color = segColor.copy(alpha = if (isLit) 0.95f else 0.42f),
                            startAngle = segStart,
                            sweepAngle = segSweep,
                            useCenter = false,
                            topLeft = innerTopLeft,
                            size = innerSize,
                            style = Stroke(width = innerGuideStroke, cap = StrokeCap.Butt)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 34.dp)
                ) {
                    MoonBoltIcon(tint = IvoryTextPrimary, modifier = Modifier.size(30.dp))
                    Text(
                        text = rechargeTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = rechargeColor
                    )
                }
            }

            val ansValue = nightlyRecharge.ansCharge?.let { LifelogDecoder.truncateToOneDecimal(it) } ?: 0f
            val ansNormalized = ((ansValue + 10f) / 20f).coerceIn(0f, 1f)
            val (ansTrend, ansStatusLabel, ansColor) = when (nightlyRecharge.ansStatusCode) {
                1 -> TrendDirection.DOWN to tr("Much below usual", "Намного ниже обычного") to KatanaGold
                2 -> TrendDirection.DOWN to tr("Below usual", "Ниже обычного") to KatanaGold
                3 -> TrendDirection.FLAT to tr("Usual", "Обычный") to EnmaRemViolet
                4 -> TrendDirection.UP to tr("Above usual", "Выше обычного") to ZoroEmerald
                5 -> TrendDirection.UP to tr("Much above usual", "Намного выше обычного") to ZoroEmerald
                else -> when {
                    ansValue <= -5f -> TrendDirection.DOWN to tr("Much below usual", "Намного ниже обычного") to KatanaGold
                    ansValue < -1.5f -> TrendDirection.DOWN to tr("Below usual", "Ниже обычного") to KatanaGold
                    ansValue <= 1.5f -> TrendDirection.FLAT to tr("Usual", "Обычный") to EnmaRemViolet
                    else -> TrendDirection.UP to tr("Above usual", "Выше обычного") to ZoroEmerald
                }
            }

            val sleepScore = nightlyRecharge.sleepScore ?: DEFAULT_SLEEP_BASELINE
            val sleepNormalized = (sleepScore.toFloat() / 100f).coerceIn(0f, 1f)
            val (sleepTrend, sleepStatusLabel, sleepColor) = when (nightlyRecharge.sleepChargeStatusCode) {
                1 -> TrendDirection.DOWN to tr("Much below usual", "Намного ниже обычного") to KatanaGold
                2 -> TrendDirection.DOWN to tr("Below usual", "Ниже обычного") to KatanaGold
                3 -> TrendDirection.FLAT to tr("Usual", "Обычный") to EnmaRemViolet
                4 -> TrendDirection.UP to tr("Above usual", "Выше обычного") to ZoroEmerald
                5 -> TrendDirection.UP to tr("Much above usual", "Намного выше обычного") to ZoroEmerald
                else -> when {
                    sleepScore < DEFAULT_SLEEP_BASELINE - 6 -> TrendDirection.DOWN to tr("Below usual", "Ниже обычного") to KatanaGold
                    sleepScore <= DEFAULT_SLEEP_BASELINE + 4 -> TrendDirection.FLAT to tr("Usual", "Обычный") to EnmaRemViolet
                    else -> TrendDirection.UP to tr("Above usual", "Выше обычного") to ZoroEmerald
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniNeedleDialColumn(
                    title = tr("ANS Status", "Статус ВНС"),
                    centerRefLabel = "0",
                    valueText = nightlyRecharge.ansCharge?.let {
                        LifelogDecoder.formatSignedOneDecimal(it)
                    } ?: "—",
                    needleFraction = ansNormalized,
                    trend = ansTrend,
                    trendLabel = ansStatusLabel,
                    accentColor = ansColor,
                    modifier = Modifier.weight(1f)
                )
                MiniNeedleDialColumn(
                    title = tr("Sleep Status", "Статус сна"),
                    centerRefLabel = tr("Usual: $DEFAULT_SLEEP_BASELINE", "Обычный: $DEFAULT_SLEEP_BASELINE"),
                    valueText = nightlyRecharge.sleepScore?.toString() ?: "—",
                    needleFraction = sleepNormalized,
                    trend = sleepTrend,
                    trendLabel = sleepStatusLabel,
                    accentColor = sleepColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                RecoveryBiometricPill(
                    label = tr("Sleep HR", "ЧСС во сне"),
                    value = nightlyRecharge.avgNightHeartRateBpm?.toString() ?: "—",
                    sub = nightlyRecharge.baselineHeartRateBpm?.let {
                        tr("usual $it", "норма $it")
                    } ?: tr("bpm", "уд/мин"),
                    accent = CrimsonSashRed,
                    modifier = Modifier.weight(1f)
                )
                RecoveryBiometricPill(
                    label = tr("HRV", "ВСР (HRV)"),
                    value = nightlyRecharge.hrvRmssdMs?.let { "$it ${tr("ms", "мс")}" } ?: "—",
                    sub = nightlyRecharge.baselineHrvMs?.let {
                        tr("usual $it ms", "норма $it мс")
                    } ?: "RMSSD",
                    accent = ZoroEmerald,
                    modifier = Modifier.weight(1f)
                )
                RecoveryBiometricPill(
                    label = tr("Breathing", "Дыхание"),
                    value = nightlyRecharge.breathingRate?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    sub = nightlyRecharge.baselineBreathingRate?.let {
                        String.format(Locale.US, "${tr("usual", "норма")} %.1f", it)
                    } ?: tr("/min", "/мин"),
                    accent = EnmaRemViolet,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = KatanaGoldBorder.copy(alpha = 0.45f))

            val (exerciseTip, energyTip) = buildDailyRecoveryAdvice(nightlyRecharge.rechargeStatusCode, lang)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr("Today's Tip", "Сегодняшний совет"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = KatanaGold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                ZoroInnerPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr("Exercise", "По упражнениям"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = IvoryTextPrimary
                        )
                        Text(
                            text = exerciseTip,
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryTextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tr("Energy management", "По регулированию уровней энергии"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = IvoryTextPrimary
                        )
                        Text(
                            text = energyTip,
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryTextSecondary
                        )
                    }
                }
            }
        }
    }
}

private enum class TrendDirection { UP, FLAT, DOWN }

private infix fun <A, B, C> Pair<A, B>.to(third: C): Triple<A, B, C> = Triple(first, second, third)

@Composable
private fun MiniNeedleDialColumn(
    title: String,
    centerRefLabel: String,
    valueText: String,
    needleFraction: Float,
    trend: TrendDirection,
    trendLabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = IvoryTextPrimary
        )
        Text(
            text = centerRefLabel,
            style = MaterialTheme.typography.labelSmall,
            color = IvoryTextSecondary
        )

        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier.size(116.dp, 68.dp)
        ) {
            Canvas(modifier = Modifier.size(116.dp, 68.dp)) {
                val trackStroke = 8.dp.toPx()
                val arcRadius = size.width * 0.44f
                val cx = size.width / 2f
                val cy = size.height * 0.92f
                val topLeft = Offset(cx - arcRadius, cy - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

                drawLine(
                    color = IvoryTextSecondary.copy(alpha = 0.7f),
                    start = Offset(cx, cy - arcRadius - 11.dp.toPx()),
                    end = Offset(cx, cy - arcRadius - 4.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawArc(
                    color = TrackDarkMuted,
                    startAngle = -145f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = trackStroke, cap = StrokeCap.Round)
                )

                val angleDeg = -145f + needleFraction.coerceIn(0f, 1f) * 110f
                val rad = angleDeg * (PI / 180.0)
                val innerR = arcRadius - 7.dp.toPx()
                val outerR = arcRadius + 6.dp.toPx()
                val p1 = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat())
                val p2 = Offset(cx + (cos(rad) * outerR).toFloat(), cy + (sin(rad) * outerR).toFloat())
                drawLine(
                    color = IvoryTextPrimary,
                    start = p1,
                    end = p2,
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = IvoryTextPrimary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        StepTrendArrowIcon(
            trend = trend,
            color = accentColor,
            modifier = Modifier.size(24.dp)
        )

        Text(
            text = trendLabel,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun StepTrendArrowIcon(
    trend: TrendDirection,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (trend) {
            TrendDirection.UP -> {
                val path = Path().apply {
                    moveTo(w * 0.18f, h * 0.78f)
                    lineTo(w * 0.54f, h * 0.78f)
                    lineTo(w * 0.54f, h * 0.24f)
                }
                val head = Path().apply {
                    moveTo(w * 0.34f, h * 0.42f)
                    lineTo(w * 0.54f, h * 0.22f)
                    lineTo(w * 0.74f, h * 0.42f)
                }
                drawPath(path, color = color, style = stroke)
                drawPath(head, color = color, style = stroke)
            }
            TrendDirection.DOWN -> {
                val path = Path().apply {
                    moveTo(w * 0.18f, h * 0.22f)
                    lineTo(w * 0.54f, h * 0.22f)
                    lineTo(w * 0.54f, h * 0.76f)
                }
                val head = Path().apply {
                    moveTo(w * 0.34f, h * 0.58f)
                    lineTo(w * 0.54f, h * 0.78f)
                    lineTo(w * 0.74f, h * 0.58f)
                }
                drawPath(path, color = color, style = stroke)
                drawPath(head, color = color, style = stroke)
            }
            TrendDirection.FLAT -> {
                drawLine(
                    color = color,
                    start = Offset(w * 0.16f, h * 0.50f),
                    end = Offset(w * 0.80f, h * 0.50f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val head = Path().apply {
                    moveTo(w * 0.62f, h * 0.32f)
                    lineTo(w * 0.82f, h * 0.50f)
                    lineTo(w * 0.62f, h * 0.68f)
                }
                drawPath(head, color = color, style = stroke)
            }
        }
    }
}

@Composable
private fun MoonBoltIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = tint,
            startAngle = 35f,
            sweepAngle = 235f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            style = stroke
        )
        val bolt = Path().apply {
            moveTo(w * 0.66f, h * 0.14f)
            lineTo(w * 0.50f, h * 0.44f)
            lineTo(w * 0.64f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.70f)
        }
        drawPath(bolt, color = KatanaGold, style = stroke)
    }
}

@Composable
private fun RecoveryBiometricPill(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    ZoroInnerPanel(modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = IvoryTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildDailyRecoveryAdvice(statusCode: Int?, lang: AppLanguage): Pair<String, String> = when (statusCode) {
    1, 2 -> lang.pick(
        "Light exercise, stretching, or rest will help speed up your recovery today.",
        "Лёгкая тренировка, растяжка или отдых ускорят ваше восстановление сегодня."
    ) to lang.pick(
        "Take short breaks during the day and aim to go to bed 30 minutes earlier than usual.",
        "Старайтесь делать короткие перерывы в течение дня и лечь спать на 30 минут раньше обычного."
    )
    3 -> lang.pick(
        "A moderate workout works best today; keep an eye on your heart rate during warm-up.",
        "Умеренная тренировка подойдёт лучше всего; прислушивайтесь к пульсу на разминке."
    ) to lang.pick(
        "Keep a steady pace throughout the day and avoid late caffeine for deeper recovery.",
        "Поддерживайте ровный темп дня и избегайте позднего кофеина для глубокого восстановления."
    )
    4, 5, 6 -> lang.pick(
        "Your body recovered well — today is a great day for a productive training session.",
        "Организм отлично восстановился — сегодня подходящий день для продуктивной тренировки."
    ) to lang.pick(
        "Maintain your regular sleep schedule and hydration to sustain high energy.",
        "Сохраняйте привычный режим сна и водный баланс, чтобы удержать высокий уровень энергии."
    )
    else -> lang.pick(
        "Start the day with comfortable activity and monitor your heart rate trends.",
        "Начните день с комфортной активности и отслеживайте динамику пульса."
    ) to lang.pick(
        "Consistent sleep helps your watch evaluate your personal recovery baseline more accurately.",
        "Регулярный сон помогает часам точнее оценивать ваш личный уровень восстановления."
    )
}

// ---------------------------------------------------------------------------
// 5. Sleep Card — Casio 4-Tier Stepped Hypnogram + Breakdown Table
// ---------------------------------------------------------------------------
@Composable
private fun SleepHypnogramCard(
    sleep: LifelogSleepSession?
) {
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("Sleep", "Сон"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            if (sleep == null) {
                Text(
                    text = tr(
                        "Sleep data (block 0x53) is not present in this dump — your watch records sleep stages after overnight wear (4h 30m+).",
                        "Блок сна (0x53) отсутствует в этом дампе — часы записывают фазы сна после ночного ношения (от 4 ч 30 мин)."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
                return@Column
            }

            val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
            val score = sleep.sleepScore
            val (sleepTrend, sleepStatusLabel, sleepColor) = when {
                score == null -> TrendDirection.FLAT to tr("No score", "Нет оценки") to IvoryTextSecondary
                score < DEFAULT_SLEEP_BASELINE - 6 -> TrendDirection.DOWN to tr("Below usual", "Ниже обычного") to KatanaGold
                score <= DEFAULT_SLEEP_BASELINE + 4 -> TrendDirection.FLAT to tr("Usual", "Обычный") to EnmaRemViolet
                else -> TrendDirection.UP to tr("Above usual", "Выше обычного") to ZoroEmerald
            }

            ZoroInnerPanel(
                borderColor = sleepColor.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("Sleep Status", "Статус сна"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvoryTextSecondary
                        )
                        Text(
                            text = score?.toString() ?: "—",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = IvoryTextPrimary
                        )
                    }
                    HorizontalDivider(color = TrackDarkMuted)
                    Row(
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StepTrendArrowIcon(
                            trend = sleepTrend,
                            color = sleepColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = sleepStatusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = sleepColor
                        )
                    }
                }
            }

            if (sleep.segments.isNotEmpty()) {
                val totalSeconds = sleep.segments
                    .maxOfOrNull { it.startOffsetSeconds + it.durationSeconds }
                    ?.coerceAtLeast(1L)
                    ?: sleep.segments.sumOf { it.durationSeconds }.coerceAtLeast(1L)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                ) {
                    val baselineY = size.height * 0.30f
                    val bandHeight = (size.height - baselineY - 6.dp.toPx()) / 3f
                    val remTop = baselineY
                    val lightTop = baselineY + bandHeight
                    val deepTop = baselineY + bandHeight * 2f

                    drawRect(
                        color = EnmaRemViolet.copy(alpha = 0.05f),
                        topLeft = Offset(0f, remTop),
                        size = Size(size.width, bandHeight)
                    )
                    drawRect(
                        color = EnmaLightSleepIndigo.copy(alpha = 0.06f),
                        topLeft = Offset(0f, lightTop),
                        size = Size(size.width, bandHeight)
                    )
                    drawRect(
                        color = EnmaDeepSleepTeal.copy(alpha = 0.05f),
                        topLeft = Offset(0f, deepTop),
                        size = Size(size.width, bandHeight)
                    )

                    var prevBottomEdgeY: Float? = null
                    var prevEndX = 0f

                    sleep.segments.forEach { seg ->
                        val xStart = (seg.startOffsetSeconds.toFloat() / totalSeconds.toFloat()) * size.width
                        val rawW = (seg.durationSeconds.toFloat() / totalSeconds.toFloat()) * size.width
                        val xEnd = (xStart + rawW).coerceAtMost(size.width)

                        when (seg.stage) {
                            LifelogSleepStageType.AWAKE -> {
                                val spikeW = rawW.coerceAtLeast(2.2.dp.toPx())
                                val spikeHeight = baselineY * 0.72f
                                drawRect(
                                    color = KatanaGold,
                                    topLeft = Offset(xStart, baselineY - spikeHeight),
                                    size = Size(spikeW, spikeHeight)
                                )
                                prevBottomEdgeY?.let { prevY ->
                                    drawLine(
                                        color = KatanaGold.copy(alpha = 0.65f),
                                        start = Offset(xStart, prevY),
                                        end = Offset(xStart, baselineY),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                                prevBottomEdgeY = baselineY
                            }

                            LifelogSleepStageType.REM -> {
                                drawRect(
                                    color = EnmaRemViolet,
                                    topLeft = Offset(xStart, remTop),
                                    size = Size(rawW.coerceAtLeast(1.5f), bandHeight)
                                )
                                prevBottomEdgeY?.let { prevY ->
                                    drawLine(
                                        color = EnmaRemViolet.copy(alpha = 0.85f),
                                        start = Offset(prevEndX, prevY),
                                        end = Offset(xStart, remTop + bandHeight / 2f),
                                        strokeWidth = 1.1.dp.toPx()
                                    )
                                }
                                prevBottomEdgeY = remTop + bandHeight / 2f
                            }

                            LifelogSleepStageType.LIGHT -> {
                                drawRect(
                                    color = EnmaLightSleepIndigo,
                                    topLeft = Offset(xStart, lightTop),
                                    size = Size(rawW.coerceAtLeast(1.5f), bandHeight)
                                )
                                prevBottomEdgeY?.let { prevY ->
                                    drawLine(
                                        color = EnmaLightSleepIndigo.copy(alpha = 0.85f),
                                        start = Offset(prevEndX, prevY),
                                        end = Offset(xStart, lightTop + bandHeight / 2f),
                                        strokeWidth = 1.1.dp.toPx()
                                    )
                                }
                                prevBottomEdgeY = lightTop + bandHeight / 2f
                            }

                            LifelogSleepStageType.DEEP -> {
                                drawRect(
                                    color = EnmaDeepSleepTeal,
                                    topLeft = Offset(xStart, deepTop),
                                    size = Size(rawW.coerceAtLeast(1.5f), bandHeight)
                                )
                                prevBottomEdgeY?.let { prevY ->
                                    drawLine(
                                        color = EnmaDeepSleepTeal.copy(alpha = 0.85f),
                                        start = Offset(prevEndX, prevY),
                                        end = Offset(xStart, deepTop + bandHeight / 2f),
                                        strokeWidth = 1.1.dp.toPx()
                                    )
                                }
                                prevBottomEdgeY = deepTop + bandHeight / 2f
                            }

                            LifelogSleepStageType.UNKNOWN -> {
                                drawRect(
                                    color = IvoryTextSecondary.copy(alpha = 0.35f),
                                    topLeft = Offset(xStart, lightTop),
                                    size = Size(rawW.coerceAtLeast(1.5f), bandHeight)
                                )
                            }
                        }
                        prevEndX = xEnd
                    }

                    drawLine(
                        color = IvoryTextPrimary.copy(alpha = 0.65f),
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = sleep.startLocalTime.format(timeFmt),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = sleep.endLocalTime.format(timeFmt),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = IvoryTextPrimary
                    )
                }
            }

            val totalMin = sleep.totalDurationMinutes.coerceAtLeast(1)
            val actualSleepMin = sleep.actualSleepMinutes.coerceIn(0, sleep.totalDurationMinutes)
            val awakePct = ((sleep.awakeMinutes * 100f) / totalMin).roundToInt()
            val actualPct = ((actualSleepMin * 100f) / totalMin).roundToInt()
            val remPct = ((sleep.remMinutes * 100f) / totalMin).roundToInt()
            val lightPct = ((sleep.lightMinutes * 100f) / totalMin).roundToInt()
            val deepPct = ((sleep.deepMinutes * 100f) / totalMin).roundToInt()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepBreakdownRow(
                    dotColor = null,
                    label = tr("Total sleep time", "Общее время сна"),
                    durationText = formatHoursColonMinutes(sleep.totalDurationMinutes),
                    percentText = "100%",
                    emphasize = true
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                SleepBreakdownRow(
                    dotColor = KatanaGold,
                    label = tr("Interrupted", "Прерывистый"),
                    durationText = formatHoursColonMinutes(sleep.awakeMinutes),
                    percentText = "$awakePct%"
                )
                Spacer(modifier = Modifier.height(4.dp))
                SleepBreakdownRow(
                    dotColor = null,
                    label = tr("Actual sleep time", "Фактическое время сна"),
                    durationText = formatHoursColonMinutes(actualSleepMin),
                    percentText = "$actualPct%",
                    emphasize = true
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                SleepBreakdownRow(
                    dotColor = EnmaRemViolet,
                    label = tr("REM", "БДГ"),
                    durationText = formatHoursColonMinutes(sleep.remMinutes),
                    percentText = "$remPct%"
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                SleepBreakdownRow(
                    dotColor = EnmaLightSleepIndigo,
                    label = tr("Light", "Лёгкий"),
                    durationText = formatHoursColonMinutes(sleep.lightMinutes),
                    percentText = "$lightPct%"
                )
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                SleepBreakdownRow(
                    dotColor = EnmaDeepSleepTeal,
                    label = tr("Deep", "Глубокий"),
                    durationText = formatHoursColonMinutes(sleep.deepMinutes),
                    percentText = "$deepPct%"
                )
            }

            Text(
                text = tr(
                    "Actual sleep time is calculated by subtracting interruptions from total sleep time.",
                    "Фактическое время сна рассчитывается путём вычитания времени прерываний сна из общего времени сна."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary
            )
        }
    }
}

@Composable
private fun SleepBreakdownRow(
    dotColor: Color?,
    label: String,
    durationText: String,
    percentText: String,
    emphasize: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasize) IvoryTextPrimary else IvoryTextPrimary.copy(alpha = 0.90f),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = durationText,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = IvoryTextPrimary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = percentText,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = IvoryTextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(42.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Formatters
// ---------------------------------------------------------------------------
private fun formatHoursColonMinutes(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return String.format(Locale.US, "%d:%02d", h, m)
}

private fun formatZoneDuration(totalSeconds: Long, lang: AppLanguage): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val hUnit = lang.pick("h", "ч")
    val mUnit = lang.pick("m", "м")
    val sUnit = lang.pick("s", "с")
    return when {
        hours > 0L -> String.format(Locale.US, "%d%s %02d%s", hours, hUnit, minutes, mUnit)
        minutes > 0L -> String.format(Locale.US, "%d%s %02d%s", minutes, mUnit, seconds, sUnit)
        else -> "$seconds$sUnit"
    }
}
