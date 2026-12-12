package com.example.casiobortman.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.casiobortman.ble.LifelogDumpSummary
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.protocol.DecodedLifelogDump
import com.example.casiobortman.protocol.LifelogCardioStatus
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogHeartRateSample
import com.example.casiobortman.protocol.LifelogNightlyRecharge
import com.example.casiobortman.protocol.LifelogSleepSession
import com.example.casiobortman.protocol.LifelogSleepStageType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardTab(
    decodedDump: DecodedLifelogDump?,
    mergedDailyDigests: Map<LocalDate, LifelogDailyDigest>,
    mergedDumpCountByDate: Map<LocalDate, Int>,
    selectedDumpFileName: String?,
    selectedDate: LocalDate?,
    isDemoPreviewEnabled: Boolean,
    demoDecodedDump: DecodedLifelogDump?,
    savedDumps: List<LifelogDumpSummary>,
    transferState: LifelogTransferState,
    canSyncWatch: Boolean,
    onRefreshFromWatch: () -> Unit,
    onToggleDemoPreview: (Boolean) -> Unit,
    onSelectDump: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val activeDump = if (isDemoPreviewEnabled) demoDecodedDump else decodedDump
    val availableDates = if (isDemoPreviewEnabled) {
        activeDump?.days?.map { it.date }.orEmpty()
    } else {
        mergedDailyDigests.keys.toList().ifEmpty { activeDump?.days?.map { it.date }.orEmpty() }
    }
    val effectiveDate = if (isDemoPreviewEnabled) {
        activeDump?.days?.firstOrNull()?.date
    } else {
        selectedDate?.takeIf { it in availableDates } ?: availableDates.firstOrNull()
    }
    val activeDigest: LifelogDailyDigest? = if (isDemoPreviewEnabled) {
        activeDump?.days?.firstOrNull()
    } else {
        effectiveDate?.let { mergedDailyDigests[it] }
            ?: activeDump?.days?.firstOrNull { it.date == effectiveDate }
            ?: activeDump?.days?.firstOrNull()
    }
    val mergedCountForDay = if (isDemoPreviewEnabled) {
        0
    } else {
        effectiveDate?.let { mergedDumpCountByDate[it] } ?: 0
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isDemoPreviewEnabled) {
            DemoDataBanner(onExitDemo = { onToggleDemoPreview(false) })
        }

        DashboardSyncHeaderCard(
            decodedDump = activeDump,
            selectedDumpFileName = selectedDumpFileName,
            selectedDate = effectiveDate,
            availableDates = availableDates,
            mergedCountForDay = mergedCountForDay,
            isDemoPreviewEnabled = isDemoPreviewEnabled,
            savedDumps = savedDumps,
            transferState = transferState,
            canSyncWatch = canSyncWatch,
            onRefreshFromWatch = onRefreshFromWatch,
            onToggleDemoPreview = onToggleDemoPreview,
            onSelectDump = onSelectDump,
            onSelectDate = onSelectDate
        )

        if (activeDigest == null) {
            EmptyDashboardCard()
        } else {
            LifeLogSummaryCard(digest = activeDigest)
            HeartRateCard(digest = activeDigest)
            SleepCard(sleep = activeDigest.sleep)
            RecoveryCard(
                nightlyRecharge = activeDigest.nightlyRecharge,
                cardioStatus = activeDigest.cardioStatus
            )
            if (activeDump != null && activeDump.sections.isNotEmpty()) {
                DumpRecognizedSectionsCard(
                    decodedDump = activeDump,
                    isDemoPreview = isDemoPreviewEnabled
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun DemoDataBanner(onExitDemo: () -> Unit) {
    val accentColor = Color(0xFFE65100)
    Surface(
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "ДЕМО-ДАННЫЕ",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Синтетический бинарник DW-H5600, расшифрованный через LifelogDecoder (не сохраняется в дампы)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(onClick = onExitDemo) {
                Text("К реальным")
            }
        }
    }
}

@Composable
private fun DashboardSyncHeaderCard(
    decodedDump: DecodedLifelogDump?,
    selectedDumpFileName: String?,
    selectedDate: LocalDate?,
    availableDates: List<LocalDate>,
    mergedCountForDay: Int,
    isDemoPreviewEnabled: Boolean,
    savedDumps: List<LifelogDumpSummary>,
    transferState: LifelogTransferState,
    canSyncWatch: Boolean,
    onRefreshFromWatch: () -> Unit,
    onToggleDemoPreview: (Boolean) -> Unit,
    onSelectDump: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.getDefault())
    val timeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault())

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Дашборд здоровья",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isDemoPreviewEnabled -> "Режим предпросмотра (Сон 0x53 + Nightly Recharge 0x5A)"
                            decodedDump?.headerLocalTime != null ->
                                "Снимок часов: ${decodedDump.headerLocalTime.format(timeFormatter)} (UTC${formatTzOffset(decodedDump.timezoneOffsetMinutes)})"
                            else -> "Выберите дамп или скачайте данные с часов"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onRefreshFromWatch,
                    enabled = canSyncWatch
                ) {
                    Text(if (transferState.isRunning) "${transferState.progressPercent}%" else "Обновить с часов")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = isDemoPreviewEnabled,
                    onClick = { onToggleDemoPreview(!isDemoPreviewEnabled) },
                    label = { Text("Предпросмотр (Демо со сном)") }
                )
            }

            if (!isDemoPreviewEnabled && mergedCountForDay > 1 && selectedDate != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Склеено дампов за ${selectedDate.format(dateFormatter)}: $mergedCountForDay (утренний сон/восстановление и дневная активность объединены)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (transferState.isRunning) {
                LinearProgressIndicator(
                    progress = { (transferState.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = transferState.statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!isDemoPreviewEnabled && savedDumps.isNotEmpty()) {
                Text(
                    text = "Сохранённые дампы:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedDumps.take(8).forEach { dump ->
                        FilterChip(
                            selected = dump.fileName == selectedDumpFileName,
                            onClick = { onSelectDump(dump.fileName) },
                            label = {
                                Text(
                                    text = "${dump.fileName.removePrefix("lifelog_").removeSuffix(".bin")} (${dump.sizeBytes} Б)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (!isDemoPreviewEnabled && availableDates.size > 1) {
                Text(
                    text = "Дата:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableDates.forEach { date ->
                        FilterChip(
                            selected = date == selectedDate,
                            onClick = { onSelectDate(date) },
                            label = { Text(date.format(dateFormatter)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDashboardCard() {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Нет сохранённых дампов Lifelog",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Подключитесь к DW-H5600-1 на вкладке «Часы и Пейджер» и нажмите «Обновить с часов», чтобы расшифровать шаги, пульс, калории, сон и восстановление.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LifeLogSummaryCard(digest: LifelogDailyDigest) {
    val dateText = digest.date.format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.forLanguageTag("ru")))
    val barColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Журнал жизни — $dateText",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricTile(
                    label = "Шаги",
                    value = formatNumber(digest.totalSteps),
                    unit = "шаг.",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Калории",
                    value = formatNumber(digest.totalCaloriesKcal),
                    unit = "ккал",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Активность",
                    value = "${digest.activeMinutes}",
                    unit = "мин",
                    modifier = Modifier.weight(1f)
                )
            }

            // Hourly steps bar chart (native Compose Canvas)
            val maxHourlyStep = digest.hourlySteps.maxOrNull() ?: 0
            Text(
                text = if (maxHourlyStep > 0) {
                    "Почасовые шаги (макс. $maxHourlyStep / ч):"
                } else {
                    "Почасовые шаги (в 5-мин слотах этого окна: 0 шагов; итог дня из заголовка часов: ${formatNumber(digest.totalSteps)})"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val barCount = 24
                val gap = 4.dp.toPx()
                val totalGap = gap * (barCount - 1)
                val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
                val chartHeight = size.height - 8.dp.toPx()

                // Baseline
                drawLine(
                    color = gridColor,
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 1.dp.toPx()
                )

                val ceiling = maxOf(maxHourlyStep, 1)
                digest.hourlySteps.forEachIndexed { hour, steps ->
                    val x = hour * (barWidth + gap)
                    val ratio = steps.toFloat() / ceiling.toFloat()
                    val h = if (steps > 0) (chartHeight * ratio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                    drawRoundRect(
                        color = if (steps > 0) barColor else gridColor.copy(alpha = 0.45f),
                        topLeft = Offset(x, chartHeight - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Activity zones breakdown from Current/DailySummary sub-tag 0x62
            val nonZeroZones = digest.zoneDurations.filter { it.durationSeconds > 0L }
            if (nonZeroZones.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Распределение времени дня (блок 0x62):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val totalZoneSeconds = nonZeroZones.sumOf { it.durationSeconds }.coerceAtLeast(1L)
                nonZeroZones.forEach { zone ->
                    val fraction = (zone.durationSeconds.toFloat() / totalZoneSeconds.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = zone.labelRu,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = formatDuration(zone.durationSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeartRateCard(digest: LifelogDailyDigest) {
    val lineColor = Color(0xFFD32F2F)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Пульс (BPM)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricTile(
                    label = "Мин",
                    value = digest.minHeartRateBpm?.toString() ?: "—",
                    unit = "уд/м",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Средний",
                    value = digest.avgHeartRateBpm?.toString() ?: "—",
                    unit = "уд/м",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Макс",
                    value = digest.maxHeartRateBpm?.toString() ?: "—",
                    unit = "уд/м",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Покой",
                    value = digest.restingHeartRateBpm?.toString() ?: "—",
                    unit = "уд/м",
                    modifier = Modifier.weight(1f)
                )
            }

            val validSamples: List<LifelogHeartRateSample> =
                digest.heartRateSamples.filter { it.bpm != null }
            if (validSamples.isEmpty()) {
                Text(
                    text = if (digest.minHeartRateBpm != null || digest.maxHeartRateBpm != null) {
                        "Дневной диапазон взят из сводки часов (0x65/0x5e); в 2-минутных слотах этого окна новых замеров нет."
                    } else {
                        "Нет данных пульса за период"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
                Text(
                    text = "Временной ряд пульса (0x52, 2-мин слоты, замеров: ${validSamples.size}):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val allSlots = digest.heartRateSamples
                val minScale = ((digest.minHeartRateBpm ?: 40) - 10).coerceAtLeast(30)
                val maxScale = ((digest.maxHeartRateBpm ?: 140) + 10).coerceAtLeast(minScale + 20)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                ) {
                    val h = size.height - 12.dp.toPx()
                    val w = size.width
                    drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx())

                    val stepX = if (allSlots.size > 1) w / (allSlots.size - 1) else w / 2f
                    val path = Path()
                    var hasPrev = false

                    val drawDots = allSlots.size <= 30
                    allSlots.forEachIndexed { idx, sample ->
                        val bpm = sample.bpm ?: run {
                            hasPrev = false
                            return@forEachIndexed
                        }
                        val x = if (allSlots.size > 1) idx * stepX else w / 2f
                        val normY = ((bpm - minScale).toFloat() / (maxScale - minScale).toFloat()).coerceIn(0f, 1f)
                        val y = h - normY * (h - 8.dp.toPx())
                        if (!hasPrev) {
                            path.moveTo(x, y)
                            hasPrev = true
                        } else {
                            path.lineTo(x, y)
                        }
                        if (drawDots || validSamples.size == 1) {
                            drawCircle(
                                color = lineColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }
                    if (validSamples.size > 1) {
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = allSlots.first().localTime.format(timeFmt),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val summaryCaption = if (validSamples.size <= 3) {
                        validSamples.joinToString(", ") { "${it.localTime.format(timeFmt)}: ${it.bpm} BPM" }
                    } else {
                        "${validSamples.minOf { it.bpm!! }}–${validSamples.maxOf { it.bpm!! }} BPM"
                    }
                    Text(
                        text = summaryCaption,
                        style = MaterialTheme.typography.labelSmall,
                        color = lineColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = allSlots.last().localTime.format(timeFmt),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepCard(sleep: LifelogSleepSession?) {
    val deepColor = Color(0xFF1A237E)
    val lightColor = Color(0xFF42A5F5)
    val remColor = Color(0xFF7E57C2)
    val awakeColor = Color(0xFFFFA726)

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Сон (Sleep Plus Stages)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (sleep == null) {
                Text(
                    text = "Нет данных за период",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Блок сна (0x53) отсутствует в этом дампе — часы записывают анализ сна после ночного ношения (минимум 4 ч 30 мин).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Длительность",
                        value = "${sleep.totalDurationMinutes / 60}ч ${sleep.totalDurationMinutes % 60}м",
                        unit = "${sleep.startLocalTime.format(timeFmt)}–${sleep.endLocalTime.format(timeFmt)}",
                        modifier = Modifier.weight(1.4f)
                    )
                    MetricTile(
                        label = "Оценка сна",
                        value = sleep.sleepScore?.toString() ?: "—",
                        unit = "/ 100",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Sleep stage timeline bar (native Compose Canvas)
                if (sleep.segments.isNotEmpty()) {
                    val totalDuration = sleep.segments.sumOf { it.durationSeconds }.coerceAtLeast(1L)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        var x = 0f
                        sleep.segments.forEach { seg ->
                            val segWidth = (seg.durationSeconds.toFloat() / totalDuration.toFloat()) * size.width
                            val color = when (seg.stage) {
                                LifelogSleepStageType.DEEP -> deepColor
                                LifelogSleepStageType.LIGHT -> lightColor
                                LifelogSleepStageType.REM -> remColor
                                LifelogSleepStageType.AWAKE -> awakeColor
                                LifelogSleepStageType.UNKNOWN -> Color.Gray
                            }
                            drawRect(color = color, topLeft = Offset(x, 0f), size = Size(segWidth, size.height))
                            x += segWidth
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = sleep.startLocalTime.format(timeFmt),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${sleep.segments.size} фаз сна",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = sleep.endLocalTime.format(timeFmt),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StageLegendItem("Глубокий", "${sleep.deepMinutes}м", deepColor)
                    StageLegendItem("Лёгкий", "${sleep.lightMinutes}м", lightColor)
                    StageLegendItem("REM", "${sleep.remMinutes}м", remColor)
                    StageLegendItem("Пробужд.", "${sleep.awakeMinutes}м", awakeColor)
                }
            }
        }
    }
}

@Composable
private fun RecoveryCard(
    nightlyRecharge: LifelogNightlyRecharge?,
    cardioStatus: LifelogCardioStatus?
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Восстановление (Nightly Recharge / ВНС)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (nightlyRecharge == null) {
                Text(
                    text = "Нет данных за период",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Блок Nightly Recharge (0x5A) отсутствует в этом дампе — для расчёта ВНС/ВСР требуется минимум 2 ночи сна с часами.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Статус",
                        value = nightlyRecharge.rechargeStatusLabelRu,
                        unit = nightlyRecharge.ansStatusLabelRu,
                        modifier = Modifier.weight(1.3f)
                    )
                    MetricTile(
                        label = "Заряд ВНС",
                        value = nightlyRecharge.ansCharge?.let { String.format(Locale.US, "%+.1f", it) } ?: "—",
                        unit = "ANS",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Ночной пульс",
                        value = nightlyRecharge.avgNightHeartRateBpm?.toString() ?: "—",
                        unit = nightlyRecharge.baselineHeartRateBpm?.let { "уд/м (норма $it)" } ?: "уд/м",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "ВСР (HRV)",
                        value = nightlyRecharge.hrvRmssdMs?.toString() ?: "—",
                        unit = nightlyRecharge.baselineHrvMs?.let { "мс (норма $it)" } ?: "мс",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Дыхание",
                        value = nightlyRecharge.breathingRate?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                        unit = nightlyRecharge.baselineBreathingRate?.let { String.format(Locale.US, "вд/м (%.1f)", it) } ?: "вд/м",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (cardioStatus != null) {
                HorizontalDivider()
                Text(
                    text = "Кардионагрузка (блок 0x5B):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "Статус",
                        value = cardioStatus.statusLabelRu,
                        unit = String.format(Locale.US, "нагр. %.1f", cardioStatus.cardioLoad),
                        modifier = Modifier.weight(1.5f)
                    )
                    MetricTile(
                        label = "Напряжение",
                        value = "${cardioStatus.strain}",
                        unit = "strain",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Устойчив.",
                        value = "${cardioStatus.tolerance}",
                        unit = "tolerance",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DumpRecognizedSectionsCard(
    decodedDump: DecodedLifelogDump,
    isDemoPreview: Boolean = false
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isDemoPreview) {
                    "Распознанные секции демо-пакета (${decodedDump.totalBytes} Б, вер. ${decodedDump.formatVersion})"
                } else {
                    "Распознанные секции дампа (${decodedDump.totalBytes} Б, вер. ${decodedDump.formatVersion})"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            decodedDump.sections.forEach { sec ->
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = sec.tagName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${sec.totalLength} Б",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = sec.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StageLegendItem(label: String, duration: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall)
            Text(
                text = duration,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun formatNumber(value: Int): String = String.format(Locale.forLanguageTag("ru"), "%,d", value)

private fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> String.format(Locale.US, "%dч %02dм", hours, minutes)
        minutes > 0L -> String.format(Locale.US, "%dм %02dс", minutes, seconds)
        else -> "${seconds}с"
    }
}

private fun formatTzOffset(offsetMinutes: Int): String {
    val sign = if (offsetMinutes >= 0) "+" else "-"
    val absMin = kotlin.math.abs(offsetMinutes)
    val h = absMin / 60
    val m = absMin % 60
    return if (m == 0) "$sign$h" else String.format(Locale.US, "%s%d:%02d", sign, h, m)
}
