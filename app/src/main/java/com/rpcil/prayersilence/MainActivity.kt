package com.rpcil.prayersilence

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrayerTheme {
                App(tick)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        tick++
        Scheduler.scheduleNext(this)
    }
}

private class RowData(val name: String, val time: ZonedDateTime, val idx: Int)

private val presets = listOf(
    Triple("Maiduguri", 11.8311, 13.1510),
    Triple("Abuja", 9.0765, 7.3986),
    Triple("Kano", 12.0022, 8.5920),
    Triple("Lagos", 6.5244, 3.3792)
)

private fun prayerLabel(i: Int, date: LocalDate): String =
    if (i == 1 && date.dayOfWeek == DayOfWeek.FRIDAY) "Jumu'ah" else Prayers.names[i]

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }

    var enabled by remember { mutableStateOf(prefs.enabled) }
    var duration by remember { mutableIntStateOf(prefs.durationMin) }
    var lat by remember { mutableStateOf(prefs.lat) }
    var lon by remember { mutableStateOf(prefs.lon) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.4f", prefs.lat)) }
    var lonText by remember { mutableStateOf(String.format(Locale.US, "%.4f", prefs.lon)) }
    var methodIdx by remember { mutableIntStateOf(prefs.methodIndex) }
    var hanafi by remember { mutableStateOf(prefs.hanafi) }
    val on = remember {
        mutableStateListOf<Boolean>().apply { repeat(5) { add(prefs.prayerOn(it)) } }
    }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    var quietUntil by remember { mutableLongStateOf(prefs.endAt) }

    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            quietUntil = prefs.endAt
            delay(15_000)
        }
    }

    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val dndOk = remember(tick) { nm.isNotificationPolicyAccessGranted }
    val exactOk = remember(tick) { Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms() }

    fun reschedule() {
        Scheduler.scheduleNext(ctx)
    }

    fun setLoc(a: Double, b: Double) {
        lat = a
        lon = b
        prefs.lat = a
        prefs.lon = b
        latText = String.format(Locale.US, "%.4f", a)
        lonText = String.format(Locale.US, "%.4f", b)
        reschedule()
    }

    fun fetchLoc() {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (prov in lm.getProviders(true)) {
            try {
                val l = lm.getLastKnownLocation(prov)
                if (l != null && (best == null || l.accuracy < best.accuracy)) best = l
            } catch (e: SecurityException) {
            }
        }
        val b = best
        if (b != null) {
            setLoc(b.latitude, b.longitude)
        } else {
            Toast.makeText(
                ctx, "No recent location found. Open Maps once, then try again.", Toast.LENGTH_LONG
            ).show()
        }
    }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) fetchLoc()
    }

    fun selectMethod(i: Int) {
        methodIdx = i
        prefs.methodIndex = i
        reschedule()
    }

    val zone: ZoneId = now.zone
    val date = now.toLocalDate()
    val method = Method.entries[methodIdx.coerceIn(0, Method.entries.size - 1)]
    val day = remember(lat, lon, methodIdx, hanafi, date) {
        PrayerCalc.compute(date, lat, lon, zone, method, hanafi)
    }
    val next = remember(lat, lon, methodIdx, hanafi, now) {
        Prayers.next(prefs, now, false)
    }
    val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    val quietNow = quietUntil > now.toInstant().toEpochMilli()

    val rows = listOf(
        RowData("Fajr", day.fajr, 0),
        RowData("Sunrise", day.sunrise, -1),
        RowData(prayerLabel(1, date), day.dhuhr, 1),
        RowData("Asr", day.asr, 2),
        RowData("Maghrib", day.maghrib, 3),
        RowData("Isha", day.isha, 4)
    )

    // ---------- Left pane: today's times ----------
    val timesPane: @Composable ColumnScope.() -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(Modifier.padding(20.dp)) {
                if (quietNow) {
                    val back = Instant.ofEpochMilli(quietUntil).atZone(zone)
                    Text("Vibrate mode is on", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Sound returns at ${fmt.format(back)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                } else if (next != null) {
                    val nt = next.second
                    val d = Duration.between(now, nt)
                    val h = d.toHours()
                    val m = d.toMinutes() % 60
                    Text("Next prayer", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${prayerLabel(next.first, nt.toLocalDate())}  ${fmt.format(nt)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(if (h > 0) "in ${h}h ${m}m" else "in ${m} min")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Today, " + DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(now),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            "Use the switches to choose which prayers put the phone on vibrate.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        for (r in rows) {
            val highlight = next != null && r.idx == next.first && r.time.toLocalDate() == date
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(r.name, Modifier.weight(1f), fontSize = 18.sp)
                    Text(fmt.format(r.time), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(12.dp))
                    if (r.idx >= 0) {
                        Switch(
                            checked = on[r.idx],
                            onCheckedChange = { v ->
                                on[r.idx] = v
                                prefs.setPrayerOn(r.idx, v)
                                reschedule()
                            }
                        )
                    } else {
                        Spacer(Modifier.width(52.dp))
                    }
                }
            }
        }
    }

    // ---------- Right pane: settings ----------
    val settingsPane: @Composable ColumnScope.() -> Unit = {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-vibrate at prayer times", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (enabled) "On" else "Off",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { v ->
                        enabled = v
                        prefs.enabled = v
                        reschedule()
                    }
                )
            }
        }

        if (!dndOk) {
            Spacer(Modifier.height(12.dp))
            WarnCard(
                "Needed: allow Do Not Disturb access so the app can change the ringer mode.",
                "Open settings"
            ) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        }
        if (!exactOk) {
            Spacer(Modifier.height(12.dp))
            WarnCard(
                "Needed: allow Alarms & reminders so vibrate starts exactly on time.",
                "Open settings"
            ) {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + ctx.packageName)
                    )
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Vibrate for $duration minutes", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { duration = it.toInt() },
                    onValueChangeFinished = { prefs.durationMin = duration },
                    valueRange = 5f..60f,
                    steps = 10
                )
                Text(
                    "Afterwards the ringer goes back to normal automatically. " +
                        "If you change the mode yourself in between, the app leaves it alone.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Location", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (p in presets) {
                        OutlinedButton(onClick = { setLoc(p.second, p.third) }) { Text(p.first) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { v ->
                            latText = v
                            val d = v.toDoubleOrNull()
                            if (d != null && d >= -90.0 && d <= 90.0) {
                                lat = d
                                prefs.lat = d
                                reschedule()
                            }
                        },
                        label = { Text("Latitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { v ->
                            lonText = v
                            val d = v.toDoubleOrNull()
                            if (d != null && d >= -180.0 && d <= 180.0) {
                                lon = d
                                prefs.lon = d
                                reschedule()
                            }
                        },
                        label = { Text("Longitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    val fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    val coarse = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    if (fine == PackageManager.PERMISSION_GRANTED ||
                        coarse == PackageManager.PERMISSION_GRANTED
                    ) {
                        fetchLoc()
                    } else {
                        locLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }) { Text("Use my current location") }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Calculation method", style = MaterialTheme.typography.titleMedium)
                for ((i, m) in Method.entries.withIndex()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { selectMethod(i) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = methodIdx == i, onClick = { selectMethod(i) })
                        Text(m.label)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hanafi Asr (later Asr time)", Modifier.weight(1f))
                    Switch(
                        checked = hanafi,
                        onCheckedChange = { v ->
                            hanafi = v
                            prefs.hanafi = v
                            reschedule()
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                Scheduler.startQuiet(ctx, 1)
                quietUntil = prefs.endAt
                if (!prefs.quietActive) {
                    Toast.makeText(
                        ctx,
                        "Could not switch to vibrate. Check Do Not Disturb access, or the phone is already on vibrate/silent.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Test now: vibrate for 1 minute") }

        Spacer(Modifier.height(12.dp))
        Text(
            "Samsung tip: open Settings > Apps > Prayer Silence > Battery and choose " +
                "Unrestricted, and remove the app from \"Sleeping apps\", so alarms are never delayed.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            topBar = { TopAppBar(title = { Text("Prayer Silence") }) }
        ) { pad ->
            if (wide) {
                // Unfolded Galaxy Z Fold: two panes side by side
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(pad)
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) { timesPane() }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) { settingsPane() }
                }
            } else {
                // Cover screen / folded: single column
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    timesPane()
                    Spacer(Modifier.height(24.dp))
                    settingsPane()
                }
            }
        }
    }
}

@Composable
fun WarnCard(text: String, button: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}
