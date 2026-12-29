package com.example.ui.screens

import android.Manifest
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.db.AppLanguage
import com.example.i18n.UiText
import com.example.prayer.CityPreset
import com.example.prayer.PrayerTimeEngine
import com.example.qibla.QiblaCompassSensor
import com.example.qibla.QiblaMath
import com.example.qibla.QiblaSensorReading
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
    state: MainUiState,
    onSelectCity: (CityPreset) -> Unit,
    onFetchGps: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI

    val lat = state.settings.latitude
    val lon = state.settings.longitude

    val qiblaBearing = remember(lat, lon) { QiblaMath.qiblaBearingDegrees(lat, lon) }
    val distanceKm = remember(lat, lon) { QiblaMath.distanceToKaabaKm(lat, lon) }
    val cardinal = remember(qiblaBearing, isBn) { QiblaMath.cardinalLabel(qiblaBearing, isBn) }

    var reading by remember { mutableStateOf(QiblaSensorReading()) }
    var continuousHeading by remember { mutableFloatStateOf(0f) }
    var wasAligned by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var citySearch by remember { mutableStateOf("") }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onFetchGps()
    }

    DisposableEffect(context, lifecycleOwner, lat, lon) {
        val sensor = QiblaCompassSensor(
            context = context,
            latitude = lat,
            longitude = lon
        ) { next ->
            val delta = QiblaMath.shortestAngleDelta(
                QiblaMath.normalizeDegrees(continuousHeading),
                next.trueHeadingDegrees
            )
            continuousHeading += delta
            reading = next
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> sensor.start()
                Lifecycle.Event.ON_PAUSE -> sensor.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            sensor.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensor.stop()
        }
    }

    val animatedHeading by animateFloatAsState(
        targetValue = continuousHeading,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "qibla_heading"
    )

    val isAligned = reading.isSensorAvailable &&
        reading.hasReading &&
        QiblaMath.isAligned(reading.trueHeadingDegrees, qiblaBearing.toFloat(), toleranceDeg = 5f)

    LaunchedEffect(isAligned) {
        if (isAligned && !wasAligned) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasAligned = isAligned
    }

    val ringColor by animateColorAsState(
        targetValue = if (isAligned) {
            Color(0xFFD97706)
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "qibla_ring_color"
    )

    val turnDelta = remember(reading.trueHeadingDegrees, qiblaBearing) {
        QiblaMath.shortestAngleDelta(reading.trueHeadingDegrees, qiblaBearing.toFloat())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Explore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.qiblaTitle, style = MaterialTheme.typography.headlineSmall)
                }
                if (isAligned) {
                    StatusPill(
                        label = if (isBn) "সঠিক দিক" else "Aligned",
                        containerColor = Color(0xFFFEF3C7),
                        contentColor = Color(0xFF78350F),
                        icon = Icons.Default.CheckCircle,
                        modifier = Modifier.testTag("qibla_aligned_badge")
                    )
                }
            }
        }

        if (state.isLocationBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // Compass Card
        item {
            SectionCard(
                modifier = Modifier.widthIn(max = 640.dp),
                borderColor = ringColor.copy(alpha = if (isAligned) 0.9f else 0.4f)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Instruction banner
                    val guidanceText = when {
                        !reading.isSensorAvailable -> if (isBn) {
                            "এই ডিভাইসে কম্পাস সেন্সর নেই। নিচের কিবলা কোণ দেখে দিক নির্ণয় করুন।"
                        } else {
                            "Compass sensor unavailable on this device. Use the Qibla bearing angle below."
                        }
                        !reading.hasReading -> if (isBn) {
                            "ফোনটি সমতল রাখুন এবং কিবলা খুঁজতে ধীরে ধীরে ঘোরান..."
                        } else {
                            "Hold your phone flat and rotate slowly to locate the Qibla..."
                        }
                        isAligned -> if (isBn) {
                            "মাশাআল্লাহ! আপনার ফোনটি সরাসরি পবিত্র কাবা শরীফের দিকে রয়েছে।"
                        } else {
                            "Aligned! Your phone is facing the Holy Kaaba."
                        }
                        turnDelta > 0f -> if (isBn) {
                            "ডানদিকে ${turnDelta.roundToInt()}° ঘোরান"
                        } else {
                            "Turn right ${turnDelta.roundToInt()}°"
                        }
                        else -> if (isBn) {
                            "বামদিকে ${(-turnDelta).roundToInt()}° ঘোরান"
                        } else {
                            "Turn left ${(-turnDelta).roundToInt()}°"
                        }
                    }

                    Text(
                        text = guidanceText,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isAligned) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("qibla_guidance_text")
                    )

                    // Interactive Compass Dial
                    val dialRotation = if (reading.isSensorAvailable && reading.hasReading) {
                        -animatedHeading
                    } else {
                        0f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .widthIn(max = 310.dp)
                            .aspectRatio(1f)
                            .testTag("qibla_compass_dial"),
                        contentAlignment = Alignment.Center
                    ) {
                        QiblaCompassDial(
                            dialRotationDegrees = dialRotation,
                            qiblaBearingDegrees = qiblaBearing.toFloat(),
                            isAligned = isAligned,
                            isBengali = isBn,
                            primaryColor = ringColor,
                            onSurfaceColor = MaterialTheme.colorScheme.onSurface,
                            surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant,
                            backgroundCircleColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            goldColor = Color(0xFFD97706)
                        )
                    }

                    // 3 Key Metrics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompassMetric(
                            label = if (isBn) "কিবলা কোণ" else "Qibla Angle",
                            value = "${qiblaBearing.roundToInt()}° $cardinal"
                        )
                        CompassMetric(
                            label = if (isBn) "বর্তমান দিক" else "Heading",
                            value = if (reading.isSensorAvailable && reading.hasReading) {
                                "${reading.trueHeadingDegrees.roundToInt()}°"
                            } else {
                                "--°"
                            }
                        )
                        CompassMetric(
                            label = if (isBn) "মক্কার দূরত্ব" else "Distance",
                            value = "${distanceKm.roundToInt()} km"
                        )
                    }
                }
            }
        }

        // Sensor Accuracy & Calibration Notice
        if (reading.isSensorAvailable && reading.hasReading &&
            (reading.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                reading.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        ) {
            item {
                SectionCard(
                    modifier = Modifier.widthIn(max = 640.dp),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBn) "কম্পাস ক্যালিব্রেট করুন" else "Calibrate Compass",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBn) {
                                    "সঠিক দিক পেতে ফোনটি বাতাসে ৮ (∞) আকারে কয়েকবার ঘোরান এবং ধাতব বস্তু থেকে দূরে রাখুন।"
                                } else {
                                    "Wave your phone in a figure-8 motion and move away from magnets or metal cases."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // Location Card (GPS / City Selector)
        item {
            SectionCard(modifier = Modifier.widthIn(max = 640.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = state.settings.locationName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${String.format("%.4f", lat)}, ${String.format("%.4f", lon)} • ${if (isBn) "ট্রু নর্থ সমন্বিত" else "True North adjusted"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            },
                            enabled = !state.isLocationBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("qibla_gps_button")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "GPS অবস্থান" else "Use GPS")
                        }
                        OutlinedButton(
                            onClick = { showCityPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("qibla_city_picker_button")
                        ) {
                            Text(strings.selectCity)
                        }
                    }
                }
            }
        }
    }

    if (showCityPicker) {
        val filtered = remember(citySearch) {
            PrayerTimeEngine.PRESET_CITIES.filter {
                citySearch.isBlank() ||
                    it.name.contains(citySearch, ignoreCase = true) ||
                    it.bnName.contains(citySearch, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            title = { Text(strings.selectCity) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = citySearch,
                        onValueChange = { citySearch = it },
                        label = { Text(if (isBn) "শহর খুঁজুন" else "Search city") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(filtered) { city ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectCity(city)
                                        showCityPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBn) city.bnName else city.name,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPicker = false }) {
                    Text(if (isBn) "বন্ধ" else "Close")
                }
            }
        )
    }
}

