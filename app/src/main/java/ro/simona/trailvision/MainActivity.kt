package ro.simona.trailvision

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.ConsoleMessage
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.gson.Gson
import ro.simona.trailvision.data.GeoapifyApi
import ro.simona.trailvision.data.TrackStorage
import ro.simona.trailvision.model.SavedTrack
import ro.simona.trailvision.model.SimplePoint
import java.net.URLEncoder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Enable WebView remote debugging for debug builds so you can inspect WebView via chrome://inspect
        try {
            if (BuildConfig.DEBUG) {
                android.webkit.WebView.setWebContentsDebuggingEnabled(true)
            }
        } catch (t: Throwable) {
            // ignore if not available
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0F172A")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0F172A"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TrailVisionScreen()
                }
            }
        }
    }
}

@Composable
@SuppressLint("MissingPermission")
private fun TrailVisionScreen() {
    val context = LocalContext.current
    val trackStorage = remember { TrackStorage(context) }
    val geoapifyApi = remember { GeoapifyApi(BuildConfig.GEOAPIFY_API_KEY) }
    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    var hasLocationPermission by rememberSaveable { mutableStateOf(false) }
    var isTracking by rememberSaveable { mutableStateOf(false) }
    var userLocation by remember { mutableStateOf<SimplePoint?>(null) }
    var pegmanPosition by remember { mutableStateOf<SimplePoint?>(null) }
    var centerOnNextLocation by rememberSaveable { mutableStateOf(false) }
    var liveViewOnly by rememberSaveable { mutableStateOf(false) }
    var currentAddress by rememberSaveable { mutableStateOf("Locatie necunoscuta") }
    var routeDistanceText by rememberSaveable { mutableStateOf<String?>(null) }
    var showLocationDialog by rememberSaveable { mutableStateOf(true) }
    var permissionRequestAttempted by rememberSaveable { mutableStateOf(false) }
    var mapStatus by remember { mutableStateOf(MapStatus.Loading as MapStatus) }
    var lastReverseGeocodePoint by remember { mutableStateOf<SimplePoint?>(null) }
    var lastRouteFromPoint by remember { mutableStateOf<SimplePoint?>(null) }
    var lastRouteToPoint by remember { mutableStateOf<SimplePoint?>(null) }
    var isLocationEnabled by remember { mutableStateOf(isLocationServiceEnabled(locationManager)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentTrackPoints = remember { mutableStateListOf<SimplePoint>() }
    val savedTracks = remember { mutableStateListOf<SavedTrack>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        hasLocationPermission = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionRequestAttempted = true
    }

    LaunchedEffect(Unit) {
        savedTracks.clear()
        savedTracks.addAll(trackStorage.loadTracks())
        hasLocationPermission = hasAnyLocationPermission(context)
        isLocationEnabled = isLocationServiceEnabled(locationManager)
        if (!hasLocationPermission && showLocationDialog.not()) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            bestLastKnownLocation(locationManager)?.let { location ->
                val point = SimplePoint(location.latitude, location.longitude)
                userLocation = point
                if (pegmanPosition == null) pegmanPosition = point
                centerOnNextLocation = true
            }
        }
    }

    DisposableEffect(lifecycleOwner, hasLocationPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPermission = hasAnyLocationPermission(context)
                isLocationEnabled = isLocationServiceEnabled(locationManager)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(hasLocationPermission, isLocationEnabled, showLocationDialog) {
        if (showLocationDialog && hasLocationPermission && isLocationEnabled) {
            showLocationDialog = false
        }
    }

    DisposableEffect(hasLocationPermission, isTracking) {
        if (!hasLocationPermission) return@DisposableEffect onDispose { }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val point = SimplePoint(location.latitude, location.longitude)
                userLocation = point
                if (pegmanPosition == null) pegmanPosition = point
                if (isTracking) {
                    val last = currentTrackPoints.lastOrNull()
                    if (last == null || distanceMeters(last, point) > 6f) {
                        currentTrackPoints.add(point)
                    }
                }
            }

            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        requestProviderUpdates(locationManager, listener)
        onDispose { locationManager.removeUpdates(listener) }
    }

    LaunchedEffect(userLocation) {
        val user = userLocation ?: return@LaunchedEffect
        val previous = lastReverseGeocodePoint
        if (previous != null && distanceMeters(previous, user) < 40f) return@LaunchedEffect
        val address = geoapifyApi.reverseGeocode(user.lat, user.lng)?.formatted
        if (!address.isNullOrBlank()) {
            currentAddress = address
            lastReverseGeocodePoint = user
        }
    }

    LaunchedEffect(userLocation, pegmanPosition) {
        val from = userLocation ?: return@LaunchedEffect
        val to = pegmanPosition ?: return@LaunchedEffect
        val previousFrom = lastRouteFromPoint
        val previousTo = lastRouteToPoint
        if (
            previousFrom != null &&
            previousTo != null &&
            distanceMeters(previousFrom, from) < 25f &&
            distanceMeters(previousTo, to) < 25f
        ) {
            return@LaunchedEffect
        }
        val meters = geoapifyApi.routeDistanceMeters(from.lat, from.lng, to.lat, to.lng)
        routeDistanceText = meters?.let { "Distanta rutare Geoapify: ${it}m" }
        if (meters != null) {
            lastRouteFromPoint = from
            lastRouteToPoint = to
        }
    }

    if (showLocationDialog) {
        FirstLaunchLocationDialog(
            onDismiss = { showLocationDialog = false },
            onContinue = {
                showLocationDialog = false
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onOpenLocationSettings = { context.openLocationSettings() }
        )
    }

    if (liveViewOnly) {
        Column(modifier = Modifier.fillMaxSize()) {
            Button(
                onClick = { liveViewOnly = false },
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Go back")
            }
            RouteMap(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                userLocation = userLocation,
                pegmanPosition = pegmanPosition,
                savedTracks = savedTracks,
                currentTrackPoints = currentTrackPoints,
                centerOnUser = centerOnNextLocation,
                onCenterConsumed = { centerOnNextLocation = false },
                onPegmanChanged = { pegmanPosition = it },
                mapStatus = mapStatus,
                onMapStatusChanged = { mapStatus = it }
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            RouteMap(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                userLocation = userLocation,
                pegmanPosition = pegmanPosition,
                savedTracks = savedTracks,
                currentTrackPoints = currentTrackPoints,
                centerOnUser = centerOnNextLocation,
                onCenterConsumed = { centerOnNextLocation = false },
                onPegmanChanged = { pegmanPosition = it },
                mapStatus = mapStatus,
                onMapStatusChanged = { mapStatus = it }
            )

            ControlsPanel(
                isTracking = isTracking,
                hasLocationPermission = hasLocationPermission,
                isLocationEnabled = isLocationEnabled,
                permissionDenied = permissionRequestAttempted && !hasLocationPermission,
                trackCount = savedTracks.size,
                onStartStop = {
                    if (!hasLocationPermission) {
                        permissionRequestAttempted = true
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        isTracking = !isTracking
                    }
                },
                onSave = {
                    if (currentTrackPoints.size >= 2) {
                        savedTracks.add(SavedTrack(points = currentTrackPoints.toList()))
                        trackStorage.saveTracks(savedTracks.toList())
                        currentTrackPoints.clear()
                        isTracking = false
                    }
                },
                onClearHistory = {
                    savedTracks.clear()
                    currentTrackPoints.clear()
                    trackStorage.saveTracks(emptyList())
                    isTracking = false
                },
                onCenter = { centerOnNextLocation = true },
                onOpenLiveView = { liveViewOnly = true },
                onOpenAppSettings = { context.openAppSettings() },
                onOpenLocationSettings = { context.openLocationSettings() },
                addressText = currentAddress,
                routeDistanceText = routeDistanceText,
                mapStatus = mapStatus
            )
        }
    }
}

@Composable
private fun RouteMap(
    modifier: Modifier,
    userLocation: SimplePoint?,
    pegmanPosition: SimplePoint?,
    savedTracks: List<SavedTrack>,
    currentTrackPoints: List<SimplePoint>,
    centerOnUser: Boolean,
    onCenterConsumed: () -> Unit,
    onPegmanChanged: (SimplePoint) -> Unit,
    mapStatus: MapStatus,
    onMapStatusChanged: (MapStatus) -> Unit
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val gson = remember { Gson() }
    val mapPayload = remember(savedTracks, currentTrackPoints) {
        buildMapPayload(savedTracks, currentTrackPoints, gson)
    }

    Box(modifier = modifier.background(Color(0xFF0F172A))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.allowFileAccessFromFileURLs = true
                    settings.allowUniversalAccessFromFileURLs = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    overScrollMode = View.OVER_SCROLL_NEVER
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onMapStatus(state: String, message: String) {
                                post {
                                    onMapStatusChanged(
                                        when (state) {
                                            "loaded" -> MapStatus.Ready
                                            "error" -> MapStatus.Error(
                                                if (message.isBlank()) "Harta nu s-a putut incarca." else message
                                            )
                                            else -> MapStatus.Loading
                                        }
                                    )
                                }
                            }

                            @JavascriptInterface
                            fun onPegmanMoved(lat: String, lng: String) {
                                val latValue = lat.toDoubleOrNull()
                                val lngValue = lng.toDoubleOrNull()
                                if (latValue != null && lngValue != null) {
                                    post { onPegmanChanged(SimplePoint(latValue, lngValue)) }
                                }
                            }
                        },
                        "TrailVisionBridge"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean = false
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            val message = consoleMessage?.message()?.trim().orEmpty()
                            if (message.contains("error", ignoreCase = true)) {
                                onMapStatusChanged(
                                    MapStatus.Error(
                                        if (message.isBlank()) {
                                            "Eroare JavaScript la incarcarea hartii."
                                        } else {
                                            message
                                        }
                                    )
                                )
                            }
                            return super.onConsoleMessage(consoleMessage)
                        }
                    }

                    onMapStatusChanged(MapStatus.Loading)
                    // Load the map HTML from assets using loadDataWithBaseURL so the
                    // page has an https origin (maps.geoapify.com) and network requests
                    // from the page are not blocked when loaded from file://.
                    val apiKey = URLEncoder.encode(BuildConfig.GEOAPIFY_API_KEY, "UTF-8")
                    val html = viewContext.assets.open("map_live.html").bufferedReader().use { it.readText() }
                    // Use maps.geoapify.com as base URL and include apiKey in the query so
                    // window.location.search inside the page contains ?apiKey=...
                    val base = "file:///android_asset/?apiKey=$apiKey"
                    loadDataWithBaseURL(base, html, "text/html", "UTF-8", null)
                }.also { webView = it }
            },
            update = { view ->
                val peg = pegmanPosition ?: userLocation
                userLocation?.let { user ->
                    view.evaluateJavascript(
                        "window.TrailVisionMap && window.TrailVisionMap.setUserLocation(${user.lat}, ${user.lng}, ${centerOnUser});",
                        null
                    )
                }
                peg?.let { marker ->
                    view.evaluateJavascript(
                        "window.TrailVisionMap && window.TrailVisionMap.setPegman(${marker.lat}, ${marker.lng});",
                        null
                    )
                }
                view.evaluateJavascript(
                    "window.TrailVisionMap && window.TrailVisionMap.setTracks(${toJsString(mapPayload)});",
                    null
                )
                if (centerOnUser && userLocation != null) {
                    view.evaluateJavascript(
                        "window.TrailVisionMap && window.TrailVisionMap.centerOnUser(${userLocation.lat}, ${userLocation.lng});",
                        null
                    )
                    onCenterConsumed()
                }
            }
        )

        when (val status = mapStatus) {
            MapStatus.Loading -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = "Se incarca harta Geoapify in MapLibre...",
                        color = Color.White
                    )
                }
            }

            is MapStatus.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Harta nu s-a incarcat.",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = status.message,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            onMapStatusChanged(MapStatus.Loading)
                            val apiKey = URLEncoder.encode(BuildConfig.GEOAPIFY_API_KEY, "UTF-8")
                            webView?.loadUrl("file:///android_asset/map_live.html?apiKey=$apiKey")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Reincearca")
                    }
                }
            }

            MapStatus.Ready -> Unit
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
        }
    }
}

