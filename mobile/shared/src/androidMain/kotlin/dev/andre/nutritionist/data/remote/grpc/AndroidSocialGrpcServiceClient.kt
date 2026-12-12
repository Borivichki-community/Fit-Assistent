package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesResponse
import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListCoachesResponse
import com.budgetntr.proto.profile.v1.ListFollowingRequest
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.SearchPeopleRequest
import com.budgetntr.proto.profile.v1.SetCoachCoverRequest
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.CallOptions
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import io.grpc.stub.ClientCalls
import io.grpc.stub.StreamObserver
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import io.grpc.StatusException
import io.grpc.StatusRuntimeException

/** Android-реализация социальных методов ProfileService с бинарным Protobuf-кодированием. */
class AndroidSocialGrpcServiceClient(
    private val channel: ManagedChannel,
) : SocialGrpcServiceClient {

    override suspend fun getPublicProfiles(request: GetPublicProfilesRequest): GetPublicProfilesResponse =
        call(getPublicProfilesMethod, request)

    /** Ошибка приходит доменной, чтобы отсутствие связи отличалось от отказа сервера. */
    override suspend fun updatePublicProfile(request: UpdatePublicProfileRequest): PublicProfileProto = try {
        call(updatePublicProfileMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    override suspend fun setFollow(request: SetFollowRequest): PublicProfileProto = call(setFollowMethod, request)

    /** Ответ SearchPeopleResponse устроен так же, как список профилей по идентификаторам. */
    override suspend fun searchPeople(request: SearchPeopleRequest): GetPublicProfilesResponse = try {
        call(searchPeopleMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    override suspend fun listFollowing(request: ListFollowingRequest): ListCoachesResponse = try {
        call(listFollowingMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    override suspend fun listCoaches(request: ListCoachesRequest): ListCoachesResponse = try {
        call(listCoachesMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    override suspend fun setCoachCover(request: SetCoachCoverRequest): PublicProfileProto = try {
        call(setCoachCoverMethod, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    private suspend fun <Req, Resp> call(
        method: MethodDescriptor<Req, Resp>,
        request: Req,
    ): Resp = suspendCancellableCoroutine { continuation ->
        val call = channel.newCall(method, CallOptions.DEFAULT.withDeadlineAfter(DEADLINE_SECONDS, TimeUnit.SECONDS))
        continuation.invokeOnCancellation { call.cancel("Coroutine cancelled", it) }
        ClientCalls.asyncUnaryCall(
            call,
            request,
            object : StreamObserver<Resp> {
                override fun onNext(value: Resp) {
                    continuation.resume(value)
                }

                override fun onError(t: Throwable) {
                    continuation.resumeWithException(t)
                }

                override fun onCompleted() = Unit
            },
        )
    }

    internal companion object {
        private const val SERVICE_NAME = "com.budgetntr.profile.v1.ProfileService"
        private const val DEADLINE_SECONDS = 20L

        val getPublicProfilesMethod = unary(
            "GetPublicProfiles",
            marshaller<GetPublicProfilesRequest>(
                write = { value -> value.userIds.forEach { writeString(1, it) } },
                read = { input ->
                    val ids = mutableListOf<String>()
                    input.forEachField { tag ->
                        if (tag == (1 shl 3 or 2)) ids.add(input.readString()) else input.skipField(tag)
                    }
                    GetPublicProfilesRequest(ids)
                },
            ),
            marshaller<GetPublicProfilesResponse>(
                write = { value -> value.profiles.forEach { writeByteArray(1, ProfileMarshaller.bytes(it)) } },
                read = { input ->
                    val profiles = mutableListOf<PublicProfileProto>()
                    input.forEachField { tag ->
                        if (tag == (1 shl 3 or 2)) {
                            profiles.add(ProfileMarshaller.parse(ByteArrayInputStream(input.readByteArray())))
                        } else {
                            input.skipField(tag)
                        }
                    }
                    GetPublicProfilesResponse(profiles)
                },
            ),
        )

        val searchPeopleMethod = unary(
            "SearchPeople",
            marshaller<SearchPeopleRequest>(
                write = { value -> if (value.query.isNotEmpty()) writeString(1, value.query) },
                read = { input ->
                    var query = ""
                    input.forEachField { tag ->
                        if (tag == (1 shl 3 or 2)) query = input.readString() else input.skipField(tag)
                    }
                    SearchPeopleRequest(query)
                },
            ),
            getPublicProfilesMethod.responseMarshaller,
        )

        val listCoachesRequestMarshaller = marshaller<ListCoachesRequest>(
            write = { value ->
                if (value.pageSize != 0) writeInt32(1, value.pageSize)
                if (value.pageToken.isNotEmpty()) writeString(2, value.pageToken)
                if (value.city.isNotEmpty()) writeString(3, value.city)
                if (value.gym.isNotEmpty()) writeString(4, value.gym)
                if (value.plansOnly) writeBool(5, true)
                if (value.homeVisits) writeBool(6, true)
                if (value.privateTrainer) writeBool(7, true)
            },
            read = { input ->
                var request = ListCoachesRequest()
                input.forEachField { tag ->
                    when (tag) {
                        (1 shl 3 or 0) -> request = request.copy(pageSize = input.readInt32())
                        (2 shl 3 or 2) -> request = request.copy(pageToken = input.readString())
                        (3 shl 3 or 2) -> request = request.copy(city = input.readString())
                        (4 shl 3 or 2) -> request = request.copy(gym = input.readString())
                        (5 shl 3 or 0) -> request = request.copy(plansOnly = input.readBool())
                        (6 shl 3 or 0) -> request = request.copy(homeVisits = input.readBool())
                        (7 shl 3 or 0) -> request = request.copy(privateTrainer = input.readBool())
                        else -> input.skipField(tag)
                    }
                }
                request
            },
        )

        val listCoachesResponseMarshaller = marshaller<ListCoachesResponse>(
            write = { value ->
                value.profiles.forEach { writeByteArray(1, ProfileMarshaller.bytes(it)) }
                if (value.nextPageToken.isNotEmpty()) writeString(2, value.nextPageToken)
            },
            read = { input ->
                val profiles = mutableListOf<PublicProfileProto>()
                var token = ""
                input.forEachField { tag ->
                    when (tag) {
                        (1 shl 3 or 2) ->
                            profiles.add(ProfileMarshaller.parse(ByteArrayInputStream(input.readByteArray())))
                        (2 shl 3 or 2) -> token = input.readString()
                        else -> input.skipField(tag)
                    }
                }
                ListCoachesResponse(profiles, token)
            },
        )

        private val listCoachesMethod =
            unary("ListCoaches", listCoachesRequestMarshaller, listCoachesResponseMarshaller)

        private val listFollowingMethod = unary(
            "ListFollowing",
            marshaller<ListFollowingRequest>(
                write = { value ->
                    if (value.pageSize != 0) writeInt32(1, value.pageSize)
                    if (value.pageToken.isNotEmpty()) writeString(2, value.pageToken)
                },
                read = { input ->
                    var request = ListFollowingRequest()
                    input.forEachField { tag ->
                        when (tag) {
                            (1 shl 3 or 0) -> request = request.copy(pageSize = input.readInt32())
                            (2 shl 3 or 2) -> request = request.copy(pageToken = input.readString())
                            else -> input.skipField(tag)
                        }
                    }
                    request
                },
            ),
            listCoachesResponseMarshaller,
        )

        val updatePublicProfileMethod = unary(
            "UpdatePublicProfile",
            marshaller<UpdatePublicProfileRequest>(
                write = { value ->
                    value.displayName?.let { writeString(1, it) }
                    value.isOpen?.let { writeBool(2, it) }
                    value.offersCoaching?.let { writeBool(4, it) }
                    value.coachingAbout?.let { writeString(5, it) }
                    value.coachCity?.let { writeString(6, it) }
                    value.coachGym?.let { writeString(7, it) }
                    value.plansOnly?.let { writeBool(8, it) }
                    value.homeVisits?.let { writeBool(9, it) }
                    value.privateTrainer?.let { writeBool(10, it) }
                    value.coachCover?.let { writeString(11, it) }
                },
                read = { input ->
                    var request = UpdatePublicProfileRequest()
                    input.forEachField { tag ->
                        when (tag) {
                            (1 shl 3 or 2) -> request = request.copy(displayName = input.readString())
                            (2 shl 3 or 0) -> request = request.copy(isOpen = input.readBool())
                            (4 shl 3 or 0) -> request = request.copy(offersCoaching = input.readBool())
                            (5 shl 3 or 2) -> request = request.copy(coachingAbout = input.readString())
                            (6 shl 3 or 2) -> request = request.copy(coachCity = input.readString())
                            (7 shl 3 or 2) -> request = request.copy(coachGym = input.readString())
                            (8 shl 3 or 0) -> request = request.copy(plansOnly = input.readBool())
                            (9 shl 3 or 0) -> request = request.copy(homeVisits = input.readBool())
                            (10 shl 3 or 0) -> request = request.copy(privateTrainer = input.readBool())
                            (11 shl 3 or 2) -> request = request.copy(coachCover = input.readString())
                            else -> input.skipField(tag)
                        }
                    }
                    request
                },
            ),
            ProfileMarshaller,
        )

        val setCoachCoverMethod = unary(
            "SetCoachCover",
            marshaller<SetCoachCoverRequest>(
                write = { value -> if (value.content.isNotEmpty()) writeByteArray(1, value.content) },
                read = { input ->
                    var content = ByteArray(0)
                    input.forEachField { tag ->
                        if (tag == (1 shl 3 or 2)) content = input.readByteArray() else input.skipField(tag)
                    }
                    SetCoachCoverRequest(content)
                },
            ),
            ProfileMarshaller,
        )

        val setFollowMethod = unary(
            "SetFollow",
            marshaller<SetFollowRequest>(
                write = { value ->
                    if (value.authorId.isNotEmpty()) writeString(1, value.authorId)
                    if (value.follow) writeBool(2, true)
                },
                read = { input ->
                    var authorId = ""
                    var follow = false
                    input.forEachField { tag ->
                        when (tag) {
                            (1 shl 3 or 2) -> authorId = input.readString()
                            (2 shl 3 or 0) -> follow = input.readBool()
                            else -> input.skipField(tag)
                        }
                    }
                    SetFollowRequest(authorId, follow)
                },
            ),
            ProfileMarshaller,
        )

        fun <Req, Resp> unary(
            name: String,
            request: MethodDescriptor.Marshaller<Req>,
            response: MethodDescriptor.Marshaller<Resp>,
        ): MethodDescriptor<Req, Resp> = MethodDescriptor.newBuilder<Req, Resp>()
            .setType(MethodDescriptor.MethodType.UNARY)
            .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, name))
            .setRequestMarshaller(request)
            .setResponseMarshaller(response)
            .build()
    }
}

private fun <T> marshaller(
    write: CodedOutputStream.(T) -> Unit,
    read: (CodedInputStream) -> T,
): MethodDescriptor.Marshaller<T> = object : MethodDescriptor.Marshaller<T> {
    override fun stream(value: T): InputStream {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        output.write(value)
        output.flush()
        return ByteArrayInputStream(bytes.toByteArray())
    }

    override fun parse(stream: InputStream): T = read(CodedInputStream.newInstance(stream))
}

private inline fun CodedInputStream.forEachField(block: (Int) -> Unit) {
    while (true) {
        val tag = readTag()
        if (tag == 0) break
        block(tag)
    }
}

internal object ProfileMarshaller : MethodDescriptor.Marshaller<PublicProfileProto> {
    fun bytes(value: PublicProfileProto): ByteArray {
        val buffer = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(buffer)
        if (value.userId.isNotEmpty()) output.writeString(1, value.userId)
        if (value.displayName.isNotEmpty()) output.writeString(2, value.displayName)
        if (value.isOpen) output.writeBool(3, true)
        if (value.followersCount != 0L) output.writeInt64(4, value.followersCount)
        if (value.followedByCaller) output.writeBool(5, true)
        if (value.avatarImageId.isNotEmpty()) output.writeString(6, value.avatarImageId)
        if (value.username.isNotEmpty()) output.writeString(7, value.username)
        if (value.offersCoaching) output.writeBool(8, true)
        if (value.coachingAbout.isNotEmpty()) output.writeString(9, value.coachingAbout)
        if (value.coachCity.isNotEmpty()) output.writeString(10, value.coachCity)
        if (value.coachGym.isNotEmpty()) output.writeString(11, value.coachGym)
        if (value.plansOnly) output.writeBool(12, true)
        if (value.homeVisits) output.writeBool(13, true)
        if (value.privateTrainer) output.writeBool(14, true)
        if (value.coachCover.isNotEmpty()) output.writeString(15, value.coachCover)
        output.flush()
        return buffer.toByteArray()
    }

    override fun stream(value: PublicProfileProto): InputStream = ByteArrayInputStream(bytes(value))

    override fun parse(stream: InputStream): PublicProfileProto {
        val input = CodedInputStream.newInstance(stream)
        var userId = ""
        var displayName = ""
        var isOpen = false
        var followers = 0L
        var followed = false
        var avatarImageId = ""
        var username = ""
        var offersCoaching = false
        var coachingAbout = ""
        var coachCity = ""
        var coachGym = ""
        var plansOnly = false
        var homeVisits = false
        var privateTrainer = false
        var coachCover = ""
        input.forEachField { tag ->
            when (tag) {
                (1 shl 3 or 2) -> userId = input.readString()
                (2 shl 3 or 2) -> displayName = input.readString()
                (3 shl 3 or 0) -> isOpen = input.readBool()
                (4 shl 3 or 0) -> followers = input.readInt64()
                (5 shl 3 or 0) -> followed = input.readBool()
                (6 shl 3 or 2) -> avatarImageId = input.readString()
                (7 shl 3 or 2) -> username = input.readString()
                (8 shl 3 or 0) -> offersCoaching = input.readBool()
                (9 shl 3 or 2) -> coachingAbout = input.readString()
                (10 shl 3 or 2) -> coachCity = input.readString()
                (11 shl 3 or 2) -> coachGym = input.readString()
                (12 shl 3 or 0) -> plansOnly = input.readBool()
                (13 shl 3 or 0) -> homeVisits = input.readBool()
                (14 shl 3 or 0) -> privateTrainer = input.readBool()
                (15 shl 3 or 2) -> coachCover = input.readString()
                else -> input.skipField(tag)
            }
        }
        return PublicProfileProto(
            userId = userId,
            displayName = displayName,
            isOpen = isOpen,
            followersCount = followers,
            followedByCaller = followed,
            avatarImageId = avatarImageId,
            username = username,
            offersCoaching = offersCoaching,
            coachingAbout = coachingAbout,
            coachCity = coachCity,
            coachGym = coachGym,
            plansOnly = plansOnly,
            homeVisits = homeVisits,
            privateTrainer = privateTrainer,
            coachCover = coachCover,
        )
    }
}
