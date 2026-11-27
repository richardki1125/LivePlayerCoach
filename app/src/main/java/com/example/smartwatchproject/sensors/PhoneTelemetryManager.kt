package com.example.smartwatchproject.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class PhoneTelemetryManager(
    private val context: Context,
    private val onFreshLocation: (() -> Unit)? = null
) {
    companion object {
        private const val TAG = "PhoneTelemetry"
        private const val GPS_MIN_TIME_MS = 500L
        private const val MAX_ACCURACY_FOR_MEASUREMENT_M = 45f
        private const val MIN_SPEED_MPS = 0.40f // ~1.4 km/h (lassú séta is mérhető)
        private const val MOTION_WINDOW_MS = 3_500L
        private const val LINEAR_ACCEL_THRESHOLD = 0.28f // m/s^2 (kézben tartott séta ~0.4-2.5, asztalon <0.1)
        private const val STATIONARY_SPEED_RESET_MS = 3_500L
        private const val GPS_PRIORITY_WINDOW_MS = 6_000L
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var gpsListener: LocationListener? = null
    private var fallbackListener: LocationListener? = null
    private var motionListener: SensorEventListener? = null
    private var hasMotionSensor = false
    @Volatile
    private var lastPhysicalMotionMs = 0L

    private var originLocation: Location? = null
    private var anchorLocation: Location? = null
    private var hasAccurateOrigin = false
    private var lastGpsProviderFixMs = 0L
    private var lastAcceptedFixMs = 0L
    private var fixCounter = 0
    private var smoothedLat: Double? = null
    private var smoothedLon: Double? = null
    private var isTracking = false
    private var heartRateJob: Job? = null
    private var freshnessJob: Job? = null

    private val _heartRate = MutableStateFlow<Int?>(null)
    val heartRate: StateFlow<Int?> = _heartRate.asStateFlow()
    private val _speedKmh = MutableStateFlow(0f)
    val speedKmh: StateFlow<Float> = _speedKmh.asStateFlow()
    private val _pitchX = MutableStateFlow(0.5)
    val pitchX: StateFlow<Double> = _pitchX.asStateFlow()
    private val _pitchY = MutableStateFlow(0.5)
    val pitchY: StateFlow<Double> = _pitchY.asStateFlow()
    private val _distanceMeters = MutableStateFlow(0f)
    val distanceMeters: StateFlow<Float> = _distanceMeters.asStateFlow()
    private val _latitude = MutableStateFlow<Double?>(null)
    val latitude: StateFlow<Double?> = _latitude.asStateFlow()
    private val _longitude = MutableStateFlow<Double?>(null)
    val longitude: StateFlow<Double?> = _longitude.asStateFlow()
    private val _accuracyMeters = MutableStateFlow<Float?>(null)
    val accuracyMeters: StateFlow<Float?> = _accuracyMeters.asStateFlow()
    private val _hasLocationData = MutableStateFlow(false)
    val hasLocationData: StateFlow<Boolean> = _hasLocationData.asStateFlow()
    private val _status = MutableStateFlow("A játékos mód indításra vár.")
    val status: StateFlow<String> = _status.asStateFlow()

    fun start() {
        stop()
        isTracking = true
        originLocation = null
        anchorLocation = null
        hasAccurateOrigin = false
        lastGpsProviderFixMs = 0L
        lastAcceptedFixMs = 0L
        lastPhysicalMotionMs = 0L
        fixCounter = 0
        smoothedLat = null
        smoothedLon = null
        _heartRate.value = null
        _speedKmh.value = 0f
        _pitchX.value = 0.5
        _pitchY.value = 0.5
        _distanceMeters.value = 0f
        _latitude.value = null
        _longitude.value = null
        _accuracyMeters.value = null
        _hasLocationData.value = false
        _status.value = "GPS műholdak keresése..."

        startMotionSensor()
        startLocationUpdates()
        startSimulatedHeartRate()

        freshnessJob = scope.launch {
            while (isActive) {
                delay(1_500L)
                val now = System.currentTimeMillis()
                val movingPhysically = isPhysicallyMoving(now)
                if (hasMotionSensor && !movingPhysically && _speedKmh.value > 0f) {
                    _speedKmh.value = 0f
                }
                if (lastAcceptedFixMs > 0) {
                    val elapsed = now - lastAcceptedFixMs
                    val accText = _accuracyMeters.value?.let { "±${it.toInt()}m" } ?: "--"
                    val motionText = if (movingPhysically) "Mozgás" else "Állás"
                    if (elapsed >= STATIONARY_SPEED_RESET_MS && !movingPhysically) {
                        _speedKmh.value = 0f
                    }
                    _status.value = "GPS ($accText) • $motionText • Fix #$fixCounter"
                }
            }
        }
    }

    fun stop() {
        isTracking = false
        heartRateJob?.cancel()
        heartRateJob = null
        freshnessJob?.cancel()
        freshnessJob = null
        stopMotionSensor()
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        gpsListener?.let { listener ->
            runCatching { lm?.removeUpdates(listener) }
        }
        fallbackListener?.let { listener ->
            runCatching { lm?.removeUpdates(listener) }
        }
        gpsListener = null
        fallbackListener = null
    }

    fun resetSessionDistance() {
        _distanceMeters.value = 0f
        _speedKmh.value = 0f
        originLocation = anchorLocation
    }

    private fun isPhysicallyMoving(nowMs: Long): Boolean {
        return lastPhysicalMotionMs > 0L && (nowMs - lastPhysicalMotionMs) <= MOTION_WINDOW_MS
    }

    private fun startMotionSensor() {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val linearAccel = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val accelFallback = if (linearAccel == null) sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
        val sensor = linearAccel ?: accelFallback ?: return

        hasMotionSensor = true
        var filteredGravity = 9.81f
        var consecutiveHits = 0

        motionListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt(x * x + y * y + z * z)
                val linearMag = if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                    magnitude
                } else {
                    filteredGravity = 0.88f * filteredGravity + 0.12f * magnitude
                    abs(magnitude - filteredGravity)
                }

                if (linearMag >= LINEAR_ACCEL_THRESHOLD) {
                    consecutiveHits++
                    // 2 egymást követő minta vagy erősebb (>0.55) elmozdulás -> valódi séta/mozgás
                    if (consecutiveHits >= 2 || linearMag >= 0.55f) {
                        lastPhysicalMotionMs = System.currentTimeMillis()
                    }
                } else {
                    consecutiveHits = 0
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(motionListener, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopMotionSensor() {
        val listener = motionListener ?: return
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sensorManager?.unregisterListener(listener)
        motionListener = null
        hasMotionSensor = false
    }

    private fun startSimulatedHeartRate() {
        // Csak a pulzus van generálva, mert a telefon nem tud pulzust mérni
        heartRateJob = scope.launch {
            var counter = 0
            while (isActive && isTracking) {
                counter++
                val variation = (kotlin.math.sin(counter * 0.2) * 20 + Random.nextInt(-3, 4)).toInt()
                _heartRate.value = (120 + variation).coerceIn(85, 185)
                delay(1_000L)
            }
        }
    }

    private fun handleLocationUpdate(
        location: Location,
        fromPrimaryGps: Boolean,
        isSeededLastKnown: Boolean = false
    ) {
        if (!isTracking) return

        val now = System.currentTimeMillis()
        // Ha a dedikált GPS_PROVIDER az elmúlt 6 mp-ben adott jelet, a fallback providert teljesen eldobunk (nulla ping-pong!)
        if (!fromPrimaryGps && !isSeededLastKnown && lastGpsProviderFixMs > 0L &&
            now - lastGpsProviderFixMs < GPS_PRIORITY_WINDOW_MS
        ) {
            return
        }
        if (fromPrimaryGps && !isSeededLastKnown) {
            lastGpsProviderFixMs = now
        }

        val accuracy = if (location.hasAccuracy() && location.accuracy > 0f) location.accuracy else 20f
        val isTooCoarse = accuracy > MAX_ACCURACY_FOR_MEASUREMENT_M

        if (!isSeededLastKnown) {
            fixCounter++
        }

        // Első fix (vagy az első pontos <18m GPS fix egy pontatlan kezdés után): origó rögzítése 0 m-rel
        val isAccurateNow = accuracy <= 18f
        if (originLocation == null || anchorLocation == null || (!hasAccurateOrigin && isAccurateNow)) {
            originLocation = location
            anchorLocation = location
            hasAccurateOrigin = isAccurateNow
            smoothedLat = location.latitude
            smoothedLon = location.longitude
            _latitude.value = location.latitude
            _longitude.value = location.longitude
            _accuracyMeters.value = accuracy
            _pitchX.value = 0.5
            _pitchY.value = 0.5
            _speedKmh.value = 0f
            _hasLocationData.value = true
            _status.value = "GPS (±${accuracy.toInt()}m) • Rögzítve • Fix #$fixCounter"
            lastAcceptedFixMs = now
            onFreshLocation?.invoke()
            return
        }

        if (isSeededLastKnown) return

        val prevAnchor = anchorLocation!!
        val distanceFromAnchor = prevAnchor.distanceTo(location)
        val dtSec = ((location.time - prevAnchor.time).coerceAtLeast(300L)) / 1000.0
        val movingPhysically = !hasMotionSensor || isPhysicallyMoving(now)
        val rawDopplerSpeedMps = if (location.hasSpeed() && location.speed >= 0f) location.speed else 0f

        if (isTooCoarse) {
            _accuracyMeters.value = accuracy
            _speedKmh.value = 0f
            _status.value = "Gyenge beltéri GPS (±${accuracy.toInt()}m) • Menj ablakhoz/ki!"
            lastAcceptedFixMs = now
            return
        }

        // Életszerű, tesztelhető küszöbök:
        // - Ha a gyorsulásmérő szerint mozogsz: már 1.2–4.0m valós elmozdulást vagy >=1.4 km/h Doppler sebességet azonnal mér!
        // - Ha a telefon mozdulatlanul fekszik az asztalon: csak nagy (>6m ÉS Doppler sebesség >=1.2 m/s) elmozdulást enged át!
        val minStepMeters = (accuracy * 0.25f).coerceIn(1.2f, 4.0f)
        val isRealMovement = if (movingPhysically) {
            distanceFromAnchor >= minStepMeters || rawDopplerSpeedMps >= MIN_SPEED_MPS
        } else {
            distanceFromAnchor >= maxOf(6.0f, accuracy * 1.2f) && rawDopplerSpeedMps >= 1.2f
        }

        if (!isRealMovement) {
            _accuracyMeters.value = accuracy
            _speedKmh.value = 0f
            val motionText = if (movingPhysically) "Mozgás (GPS vár)" else "Állás"
            _status.value = "GPS (±${accuracy.toInt()}m) • $motionText • Fix #$fixCounter"
            lastAcceptedFixMs = now
            return
        }

        // Irreális GPS kiugrás (> 47 km/h) kiszűrése
        val impliedSpeedMps = distanceFromAnchor / dtSec
        if (impliedSpeedMps > 13.0) {
            return
        }

        // Valós elmozdulás hozzáadása a távhoz
        if (distanceFromAnchor >= minStepMeters && distanceFromAnchor <= 60f) {
            _distanceMeters.value += distanceFromAnchor
            anchorLocation = location
        }

        val effectiveSpeedMps = when {
            rawDopplerSpeedMps >= MIN_SPEED_MPS -> rawDopplerSpeedMps
            distanceFromAnchor >= minStepMeters && dtSec > 0.25 -> impliedSpeedMps.toFloat()
            else -> 0f
        }
        val speedKmh = if (effectiveSpeedMps >= MIN_SPEED_MPS) {
            (effectiveSpeedMps * 3.6f).coerceIn(0f, 45f)
        } else {
            0f
        }

        // Finom pozíciósimítás a pályán
        val alpha = if (speedKmh >= 4f) 0.80 else 0.60
        val nextLat = smoothedLat?.let { it + alpha * (location.latitude - it) } ?: location.latitude
        val nextLon = smoothedLon?.let { it + alpha * (location.longitude - it) } ?: location.longitude
        smoothedLat = nextLat
        smoothedLon = nextLon

        val origin = originLocation!!
        val latitudeRadians = Math.toRadians(origin.latitude)
        val deltaX = (nextLon - origin.longitude) * 111_000.0 * kotlin.math.cos(latitudeRadians)
        val deltaY = (nextLat - origin.latitude) * 111_000.0

        _speedKmh.value = speedKmh
        _pitchX.value = (0.5 + deltaX / 40.0).coerceIn(0.04, 0.96)
        _pitchY.value = (0.5 - deltaY / 20.0).coerceIn(0.06, 0.94)
        _latitude.value = nextLat
        _longitude.value = nextLon
        _accuracyMeters.value = accuracy
        _hasLocationData.value = true
        _status.value = "GPS (±${accuracy.toInt()}m) • Mozgás • Fix #$fixCounter"
        lastAcceptedFixMs = now

        onFreshLocation?.invoke()
    }

    private fun startLocationUpdates() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            _status.value = "A GPS-adatokhoz helymeghatározási engedély szükséges."
            return
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager == null) {
            _status.value = "A telefon helymeghatározása nem érhető el."
            return
        }

        gpsListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handleLocationUpdate(location, fromPrimaryGps = true, isSeededLastKnown = false)
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) {
                _speedKmh.value = 0f
                _status.value = "A GPS ki van kapcsolva."
            }
        }

        fallbackListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handleLocationUpdate(location, fromPrimaryGps = false, isSeededLastKnown = false)
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        try {
            var requested = false

            // 1. Elsődleges: valódi GPS_PROVIDER (ez indítja be biztosan a telefon GNSS műholdvevőjét!)
            val gpsEnabled = runCatching {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)
            if (gpsEnabled) {
                runCatching {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        GPS_MIN_TIME_MS,
                        0f,
                        gpsListener!!,
                        Looper.getMainLooper()
                    )
                    requested = true
                }.onFailure { Log.w(TAG, "GPS_PROVIDER indítása sikertelen", it) }
            }

            // 2. Másodlagos fallback: FUSED (API 31+) vagy NETWORK, CSAK amíg a GPS_PROVIDER nem ad jelet
            val fallbackProvider = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runCatching { locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.FUSED_PROVIDER
                runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (fallbackProvider != null) {
                runCatching {
                    locationManager.requestLocationUpdates(
                        fallbackProvider,
                        1_000L,
                        0f,
                        fallbackListener!!,
                        Looper.getMainLooper()
                    )
                    requested = true
                }.onFailure { Log.w(TAG, "Fallback provider ($fallbackProvider) indítása sikertelen", it) }
            }

            // Kezdőpozíció betöltése, ha van friss utolsó ismert fix
            val seedCandidates = listOfNotNull(
                runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
                fallbackProvider?.let { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            ).filter { System.currentTimeMillis() - it.time < 120_000L }

            seedCandidates.minByOrNull { it.accuracy }?.let { seed ->
                handleLocationUpdate(
                    location = seed,
                    fromPrimaryGps = seed.provider == LocationManager.GPS_PROVIDER,
                    isSeededLastKnown = true
                )
            }

            if (!requested) {
                _status.value = "Kapcsold be a telefon GPS helymeghatározását."
            }
        } catch (e: SecurityException) {
            _status.value = "A helymeghatározási engedély hiányzik."
            Log.w(TAG, "Helymeghatározás indítása nem sikerült", e)
        }
    }
}
