package dev.orqen.stampak

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class GpsStatus {
    PERMISSION_REQUIRED,
    SEARCHING,
    AVAILABLE,
    WEAK_SIGNAL,
    UNAVAILABLE,
    GPS_OFF,
    NO_INTERNET
}

enum class AddressStatus {
    IDLE,
    LOADING,
    READY,
    UNAVAILABLE,
    NO_INTERNET
}

data class LocationState(
    val gpsStatus: GpsStatus = GpsStatus.SEARCHING,
    val addressStatus: AddressStatus = AddressStatus.IDLE,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val headingDegrees: Float? = null,
    val fixTimeMillis: Long? = null,
    val address: StampAddress = StampAddress(),
    val isOnline: Boolean = true
)

fun LocationState.statusText(language: AppLanguage): String {
    val th = language == AppLanguage.TH
    return when (gpsStatus) {
        GpsStatus.PERMISSION_REQUIRED -> if (th) "ต้องอนุญาตสิทธิ์ตำแหน่ง" else "Location permission required"
        GpsStatus.SEARCHING -> if (th) "กำลังค้นหาตำแหน่ง" else "Searching for location"
        GpsStatus.AVAILABLE -> {
            val accuracy = accuracyMeters?.toInt()
            if (th) {
                if (accuracy != null) "ได้ตำแหน่งแล้ว · แม่นยำ $accuracy ม." else "ได้ตำแหน่งแล้ว"
            } else {
                if (accuracy != null) "Location ready · ±$accuracy m" else "Location ready"
            }
        }
        GpsStatus.WEAK_SIGNAL -> if (th) "สัญญาณ GPS อ่อน" else "Weak GPS signal"
        GpsStatus.UNAVAILABLE -> if (th) "ไม่สามารถเข้าถึงตำแหน่ง" else "Location unavailable"
        GpsStatus.GPS_OFF -> if (th) "ยังไม่ได้เปิด GPS" else "GPS is off"
        GpsStatus.NO_INTERNET -> if (th) "ไม่มีอินเทอร์เน็ต" else "No internet connection"
    }
}

fun AddressStatus.text(language: AppLanguage): String {
    val th = language == AppLanguage.TH
    return when (this) {
        AddressStatus.IDLE -> if (th) "ยังไม่ค้นหาที่อยู่" else "Address not requested"
        AddressStatus.LOADING -> if (th) "กำลังค้นหาที่อยู่" else "Looking up address"
        AddressStatus.READY -> if (th) "ได้ที่อยู่แล้ว" else "Address ready"
        AddressStatus.UNAVAILABLE -> if (th) "ไม่สามารถค้นหาที่อยู่ได้" else "Address unavailable"
        AddressStatus.NO_INTERNET -> if (th) "ไม่มีอินเทอร์เน็ตสำหรับค้นหาที่อยู่" else "No internet for address lookup"
    }
}

/**
 * ตัวติดตามตำแหน่งจริงของอุปกรณ์
 *
 * - ใช้ LocationManager โดยตรง ไม่สร้างพิกัดปลอม
 * - Reverse Geocoding ทำงานบนเธรดพื้นหลังและเว้นระยะตามการเคลื่อนที่
 * - หยุดฟังตำแหน่งและเซนเซอร์เมื่อไม่ได้ใช้งาน
 */
class LocationProvider(context: Context) {
    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val geocodeBusy = AtomicBoolean(false)

    private var callback: ((LocationState) -> Unit)? = null
    private var started = false
    private var updatesRegistered = false
    private var networkRegistered = false
    private var sensorRegistered = false
    private var state = LocationState()
    private var lastGeocodedLat: Double? = null
    private var lastGeocodedLng: Double? = null
    private var pendingGeocode: Pair<Double, Double>? = null
    private var useSensorHeading = false
    private var lastHeadingEmitAt = 0L
    private var lastEmittedHeading: Float? = null
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private val noFixTimeout = Runnable {
        if (state.latitude == null) {
            state = state.copy(
                gpsStatus = if (!state.isOnline) GpsStatus.NO_INTERNET else GpsStatus.UNAVAILABLE
            )
            emit()
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onRealLocation(location)
        }

        override fun onProviderEnabled(provider: String) {
            refreshEnvironment()
        }

        override fun onProviderDisabled(provider: String) {
            refreshEnvironment()
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientation)
            val degrees = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            val now = System.currentTimeMillis()
            val previous = lastEmittedHeading
            val changed = previous == null || abs(((degrees - previous + 540f) % 360f) - 180f) >= 1.5f
            if (!changed || now - lastHeadingEmitAt < 400L) return
            lastHeadingEmitAt = now
            lastEmittedHeading = degrees
            state = state.copy(headingDegrees = degrees)
            emit()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.post { refreshEnvironment() }
        }

