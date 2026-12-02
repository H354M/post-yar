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
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class RouteOptimizationResult(
    val orderedStops: List<Delivery>,
    val updatedDeliveries: List<Delivery>,
    val message: String,
    val distanceSummary: String
)

private data class RoutePoint(val delivery: Delivery, val latitude: Double, val longitude: Double)

suspend fun optimizeDeliveryRoute(context: Context, stops: List<Delivery>, orsApiKey: String? = null): RouteOptimizationResult {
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

    val roadMatrix = orsApiKey?.trim()?.takeIf { it.isNotEmpty() }?.let {
        fetchRoadMatrix(origin.latitude, origin.longitude, resolved, it)
    }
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
        if (failed > 0) append(" مختصات ").append(failed).append(" مرسوله پیدا نشد؛ این مرسوله‌ها در مسیر پیشنهادی قرار نگرفتند.")
        if (roadMatrix != null) {
            append(" ترتیب با ماتریس زمان و مسافت شبکه خیابان‌ها و الگوریتم بهینه‌سازی توقف‌ها محاسبه شد.")
        } else {
            append(" برای محاسبه مسیر واقعی خیابان‌ها، کلید شخصی OpenRouteService را در تنظیمات مسیریابی وارد کنید؛ فعلاً از فاصله مستقیم استفاده شده است.")
        }
        append(" ")
        append(distanceSummary)
    }
    return RouteOptimizationResult(ordered.map { it.delivery }, updated, note, distanceSummary)
}

private data class RoadMatrix(val distances: Array<DoubleArray>, val durations: Array<DoubleArray>)

private suspend fun fetchRoadMatrix(
    startLat: Double,
    startLon: Double,
    stops: List<RoutePoint>,
    apiKey: String
): RoadMatrix = withContext(Dispatchers.IO) {
    val locations = JSONArray().apply {
        put(JSONArray().put(startLon).put(startLat))
        stops.forEach { put(JSONArray().put(it.longitude).put(it.latitude)) }
    }
    val body = JSONObject()
        .put("locations", locations)
        .put("metrics", JSONArray().put("distance").put("duration"))
        .put("units", "m")
    val connection = (URL("https://api.heigit.org/v2/matrix/driving-car").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15000
        readTimeout = 30000
        doOutput = true
        setRequestProperty("Authorization", apiKey)
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
    }
    try {
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val responseText = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = runCatching { JSONObject(responseText).optJSONObject("error")?.optString("message") }.getOrNull()
            throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: when (code) {
                401, 403 -> "کلید OpenRouteService معتبر نیست یا سهمیه آن تمام شده است."
                429 -> "سهمیه درخواست مسیریابی موقتاً تمام شده؛ کمی بعد دوباره تلاش کنید."
                else -> "سرویس مسیریابی پاسخ نداد (کد $code)."
            })
        }
        val json = JSONObject(responseText)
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
        require(distances.size == stops.size + 1 && durations.size == stops.size + 1) {
            "پاسخ ماتریس مسیر ناقص است."
        }
        RoadMatrix(distances, durations)
    } finally {
        connection.disconnect()
    }
}

private fun optimizeRoadMatrix(costs: Array<DoubleArray>, stopCount: Int): List<Int> {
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

private fun matrixRouteCost(costs: Array<DoubleArray>, order: List<Int>): Double {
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
