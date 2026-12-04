package dev.andre.nutritionist.android.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeystoreAuthStorageTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val file: File get() = File(context.noBackupFilesDir, "auth_test.bin")
    private val keys = MemoryKeyStore()
    private var legacyRemovals = 0 // mutable by design: счётчик вызовов в проверке

    @Before
    fun forgetPreviousRun() {
        file.delete()
    }

    @Test
    fun savedSignInSurvivesRestartAndIsNotReadableInTheFile() = runTest {
        storage().apply {
            saveAuthStateJson("""{"refreshToken":"secret-refresh"}""")
            saveUserRole("COACH")
            savePendingAuthorization("pkce")
        }

        val reopened = storage()
        assertEquals("""{"refreshToken":"secret-refresh"}""", reopened.getAuthStateJson())
        assertEquals("COACH", reopened.getUserRoleSync())
        assertEquals("pkce", reopened.getPendingAuthorization())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("secret-refresh"))
    }

    @Test
    fun clearingForgetsEverythingAlsoAfterRestart() = runTest {
        storage().apply {
            saveAuthStateJson("state")
            saveUserRole("COACH")
            clear()
        }

        val reopened = storage()
        assertNull(reopened.getAuthStateJsonSync())
        assertNull(reopened.getUserRoleSync())
    }

    @Test
    fun aFileWhoseKeyIsGoneIsErasedAndANewSignInIsStored() = runTest {
        storage().saveAuthStateJson("old")
        keys.delete()

        val reopened = storage()
        assertNull(reopened.getAuthStateJson())
        reopened.saveAuthStateJson("new")
        assertEquals("new", storage().getAuthStateJson())
    }

    @Test
    fun aDamagedFileIsErased() = runTest {
        file.writeBytes(byteArrayOf(7, 7, 7))

        assertNull(storage().getAuthStateJson())
    }

    @Test
    fun storageOfEarlierVersionsIsRemovedOncePerLaunch() = runTest {
        val storage = storage()
        storage.getAuthStateJson()
        storage.saveAuthStateJson("state")
        storage.getAuthStateJson()

        assertEquals(1, legacyRemovals)
    }

    private fun storage() = KeystoreAuthStorage(
        file = file,
        keys = keys,
        dispatchers = DefaultCoroutineDispatchers(),
        removeLegacy = { legacyRemovals++ },
    )

    /** Ключ в памяти вместо Android Keystore, которого в Robolectric нет. */
    private class MemoryKeyStore : AuthKeyStore {
        private var key: SecretKey? = null // mutable by design: ключ можно потерять

        override fun loadOrCreate(): SecretKey =
            key ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }

        override fun delete() {
            key = null
        }
    }
}
