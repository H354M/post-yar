package ir.postyar.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class Delivery(
    val id: Int,
    val recipient: String,
    val address: String,
    val trackingCode: String,
    val status: String = "در انتظار تحویل"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme()) { PostYarApp() } }
    }
}

@Composable
fun PostYarApp() {
    val context = LocalContext.current
    val deliveries = remember {
        mutableStateListOf(
            Delivery(1, "علی رضایی", "کرمانشاه، خیابان مدرس، کوچه بهار", "PY-1405-001"),
            Delivery(2, "مریم احمدی", "کرمانشاه، بلوار طاق‌بستان، پلاک ۲۴", "PY-1405-002"),
            Delivery(3, "رضا کریمی", "کرمانشاه، شهرک الهیه، خیابان سوم", "PY-1405-003")
        )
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
                Text("${deliveries.size} مرسوله در مسیر", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("فهرست مرسولات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LazyColumn(\n            modifier = Modifier.weight(1f),\n            verticalArrangement = Arrangement.spacedBy(12.dp)\n        ) {
            items(deliveries, key = { it.id }) { delivery ->
                DeliveryCard(
                    delivery = delivery,
                    onNavigate = {
                        val q = Uri.encode(delivery.address)
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$q")))
                    },
                    onSms = {
                        val body = "سلام، پستچی هستم. حدود ۲ تا ۳ دقیقه دیگر به آدرس شما می‌رسم. لطفاً برای دریافت مرسوله به محل ورودی ساختمان مراجعه کنید."
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", body))
                    },
                    onDelivered = {
                        val i = deliveries.indexOfFirst { it.id == delivery.id }
                        if (i >= 0) deliveries[i] = deliveries[i].copy(status = "تحویل شد")
                    },
                    onNotDelivered = {
                        val i = deliveries.indexOfFirst { it.id == delivery.id }
                        if (i >= 0) deliveries[i] = deliveries[i].copy(status = "عدم تحویل")
                    }
                )
            }
        }
    }
}

@Composable
fun DeliveryCard(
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
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onNavigate, modifier = Modifier.weight(1f)) { Text("مسیریابی") }
                OutlinedButton(onClick = onSms, modifier = Modifier.weight(1f)) { Text("پیامک رسیدن") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDelivered, modifier = Modifier.weight(1f), enabled = delivery.status != "تحویل شد") { Text("تحویل شد") }
                OutlinedButton(onClick = onNotDelivered, modifier = Modifier.weight(1f), enabled = delivery.status == "در انتظار تحویل") { Text("عدم تحویل") }
            }
        }
    }
}