@Composable
private fun ControlsPanel(
    isTracking: Boolean,
    hasLocationPermission: Boolean,
    isLocationEnabled: Boolean,
    permissionDenied: Boolean,
    trackCount: Int,
    onStartStop: () -> Unit,
    onSave: () -> Unit,
    onClearHistory: () -> Unit,
    onCenter: () -> Unit,
    onOpenLiveView: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    addressText: String,
    routeDistanceText: String?,
    mapStatus: MapStatus
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F172A))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (hasLocationPermission) {
                "TrailVision • Trasee salvate: $trackCount"
            } else {
                "Permite locatia pentru tracking live"
            },
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge
        )

        if (permissionDenied) {
            Text(
                text = "Permisiunea pentru locatie este refuzata. Deschide setarile aplicatiei si permite accesul la locatie.",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onOpenAppSettings,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Deschide setarile aplicatiei")
            }
        }

        if (!isLocationEnabled) {
            Text(
                text = "Serviciul de locatie al telefonului este oprit. Aplicatia nu il poate porni singura, dar te poate duce direct in setari.",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onOpenLocationSettings,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Porneste locatia")
            }
        }

        if (mapStatus is MapStatus.Error) {
            Text(
                text = "Eroare harta: ${mapStatus.message}",
                color = Color(0xFFFCA5A5),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Text(
            text = "Adresa (Geoapify): $addressText",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium
        )
        routeDistanceText?.let {
            Text(
                text = it,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onStartStop,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isTracking) "Pauza tracking" else "Start tracking")
            }

            Button(
                onClick = onSave,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Salveaza traseu")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onCenter,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Centreaza pe mine")
            }

            Button(
                onClick = onOpenLiveView,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Harta live")
            }
        }

        Button(
            onClick = onClearHistory,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Sterge istoric")
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

private fun buildMapPayload(
    savedTracks: List<SavedTrack>,
    currentTrackPoints: List<SimplePoint>,
    gson: Gson
): String {
    val features = mutableListOf<Map<String, Any>>()

    savedTracks.forEach { track ->
        if (track.points.size >= 2) {
            features.add(
                mapOf(
                    "type" to "Feature",
                    "properties" to mapOf("kind" to "saved"),
                    "geometry" to mapOf(
                        "type" to "LineString",
                        "coordinates" to track.points.map { listOf(it.lng, it.lat) }
                    )
                )
            )
        }
    }

    if (currentTrackPoints.size >= 2) {
        features.add(
            mapOf(
                "type" to "Feature",
                "properties" to mapOf("kind" to "active"),
                "geometry" to mapOf(
                    "type" to "LineString",
                    "coordinates" to currentTrackPoints.map { listOf(it.lng, it.lat) }
                )
            )
        )
    }

    return gson.toJson(
        mapOf(
            "type" to "FeatureCollection",
            "features" to features
        )
    )
}

private fun hasAnyLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

@SuppressLint("MissingPermission")
@Suppress("MissingPermission")
private fun requestProviderUpdates(
    locationManager: LocationManager,
    listener: LocationListener
) {
    runCatching {
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            2500L,
            3f,
            listener
        )
    }
    runCatching {
        locationManager.requestLocationUpdates(
            LocationManager.NETWORK_PROVIDER,
            2500L,
            3f,
            listener
        )
    }
}

