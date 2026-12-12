package com.example.casiobortman.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.WorkoutHrPoint
import com.example.casiobortman.protocol.WorkoutHrZone
import com.example.casiobortman.protocol.WorkoutLap
import com.example.casiobortman.protocol.WorkoutSportType
import com.example.casiobortman.ui.theme.CrimsonSashRed
import com.example.casiobortman.ui.theme.EnmaDeepSleepTeal
import com.example.casiobortman.ui.theme.EnmaRemViolet
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.TrackDarkMuted
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroFrostedCardElevated
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class WorkoutDetailSubtab(
    val titleEn: String,
    val titleRu: String
) {
    SUMMARY("Summary", "Сводка"),
    HR_GRAPH("HR Graph", "График ЧСС"),
    LAPS("Laps", "Круги");

    fun title(lang: AppLanguage): String = lang.pick(titleEn, titleRu)
}

fun workoutSportAccentColor(sportType: WorkoutSportType): Color = when (sportType) {
    WorkoutSportType.GYM_WORKOUT -> CrimsonSashRed
    WorkoutSportType.RUNNING -> ZoroEmerald
    WorkoutSportType.WALKING -> EnmaDeepSleepTeal
    WorkoutSportType.INTERVAL_TIMER -> KatanaGold
    WorkoutSportType.OTHER -> EnmaRemViolet
}

fun hrZoneAccentColor(zone: Int): Color = when (zone) {
    5 -> CrimsonSashRed
    4 -> Color(0xFFFF9A3D)
    3 -> ZoroEmerald
    2 -> Color(0xFF4BA3FF)
    else -> Color(0xFF8C9BB0)
}

@Composable
fun WorkoutSportIcon(
    sportType: WorkoutSportType,
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (sportType) {
            WorkoutSportType.GYM_WORKOUT -> {
                drawLine(tint, Offset(w * 0.14f, h * 0.30f), Offset(w * 0.86f, h * 0.30f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.16f), Offset(w * 0.18f, h * 0.44f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.16f), Offset(w * 0.82f, h * 0.44f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.50f, h * 0.46f))
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.50f, h * 0.78f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.78f), Offset(w * 0.36f, h * 0.94f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.78f), Offset(w * 0.64f, h * 0.94f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            }

            WorkoutSportType.RUNNING -> {
                drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.62f, h * 0.18f))
                val body = Path().apply {
                    moveTo(w * 0.32f, h * 0.42f)
                    lineTo(w * 0.54f, h * 0.34f)
                    lineTo(w * 0.76f, h * 0.44f)
                    moveTo(w * 0.54f, h * 0.34f)
                    lineTo(w * 0.46f, h * 0.62f)
                    lineTo(w * 0.24f, h * 0.84f)
                    moveTo(w * 0.46f, h * 0.62f)
                    lineTo(w * 0.68f, h * 0.72f)
                    lineTo(w * 0.74f, h * 0.92f)
                }
                drawPath(body, color = tint, style = stroke)
            }

            WorkoutSportType.WALKING -> {
                drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.52f, h * 0.18f))
                val body = Path().apply {
                    moveTo(w * 0.50f, h * 0.30f)
                    lineTo(w * 0.46f, h * 0.60f)
                    lineTo(w * 0.34f, h * 0.90f)
                    moveTo(w * 0.46f, h * 0.60f)
                    lineTo(w * 0.64f, h * 0.90f)
                    moveTo(w * 0.34f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.36f)
                    lineTo(w * 0.68f, h * 0.52f)
                }
                drawPath(body, color = tint, style = stroke)
            }

            WorkoutSportType.INTERVAL_TIMER -> {
                drawLine(tint, Offset(w * 0.40f, h * 0.12f), Offset(w * 0.60f, h * 0.12f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.50f, h * 0.56f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.66f, h * 0.40f), strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
            }

            WorkoutSportType.OTHER -> {
                val wave = Path().apply {
                    moveTo(w * 0.08f, h * 0.54f)
                    lineTo(w * 0.30f, h * 0.54f)
                    lineTo(w * 0.42f, h * 0.20f)
                    lineTo(w * 0.56f, h * 0.82f)
                    lineTo(w * 0.68f, h * 0.44f)
                    lineTo(w * 0.92f, h * 0.44f)
                }
                drawPath(wave, color = tint, style = stroke)
            }
        }
    }
}

