package ir.postyar.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

internal data class CourierMapLocation(
    val latitude: Double,
    val longitude: Double,
    val isLive: Boolean,
    val accuracyMeters: Float?,
    val recordedAtMillis: Long
)

internal data class RouteMapStop(
    val title: String,
    val latitude: Double,
    val longitude: Double,
    val order: Int
)

@Composable
internal fun RouteMapPreviewDialog(
    originLatitude: Double,
    originLongitude: Double,
    stops: List<RouteMapStop>,
    roadGeometry: List<Pair<Double, Double>>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val courierLocation = remember { mutableStateOf<CourierMapLocation?>(null) }
    val followCourier = remember { mutableStateOf(true) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val lat = location.latitude
                val lon = location.longitude
                if (isValidCoordinate(lat, lon)) courierLocation.value = CourierMapLocation(lat, lon, isLive = true, accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() }, recordedAtMillis = location.time)
            }
        }
        val activeProviders = buildList {
            if (hasFine && runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) add(LocationManager.GPS_PROVIDER)
            if ((hasFine || hasCoarse) && runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) add(LocationManager.NETWORK_PROVIDER)
        }
        activeProviders.forEach { provider ->
            runCatching {
                @Suppress("MissingPermission")
                manager.getLastKnownLocation(provider)?.takeIf { cached -> System.currentTimeMillis() - cached.time in 0..120_000L }?.let { cached ->
                    if (isValidCoordinate(cached.latitude, cached.longitude)) courierLocation.value = CourierMapLocation(cached.latitude, cached.longitude, isLive = false, accuracyMeters = cached.accuracy.takeIf { cached.hasAccuracy() }, recordedAtMillis = cached.time)
                }
                @Suppress("MissingPermission")
                manager.requestLocationUpdates(provider, 3000L, 5f, listener, Looper.getMainLooper())
            }
        }
        onDispose {
            runCatching { manager.removeUpdates(listener) }
            courierLocation.value = null
        }
    }
    val geometryJson = JSONArray().apply {
        roadGeometry.forEach { (latitude, longitude) ->
            put(JSONArray().put(latitude).put(longitude))
        }
    }.toString()
    val pointsJson = JSONArray().apply {
        put(JSONObject().apply {
            put("title", "موقعیت شروع پستچی")
            put("lat", originLatitude)
            put("lon", originLongitude)
            put("kind", "origin")
        })
        stops.forEach { stop ->
            put(JSONObject().apply {
                put("title", stop.title)
                put("lat", stop.latitude)
                put("lon", stop.longitude)
                put("kind", "stop")
                put("order", stop.order)
            })
        }
    }.toString()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("نقشه مسیر مأموریت") },
        text = {
            androidx.compose.foundation.layout.Column {
                TextButton(onClick = { followCourier.value = !followCourier.value }) {
                    Text(if (followCourier.value) "دنبال‌کردن پستچی: روشن" else "دنبال‌کردن پستچی: خاموش")
                }
                Text(
                    if (roadGeometry.isNotEmpty()) "خط آبی مسیر واقعی خیابانی محاسبه‌شده را نشان می‌دهد؛ برای راهنمایی لحظه‌ای و پیچ‌ها از مسیریاب انتخابی استفاده کنید." else "نقطه شروع و نشانگرهای شماره‌دار ترتیب توقف‌ها را نشان می‌دهند. به دلیل در دسترس نبودن هندسه جاده‌ای، اتصال نقاط صرفاً نمایشی است.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    courierLocation.value?.let { current ->
                        val next = stops.firstOrNull()
                        val distance = next?.let { distanceMeters(current.latitude, current.longitude, it.latitude, it.longitude) }
                        if (distance != null) (if (current.isLive) "موقعیت زنده پستچی" else "آخرین موقعیت ثبت‌شده پستچی") + "؛ فاصله مستقیم تا توقف بعدی: " + if (distance >= 1000) String.format(java.util.Locale("fa", "IR"), "%.1f کیلومتر", distance / 1000) else String.format(java.util.Locale("fa", "IR"), "%.0f متر", distance)
                        else if (current.isLive) "موقعیت زنده پستچی فعال است" else "آخرین موقعیت ثبت‌شده پستچی نمایش داده می‌شود"
                    } ?: "در انتظار دریافت موقعیت GPS پستچی…",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
                courierLocation.value?.let { current ->
                    val ageSeconds = ((System.currentTimeMillis() - current.recordedAtMillis).coerceAtLeast(0L) / 1000L)
                    val accuracyText = current.accuracyMeters?.let {
                        "دقت اعلام‌شده GPS: حدود ±" + String.format(java.util.Locale("fa", "IR"), "%.0f", it) + " متر"
                    } ?: "دقت GPS توسط دستگاه اعلام نشده است"
                    val freshnessText = if (current.isLive) "به‌روزرسانی تازه" else if (ageSeconds < 60) "ثبت‌شده حدود $ageSeconds ثانیه پیش" else "ثبت‌شده حدود ${ageSeconds / 60} دقیقه پیش"
                    val lowAccuracy = current.accuracyMeters?.let { it > 50f } == true
                    Text(
                        "$accuracyText؛ $freshnessText" + if (lowAccuracy) "؛ دقت موقعیت پایین است، قبل از حرکت محل را بررسی کنید" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lowAccuracy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(14.dp)),
                    factory = {
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String?) {
                                    view.evaluateJavascript("window.setFollowCourier(${followCourier.value})", null)
                                    courierLocation.value?.let { current ->
                                        view.evaluateJavascript("window.updateCourier(${current.latitude},${current.longitude},${current.isLive},${current.accuracyMeters ?: "null"})", null)
                                    }
                                }
                            }
                            val html = """
                                <!doctype html>
                                <html lang="fa"><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
                                <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
                                <style>html,body,#map{height:100%;margin:0;font-family:sans-serif}.pin{background:#0336ff;color:white;border:2px solid white;border-radius:50%;width:30px;height:30px;display:flex;align-items:center;justify-content:center;font-weight:bold;box-shadow:0 2px 7px #555}.origin{background:#16a36a}.courier{background:#9a6a45}.courier.live{background:#ef7b24}.leaflet-popup-content{direction:rtl;text-align:right}</style>
                                <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script></head>
                                <body><div id="map"></div><script>
                                const points=$pointsJson;
                                const roadGeometry=$geometryJson;
                                const map=L.map('map');
                                L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(map);
                                const bounds=[];
                                let courierMarker=null;
                                let accuracyCircle=null;
                                let followCourier=true;
                                window.setFollowCourier=(enabled)=>{
                                  followCourier=!!enabled;
                                  if(followCourier && courierMarker) map.panTo(courierMarker.getLatLng(),{animate:true,duration:.5});
                                };
                                window.updateCourier=(lat,lon,isLive,accuracy)=>{
                                  const ll=[lat,lon];
                                  if(!courierMarker){
                                    const el=document.createElement('div'); el.className='pin courier '+(isLive?'live':''); el.textContent='ش';
                                    courierMarker=L.marker(ll,{icon:L.divIcon({html:el.outerHTML,className:'',iconSize:[30,30],iconAnchor:[15,15]})}).addTo(map);
                                    courierMarker.bindPopup(isLive?'موقعیت زنده پستچی':'آخرین موقعیت ثبت‌شده پستچی');
                                  } else { courierMarker.setLatLng(ll); courierMarker.setPopupContent(isLive?'موقعیت زنده پستچی':'آخرین موقعیت ثبت‌شده پستچی'); }
                                    courierMarker.setIcon(L.divIcon({html:'<div class="pin courier '+(isLive?'live':'')+'">ش</div>',className:'',iconSize:[30,30],iconAnchor:[15,15]}));
                                  if(accuracyCircle) map.removeLayer(accuracyCircle);
                                  accuracyCircle=null;
                                  if(accuracy!==null && Number.isFinite(accuracy) && accuracy>0){
                                    accuracyCircle=L.circle(ll,{radius:accuracy,color:accuracy>50?'#d97706':'#16a36a',weight:2,fillOpacity:.10}).addTo(map);
                                  }
                                  if(followCourier) map.panTo(ll,{animate:true,duration:.5});
                                };
                                points.forEach(p=>{
                                  const ll=[p.lat,p.lon]; bounds.push(ll);
                                  const el=document.createElement('div'); el.className='pin '+(p.kind==='origin'?'origin':''); el.textContent=p.kind==='origin'?'پ':p.order;
                                  const marker=L.marker(ll,{icon:L.divIcon({html:el.outerHTML,className:'',iconSize:[30,30],iconAnchor:[15,15]})}).addTo(map);
                                  marker.bindPopup(p.title);
                                });
                                if(roadGeometry.length>1){
                                  const roadLine=roadGeometry.map(p=>[p[0],p[1]]);
                                  L.polyline(roadLine,{color:'#0336ff',weight:5,opacity:.85}).addTo(map);
                                  roadLine.forEach(p=>bounds.push(p));
                                } else if(points.length>1){
                                  L.polyline(points.map(p=>[p.lat,p.lon]),{color:'#8a94a8',weight:3,opacity:.7,dashArray:'8 8'}).addTo(map);
                                }
                                if(bounds.length)map.fitBounds(bounds,{padding:[28,28],maxZoom:15});
                                </script></body></html>
                            """.trimIndent()
                            loadDataWithBaseURL("https://unpkg.com/", html, "text/html", "UTF-8", null)
                        }
                    },
                    update = { webView ->
                        webView.evaluateJavascript("window.setFollowCourier(${followCourier.value})", null)
                        courierLocation.value?.let { current ->
                            webView.evaluateJavascript("window.updateCourier(${current.latitude},${current.longitude},${current.isLive},${current.accuracyMeters ?: "null"})", null)
                        }
                    }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
