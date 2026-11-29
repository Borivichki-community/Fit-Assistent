package dev.andre.nutritionist.android.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.andre.nutritionist.android.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import net.openid.appauth.AuthorizationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthIntentProviderTest {
    @Test
    fun `registration uses Keycloak registration endpoint with PKCE`() = runTest {
        val service = AuthorizationService(ApplicationProvider.getApplicationContext<Context>())
        try {
            val provider = AppAuthIntentProvider(AuthConfig(), service, TestCoroutineDispatchers())
            val login = provider.createAuthRequest(idpHint = null, prompt = "login")
            val register = provider.createAuthRequest(idpHint = null, prompt = "create")
            assertEquals("auth", login.toUri().lastPathSegment)
            assertEquals("login", login.toUri().getQueryParameter("prompt"))
            assertEquals("registrations", register.toUri().lastPathSegment)
            assertNull(register.toUri().getQueryParameter("prompt"))
            assertEquals(login.configuration.tokenEndpoint, register.configuration.tokenEndpoint)
            assertEquals("S256", register.toUri().getQueryParameter("code_challenge_method"))
            assertNotNull(register.toUri().getQueryParameter("code_challenge"))
        } finally {
            service.dispose()
        }
    }
}
