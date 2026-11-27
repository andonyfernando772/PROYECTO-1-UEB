package com.example.scanprod.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.scanprod.data.SavedStores
import com.example.scanprod.data.Store
import com.example.scanprod.data.kindLabel
import com.example.scanprod.data.nearbyStores
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.geometry.LatLng

// Cada cuánto se pide una nueva posición al GPS
private const val UPDATE_INTERVAL_MS = 2_000L
// La dirección solo se vuelve a buscar si el usuario se movió más que esto
private const val ADDRESS_REFRESH_METERS = 25f
private const val GEOCODE_TIMEOUT_MS = 8_000L

private val LOCATION_PERMISSIONS =
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private enum class LocationTab(val label: String, val icon: ImageVector) {
    MAPA("Mapa", Icons.Filled.Map),
    TIENDAS("Tiendas", Icons.Filled.Store),
    DATOS("Datos", Icons.Filled.Info)
}

// Distancias entre las que se puede elegir para buscar tiendas
private val STORE_RADII = listOf(500, 1_000, 2_000)
private val STORE_GREEN = Color(0xFF2E7D32)

// Estado del interruptor de ubicación (GPS) del teléfono
private enum class GpsState { CHECKING, ON, OFF }

/**
 * Pantalla de ubicación con las pestañas Mapa, Tiendas y Datos. Sigue la posición del usuario, busca
 * tiendas cercanas y permite registrar y borrar tiendas propias.
 */