/**
 * Full-screen Zoro glassmorphic workout detail modal with 3 subtabs:
 * 1. Summary (Duration/Energy, HR Max/Avg/Min, 5 HR Zones, Cardio Load gauge, Energy Sources donut)
 * 2. HR Graph (Interactive continuous HR curve with dashed average line, cursor & scrubber)
 * 3. Laps (Lap split table with color-coded HR zone badges)
 */
@Composable
fun WorkoutDetailSheet(
    workout: DecodedWorkout,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    var selectedTabIndex by remember(workout.workoutUid) { mutableIntStateOf(0) }
    val activeSubtab = WorkoutDetailSubtab.entries[selectedTabIndex]
    val sportAccent = workoutSportAccentColor(workout.sportType)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD9070B12),
                            Color(0xC2090F1A),
                            Color(0xE6070B12)
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        color = sportAccent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, sportAccent.copy(alpha = 0.60f)),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            WorkoutSportIcon(
                                sportType = workout.sportType,
                                tint = sportAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedWorkoutTitle(workout, lang),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = IvoryTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${localizedSportBadge(workout.sportType, lang)} • ${formatLocalizedWorkoutTimestamp(workout, lang)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = ZoroFrostedCardElevated,
                        border = BorderStroke(1.dp, KatanaGoldBorder),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "✕",
                                color = IvoryTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                WorkoutDetailSubtabBar(
                    selectedIndex = selectedTabIndex,
                    onSelectIndex = { selectedTabIndex = it }
                )

                HorizontalDivider(color = KatanaGoldBorder.copy(alpha = 0.35f))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (activeSubtab) {
                        WorkoutDetailSubtab.SUMMARY -> WorkoutSummarySubtab(workout = workout)
                        WorkoutDetailSubtab.HR_GRAPH -> WorkoutHrGraphSubtab(workout = workout)
                        WorkoutDetailSubtab.LAPS -> WorkoutLapsSubtab(workout = workout)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutDetailSubtabBar(
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WorkoutDetailSubtab.entries.forEachIndexed { idx, tab ->
            val selected = idx == selectedIndex
            val accent = if (selected) ZoroEmerald else IvoryTextSecondary
            Surface(
                color = if (selected) ZoroEmerald.copy(alpha = 0.16f) else ZoroFrostedSurfaceInner,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) ZoroEmerald.copy(alpha = 0.70f) else KatanaGoldBorder.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectIndex(idx) }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                ) {
                    SubtabVectorIcon(tab = tab, tint = accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = tab.title(lang),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) IvoryTextPrimary else IvoryTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtabVectorIcon(
    tab: WorkoutDetailSubtab,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            WorkoutDetailSubtab.SUMMARY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.12f),
                    size = Size(w * 0.64f, h * 0.78f),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = stroke
                )
                drawLine(tint, Offset(w * 0.32f, h * 0.38f), Offset(w * 0.68f, h * 0.38f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.56f), Offset(w * 0.68f, h * 0.56f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.74f), Offset(w * 0.54f, h * 0.74f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            }

            WorkoutDetailSubtab.HR_GRAPH -> {
                drawLine(tint, Offset(w * 0.12f, h * 0.84f), Offset(w * 0.88f, h * 0.84f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.12f, h * 0.16f), Offset(w * 0.12f, h * 0.84f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                val curve = Path().apply {
                    moveTo(w * 0.18f, h * 0.68f)
                    lineTo(w * 0.38f, h * 0.42f)
                    lineTo(w * 0.56f, h * 0.58f)
                    lineTo(w * 0.82f, h * 0.24f)
                }
                drawPath(curve, color = tint, style = stroke)
            }

            WorkoutDetailSubtab.LAPS -> {
                drawLine(tint, Offset(w * 0.40f, h * 0.10f), Offset(w * 0.60f, h * 0.10f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.50f, h * 0.56f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.66f, h * 0.40f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

// ===========================================================================
// SUBTAB 1: SUMMARY
// ===========================================================================
@Composable
private fun WorkoutSummarySubtab(workout: DecodedWorkout) {
    val lang = LocalAppLanguage.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ZoroGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SummaryStatTile(
                        label = tr("Duration", "Время"),
                        value = ActivityLog3515Decoder.formatDurationCasio(workout.durationSeconds),
                        unit = null,
                        accent = ZoroEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        label = tr("Energy", "Энергия"),
                        value = workout.caloriesKcal.toString(),
                        unit = "kcal",
                        accent = KatanaGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (workout.distanceMeters != null || workout.avgPaceSecPerKm != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        workout.distanceMeters?.let { meters ->
                            SummaryStatTile(
                                label = tr("Distance", "Дистанция"),
                                value = String.format(Locale.US, "%.2f", meters / 1000.0),
                                unit = tr("km", "км"),
                                accent = EnmaDeepSleepTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        workout.avgPaceSecPerKm?.let { pace ->
                            val paceUnit = tr("/km", "/км")
                            val rawPace = formatLocalizedPace(pace, lang).removeSuffix(" $paceUnit")
                            SummaryStatTile(
                                label = tr("Avg Pace", "Средний темп"),
                                value = rawPace,
                                unit = paceUnit,
                                accent = EnmaRemViolet,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (workout.avgCadenceSpm != null || workout.steps != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        workout.avgCadenceSpm?.let { cad ->
                            SummaryStatTile(
                                label = tr("Cadence", "Каденс"),
                                value = cad.toString(),
                                unit = tr("spm", "шаг/мин"),
                                accent = ZoroEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        workout.steps?.let { steps ->
                            SummaryStatTile(
                                label = tr("Steps", "Шаги"),
                                value = steps.toString(),
                                unit = tr("steps", "шаг."),
                                accent = KatanaGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        ZoroGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr("Heart Rate (HR)", "Частота сердцебиения (ЧСС)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
                HrSummaryMetricRow(tr("Max heart rate", "Макс. сердечный ритм"), workout.hrMaxBpm, CrimsonSashRed)
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                HrSummaryMetricRow(tr("Avg heart rate", "Средний сердечный ритм"), workout.hrAvgBpm, KatanaGold)
                HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.7f))
                HrSummaryMetricRow(tr("Min heart rate", "Мин. сердечный ритм"), workout.hrMinBpm, ZoroEmerald)
            }
        }

        if (workout.hrZones.isNotEmpty()) {
            WorkoutHrZonesCard(zones = workout.hrZones, totalDurationSeconds = workout.durationSeconds)
        }

        WorkoutCardioLoadGaugeCard(
            cardioLoad = workout.cardioLoad,
            statusLabel = localizedWorkoutCardioStatus(workout.cardioLoadStatus, lang)
        )

        WorkoutEnergySourcesCard(
            caloriesKcal = workout.caloriesKcal,
            carbsPct = workout.carbsPct,
            fatPct = workout.fatPct,
            proteinPct = workout.proteinPct
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    unit: String?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    ZoroInnerPanel(modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = IvoryTextSecondary
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = IvoryTextPrimary
                )
                if (unit != null) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = IvoryTextSecondary,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HrSummaryMetricRow(
    label: String,
    bpm: Int?,
    accent: Color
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
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = IvoryTextPrimary.copy(alpha = 0.92f)
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = bpm?.toString() ?: "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = IvoryTextPrimary
            )
            Text(
                text = "bpm",
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun WorkoutHrZonesCard(
    zones: List<WorkoutHrZone>,
    totalDurationSeconds: Int
) {
    val lang = LocalAppLanguage.current
    val maxZoneSec = zones.maxOfOrNull { it.durationSeconds }
        ?.coerceAtLeast(1)
        ?: totalDurationSeconds.coerceAtLeast(1)

    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = tr("Time in Heart Rate Zones", "Время в зонах сердечного ритма"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            zones.sortedByDescending { it.zone }.forEach { zone ->
                val accent = hrZoneAccentColor(zone.zone)
                val rangeText = if (zone.maxBpm != null) {
                    "${zone.minBpm} - ${zone.maxBpm} bpm"
                } else {
                    "${zone.minBpm} - bpm"
                }
                val barFraction = if (totalDurationSeconds > 0) {
                    (zone.durationSeconds.toFloat() / totalDurationSeconds.toFloat()).coerceIn(0f, 1f)
                } else {
                    (zone.durationSeconds.toFloat() / maxZoneSec.toFloat()).coerceIn(0f, 1f)
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = rangeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary
                    )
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
                                text = localizedHrZoneLabel(zone, lang),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = IvoryTextPrimary
                            )
                            if (zone.isTarget) {
                                Surface(
                                    color = ZoroFrostedSurfaceInner,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, KatanaGoldBorder)
                                ) {
                                    Text(
                                        text = tr("TARGET", "ЦЕЛЬ"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = KatanaGold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = ActivityLog3515Decoder.formatDurationCasio(zone.durationSeconds),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (zone.durationSeconds > 0) IvoryTextPrimary else IvoryTextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(TrackDarkMuted)
                    ) {
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barFraction.coerceAtLeast(0.03f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutCardioLoadGaugeCard(
    cardioLoad: Int?,
    statusLabel: String?
) {
    val loadValue = cardioLoad ?: 0
    val normalized = (loadValue.toFloat() / 160f).coerceIn(0f, 1f)
    val gaugeColor = when {
        loadValue <= 25 -> CrimsonSashRed
        loadValue <= 55 -> KatanaGold
        loadValue <= 95 -> ZoroEmerald
        loadValue <= 140 -> Color(0xFFFF9A3D)
        else -> CrimsonSashRed
    }

    ZoroGlassCard {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = tr("Cardio Load", "Кардионагрузка"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp, 118.dp)
            ) {
                Canvas(modifier = Modifier.size(152.dp)) {
                    val strokeW = 10.dp.toPx()
                    val pad = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    val topLeft = Offset(pad, pad)

                    drawArc(
                        color = TrackDarkMuted,
                        startAngle = 160f,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    if (cardioLoad != null && loadValue > 0) {
                        drawArc(
                            color = gaugeColor,
                            startAngle = 160f,
                            sweepAngle = (normalized * 220f).coerceAtLeast(18f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }

                Text(
                    text = cardioLoad?.toString() ?: "—",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = IvoryTextPrimary,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            Text(
                text = statusLabel ?: tr("No rating", "Нет оценки"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (cardioLoad != null) IvoryTextPrimary else IvoryTextSecondary
            )
        }
    }
}

@Composable
private fun WorkoutEnergySourcesCard(
    caloriesKcal: Int,
    carbsPct: Int?,
    fatPct: Int?,
    proteinPct: Int?
) {
    val carbs = carbsPct?.coerceIn(0, 100)
    val fat = fatPct?.coerceIn(0, 100)
    val protein = proteinPct?.coerceIn(0, 100)
    val hasBreakdown = carbs != null || fat != null || protein != null

    val carbsColor = KatanaGold
    val proteinColor = EnmaRemViolet

    ZoroGlassCard {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = tr("Energy Expenditure", "Расход энергии"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(136.dp)
            ) {
                Canvas(modifier = Modifier.size(136.dp)) {
                    val strokeW = 10.dp.toPx()
                    val pad = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    val topLeft = Offset(pad, pad)

                    drawArc(
                        color = TrackDarkMuted,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW)
                    )

                    if (hasBreakdown) {
                        val cVal = (carbs ?: 0).toFloat()
                        val fVal = (fat ?: 0).toFloat()
                        val pVal = (protein ?: 0).toFloat()
                        val total = (cVal + fVal + pVal).coerceAtLeast(1f)
                        var startAngle = -90f

                        val segments = listOf(
                            cVal to carbsColor,
                            fVal to ZoroEmerald,
                            pVal to proteinColor
                        )
                        segments.forEach { (v, col) ->
                            if (v > 0f) {
                                val sweep = (v / total) * 360f
                                drawArc(
                                    color = col,
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                    } else if (caloriesKcal > 0) {
                        drawArc(
                            color = KatanaGold,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = caloriesKcal.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = "kcal",
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary
                    )
                }
            }

            if (hasBreakdown) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EnergySourceLegendRow(tr("Carbs", "Углеводы"), carbs, carbsColor)
                    HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.6f))
                    EnergySourceLegendRow(tr("Fat", "Жиры"), fat, ZoroEmerald)
                    HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.6f))
                    EnergySourceLegendRow(tr("Protein", "Белки"), protein, proteinColor)
                }
            } else {
                Text(
                    text = tr(
                        "Energy source breakdown (Carbs / Fat / Protein) is unavailable in this dump",
                        "Разбивка источников энергии (Углеводы / Жиры / Белки) недоступна в этом дампе"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = IvoryTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun EnergySourceLegendRow(label: String, pct: Int?, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = IvoryTextPrimary
            )
        }
        Text(
            text = pct?.let { "$it%" } ?: "—",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = IvoryTextPrimary
        )
    }
}

// ===========================================================================
// SUBTAB 2: HR GRAPH (Interactive HR Curve + Vertical Cursor + Scrubber)
// ===========================================================================
@Composable
private fun WorkoutHrGraphSubtab(workout: DecodedWorkout) {
    val points = workout.hrTimeline
    val totalDurationSec = maxOf(
        workout.durationSeconds,
        points.maxOfOrNull { it.offsetSeconds } ?: 0
    ).coerceAtLeast(1)

    var cursorFraction by remember(workout.workoutUid) { mutableFloatStateOf(0.5f) }
    val cursorSeconds = (cursorFraction * totalDurationSec).roundToInt().coerceIn(0, totalDurationSec)
    val activePoint: WorkoutHrPoint? = remember(points, cursorSeconds) {
        if (points.isEmpty()) null
        else points.minByOrNull { abs(it.offsetSeconds - cursorSeconds) }
    }

    val minBpmRaw = points.minOfOrNull { it.bpm } ?: workout.hrMinBpm ?: 60
    val maxBpmRaw = points.maxOfOrNull { it.bpm } ?: workout.hrMaxBpm ?: 160
    val avgBpm = workout.hrAvgBpm
        ?: if (points.isNotEmpty()) points.map { it.bpm }.average().roundToInt() else null

    val minScale = (minBpmRaw - 10).coerceAtLeast(35)
    val maxScale = (maxBpmRaw + 12).coerceAtLeast(minScale + 30)
    val activeZone = ActivityLog3515Decoder.zoneForBpm(activePoint?.bpm, workout.profileMaxHrBpm)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ZoroGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(CrimsonSashRed)
                    )
                    Column {
                        Text(
                            text = tr("HR", "ЧСС"),
                            style = MaterialTheme.typography.labelMedium,
                            color = IvoryTextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activePoint?.bpm?.toString() ?: workout.hrAvgBpm?.toString() ?: "—",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = IvoryTextPrimary
                            )
                            if (activePoint != null) {
                                HrZoneMiniBadge(zone = activeZone)
                            }
                        }
                        Text(
                            text = "bpm",
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(54.dp)
                        .background(KatanaGoldBorder.copy(alpha = 0.45f))
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp)
                ) {
                    Text(
                        text = tr("Time", "Время"),
                        style = MaterialTheme.typography.labelMedium,
                        color = IvoryTextSecondary
                    )
                    Text(
                        text = ActivityLog3515Decoder.formatDurationCasio(
                            activePoint?.offsetSeconds ?: cursorSeconds
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = IvoryTextPrimary
                    )
                    avgBpm?.let { avg ->
                        Text(
                            text = tr("Avg $avg bpm", "Сред. $avg bpm"),
                            style = MaterialTheme.typography.labelSmall,
                            color = KatanaGold
                        )
                    }
                }
            }
        }

        ZoroGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (points.size < 2) {
                    Text(
                        text = tr(
                            "No HR time-series curve (cat=31) was recorded in this dump.",
                            "В этом дампе нет поминутной/посекундной кривой ЧСС (cat=31)."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(220.dp)
                                .pointerInput(totalDurationSec) {
                                    detectTapGestures { offset ->
                                        if (size.width > 0) {
                                            cursorFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                                .pointerInput(totalDurationSec) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        if (size.width > 0) {
                                            cursorFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                        ) {
                            val topPad = 12.dp.toPx()
                            val bottomPad = 10.dp.toPx()
                            val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            val chartBottom = size.height - bottomPad

                            fun xForSec(sec: Int): Float =
                                (sec.toFloat() / totalDurationSec.toFloat()).coerceIn(0f, 1f) * size.width

                            fun yForBpm(bpm: Int): Float {
                                val norm = ((bpm - minScale).toFloat() / (maxScale - minScale).toFloat()).coerceIn(0f, 1f)
                                return chartBottom - norm * chartHeight
                            }

                            for (i in 0..3) {
                                val gy = topPad + chartHeight * (i / 3f)
                                drawLine(
                                    color = TrackDarkMuted.copy(alpha = 0.55f),
                                    start = Offset(0f, gy),
                                    end = Offset(size.width, gy),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            for (i in 0..4) {
                                val gx = size.width * (i / 4f)
                                drawLine(
                                    color = TrackDarkMuted.copy(alpha = 0.30f),
                                    start = Offset(gx, topPad),
                                    end = Offset(gx, chartBottom),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            val linePath = Path()
                            val fillPath = Path()
                            points.forEachIndexed { idx, pt ->
                                val px = xForSec(pt.offsetSeconds)
                                val py = yForBpm(pt.bpm)
                                if (idx == 0) {
                                    linePath.moveTo(px, py)
                                    fillPath.moveTo(px, chartBottom)
                                    fillPath.lineTo(px, py)
                                } else {
                                    linePath.lineTo(px, py)
                                    fillPath.lineTo(px, py)
                                }
                            }
                            fillPath.lineTo(xForSec(points.last().offsetSeconds), chartBottom)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        CrimsonSashRed.copy(alpha = 0.28f),
                                        Color.Transparent
                                    ),
                                    startY = topPad,
                                    endY = chartBottom
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = CrimsonSashRed,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            if (avgBpm != null) {
                                val avgY = yForBpm(avgBpm)
                                drawLine(
                                    color = IvoryTextPrimary.copy(alpha = 0.72f),
                                    start = Offset(0f, avgY),
                                    end = Offset(size.width, avgY),
                                    strokeWidth = 1.3.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                )
                            }

                            val cursorX = activePoint?.let { xForSec(it.offsetSeconds) }
                                ?: (cursorFraction * size.width)
                            drawLine(
                                color = KatanaGold,
                                start = Offset(cursorX, topPad - 4.dp.toPx()),
                                end = Offset(cursorX, chartBottom + 4.dp.toPx()),
                                strokeWidth = 2.dp.toPx()
                            )
                            activePoint?.let { pt ->
                                val dotY = yForBpm(pt.bpm)
                                drawCircle(
                                    color = KatanaGold.copy(alpha = 0.30f),
                                    radius = 9.dp.toPx(),
                                    center = Offset(cursorX, dotY)
                                )
                                drawCircle(
                                    color = IvoryTextPrimary,
                                    radius = 4.5.dp.toPx(),
                                    center = Offset(cursorX, dotY)
                                )
                                drawCircle(
                                    color = CrimsonSashRed,
                                    radius = 2.5.dp.toPx(),
                                    center = Offset(cursorX, dotY)
                                )
                            }
                        }

                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .height(220.dp)
                                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text(
                                text = "$maxScale",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = IvoryTextSecondary
                            )
                            Text(
                                text = "${(minScale + maxScale) / 2}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = IvoryTextSecondary
                            )
                            Text(
                                text = "$minScale",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = IvoryTextSecondary
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "0:00'00\"",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = IvoryTextSecondary
                        )
                        Text(
                            text = ActivityLog3515Decoder.formatDurationFullHms(
                                activePoint?.offsetSeconds ?: cursorSeconds
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = KatanaGold
                        )
                        Text(
                            text = ActivityLog3515Decoder.formatDurationFullHms(totalDurationSec),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = IvoryTextSecondary
                        )
                    }

                    val stepDelta = (10f / totalDurationSec.toFloat()).coerceIn(0.01f, 0.10f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ScrubberStepButton(
                            symbol = "−",
                            onClick = { cursorFraction = (cursorFraction - stepDelta).coerceIn(0f, 1f) }
                        )
                        Slider(
                            value = cursorFraction,
                            onValueChange = { cursorFraction = it.coerceIn(0f, 1f) },
                            colors = SliderDefaults.colors(
                                thumbColor = KatanaGold,
                                activeTrackColor = CrimsonSashRed,
                                inactiveTrackColor = TrackDarkMuted
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        ScrubberStepButton(
                            symbol = "+",
                            onClick = { cursorFraction = (cursorFraction + stepDelta).coerceIn(0f, 1f) }
                        )
                    }

                    Text(
                        text = tr(
                            "Drag across the chart or slider to inspect exact heart rate at any moment (${points.size} pts)",
                            "Проведите пальцем по графику или ползунку, чтобы посмотреть точный пульс в любой момент (${points.size} точек)"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrubberStepButton(
    symbol: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = ZoroFrostedSurfaceInner,
        border = BorderStroke(1.dp, KatanaGoldBorder),
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )
        }
    }
}

// ===========================================================================
// SUBTAB 3: LAPS (Laps Table with Zone Badges)
// ===========================================================================
@Composable
private fun WorkoutLapsSubtab(workout: DecodedWorkout) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ZoroGlassCard(contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "#",
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary,
                        modifier = Modifier.width(26.dp)
                    )
                    Text(
                        text = tr("Time", "Время"),
                        style = MaterialTheme.typography.labelSmall,
                        color = IvoryTextSecondary,
                        modifier = Modifier.weight(1.1f)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Max HR", "Макс. ЧСС"),
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                        Text(
                            text = "bpm",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = IvoryTextSecondary.copy(alpha = 0.7f)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Avg HR", "Средний ЧСС"),
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                        Text(
                            text = "bpm",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = IvoryTextSecondary.copy(alpha = 0.7f)
                        )
                    }
                }

                HorizontalDivider(color = KatanaGoldBorder.copy(alpha = 0.45f))

                if (workout.laps.isEmpty()) {
                    Text(
                        text = tr("No lap splits recorded", "Отсечки кругов отсутствуют"),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    workout.laps.forEachIndexed { idx, lap ->
                        LapTableRow(
                            lap = lap,
                            profileMaxHr = workout.profileMaxHrBpm
                        )
                        if (idx + 1 < workout.laps.size) {
                            HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.65f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LapTableRow(
    lap: WorkoutLap,
    profileMaxHr: Int
) {
    val lang = LocalAppLanguage.current
    val maxZone = ActivityLog3515Decoder.zoneForBpm(lap.maxHrBpm, profileMaxHr)
    val avgZone = ActivityLog3515Decoder.zoneForBpm(lap.avgHrBpm, profileMaxHr)

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = lap.lapNumber.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = IvoryTextSecondary,
                modifier = Modifier.width(26.dp)
            )
            Text(
                text = ActivityLog3515Decoder.formatDurationCasio(lap.durationSeconds),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = IvoryTextPrimary,
                modifier = Modifier.weight(1.1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (lap.maxHrBpm != null) {
                    HrZoneMiniBadge(zone = maxZone)
                    Text(
                        text = lap.maxHrBpm.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = IvoryTextPrimary
                    )
                } else {
                    Text(text = "—", color = IvoryTextSecondary)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (lap.avgHrBpm != null) {
                    HrZoneMiniBadge(zone = avgZone)
                    Text(
                        text = lap.avgHrBpm.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = IvoryTextPrimary
                    )
                } else {
                    Text(text = "—", color = IvoryTextSecondary)
                }
            }
        }

        if (lap.distanceMeters != null || lap.avgPaceSecPerKm != null) {
            val distUnit = tr("km", "км")
            val pacePrefix = tr("pace", "темп")
            val parts = buildList {
                lap.distanceMeters?.let { add(String.format(Locale.US, "%.2f %s", it / 1000.0, distUnit)) }
                lap.avgPaceSecPerKm?.let { add("$pacePrefix ${formatLocalizedPace(it, lang)}") }
            }
            Text(
                text = parts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = ZoroEmerald,
                modifier = Modifier.padding(start = 26.dp)
            )
        }
    }
}

@Composable
private fun HrZoneMiniBadge(zone: Int) {
    val accent = hrZoneAccentColor(zone)
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.3.dp, accent),
        modifier = Modifier.size(22.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = zone.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}
