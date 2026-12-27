package app.pi.bridge

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Bridges runtime location permission requests from [DeviceLocationProvider] to the foreground
 * [app.pi.MainActivity] without leaking Activity references.
 */
object PiLocationPermissionBridge {
    private val requester = AtomicReference<((Array<String>, (Map<String, Boolean>) -> Unit) -> Boolean)?>(null)
    private val inFlight = AtomicReference<CompletableDeferred<Boolean>?>(null)

    fun attach(launch: (Array<String>, (Map<String, Boolean>) -> Unit) -> Boolean) {
        requester.set(launch)
    }

    fun detach() {
        requester.set(null)
        inFlight.getAndSet(null)?.complete(false)
    }

    suspend fun request(permissions: Array<String>): Boolean? {
        val launch = requester.get() ?: return null
        val deferred = CompletableDeferred<Boolean>()
        inFlight.getAndSet(deferred)?.complete(false)
        val launched = withContext(Dispatchers.Main.immediate) {
            runCatching {
                launch(permissions) { grants ->
                    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    deferred.complete(granted)
                }
            }.getOrDefault(false)
        }
        if (!launched) {
            inFlight.compareAndSet(deferred, null)
            return null
        }
        return try {
            withTimeoutOrNull(25_000L) { deferred.await() } ?: false
        } finally {
            inFlight.compareAndSet(deferred, null)
        }
    }
}

/**
 * On-demand Android location reader backed solely by the platform [LocationManager] and
 * [Geocoder] (zero Google Play Services dependencies). Never polls in the background.
 */
object DeviceLocationProvider {
    private const val RECENT_FIX_MAX_AGE_MS = 5 * 60 * 1_000L
    private const val CURRENT_LOCATION_TIMEOUT_MS = 8_000L
    private const val GEOCODE_TIMEOUT_MS = 3_000L

    suspend fun getLocation(context: Context, precise: Boolean = false): JsonObject {
        val appContext = context.applicationContext
        var hasCoarse = hasPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
        var hasFine = hasPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)

        if (!hasCoarse && !hasFine) {
            val prompted = PiLocationPermissionBridge.request(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ),
            )
            when (prompted) {
                null -> return errorJson(
                    code = "permission_required",
                    message = "Location permission has not been granted yet. Open the Pi app on your phone to allow location access.",
                )
                false -> return errorJson(
                    code = "permission_denied",
                    message = "Location permission was denied on the phone.",
                )
                true -> {
                    hasCoarse = hasPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
                    hasFine = hasPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }
        }

        if (!hasCoarse && !hasFine) {
            return errorJson(
                code = "permission_denied",
                message = "Location permission was denied on the phone.",
            )
        }

        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return errorJson(
                code = "location_unavailable",
                message = "Android LocationManager is unavailable on this device.",
            )

        val nowMs = System.currentTimeMillis()
        val cached = bestLastKnownLocation(manager, hasFine)
        val cachedAgeMs = cached?.let { (nowMs - it.time).coerceAtLeast(0L) } ?: Long.MAX_VALUE
        val needsFresh = cached == null || cachedAgeMs > RECENT_FIX_MAX_AGE_MS || (precise && hasFine && cached.accuracy > 100f)

        val location = if (needsFresh) {
            fetchCurrentLocation(appContext, manager, precise && hasFine) ?: cached
        } else {
            cached
        } ?: return errorJson(
            code = "location_unavailable",
            message = "Could not obtain a location fix on the phone. Check that system Location is turned on.",
        )

        val address = reverseGeocode(appContext, location.latitude, location.longitude)
        val finalNowMs = System.currentTimeMillis()
        val ageSeconds = ((finalNowMs - location.time).coerceAtLeast(0L)) / 1000L
        val label = formatPlaceLabel(address)

        return buildJsonObject {
            put("ok", true)
            // Without `precise` the tool promises the city: two decimals are about a kilometre.
            fun told(degrees: Double) = if (precise) degrees else Math.round(degrees * 100) / 100.0
            put("latitude", told(location.latitude))
            put("longitude", told(location.longitude))
            if (location.hasAccuracy()) put("accuracyMeters", location.accuracy.toDouble().coerceAtLeast(if (precise) 0.0 else 1_000.0))
            location.provider?.let { put("provider", it) }
            put("precise", precise && hasFine)
            put("timestamp", Instant.ofEpochMilli(location.time).toString())
            put("ageSeconds", ageSeconds)
            put("timeZone", TimeZone.getDefault().id)
            label?.let { put("label", it) }
            address?.locality?.takeIf { it.isNotBlank() }?.let { put("city", it) }
            address?.subAdminArea?.takeIf { it.isNotBlank() }?.let { put("county", it) }
            address?.adminArea?.takeIf { it.isNotBlank() }?.let { put("region", it) }
            address?.countryName?.takeIf { it.isNotBlank() }?.let { put("country", it) }
            address?.countryCode?.takeIf { it.isNotBlank() }?.let { put("countryCode", it) }
            address?.postalCode?.takeIf { it.isNotBlank() }?.let { put("postalCode", it) }
        }
    }

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLocation(manager: LocationManager, hasFine: Boolean): Location? {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in candidates) {
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || isBetterFix(loc, best)) {
                best = loc
            }
        }
        return best
    }

    private fun isBetterFix(candidate: Location, current: Location): Boolean {
        val timeDelta = candidate.time - current.time
        if (timeDelta > RECENT_FIX_MAX_AGE_MS) return true
        if (timeDelta < -RECENT_FIX_MAX_AGE_MS) return false
        val candidateAcc = if (candidate.hasAccuracy()) candidate.accuracy else Float.MAX_VALUE
        val currentAcc = if (current.hasAccuracy()) current.accuracy else Float.MAX_VALUE
        return candidateAcc < currentAcc || (candidateAcc == currentAcc && timeDelta > 0)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCurrentLocation(
        context: Context,
        manager: LocationManager,
        preferGps: Boolean,
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (preferGps) {
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
            } else {
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.GPS_PROVIDER)
            }
        }.filter { p -> runCatching { manager.isProviderEnabled(p) }.getOrDefault(false) }

        val executor = ContextCompat.getMainExecutor(context)
        for (provider in providers) {
            val fix = withTimeoutOrNull(CURRENT_LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    try {
                        manager.getCurrentLocation(provider, cancel, executor) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (_: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (fix != null) return fix
        }
        return null
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lon: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine<Address?> { cont ->
                    try {
                        geocoder.getFromLocation(lat, lon, 1) { addresses ->
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }
                    } catch (_: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
                }
            }
        }
    }

    private fun formatPlaceLabel(address: Address?): String? {
        if (address == null) return null
        val parts = listOfNotNull(
            address.locality?.takeIf { it.isNotBlank() } ?: address.subAdminArea?.takeIf { it.isNotBlank() },
            address.adminArea?.takeIf { it.isNotBlank() },
            address.countryName?.takeIf { it.isNotBlank() },
        ).distinct()
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun errorJson(code: String, message: String): JsonObject = buildJsonObject {
        put("ok", false)
        put("error", JsonPrimitive(code))
        put("message", JsonPrimitive(message))
    }
}
