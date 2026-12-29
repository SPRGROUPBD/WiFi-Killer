package com.example.qibla

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.abs

data class QiblaSensorReading(
    val trueHeadingDegrees: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
    val isSensorAvailable: Boolean = true,
    val hasReading: Boolean = false,
    val usingRotationVector: Boolean = false
)

/**
 * Reads device compass heading via TYPE_ROTATION_VECTOR (preferred) or
 * TYPE_ACCELEROMETER + TYPE_MAGNETIC_FIELD fallback, applies display rotation
 * remapping via DisplayManager, and corrects magnetic declination to True North.
 */
class QiblaCompassSensor(
    context: Context,
    private val latitude: Double,
    private val longitude: Double,
    private val onReadingChanged: (QiblaSensorReading) -> Unit
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private val rotationVectorSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometerSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val gravityValues = FloatArray(3)
    private val magnetValues = FloatArray(3)

    private var hasGravity = false
    private var hasMagnet = false
    private var currentAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    private var smoothedHeading: Float? = null

    private val declinationDegrees: Float = runCatching {
        GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            0f,
            System.currentTimeMillis()
        ).declination
    }.getOrDefault(0f)

    val isAvailable: Boolean
        get() = rotationVectorSensor != null || (accelerometerSensor != null && magnetometerSensor != null)

    fun start() {
        val sm = sensorManager
        if (sm == null || !isAvailable) {
            onReadingChanged(QiblaSensorReading(isSensorAvailable = false))
            return
        }
        if (rotationVectorSensor != null) {
            sm.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometerSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            magnetometerSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        currentAccuracy = accuracy
        smoothedHeading?.let { h ->
            onReadingChanged(
                QiblaSensorReading(
                    trueHeadingDegrees = h,
                    accuracy = currentAccuracy,
                    isSensorAvailable = true,
                    hasReading = true,
                    usingRotationVector = rotationVectorSensor != null
                )
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                emitAzimuthFromMatrix(rotationMatrix, usingRotationVector = true)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lowPassFilter(event.values, gravityValues)
                hasGravity = true
                if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, magnetValues)) {
                    emitAzimuthFromMatrix(rotationMatrix, usingRotationVector = false)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lowPassFilter(event.values, magnetValues)
                hasMagnet = true
                if (hasGravity && SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, magnetValues)) {
                    emitAzimuthFromMatrix(rotationMatrix, usingRotationVector = false)
                }
            }
        }
    }

    private fun emitAzimuthFromMatrix(rawMatrix: FloatArray, usingRotationVector: Boolean) {
        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val (axisX, axisY) = when (rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rawMatrix, axisX, axisY, remappedMatrix)
        SensorManager.getOrientation(remappedMatrix, orientationAngles)

        val magneticDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        val trueDeg = QiblaMath.normalizeDegrees(magneticDeg + declinationDegrees)

        val prev = smoothedHeading
        val next = if (prev == null) {
            trueDeg
        } else {
            val delta = QiblaMath.shortestAngleDelta(prev, trueDeg)
            if (abs(delta) < 0.25f) prev else QiblaMath.normalizeDegrees(prev + delta * 0.18f)
        }
        smoothedHeading = next

        onReadingChanged(
            QiblaSensorReading(
                trueHeadingDegrees = next,
                accuracy = currentAccuracy,
                isSensorAvailable = true,
                hasReading = true,
                usingRotationVector = usingRotationVector
            )
        )
    }

    private fun lowPassFilter(input: FloatArray, output: FloatArray) {
        val alpha = 0.2f
        for (i in 0 until minOf(input.size, output.size)) {
            output[i] = output[i] + alpha * (input[i] - output[i])
        }
    }
}