@SuppressLint("MissingPermission")
@Suppress("MissingPermission")
private fun bestLastKnownLocation(locationManager: LocationManager): Location? {
    val gps = runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
    val network = runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
    return listOfNotNull(gps, network).maxByOrNull { it.time }
}

private fun distanceMeters(a: SimplePoint, b: SimplePoint): Float {
    val result = FloatArray(1)
    Location.distanceBetween(a.lat, a.lng, b.lat, b.lng, result)
    return result[0]
}

@Composable
private fun FirstLaunchLocationDialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
    onOpenLocationSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permisiune locatie") },
        text = {
            Text(
                "Porneste locatia la nivel de sistem si apasa Permite cand apare dialogul Android, pentru ca harta si tracking-ul sa functioneze corect."
            )
        },
        confirmButton = {
            Button(onClick = onContinue) {
                Text("Continua")
            }
        },
        dismissButton = {
            Button(onClick = onOpenLocationSettings) {
                Text("Porneste locatia")
            }
        }
    )
}

private sealed interface MapStatus {
    data object Loading : MapStatus
    data object Ready : MapStatus
    data class Error(val message: String) : MapStatus
}

private fun isLocationServiceEnabled(locationManager: LocationManager): Boolean {
    return runCatching {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)
}

private fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}

private fun Context.openLocationSettings() {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .recoverCatching {
            throw ActivityNotFoundException("Nu s-au putut deschide setarile de locatie.")
        }
}

private fun toJsString(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "")
    return "\"$escaped\""
}
