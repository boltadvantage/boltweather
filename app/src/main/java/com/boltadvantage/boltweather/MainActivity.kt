package com.boltadvantage.boltweather

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.boltadvantage.boltweather.alerts.AlertWorker
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Place
import com.boltadvantage.boltweather.ui.Accent
import com.boltadvantage.boltweather.ui.AlertsScreen
import com.boltadvantage.boltweather.ui.Card
import com.boltadvantage.boltweather.ui.DailyScreen
import com.boltadvantage.boltweather.ui.Dim
import com.boltadvantage.boltweather.ui.HourlyScreen
import com.boltadvantage.boltweather.ui.Navy
import com.boltadvantage.boltweather.ui.NavyDeep
import com.boltadvantage.boltweather.ui.NowScreen
import com.boltadvantage.boltweather.ui.RadarScreen
import com.boltadvantage.boltweather.ui.SettingsScreen
import com.boltadvantage.boltweather.ui.WeatherIcon
import com.boltadvantage.boltweather.ui.backdrop
import com.boltadvantage.boltweather.ui.zoneId
import kotlinx.coroutines.delay
import java.time.ZoneId

private const val TAB_ALERTS = 4

class MainActivity : ComponentActivity() {
    /** Place id from a tapped alert notification, until the UI has shown it. */
    private var fromAlert by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) fromAlert = intent.getStringExtra(AlertWorker.EXTRA_PLACE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, onPrimary = NavyDeep, background = NavyDeep, surface = Navy,
                surfaceContainerLow = Navy, surfaceContainer = Navy, surfaceContainerHigh = Color(0xFF1E2A3E),
                secondaryContainer = Color(0xFF2B4466), onSecondaryContainer = Color.White,
            )) { Root(fromAlert) { fromAlert = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        fromAlert = intent.getStringExtra(AlertWorker.EXTRA_PLACE)
    }
}

@Composable
private fun Root(fromAlert: String?, alertHandled: () -> Unit) {
    val vm: MainVm = viewModel()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPlaces by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Granted or not, select GPS: if it was refused the screen explains why there is no position
        vm.select(Place.GPS_ID)
    }
    val useGps = { askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)) }

    LifecycleResumeEffect(Unit) { vm.refreshIfStale(); onPauseOrDispose { } }
    LaunchedEffect(fromAlert) {
        if (fromAlert != null) {
            if (fromAlert.isNotEmpty() && (fromAlert == Place.GPS_ID || vm.places.any { it.id == fromAlert })) vm.select(fromAlert)
            tab = TAB_ALERTS
            alertHandled()
        }
    }

    if (showSettings) { SettingsScreen(vm) { showSettings = false }; return }

    val place = vm.current
    val f = vm.forecast
    Box(Modifier.fillMaxSize().background(backdrop(f))) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Row(Modifier.statusBarsPadding().fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { showPlaces = true }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (vm.usingGps) Icons.Filled.MyLocation else Icons.Filled.LocationOn, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text(
                            place?.let { if (it.region.isEmpty()) it.name else "${it.name}, ${it.region}" } ?: if (vm.usingGps) "Finding your location…" else "Choose a location",
                            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                        )
                        Icon(Icons.Filled.ArrowDropDown, "Change location", tint = Color.White)
                    }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, "Settings", tint = Color.White) }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF0E1522)) {
                    Tab(tab == 0, "Now", Icons.Filled.WbSunny) { tab = 0 }
                    Tab(tab == 1, "Hourly", Icons.Filled.Schedule) { tab = 1 }
                    Tab(tab == 2, "10 Day", Icons.Filled.CalendarMonth) { tab = 2 }
                    Tab(tab == 3, "Radar", Icons.Filled.Radar) { tab = 3 }
                    Tab(tab == TAB_ALERTS, "Alerts", Icons.Filled.Warning, vm.alerts.size) { tab = TAB_ALERTS }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when {
                    vm.selectedId == null -> Welcome(useGps) { showPlaces = true }
                    place != null && tab == 3 -> RadarScreen(place)
                    else -> PullToRefreshBox(isRefreshing = vm.loading, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
                        when {
                            place != null && tab == TAB_ALERTS -> AlertsScreen(vm, place, f?.zoneId() ?: ZoneId.systemDefault()) { showSettings = true }
                            f == null -> Waiting(vm.error, vm.loading) { vm.refresh() }
                            tab == 0 -> NowScreen(f, vm.alerts, onAlerts = { tab = TAB_ALERTS }, onHourly = { tab = 1 })
                            tab == 1 -> HourlyScreen(f)
                            tab == 2 -> DailyScreen(f)
                            else -> Waiting(vm.error, vm.loading) { vm.refresh() }
                        }
                    }
                }
                val err = vm.error
                if (err != null && f != null && tab != 3) Text(
                    err, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color(0xE6B3261E)).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showPlaces) PlacesSheet(vm, onGps = { showPlaces = false; useGps() }) { showPlaces = false }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(selected: Boolean, label: String, icon: ImageVector, badge: Int = 0, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected, onClick = onClick, label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        icon = {
            if (badge > 0) BadgedBox(badge = { Badge(containerColor = Color(0xFFD32F2F)) { Text("$badge", color = Color.White) } }) { Icon(icon, null) }
            else Icon(icon, null)
        },
        colors = NavigationBarItemDefaults.colors(unselectedIconColor = Dim, unselectedTextColor = Dim),
    )
}

