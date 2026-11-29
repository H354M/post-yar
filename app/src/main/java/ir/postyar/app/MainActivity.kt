package ir.postyar.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.mlkit.CodeScanner
import com.google.android.gms.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONObject

private data class Delivery(
    val id: Int,
    val recipient: String,
    val address: String,
    val trackingCode: String,
    val phone: String,
    val status: String = "در انتظار تحویل"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                PostYarApp()
            }
        }
    }
}

@Composable
private fun PostYarApp() {
    val context = LocalContext.current
    val activity = context as Activity
    val deliveries = remember {
        mutableStateListOf(
            Delivery(1, "علی رضایی", "کرمانشاه، خیابان مدرس، کوچه بهار", "PY-1405-001", "09120000001"),
            Delivery(2, "مریم احمدی", "کرمانشاه، بلوار طاق‌بستان، پلاک ۲۴", "PY-1405-002", "09120000002"),
            Delivery(3, "رضا کریمی", "کرمانشاه، شهرک الهیه، خیابان سوم", "PY-1405-003", "09120000003")
        )
    }

    fun addScannedParcel(rawValue: String) {
        val scanned = rawValue.trim()
        if (scanned.isBlank()) {
            Toast.makeText(context, "بارکد خالی بود", Toast.LENGTH_SHORT).show()
            return
        }

        // Barcodes may contain only a tracking number, or a JSON payload with parcel details.
        val parsed = runCatching { JSONObject(scanned) }.getOrNull()
        val code = parsed?.optString("trackingCode")
            ?.takeIf { it.isNotBlank() }
            ?: parsed?.optString("barcode")?.takeIf { it.isNotBlank() }
            ?: scanned

        val existingIndex = deliveries.indexOfFirst { it.trackingCode == code }
        if (existingIndex >= 0) {
            Toast.makeText(context, "این مرسوله قبلاً ثبت شده است", Toast.LENGTH_LONG).show()
            return
        }

        val recipient = parsed?.optString("recipient").orEmpty().ifBlank { "اطلاعات گیرنده دریافت نشده" }
        val phone = parsed?.optString("phone").orEmpty()
        val address = parsed?.optString("address").orEmpty()
            .ifBlank { "آدرس پس از اتصال به سامانه پستی دریافت می‌شود" }

        val nextId = (deliveries.maxOfOrNull { it.id } ?: 0) + 1
        deliveries.add(
            0,
            Delivery(
                id = nextId,
                recipient = recipient,
                address = address,
                trackingCode = code,
                phone = phone
            )
        )

        val message = if (parsed != null && phone.isNotBlank() && address.isNotBlank()) {
            "اطلاعات مرسوله از بارکد خوانده و ثبت شد"
        } else {
            "کد مرسوله ثبت شد؛ برای دریافت آدرس و تلفن باید به سامانه پستی متصل شویم"
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("پست‌یار", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("پنل همراه پستچی", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("مرسولات امروز")
                Text(
                    "${deliveries.size} مرسوله ثبت‌شده",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                val scanner = GmsBarcodeScanning.getClient(activity)
                scanner.startScan()
                    .addOnSuccessListener { barcode ->
                        barcode.rawValue?.let { addScannedParcel(it) }
                            ?: Toast.makeText(context, "محتوای بارکد قابل خواندن نبود", Toast.LENGTH_SHORT).show()
                    }
                    .addOnCanceledListener {
                        Toast.makeText(context, "اسکن لغو شد", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(context, "اسکنر اجرا نشد؛ Google Play services را بررسی کنید", Toast.LENGTH_LONG).show()
                    }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("اسکن بارکد مرسوله")
        }

        Spacer(Modifier.height(14.dp))
        Text("فهرست مرسولات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(deliveries, key = { it.id }) { delivery ->
                DeliveryCard(
                    delivery = delivery,
                    onNavigate = {
                        val query = Uri.encode(delivery.address)
                        val mapIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")
                        )
                        context.startActivity(mapIntent)
                    },
                    onSms = {
                        if (delivery.phone.isBlank()) {
                            Toast.makeText(context, "شماره گیرنده هنوز از سامانه دریافت نشده است", Toast.LENGTH_LONG).show()
                        } else {
                            val body = "سلام، پستچی هستم. حدود ۲ تا ۳ دقیقه دیگر به آدرس شما می‌رسم. لطفاً برای دریافت مرسوله به محل ورودی ساختمان مراجعه کنید."
                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("smsto:${delivery.phone}")
                                putExtra("sms_body", body)
                            }
                            context.startActivity(smsIntent)
                        }
                    },
                    onDelivered = {
                        val index = deliveries.indexOfFirst { it.id == delivery.id }
                        if (index >= 0) deliveries[index] = deliveries[index].copy(status = "تحویل شد")
                    },
                    onNotDelivered = {
                        val index = deliveries.indexOfFirst { it.id == delivery.id }
                        if (index >= 0) deliveries[index] = deliveries[index].copy(status = "عدم تحویل")
                    }
                )
            }
        }
    }
}

@Composable
private fun DeliveryCard(
    delivery: Delivery,
    onNavigate: () -> Unit,
    onSms: () -> Unit,
    onDelivered: () -> Unit,
    onNotDelivered: () -> Unit
) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(delivery.recipient, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(delivery.status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            Text(delivery.address)
            Text("کد رهگیری: ${delivery.trackingCode}", style = MaterialTheme.typography.bodySmall)
            if (delivery.phone.isNotBlank()) {
                Text("تلفن: ${delivery.phone}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onNavigate, modifier = Modifier.weight(1f)) { Text("مسیریابی") }
                OutlinedButton(onClick = onSms, modifier = Modifier.weight(1f)) { Text("پیامک رسیدن") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDelivered,
                    modifier = Modifier.weight(1f),
                    enabled = delivery.status == "در انتظار تحویل"
                ) { Text("تحویل شد") }
                OutlinedButton(
                    onClick = onNotDelivered,
                    modifier = Modifier.weight(1f),
                    enabled = delivery.status == "در انتظار تحویل"
                ) { Text("عدم تحویل") }
            }
        }
    }
}