@Composable
private fun CompassMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QiblaCompassDial(
    dialRotationDegrees: Float,
    qiblaBearingDegrees: Float,
    isAligned: Boolean,
    isBengali: Boolean,
    primaryColor: Color,
    onSurfaceColor: Color,
    surfaceVariantColor: Color,
    backgroundCircleColor: Color,
    goldColor: Color
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRingRadius = radius * 0.90f
        val tickOuter = outerRingRadius - 6f

        // Background glow when aligned
        drawCircle(
            color = if (isAligned) goldColor.copy(alpha = 0.16f) else backgroundCircleColor,
            radius = outerRingRadius,
            center = center
        )

        // Outer ring
        drawCircle(
            color = primaryColor,
            radius = outerRingRadius,
            center = center,
            style = Stroke(width = if (isAligned) 8f else 5f)
        )

        // Fixed top phone-heading pointer triangle
        val pointerPath = Path().apply {
            moveTo(center.x, center.y - outerRingRadius - 22f)
            lineTo(center.x - 14f, center.y - outerRingRadius + 4f)
            lineTo(center.x + 14f, center.y - outerRingRadius + 4f)
            close()
        }
        drawPath(path = pointerPath, color = if (isAligned) goldColor else primaryColor)

        // Rotating compass rose
        rotate(degrees = dialRotationDegrees, pivot = center) {
            // Degree tick marks
            for (deg in 0 until 360 step 5) {
                val isMajor = deg % 30 == 0
                val isCardinal = deg % 90 == 0
                val len = when {
                    isCardinal -> 22f
                    isMajor -> 15f
                    else -> 8f
                }
                val rad = Math.toRadians((deg - 90).toDouble())
                val start = Offset(
                    x = center.x + cos(rad).toFloat() * (tickOuter - len),
                    y = center.y + sin(rad).toFloat() * (tickOuter - len)
                )
                val end = Offset(
                    x = center.x + cos(rad).toFloat() * tickOuter,
                    y = center.y + sin(rad).toFloat() * tickOuter
                )
                drawLine(
                    color = when {
                        deg == 0 -> Color(0xFFDC2626)
                        isCardinal -> primaryColor
                        isMajor -> onSurfaceColor.copy(alpha = 0.65f)
                        else -> surfaceVariantColor
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (isCardinal) 4.5f else if (isMajor) 2.5f else 1.5f,
                    cap = StrokeCap.Round
                )
            }

            // Cardinal letters
            val textPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = radius * 0.12f
                isFakeBoldText = true
            }
            val labelRadius = tickOuter - 46f
            val cardinals = if (isBengali) {
                listOf("উ" to 0f, "পূ" to 90f, "দ" to 180f, "প" to 270f)
            } else {
                listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)
            }
            cardinals.forEach { (label, deg) ->
                val rad = Math.toRadians((deg - 90).toDouble())
                val lx = center.x + cos(rad).toFloat() * labelRadius
                val ly = center.y + sin(rad).toFloat() * labelRadius + textPaint.textSize * 0.35f
                textPaint.color = if (deg == 0f) {
                    android.graphics.Color.rgb(220, 38, 38)
                } else {
                    android.graphics.Color.argb(
                        (onSurfaceColor.alpha * 255).toInt(),
                        (onSurfaceColor.red * 255).toInt(),
                        (onSurfaceColor.green * 255).toInt(),
                        (onSurfaceColor.blue * 255).toInt()
                    )
                }
                drawContext.canvas.nativeCanvas.drawText(label, lx, ly, textPaint)
            }

            // Qibla needle locked to Qibla bearing relative to True North
            rotate(degrees = qiblaBearingDegrees, pivot = center) {
                val needleLen = outerRingRadius * 0.72f
                // Needle shaft
                drawLine(
                    color = goldColor,
                    start = Offset(center.x, center.y + needleLen * 0.22f),
                    end = Offset(center.x, center.y - needleLen),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
                // Arrow head
                val headPath = Path().apply {
                    moveTo(center.x, center.y - needleLen - 18f)
                    lineTo(center.x - 16f, center.y - needleLen + 14f)
                    lineTo(center.x + 16f, center.y - needleLen + 14f)
                    close()
                }
                drawPath(path = headPath, color = goldColor)

                // Stylized Kaaba marker near outer edge
                val kaabaSize = radius * 0.14f
                val kaabaTopLeft = Offset(
                    x = center.x - kaabaSize / 2f,
                    y = center.y - outerRingRadius + 30f
                )
                drawRoundRect(
                    color = Color(0xFF111827),
                    topLeft = kaabaTopLeft,
                    size = Size(kaabaSize, kaabaSize),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                // Gold Kiswah band across Kaaba icon
                drawRect(
                    color = Color(0xFFFBBF24),
                    topLeft = Offset(kaabaTopLeft.x, kaabaTopLeft.y + kaabaSize * 0.26f),
                    size = Size(kaabaSize, kaabaSize * 0.16f)
                )
            }
        }

        // Center hub
        drawCircle(
            color = primaryColor,
            radius = 12f,
            center = center
        )
        drawCircle(
            color = Color.White,
            radius = 5f,
            center = center
        )
    }
}
