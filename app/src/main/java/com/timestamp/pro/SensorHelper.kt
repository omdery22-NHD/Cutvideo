package com.timestamp.pro

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import kotlin.math.sqrt

class SensorHelper(context: Context) : SensorEventListener {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    var lat = -6.3949
    var lon = 107.4687
    var speedKmh = 0f

    private val locListener = LocationListener { loc: Location ->
        lat = loc.latitude
        lon = loc.longitude
        if (loc.hasSpeed()) speedKmh = loc.speed * 3.6f
    }

    @SuppressLint("MissingPermission")
    fun start() {
        runCatching {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 1f, locListener)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        runCatching { locationManager.removeUpdates(locListener) }
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val mag = sqrt(
            event.values[0] * event.values[0] +
                event.values[1] * event.values[1] +
                event.values[2] * event.values[2]
        )
        val linear = kotlin.math.abs(mag - 9.81f)
        speedKmh = if (linear > 0.6f) (linear * 2.1f).coerceAtMost(90f) else 0f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
