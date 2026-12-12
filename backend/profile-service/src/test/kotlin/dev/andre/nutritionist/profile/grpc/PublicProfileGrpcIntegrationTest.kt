package dev.andre.nutritionist.profile.grpc

import com.budgetntr.proto.profile.v1.GetAvatarRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.ListFollowingRequest
import com.budgetntr.proto.profile.v1.ProfileServiceGrpcKt
import com.budgetntr.proto.profile.v1.SetAvatarRequest
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import com.google.protobuf.ByteString
import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.grpc.interceptor.GrpcExceptionInterceptor
import dev.andre.nutritionist.profile.grpc.security.SecurityGrpcInterceptor
import dev.andre.nutritionist.profile.persistence.repository.AuthorFollowJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.PublicProfileJpaRepository
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerInterceptors
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired

class PublicProfileGrpcIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var profileGrpcService: ProfileGrpcService

    @Autowired
    private lateinit var grpcExceptionInterceptor: GrpcExceptionInterceptor

    @Autowired
    private lateinit var securityGrpcInterceptor: SecurityGrpcInterceptor

    @Autowired
    private lateinit var publicProfiles: PublicProfileJpaRepository

    @Autowired
    private lateinit var follows: AuthorFollowJpaRepository

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var stub: ProfileServiceGrpcKt.ProfileServiceCoroutineStub

    @BeforeEach
    fun setUp() {
        follows.deleteAll()
        publicProfiles.deleteAll()
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(
                    ServerInterceptors.intercept(profileGrpcService, grpcExceptionInterceptor, securityGrpcInterceptor),
                ).build()
                .start()
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
        stub = ProfileServiceGrpcKt.ProfileServiceCoroutineStub(channel)
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    @Test
    fun `follow is idempotent and visible only to the follower`() =
        runBlocking {
            stub.updatePublicProfile(
                UpdatePublicProfileRequest.newBuilder().setDisplayName("  Тренер Анна  ").build(),
                user(AUTHOR),
            )
            val request =
                SetFollowRequest
                    .newBuilder()
                    .setAuthorId(AUTHOR)
                    .setFollow(true)
                    .build()

            stub.setFollow(request, user(FOLLOWER))
            val followed = stub.setFollow(request, user(FOLLOWER))

            assertEquals("Тренер Анна", followed.displayName)
            assertEquals(1, followed.followersCount)
            assertTrue(followed.followedByCaller)

            val seenByAuthor =
                stub
                    .getPublicProfiles(GetPublicProfilesRequest.newBuilder().addUserIds(AUTHOR).build(), user(AUTHOR))
                    .profilesList
                    .single()
            assertEquals(1, seenByAuthor.followersCount)
            assertFalse(seenByAuthor.followedByCaller)

            val removed = stub.setFollow(request.toBuilder().setFollow(false).build(), user(FOLLOWER))
            assertEquals(0, removed.followersCount)
        }

    @Test
    fun `followed authors are listed page by page to their follower only`() =
        runBlocking {
            listOf("author-a", "author-b", "author-c").forEach { author ->
                stub.setFollow(
                    SetFollowRequest
                        .newBuilder()
                        .setAuthorId(author)
                        .setFollow(true)
                        .build(),
                    user(FOLLOWER),
                )
            }
            val page = ListFollowingRequest.newBuilder().setPageSize(2)

            val first = stub.listFollowing(page.build(), user(FOLLOWER))
            val second = stub.listFollowing(page.setPageToken(first.nextPageToken).build(), user(FOLLOWER))

            assertEquals(2, first.profilesCount)
            assertEquals(1, second.profilesCount)
            assertEquals("", second.nextPageToken)
            assertEquals(
                setOf("author-a", "author-b", "author-c"),
                (first.profilesList + second.profilesList).map { it.userId }.toSet(),
            )
            assertTrue(first.profilesList.all { it.followedByCaller })
            assertEquals(0, stub.listFollowing(ListFollowingRequest.getDefaultInstance(), user(AUTHOR)).profilesCount)
        }

    @Test
    fun `closed profile rejects new followers but keeps its name`() =
        runBlocking {
            stub.updatePublicProfile(UpdatePublicProfileRequest.newBuilder().setDisplayName("Анна").build(), user(AUTHOR))
            val closed =
                stub.updatePublicProfile(UpdatePublicProfileRequest.newBuilder().setIsOpen(false).build(), user(AUTHOR))
            assertEquals("Анна", closed.displayName)
            assertFalse(closed.isOpen)

            val failure =
                assertThrows<StatusException> {
                    runBlocking {
                        stub.setFollow(
                            SetFollowRequest
                                .newBuilder()
                                .setAuthorId(AUTHOR)
                                .setFollow(true)
                                .build(),
                            user(FOLLOWER),
                        )
                    }
                }
            assertEquals(Status.Code.FAILED_PRECONDITION, failure.status.code)
        }

    @Test
    fun `unknown user is open and anonymous, self follow and anonymous calls are rejected`() =
        runBlocking {
            val unknown =
                stub
                    .getPublicProfiles(GetPublicProfilesRequest.newBuilder().addUserIds("nobody").build(), user(FOLLOWER))
                    .profilesList
                    .single()
            assertTrue(unknown.isOpen)
            assertEquals("", unknown.displayName)

            val self =
                assertThrows<StatusException> {
                    runBlocking {
                        stub.setFollow(
                            SetFollowRequest
                                .newBuilder()
                                .setAuthorId(FOLLOWER)
                                .setFollow(true)
                                .build(),
                            user(FOLLOWER),
                        )
                    }
                }
            assertEquals(Status.Code.INVALID_ARGUMENT, self.status.code)

            val anonymous =
                assertThrows<StatusException> {
                    runBlocking { stub.getPublicProfiles(GetPublicProfilesRequest.getDefaultInstance()) }
                }
            assertEquals(Status.Code.UNAUTHENTICATED, anonymous.status.code)
        }

    private fun user(id: String): Metadata = Metadata().apply { put(SecurityGrpcInterceptor.X_USER_ID_HEADER, id) }

    private companion object {
        const val AUTHOR = "author-1"
        const val FOLLOWER = "follower-1"
    }

    @Test
    fun `avatar is set by its owner and visible with the public profile`() =
        runBlocking {
            val bytes = java.io.ByteArrayOutputStream()
            javax.imageio.ImageIO.write(
                java.awt.image.BufferedImage(30, 30, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png",
                bytes,
            )
            val upload = SetAvatarRequest.newBuilder().setContent(ByteString.copyFrom(bytes.toByteArray())).build()

            val stored = stub.setAvatar(upload, user(AUTHOR))
            assertTrue(stored.avatarImageId.isNotBlank())
            assertEquals(stored.avatarImageId, stub.setAvatar(upload, user(AUTHOR)).avatarImageId)

            val seen =
                stub
                    .getPublicProfiles(GetPublicProfilesRequest.newBuilder().addUserIds(AUTHOR).build(), user(FOLLOWER))
                    .profilesList
                    .single()
            assertEquals(stored.avatarImageId, seen.avatarImageId)
            val photo =
                stub.getAvatar(
                    GetAvatarRequest.newBuilder().setImageId(seen.avatarImageId).build(),
                    user(FOLLOWER),
                )
            assertEquals("image/jpeg", photo.contentType)

            val removed = stub.setAvatar(SetAvatarRequest.getDefaultInstance(), user(AUTHOR))
            assertEquals("", removed.avatarImageId)
        }

    @Test
    fun `coach cover is a known gradient or own picture and is seen by others`() =
        runBlocking {
            val gradient =
                stub.updatePublicProfile(
                    UpdatePublicProfileRequest.newBuilder().setCoachCover("gradient:sunset").build(),
                    user(AUTHOR),
                )
            assertEquals("gradient:sunset", gradient.coachCover)

            val unknown =
                assertThrows<StatusException> {
                    stub.updatePublicProfile(
                        UpdatePublicProfileRequest.newBuilder().setCoachCover("image:00000000-0000-0000-0000-000000000000").build(),
                        user(AUTHOR),
                    )
                }
            assertEquals(Status.Code.INVALID_ARGUMENT, unknown.status.code)

            val bytes = java.io.ByteArrayOutputStream()
            javax.imageio.ImageIO.write(
                java.awt.image.BufferedImage(60, 20, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png",
                bytes,
            )
            val upload = SetAvatarRequest.newBuilder().setContent(ByteString.copyFrom(bytes.toByteArray())).build()
            val pictured = stub.setCoachCover(upload, user(AUTHOR))
            assertTrue(pictured.coachCover.startsWith("image:"))
            assertEquals(pictured.coachCover, stub.setCoachCover(upload, user(AUTHOR)).coachCover)

            val seen =
                stub
                    .getPublicProfiles(GetPublicProfilesRequest.newBuilder().addUserIds(AUTHOR).build(), user(FOLLOWER))
                    .profilesList
                    .single()
            assertEquals(pictured.coachCover, seen.coachCover)
            val picture =
                stub.getAvatar(
                    GetAvatarRequest.newBuilder().setImageId(seen.coachCover.removePrefix("image:")).build(),
                    user(FOLLOWER),
                )
            assertEquals("image/jpeg", picture.contentType)

            // Своя картинка остаётся выбранной, пока тренер не вернёт градиент; вернуть её можно без новой загрузки.
            stub.updatePublicProfile(UpdatePublicProfileRequest.newBuilder().setCoachCover("").build(), user(AUTHOR))
            val back =
                stub.updatePublicProfile(
                    UpdatePublicProfileRequest.newBuilder().setCoachCover(pictured.coachCover).build(),
                    user(AUTHOR),
                )
            assertEquals(pictured.coachCover, back.coachCover)
        }
}
