package ir.postyar.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Address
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class RouteOptimizationResult(
    val orderedStops: List<Delivery>,
    val updatedDeliveries: List<Delivery>,
    val unresolvedDeliveries: List<Delivery>,
    val message: String,
    val distanceSummary: String,
    val originLatitude: Double,
    val originLongitude: Double,
    val roadGeometry: List<Pair<Double, Double>>
)

internal data class RoutePoint(val delivery: Delivery, val latitude: Double, val longitude: Double)

suspend fun optimizeDeliveryRoute(context: Context, stops: List<Delivery>): RouteOptimizationResult {
    require(stops.size >= 2) { "حداقل دو مرسوله برای بهینه‌سازی لازم است" }
    require(isValidRouteStopCount(stops.size)) { "حداکثر ۹۹ مرسوله در هر نوبت قابل مسیریابی است." }
    val origin = getFreshLocation(context) ?: error("موقعیت فعلی دریافت نشد؛ GPS و اینترنت را بررسی کنید")
    val resolved = mutableListOf<RoutePoint>()
    val updated = mutableListOf<Delivery>()
    val unresolved = mutableListOf<Delivery>()
    // Resolve missing coordinates concurrently, but keep a small bound to avoid
    // overwhelming the device's geocoder service when a route has 99 parcels.
    val geocodeSlots = Semaphore(4)
    val coordinates = coroutineScope {
        stops.map { parcel ->
            async {
                if (isValidCoordinate(parcel.latitude, parcel.longitude)) {
                    parcel.latitude!! to parcel.longitude!!
                } else {
                    val address = parcel.address.trim()
                    if (address.isBlank()) null
                    else geocodeSlots.withPermit { geocodeAddress(context, address) }
                }
            }
        }.awaitAll()
    }
    stops.forEachIndexed { index, parcel ->
        val pointCoordinates = coordinates[index]
        if (pointCoordinates == null || !isValidCoordinate(pointCoordinates.first, pointCoordinates.second)) {
            unresolved.add(parcel)
        } else if (isValidCoordinate(parcel.latitude, parcel.longitude)) {
            resolved.add(RoutePoint(parcel, pointCoordinates.first, pointCoordinates.second))
        } else {
            val saved = parcel.copy(latitude = pointCoordinates.first, longitude = pointCoordinates.second)
            updated.add(saved)
            resolved.add(RoutePoint(saved, pointCoordinates.first, pointCoordinates.second))
        }
    }
    require(resolved.size >= 2) {
        "مختصات کمتر از دو آدرس پیدا شد. آدرس‌ها را کامل‌تر کنید و دوباره تلاش کنید."
    }

    // Road routing is automatic and requires no account or API key. If the public
    // routing endpoint is unavailable, the existing offline-friendly heuristic remains available.
    val roadMatrix = runCatching {
        fetchRoadMatrix(origin.latitude, origin.longitude, resolved)
    }.getOrNull()
    val ordered: List<RoutePoint>
    val distanceSummary: String
    if (roadMatrix != null) {
        val order = optimizeRoadMatrix(roadMatrix.durations, resolved.size)
        ordered = order.map { resolved[it] }
        val totalDistance = matrixRouteCost(roadMatrix.distances, order)
        val totalDuration = matrixRouteCost(roadMatrix.durations, order)
        distanceSummary = "مسافت جاده‌ای: ${formatDistance(totalDistance)}  •  زمان تقریبی رانندگی: ${formatDuration(totalDuration)}"
    } else {
        ordered = optimizeOpenRoute(origin.latitude, origin.longitude, resolved)
        val optimizedDistance = routeDistance(origin.latitude, origin.longitude, ordered)
        distanceSummary = "مسافت مستقیم تخمینی: ${formatDistance(optimizedDistance)}"
    }
    val note = buildString {
        append("از موقعیت فعلی شما، ")
        append(ordered.size)
        append(" مقصد مرتب شد.")
        if (unresolved.isNotEmpty()) {
            append(" مختصات ").append(unresolved.size).append(" مرسوله پیدا نشد؛ این مرسوله‌ها در مسیر پیشنهادی قرار نگرفتند.")
        }
        if (roadMatrix != null) {
            append(" ترتیب با ماتریس زمان و مسافت شبکه خیابان‌ها و الگوریتم بهینه‌سازی توقف‌ها محاسبه شد.")
        } else {
            append(" سرویس مسیر‌یابی جاده‌ای موقتاً در دسترس نبود؛ ترتیب با فاصله مستقیم تخمین زده شد و می‌توانید دوباره تلاش کنید.")
        }
        append(" ")
        append(distanceSummary)
    }
    val roadGeometry = runCatching {
        fetchRoadGeometry(origin.latitude, origin.longitude, ordered)
    }.getOrDefault(emptyList())
    return RouteOptimizationResult(ordered.map { it.delivery }, updated, unresolved, note, distanceSummary, origin.latitude, origin.longitude, roadGeometry)
}


