package com.ronykhan.smart.salary

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.modules.core.DeviceEventManagerModule
import kotlin.math.abs

/**
 * Lightweight built-in compass heading module.
 * Replaces the old react-native-compass-heading library so the release
 * build has one less native module to compile. Uses the rotation-vector
 * sensor when available, otherwise accelerometer + magnetometer.
 */
class CompassModule(reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext), SensorEventListener {

  private val sensorManager =
      reactContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val rotationSensor: Sensor? =
      sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
  private val accelSensor: Sensor? =
      sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
  private val magnetSensor: Sensor? =
      sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

  private var running = false
  private var minDegreeChange = 3f
  private var lastHeading = -1000f
  private val accelValues = FloatArray(3)
  private val magnetValues = FloatArray(3)
  private var hasAccel = false
  private var hasMagnet = false

  override fun getName(): String = "CompassHeading"

  @ReactMethod
  fun start(degreeUpdateRate: Double) {
    minDegreeChange = degreeUpdateRate.toFloat().coerceAtLeast(0f)
    if (running) return
    running = true
    lastHeading = -1000f
    if (rotationSensor != null) {
      sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
    } else {
      accelSensor?.let {
        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
      }
      magnetSensor?.let {
        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
      }
    }
  }

  @ReactMethod
  fun stop() {
    if (!running) return
    running = false
    sensorManager.unregisterListener(this)
  }

  // Required by NativeEventEmitter on Android.
  @ReactMethod
  fun addListener(eventName: String) {}

  @ReactMethod
  fun removeListeners(count: Int) {}

  override fun onSensorChanged(event: SensorEvent) {
    if (!running) return
    val heading: Float = when (event.sensor.type) {
      Sensor.TYPE_ROTATION_VECTOR -> {
        val rotationMatrix = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        val orientation = FloatArray(3)
        SensorManager.getOrientation(rotationMatrix, orientation)
        Math.toDegrees(orientation[0].toDouble()).toFloat()
      }
      Sensor.TYPE_ACCELEROMETER -> {
        System.arraycopy(event.values, 0, accelValues, 0, 3)
        hasAccel = true
        headingFromAccelMagnet() ?: return
      }
      Sensor.TYPE_MAGNETIC_FIELD -> {
        System.arraycopy(event.values, 0, magnetValues, 0, 3)
        hasMagnet = true
        headingFromAccelMagnet() ?: return
      }
      else -> return
    }
    val normalized = ((heading % 360f) + 360f) % 360f
    var diff = abs(normalized - lastHeading)
    if (diff > 180f) diff = 360f - diff
    if (diff < minDegreeChange) return
    lastHeading = normalized
    val params = Arguments.createMap()
    params.putDouble("heading", normalized.toDouble())
    reactApplicationContext
        .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
        .emit("CompassHeading", params)
  }

  private fun headingFromAccelMagnet(): Float? {
    if (!hasAccel || !hasMagnet) return null
    val rotationMatrix = FloatArray(9)
    val inclinationMatrix = FloatArray(9)
    val ok = SensorManager.getRotationMatrix(
        rotationMatrix, inclinationMatrix, accelValues, magnetValues)
    if (!ok) return null
    val orientation = FloatArray(3)
    SensorManager.getOrientation(rotationMatrix, orientation)
    return Math.toDegrees(orientation[0].toDouble()).toFloat()
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

  override fun invalidate() {
    stop()
    super.invalidate()
  }
}
