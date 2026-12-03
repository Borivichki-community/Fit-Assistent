package dev.andre.nutritionist.android.auth

import android.net.Uri
import dev.andre.nutritionist.android.fake.FakeAuthStorage
import kotlinx.coroutines.test.runTest
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PendingAuthorizationTest {
    @Test
    fun callbackSurvivesRecreationAndCannotBeReplayed() = runTest {
        val storage = FakeAuthStorage()
        val request = AuthorizationRequest.Builder(
            AuthorizationServiceConfiguration(
                Uri.parse("https://login.example.test/auth"),
                Uri.parse("https://login.example.test/token"),
            ),
            "mobile",
            ResponseTypeValues.CODE,
            Uri.parse(AuthConfig.DEFAULT_REDIRECT_URI),
        ).setState("request-state").build()
        PendingAuthorization(storage).save(request)

        val recreated = PendingAuthorization(storage)
        val redirect = request.redirectUri.buildUpon().appendQueryParameter("code", "test-code").build()
        val wrongState = runCatching {
            recreated.consume(redirect.buildUpon().appendQueryParameter("state", "wrong-state").build())
        }
        assertTrue(wrongState.exceptionOrNull() is IllegalArgumentException)
        val matching = redirect.buildUpon().appendQueryParameter("state", "request-state").build()
        val response = recreated.consume(matching)
        assertEquals("test-code", response.authorizationCode)
        assertEquals(request.codeVerifier, response.request.codeVerifier)
        assertTrue(runCatching { recreated.consume(matching) }.exceptionOrNull() is IllegalStateException)
    }
}