/**
 * Persistent address geocoding cache avoids repeating lookups for the same
 * normalized address on later route calculations. Android 13+ uses the async
 * Geocoder API; older supported versions use the blocking API on Dispatchers.IO.
 */
private suspend fun geocodeAddress(context: Context, address: String): Pair<Double, Double>? {
    val cacheKey = geocodeCacheKey(address) ?: return null
    val preferences = context.applicationContext.getSharedPreferences("postyar_geocode_cache", Context.MODE_PRIVATE)
    parseCachedCoordinate(preferences.getString(cacheKey, null))?.let { return it }

    val result = withTimeoutOrNull(12_000L) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine<Pair<Double, Double>?> { continuation ->
                val geocoder = Geocoder(context.applicationContext, Locale("fa", "IR"))
                try {
                    geocoder.getFromLocationName(address, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            val location = addresses.firstOrNull()
                            val coordinates = location?.let { it.latitude to it.longitude }
                            if (continuation.isActive) continuation.resume(coordinates)
                        }

                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    })
                } catch (_: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val geocoder = Geocoder(context.applicationContext, Locale("fa", "IR"))
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(address, 1)?.firstOrNull()?.let {
                        it.latitude to it.longitude
                    }
                }.getOrNull()
            }
        }
    }?.takeIf { isValidCoordinate(it.first, it.second) }

    if (result != null) {
        preferences.edit().putString(cacheKey, "${result.first},${result.second}").apply()
    }
    return result
}

private data class RoadMatrix(val distances: Array<DoubleArray>, val durations: Array<DoubleArray>)

internal fun isValidRouteStopCount(count: Int): Boolean = count in 1..99

internal fun geocodeCacheKey(address: String): String? {
    val normalized = address.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    return normalized.takeIf { it.isNotBlank() }?.let { "address:$it" }
}

internal fun parseCachedCoordinate(value: String?): Pair<Double, Double>? {
    val parts = value?.split(",")?.takeIf { it.size == 2 } ?: return null
    val latitude = parts[0].toDoubleOrNull()
    val longitude = parts[1].toDoubleOrNull()
    return if (isValidCoordinate(latitude, longitude)) latitude!! to longitude!! else null
}

internal fun isValidCoordinate(latitude: Double?, longitude: Double?): Boolean =
    latitude != null && longitude != null &&
        latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0

internal fun parseRoadGeometry(responseText: String): List<Pair<Double, Double>> {
    val json = JSONObject(responseText)
    require(json.optString("code") == "Ok") { "هندسه مسیر جاده‌ای در دسترس نیست." }
    val routes = json.getJSONArray("routes")
    require(routes.length() > 0) { "مسیر جاده‌ای پیدا نشد." }
    val coordinates = routes.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
    return List(coordinates.length()) { index ->
        val point = coordinates.getJSONArray(index)
        val longitude = point.getDouble(0)
        val latitude = point.getDouble(1)
        require(isValidCoordinate(latitude, longitude)) { "مختصات هندسه مسیر نامعتبر است." }
        latitude to longitude
    }
}

private suspend fun fetchRoadGeometry(
    startLat: Double,
    startLon: Double,
    orderedStops: List<RoutePoint>
): List<Pair<Double, Double>> = withContext(Dispatchers.IO) {
    val coordinates = buildList {
        add("$startLon,$startLat")
        orderedStops.forEach { add("${it.longitude},${it.latitude}") }
    }.joinToString(";")
    val endpoint = "https://router.project-osrm.org/route/v1/driving/$coordinates?overview=full&geometries=geojson&steps=false"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10000
        readTimeout = 25000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "PostYar-Android")
    }
    try {
        val code = connection.responseCode
        val responseText = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("سرویس هندسه مسیر پاسخ نداد (کد $code).")
        parseRoadGeometry(responseText)
    } finally {
        connection.disconnect()
    }
}