@Composable
private fun Welcome(onGps: () -> Unit, onSearch: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        WeatherIcon(2, true, 120.dp)
        Text("BoltWeather", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
        Text("Pick where you want the weather for.", color = Dim, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp, bottom = 28.dp))
        Button(onClick = onGps, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.MyLocation, null, modifier = Modifier.size(18.dp)); Text("  Use my location")
        }
        OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp)); Text("  Search for a city or ZIP")
        }
    }
}

@Composable
private fun Waiting(error: String?, loading: Boolean, onRetry: () -> Unit) {
    // Scrollable so pull-to-refresh still works on the empty screen
    LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 120.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (error != null) {
                    Text(error, color = Color.White, textAlign = TextAlign.Center)
                    OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) { Text("Try again") }
                } else if (loading) Text("Loading…", color = Dim)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacesSheet(vm: MainVm, onGps: () -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); status = ""; return@LaunchedEffect }
        delay(350)
        status = "Searching…"
        runCatching { Api.search(query) }
            .onSuccess { results = it; status = if (it.isEmpty()) "Nothing found for “${query.trim()}”" else "" }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; results = emptyList(); status = "Search failed. Check your connection." }
    }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Navy) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Add a city or ZIP code") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { },
                )
                if (status.isNotEmpty()) Text(status, color = Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            }
            items(results, key = { "r" + it.id }) { p ->
                PlaceRow(Icons.Filled.Search, p.name, p.region, false, onClick = { vm.add(p); onClose() })
            }
            if (results.isEmpty()) {
                item {
                    PlaceRow(Icons.Filled.MyLocation, "My location", vm.gpsPlace?.let { "${it.name} ${it.region}".trim() } ?: "Uses this phone's GPS", vm.usingGps, onClick = onGps)
                }
                items(vm.places, key = { it.id }) { p ->
                    PlaceRow(Icons.Filled.LocationOn, p.name, p.region, vm.selectedId == p.id, onClick = { vm.select(p.id); onClose() }) { vm.remove(p) }
                }
            }
            item { Box(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PlaceRow(icon: ImageVector, name: String, region: String, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) Color(0xFF2B4466) else Card)
            .clickable(onClick = onClick).padding(start = 14.dp, end = 4.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) Accent else Dim, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (region.isNotEmpty()) Text(region, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Remove $name", tint = Dim) }
    }
}
