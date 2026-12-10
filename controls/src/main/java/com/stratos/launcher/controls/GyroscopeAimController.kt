package com.stratos.launcher.controls

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

class GyroscopeAimController(
    context: Context,
    private val inputRouter: InputRouter,
    private var sensitivity: Float = 1.0f
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var active = false
    private var lastTimestampNs: Long = 0L

    fun isAvailable(): Boolean = gyroscope != null

    fun setSensitivity(value: Float) {
        sensitivity = value.coerceIn(0.2f, 3.0f)
    }

    fun start() {
        if (active || gyroscope == null) return
        lastTimestampNs = 0L
        sensorManager.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME)
        active = true
    }

    fun stop() {
        if (!active) return
        sensorManager.unregisterListener(this)
        active = false
        lastTimestampNs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        if (lastTimestampNs == 0L) {
            lastTimestampNs = event.timestamp
            return
        }

        val dtSeconds = ((event.timestamp - lastTimestampNs) * 1e-9).coerceIn(0.001, 0.1)
        lastTimestampNs = event.timestamp

        // Landscape orientation mapping: X axis = yaw (horizontal), Y axis = pitch (vertical)
        val rawYaw = event.values[0]
        val rawPitch = event.values[1]
        val deadzone = 0.03f

        val yaw = if (abs(rawYaw) > deadzone) rawYaw else 0f
        val pitch = if (abs(rawPitch) > deadzone) rawPitch else 0f
        if (yaw == 0f && pitch == 0f) return

        val gain = 360.0 * sensitivity
        val dx = -yaw * dtSeconds * gain
        val dy = -pitch * dtSeconds * gain
        inputRouter.moveCursorBy(dx, dy)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
