package com.example.scanprod.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Tiendas registradas por el usuario al tocar un punto del mapa. Se guardan en el teléfono. */
class SavedStores(context: Context) {
    private val prefs = context.getSharedPreferences("scanprod_stores", Context.MODE_PRIVATE)

    /**
     * Devuelve las tiendas registradas por el usuario. Si los datos no se pueden leer, devuelve una
     * lista vacía.
     */
    fun all(): List<Store> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Store(
                id = o.getLong("id"),
                name = o.getString("name"),
                kind = o.getString("kind"),
                latitude = o.getDouble("lat"),
                longitude = o.getDouble("lon"),
                description = o.optString("description")
            )
        }
    }.getOrDefault(emptyList())

    /** Registra una tienda en el punto indicado, la guarda en el teléfono y la devuelve. */
    fun add(name: String, kind: String, description: String, latitude: Double, longitude: Double): Store {
        // Id negativo para no coincidir con los de OpenStreetMap, que son positivos
        val store = Store(-System.currentTimeMillis(), name, kind, latitude, longitude, description)
        persist(all() + store)
        return store
    }

    /** Borra la tienda registrada que tiene el id indicado. */
    fun delete(id: Long) = persist(all().filterNot { it.id == id })

    /** Guarda en el teléfono la lista de tiendas en formato JSON. */
    private fun persist(stores: List<Store>) {
        val array = JSONArray()
        stores.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("kind", it.kind)
                    .put("description", it.description)
                    .put("lat", it.latitude)
                    .put("lon", it.longitude)
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "stores"
    }
}
