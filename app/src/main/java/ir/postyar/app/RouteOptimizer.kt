package ir.postyar.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class RouteOptimizationResult(
    val orderedStops: List<Delivery>,
    val updatedDeliveries: List<Delivery>,
    val message: String,
    val distanceSummary: String
)

private data class RoutePoint(val delivery: Delivery, val latitude: Double, val longitude: Double)

suspend fun optimizeDeliveryRoute(context: Context, stops: List<Delivery>): RouteOptimizationResult {
    require(stops.size >= 2) { "حداقل دو مرسوله برای بهینه‌سازی لازم است" }
    val origin = getFreshLocation(context) ?: error("موقعیت فعلی دریافت نشد؛ GPS و اینترنت را بررسی کنید")
    val geocoder = Geocoder(context, Locale("fa", "IR"))
    val resolved = mutableListOf<RoutePoint>()
    val updated = mutableListOf<Delivery>()
    var failed = 0
    for (parcel in stops) {
        val point = if (parcel.latitude != null && parcel.longitude != null &&
            parcel.latitude in -90.0..90.0 && parcel.longitude in -180.0..180.0
        ) {
            RoutePoint(parcel, parcel.latitude, parcel.longitude)
        } else {
            val coordinates = withContext(Dispatchers.IO) {
                runCatching {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(parcel.address, 1)?.firstOrNull()?.let {
                        it.latitude to it.longitude
                    }
                }.getOrNull()
            }?.takeIf { it.first in -90.0..90.0 && it.second in -180.0..180.0 }
            if (coordinates == null) {
                failed++
                null
            } else {
                val saved = parcel.copy(latitude = coordinates.first, longitude = coordinates.second)
                updated.add(saved)
                RoutePoint(saved, coordinates.first, coordinates.second)
            }
        }
        if (point != null) resolved.add(point)
    }
    require(resolved.size >= 2) {
        "مختصات کمتر از دو آدرس پیدا شد. آدرس‌ها را کامل‌تر کنید و دوباره تلاش کنید."
    }

    val originalDistance = routeDistance(origin.latitude, origin.longitude, resolved)
    val ordered = optimizeOpenRoute(origin.latitude, origin.longitude, resolved)
    val optimizedDistance = routeDistance(origin.latitude, origin.longitude, ordered)
    val savedMeters = (originalDistance - optimizedDistance).coerceAtLeast(0.0)
    val distanceSummary = buildString {
        append("مسافت مستقیم تخمینی: ")
        append(formatDistance(optimizedDistance))
        if (savedMeters >= 100.0) {
            append("  •  کاهش نسبت به ترتیب انتخاب: ")
            append(formatDistance(savedMeters))
        }
    }
    val note = buildString {
        append("از موقعیت فعلی شما، ")
        append(ordered.size)
        append(" مقصد مرتب شد.")
        if (failed > 0) append(" مختصات ").append(failed).append(" مرسوله پیدا نشد؛ این مرسوله‌ها در مسیر پیشنهادی قرار نگرفتند.")
        append(" مسیر با الگوریتم نزدیک‌ترین همسایه و بهبود جابه‌جایی توقف‌ها محاسبه شده است.")
        append(" ")
        append(distanceSummary)
    }
    return RouteOptimizationResult(ordered.map { it.delivery }, updated, note, distanceSummary)
}

private fun optimizeOpenRoute(startLat: Double, startLon: Double, points: List<RoutePoint>): List<RoutePoint> {
    val remaining = points.toMutableList()
    val route = mutableListOf<RoutePoint>()
    var lat = startLat
    var lon = startLon
    while (remaining.isNotEmpty()) {
        val next = remaining.minBy { distanceMeters(lat, lon, it.latitude, it.longitude) }
        route.add(next)
        remaining.remove(next)
        lat = next.latitude
        lon = next.longitude
    }

    improveWithTwoOpt(startLat, startLon, route)
    improveWithRelocation(startLat, startLon, route)
    return route
}

private fun improveWithTwoOpt(startLat: Double, startLon: Double, route: MutableList<RoutePoint>) {
    var improved = true
    var passes = 0
    while (improved && passes++ < 40) {
        improved = false
        for (i in 0 until route.size - 1) {
            for (k in i + 1 until route.size) {
                val aLat = if (i == 0) startLat else route[i - 1].latitude
                val aLon = if (i == 0) startLon else route[i - 1].longitude
                val b = route[i]
                val c = route[k]
                val d = route.getOrNull(k + 1)
                val oldCost = distanceMeters(aLat, aLon, b.latitude, b.longitude) +
                    (d?.let { distanceMeters(c.latitude, c.longitude, it.latitude, it.longitude) } ?: 0.0)
                val newCost = distanceMeters(aLat, aLon, c.latitude, c.longitude) +
                    (d?.let { distanceMeters(b.latitude, b.longitude, it.latitude, it.longitude) } ?: 0.0)
                if (newCost + 0.5 < oldCost) {
                    route.subList(i, k + 1).reverse()
                    improved = true
                }
            }
        }
    }
}

private fun improveWithRelocation(startLat: Double, startLon: Double, route: MutableList<RoutePoint>) {
    var improved = true
    var passes = 0
    while (improved && passes++ < 30) {
        improved = false
        val currentCost = routeDistance(startLat, startLon, route)
        search@ for (from in route.indices) {
            val candidate = route.toMutableList()
            val stop = candidate.removeAt(from)
            for (to in 0..candidate.size) {
                val reordered = candidate.toMutableList().apply { add(to, stop) }
                val newCost = routeDistance(startLat, startLon, reordered)
                if (newCost + 1.0 < currentCost) {
                    route.clear()
                    route.addAll(reordered)
                    improved = true
                    break@search
                }
            }
        }
    }
}

private fun routeDistance(startLat: Double, startLon: Double, route: List<RoutePoint>): Double {
    var total = 0.0
    var lat = startLat
    var lon = startLon
    route.forEach { point ->
        total += distanceMeters(lat, lon, point.latitude, point.longitude)
        lat = point.latitude
        lon = point.longitude
    }
    return total
}

private fun formatDistance(meters: Double): String =
    if (meters >= 1000.0) String.format(Locale("fa", "IR"), "%.1f کیلومتر", meters / 1000.0)
    else String.format(Locale("fa", "IR"), "%.0f متر", meters)

private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earth = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return 2 * earth * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

private suspend fun getFreshLocation(context: Context): Location? {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = buildList {
        if (fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
        if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
    }
    for (provider in providers) {
        val location = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                manager.getCurrentLocation(provider, cancellation, context.mainExecutor, { result ->
                    if (continuation.isActive) continuation.resume(result)
                })
            }
        } else {
            suspendCancellableCoroutine<Location?> { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location)
                        manager.removeUpdates(this)
                    }
                    @Deprecated("Deprecated in Android")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        }
        if (location != null) return location
    }
    return providers.firstNotNullOfOrNull { provider ->
        @Suppress("MissingPermission")
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()?.takeIf {
            System.currentTimeMillis() - it.time <= 5 * 60 * 1000L
        }
    }
}
