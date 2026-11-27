package com.example.scanprod.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** savedAt: fecha en milisegundos del último cambio; null en lo guardado antes de registrarla. */
data class CartItem(val code: String, val quantity: Int, val savedAt: Long? = null)

/**
 * Carrito de productos seleccionados (código y cantidad). Se guarda en el teléfono en cada cambio,
 * así que sigue ahí aunque se cierre la app. La lista es observable desde Compose.
 */
class Cart(context: Context) {
    private val prefs = context.getSharedPreferences("scanprod_cart", Context.MODE_PRIVATE)

    val items = mutableStateListOf<CartItem>().apply { addAll(load()) }

    /** Devuelve cuántas unidades de un producto hay en el carrito, o 0 si no está. */
    fun quantityOf(code: String): Int = items.find { it.code == code }?.quantity ?: 0

    /** Devuelve la fecha del último cambio de un producto del carrito, o null si no se conoce. */
    fun savedAtOf(code: String): Long? = items.find { it.code == code }?.savedAt

    /** Suma unidades de un producto al carrito (1 si no se indica la cantidad). */
    fun add(code: String, amount: Int = 1) = setQuantity(code, quantityOf(code) + amount)

    /** Cambia la cantidad de un producto y guarda el carrito. Con 0 o menos, quita el producto. */
    fun setQuantity(code: String, quantity: Int) {
        val index = items.indexOfFirst { it.code == code }
        val item = CartItem(code, quantity, System.currentTimeMillis())
        when {
            quantity <= 0 -> if (index >= 0) items.removeAt(index)
            index >= 0 -> items[index] = item
            else -> items.add(0, item)
        }
        persist()
    }

    /** Vacía el carrito y guarda el cambio. */
    fun clear() {
        items.clear()
        persist()
    }

    /** Lee el carrito guardado en el teléfono. Si los datos no se pueden leer, devuelve una lista vacía. */
    private fun load(): List<CartItem> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            CartItem(o.getString("code"), o.getInt("qty"), if (o.has("savedAt")) o.getLong("savedAt") else null)
        }
    }.getOrDefault(emptyList())

    /** Guarda en el teléfono el carrito actual en formato JSON. */
    private fun persist() {
        val array = JSONArray()
        items.forEach {
            array.put(JSONObject().put("code", it.code).put("qty", it.quantity).put("savedAt", it.savedAt))
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "items"
    }
}
