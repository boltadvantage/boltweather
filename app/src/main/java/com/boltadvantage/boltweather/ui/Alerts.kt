package com.boltadvantage.boltweather.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boltadvantage.boltweather.MainVm
import com.boltadvantage.boltweather.alerts.AlertWorker
import com.boltadvantage.boltweather.data.AlertTypes
import com.boltadvantage.boltweather.data.Place
import com.boltadvantage.boltweather.data.WxAlert
import java.time.ZoneId

private val Shape = RoundedCornerShape(16.dp)

/** Turns alert notifications on or off, asking for the notification permission when needed. */
@Composable
private fun notifyToggle(vm: MainVm): (Boolean) -> Unit {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.changeNotify(it) }
    return { on ->
        if (on && Build.VERSION.SDK_INT >= 33 && !AlertWorker.canNotify(ctx)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else vm.changeNotify(on)
    }
}

@Composable
fun AlertsScreen(vm: MainVm, place: Place, zone: ZoneId, onSettings: () -> Unit) {
    val alerts = vm.alerts
    val toggle = notifyToggle(vm)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().clip(Shape).background(Card).clickable(onClick = onSettings).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (vm.notify) Icons.Filled.Notifications else Icons.Filled.NotificationsOff, null, tint = Accent)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(if (vm.notify) "Notifications on" else "Notifications off", color = Color.White, fontWeight = FontWeight.Medium)
                    Text(
                        if (vm.notify) notifySummary(vm.alertTypes) else "Turn on to be notified of the alert types you choose",
                        color = Dim, fontSize = 13.sp,
                    )
                }
                if (vm.notify) Text("Change", color = Accent, fontSize = 14.sp)
                else TextButton(onClick = { toggle(true) }) { Text("Turn on", color = Accent) }
            }
        }
        if (alerts.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF7BD88F), modifier = Modifier.size(48.dp))
                Text("No active alerts", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
                Text("for ${place.name}", color = Dim, fontSize = 14.sp)
                Text("Alerts come from the US National Weather Service.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
        items(alerts, key = { it.id }) { a -> AlertCard(a, zone, open == a.id) { open = if (open == a.id) null else a.id } }
    }
}

private fun notifySummary(types: Set<String>): String {
    val names = types.map { if (it == AlertTypes.OTHER) "all other alerts" else it }.sorted()
    return when {
        names.isEmpty() -> "No alert types chosen"
        names.size <= 2 -> names.joinToString(" and ")
        else -> "${names.size} alert types"
    }
}

@Composable
private fun AlertCard(a: WxAlert, zone: ZoneId, open: Boolean, onClick: () -> Unit) {
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(Shape).background(Card).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().background(alertColor(a.event)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Column {
                Text(a.event, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val span = listOfNotNull(a.onset?.let { "From ${stampLabel(it, zone)}" }, a.ends?.let { "until ${stampLabel(it, zone)}" })
                if (span.isNotEmpty()) Text(span.joinToString(" "), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
            }
        }
        Column(Modifier.padding(14.dp)) {
            Text(a.area, color = Dim, fontSize = 12.sp, maxLines = if (open) Int.MAX_VALUE else 2)
            AnimatedVisibility(open) {
                Column {
                    if (a.description.isNotEmpty()) Text(a.description, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                    if (a.instruction.isNotEmpty()) {
                        Text("What to do", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                        Text(a.instruction, color = Color.White, fontSize = 14.sp)
                    }
                    if (a.sender.isNotEmpty()) Text(a.sender, color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
            if (!open) Text("Tap for details", color = Accent, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---------------------------------------------------------------- Settings

@Composable
fun SettingsScreen(vm: MainVm, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val toggle = notifyToggle(vm)
    Column(Modifier.fillMaxSize().background(NavyDeep).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Text("Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Heading("Units")
                Row {
                    FilterChip(selected = !vm.metric, onClick = { vm.changeUnits(false) }, label = { Text("°F, mph, inches") })
                    FilterChip(selected = vm.metric, onClick = { vm.changeUnits(true) }, label = { Text("°C, km/h, mm") }, modifier = Modifier.padding(start = 8.dp))
                }
                Heading("Alert notifications")
                Row(Modifier.fillMaxWidth().clip(Shape).background(Card).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Notify me about alerts", color = Color.White, fontWeight = FontWeight.Medium)
                        Text("Checked about every 15 minutes for your saved locations and your last GPS position.", color = Dim, fontSize = 12.sp)
                    }
                    Switch(checked = vm.notify, onCheckedChange = toggle, modifier = Modifier.padding(start = 8.dp))
                }
                if (vm.notify) TextButton(onClick = {
                    AlertWorker.show(ctx, null, "Test alert", "This is what a BoltWeather alert looks like.", "")
                }) { Text("Send a test notification", color = Accent) }
                Text(
                    "Only the types ticked below send a notification. Every active alert still shows inside the app.",
                    color = Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
            }
            AlertTypes.groups.forEach { (group, types) ->
                item(key = group) {
                    Text(group, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
                }
                items(types, key = { it }) { TypeRow(it, it in vm.alertTypes) { on -> vm.toggleAlertType(it, on) } }
            }
            item {
                TypeRow("Any alert type not listed above", AlertTypes.OTHER in vm.alertTypes) { vm.toggleAlertType(AlertTypes.OTHER, it) }
                Heading("About")
                Text(
                    "BoltWeather has no ads, no account and no tracking. Your locations stay on this phone; " +
                        "positions are rounded to about 100 m before a forecast is requested.\n\n" +
                        "Forecast: Open-Meteo.com (in the US, NOAA's National Blend of Models)\n" +
                        "Alerts: US National Weather Service\nRadar: NOAA MRMS\nMap: © OpenStreetMap contributors",
                    color = Dim, fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
}

@Composable
private fun TypeRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onChange(!checked) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = NavyDeep))
        Text(label, color = Color.White, fontSize = 15.sp)
    }
}
