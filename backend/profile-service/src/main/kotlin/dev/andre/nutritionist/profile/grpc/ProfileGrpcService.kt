package dev.andre.nutritionist.profile.grpc

import com.budgetntr.proto.profile.v1.AcceptLegalRequest
import com.budgetntr.proto.profile.v1.GetAvatarRequest
import com.budgetntr.proto.profile.v1.GetAvatarResponse
import com.budgetntr.proto.profile.v1.GetClientTargetsRequest
import com.budgetntr.proto.profile.v1.GetClientTargetsResponse
import com.budgetntr.proto.profile.v1.GetLegalStatusRequest
import com.budgetntr.proto.profile.v1.GetProfileRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesResponse
import com.budgetntr.proto.profile.v1.LegalStatusResponse
import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListCoachesResponse
import com.budgetntr.proto.profile.v1.ListFollowingRequest
import com.budgetntr.proto.profile.v1.ListFollowingResponse
import com.budgetntr.proto.profile.v1.ProfileProto
import com.budgetntr.proto.profile.v1.ProfileServiceGrpcKt
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.ReportClientErrorRequest
import com.budgetntr.proto.profile.v1.ReportClientErrorResponse
import com.budgetntr.proto.profile.v1.SearchPeopleRequest
import com.budgetntr.proto.profile.v1.SearchPeopleResponse
import com.budgetntr.proto.profile.v1.SetAvatarRequest
import com.budgetntr.proto.profile.v1.SetClientTargetsRequest
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdateProfileRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import com.google.protobuf.ByteString
import dev.andre.nutritionist.media.ImageSanitizer
import dev.andre.nutritionist.profile.client.CoachAccessChecker
import dev.andre.nutritionist.profile.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.profile.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.profile.domain.mapper.toCommand
import dev.andre.nutritionist.profile.domain.mapper.toProto
import dev.andre.nutritionist.profile.domain.model.CoachWork
import dev.andre.nutritionist.profile.domain.model.CoachWorkChange
import dev.andre.nutritionist.profile.domain.model.PublicProfile
import dev.andre.nutritionist.profile.domain.model.UserId
import dev.andre.nutritionist.profile.grpc.security.currentAuthContext
import dev.andre.nutritionist.profile.grpc.validation.ProfileRequestValidator
import dev.andre.nutritionist.profile.service.ClientError
import dev.andre.nutritionist.profile.service.ClientErrorService
import dev.andre.nutritionist.profile.service.ClosedProfileException
import dev.andre.nutritionist.profile.service.CoachClientTargetsService
import dev.andre.nutritionist.profile.service.LegalService
import dev.andre.nutritionist.profile.service.ProfileService
import dev.andre.nutritionist.profile.service.PublicProfileService
import io.grpc.Status
import io.grpc.kotlin.GrpcContextElement
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.springframework.grpc.server.service.GrpcService
import java.time.Instant
import java.util.UUID