@Composable
fun LocationScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var hasPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    // El usuario negó el permiso y marcó "no volver a preguntar": solo queda ir a Ajustes
    var permanentlyDenied by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            hasPermission = result.values.any { it }
            permanentlyDenied = !hasPermission && activity != null &&
                LOCATION_PERMISSIONS.none { activity.shouldShowRequestPermissionRationale(it) }
        }

    val request = remember {
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(UPDATE_INTERVAL_MS / 2)
            .build()
    }
    var gps by remember { mutableStateOf(GpsState.CHECKING) }
    val gpsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            gps = if (result.resultCode == Activity.RESULT_OK) GpsState.ON else GpsState.OFF
        }

    /** Comprueba que la ubicación del teléfono esté activada y, si es posible, pide activarla. */
    fun checkGps() {
        gps = GpsState.CHECKING
        LocationServices.getSettingsClient(context)
            .checkLocationSettings(LocationSettingsRequest.Builder().addLocationRequest(request).build())
            .addOnSuccessListener { gps = GpsState.ON }
            .addOnFailureListener { error ->
                gps = GpsState.OFF
                if (error is ResolvableApiException) {
                    runCatching { gpsLauncher.launch(IntentSenderRequest.Builder(error.resolution).build()) }
                }
            }
    }

    var location by remember { mutableStateOf<Location?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var addressFor by remember { mutableStateOf<Location?>(null) }
    var updates by remember { mutableStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(LocationTab.MAPA) }
    // Cada incremento vuelve a centrar el mapa en focus, o en la posición actual si es null
    var centerRequest by remember { mutableStateOf(0) }
    var focus by remember { mutableStateOf<LatLng?>(null) }
    // Punto que el usuario tocó en el mapa (o tienda elegida) y su dirección
    var selected by remember { mutableStateOf<LatLng?>(null) }
    var selectedStore by remember { mutableStateOf<Store?>(null) }
    var selectedAddress by remember { mutableStateOf<String?>(null) }

    // Tiendas de OpenStreetMap alrededor del usuario
    var stores by remember { mutableStateOf<List<Store>>(emptyList()) }
    var storesLoading by remember { mutableStateOf(false) }
    var storesError by remember { mutableStateOf(false) }
    var storesRadius by rememberSaveable { mutableStateOf(1_000) }
    // Cada incremento vuelve a buscar las tiendas desde la posición actual
    var storesRequest by remember { mutableStateOf(0) }

    // Tiendas registradas por el usuario; se muestran siempre, junto con las de OpenStreetMap
    val savedRepository = remember { SavedStores(context.applicationContext) }
    var savedStores by remember { mutableStateOf(savedRepository.all()) }
    val allStores = remember(savedStores, stores) { savedStores + stores }
    // Punto del mapa en el que se está registrando una tienda
    var registerAt by remember { mutableStateOf<LatLng?>(null) }
    // Tienda registrada que se está por borrar (pide confirmación)
    var storeToDelete by remember { mutableStateOf<Store?>(null) }

    /** Selecciona una tienda para marcarla en el mapa y mostrar sus datos. */
    fun showStore(store: Store) {
        selectedStore = store
        selected = LatLng(store.latitude, store.longitude)
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(LOCATION_PERMISSIONS)
    }
    LaunchedEffect(hasPermission) {
        if (hasPermission) checkGps()
    }

    // Se suscribe a las actualizaciones solo mientras haya permiso, GPS y la pantalla esté visible
    if (hasPermission && gps == GpsState.ON) {
        DisposableEffect(Unit) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val callback = object : LocationCallback() {
                /** Recibe cada nueva posición, la guarda y cuenta la lectura. */
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let {
                        location = it
                        updates++
                    }
                }
            }
            startUpdates(client, request, callback)
            onDispose { client.removeLocationUpdates(callback) }
        }
    }

    // Busca la dirección al principio y cuando el usuario se ha desplazado
    LaunchedEffect(location) {
        val current = location ?: return@LaunchedEffect
        val previous = addressFor
        if (previous == null || current.distanceTo(previous) > ADDRESS_REFRESH_METERS) {
            addressFor = current
            findAddress(context, current.latitude, current.longitude)?.let { address = it }
        }
    }

    // Busca las tiendas en cuanto hay posición y cada vez que se pide o cambia la distancia
    val hasLocation = location != null
    LaunchedEffect(hasLocation, storesRequest, storesRadius) {
        val current = location ?: return@LaunchedEffect
        storesLoading = true
        val found = nearbyStores(current.latitude, current.longitude, storesRadius)
        storesLoading = false
        storesError = found == null
        if (found != null) stores = found.sortedBy { distanceTo(current, LatLng(it.latitude, it.longitude)) }
    }

    LaunchedEffect(selected) {
        selectedAddress = null
        val point = selected ?: return@LaunchedEffect
        selectedAddress = findAddress(context, point.latitude, point.longitude) ?: "Sin dirección para este punto"
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(text = "Mi ubicación", style = MaterialTheme.typography.headlineSmall)
        }

        PrimaryTabRow(selectedTabIndex = tab.ordinal) {
            LocationTab.entries.forEach { option ->
                Tab(
                    selected = tab == option,
                    onClick = { tab = option },
                    text = { Text(option.label) },
                    icon = { Icon(option.icon, contentDescription = null) }
                )
            }
        }

        val current = location
        when {
            !hasPermission && permanentlyDenied -> Message(
                text = "El permiso de ubicación está bloqueado. Puedes habilitarlo en Ajustes.",
                action = "Abrir Ajustes",
                onAction = { openAppSettings(context) }
            )

            !hasPermission -> Message(
                text = "Se utiliza para mostrar dónde estás en el mapa. La ubicación solo se usa mientras esta pantalla está abierta.",
                action = "Conceder permiso",
                onAction = { permissionLauncher.launch(LOCATION_PERMISSIONS) }
            )

            gps == GpsState.OFF -> Message(
                text = "La ubicación del teléfono está apagada. Actívala para ver tu posición.",
                action = "Activar ubicación",
                onAction = ::checkGps
            )

            current == null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Buscando señal GPS…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            tab == LocationTab.MAPA -> Box(modifier = Modifier.weight(1f)) {
                LiveMap(
                    location = current,
                    stores = allStores,
                    selected = selected,
                    focus = focus,
                    centerRequest = centerRequest,
                    onMapClick = {
                        selectedStore = null
                        selected = it
                    },
                    onStoreClick = ::showStore,
                    modifier = Modifier.fillMaxSize()
                )
                Card(
                    onClick = { tab = LocationTab.TIENDAS },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (storesLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Store, contentDescription = null, tint = STORE_GREEN)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                storesLoading -> "Buscando tiendas…"
                                storesError -> "Sin conexión para tiendas"
                                else -> "${allStores.size} tiendas"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                val point = selected
                val store = selectedStore
                Card(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 84.dp, bottom = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = when {
                                    store != null -> store.kindLabel()
                                    point == null -> "Estás aquí"
                                    else -> "Punto seleccionado"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (store != null) STORE_GREEN else MaterialTheme.colorScheme.primary
                            )
                            if (store != null) {
                                Text(text = store.name, style = MaterialTheme.typography.titleMedium)
                                if (store.description.isNotBlank()) {
                                    Text(
                                        text = store.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (point == null) address ?: "Buscando dirección…"
                                else selectedAddress ?: "Buscando dirección…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (point == null) {
                                    String.format(
                                        Locale.US, "%.5f, %.5f · ± %.0f m",
                                        current.latitude, current.longitude, current.accuracy
                                    )
                                } else {
                                    String.format(
                                        Locale.US, "%.5f, %.5f · a %.0f m de ti",
                                        point.latitude, point.longitude, distanceTo(current, point)
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (store == null) {
                                if (point == null) {
                                    Text(
                                        text = "Toca el mapa para registrar una tienda",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                } else {
                                    Button(onClick = { registerAt = point }) { Text("Registrar tienda") }
                                }
                            }
                        }
                        if (point != null) {
                            IconButton(onClick = {
                                selected = null
                                selectedStore = null
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Quitar punto")
                            }
                        }
                    }
                }
                FloatingActionButton(
                    onClick = {
                        focus = null
                        centerRequest++
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 16.dp)
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Centrar en mi ubicación")
                }
            }

            tab == LocationTab.TIENDAS -> StoreList(
                location = current,
                stores = allStores.sortedBy { distanceTo(current, LatLng(it.latitude, it.longitude)) },
                loading = storesLoading,
                error = storesError,
                radius = storesRadius,
                onRadiusChange = { storesRadius = it },
                onRefresh = { storesRequest++ },
                onStoreClick = { store ->
                    showStore(store)
                    focus = LatLng(store.latitude, store.longitude)
                    centerRequest++
                    tab = LocationTab.MAPA
                },
                modifier = Modifier.weight(1f)
            )

            else -> Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.MyLocation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("En tiempo real", style = MaterialTheme.typography.titleMedium)
                        }
                        address?.let { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
                        InfoLine("Latitud", String.format(Locale.US, "%.6f", current.latitude))
                        InfoLine("Longitud", String.format(Locale.US, "%.6f", current.longitude))
                        InfoLine("Precisión", String.format(Locale.US, "± %.0f m", current.accuracy))
                        InfoLine("Modo", if (hasPrecisePermission(context)) "Precisa" else "Aproximada")
                        if (current.hasAltitude()) {
                            InfoLine("Altitud", String.format(Locale.US, "%.0f m", current.altitude))
                        }
                        if (current.hasSpeed()) {
                            InfoLine("Velocidad", String.format(Locale.US, "%.1f km/h", current.speed * 3.6))
                        }
                        InfoLine("Actualizado", DateFormat.getTimeInstance().format(Date(current.time)))
                        InfoLine("Lecturas", updates.toString())
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { openInMaps(context, current) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir en Google Maps")
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Mis tiendas registradas (${savedStores.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (savedStores.isEmpty()) {
                    Text(
                        text = "Todavía no has registrado tiendas.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                savedStores.forEach { store ->
                    Spacer(modifier = Modifier.height(8.dp))
                    SavedStoreCard(
                        store = store,
                        meters = distanceTo(current, LatLng(store.latitude, store.longitude)),
                        onDelete = { storeToDelete = store }
                    )
                }
            }
        }
    }

    storeToDelete?.let { store ->
        AlertDialog(
            onDismissRequest = { storeToDelete = null },
            title = { Text("Borrar tienda") },
            text = { Text("¿Borrar \"${store.name}\"? No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    savedRepository.delete(store.id)
                    savedStores = savedRepository.all()
                    // Si era la tienda marcada en el mapa, se quita la selección
                    if (selectedStore?.id == store.id) {
                        selectedStore = null
                        selected = null
                        focus = null
                    }
                    storeToDelete = null
                }) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { storeToDelete = null }) { Text("Cancelar") }
            }
        )
    }

    registerAt?.let { point ->
        StoreDialog(
            onSave = { name, kind, description ->
                val store = savedRepository.add(name, kind, description, point.latitude, point.longitude)
                savedStores = savedRepository.all()
                registerAt = null
                showStore(store)
            },
            onDismiss = { registerAt = null }
        )
    }
}

/** Tarjeta con los datos de una tienda registrada y el botón para borrarla. */
@Composable
private fun SavedStoreCard(store: Store, meters: Float, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Store, contentDescription = null, tint = STORE_GREEN)
                Spacer(modifier = Modifier.width(8.dp))
                Text(store.name, style = MaterialTheme.typography.titleMedium)
            }
            // Los textos van debajo de su etiqueta para que los largos se lean completos
            Text("¿Qué es?", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(store.kindLabel(), style = MaterialTheme.typography.bodyMedium)
            Text("Descripción", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(store.description, style = MaterialTheme.typography.bodyMedium)
            InfoLine("Latitud", String.format(Locale.US, "%.6f", store.latitude))
            InfoLine("Longitud", String.format(Locale.US, "%.6f", store.longitude))
            InfoLine("Distancia", distanceLabel(meters))
            TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.End)) {
                Text("Borrar tienda", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Lista de tiendas con buscador, selector de distancia de búsqueda y botón para volver a buscar. */
@Composable
private fun StoreList(
    location: Location,
    stores: List<Store>,
    loading: Boolean,
    error: Boolean,
    radius: Int,
    onRadiusChange: (Int) -> Unit,
    onRefresh: () -> Unit,
    onStoreClick: (Store) -> Unit,
    modifier: Modifier = Modifier
) {
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = stores.filter {
        it.name.contains(search.trim(), ignoreCase = true) || it.kindLabel().contains(search.trim(), ignoreCase = true)
    }

    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            STORE_RADII.forEach { option ->
                FilterChip(
                    selected = radius == option,
                    onClick = { onRadiusChange(option) },
                    label = { Text(radiusLabel(option)) },
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh, enabled = !loading) {
                Icon(Icons.Filled.Refresh, contentDescription = "Buscar de nuevo")
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar tienda o tipo") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "${filtered.size} tiendas",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        when {
            loading && filtered.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            error && filtered.isEmpty() -> Message(
                text = "No se pudieron cargar las tiendas. Revisa tu conexión a internet.",
                action = "Reintentar",
                onAction = onRefresh
            )

            filtered.isEmpty() -> Text(
                text = if (stores.isEmpty()) "No hay tiendas registradas en esta zona. Prueba con una distancia mayor."
                else "Ninguna tienda coincide con la búsqueda.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { store ->
                    Card(onClick = { onStoreClick(store) }, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Filled.Store, contentDescription = null, tint = STORE_GREEN)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = store.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = store.kindLabel(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (store.description.isNotBlank()) {
                                    Text(
                                        text = store.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = distanceLabel(distanceTo(location, LatLng(store.latitude, store.longitude))),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Convierte una distancia de búsqueda en texto, en metros o kilómetros. */
private fun radiusLabel(meters: Int): String =
    if (meters >= 1_000) "${meters / 1_000} km" else "$meters m"

/** Convierte la distancia hasta un lugar en texto, en metros o kilómetros. */
private fun distanceLabel(meters: Float): String =
    if (meters >= 1_000) String.format(Locale.US, "%.1f km", meters / 1_000) else String.format(Locale.US, "%.0f m", meters)

/** Muestra un mensaje centrado con un botón para realizar una acción. */
@Composable
private fun Message(text: String, action: String, onAction: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Text(text = text, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onAction) { Text(action) }
    }
}

/** Fila que muestra el nombre de un dato y su valor. */
@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Indica si la app tiene permiso de ubicación, precisa o aproximada. */
private fun hasLocationPermission(context: Context): Boolean =
    LOCATION_PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

/** Indica si la app tiene permiso de ubicación precisa. */
private fun hasPrecisePermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/** Calcula la distancia en metros entre la posición actual y un punto del mapa. */
private fun distanceTo(location: Location, point: LatLng): Float {
    val result = FloatArray(1)
    Location.distanceBetween(location.latitude, location.longitude, point.latitude, point.longitude, result)
    return result[0]
}

/** Empieza a recibir la posición del teléfono. Solo debe llamarse cuando ya hay permiso. */
@SuppressLint("MissingPermission")
private fun startUpdates(
    client: FusedLocationProviderClient,
    request: LocationRequest,
    callback: LocationCallback
) {
    client.requestLocationUpdates(request, callback, Looper.getMainLooper())
}

/**
 * Convierte unas coordenadas en una dirección. Devuelve null si no la consigue o la búsqueda tarda
 * demasiado.
 */
private suspend fun findAddress(context: Context, latitude: Double, longitude: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    return withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                    /** Recibe el resultado de la búsqueda y entrega la primera dirección encontrada. */
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses.firstOrNull()?.getAddressLine(0))
                    }

                    /** Si falla la búsqueda de la dirección, entrega null. */
                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.getAddressLine(0)
                }.getOrNull()
            }
        }
    }
}

/** Abre los ajustes de esta app en el teléfono, para cambiar sus permisos. */
private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
}

/** Abre la posición en una app de mapas; si no se puede, usa la dirección web de Google Maps. */
private fun openInMaps(context: Context, location: Location) {
    val coords = "${location.latitude},${location.longitude}"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$coords?q=$coords(Mi ubicación)"))
    runCatching { context.startActivity(intent) }.onFailure {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$coords"))
        )
    }
}
