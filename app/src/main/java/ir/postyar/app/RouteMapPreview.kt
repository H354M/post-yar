package ir.postyar.app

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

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
                Text(
                    if (roadGeometry.isNotEmpty()) "خط آبی مسیر واقعی خیابانی محاسبه‌شده را نشان می‌دهد؛ برای راهنمایی لحظه‌ای و پیچ‌ها از مسیریاب انتخابی استفاده کنید." else "نقطه شروع و نشانگرهای شماره‌دار ترتیب توقف‌ها را نشان می‌دهند. به دلیل در دسترس نبودن هندسه جاده‌ای، اتصال نقاط صرفاً نمایشی است.",
                    style = MaterialTheme.typography.bodySmall
                )
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(14.dp)),
                    factory = {
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            val html = """
                                <!doctype html>
                                <html lang="fa"><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
                                <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
                                <style>html,body,#map{height:100%;margin:0;font-family:sans-serif}.pin{background:#0336ff;color:white;border:2px solid white;border-radius:50%;width:30px;height:30px;display:flex;align-items:center;justify-content:center;font-weight:bold;box-shadow:0 2px 7px #555}.origin{background:#16a36a}.leaflet-popup-content{direction:rtl;text-align:right}</style>
                                <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script></head>
                                <body><div id="map"></div><script>
                                const points=$pointsJson;
                                const roadGeometry=$geometryJson;
                                const map=L.map('map');
                                L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(map);
                                const bounds=[];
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
                    update = { }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
