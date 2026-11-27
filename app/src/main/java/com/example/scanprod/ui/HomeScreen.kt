package com.example.scanprod.ui

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.scanprod.data.Product
import com.example.scanprod.data.OnlineProduct
import com.example.scanprod.data.ProductImages
import com.example.scanprod.data.Role
import com.example.scanprod.data.User
import com.example.scanprod.data.lookupOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Producto que se está creando (original null) o modificando
internal data class Editing(val original: String?, val product: Product)

// Colores de acento del catálogo estilo tienda en línea
private val ShopOrange = Color(0xFFFB6A00)
private val ShopGreen = Color(0xFF0A8A3A)
// Por debajo de esta cantidad el stock se resalta como "últimas unidades"
private const val LOW_STOCK = 5
// Espera tras el último cambio del código, para no buscar mientras se sigue escribiendo
private const val LOOKUP_DELAY_MS = 500L

/** Indica si un texto parece un código de barras: solo números y de 8 a 14 dígitos. */
private fun isBarcode(code: String) = code.length in 8..14 && code.all(Char::isDigit)

/**
 * Pantalla principal: muestra las tarjetas de funciones y el catálogo, donde se puede buscar, ver,
 * crear, modificar y eliminar productos.
 */
@Composable
fun HomeScreen(
    user: User,
    products: List<Product>,
    onSave: (originalCode: String?, product: Product) -> String?,
    onDelete: (code: String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenAr: () -> Unit,
    cartCount: Int,
    onOpenCart: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onLogout: () -> Unit,
    onOpenAdmin: () -> Unit,
    modifier: Modifier = Modifier
) {
    var search by rememberSaveable { mutableStateOf("") }
    // Al inicio solo se ven las tarjetas de funciones; el catálogo se abre con la tarjeta "Inicio"
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showCatalog) { showCatalog = false }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var toDelete by remember { mutableStateOf<Product?>(null) }
    // Código del producto recién guardado, para mostrar la confirmación con sus detalles
    var savedCode by remember { mutableStateOf<String?>(null) }
    // Código del producto que se tocó en el catálogo, para mostrar sus detalles
    var viewingCode by remember { mutableStateOf<String?>(null) }

    // Solo se vuelve a filtrar cuando cambian los productos o la búsqueda, no en cada repintado
    val filtered = remember(products, search) {
        products.filter {
            it.name.contains(search.trim(), ignoreCase = true) || it.code.contains(search.trim())
        }
    }

    // El Scaffold de MainActivity ya aplica los márgenes del sistema
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (showCatalog) {
                ExtendedFloatingActionButton(
                    onClick = { editing = Editing(null, Product("", "", 0, 0.0)) },
                    containerColor = ShopOrange,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Nuevo") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // El botón de modo claro/oscuro va a la izquierda, al mismo nivel que la búsqueda
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)
            ) {
                if (showCatalog) {
                    IconButton(onClick = { showCatalog = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
                ThemeToggleButton(darkTheme = darkTheme, onToggle = onToggleTheme)
                if (showCatalog) {
                    Spacer(modifier = Modifier.width(8.dp))
                    SearchBar(
                        value = search,
                        onValueChange = { search = it },
                        onCameraClick = onOpenScanner,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Franja de resumen, como la de beneficios de las tiendas en línea
            if (showCatalog) Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                SummaryItem("${products.size} productos")
                Text(" | ", color = MaterialTheme.colorScheme.outline)
                SummaryItem("${products.sumOf { it.quantity }} unidades")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = user.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Funciones de la app en tarjetas (antes eran la barra inferior)
                if (!showCatalog) {
                    item(key = "fn_home") {
                        FunctionCard("Inicio", "Catálogo", "${products.size} productos", Icons.Filled.Home, selected = true) { showCatalog = true }
                    }
                    item(key = "fn_scan") {
                        FunctionCard("Escanear", "Código de barras", "Buscar un producto", Icons.Filled.QrCodeScanner, onClick = onOpenScanner)
                    }
                    item(key = "fn_ar") {
                        FunctionCard("AR", "Realidad aumentada", "Ver en tu espacio", Icons.Filled.ViewInAr, onClick = onOpenAr)
                    }
                    item(key = "fn_cart") {
                        FunctionCard("Carrito", "$cartCount en el carrito", "Tus compras", Icons.Filled.ShoppingCart, badge = cartCount, onClick = onOpenCart)
                    }
                    item(key = "fn_loc") {
                        FunctionCard("Ubicación", "Tiendas cercanas", "Mapa y lista", Icons.Filled.LocationOn, onClick = onOpenLocation)
                    }
                    if (user.role == Role.ADMIN) {
                        item(key = "fn_admin") {
                            FunctionCard("Usuarios", "Administración", "Gestionar cuentas", Icons.Filled.AdminPanelSettings, onClick = onOpenAdmin)
                        }
                    }
                    item(key = "fn_logout") {
                        FunctionCard("Salir", "Cerrar sesión", user.name, Icons.AutoMirrored.Filled.Logout, onClick = onLogout)
                    }
                } else if (filtered.isEmpty()) {
                    item(span = { GridItemSpan(2) }, key = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (products.isEmpty()) "El catálogo está vacío.\nCrea un producto."
                                else "Ningún producto coincide con la búsqueda.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.code }, contentType = { "product" }) { product ->
                        ProductCard(
                            product = product,
                            onOpen = { viewingCode = product.code },
                            onEdit = { editing = Editing(product.code, product) },
                            onDelete = { toDelete = product }
                        )
                    }
                }
                item(span = { GridItemSpan(2) }, key = "end") { Spacer(modifier = Modifier.height(4.dp)) }
            }
        }
    }

    editing?.let { current ->
        ProductDialog(
            editing = current,
            onSave = { product ->
                onSave(current.original, product).also { error ->
                    if (error == null) {
                        editing = null
                        savedCode = product.code
                    }
                }
            },
            onDismiss = { editing = null }
        )
    }

    products.find { it.code == savedCode }?.let { product ->
        AlertDialog(
            onDismissRequest = { savedCode = null },
            title = { Text("Producto guardado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProductImage(image = product.image, size = 56.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(product.name, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ProductFacts(product)
                }
            },
            confirmButton = {
                TextButton(onClick = { savedCode = null }) { Text("Aceptar") }
            }
        )
    }

    products.find { it.code == viewingCode }?.let { product ->
        AlertDialog(
            onDismissRequest = { viewingCode = null },
            title = { Text(product.name) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    ProductPhoto(
                        image = product.image,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ProductFacts(product)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewingCode = null
                    editing = Editing(product.code, product)
                }) { Text("Modificar") }
            },
            dismissButton = {
                TextButton(onClick = { viewingCode = null }) { Text("Cerrar") }
            }
        )
    }

    toDelete?.let { product ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminar producto") },
            text = { Text("¿Eliminar \"${product.name}\" del catálogo?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(product.code)
                    toDelete = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Cancelar") }
            }
        )
    }
}

/** Barra para buscar productos por nombre o código, con acceso al escáner. */
@Composable
private fun SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    onCameraClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
            .padding(start = 18.dp, end = 4.dp)
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = "Buscar por nombre o código",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(ShopOrange),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Borrar búsqueda",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .padding(6.dp)
                    .size(20.dp)
                    .clickableNoRipple { onValueChange("") }
            )
        }
        Icon(
            Icons.Filled.PhotoCamera,
            contentDescription = "Escanear código",
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(24.dp)
                .clickableNoRipple(onCameraClick)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 52.dp, height = 38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface)
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface
            )
        }
    }
}