private suspend fun fetchRoadMatrix(
    startLat: Double,
    startLon: Double,
    stops: List<RoutePoint>
): RoadMatrix = withContext(Dispatchers.IO) {
    // One origin plus at most 99 delivery destinations fits OSRM Table limits.
    val coordinates = buildList {
        add("$startLon,$startLat")
        stops.forEach { add("${it.longitude},${it.latitude}") }
    }.joinToString(";")
    val endpoint = "https://router.project-osrm.org/table/v1/driving/$coordinates?annotations=distance,duration"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10000
        readTimeout = 25000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "PostYar-Android")
    }
    try {
        val code = connection.responseCode
        val responseText = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("سرویس مسیر‌یابی پاسخ نداد (کد $code).")
        val json = JSONObject(responseText)
        require(json.optString("code") == "Ok") {
            json.optString("message").ifBlank { "برای بعضی از مقصدها مسیر جاده‌ای پیدا نشد." }
        }
        fun readMatrix(name: String): Array<DoubleArray> {
            val rows = json.getJSONArray(name)
            return Array(rows.length()) { row ->
                val values = rows.getJSONArray(row)
                DoubleArray(values.length()) { col ->
                    val value = values.optDouble(col, Double.NaN)
                    require(value.isFinite() && value >= 0.0) { "برای یکی از مقصدها مسیر جاده‌ای پیدا نشد." }
                    value
                }
            }
        }
        val distances = readMatrix("distances")
        val durations = readMatrix("durations")
        val expectedSize = stops.size + 1
        require(distances.size == expectedSize && durations.size == expectedSize &&
            distances.all { it.size == expectedSize } && durations.all { it.size == expectedSize }) {
            "پاسخ ماتریس مسیر ناقص است."
        }
        RoadMatrix(distances, durations)
    } finally {
        connection.disconnect()
    }
}

internal fun optimizeRoadMatrix(costs: Array<DoubleArray>, stopCount: Int): List<Int> {
    val remaining = (0 until stopCount).toMutableList()
    val route = mutableListOf<Int>()
    var current = 0
    while (remaining.isNotEmpty()) {
        val next = remaining.minBy { costs[current][it + 1] }
        route.add(next)
        remaining.remove(next)
        current = next + 1
    }
    var improved = true
    var passes = 0
    while (improved && passes++ < 35) {
        improved = false
        outer@ for (i in 0 until route.size - 1) {
            for (k in i + 1 until route.size) {
                val candidate = route.toMutableList().apply { subList(i, k + 1).reverse() }
                if (matrixRouteCost(costs, candidate) + 0.01 < matrixRouteCost(costs, route)) {
                    route.clear()
                    route.addAll(candidate)
                    improved = true
                    break@outer
                }
            }
        }
        if (improved) continue
        outer@ for (from in route.indices) {
            val candidate = route.toMutableList()
            val stop = candidate.removeAt(from)
            for (to in 0..candidate.size) {
                val moved = candidate.toMutableList().apply { add(to, stop) }
                if (matrixRouteCost(costs, moved) + 0.01 < matrixRouteCost(costs, route)) {
                    route.clear()
                    route.addAll(moved)
                    improved = true
                    break@outer
                }
            }
        }
    }
    return route
}

internal fun matrixRouteCost(costs: Array<DoubleArray>, order: List<Int>): Double {
    var total = 0.0
    var previous = 0
    order.forEach { stop ->
        total += costs[previous][stop + 1]
        previous = stop + 1
    }
    return total
}

private fun formatDuration(seconds: Double): String {
    val minutes = (seconds / 60.0).toInt().coerceAtLeast(0)
    val hours = minutes / 60
    val remaining = minutes % 60
    return if (hours > 0) "$hours ساعت و $remaining دقیقه" else "$minutes دقیقه"
}

internal fun optimizeOpenRoute(startLat: Double, startLon: Double, points: List<RoutePoint>): List<RoutePoint> {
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

internal fun routeDistance(startLat: Double, startLon: Double, route: List<RoutePoint>): Double {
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

internal fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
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
        if (fine && runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
    }
    if (providers.isEmpty()) return null

    fun cachedLocation(maxAgeMillis: Long): Location? =
        providers.asSequence().mapNotNull { provider ->
            @Suppress("MissingPermission")
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.filter { location ->
            val age = System.currentTimeMillis() - location.time
            age in 0..maxAgeMillis && location.latitude in -90.0..90.0 &&
                location.longitude in -180.0..180.0
        }.maxByOrNull { it.time }

    // A recent cached fix is faster and works when the device is temporarily offline.
    cachedLocation(2 * 60 * 1000L)?.let { return it }

    for (provider in providers) {
        val location = withTimeoutOrNull(12_000L) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    suspendCancellableCoroutine<Location?> { continuation ->
                        val cancellation = CancellationSignal()
                        continuation.invokeOnCancellation { cancellation.cancel() }
                        try {
                            manager.getCurrentLocation(provider, cancellation, context.mainExecutor) { result ->
                                if (continuation.isActive) continuation.resume(result)
                            }
                        } catch (security: SecurityException) {
                            if (continuation.isActive) continuation.resume(null)
                        }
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
                        try {
                            @Suppress("DEPRECATION")
                            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                        } catch (security: SecurityException) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                }
            }.getOrNull()
        }
        if (location != null && location.latitude in -90.0..90.0 &&
            location.longitude in -180.0..180.0
        ) return location
    }

    // Permit a slightly older fix as a last resort, but never wait indefinitely for GPS.
    return cachedLocation(10 * 60 * 1000L)
}