@GrpcService
class ProfileGrpcService(
    private val profileService: ProfileService,
    private val validator: ProfileRequestValidator,
    private val publicProfileService: PublicProfileService,
    private val coachAccess: CoachAccessChecker,
    private val clientErrors: ClientErrorService,
    private val legal: LegalService,
    private val coachTargets: CoachClientTargetsService,
    private val dispatchers: CoroutineDispatchers = DefaultCoroutineDispatchers(),
) : ProfileServiceGrpcKt.ProfileServiceCoroutineImplBase() {
    private val logger = LoggerFactory.getLogger(ProfileGrpcService::class.java)

    override suspend fun getProfile(request: GetProfileRequest): ProfileProto {
        validator.validate(request)
        checkAccess(request.userId)

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to request.userId))) {
            logger.info("getProfile called: userId={}", request.userId)

            val profile =
                profileService.getProfileByUserId(UserId(request.userId))
                    // Отсутствие профиля у нового пользователя — обычный ответ, а не сбой: статус задаётся явно,
                    // иначе обработчик по умолчанию пишет в лог ERROR со стеком.
                    ?: throw Status.NOT_FOUND.withDescription("Profile not found").asException()

            logger.info("getProfile returning profile: id={}, userId={}", profile.id, profile.userId)
            profile.toProto().withCoachTargets()
        }
    }

    override suspend fun updateProfile(request: UpdateProfileRequest): ProfileProto {
        validator.validate(request)
        checkAccess(request.userId)

        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to request.userId))) {
            // Рост, вес и бюджет — личные данные, в лог они не пишутся.
            logger.info("updateProfile called: userId={}", request.userId)

            val command = request.toCommand()
            val profile = profileService.upsertProfile(command)

            logger.info("updateProfile completed successfully: id={}, userId={}", profile.id, profile.userId)
            profile.toProto().withCoachTargets()
        }
    }

    override suspend fun getPublicProfiles(request: GetPublicProfilesRequest): GetPublicProfilesResponse {
        val caller = requireCaller()
        val ids =
            request.userIdsList
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        if (ids.size > PublicProfileService.MAX_BATCH) {
            throw Status.INVALID_ARGUMENT
                .withDescription("At most ${PublicProfileService.MAX_BATCH} user_ids per request")
                .asException()
        }
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            GetPublicProfilesResponse
                .newBuilder()
                .addAllProfiles(publicProfileService.find(ids.map(::UserId), caller).map { it.toProto() })
                .build()
        }
    }

    override suspend fun updatePublicProfile(request: UpdatePublicProfileRequest): PublicProfileProto {
        val caller = requireCaller()
        val displayName = if (request.hasDisplayName()) request.displayName else null
        val isOpen = if (request.hasIsOpen()) request.isOpen else null
        val offersCoaching = if (request.hasOffersCoaching()) request.offersCoaching else null
        val about = if (request.hasCoachingAbout()) request.coachingAbout else null
        val work =
            CoachWorkChange(
                city = if (request.hasCoachCity()) request.coachCity else null,
                gym = if (request.hasCoachGym()) request.coachGym else null,
                plansOnly = if (request.hasPlansOnly()) request.plansOnly else null,
                homeVisits = if (request.hasHomeVisits()) request.homeVisits else null,
                privateTrainer = if (request.hasPrivateTrainer()) request.privateTrainer else null,
            )
        val cover = if (request.hasCoachCover()) request.coachCover else null
        // Имя и адрес берутся только из проверенного токена: их выдаёт Keycloak.
        val username = currentAuthContext().username
        val email = currentAuthContext().email
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            logger.info("updatePublicProfile called: visibilityChange={}", isOpen)
            try {
                publicProfileService
                    .update(caller, displayName, isOpen, username, email, offersCoaching, about, work, cover)
                    .toProto()
            } catch (invalid: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
            }
        }
    }

    override suspend fun searchPeople(request: SearchPeopleRequest): SearchPeopleResponse {
        val caller = requireCaller()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            // Запрос не пишется в журнал: в нём бывает чужая почта.
            val found =
                try {
                    publicProfileService.search(request.query, caller)
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            SearchPeopleResponse.newBuilder().addAllProfiles(found.map { it.toProto() }).build()
        }
    }

    override suspend fun listFollowing(request: ListFollowingRequest): ListFollowingResponse {
        val caller = requireCaller()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            val page =
                try {
                    publicProfileService.following(caller, request.pageSize, request.pageToken)
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            ListFollowingResponse
                .newBuilder()
                .addAllProfiles(page.coaches.map { it.toProto() })
                .setNextPageToken(page.nextPageToken)
                .build()
        }
    }

    override suspend fun listCoaches(request: ListCoachesRequest): ListCoachesResponse {
        val caller = requireCaller()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            val page =
                try {
                    val filter =
                        CoachWork(
                            city = request.city,
                            gym = request.gym,
                            plansOnly = request.plansOnly,
                            homeVisits = request.homeVisits,
                            privateTrainer = request.privateTrainer,
                        )
                    publicProfileService.coaches(caller, request.pageSize, request.pageToken, filter)
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            ListCoachesResponse
                .newBuilder()
                .addAllProfiles(page.coaches.map { it.toProto() })
                .setNextPageToken(page.nextPageToken)
                .build()
        }
    }

    override suspend fun setFollow(request: SetFollowRequest): PublicProfileProto {
        val caller = requireCaller()
        val author = request.authorId.trim()
        if (author.isEmpty() || author.length > PublicProfileService.MAX_USER_ID_LENGTH || author == caller.raw) {
            throw Status.INVALID_ARGUMENT
                .withDescription("author_id must identify another user")
                .asException()
        }
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            try {
                publicProfileService.setFollow(caller, UserId(author), request.follow).toProto()
            } catch (closed: ClosedProfileException) {
                throw Status.FAILED_PRECONDITION.withDescription(closed.message).asException()
            }
        }
    }

    override suspend fun setAvatar(request: SetAvatarRequest): PublicProfileProto {
        val caller = requireCaller()
        val content = request.content.toByteArray()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            logger.info("setAvatar called: bytes={}", content.size)
            val image =
                content.takeIf { it.isNotEmpty() }?.let {
                    try {
                        ImageSanitizer.sanitize(it)
                    } catch (invalid: IllegalArgumentException) {
                        throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                    }
                }
            publicProfileService.setAvatar(caller, image).toProto()
        }
    }

    override suspend fun setCoachCover(request: SetAvatarRequest): PublicProfileProto {
        val caller = requireCaller()
        val content = request.content.toByteArray()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            logger.info("setCoachCover called: bytes={}", content.size)
            val image =
                try {
                    require(content.isNotEmpty()) { "content must not be empty" }
                    ImageSanitizer.sanitize(content)
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            publicProfileService.setCoachCoverImage(caller, image).toProto()
        }
    }

    override suspend fun acceptLegal(request: AcceptLegalRequest): LegalStatusResponse =
        legalCall { userId ->
            legal.accept(userId, request.version)
            true
        }

    override suspend fun getLegalStatus(request: GetLegalStatusRequest): LegalStatusResponse =
        legalCall { userId -> legal.isAccepted(userId, request.version) }

    private suspend fun legalCall(block: (String) -> Boolean): LegalStatusResponse {
        val caller = requireCaller()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            val accepted =
                try {
                    block(caller.raw)
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            LegalStatusResponse.newBuilder().setAccepted(accepted).build()
        }
    }

    override suspend fun reportClientError(request: ReportClientErrorRequest): ReportClientErrorResponse {
        val caller = requireCaller()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            val accepted =
                clientErrors.accept(
                    ClientError(
                        reportId = request.reportId,
                        kind = request.kind,
                        message = request.message,
                        stackTrace = request.stackTrace,
                        comment = request.comment,
                        subject = request.subject,
                        appVersion = request.appVersion,
                        androidVersion = request.androidVersion,
                        deviceModel = request.deviceModel,
                        occurredAt = Instant.ofEpochMilli(request.occurredAtEpochMs),
                    ),
                    caller.raw,
                )
            ReportClientErrorResponse.newBuilder().setAccepted(accepted).build()
        }
    }

    override suspend fun getAvatar(request: GetAvatarRequest): GetAvatarResponse {
        val caller = requireCaller()
        val imageId =
            runCatching { UUID.fromString(request.imageId) }
                .getOrElse { throw Status.INVALID_ARGUMENT.withDescription("Invalid image_id format").asException() }
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            val content =
                try {
                    publicProfileService.getAvatar(imageId)
                } catch (missing: NoSuchElementException) {
                    throw Status.NOT_FOUND.withDescription(missing.message).asException()
                }
            GetAvatarResponse
                .newBuilder()
                .setContent(ByteString.copyFrom(content))
                .setContentType(ImageSanitizer.CONTENT_TYPE)
                .build()
        }
    }

    override suspend fun getClientTargets(request: GetClientTargetsRequest): GetClientTargetsResponse {
        val caller = requireCaller()
        val clientId = request.clientId.trim()
        if (clientId.isEmpty() || clientId.length > PublicProfileService.MAX_USER_ID_LENGTH) {
            throw Status.INVALID_ARGUMENT.withDescription("client_id must identify a user").asException()
        }
        val auth = currentAuthContext()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            if (caller.raw != clientId && !auth.isAdmin && !coachAccess.canViewClientData(auth, clientId)) {
                throw Status.PERMISSION_DENIED
                    .withDescription("The client has not given you access")
                    .asException()
            }
            clientTargets(clientId)
        }
    }

    override suspend fun setClientTargets(request: SetClientTargetsRequest): GetClientTargetsResponse {
        val caller = requireCaller()
        val clientId = request.clientId.trim()
        if (clientId.isEmpty() || clientId.length > PublicProfileService.MAX_USER_ID_LENGTH) {
            throw Status.INVALID_ARGUMENT.withDescription("client_id must identify a user").asException()
        }
        val auth = currentAuthContext()
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mapOf("userId" to caller.raw))) {
            // Назначать нормы может только тренер с действующей связью и разрешением клиента, не сам клиент.
            if (caller.raw == clientId || !(auth.isAdmin || coachAccess.canViewClientData(auth, clientId))) {
                throw Status.PERMISSION_DENIED
                    .withDescription("The client has not given you access")
                    .asException()
            }
            if (profileService.getProfileByUserId(UserId(clientId)) == null) {
                throw Status.NOT_FOUND.withDescription("Profile not found").asException()
            }
            if (request.reset) {
                coachTargets.reset(clientId)
            } else {
                try {
                    coachTargets.assign(
                        clientId = clientId,
                        coachId = caller.raw,
                        calories = request.targetCalories,
                        proteinsGrams = request.targetProteinsGrams,
                        fatsGrams = request.targetFatsGrams,
                        carbsGrams = request.targetCarbsGrams,
                    )
                } catch (invalid: IllegalArgumentException) {
                    throw Status.INVALID_ARGUMENT.withDescription(invalid.message).asException()
                }
            }
            logger.info("setClientTargets: coach={}, reset={}", caller.raw, request.reset)
            clientTargets(clientId)
        }
    }

    private fun clientTargets(clientId: String): GetClientTargetsResponse {
        val profile =
            profileService.getProfileByUserId(UserId(clientId))?.toProto()?.withCoachTargets()
                ?: throw Status.NOT_FOUND.withDescription("Profile not found").asException()
        // Только то, что нужно для сравнения плана с фактом: без роста, веса и пола.
        return GetClientTargetsResponse
            .newBuilder()
            .setClientId(clientId)
            .setGoalType(profile.goalType)
            .setTargetCalories(profile.nutritionGoal.targetCalories)
            .setTargetProteinsGrams(profile.nutritionGoal.targetProteinsGrams)
            .setTargetFatsGrams(profile.nutritionGoal.targetFatsGrams)
            .setTargetCarbsGrams(profile.nutritionGoal.targetCarbsGrams)
            .setWeeklyBudget(profile.weeklyBudget)
            .build()
    }

    /** Назначенные тренером нормы заменяют расчётные в ответе; вес цели и остальное остаются прежними. */
    private fun ProfileProto.withCoachTargets(): ProfileProto {
        val assigned = coachTargets.find(userId) ?: return this
        return toBuilder()
            .setNutritionGoal(
                nutritionGoal
                    .toBuilder()
                    .setTargetCalories(assigned.targetCalories)
                    .setTargetProteinsGrams(assigned.targetProteinsGrams.toDouble())
                    .setTargetFatsGrams(assigned.targetFatsGrams.toDouble())
                    .setTargetCarbsGrams(assigned.targetCarbsGrams.toDouble()),
            ).build()
    }

    private fun requireCaller(): UserId {
        val auth = currentAuthContext()
        val userId = auth.userId
        if (!auth.isAuthenticated || userId.isNullOrBlank()) {
            throw Status.UNAUTHENTICATED
                .withDescription("Missing or invalid authentication credentials")
                .asException()
        }
        return UserId(userId)
    }

    private fun PublicProfile.toProto(): PublicProfileProto =
        PublicProfileProto
            .newBuilder()
            .setUserId(userId.raw)
            .setDisplayName(displayName)
            .setIsOpen(isOpen)
            .setFollowersCount(followersCount)
            .setFollowedByCaller(followedByCaller)
            .setAvatarImageId(avatarImageId?.toString().orEmpty())
            .setUsername(username.orEmpty())
            .setOffersCoaching(offersCoaching)
            .setCoachingAbout(coachingAbout)
            .setCoachCity(work.city)
            .setCoachGym(work.gym)
            .setPlansOnly(work.plansOnly)
            .setHomeVisits(work.homeVisits)
            .setPrivateTrainer(work.privateTrainer)
            .setCoachCover(coachCover)
            .build()

    /**
     * Проверка прав доступа к профилю (T-021).
     *
     * Правило:
     * 1. Неаутентифицированный пользователь получает [Status.UNAUTHENTICATED].
     * 2. Администратор ([AuthContext.isAdmin]) имеет доступ к любому профилю.
     * 3. Обычный пользователь имеет доступ строго к своему профилю ([targetUserId] == [auth.userId]).
     *    Попытка доступа к чужому профилю немедленно отклоняется с [Status.PERMISSION_DENIED].
     */
    private fun checkAccess(targetUserId: String) {
        val auth = currentAuthContext()
        if (!auth.isAuthenticated || auth.userId.isNullOrBlank()) {
            throw Status.UNAUTHENTICATED
                .withDescription("Missing or invalid authentication credentials")
                .asException()
        }
        if (auth.isAdmin) {
            return
        }
        if (auth.userId != targetUserId) {
            throw Status.PERMISSION_DENIED
                .withDescription("Access denied: you can only access your own profile")
                .asException()
        }
    }
}
