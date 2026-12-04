package dev.andre.nutritionist.android.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Открывает хранилище, а если его нечем расшифровать (файл вернулся из резервной копии, а ключ остался на прежней
 * установке), стирает его и открывает заново: достаточно войти ещё раз.
 */
internal fun <T> openOrReset(open: () -> T, reset: () -> Unit): T = try {
    open()
} catch (unreadable: GeneralSecurityException) {
    reset()
    open()
} catch (unreadable: IOException) {
    reset()
    open()
} catch (unreadable: SecurityException) {
    reset()
    open()
}

/** Ключ шифрования токенов. На устройстве он создаётся в Android Keystore и не покидает его. */
interface AuthKeyStore {
    fun loadOrCreate(): SecretKey

    fun delete()
}

class AndroidAuthKeyStore(private val alias: String = DEFAULT_ALIAS) : AuthKeyStore {

    override fun loadOrCreate(): SecretKey {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    override fun delete() {
        keyStore().deleteEntry(alias)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    companion object {
        const val DEFAULT_ALIAS = "fitassistant_auth_key"
        private const val PROVIDER = "AndroidKeyStore"
        private const val KEY_BITS = 256
    }
}

/**
 * Состояние входа в файле, зашифрованном AES-GCM ключом из Android Keystore (`AGENTS.md` §3.6). Файл лежит там,
 * откуда система не делает резервных копий.
 */
class KeystoreAuthStorage(
    private val file: File,
    private val keys: AuthKeyStore,
    private val dispatchers: CoroutineDispatchers,
    /** Убирает то, что хранили прежние версии приложения. */
    private val removeLegacy: () -> Unit = {},
) : AuthStorage {

    constructor(context: Context, dispatchers: CoroutineDispatchers) : this(
        file = File(context.noBackupFilesDir, FILE_NAME),
        keys = AndroidAuthKeyStore(),
        dispatchers = dispatchers,
        removeLegacy = { removeEncryptedPreferences(context) },
    )

    private val staged = File(file.parentFile, "${file.name}.new")
    private val lock = Any()

    // mutable by design: расшифрованные значения живут только в памяти процесса
    private var cached: Map<String, String>? = null

    override fun getAuthStateJsonSync(): String? = values()[KEY_AUTH_STATE]

    override suspend fun getAuthStateJson(): String? = withContext(dispatchers.io) { getAuthStateJsonSync() }

    override suspend fun saveAuthStateJson(json: String): Unit = update { it + (KEY_AUTH_STATE to json) }

    override fun getUserRoleSync(): String? = values()[KEY_USER_ROLE]

    override suspend fun saveUserRole(roleName: String): Unit = update { it + (KEY_USER_ROLE to roleName) }

    override suspend fun getPendingAuthorization(): String? =
        withContext(dispatchers.io) { values()[KEY_PENDING_AUTHORIZATION] }

    override suspend fun savePendingAuthorization(value: String?): Unit = update {
        if (value == null) it - KEY_PENDING_AUTHORIZATION else it + (KEY_PENDING_AUTHORIZATION to value)
    }

    override suspend fun clear(): Unit = update { emptyMap() }

    private fun values(): Map<String, String> = synchronized(lock) {
        cached ?: load().also { cached = it }
    }

    private fun load(): Map<String, String> {
        // Прежнее хранилище не переносится: после обновления тестовой сборки достаточно войти ещё раз.
        runCatching(removeLegacy)
        return openOrReset(::read, ::reset)
    }

    private suspend fun update(change: (Map<String, String>) -> Map<String, String>) {
        withContext(dispatchers.io) {
            synchronized(lock) {
                val next = change(values())
                try {
                    write(next)
                } catch (unusableKey: GeneralSecurityException) {
                    reset()
                    write(next)
                }
                cached = next
            }
        }
    }

    private fun read(): Map<String, String> {
        if (!file.exists()) return emptyMap()
        val sealed = file.readBytes()
        val input = DataInputStream(sealed.inputStream())
        if (input.readByte() != FORMAT) throw IOException("Unknown format of the sign-in storage")
        val iv = ByteArray(input.readByte().toInt().coerceIn(0, MAX_IV_BYTES)).also(input::readFully)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keys.loadOrCreate(), GCMParameterSpec(TAG_BITS, iv))
        val plain = cipher.doFinal(input.readBytes()).toString(Charsets.UTF_8)
        return try {
            val json = JSONObject(plain)
            json.keys().asSequence().associateWith(json::getString)
        } catch (broken: JSONException) {
            throw IOException("Broken sign-in storage", broken)
        }
    }

    private fun write(values: Map<String, String>) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.loadOrCreate())
        val sealed = cipher.doFinal(JSONObject(values).toString().toByteArray(Charsets.UTF_8))
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeByte(FORMAT.toInt())
            writeByte(cipher.iv.size)
            write(cipher.iv)
            write(sealed)
        }
        // Новое содержимое целиком пишется рядом и подменяет прежнее одним переименованием.
        FileOutputStream(staged).use { stream ->
            stream.write(bytes.toByteArray())
            stream.fd.sync()
        }
        Files.move(staged.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** Удаляет файл и ключ, которым его уже нельзя прочитать. */
    private fun reset() {
        file.delete()
        staged.delete()
        keys.delete()
    }

    private companion object {
        const val FILE_NAME = "auth_state.bin"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT: Byte = 1
        const val TAG_BITS = 128
        const val MAX_IV_BYTES = 32
        const val KEY_AUTH_STATE = "auth_state"
        const val KEY_USER_ROLE = "user_role"
        const val KEY_PENDING_AUTHORIZATION = "pending_authorization"

        private const val LEGACY_PREFERENCES = "auth_encrypted_prefs"
        private const val LEGACY_MASTER_KEY = "_androidx_security_master_key_"

        fun removeEncryptedPreferences(context: Context) {
            context.deleteSharedPreferences(LEGACY_PREFERENCES)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(LEGACY_MASTER_KEY)
        }
    }
}
