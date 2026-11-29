package dev.andre.nutritionist.android.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import kotlinx.coroutines.withContext

/**
 * Реализация безопасного хранилища AuthState на базе EncryptedSharedPreferences и Android Keystore.
 * Криптографические операции и чтение/запись выполняются строго на [dispatchers.io].
 */
class EncryptedPrefsAuthStorage(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
    private val prefFileName: String = DEFAULT_PREF_NAME,
) : AuthStorage {

    private val sharedPreferences: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            prefFileName,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun getAuthStateJsonSync(): String? {
        return sharedPreferences.getString(KEY_AUTH_STATE_JSON, null)
    }

    override suspend fun getAuthStateJson(): String? = withContext(dispatchers.io) {
        getAuthStateJsonSync()
    }

    override suspend fun saveAuthStateJson(json: String): Unit = withContext(dispatchers.io) {
        check(sharedPreferences.edit().putString(KEY_AUTH_STATE_JSON, json).commit())
    }

    override fun getUserRoleSync(): String? {
        return sharedPreferences.getString(KEY_USER_ROLE, null)
    }

    override suspend fun saveUserRole(roleName: String): Unit = withContext(dispatchers.io) {
        sharedPreferences.edit()
            .putString(KEY_USER_ROLE, roleName)
            .apply()
    }

    override suspend fun clear(): Unit = withContext(dispatchers.io) {
        sharedPreferences.edit()
            .remove(KEY_AUTH_STATE_JSON)
            .remove(KEY_USER_ROLE)
            .remove(KEY_PENDING_AUTHORIZATION)
            .apply()
    }

    override suspend fun getPendingAuthorization(): String? = withContext(dispatchers.io) {
        sharedPreferences.getString(KEY_PENDING_AUTHORIZATION, null)
    }

    override suspend fun savePendingAuthorization(value: String?) {
        withContext(dispatchers.io) {
            check(sharedPreferences.edit().putString(KEY_PENDING_AUTHORIZATION, value).commit())
        }
    }

    companion object {
        const val DEFAULT_PREF_NAME: String = "auth_encrypted_prefs"
        const val KEY_AUTH_STATE_JSON: String = "key_auth_state_json"
        const val KEY_USER_ROLE: String = "key_user_role"
        private const val KEY_PENDING_AUTHORIZATION = "pending_authorization"
    }
}
