package com.budgetntr.proto.profile.v1

enum class GenderProto(val value: Int) {
    GENDER_UNSPECIFIED(0),
    GENDER_MALE(1),
    GENDER_FEMALE(2),
    UNRECOGNIZED(-1);

    companion object {
        fun fromValue(value: Int): GenderProto = entries.firstOrNull { it.value == value } ?: UNRECOGNIZED
    }
}

enum class ActivityLevelProto(val value: Int) {
    ACTIVITY_LEVEL_UNSPECIFIED(0),
    ACTIVITY_LEVEL_SEDENTARY(1),
    ACTIVITY_LEVEL_LIGHT(2),
    ACTIVITY_LEVEL_MODERATE(3),
    ACTIVITY_LEVEL_VERY_ACTIVE(4),
    UNRECOGNIZED(-1);

    companion object {
        fun fromValue(value: Int): ActivityLevelProto = entries.firstOrNull { it.value == value } ?: UNRECOGNIZED
    }
}

enum class GoalTypeProto(val value: Int) {
    GOAL_TYPE_UNSPECIFIED(0),
    GOAL_TYPE_LOSE_WEIGHT(1),
    GOAL_TYPE_MAINTAIN(2),
    GOAL_TYPE_GAIN_WEIGHT(3),
    UNRECOGNIZED(-1);

    companion object {
        fun fromValue(value: Int): GoalTypeProto = entries.firstOrNull { it.value == value } ?: UNRECOGNIZED
    }
}

data class TimestampProto(
    val seconds: Long = 0L,
    val nanos: Int = 0,
)

data class NutritionGoalProto(
    val targetCalories: Int = 0,
    val targetProteinsGrams: Double = 0.0,
    val targetFatsGrams: Double = 0.0,
    val targetCarbsGrams: Double = 0.0,
    val targetWeightKg: Double = 0.0,
)

data class ProfileProto(
    val id: String = "",
    val userId: String = "",
    val heightCm: Int = 0,
    val weightKg: Double = 0.0,
    val gender: GenderProto = GenderProto.GENDER_UNSPECIFIED,
    val activityLevel: ActivityLevelProto = ActivityLevelProto.ACTIVITY_LEVEL_UNSPECIFIED,
    val goalType: GoalTypeProto = GoalTypeProto.GOAL_TYPE_UNSPECIFIED,
    val nutritionGoal: NutritionGoalProto = NutritionGoalProto(),
    val updatedAt: TimestampProto = TimestampProto(),
    val weeklyBudget: Double = 0.0,
    val regionId: String = "",
    val ageYears: Int = 0,
)

data class GetProfileRequest(
    val userId: String = "",
)

data class UpdateProfileRequest(
    val userId: String = "",
    val heightCm: Int = 0,
    val weightKg: Double = 0.0,
    val gender: GenderProto = GenderProto.GENDER_UNSPECIFIED,
    val activityLevel: ActivityLevelProto = ActivityLevelProto.ACTIVITY_LEVEL_UNSPECIFIED,
    val goalType: GoalTypeProto = GoalTypeProto.GOAL_TYPE_UNSPECIFIED,
    val nutritionGoal: NutritionGoalProto = NutritionGoalProto(),
    val weeklyBudget: Double = 0.0,
    val regionId: String = "",
    val ageYears: Int = 0,
)

data class PublicProfileProto(
    val userId: String = "",
    val displayName: String = "",
    val isOpen: Boolean = false,
    val followersCount: Long = 0L,
    val followedByCaller: Boolean = false,
    val avatarImageId: String = "",
    val username: String = "",
    val offersCoaching: Boolean = false,
    val coachingAbout: String = "",
    val coachCity: String = "",
    val coachGym: String = "",
    val plansOnly: Boolean = false,
    val homeVisits: Boolean = false,
    val privateTrainer: Boolean = false,
    /** "" | "gradient:<ключ>" | "image:<uuid>". */
    val coachCover: String = "",
)

data class ListCoachesRequest(
    val pageSize: Int = 0,
    val pageToken: String = "",
    val city: String = "",
    val gym: String = "",
    val plansOnly: Boolean = false,
    val homeVisits: Boolean = false,
    val privateTrainer: Boolean = false,
)

data class ListCoachesResponse(
    val profiles: List<PublicProfileProto> = emptyList(),
    val nextPageToken: String = "",
)

data class ListFollowingRequest(val pageSize: Int = 0, val pageToken: String = "")

data class SearchPeopleRequest(val query: String = "")

data class GetPublicProfilesRequest(val userIds: List<String> = emptyList())

data class GetPublicProfilesResponse(val profiles: List<PublicProfileProto> = emptyList())

data class UpdatePublicProfileRequest(
    val displayName: String? = null,
    val isOpen: Boolean? = null,
    val offersCoaching: Boolean? = null,
    val coachingAbout: String? = null,
    val coachCity: String? = null,
    val coachGym: String? = null,
    val plansOnly: Boolean? = null,
    val homeVisits: Boolean? = null,
    val privateTrainer: Boolean? = null,
    val coachCover: String? = null,
)

/** Своя картинка для шапки карточки тренера: JPEG или PNG до 2 МБ. */
class SetCoachCoverRequest(val content: ByteArray = ByteArray(0))

data class SetFollowRequest(
    val authorId: String = "",
    val follow: Boolean = false,
)

data class ClientErrorReportRequest(
    val reportId: String = "",
    /** CRASH или USER_REPORT. */
    val kind: String = "",
    val message: String = "",
    val stackTrace: String = "",
    val comment: String = "",
    val subject: String = "",
    val appVersion: String = "",
    val androidVersion: String = "",
    val deviceModel: String = "",
    val occurredAtEpochMs: Long = 0L,
)

data class ClientErrorReportResponse(val accepted: Boolean = false)

data class LegalRequest(val version: String = "")

data class LegalStatusResponse(val accepted: Boolean = false)