        override fun onLost(network: Network) {
            mainHandler.post { refreshEnvironment() }
        }
    }

    fun start(onState: (LocationState) -> Unit) {
        callback = onState
        if (started) {
            emit()
            return
        }
        started = true
        updatesRegistered = false
        networkRegistered = false
        sensorRegistered = false
        lastEmittedState = null
        lastEmittedHeading = null
        lastHeadingEmitAt = 0L
        state = LocationState(isOnline = true)

        if (!hasLocationPermission()) {
            state = state.copy(gpsStatus = GpsStatus.PERMISSION_REQUIRED)
            emit()
            return
        }

        mainHandler.postDelayed(noFixTimeout, 12_000L)
        worker.execute {
            if (!started) return@execute
            val online = runCatching { isOnlineNow() }.getOrDefault(true)
            mainHandler.post {
                if (!started) return@post
                if (!networkRegistered) {
                    runCatching {
                        connectivityManager.registerDefaultNetworkCallback(networkCallback)
                        networkRegistered = true
                    }
                }
                state = state.copy(
                    isOnline = online,
                    gpsStatus = if (online) GpsStatus.SEARCHING else GpsStatus.NO_INTERNET
                )
                emit()
                registerHeadingSensor()
            }
            startLocationUpdates()
        }
    }

    fun stop() {
        callback = null
        if (!started) return
        started = false
        updatesRegistered = false
        if (networkRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
            networkRegistered = false
        }
        if (sensorRegistered) {
            sensorManager.unregisterListener(sensorListener)
            sensorRegistered = false
        }
        mainHandler.removeCallbacks(noFixTimeout)
        runCatching {
            worker.execute {
                runCatching { locationManager.removeUpdates(locationListener) }
            }
        }
        pendingGeocode = null
    }

    fun close() {
        stop()
        worker.shutdownNow()
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (!started) return
        val enabled = buildList {
            if (runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }
        if (enabled.isEmpty()) {
            mainHandler.post {
                if (started) {
                    state = state.copy(gpsStatus = GpsStatus.GPS_OFF)
                    emit()
                }
            }
            return
        }

        // ใช้ค่าล่าสุดที่มีอยู่จริงบนอุปกรณ์ก่อนรอสัญญาณใหม่ (อ่านบน worker thread)
        var best: Location? = null
        enabled.forEach { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()?.let { candidate ->
                if (best == null || candidate.accuracy < best!!.accuracy) best = candidate
            }
        }
        val cached = best
        if (cached != null) {
            mainHandler.post { if (started) onRealLocation(cached, fromCache = true) }
        }

        mainHandler.post {
            if (!started) return@post
            if (!updatesRegistered) {
                enabled.forEach { provider ->
                    runCatching {
                        locationManager.requestLocationUpdates(
                            provider,
                            1_000L,
                            0f,
                            locationListener,
                            Looper.getMainLooper()
                        )
                    }
                }
                updatesRegistered = true
            }
            state = state.copy(gpsStatus = if (state.latitude != null) state.gpsStatus else GpsStatus.SEARCHING)
            emit()
        }
    }

    private fun onRealLocation(location: Location, fromCache: Boolean = false) {
        val currentDistance = if (state.latitude != null && state.longitude != null) {
            MapCoordinates.distanceMeters(
                state.latitude!!,
                state.longitude!!,
                location.latitude,
                location.longitude
            )
        } else {
            Double.MAX_VALUE
        }
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        val fixTime = if (location.time > 0L) location.time else System.currentTimeMillis()
        val isStaleCache = fromCache && System.currentTimeMillis() - fixTime > 10 * 60_000L
        if (fromCache && isStaleCache) {
            refreshEnvironment()
            return
        }
        // รับตำแหน่งใหม่เมื่อย้ายตำแหน่งจริง หรือความแม่นยำดีขึ้น
        if (!fromCache && currentDistance < 0.5 && accuracy != null && state.accuracyMeters != null &&
            accuracy >= state.accuracyMeters!!
        ) {
            return
        }

        val online = state.isOnline
        val newStatus = when {
            accuracy != null && accuracy > 50f -> GpsStatus.WEAK_SIGNAL
            else -> GpsStatus.AVAILABLE
        }
        state = state.copy(
            gpsStatus = newStatus,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = accuracy,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            fixTimeMillis = fixTime,
            isOnline = online,
            headingDegrees = if (!useSensorHeading && location.hasBearing()) location.bearing else state.headingDegrees
        )
        emit()
        maybeGeocode(location.latitude, location.longitude)
    }

    private fun refreshEnvironment() {
        if (!started) return
        worker.execute {
            if (!started) return@execute
            val online = runCatching { isOnlineNow() }.getOrDefault(false)
            val enabled = isLocationEnabled()
            val permission = hasLocationPermission()
            mainHandler.post {
                if (!started) return@post
                val status = when {
                    !permission -> GpsStatus.PERMISSION_REQUIRED
                    !enabled -> GpsStatus.GPS_OFF
                    state.latitude != null -> state.gpsStatus
                    !online -> GpsStatus.NO_INTERNET
                    else -> GpsStatus.SEARCHING
                }
                state = state.copy(isOnline = online, gpsStatus = status)
                emit()
            }
            if (enabled && permission) startLocationUpdates()
        }
    }

    private fun isLocationEnabled(): Boolean =
        runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ||
            runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)

    private fun isOnlineNow(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerHeadingSensor() {
        if (sensorRegistered) return
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotationSensor != null) {
            useSensorHeading = true
            sensorManager.registerListener(
                sensorListener,
                rotationSensor,
                SensorManager.SENSOR_DELAY_UI
            )
            sensorRegistered = true
        } else {
            useSensorHeading = false
        }
    }

    private fun maybeGeocode(latitude: Double, longitude: Double) {
        val moved = if (lastGeocodedLat != null && lastGeocodedLng != null) {
            MapCoordinates.distanceMeters(lastGeocodedLat!!, lastGeocodedLng!!, latitude, longitude)
        } else {
            Double.MAX_VALUE
        }
        if (state.addressStatus == AddressStatus.READY && moved < 25.0) return
        if (!Geocoder.isPresent()) {
            state = state.copy(addressStatus = AddressStatus.UNAVAILABLE)
            emit()
            return
        }
        if (geocodeBusy.get()) {
            pendingGeocode = latitude to longitude
            return
        }
        geocodeBusy.set(true)
        state = state.copy(addressStatus = AddressStatus.LOADING)
        emit()
        worker.execute {
            val result = reverseGeocode(latitude, longitude)
            mainHandler.post {
                geocodeBusy.set(false)
                if (callback == null) return@post
                val stillNearby = state.latitude != null && state.longitude != null &&
                    MapCoordinates.distanceMeters(state.latitude!!, state.longitude!!, latitude, longitude) < 120.0
                if (stillNearby) {
                    if (result != null) {
                        lastGeocodedLat = latitude
                        lastGeocodedLng = longitude
                        state = state.copy(address = result, addressStatus = AddressStatus.READY)
                    } else {
                        state = state.copy(
                            address = state.address.copy(
                                placeName = "",
                                street = "",
                                subdistrict = "",
                                district = "",
                                postalCode = ""
                            ),
                            addressStatus = if (state.isOnline) AddressStatus.UNAVAILABLE else AddressStatus.NO_INTERNET
                        )
                    }
                    emit()
                }
                val pending = pendingGeocode
                pendingGeocode = null
                if (pending != null) maybeGeocode(pending.first, pending.second)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(latitude: Double, longitude: Double): StampAddress? {
        return try {
            val addresses: List<Address> = Geocoder(appContext, Locale.getDefault())
                .getFromLocation(latitude, longitude, 1)
                ?: return null
            val first = addresses.firstOrNull() ?: return null
            val street = listOfNotNull(
                first.thoroughfare?.takeIf { it.isNotBlank() },
                first.subThoroughfare?.takeIf { it.isNotBlank() }
            ).joinToString(" ")
            val province = first.adminArea.orEmpty()
            val district = first.subAdminArea?.takeIf { it.isNotBlank() }
                ?: first.locality.orEmpty()
            val subdistrict = first.subLocality?.takeIf { it.isNotBlank() }
                ?: first.locality?.takeIf { it.isNotBlank() && it != district }.orEmpty()
            val placeName = listOfNotNull(
                first.featureName?.takeIf { it.isNotBlank() },
                first.premises?.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty()
            StampAddress(
                country = first.countryName.orEmpty(),
                province = province,
                district = district,
                subdistrict = subdistrict,
                street = street,
                postalCode = first.postalCode.orEmpty(),
                placeName = placeName
            ).takeIf { !it.isBlank() }
        } catch (t: Throwable) {
            null
        }
    }

    private var lastEmittedState: LocationState? = null

    private fun emit() {
        val snapshot = state
        if (snapshot == lastEmittedState) return
        lastEmittedState = snapshot
        if (started) callback?.invoke(snapshot)
    }
}
