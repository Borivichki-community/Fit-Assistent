package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesResponse
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import dev.andre.nutritionist.data.remote.grpc.SocialGrpcServiceClient
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SocialVisibilityOfflineTest {

    private class Server : SocialGrpcServiceClient {
        var failure: Throwable? = null
        var isOpen = true
        val requests = mutableListOf<UpdatePublicProfileRequest>()

        override suspend fun getPublicProfiles(request: GetPublicProfilesRequest): GetPublicProfilesResponse =
            error("not used")

        override suspend fun updatePublicProfile(request: UpdatePublicProfileRequest): PublicProfileProto {
            failure?.let { throw it }
            requests.add(request)
            isOpen = request.isOpen ?: isOpen
            return PublicProfileProto(userId = "me", isOpen = isOpen, followersCount = 3)
        }

        override suspend fun setFollow(request: SetFollowRequest): PublicProfileProto = error("not used")
    }

    private val server = Server()
    private val settings = FakeAppSettingsRepository()
    private var user = UserId("me")
    private val repository = SocialRepositoryImpl(
        client = server,
        dispatchers = TestCoroutineDispatchers(),
        settings = settings,
        userIdProvider = UserIdProvider { user },
    )

    @Test
    fun `visibility changed without network is shown and sent later`() = runTest {
        repository.updateMyPublicProfile(displayName = "Анна").getOrThrow()
        server.failure = DomainError.NetworkUnavailable("offline")

        val changed = repository.updateMyPublicProfile(isOpen = false).getOrThrow()
        val reopened = repository.updateMyPublicProfile(displayName = "Анна").getOrThrow()

        assertEquals(false to true, changed.isOpen to changed.isPending)
        assertEquals(false to 3L, reopened.isOpen to reopened.followersCount)
        assertTrue(repository.syncPendingVisibility().isFailure)

        server.failure = null

        assertTrue(repository.syncPendingVisibility().isSuccess)
        assertEquals(false, server.isOpen)
        assertEquals(false, settings.settings.value.profileVisibility?.isPending)
    }

    @Test
    fun `refusal is not queued and another user sees nothing saved`() = runTest {
        repository.updateMyPublicProfile(displayName = "Анна").getOrThrow()
        server.failure = DomainError.Forbidden("no")
        assertTrue(repository.updateMyPublicProfile(isOpen = false).isFailure)

        user = UserId("other")
        server.failure = DomainError.NetworkUnavailable("offline")

        assertTrue(repository.updateMyPublicProfile(isOpen = false).isFailure)
        assertTrue(repository.syncPendingVisibility().isSuccess)
        assertEquals(1, server.requests.size)
    }
}
