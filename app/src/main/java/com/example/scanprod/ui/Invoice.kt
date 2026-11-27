package com.example.scanprod.ui

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.scanprod.data.Product
import java.util.Locale

// Se conserva la referencia mientras carga la página, para que no se libere antes de imprimir
private var pendingPrintView: WebView? = null

/**
 * Prepara la factura del carrito y abre la impresión de Android, desde donde se puede imprimir o
 * guardar como PDF. [rows] contiene cada producto con su cantidad.
 */
internal fun printInvoice(context: Context, customer: String, rows: List<Pair<Product, Int>>) {
    val now = System.currentTimeMillis()
    val jobName = "Factura ScanProd $now"
    val webView = WebView(context)
    webView.webViewClient = object : WebViewClient() {
        /** Cuando la factura termina de cargar, la envía al diálogo de impresión de Android. */
        override fun onPageFinished(view: WebView, url: String?) {
            val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(jobName, view.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
            pendingPrintView = null
        }
    }
    pendingPrintView = webView
    webView.loadDataWithBaseURL(null, invoiceHtml(customer, rows, now), "text/html", "UTF-8", null)
}

/** Crea el contenido HTML de la factura con los datos del cliente, los productos, las unidades y el total. */
private fun invoiceHtml(customer: String, rows: List<Pair<Product, Int>>, date: Long): String {
    val lines = rows.joinToString("") { (product, quantity) ->
        // Datos guardados del producto; los que no existen no se muestran
        val details = listOfNotNull(
            "Código: ${product.code}",
            product.kind.takeIf { it.isNotBlank() }?.let { "Qué es: $it" },
            product.description.takeIf { it.isNotBlank() }?.let { "Descripción: $it" },
            "Stock registrado: ${product.quantity}",
            product.createdAt?.let { "Creado: ${formatDateTime(it)}" },
            product.updatedAt?.let { "Última modificación: ${formatDateTime(it)}" },
            product.savedBy?.let { "Guardado por: $it" }
        ).joinToString("<br>") { escape(it) }
        "<tr><td><b>${escape(product.name)}</b><br><small>$details</small></td>" +
            "<td class='n'>$quantity</td>" +
            "<td class='n'>${invoiceMoney(product.price)}</td>" +
            "<td class='n'>${invoiceMoney(product.price * quantity)}</td></tr>"
    }
    val units = rows.sumOf { it.second }
    val total = rows.sumOf { (product, quantity) -> product.price * quantity }

    return """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"><style>
        body { font-family: sans-serif; font-size: 12px; color: #000; }
        table { width: 100%; border-collapse: collapse; }
        th, td { border-bottom: 1px solid #999; padding: 6px 4px; text-align: left; vertical-align: top; }
        tr { page-break-inside: avoid; }
        .n { text-align: right; white-space: nowrap; }
        small { color: #444; }
        </style></head><body>
        <h2>ScanProd - Factura</h2>
        <p>Fecha: ${formatDateTime(date)}<br>Cliente: ${escape(customer)}</p>
        <table>
        <thead><tr><th>Producto</th><th class="n">Cant.</th><th class="n">P. unitario</th><th class="n">Subtotal</th></tr></thead>
        <tbody>$lines</tbody>
        </table>
        <p class="n">Unidades: $units</p>
        <h3 class="n">Total: ${invoiceMoney(total)}</h3>
        </body></html>
    """.trimIndent()
}

/** Convierte los caracteres especiales para que el texto se muestre correctamente dentro del HTML. */
private fun escape(text: String) = TextUtils.htmlEncode(text)

/** Da formato de dinero a un valor, con signo de dólar y dos decimales. */
private fun invoiceMoney(value: Double) = String.format(Locale.US, "$%.2f", value)