/** Muestra un dato del resumen del catálogo con un icono de verificación. */
@Composable
private fun SummaryItem(text: String) {
    Icon(Icons.Filled.Check, contentDescription = null, tint = ShopGreen, modifier = Modifier.size(16.dp))
    Spacer(modifier = Modifier.width(2.dp))
    Text(text = text, color = ShopGreen, style = MaterialTheme.typography.labelLarge)
}

/** Tarjeta del menú principal que abre una función de la app; puede mostrar un contador. */
@Composable
private fun FunctionCard(
    title: String,
    subtitle: String,
    description: String,
    icon: ImageVector,
    selected: Boolean = false,
    badge: Int = 0,
    onClick: () -> Unit
) {
    val accent = if (selected) ShopOrange else MaterialTheme.colorScheme.onSurface
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (badge > 0) {
                    BadgedBox(badge = { Badge(containerColor = ShopOrange) { Text(badge.toString()) } }) {
                        Icon(icon, contentDescription = null, tint = accent)
                    }
                } else {
                    Icon(icon, contentDescription = null, tint = accent)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(title, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Permite tocar un elemento sin mostrar el efecto visual de la pulsación. */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(
            interactionSource = null,
            indication = null,
            onClick = onClick
        )
    )

/**
 * Formulario para crear o modificar un producto: foto, código, nombre, qué es, descripción, cantidad y
 * precio. Al crearlo, intenta completar el nombre y la foto desde internet.
 */
@Composable
internal fun ProductDialog(
    editing: Editing,
    onSave: (Product) -> String?,
    onDismiss: () -> Unit
) {
    val initial = editing.product
    var code by remember { mutableStateOf(initial.code) }
    var name by remember { mutableStateOf(initial.name) }
    var quantity by remember { mutableStateOf(initial.quantity.toString()) }
    var price by remember {
        mutableStateOf(if (initial.price == 0.0) "" else String.format(Locale.US, "%.2f", initial.price))
    }
    var image by remember { mutableStateOf(initial.image) }
    var kind by remember { mutableStateOf(initial.kind) }
    var description by remember { mutableStateOf(initial.description) }
    var error by remember { mutableStateOf<String?>(null) }
    var lookupMessage by remember { mutableStateOf<String?>(null) }
    // Datos que puso la búsqueda en internet, para descartarlos si luego cambia el código
    var filled by remember { mutableStateOf<OnlineProduct?>(null) }

    // Al crear un producto, el nombre y la foto se toman de internet según su código de barras.
    // Solo se rellena lo que esté vacío, para no pisar lo que ya se haya escrito.
    if (editing.original == null) {
        LaunchedEffect(code) {
            lookupMessage = null
            filled?.let {
                if (name == it.name) name = ""
                if (image == it.imageUrl) image = null
            }
            filled = null
            if (!isBarcode(code) || (name.isNotBlank() && image != null)) return@LaunchedEffect
            delay(LOOKUP_DELAY_MS)
            lookupMessage = "Buscando en internet…"
            val found = lookupOnline(code)
            if (found == null) {
                lookupMessage = "No se encontró en internet. Completa los datos a mano."
            } else {
                lookupMessage = null
                val applied = OnlineProduct(
                    found.name.takeIf { name.isBlank() },
                    found.imageUrl.takeIf { image == null }
                )
                applied.name?.let { name = it }
                applied.imageUrl?.let { image = it }
                filled = applied
            }
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { ProductImages.copyFromGallery(context, uri)?.let { image = it } }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) scope.launch { image = ProductImages.saveBitmap(context, bitmap) }
    }
    // La app declara el permiso de cámara, así que hay que tenerlo antes de abrir la cámara del sistema
    val cameraPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) photoLauncher.launch(null)
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing.original == null) "Nuevo producto" else "Modificar producto") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductImage(image = image, size = 88.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        TextButton(onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) photoLauncher.launch(null)
                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                            Text("  Tomar foto")
                        }
                        TextButton(onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                            Text("  Galería")
                        }
                        if (image != null) {
                            TextButton(onClick = { image = null }) { Text("Quitar foto") }
                        }
                    }
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.trim() },
                    label = { Text("Código") },
                    singleLine = true
                )
                lookupMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = kind,
                    onValueChange = { kind = it },
                    label = { Text("¿Qué es?") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción") },
                    minLines = 3
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it.filter(Char::isDigit) },
                    label = { Text("Cantidad") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.replace(',', '.') },
                    label = { Text("Precio") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                SavedDetails(initial)
                error?.let {
                    Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val qty = quantity.toIntOrNull()
                val cost = if (price.isBlank()) 0.0 else price.toDoubleOrNull()
                error = when {
                    code.isEmpty() -> "Escribe el código"
                    name.isBlank() -> "Escribe el nombre"
                    qty == null -> "Cantidad inválida"
                    cost == null || cost < 0 -> "Precio inválido"
                    else -> onSave(
                        Product(
                            code, name.trim(), qty, cost, image,
                            kind = kind.trim(), description = description.trim()
                        )
                    )
                }
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/** Convierte una fecha en milisegundos a texto con el formato día/mes/año hora:minutos. */
internal fun formatDateTime(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis))

/** Da formato de dinero a un valor, con signo de dólar y dos decimales. */
private fun shopMoney(value: Double) = String.format(Locale.US, "$%.2f", value)

/** Muestra los datos de un producto en las ventanas de detalles y de confirmación. */
@Composable
private fun ProductFacts(product: Product) {
    DetailRow("Código", product.code)
    DetailRow("Cantidad", product.quantity.toString())
    DetailRow("Precio", shopMoney(product.price))
    DetailRow("Valor en stock", shopMoney(product.price * product.quantity))
    SavedDetails(product)
}

/** Muestra las fechas de creación y modificación y quién guardó el producto, si esos datos existen. */
@Composable
private fun SavedDetails(product: Product) {
    product.createdAt?.let { DetailRow("Creado", formatDateTime(it)) }
    product.updatedAt?.let { DetailRow("Última modificación", formatDateTime(it)) }
    product.savedBy?.let { DetailRow("Guardado por", it) }
}

/** Fila que muestra una etiqueta y su valor. */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/** Tarjeta de un producto en el catálogo, con opciones para verlo, modificarlo o eliminarlo. */
@Composable
private fun ProductCard(
    product: Product,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Box con foto cuadrada: más liviano que BoxWithConstraints al deslizar la lista
        Box {
            ProductPhoto(image = product.image, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
            // Botón pequeño para eliminar, sobre la esquina de la foto
            Surface(
                onClick = onDelete,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, contentDescription = "Eliminar", modifier = Modifier.size(16.dp))
                }
            }
            if (product.quantity in 1..LOW_STOCK) {
                Text(
                    text = "ÚLTIMAS UNIDADES",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(ShopOrange)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            Text(
                text = product.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = product.code,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = when {
                    product.quantity == 0 -> "AGOTADO"
                    product.quantity <= LOW_STOCK -> "Quedan ${product.quantity}"
                    else -> "Stock: ${product.quantity}"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (product.quantity <= LOW_STOCK) ShopOrange else MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Siempre ocupa una línea, para que las tarjetas de una misma fila tengan igual altura
            Text(
                text = product.updatedAt?.let { "Guardado: ${formatDateTime(it)}" } ?: "Sin fecha de guardado",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = shopMoney(product.price),
                    color = ShopOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedIconButton(
                    onClick = onEdit,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Modificar", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
