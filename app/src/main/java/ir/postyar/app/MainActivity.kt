package ir.postyar.app

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import com.google.zxing.integration.android.IntentIntegrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val PostBlue = Color(0xFF0336FF)
private val PostNavy = Color(0xFF102B66)
private val PostYellow = Color(0xFFFFDE03)
private val ElectricBlue = Color(0xFF0336FF)
private val BrightTurquoise = Color(0xFF00A9C7)
private val VividGreen = Color(0xFF16A36A)
private val Amber = Color(0xFFFFB900)
private val CoralRed = Color(0xFFE34D59)
private val ModernPurple = Color(0xFF7657D6)
private val PageBackground = Color(0xFFF4F7FF)
private val MutedText = Color(0xFF66738D)
private val SuccessGreen = VividGreen
private val WarningOrange = Amber

private data class BackupSnapshot(
    val parcels: List<Delivery>,
    val shifts: List<ShiftRecord>,
    val events: List<ParcelStatusEvent>
)

private data class CsvImportPreview(
    val parcels: List<Delivery>,
    val skipped: Int,
    val issues: List<String>
)

private fun parseCsvRows(content: String): List<List<String>> {
    val text = content.removePrefix("\uFEFF")
    val firstLine = text.substringBefore('\n')
    val delimiter = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var index = 0
    while (index < text.length) {
        val char = text[index]
        when {
            char == '"' && quoted && index + 1 < text.length && text[index + 1] == '"' -> {
                cell.append('"'); index++
            }
            char == '"' -> quoted = !quoted
            char == delimiter && !quoted -> {
                row.add(cell.toString()); cell.setLength(0)
            }
            (char == '\n' || char == '\r') && !quoted -> {
                row.add(cell.toString()); cell.setLength(0)
                if (row.any { it.isNotBlank() }) rows.add(row)
                row = mutableListOf()
                if (char == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
            }
            else -> cell.append(char)
        }
        index++
    }
    row.add(cell.toString())
    if (row.any { it.isNotBlank() }) rows.add(row)
    return rows
}

private val PostYarFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private fun enlargedTypography(): Typography {
    val base = Typography()
    fun androidx.compose.ui.text.TextStyle.bump() = copy(
        fontSize = fontSize * 1.3f,
        fontFamily = PostYarFontFamily
    )
    return base.copy(
        displayLarge = base.displayLarge.bump(), displayMedium = base.displayMedium.bump(), displaySmall = base.displaySmall.bump(),
        headlineLarge = base.headlineLarge.bump(), headlineMedium = base.headlineMedium.bump(), headlineSmall = base.headlineSmall.bump(),
        titleLarge = base.titleLarge.bump(), titleMedium = base.titleMedium.bump(), titleSmall = base.titleSmall.bump(),
        bodyLarge = base.bodyLarge.bump(), bodyMedium = base.bodyMedium.bump(), bodySmall = base.bodySmall.bump(),
        labelLarge = base.labelLarge.bump(), labelMedium = base.labelMedium.bump(), labelSmall = base.labelSmall.bump()
    )
}

class MainActivity : ComponentActivity() {
    private var scanResultHandler: ((String) -> Unit)? = null
    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val scan = IntentIntegrator.parseActivityResult(result.resultCode, result.data)
        if (scan?.contents != null) scanResultHandler?.invoke(scan.contents)
        else if (result.resultCode != RESULT_CANCELED) {
            Toast.makeText(this, "بارکدی خوانده نشد؛ دوباره تلاش کنید", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startParcelScan(onResult: (String) -> Unit) {
        scanResultHandler = onResult
        val intent = IntentIntegrator(this)
            .setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES)
            .setPrompt("بارکد مرسوله را مقابل دوربین قرار دهید")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
            .createScanIntent()
        scanLauncher.launch(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val parcelDao = ParcelDatabase.get(this).parcelDao()
        setContent {
            val colors = lightColorScheme(
                primary = PostBlue,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE8EEFF),
                onPrimaryContainer = PostNavy,
                secondary = BrightTurquoise,
                onSecondary = Color.White,
                tertiary = ModernPurple,
                error = CoralRed,
                background = PageBackground,
                surface = Color.White,
                onSurface = Color(0xFF17243A),
                onSurfaceVariant = MutedText
            )
            MaterialTheme(colorScheme = colors, typography = enlargedTypography()) {
                CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PostYarApp(parcelDao = parcelDao, onScan = { callback -> startParcelScan(callback) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimatedActionIcon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, tween(130), label = "action-icon-scale")
    val rotation by animateFloatAsState(if (pressed) -9f else 0f, tween(130), label = "action-icon-rotation")
    Icon(imageVector, contentDescription, tint = tint, modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = rotation })
}

@Composable
private fun AnimatedNavIcon(imageVector: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean) {
    val scale by animateFloatAsState(if (selected) 1.16f else 1f, tween(190), label = "navigation-icon-scale")
    Icon(imageVector, contentDescription = null, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostYarApp(parcelDao: ParcelDao, onScan: ((String) -> Unit) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deliveries by parcelDao.observeAll().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf("همه") }
    var searchQuery by remember { mutableStateOf("") }
    var employeeCode by remember { mutableStateOf(context.getSharedPreferences("postyar_session", android.content.Context.MODE_PRIVATE).getString("employee_code", "").orEmpty()) }
    var isLoggedIn by remember { mutableStateOf(employeeCode.isNotBlank()) }
    val shiftPrefs = remember { context.getSharedPreferences("postyar_shift", android.content.Context.MODE_PRIVATE) }
    var shiftStartedAt by remember { mutableStateOf(shiftPrefs.getLong("started_at", 0L).takeIf { it > 0L }) }
    var activeShiftId by remember { mutableStateOf(shiftPrefs.getString("shift_id", null)) }
    val shiftHistory by parcelDao.observeShiftHistory().collectAsState(initial = emptyList())
    val statusHistory by parcelDao.observeStatusHistory().collectAsState(initial = emptyList())

    var pendingRestore by remember { mutableStateOf<BackupSnapshot?>(null) }
    var pendingCsvImport by remember { mutableStateOf<CsvImportPreview?>(null) }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val jsonText = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("فایل قابل خواندن نیست")
                    val root = JSONObject(jsonText)
                    require(root.optString("format") == "postyar-backup") { "قالب فایل پشتیبان معتبر نیست" }
                    require(root.optInt("version", -1) == 1) { "نسخه فایل پشتیبان پشتیبانی نمی‌شود" }
                    val parcelArray = root.getJSONArray("parcels")
                    val shiftArray = root.getJSONArray("shifts")
                    val eventArray = root.getJSONArray("statusHistory")
                    val restoredParcels = (0 until parcelArray.length()).map { index ->
                        val item = parcelArray.getJSONObject(index)
                        Delivery(
                            id = item.getInt("id"),
                            recipient = item.optString("recipient"),
                            address = item.optString("address"),
                            trackingCode = item.optString("trackingCode").trim(),
                            phone = item.optString("phone"),
                            status = item.optString("status", "در انتظار تحویل"),
                            failureReason = item.optString("failureReason").takeUnless { item.isNull("failureReason") || it == "null" },
                            shiftId = item.optString("shiftId").takeUnless { item.isNull("shiftId") || it == "null" },
                            deliveredAt = if (item.isNull("deliveredAt")) null else item.getLong("deliveredAt"),
                            note = item.optString("note"),
                            photoUri = null,
                            photoCapturedAt = null,
                            deliveredTo = item.optString("deliveredTo").takeUnless { item.isNull("deliveredTo") || it == "null" },
                            latitude = if (item.isNull("latitude")) null else item.optDouble("latitude"),
                            longitude = if (item.isNull("longitude")) null else item.optDouble("longitude")
                        )
                    }
                    val normalizedCodes = restoredParcels.map { it.trackingCode.lowercase(java.util.Locale.ROOT) }
                    require(restoredParcels.all { it.trackingCode.isNotBlank() }) { "یکی از مرسوله‌ها کد رهگیری ندارد" }
                    require(normalizedCodes.distinct().size == normalizedCodes.size) { "کد رهگیری تکراری در فایل وجود دارد" }
                    val restoredShifts = (0 until shiftArray.length()).map { index ->
                        val item = shiftArray.getJSONObject(index)
                        ShiftRecord(
                            id = item.getString("id"),
                            employeeCode = item.optString("employeeCode"),
                            startedAt = item.getLong("startedAt"),
                            endedAt = if (item.isNull("endedAt")) null else item.getLong("endedAt"),
                            totalCount = item.optInt("totalCount"),
                            deliveredCount = item.optInt("deliveredCount"),
                            failedCount = item.optInt("failedCount"),
                            pendingCount = item.optInt("pendingCount")
                        )
                    }
                    val parcelIds = restoredParcels.map { it.id }.toSet()
                    val restoredEvents = (0 until eventArray.length()).map { index ->
                        val item = eventArray.getJSONObject(index)
                        ParcelStatusEvent(
                            id = item.optInt("id"),
                            parcelId = item.getInt("parcelId"),
                            status = item.getString("status"),
                            reason = item.optString("reason").takeUnless { item.isNull("reason") || it == "null" },
                            deliveredTo = item.optString("deliveredTo").takeUnless { item.isNull("deliveredTo") || it == "null" },
                            changedAt = item.getLong("changedAt")
                        )
                    }
                    require(restoredEvents.all { it.parcelId in parcelIds }) { "سوابق وضعیت به مرسوله ناموجود متصل هستند" }
                    pendingRestore = BackupSnapshot(restoredParcels, restoredShifts, restoredEvents)
                }.onFailure {
                    Toast.makeText(context, it.message ?: "فایل پشتیبان معتبر نیست", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val parcels = parcelDao.getAllParcels()
                    val shifts = parcelDao.getAllShifts()
                    val events = parcelDao.getAllStatusEvents()
                    val backup = JSONObject().apply {
                        put("format", "postyar-backup")
                        put("version", 1)
                        put("createdAt", System.currentTimeMillis())
                        put("parcels", org.json.JSONArray().apply {
                            parcels.forEach { item ->
                                put(JSONObject().apply {
                                    put("id", item.id)
                                    put("recipient", item.recipient)
                                    put("address", item.address)
                                    put("trackingCode", item.trackingCode)
                                    put("phone", item.phone)
                                    put("status", item.status)
                                    put("failureReason", item.failureReason ?: JSONObject.NULL)
                                    put("shiftId", item.shiftId ?: JSONObject.NULL)
                                    put("deliveredAt", item.deliveredAt ?: JSONObject.NULL)
                                    put("note", item.note)
                                    put("photoUri", item.photoUri ?: JSONObject.NULL)
                                    put("photoCapturedAt", item.photoCapturedAt ?: JSONObject.NULL)
                                    put("deliveredTo", item.deliveredTo ?: JSONObject.NULL)
                                    put("latitude", item.latitude ?: JSONObject.NULL)
                                    put("longitude", item.longitude ?: JSONObject.NULL)
                                })
                            }
                        })
                        put("shifts", org.json.JSONArray().apply {
                            shifts.forEach { item ->
                                put(JSONObject().apply {
                                    put("id", item.id)
                                    put("employeeCode", item.employeeCode)
                                    put("startedAt", item.startedAt)
                                    put("endedAt", item.endedAt ?: JSONObject.NULL)
                                    put("totalCount", item.totalCount)
                                    put("deliveredCount", item.deliveredCount)
                                    put("failedCount", item.failedCount)
                                    put("pendingCount", item.pendingCount)
                                })
                            }
                        })
                        put("statusHistory", org.json.JSONArray().apply {
                            events.forEach { item ->
                                put(JSONObject().apply {
                                    put("id", item.id)
                                    put("parcelId", item.parcelId)
                                    put("status", item.status)
                                    put("reason", item.reason ?: JSONObject.NULL)
                                    put("deliveredTo", item.deliveredTo ?: JSONObject.NULL)
                                    put("changedAt", item.changedAt)
                                })
                            }
                        })
                    }
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(backup.toString(2).toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open backup destination")
                    Toast.makeText(context, "نسخه پشتیبان با موفقیت ذخیره شد", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "ساخت نسخه پشتیبان انجام نشد", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csvText = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    } ?: error("فایل قابل خواندن نیست")
                    val rows = parseCsvRows(csvText)
                    require(rows.size >= 2) { "فایل CSV خالی است یا ردیفی ندارد" }
                    val headers = rows.first().map { it.trim().removePrefix("\uFEFF") }
                    fun column(vararg names: String): Int = headers.indexOfFirst { it in names }
                    val trackingIndex = column("کد رهگیری", "trackingCode", "barcode")
                    val recipientIndex = column("نام گیرنده", "recipient", "گیرنده")
                    val addressIndex = column("نشانی", "آدرس", "address")
                    val phoneIndex = column("شماره تماس", "تلفن", "phone")
                    val noteIndex = column("یادداشت", "note")
                    require(trackingIndex >= 0) { "ستون کد رهگیری در فایل پیدا نشد" }
                    require(recipientIndex >= 0 && addressIndex >= 0) { "ستون نام گیرنده یا نشانی در فایل پیدا نشد" }
                    val knownCodes = parcelDao.getAllParcels().map { it.trackingCode.trim().lowercase(java.util.Locale.ROOT) }.toMutableSet()
                    val imported = mutableListOf<Delivery>()
                    val issues = mutableListOf<String>()
                    var skipped = 0
                    rows.drop(1).forEachIndexed { rowIndex, row ->
                        fun value(index: Int) = if (index >= 0) row.getOrNull(index)?.trim().orEmpty() else ""
                        val code = value(trackingIndex)
                        if (code.isBlank()) {
                            skipped++
                            if (issues.size < 5) issues.add("ردیف ${rowIndex + 2}: کد رهگیری خالی است")
                        } else if (!knownCodes.add(code.lowercase(java.util.Locale.ROOT))) {
                            skipped++
                            if (issues.size < 5) issues.add("ردیف ${rowIndex + 2}: کد رهگیری تکراری است")
                        } else {
                            imported.add(Delivery(
                                recipient = value(recipientIndex).ifBlank { "نامشخص" },
                                address = value(addressIndex).ifBlank { "نشانی ثبت نشده" },
                                trackingCode = code,
                                phone = value(phoneIndex),
                                note = value(noteIndex)
                            ))
                        }
                    }
                    require(imported.isNotEmpty()) { "هیچ مرسوله جدید و معتبری برای ورود پیدا نشد" }
                    pendingCsvImport = CsvImportPreview(imported, skipped, issues)
                }.onFailure {
                    Toast.makeText(context, it.message ?: "خواندن فایل CSV ناموفق بود", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val parcels = withContext(Dispatchers.IO) { parcelDao.getAllParcels() }
                    fun csvCell(value: String): String {
                        val safe = if (value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@")) "'$value" else value
                        return "\"" + safe.replace("\"", "\"\"") + "\""
                    }
                    val headers = listOf("شناسه", "نام گیرنده", "کد رهگیری", "شماره تماس", "نشانی", "وضعیت", "علت عدم تحویل", "تحویل‌گیرنده", "زمان تحویل", "یادداشت", "شناسه مأموریت")
                    val rows = parcels.map { item ->
                        listOf(item.id.toString(), item.recipient, item.trackingCode, item.phone, item.address,
                            item.status, item.failureReason.orEmpty(), item.deliveredTo.orEmpty(),
                            item.deliveredAt?.let { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(it)) }.orEmpty(),
                            item.note, item.shiftId.orEmpty())
                    }
                    val csvText = (listOf(headers) + rows).joinToString("\r\n") { row -> row.joinToString(",") { csvCell(it) } }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                            output.write(csvText.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open CSV destination")
                    }
                    Toast.makeText(context, "فایل CSV شامل ${parcels.size} مرسوله ذخیره شد", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "خروجی CSV ذخیره نشد", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (!isLoggedIn) {
        LoginScreen(onLogin = { code ->
            context.getSharedPreferences("postyar_session", android.content.Context.MODE_PRIVATE)
                .edit().putString("employee_code", code).apply()
            employeeCode = code
            isLoggedIn = true
        })
        return
    }

    fun scanParcel() {
        onScan { raw ->
            val parsed = runCatching { JSONObject(raw.trim()) }.getOrNull()
            val code = parsed?.optString("trackingCode")?.takeIf { it.isNotBlank() }
                ?: parsed?.optString("barcode")?.takeIf { it.isNotBlank() }
                ?: raw.trim()
            scope.launch {
                val duplicate = deliveries.any { it.trackingCode == code }
                if (duplicate) {
                    Toast.makeText(context, "این مرسوله قبلاً ثبت شده است", Toast.LENGTH_LONG).show()
                    return@launch
                }
                val inserted = parcelDao.insert(
                    Delivery(
                        recipient = parsed?.optString("recipient").orEmpty().ifBlank { "اطلاعات گیرنده دریافت نشده" },
                        address = parsed?.optString("address").orEmpty().ifBlank { "آدرس پس از اتصال به سامانه پستی دریافت می‌شود" },
                        trackingCode = code,
                        phone = parsed?.optString("phone").orEmpty()
                    )
                )
                Toast.makeText(
                    context,
                    if (inserted == -1L) "این مرسوله قبلاً ثبت شده است"
                    else if (parsed != null && parsed.optString("phone").isNotBlank() && parsed.optString("address").isNotBlank()) "مرسوله با اطلاعات کامل ذخیره شد"
                    else "کد مرسوله ذخیره شد؛ برای مشخصات کامل باید به سامانه پستی متصل شویم",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun openMap(delivery: Delivery) {
        val address = delivery.address.trim()
        if (address.isBlank() || address.contains("پس از اتصال به سامانه پستی") || address.contains("دریافت نشده")) {
            Toast.makeText(context, "آدرس معتبر این مرسوله ثبت نشده است", Toast.LENGTH_LONG).show()
            return
        }
        val latitude = delivery.latitude
        val longitude = delivery.longitude
        val hasCoordinates = latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
        val geoUri = if (hasCoordinates) {
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(delivery.recipient.ifBlank { address })})")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(address)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, geoUri)
        runCatching {
            context.startActivity(Intent.createChooser(intent, "انتخاب برنامه مسیریابی"))
        }.onFailure {
            Toast.makeText(context, "هیچ برنامه مسیریابی سازگاری پیدا نشد", Toast.LENGTH_SHORT).show()
        }
    }

    fun openMultiMap(selected: List<Delivery>) {
        val valid = selected.filter {
            it.address.isNotBlank() &&
                !it.address.contains("پس از اتصال به سامانه پستی") &&
                !it.address.contains("دریافت نشده")
        }
        if (valid.size < 2) {
            Toast.makeText(context, "برای مسیریابی چندمرسوله‌ای حداقل دو آدرس کامل و معتبر لازم است", Toast.LENGTH_LONG).show()
            return
        }
        if (valid.size > 10) {
            Toast.makeText(context, "در هر نوبت حداکثر ۱۰ مقصد را انتخاب کنید", Toast.LENGTH_LONG).show()
            return
        }
        val destination = Uri.encode(valid.last().address)
        val waypoints = valid.dropLast(1).joinToString("|") { Uri.encode(it.address) }
        val url = "https://www.google.com/maps/dir/?api=1&destination=$destination&waypoints=$waypoints&travelmode=driving"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, "امکان باز کردن مسیر در نقشه وجود ندارد", Toast.LENGTH_SHORT).show() }
    }

    fun sendSms(delivery: Delivery) {
        if (delivery.phone.isBlank()) {
            Toast.makeText(context, "شماره گیرنده هنوز از سامانه دریافت نشده است", Toast.LENGTH_LONG).show()
            return
        }
        val body = "سلام، پستچی هستم. حدود ۲ تا ۳ دقیقه دیگر به آدرس شما می‌رسم. لطفاً برای دریافت مرسوله به محل ورودی ساختمان مراجعه کنید."
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${delivery.phone}")
            putExtra("sms_body", body)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "برنامه پیامک در دسترس نیست", Toast.LENGTH_SHORT).show() }
    }

    fun updateStatus(delivery: Delivery, status: String, failureReason: String? = null, deliveredTo: String? = null) {
        scope.launch {
            val changedAt = System.currentTimeMillis()
            val receiver = if (status == "تحویل شد") deliveredTo?.trim()?.takeIf { it.isNotBlank() } else null
            parcelDao.update(delivery.copy(
                status = status,
                failureReason = if (status == "عدم تحویل") failureReason else null,
                deliveredAt = if (status == "تحویل شد") changedAt else null,
                deliveredTo = receiver
            ))
            parcelDao.insertStatusEvent(
                ParcelStatusEvent(
                    parcelId = delivery.id,
                    status = status,
                    reason = if (status == "عدم تحویل") failureReason else null,
                    deliveredTo = receiver,
                    changedAt = changedAt
                )
            )
        }
    }

    val pending = deliveries.count { it.status == "در انتظار تحویل" }
    val delivered = deliveries.count { it.status == "تحویل شد" }
    val failed = deliveries.count { it.status == "عدم تحویل" }

    pendingCsvImport?.let { preview ->
        AlertDialog(
            onDismissRequest = { pendingCsvImport = null },
            title = { Text("پیش‌نمایش ورود گروهی مرسوله‌ها") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مرسوله‌های آماده ثبت: ${preview.parcels.size}")
                    Text("ردیف‌های ردشده یا تکراری: ${preview.skipped}", color = if (preview.skipped > 0) WarningOrange else SuccessGreen)
                    Text("مرسوله‌های جدید با وضعیت «در انتظار تحویل» ثبت می‌شوند؛ اطلاعات قبلی تغییر نمی‌کند.")
                    preview.issues.forEach { Text(it, color = WarningOrange, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val data = preview.parcels
                    pendingCsvImport = null
                    scope.launch {
                        var insertedCount = 0
                        data.forEach { item ->
                            if (parcelDao.insert(item) != -1L) insertedCount++
                        }
                        Toast.makeText(context, "${insertedCount} مرسوله از فایل CSV ثبت شد", Toast.LENGTH_LONG).show()
                    }
                }) { Text("ثبت مرسوله‌ها") }
            },
            dismissButton = { TextButton(onClick = { pendingCsvImport = null }) { Text("انصراف") } }
        )
    }

    pendingRestore?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("تأیید بازیابی نسخه پشتیبان") },
            text = {
                Text("با ادامه، اطلاعات فعلی این دستگاه حذف و با ${snapshot.parcels.size} مرسوله، ${snapshot.shifts.size} مأموریت و ${snapshot.events.size} سابقه موجود در فایل جایگزین می‌شود. این عملیات قابل بازگشت نیست.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val data = snapshot
                    pendingRestore = null
                    scope.launch {
                        runCatching {
                            parcelDao.replaceAllData(data.parcels, data.shifts, data.events)
                            shiftPrefs.edit().remove("started_at").remove("shift_id").apply()
                            shiftStartedAt = null
                            activeShiftId = null
                            Toast.makeText(context, "اطلاعات با موفقیت بازیابی شد", Toast.LENGTH_LONG).show()
                        }.onFailure {
                            Toast.makeText(context, "بازیابی انجام نشد؛ اطلاعات قبلی حفظ شدند", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("جایگزینی و بازیابی") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("انصراف") }
            }
        )
    }

    Scaffold(
        containerColor = PageBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("پست‌یار", fontWeight = FontWeight.Bold, fontSize = 27.sp)
                        Text("دستیار هوشمند توزیع مرسولات", fontSize = 14.sp, color = MutedText)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        context.getSharedPreferences("postyar_session", android.content.Context.MODE_PRIVATE).edit().remove("employee_code").apply()
                        employeeCode = ""
                        isLoggedIn = false
                    }) { Text("خروج") }
                    Surface(shape = CircleShape, color = Color(0xFFE8EEFA), modifier = Modifier.padding(end = 12.dp)) {
                        Text("پ", modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp), color = PostBlue, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PageBackground)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { AnimatedNavIcon(Icons.Outlined.Home, selectedTab == 0) },
                    label = { Text("خانه") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { AnimatedNavIcon(Icons.Outlined.Inventory2, selectedTab == 1) },
                    label = { Text("مرسولات") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { AnimatedNavIcon(Icons.Outlined.Assignment, selectedTab == 2) },
                    label = { Text("گزارش‌ها") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { AnimatedNavIcon(Icons.Outlined.Person, selectedTab == 3) },
                    label = { Text("حساب") }
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == 0 || selectedTab == 1) {
                FloatingActionButton(
                    onClick = { scanParcel() },
                    containerColor = PostBlue,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("اسکن مرسوله", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    ) { padding ->
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "postyar-page-transition"
        ) { page ->
        when (page) {
            0 -> HomeScreen(
                modifier = Modifier.padding(padding),
                total = deliveries.size,
                pending = pending,
                delivered = delivered,
                failed = failed,
                nextDelivery = deliveries.firstOrNull { it.status == "در انتظار تحویل" },
                onNavigate = { it?.let { item -> openMap(item) } },
                onSms = { it?.let { item -> sendSms(item) } }
            )
            1 -> ParcelScreen(
                modifier = Modifier.padding(padding),
                deliveries = deliveries,
                statusHistory = statusHistory,
                selectedFilter = selectedFilter,
                onFilterChange = { selectedFilter = it },
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onNavigate = { openMap(it) },
                onSms = { sendSms(it) },
                onDelivered = { delivery, receiver -> updateStatus(delivery, "تحویل شد", deliveredTo = receiver) },
                onNotDelivered = { delivery, reason -> updateStatus(delivery, "عدم تحویل", reason) },
                onSaveEdit = { edited -> scope.launch { parcelDao.update(edited) } },
                onAdd = { item ->
                    scope.launch {
                        val inserted = parcelDao.insert(item)
                        Toast.makeText(
                            context,
                            if (inserted == -1L) "این کد رهگیری قبلاً ثبت شده است" else "مرسوله با موفقیت ثبت شد",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onDelete = { item -> scope.launch { parcelDao.delete(item) } },
                onMultiNavigate = { selected -> openMultiMap(selected) },
                activeShiftId = activeShiftId,
                onAssignToShift = { item ->
                    val currentShift = activeShiftId
                    if (currentShift != null) scope.launch {
                        parcelDao.update(item.copy(shiftId = if (item.shiftId == currentShift) null else currentShift))
                    }
                }
            )
            2 -> PerformanceScreen(
                modifier = Modifier.padding(padding),
                employeeCode = employeeCode,
                shiftStartedAt = shiftStartedAt,
                activeShiftId = activeShiftId,
                deliveries = deliveries,
                shiftHistory = shiftHistory,
                latestStatusEvent = statusHistory.firstOrNull(),
                latestStatusParcel = statusHistory.firstOrNull()?.let { event -> deliveries.firstOrNull { it.id == event.parcelId } },
                onUndoLatestStatus = {
                    val event = statusHistory.firstOrNull()
                    val parcel = event?.let { latest -> deliveries.firstOrNull { it.id == latest.parcelId } }
                    if (event != null && parcel != null && parcel.status == event.status) {
                        scope.launch {
                            val previous = parcelDao.getStatusEventsForParcel(parcel.id).firstOrNull { it.id != event.id }
                            parcelDao.update(parcel.copy(
                                status = previous?.status ?: "در انتظار تحویل",
                                failureReason = previous?.reason,
                                deliveredTo = previous?.deliveredTo,
                                deliveredAt = if (previous?.status == "تحویل شد") previous.changedAt else null
                            ))
                            parcelDao.deleteStatusEvent(event)
                            Toast.makeText(context, "آخرین تغییر وضعیت برگردانده شد", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "امکان بازگردانی این تغییر وجود ندارد", Toast.LENGTH_SHORT).show()
                    }
                },
                onExportBackup = { backupLauncher.launch("postyar-backup-${System.currentTimeMillis()}.json") },
                onExportCsv = { csvLauncher.launch("postyar-parcels-${System.currentTimeMillis()}.csv") },
                onImportBackup = { restoreLauncher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                onImportCsv = { csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "text/plain")) },
                onShiftToggle = {
                    if (shiftStartedAt == null) {
                        val started = System.currentTimeMillis()
                        val newShiftId = java.util.UUID.randomUUID().toString()
                        shiftPrefs.edit().putLong("started_at", started).putString("shift_id", newShiftId).apply()
                        activeShiftId = newShiftId
                        shiftStartedAt = started
                        scope.launch {
                            parcelDao.insertShift(ShiftRecord(id = newShiftId, employeeCode = employeeCode, startedAt = started))
                        }
                        Toast.makeText(context, "مأموریت توزیع آغاز شد", Toast.LENGTH_SHORT).show()
                    } else {
                        val endingAt = System.currentTimeMillis()
                        val finishedId = activeShiftId
                        val finishedParcels = deliveries.filter { it.shiftId == finishedId }
                        val finishedDelivered = finishedParcels.count { it.status == "تحویل شد" }
                        val finishedFailed = finishedParcels.count { it.status == "عدم تحویل" }
                        scope.launch {
                            if (finishedId != null) {
                                parcelDao.saveShift(
                                    ShiftRecord(
                                        id = finishedId,
                                        employeeCode = employeeCode,
                                        startedAt = shiftStartedAt ?: endingAt,
                                        endedAt = endingAt,
                                        totalCount = finishedParcels.size,
                                        deliveredCount = finishedDelivered,
                                        failedCount = finishedFailed,
                                        pendingCount = finishedParcels.size - finishedDelivered - finishedFailed
                                    )
                                )
                            }
                        }
                        shiftPrefs.edit().remove("started_at").remove("shift_id").apply()
                        activeShiftId = null
                        shiftStartedAt = null
                        Toast.makeText(context, "گزارش مأموریت ذخیره شد", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            else -> AccountScreen(
                modifier = Modifier.padding(padding),
                employeeCode = employeeCode,
                onLogout = {
                    context.getSharedPreferences("postyar_session", android.content.Context.MODE_PRIVATE).edit().remove("employee_code").apply()
                    employeeCode = ""
                    isLoggedIn = false
                },
                onExportBackup = { backupLauncher.launch("postyar-backup-${System.currentTimeMillis()}.json") },
                onExportCsv = { csvLauncher.launch("postyar-parcels-${System.currentTimeMillis()}.csv") },
                onImportBackup = { restoreLauncher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                onImportCsv = { csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "text/plain")) }
            )
        }
        }
    }
}


@Composable
private fun AccountScreen(
    modifier: Modifier,
    employeeCode: String,
    onLogout: () -> Unit,
    onExportBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onImportBackup: () -> Unit,
    onImportCsv: () -> Unit
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("حساب و تنظیمات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("اطلاعات حساب کاربری و مدیریت داده‌های برنامه", color = MutedText)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("پروفایل پستچی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("شماره پرسنلی", color = MutedText)
                    Text(employeeCode, fontWeight = FontWeight.Bold, color = PostBlue)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("وضعیت حساب", color = MutedText)
                    Text("ورود آزمایشی روی دستگاه", fontWeight = FontWeight.SemiBold, color = WarningOrange)
                }
                Text("اطلاعات شیفت و منطقه پس از اتصال به سامانه سازمانی نمایش داده می‌شود.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("خروج از حساب")
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("مدیریت اطلاعات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                OutlinedButton(onClick = onExportBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("خروجی و نسخه پشتیبان اطلاعات")
                }
                OutlinedButton(onClick = onExportCsv, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("دریافت فهرست مرسوله‌ها (CSV)")
                }
                Text("فایل CSV در نرم‌افزار Excel قابل باز شدن است.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onImportCsv, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("ورود گروهی مرسوله‌ها از فایل CSV")
                }
                OutlinedButton(onClick = onImportBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("بازیابی اطلاعات از فایل پشتیبان")
                }
            }
        }
    }
}

@Composable
private fun LoginScreen(onLogin: (String) -> Unit) {
    var employeeCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFFE8EEFA), modifier = Modifier.size(76.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = PostBlue, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("ورود به پست‌یار", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = PostNavy)
        Spacer(Modifier.height(8.dp))
        Text("برای شروع کار، اطلاعات پرسنلی خود را وارد کنید", color = MutedText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(26.dp))
        OutlinedTextField(
            value = employeeCode,
            onValueChange = { employeeCode = it.filter { ch -> ch.isDigit() }.take(12) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("شماره پرسنلی") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("رمز عبور") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onLogin(employeeCode.trim()) },
            enabled = employeeCode.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("ورود به حساب") }
        Spacer(Modifier.height(18.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))
        ) {
            Text(
                "حالت آزمایشی: ورود فعلاً روی همین دستگاه ثبت می‌شود و رمز عبور با سرور بررسی نمی‌شود. برای استفاده سازمانی باید سرویس احراز هویت اداره پست متصل شود.",
                modifier = Modifier.padding(14.dp),
                color = Color(0xFF8A5418),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    total: Int,
    pending: Int,
    delivered: Int,
    failed: Int,
    nextDelivery: Delivery?,
    onNavigate: (Delivery?) -> Unit,
    onSms: (Delivery?) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(30.dp), colors = CardDefaults.cardColors(containerColor = PostBlue), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("سلام، خسته نباشی 👋", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(7.dp))
                            Text("آماده‌ی یک روز پرباری؟", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Surface(shape = RoundedCornerShape(18.dp), color = Color.White.copy(alpha = 0.16f)) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = Color.White, modifier = Modifier.padding(13.dp).size(28.dp))
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$total", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("مرسوله در فهرست امروز", color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("برای شروع، مسیرت رو بررسی کن", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Surface(shape = RoundedCornerShape(16.dp), color = PostYellow) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("تمرکز امروز؛ تحویل دقیق و سریع", color = Color(0xFF172B55), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color(0xFF172B55), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("وضعیت مرسولات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PostNavy)
                Text("امروز", color = MutedText, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("در انتظار", pending.toString(), Color(0xFFFFF7D6), Color(0xFF8B6900), Modifier.weight(1f))
                StatCard("تحویل‌شده", delivered.toString(), Color(0xFFE5F6EF), Color(0xFF16845A), Modifier.weight(1f))
                StatCard("ناموفق", failed.toString(), Color(0xFFFFE9EC), Color(0xFFB83F50), Modifier.weight(1f))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("تحویل بعدی", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PostNavy)
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFE8EEFF)) {
                    Text("پیشنهاد پست‌یار", color = PostBlue, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            if (nextDelivery == null) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("همه مرسولات تعیین‌تکلیف شده‌اند", color = PostNavy, fontWeight = FontWeight.Bold)
                        Text("خسته نباشی! مأموریتت عالی پیش رفت.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                DeliveryCard(nextDelivery, onNavigate = { onNavigate(nextDelivery) }, onSms = { onSms(nextDelivery) }, onDelivered = { _ -> }, onNotDelivered = {}, compact = true)
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 15.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 33.sp, fontWeight = FontWeight.Bold, color = fg)
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 11.sp, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun ParcelFilterTile(
    label: String,
    count: Int,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(76.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) tint.copy(alpha = 0.14f) else Color.White,
        tonalElevation = if (selected) 2.dp else 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) tint else Color(0xFFE7ECF3)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
                Text(count.toString(), color = tint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.height(3.dp))
            Text(label, color = if (selected) tint else PostNavy, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ParcelScreen(
    modifier: Modifier,
    deliveries: List<Delivery>,
    statusHistory: List<ParcelStatusEvent>,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNavigate: (Delivery) -> Unit,
    onSms: (Delivery) -> Unit,
    onDelivered: (Delivery, String) -> Unit,
    onNotDelivered: (Delivery, String) -> Unit,
    onSaveEdit: (Delivery) -> Unit,
    onAdd: (Delivery) -> Unit,
    onDelete: (Delivery) -> Unit,
    activeShiftId: String?,
    onAssignToShift: (Delivery) -> Unit,
    onMultiNavigate: (List<Delivery>) -> Unit
) {
    val context = LocalContext.current
    val routeScope = rememberCoroutineScope()
    var editingParcel by remember { mutableStateOf<Delivery?>(null) }
    var selectedParcelIds by remember { mutableStateOf(listOf<Int>()) }
    var deletingParcel by remember { mutableStateOf<Delivery?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var duplicateTrackingParcel by remember { mutableStateOf<Delivery?>(null) }
    var photoPickerTargetId by remember { mutableStateOf<Int?>(null) }
    var cameraTargetId by remember { mutableStateOf<Int?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        val target = cameraTargetId
        if (bitmap != null && target != null) {
            runCatching {
                val folder = File(context.filesDir, "parcel_photos").apply { mkdirs() }
                val file = File(folder, "parcel_${target}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val capturedAt = System.currentTimeMillis()
                val current = deliveries.firstOrNull { it.id == target }
                if (current != null) {
                    val updated = current.copy(photoUri = uri.toString(), photoCapturedAt = capturedAt)
                    onSaveEdit(updated)
                    editingParcel = updated
                }
                Toast.makeText(context, "عکس ثبت شد", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(context, "ذخیره عکس انجام نشد", Toast.LENGTH_LONG).show() }
        } else if (target != null) Toast.makeText(context, "عکسی ثبت نشد", Toast.LENGTH_SHORT).show()
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val target = photoPickerTargetId
            if (target != null) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val current = deliveries.firstOrNull { it.id == target }
                val capturedAt = System.currentTimeMillis()
                val updated = current?.copy(photoUri = uri.toString(), photoCapturedAt = capturedAt)
                if (updated != null) onSaveEdit(updated)
                editingParcel = updated
            }
        }
    }
    var showMultiRouteOptions by remember { mutableStateOf(false) }
    var optimizedStops by remember { mutableStateOf<List<Delivery>>(emptyList()) }
    var routeOrigin by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var optimizedRoadGeometry by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var showRouteMap by remember { mutableStateOf(false) }
    var isOptimizingRoute by remember { mutableStateOf(false) }
    var routeOptimizationMessage by remember { mutableStateOf<String?>(null) }
    var unresolvedRouteDeliveries by remember { mutableStateOf<List<Delivery>>(emptyList()) }
    var routeInitialStopCount by remember { mutableIntStateOf(0) }
    var lastObservedStatuses by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var sortMode by remember { mutableStateOf("جدیدترین") }
    LaunchedEffect(deliveries) {
        val validPendingIds = deliveries.filter {
            it.status == "در انتظار تحویل" &&
                it.address.isNotBlank() &&
                !it.address.contains("پس از اتصال به سامانه پستی") &&
                !it.address.contains("دریافت نشده")
        }.map { it.id }.toSet()
        selectedParcelIds = selectedParcelIds.filter { it in validPendingIds }
    }
    suspend fun runRouteOptimization(parcelIds: List<Int> = selectedParcelIds) {
        val selected = parcelIds.mapNotNull { id -> deliveries.find { it.id == id && it.status == "در انتظار تحویل" } }
        if (selected.size < 2) {
            Toast.makeText(context, "برای بهینه‌سازی حداقل دو مرسوله انتخاب کنید", Toast.LENGTH_SHORT).show()
            return
        }
        if (selected.size > 99) {
            Toast.makeText(context, "حداکثر ۹۹ مرسوله را برای هر مسیر انتخاب کنید", Toast.LENGTH_LONG).show()
            return
        }
        isOptimizingRoute = true
        routeOptimizationMessage = null
        unresolvedRouteDeliveries = emptyList()
        try {
            val result = optimizeDeliveryRoute(context, selected)
            result.updatedDeliveries.forEach(onSaveEdit)
            optimizedStops = result.orderedStops
            routeOrigin = result.originLatitude to result.originLongitude
            optimizedRoadGeometry = result.roadGeometry
            unresolvedRouteDeliveries = result.unresolvedDeliveries
            routeOptimizationMessage = result.message
            showMultiRouteOptions = true
        } catch (error: Exception) {
            Toast.makeText(context, error.message ?: "بهینه‌سازی مسیر انجام نشد", Toast.LENGTH_LONG).show()
        } finally {
            isOptimizingRoute = false
        }
    }

    LaunchedEffect(deliveries, optimizedStops) {
        val previousStatuses = lastObservedStatuses
        val newlyResolvedStops = optimizedStops.filter { stop ->
            previousStatuses[stop.id] == "در انتظار تحویل" &&
                deliveries.firstOrNull { it.id == stop.id }?.status?.let { it != "در انتظار تحویل" } == true
        }
        if (newlyResolvedStops.isNotEmpty()) {
            val remainingStops = optimizedStops.mapNotNull { routeStop ->
                deliveries.firstOrNull { it.id == routeStop.id && it.status == "در انتظار تحویل" }
            }
            selectedParcelIds = remainingStops.map { it.id }
            optimizedStops = remainingStops
            showMultiRouteOptions = true
            when {
                remainingStops.size >= 2 -> {
                    routeOptimizationMessage = "یک توقف تعیین‌تکلیف شد؛ مسیر باقی‌مانده از موقعیت فعلی دوباره محاسبه می‌شود…"
                    routeScope.launch { runRouteOptimization(remainingStops.map { it.id }) }
                }
                remainingStops.size == 1 -> {
                    routeOptimizationMessage = "یک مقصد از مسیر باقی مانده است؛ می‌توانید مسیریابی همان مقصد را اجرا کنید."
                }
                else -> {
                    routeOptimizationMessage = "تمام توقف‌های این مسیر تعیین‌تکلیف شده‌اند."
                }
            }
        }
        lastObservedStatuses = deliveries.associate { it.id to it.status }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) routeScope.launch { runRouteOptimization() }
        else Toast.makeText(context, "برای بهینه‌سازی مسیر، دسترسی موقعیت مکانی لازم است", Toast.LENGTH_LONG).show()
    }
    val filters = listOf("همه", "در انتظار", "آدرس ناقص", "شماره ناقص", "تحویل شد", "عدم تحویل", "مأموریت جاری")
    val incompleteAddressCount = deliveries.count { delivery ->
        delivery.address.isBlank() ||
            delivery.address.contains("پس از اتصال به سامانه پستی") ||
            delivery.address.contains("دریافت نشده")
    }
    val missingPhoneCount = deliveries.count { it.phone.isBlank() }
    val filtered = deliveries.filter { delivery ->
        val matchesFilter = when (selectedFilter) {
            "در انتظار" -> delivery.status == "در انتظار تحویل"
            "آدرس ناقص" -> delivery.address.isBlank() ||
                delivery.address.contains("پس از اتصال به سامانه پستی") ||
                delivery.address.contains("دریافت نشده")
            "شماره ناقص" -> delivery.phone.isBlank()
            "تحویل شد" -> delivery.status == "تحویل شد"
            "عدم تحویل" -> delivery.status == "عدم تحویل"
            "مأموریت جاری" -> activeShiftId != null && delivery.shiftId == activeShiftId
            else -> true
        }
        matchesFilter && (searchQuery.isBlank() ||
            delivery.recipient.contains(searchQuery, ignoreCase = true) ||
            delivery.trackingCode.contains(searchQuery, ignoreCase = true) ||
            delivery.phone.contains(searchQuery, ignoreCase = true) ||
            delivery.address.contains(searchQuery, ignoreCase = true))
    }
    val sortedDeliveries = when (sortMode) {
        "قدیمی‌ترین" -> filtered.sortedBy { it.id }
        "نام گیرنده" -> filtered.sortedBy { it.recipient.trim().lowercase(java.util.Locale.ROOT) }
        else -> filtered.sortedByDescending { it.id }
    }
    val routablePending = deliveries
        .filter { it.status == "در انتظار تحویل" &&
            it.address.isNotBlank() &&
            !it.address.contains("پس از اتصال به سامانه پستی") &&
            !it.address.contains("دریافت نشده") }
        .sortedByDescending { it.id }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("ثبت دستی مرسوله جدید  +", fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            placeholder = { Text("جست‌وجوی نام، شماره تماس، آدرس یا کد رهگیری") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp)
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filterRows = listOf(filters.take(4), filters.drop(4))
            filterRows.forEach { rowFilters ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowFilters.forEach { filter ->
                        val filterCount = when (filter) {
                            "همه" -> deliveries.size
                            "در انتظار" -> deliveries.count { it.status == "در انتظار تحویل" }
                            "آدرس ناقص" -> incompleteAddressCount
                            "شماره ناقص" -> missingPhoneCount
                            "تحویل شد" -> deliveries.count { it.status == "تحویل شد" }
                            "عدم تحویل" -> deliveries.count { it.status == "عدم تحویل" }
                            "مأموریت جاری" -> deliveries.count { activeShiftId != null && it.shiftId == activeShiftId }
                            else -> 0
                        }
                        val filterIcon = when (filter) {
                            "همه" -> Icons.Outlined.Inventory2
                            "در انتظار" -> Icons.Outlined.Assignment
                            "آدرس ناقص" -> Icons.Outlined.LocationOn
                            "شماره ناقص" -> Icons.Outlined.Call
                            "تحویل شد" -> Icons.Outlined.CheckCircle
                            "عدم تحویل" -> Icons.Outlined.Cancel
                            else -> Icons.Outlined.Home
                        }
                        val filterTint = when (filter) {
                            "همه" -> ElectricBlue
                            "در انتظار" -> Amber
                            "آدرس ناقص" -> CoralRed
                            "شماره ناقص" -> ModernPurple
                            "تحویل شد" -> VividGreen
                            "عدم تحویل" -> CoralRed
                            else -> BrightTurquoise
                        }
                        ParcelFilterTile(
                            label = filter,
                            count = filterCount,
                            selected = selectedFilter == filter,
                            icon = filterIcon,
                            tint = filterTint,
                            modifier = Modifier.weight(1f),
                            onClick = { onFilterChange(filter) }
                        )
                    }
                    repeat(4 - rowFilters.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text("مرتب‌سازی بر اساس", color = MutedText, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            listOf("جدیدترین", "قدیمی‌ترین", "نام گیرنده").forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text(mode, fontSize = 14.sp) }
                )
            }
        }
        OutlinedButton(
            onClick = { selectedParcelIds = routablePending.map { it.id } },
            enabled = routablePending.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(if (routablePending.isEmpty()) "مرسوله آماده مسیریابی وجود ندارد" else "انتخاب خودکار ${routablePending.size} مقصد آماده مسیریابی")
        }
        Text("${filtered.size} مرسوله", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        if (selectedParcelIds.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF0FC)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${selectedParcelIds.size} مرسوله برای مسیر انتخاب شده", color = PostNavy, fontWeight = FontWeight.SemiBold)
                    selectedParcelIds.mapNotNull { id -> deliveries.find { it.id == id && it.status == "در انتظار تحویل" } }
                        .forEachIndexed { index, parcel ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("${index + 1}. ${parcel.recipient}", modifier = Modifier.weight(1f), color = PostNavy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TextButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val reordered = selectedParcelIds.toMutableList()
                                        val item = reordered.removeAt(index)
                                        reordered.add(index - 1, item)
                                        selectedParcelIds = reordered
                                    }
                                ) { Text("↑") }
                                TextButton(
                                    enabled = index < selectedParcelIds.lastIndex,
                                    onClick = {
                                        val reordered = selectedParcelIds.toMutableList()
                                        val item = reordered.removeAt(index)
                                        reordered.add(index + 1, item)
                                        selectedParcelIds = reordered
                                    }
                                ) { Text("↓") }
                                TextButton(
                                    onClick = { selectedParcelIds = selectedParcelIds - parcel.id }
                                ) { Text("حذف", color = Color(0xFFB33D48)) }
                            }
                        }
                    Button(
                        onClick = {
                            routeInitialStopCount = selectedParcelIds.size
                            val fine = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            val coarse = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) routeScope.launch { runRouteOptimization() }
                            else locationPermissionLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        enabled = selectedParcelIds.size >= 2 && !isOptimizingRoute,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(if (isOptimizingRoute) "در حال محاسبه ترتیب تحویل…" else "بهینه‌سازی مسیر با موقعیت فعلی") }
                    TextButton(onClick = { routeInitialStopCount = selectedParcelIds.size; optimizedStops = emptyList(); routeOptimizationMessage = null; showMultiRouteOptions = true }, enabled = selectedParcelIds.size >= 2, modifier = Modifier.fillMaxWidth()) {
                        Text("تنظیم دستی ترتیب / مسیریابی")
                    }
                    TextButton(onClick = { selectedParcelIds = emptyList() }, modifier = Modifier.align(Alignment.End)) {
                        Text("پاک کردن انتخاب‌ها")
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("مرسوله‌ای با این مشخصات پیدا نشد", color = MutedText)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sortedDeliveries, key = { it.id }) { delivery ->
                    DeliveryCard(
                        delivery = delivery,
                        statusHistory = statusHistory.filter { it.parcelId == delivery.id },
                        onNavigate = { onNavigate(delivery) },
                        onSms = { onSms(delivery) },
                        onDelivered = { receiver -> onDelivered(delivery, receiver) },
                        onNotDelivered = { reason -> onNotDelivered(delivery, reason) },
                        onEdit = { editingParcel = delivery },
                        onDelete = { deletingParcel = delivery },
                        activeShiftId = activeShiftId,
                        onAssignToShift = { onAssignToShift(delivery) },
                        selectable = delivery.status == "در انتظار تحویل",
                        selected = delivery.id in selectedParcelIds,
                        onSelectionChange = { checked ->
                            selectedParcelIds = if (checked) selectedParcelIds + delivery.id else selectedParcelIds - delivery.id
                        }
                    )
                }
            }
        }
    }

    if (showMultiRouteOptions) {
        val selectedStops = selectedParcelIds.mapNotNull { id ->
            deliveries.find { it.id == id && it.status == "در انتظار تحویل" }
        }
        val chosenStops = if (optimizedStops.isNotEmpty()) optimizedStops else selectedStops
        AlertDialog(
            onDismissRequest = { showMultiRouteOptions = false },
            title = { Text("روش مسیریابی چندمرسوله‌ای", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(routeOptimizationMessage ?: "ترتیب توقف‌ها دستی است و هنوز بهینه‌سازی نشده است.")
                    if (unresolvedRouteDeliveries.isNotEmpty()) {
                        Text("مرسوله‌های خارج از مسیر؛ آدرس را بررسی و اصلاح کنید:", color = CoralRed, fontWeight = FontWeight.SemiBold)
                        unresolvedRouteDeliveries.forEach { parcel ->
                            Text(
                                "• ${parcel.recipient.ifBlank { "گیرنده نامشخص" }} — ${parcel.trackingCode}\n${parcel.address.ifBlank { "آدرس ثبت نشده" }}",
                                color = MutedText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Text("بعد از ثبت تحویل یا عدم تحویل هر توقف، مسیر مقصدهای باقی‌مانده از موقعیت جدید دوباره محاسبه می‌شود.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                    if (optimizedStops.isNotEmpty()) Text(routeOptimizationMessage?.substringAfter("مسافت مستقیم تخمینی: ")?.takeIf { it.isNotBlank() }?.let { "مسافت مستقیم تخمینی: $it" } ?: "برآورد مسافت انجام شد", color = PostBlue, fontWeight = FontWeight.SemiBold)
                    if (optimizedStops.isNotEmpty()) Text("مسیریابی جاده‌ای به‌صورت خودکار انجام می‌شود؛ در صورت قطع سرویس، برنامه از روش جایگزین استفاده می‌کند. ترافیک زنده در این برآورد لحاظ نمی‌شود.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                    Text("برای جلوگیری از محدودیت برنامه‌های نقشه، هر توقف جداگانه باز می‌شود. بعد از پایان هر تحویل، توقف بعدی را از همین فهرست انتخاب کنید.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                    Text("مسیر انتخاب‌شده: ${chosenStops.size} توقف", color = PostBlue, fontWeight = FontWeight.SemiBold)
                    if (routeOrigin != null && chosenStops.any { isValidCoordinate(it.latitude, it.longitude) }) {
                        OutlinedButton(
                            onClick = { showRouteMap = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("نمایش نقشه مسیر داخل پست‌یار")
                        }
                    }
                    val missionTotal = maxOf(routeInitialStopCount, chosenStops.size)
                    val completedStops = (missionTotal - chosenStops.size).coerceIn(0, missionTotal)
                    if (missionTotal > 0) {
                        Text("پیشرفت مأموریت: $completedStops از $missionTotal توقف تعیین‌تکلیف شده", color = PostNavy, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.fillMaxWidth().height(9.dp).background(Color(0xFFE7ECF5), RoundedCornerShape(50))) {
                            Box(Modifier.fillMaxWidth(completedStops.toFloat() / missionTotal.toFloat()).height(9.dp).background(SuccessGreen, RoundedCornerShape(50)))
                        }
                    }
                    chosenStops.firstOrNull()?.let { nextStop ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF0FF))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("توقف بعدی شما", color = PostBlue, fontWeight = FontWeight.Bold)
                                Text(nextStop.recipient.ifBlank { "گیرنده مشخص نشده" }, fontWeight = FontWeight.Bold)
                                Text(nextStop.address.ifBlank { "نشانی ثبت نشده" }, color = MutedText, style = MaterialTheme.typography.bodySmall)
                                Button(
                                    onClick = { onNavigate(nextStop) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("مسیریابی به توقف بعدی") }
                            }
                        }
                    }
                    chosenStops.forEachIndexed { index, stop ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = if (index == 0) Color(0xFFF7F9FF) else Color(0xFFF5F6FA))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (index == 0) PostBlue else Color(0xFFE1E6F0),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${index + 1}", color = if (index == 0) Color.White else PostNavy, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stop.recipient.ifBlank { "گیرنده نامشخص" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stop.address.ifBlank { "نشانی ثبت نشده" }, color = MutedText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = { onNavigate(stop) }) { Text("مسیریابی") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chosenStops.isNotEmpty(),
                    onClick = {
                        chosenStops.firstOrNull()?.let(onNavigate)
                    }
                ) { Text("شروع مسیر با انتخاب مسیریاب") }
            },
            dismissButton = {
                TextButton(onClick = { showMultiRouteOptions = false }) { Text("بستن") }
            }
        )
    }

    

    if (showRouteMap) {
        routeOrigin?.let { origin ->
            val mapStops = optimizedStops.mapIndexedNotNull { index, stop ->
                val lat = stop.latitude
                val lon = stop.longitude
                if (isValidCoordinate(lat, lon)) RouteMapStop(
                    title = stop.recipient.ifBlank { "توقف ${index + 1}" },
                    latitude = lat!!,
                    longitude = lon!!,
                    order = index + 1
                ) else null
            }
            if (mapStops.isNotEmpty()) {
                RouteMapPreviewDialog(
                    originLatitude = origin.first,
                    originLongitude = origin.second,
                    stops = mapStops,
                    roadGeometry = optimizedRoadGeometry,
                    onDismiss = { showRouteMap = false }
                )
            } else {
                showRouteMap = false
            }
        } ?: run { showRouteMap = false }
    }

    if (showAddDialog) {
        AddParcelDialog(
            onDismiss = { showAddDialog = false },
            onSave = { item ->
                val normalizedCode = item.trackingCode.trim().lowercase(java.util.Locale.ROOT)
                val duplicate = deliveries.firstOrNull {
                    it.trackingCode.trim().lowercase(java.util.Locale.ROOT) == normalizedCode
                }
                if (duplicate != null) {
                    duplicateTrackingParcel = duplicate
                } else {
                    onAdd(item)
                    showAddDialog = false
                }
            }
        )
    }
    editingParcel?.let { parcel ->
        EditParcelDialog(parcel = parcel, onDismiss = { editingParcel = null }, onPickPhoto = { photoPickerTargetId = parcel.id; photoPicker.launch(arrayOf("image/*")) }, onTakePhoto = { cameraTargetId = parcel.id; cameraLauncher.launch(null) }, onSave = { edited ->
            onSaveEdit(edited)
            editingParcel = null
        })
    }
    duplicateTrackingParcel?.let { duplicate ->
        AlertDialog(
            onDismissRequest = { duplicateTrackingParcel = null },
            title = { Text("کد رهگیری تکراری") },
            text = {
                Text("این کد رهگیری قبلاً برای مرسوله «" + duplicate.recipient + "» ثبت شده است. برای جلوگیری از ثبت مرسوله تکراری، ابتدا همان مرسوله را بررسی کنید.")
            },
            confirmButton = {
                TextButton(onClick = {
                    duplicateTrackingParcel = null
                    showAddDialog = false
                    editingParcel = duplicate
                }) { Text("مشاهده مرسوله قبلی") }
            },
            dismissButton = {
                TextButton(onClick = { duplicateTrackingParcel = null }) { Text("متوجه شدم") }
            }
        )
    }
    deletingParcel?.let { parcel ->
        AlertDialog(
            onDismissRequest = { deletingParcel = null },
            title = { Text("حذف مرسوله") },
            text = { Text("مرسوله " + parcel.trackingCode + " از فهرست این دستگاه حذف شود؟ این کار قابل بازگشت نیست.") },
            confirmButton = { TextButton(onClick = { onDelete(parcel); deletingParcel = null }) { Text("حذف", color = Color(0xFFB33D48)) } },
            dismissButton = { TextButton(onClick = { deletingParcel = null }) { Text("انصراف") } }
        )
    }
}

private fun normalizePhoneInput(value: String): String = value.map { ch ->
    when (ch) {
        in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
        in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
        else -> ch
    }
}.filter { it.isDigit() }.take(11).joinToString("")

private fun isValidIranMobile(phone: String): Boolean =
    phone.isBlank() || (phone.length == 11 && phone.startsWith("09"))

@Composable
private fun AddParcelDialog(onDismiss: () -> Unit, onSave: (Delivery) -> Unit) {
    var recipient by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var trackingCode by remember { mutableStateOf("") }
    val valid = recipient.isNotBlank() && address.isNotBlank() && trackingCode.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ثبت دستی مرسوله", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = trackingCode, onValueChange = { trackingCode = it.trim() }, label = { Text("کد رهگیری") }, singleLine = true)
                OutlinedTextField(value = recipient, onValueChange = { recipient = it }, label = { Text("نام گیرنده") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = normalizePhoneInput(it) }, label = { Text("شماره تماس") }, singleLine = true, supportingText = { Text(if (phone.isBlank()) "اختیاری" else if (isValidIranMobile(phone)) "شماره موبایل معتبر" else "شماره موبایل باید ۱۱ رقم و با 09 شروع شود") }, isError = phone.isNotBlank() && !isValidIranMobile(phone))
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("آدرس کامل") }, minLines = 2)
                Text("نام گیرنده، کد رهگیری و آدرس الزامی هستند؛ شماره تماس اختیاری است اما در صورت وارد کردن باید موبایل معتبر باشد.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        Delivery(
                            recipient = recipient.trim(),
                            address = address.trim(),
                            trackingCode = trackingCode.trim(),
                            phone = phone.trim()
                        )
                    )
                }
            ) { Text("ثبت مرسوله") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun EditParcelDialog(parcel: Delivery, onDismiss: () -> Unit, onPickPhoto: () -> Unit, onTakePhoto: () -> Unit, onSave: (Delivery) -> Unit) {
    var recipient by remember(parcel.id) { mutableStateOf(parcel.recipient) }
    var address by remember(parcel.id) { mutableStateOf(parcel.address) }
    var phone by remember(parcel.id) { mutableStateOf(parcel.phone) }
    var trackingCode by remember(parcel.id) { mutableStateOf(parcel.trackingCode) }
    var photoUri by remember(parcel.id, parcel.photoUri) { mutableStateOf(parcel.photoUri) }
    var photoCapturedAt by remember(parcel.id, parcel.photoCapturedAt) { mutableStateOf(parcel.photoCapturedAt) }
    var note by remember(parcel.id) { mutableStateOf(parcel.note) }
    val valid = recipient.isNotBlank() && address.isNotBlank() && trackingCode.isNotBlank() && isValidIranMobile(phone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش اطلاعات مرسوله", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = recipient, onValueChange = { recipient = it }, label = { Text("نام گیرنده") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = normalizePhoneInput(it) }, label = { Text("شماره تماس") }, singleLine = true, supportingText = { Text(if (phone.isBlank()) "اختیاری" else if (isValidIranMobile(phone)) "شماره موبایل معتبر" else "شماره موبایل باید ۱۱ رقم و با 09 شروع شود") }, isError = phone.isNotBlank() && !isValidIranMobile(phone))
                OutlinedTextField(value = trackingCode, onValueChange = {}, label = { Text("کد رهگیری (غیرقابل ویرایش)") }, singleLine = true, readOnly = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("آدرس کامل") }, minLines = 2)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("یادداشت پستچی (اختیاری)") }, placeholder = { Text("مثلاً زنگ واحد خراب است یا تماس قبل از مراجعه") }, minLines = 2)
                OutlinedButton(onClick = onTakePhoto, modifier = Modifier.fillMaxWidth()) { Text("📸 ثبت عکس با دوربین") }
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) { Text("انتخاب از گالری") }
                if (!photoUri.isNullOrBlank()) {
                    Text("عکس مستند ثبت شده${photoCapturedAt?.let { " در " + java.text.SimpleDateFormat("yyyy/MM/dd - HH:mm", java.util.Locale("fa", "IR")).format(java.util.Date(it)) } ?: ""}", color = SuccessGreen, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { photoUri = null; photoCapturedAt = null }, modifier = Modifier.fillMaxWidth()) {
                        Text("حذف عکس مستند", color = Color(0xFFB33D48))
                    }
                }
                Text("وضعیت مرسوله: " + parcel.status, color = MutedText, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = {
            onSave(parcel.copy(recipient = recipient.trim(), address = address.trim(), phone = phone.trim(), trackingCode = trackingCode.trim(), note = note.trim(), photoUri = photoUri, photoCapturedAt = photoCapturedAt))
        }) { Text("ذخیره تغییرات") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun PhotoEvidencePreview(uri: String) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "پیش‌نمایش عکس مستند تحویل",
            modifier = Modifier.fillMaxWidth().height(190.dp),
            contentScale = ContentScale.Crop
        )
    } else {
        Text("پیش‌نمایش عکس در دسترس نیست؛ برای انتخاب عکس جدید ویرایش مرسوله را باز کنید.", color = MutedText, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DeliveryCard(
    delivery: Delivery,
    statusHistory: List<ParcelStatusEvent> = emptyList(),
    onNavigate: () -> Unit,
    onSms: () -> Unit,
    onDelivered: (String) -> Unit,
    onNotDelivered: (String) -> Unit,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    compact: Boolean = false,
    activeShiftId: String? = null,
    onAssignToShift: () -> Unit = {},
    selectable: Boolean = false,
    selected: Boolean = false,
    onSelectionChange: (Boolean) -> Unit = {}
) {
    val statusColor = when (delivery.status) {
        "تحویل شد" -> SuccessGreen
        "عدم تحویل" -> Color(0xFFB33D48)
        else -> WarningOrange
    }
    var pendingStatus by remember(delivery.id) { mutableStateOf<String?>(null) }
    var receiverName by remember(delivery.id) { mutableStateOf(delivery.recipient) }
    var showFailureReasonDialog by remember(delivery.id) { mutableStateOf(false) }
    var showStatusHistory by remember(delivery.id) { mutableStateOf(false) }
    val navigateInteraction = remember(delivery.id) { MutableInteractionSource() }
    val smsInteraction = remember(delivery.id) { MutableInteractionSource() }
    val deliveredInteraction = remember(delivery.id) { MutableInteractionSource() }
    val failedInteraction = remember(delivery.id) { MutableInteractionSource() }
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectable) {
                    Checkbox(checked = selected, onCheckedChange = onSelectionChange)
                }
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEAF0FC), modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = PostBlue)
                    }
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(delivery.recipient, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("کد رهگیری: ${delivery.trackingCode}", style = MaterialTheme.typography.bodySmall, color = MutedText)
                }
                Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.12f)) {
                    Text(delivery.status, color = statusColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MutedText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(delivery.address, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF42516A), maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
            }
            if (!compact && delivery.address.isNotBlank() &&
                !delivery.address.contains("پس از اتصال به سامانه پستی") &&
                !delivery.address.contains("دریافت نشده")) {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("آدرس مرسوله", delivery.address))
                        Toast.makeText(context, "آدرس مرسوله کپی شد", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("کپی آدرس")
                }
            }
            if (delivery.status == "تحویل شد") {
                delivery.deliveredAt?.let { deliveredTime ->
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "زمان تحویل: " + java.text.SimpleDateFormat("HH:mm - yyyy/MM/dd", java.util.Locale("fa", "IR")).format(java.util.Date(deliveredTime)),
                        color = SuccessGreen,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                delivery.deliveredTo?.takeIf { it.isNotBlank() }?.let { receiver ->
                    Text("تحویل‌گیرنده: ${receiver}", color = MutedText, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!delivery.photoUri.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("عکس مستند تحویل", color = PostNavy, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                PhotoEvidencePreview(delivery.photoUri!!)
                Text(
                    delivery.photoCapturedAt?.let { "زمان ثبت: " + java.text.SimpleDateFormat("HH:mm - yyyy/MM/dd", java.util.Locale("fa", "IR")).format(java.util.Date(it)) } ?: "زمان ثبت نامشخص",
                    color = MutedText,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (delivery.note.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(color = Color(0xFFFFF5DF), shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("یادداشت پستچی", color = Color(0xFF8A570F), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        Text(delivery.note, color = Color(0xFF72501C), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (delivery.status == "عدم تحویل" && !delivery.failureReason.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("علت عدم تحویل: ${delivery.failureReason}", color = Color(0xFFB33D48), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            if (!compact) {
                OutlinedButton(
                    onClick = { showStatusHistory = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("مشاهده سوابق تغییر وضعیت")
                }
                Spacer(Modifier.height(8.dp))
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = {
                        if (delivery.phone.isBlank()) {
                            Toast.makeText(context, "شماره تماس گیرنده ثبت نشده است", Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(delivery.phone)}")))
                            }.onFailure {
                                Toast.makeText(context, "امکان باز کردن شماره‌گیر وجود ندارد", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تماس با گیرنده")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (delivery.phone.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("شماره تماس گیرنده", delivery.phone))
                                Toast.makeText(context, "شماره تماس کپی شد", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("کپی شماره") }
                    }
                    OutlinedButton(
                        onClick = {
                            val details = listOf(
                                "اطلاعات مرسوله | پست‌یار",
                                "گیرنده: ${delivery.recipient}",
                                "کد رهگیری: ${delivery.trackingCode}",
                                if (delivery.phone.isNotBlank()) "شماره تماس: ${delivery.phone}" else null,
                                if (delivery.address.isNotBlank()) "آدرس: ${delivery.address}" else null,
                                "وضعیت: ${delivery.status}"
                            ).filterNotNull().joinToString("\n")
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "اطلاعات مرسوله ${delivery.trackingCode}")
                                putExtra(Intent.EXTRA_TEXT, details)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری اطلاعات مرسوله"))
                            }.onFailure {
                                Toast.makeText(context, "امکان اشتراک‌گذاری اطلاعات وجود ندارد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("اشتراک‌گذاری") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onNavigate, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), interactionSource = navigateInteraction) {
                        AnimatedActionIcon(Icons.Outlined.LocationOn, "مسیریابی", navigateInteraction, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("مسیریابی")
                    }
                    OutlinedButton(onClick = onSms, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), interactionSource = smsInteraction) {
                        AnimatedActionIcon(Icons.Outlined.Sms, "پیامک رسیدن", smsInteraction, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("پیامک رسیدن")
                    }
                }
                if (activeShiftId != null) {
                    OutlinedButton(onClick = onAssignToShift, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text(if (delivery.shiftId == activeShiftId) "حذف از مأموریت جاری" else "افزودن به مأموریت جاری")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("ویرایش اطلاعات") }
                    OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("حذف مرسوله", color = Color(0xFFB33D48)) }
                }
                if (delivery.status == "در انتظار تحویل") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { pendingStatus = "تحویل شد" },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            interactionSource = deliveredInteraction
                        ) {
                            AnimatedActionIcon(Icons.Outlined.CheckCircle, "تحویل شد", deliveredInteraction, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("تحویل شد")
                        }
                        OutlinedButton(onClick = { pendingStatus = "عدم تحویل" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), interactionSource = failedInteraction) {
                            AnimatedActionIcon(Icons.Outlined.Cancel, "عدم تحویل", failedInteraction, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("عدم تحویل")
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onNavigate, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("مسیریابی") }
                    OutlinedButton(onClick = onSms, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("پیامک") }
                }
            }
        }
    }
    if (showFailureReasonDialog) {
        val reasons = listOf(
            "گیرنده حضور نداشت",
            "آدرس ناقص یا اشتباه بود",
            "گیرنده از دریافت امتناع کرد",
            "امکان دسترسی به محل وجود نداشت"
        )
        AlertDialog(
            onDismissRequest = { showFailureReasonDialog = false },
            title = { Text("علت عدم تحویل را مشخص کنید") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("برای ثبت عدم تحویل، انتخاب علت الزامی است.")
                    reasons.forEach { reason ->
                        OutlinedButton(
                            onClick = {
                                onNotDelivered(reason)
                                showFailureReasonDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(reason)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showFailureReasonDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showStatusHistory) {
        val historyDateFormat = java.text.SimpleDateFormat("HH:mm - yyyy/MM/dd", java.util.Locale("fa", "IR"))
        AlertDialog(
            onDismissRequest = { showStatusHistory = false },
            title = { Text("سوابق وضعیت مرسوله") },
            text = {
                if (statusHistory.isEmpty()) {
                    Text("برای این مرسوله هنوز سابقه تغییری ثبت نشده است.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        statusHistory.sortedByDescending { it.changedAt }.forEach { event ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(event.status, fontWeight = FontWeight.Bold, color = when (event.status) {
                                    "تحویل شد" -> SuccessGreen
                                    "عدم تحویل" -> Color(0xFFB33D48)
                                    else -> WarningOrange
                                })
                                Text(historyDateFormat.format(java.util.Date(event.changedAt)), color = MutedText, style = MaterialTheme.typography.bodySmall)
                                event.reason?.let { Text("علت: $it", style = MaterialTheme.typography.bodySmall) }
                                event.deliveredTo?.let { Text("تحویل‌گیرنده: $it", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStatusHistory = false }) { Text("بستن") } }
        )
    }

    pendingStatus?.let { nextStatus ->
        AlertDialog(
            onDismissRequest = { pendingStatus = null },
            title = { Text(if (nextStatus == "تحویل شد") "تأیید تحویل مرسوله" else "تأیید عدم تحویل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (nextStatus == "تحویل شد")
                            "آیا مرسوله با کد ${delivery.trackingCode} واقعاً تحویل داده شد؟ نام تحویل‌گیرنده را هم ثبت کن."
                        else
                            "آیا از ثبت وضعیت عدم تحویل برای مرسوله ${delivery.trackingCode} اطمینان دارید؟"
                    )
                    if (nextStatus == "تحویل شد") {
                        OutlinedTextField(
                            value = receiverName,
                            onValueChange = { receiverName = it },
                            label = { Text("نام تحویل‌گیرنده") },
                            placeholder = { Text("نام گیرنده یا شخص تحویل‌گیرنده") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (nextStatus == "تحویل شد") {
                        onDelivered(receiverName)
                    } else {
                        showFailureReasonDialog = true
                    }
                    pendingStatus = null
                }) { Text("بله، تأیید می‌کنم") }
            },
            dismissButton = { TextButton(onClick = { pendingStatus = null }) { Text("بازگشت") } }
        )
    }
}

@Composable
private fun PerformanceScreen(
    modifier: Modifier,
    employeeCode: String,
    shiftStartedAt: Long?,
    activeShiftId: String?,
    deliveries: List<Delivery>,
    shiftHistory: List<ShiftRecord>,
    latestStatusEvent: ParcelStatusEvent?,
    latestStatusParcel: Delivery?,
    onUndoLatestStatus: () -> Unit,
    onExportBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onImportBackup: () -> Unit,
    onImportCsv: () -> Unit,
    onShiftToggle: () -> Unit
) {
    val context = LocalContext.current
    val shiftTime = shiftStartedAt?.let {
        java.text.SimpleDateFormat("HH:mm", java.util.Locale("fa", "IR")).format(java.util.Date(it))
    }
    val shiftDeliveries = if (activeShiftId == null) emptyList() else deliveries.filter { it.shiftId == activeShiftId }
    val shiftDelivered = shiftDeliveries.count { it.status == "تحویل شد" }
    val shiftPending = shiftDeliveries.count { it.status == "در انتظار تحویل" }
    val shiftFailed = shiftDeliveries.count { it.status == "عدم تحویل" }
    val shiftProgress = if (shiftDeliveries.isEmpty()) 0f else (shiftDelivered + shiftFailed).toFloat() / shiftDeliveries.size
    var selectedShiftRecord by remember { mutableStateOf<ShiftRecord?>(null) }
    var showEndShiftConfirmation by remember { mutableStateOf(false) }
    var reportPeriod by remember { mutableStateOf("روزانه") }
    val reportCalendar = java.util.Calendar.getInstance()
    reportCalendar.timeInMillis = System.currentTimeMillis()
    reportCalendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
    reportCalendar.set(java.util.Calendar.MINUTE, 0)
    reportCalendar.set(java.util.Calendar.SECOND, 0)
    reportCalendar.set(java.util.Calendar.MILLISECOND, 0)
    val todayStart = reportCalendar.timeInMillis
    if (reportPeriod == "هفتگی") {
        val daysSinceSaturday = (reportCalendar.get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.SATURDAY + 7) % 7
        reportCalendar.add(java.util.Calendar.DAY_OF_MONTH, -daysSinceSaturday)
    }
    val reportStart = if (reportPeriod == "روزانه") todayStart else reportCalendar.timeInMillis
    val periodShifts = shiftHistory.filter { (it.endedAt ?: it.startedAt) in reportStart..System.currentTimeMillis() }
    val reportTotal = periodShifts.sumOf { it.totalCount }
    val reportDelivered = periodShifts.sumOf { it.deliveredCount }
    val reportFailed = periodShifts.sumOf { it.failedCount }
    val reportPending = periodShifts.sumOf { it.pendingCount }
    val reportResolved = reportDelivered + reportFailed
    val reportSuccessRate = if (reportResolved == 0) null else reportDelivered * 100 / reportResolved
    val completedDurations = periodShifts.mapNotNull { record ->
        record.endedAt?.let { (it - record.startedAt).coerceAtLeast(0L) }
    }
    val averageDurationMinutes = if (completedDurations.isEmpty()) null else completedDurations.average().toLong() / 60000L
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("گزارش عملکرد امروز", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("خلاصه وضعیت مرسولات ثبت‌شده روی این دستگاه", color = MutedText, style = MaterialTheme.typography.bodyMedium)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("گزارش دوره‌ای عملکرد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                Text("بازگردانی آخرین تغییر وضعیت", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                if (latestStatusEvent != null && latestStatusParcel != null && latestStatusParcel.status == latestStatusEvent.status) {
                    Text("مرسوله: ${latestStatusParcel.trackingCode} — ${latestStatusParcel.recipient}")
                    Text("آخرین وضعیت ثبت‌شده: ${latestStatusEvent.status}", color = MutedText)
                    OutlinedButton(onClick = onUndoLatestStatus, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("بازگردانی آخرین تغییر")
                    }
                } else {
                    Text("تغییر وضعیت قابل بازگردانی وجود ندارد.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                }
                Surface(color = Color(0xFFE8ECF3), modifier = Modifier.fillMaxWidth().height(1.dp)) {}

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("روزانه", "هفتگی").forEach { period ->
                        FilterChip(selected = reportPeriod == period, onClick = { reportPeriod = period }, label = { Text(period) }, modifier = Modifier.weight(1f))
                    }
                }
                Text(if (reportPeriod == "روزانه") "از ابتدای امروز تا این لحظه" else "از شنبه این هفته تا این لحظه", color = MutedText, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("مرسولات", reportTotal.toString(), Color(0xFFE4ECFF), PostBlue, Modifier.weight(1f))
                    StatCard("تحویل موفق", reportDelivered.toString(), Color(0xFFE1F5EC), SuccessGreen, Modifier.weight(1f))
                    StatCard("عدم تحویل", reportFailed.toString(), Color(0xFFFFE8E8), Color(0xFFB33D48), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("باقی‌مانده در پایان مأموریت‌ها", color = MutedText)
                    Text(reportPending.toString(), fontWeight = FontWeight.Bold, color = WarningOrange)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("نرخ موفقیت تحویل", color = MutedText)
                    Text(reportSuccessRate?.let { "$it٪" } ?: "—", fontWeight = FontWeight.Bold, color = SuccessGreen)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("میانگین زمان مأموریت", color = MutedText)
                    Text(averageDurationMinutes?.let { if (it >= 60) "${it / 60} ساعت و ${it % 60} دقیقه" else "$it دقیقه" } ?: "—", fontWeight = FontWeight.Bold)
                }
                Text("مبنای گزارش: مأموریت‌های پایان‌یافته ذخیره‌شده روی همین دستگاه.", color = MutedText, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = {
                        val periodLabel = if (reportPeriod == "روزانه") "گزارش روزانه" else "گزارش هفتگی"
                        val successLabel = reportSuccessRate?.let { "$it٪" } ?: "بدون مرسوله تعیین‌تکلیف‌شده"
                        val durationLabel = averageDurationMinutes?.let {
                            if (it >= 60) "${it / 60} ساعت و ${it % 60} دقیقه" else "$it دقیقه"
                        } ?: "—"
                        val reportText = listOf(
                            "پست‌یار | $periodLabel",
                            "شماره پرسنلی: $employeeCode",
                            "تعداد مرسولات: $reportTotal",
                            "تحویل موفق: $reportDelivered",
                            "عدم تحویل: $reportFailed",
                            "باقی‌مانده: $reportPending",
                            "نرخ موفقیت: $successLabel",
                            "میانگین زمان مأموریت: $durationLabel",
                            "",
                            "این گزارش از اطلاعات ذخیره‌شده روی دستگاه تهیه شده است."
                        ).joinToString("\n")
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "پست‌یار - $periodLabel")
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        runCatching { context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری گزارش")) }
                            .onFailure { Toast.makeText(context, "امکان اشتراک‌گذاری گزارش وجود ندارد", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("اشتراک‌گذاری گزارش")
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("مأموریت توزیع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("وضعیت مأموریت", color = MutedText)
                    Text(if (shiftStartedAt == null) "شروع نشده" else "در حال انجام", color = if (shiftStartedAt == null) WarningOrange else SuccessGreen, fontWeight = FontWeight.Bold)
                }
                if (shiftTime != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ساعت شروع", color = MutedText)
                        Text(shiftTime, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        if (shiftStartedAt == null) onShiftToggle()
                        else showEndShiftConfirmation = true
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (shiftStartedAt == null) PostBlue else Color(0xFFB33D48))
                ) {
                    Text(if (shiftStartedAt == null) "شروع مأموریت توزیع" else "پایان مأموریت")
                }
                Text("وضعیت مأموریت روی همین دستگاه ذخیره می‌شود؛ ثبت رسمی شیفت پس از اتصال به سامانه مرکزی فعال خواهد شد.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("پیشرفت مأموریت جاری", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                if (activeShiftId == null) {
                    Text("برای مشاهده آمار، ابتدا مأموریت را شروع کنید.", color = MutedText)
                } else {
                    Text("${shiftDeliveries.size} مرسوله تخصیص‌یافته به این مأموریت")
                    androidx.compose.material3.LinearProgressIndicator(progress = { shiftProgress }, modifier = Modifier.fillMaxWidth())
                    Text("${(shiftProgress * 100).toInt()}٪ تکمیل شده", color = SuccessGreen, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("تحویل: $shiftDelivered", color = SuccessGreen)
                        Text("ناموفق: $shiftFailed", color = Color(0xFFB33D48))
                        Text("باقی‌مانده: $shiftPending", color = WarningOrange)
                    }
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("تاریخچه مأموریت‌ها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PostNavy)
                if (shiftHistory.isEmpty()) {
                    Text("هنوز مأموریت پایان‌یافته‌ای ثبت نشده است.", color = MutedText)
                } else {
                    shiftHistory.take(10).forEach { record ->
                        val durationMinutes = ((record.endedAt ?: record.startedAt) - record.startedAt).coerceAtLeast(0L) / 60000L
                        val durationLabel = if (durationMinutes >= 60) "${durationMinutes / 60} ساعت و ${durationMinutes % 60} دقیقه" else "${durationMinutes} دقیقه"
                        val dateLabel = java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm", java.util.Locale("fa", "IR")).format(java.util.Date(record.startedAt))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(dateLabel, fontWeight = FontWeight.SemiBold, color = PostNavy)
                            Text("مدت: $durationLabel  •  کل: ${record.totalCount}  •  تحویل: ${record.deliveredCount}  •  ناموفق: ${record.failedCount}  •  باقی‌مانده: ${record.pendingCount}", color = MutedText, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { selectedShiftRecord = record }) {
                                Text("مشاهده جزئیات مأموریت")
                            }
                        }
                        if (record != shiftHistory.take(10).last()) Surface(color = Color(0xFFE8ECF3), modifier = Modifier.fillMaxWidth().height(1.dp)) {}
                    }
                }
            }
        }
    }

    if (showEndShiftConfirmation) {
        AlertDialog(
            onDismissRequest = { showEndShiftConfirmation = false },
            title = { Text("پایان مأموریت؟", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("قبل از بستن مأموریت، خلاصه مرسوله‌های تخصیص‌یافته را بررسی کنید.")
                    Text("کل مرسوله‌ها: ${shiftDeliveries.size}")
                    Text("تحویل موفق: ${shiftDelivered}", color = SuccessGreen)
                    Text("عدم تحویل: ${shiftFailed}", color = Color(0xFFB33D48))
                    Text("باقی‌مانده: ${shiftPending}", color = WarningOrange, fontWeight = FontWeight.Bold)
                    if (shiftPending > 0) {
                        Text("توجه: هنوز ${shiftPending} مرسوله تعیین‌تکلیف نشده است. با تأیید، مأموریت بسته می‌شود و این موارد در گزارش باقی‌مانده ثبت خواهند شد.", color = WarningOrange)
                    } else {
                        Text("همه مرسوله‌های این مأموریت تعیین‌تکلیف شده‌اند.", color = SuccessGreen)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showEndShiftConfirmation = false
                    onShiftToggle()
                }) { Text("تأیید و پایان مأموریت") }
            },
            dismissButton = {
                TextButton(onClick = { showEndShiftConfirmation = false }) { Text("بازگشت") }
            }
        )
    }

    selectedShiftRecord?.let { record ->
        val startedLabel = java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm", java.util.Locale("fa", "IR")).format(java.util.Date(record.startedAt))
        val endedLabel = record.endedAt?.let {
            java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm", java.util.Locale("fa", "IR")).format(java.util.Date(it))
        } ?: "ثبت نشده"
        val durationMinutes = ((record.endedAt ?: record.startedAt) - record.startedAt).coerceAtLeast(0L) / 60000L
        val durationLabel = if (durationMinutes >= 60) "${durationMinutes / 60} ساعت و ${durationMinutes % 60} دقیقه" else "${durationMinutes} دقیقه"
        AlertDialog(
            onDismissRequest = { selectedShiftRecord = null },
            title = { Text("جزئیات مأموریت", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("شماره پرسنلی: ${record.employeeCode}")
                    Text("شروع: $startedLabel")
                    Text("پایان: $endedLabel")
                    Text("مدت مأموریت: $durationLabel")
                    Surface(color = Color(0xFFF4F6FA), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("خلاصه مرسولات", fontWeight = FontWeight.Bold, color = PostNavy)
                            Text("کل مرسولات: ${record.totalCount}")
                            Text("تحویل‌شده: ${record.deliveredCount}", color = SuccessGreen)
                            Text("عدم تحویل: ${record.failedCount}", color = Color(0xFFB33D48))
                            Text("باقی‌مانده: ${record.pendingCount}", color = WarningOrange)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedShiftRecord = null }) { Text("بستن") }
            }
        )
    }
}
