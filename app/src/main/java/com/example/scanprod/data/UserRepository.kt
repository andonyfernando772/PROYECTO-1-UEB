package com.example.scanprod.data

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

enum class Role(val label: String) {
    ADMIN("Administrador"),
    CLIENTE("Cliente")
}

/** savedAt: fecha en milisegundos del último cambio; null en las cuentas guardadas antes de registrarla. */
data class User(val name: String, val email: String, val role: Role, val savedAt: Long? = null)

private data class StoredUser(val user: User, val salt: String, val hash: String)

// Usuarios guardados en el dispositivo mientras no haya backend
class UserRepository(context: Context) {
    private val prefs = context.getSharedPreferences("scanprod_users", Context.MODE_PRIVATE)

    init {
        if (load().isEmpty()) {
            // Cuenta inicial para poder administrar la app
            save(listOf(newStoredUser("Administrador", DEFAULT_ADMIN_EMAIL, "123456", Role.ADMIN)))
        }
    }

    /** Devuelve la lista de usuarios registrados, sin los datos de sus contraseñas. */
    fun users(): List<User> = load().map { it.user }

    /** Comprueba el correo y la contraseña. Devuelve el usuario si son correctos, o null si no. */
    fun login(email: String, password: String): User? {
        val stored = load().find { it.user.email.equals(email.trim(), ignoreCase = true) }
            ?: return null
        return stored.user.takeIf { hash(password, stored.salt) == stored.hash }
    }

    /** Recuerda qué usuario tiene la sesión abierta; con null borra la sesión guardada. */
    fun saveSession(email: String?) {
        prefs.edit().apply {
            if (email == null) remove(KEY_SESSION) else putString(KEY_SESSION, email)
        }.apply()
    }

    /** Devuelve el usuario de la sesión guardada, o null si no hay sesión o la cuenta ya no existe. */
    fun restoreSession(): User? {
        val email = prefs.getString(KEY_SESSION, null) ?: return null
        return load().find { it.user.email.equals(email, ignoreCase = true) }?.user
    }

    /** Crea una cuenta nueva. Devuelve un mensaje si el correo ya está registrado, o null si se creó. */
    fun register(name: String, email: String, password: String, role: Role = Role.CLIENTE): String? {
        val all = load()
        if (all.any { it.user.email.equals(email.trim(), ignoreCase = true) }) {
            return "Ya existe una cuenta con ese correo"
        }
        save(all + newStoredUser(name.trim(), email.trim(), password, role))
        return null
    }

    /**
     * Cambia el rol de un usuario. No permite quitar el rol al único administrador; en ese caso
     * devuelve un mensaje de error.
     */
    fun setRole(email: String, role: Role): String? {
        val all = load()
        if (role == Role.CLIENTE && isLastAdmin(all, email)) {
            return "Debe quedar al menos un administrador"
        }
        val now = System.currentTimeMillis()
        save(all.map { if (it.user.email == email) it.copy(user = it.user.copy(role = role, savedAt = now)) else it })
        return null
    }

    /**
     * Elimina la cuenta de un usuario, excepto si es el único administrador. Devuelve un mensaje de
     * error o null.
     */
    fun delete(email: String): String? {
        val all = load()
        if (isLastAdmin(all, email)) return "Debe quedar al menos un administrador"
        save(all.filterNot { it.user.email == email })
        return null
    }

    /** Indica si el correo pertenece al único administrador que queda. */
    private fun isLastAdmin(all: List<StoredUser>, email: String): Boolean {
        val admins = all.filter { it.user.role == Role.ADMIN }
        return admins.size == 1 && admins[0].user.email == email
    }

    /** Prepara una cuenta para guardarla: genera una sal aleatoria y calcula el hash de la contraseña. */
    private fun newStoredUser(name: String, email: String, password: String, role: Role): StoredUser {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        return StoredUser(User(name, email, role, System.currentTimeMillis()), salt, hash(password, salt))
    }

    /**
     * Calcula el hash SHA-256 de la sal junto con la contraseña, para no guardar la contraseña en
     * texto plano.
     */
    private fun hash(password: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + password).toByteArray()).toHex()

    /** Convierte una secuencia de bytes en texto hexadecimal. */
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    /** Lee los usuarios guardados en el teléfono. */
    private fun load(): List<StoredUser> {
        val array = JSONArray(prefs.getString(KEY_USERS, "[]"))
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            StoredUser(
                User(
                    o.getString("name"),
                    o.getString("email"),
                    Role.valueOf(o.getString("role")),
                    if (o.has("savedAt")) o.getLong("savedAt") else null
                ),
                o.getString("salt"),
                o.getString("hash")
            )
        }
    }

    /** Guarda en el teléfono la lista de usuarios en formato JSON. */
    private fun save(users: List<StoredUser>) {
        val array = JSONArray()
        users.forEach {
            array.put(
                JSONObject()
                    .put("name", it.user.name)
                    .put("email", it.user.email)
                    .put("role", it.user.role.name)
                    .put("savedAt", it.user.savedAt)
                    .put("salt", it.salt)
                    .put("hash", it.hash)
            )
        }
        prefs.edit().putString(KEY_USERS, array.toString()).apply()
    }

    companion object {
        const val DEFAULT_ADMIN_EMAIL = "admin@scanprod.com"
        private const val KEY_USERS = "users"
        private const val KEY_SESSION = "session_email"
    }
}
