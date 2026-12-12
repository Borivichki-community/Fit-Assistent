package dev.andre.nutritionist.recipe.infrastructure.grpc.mapper

import com.budgetntr.proto.recipe.v1.ContentVisibility
import com.budgetntr.proto.recipe.v1.ExerciseKind
import com.budgetntr.proto.recipe.v1.ExerciseProto
import dev.andre.nutritionist.recipe.domain.service.ExerciseCard
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

fun ExerciseCard.toProto(): ExerciseProto =
    ExerciseProto
        .newBuilder()
        .setId(id.toString())
        .setAuthorType(authorType)
        .setAuthorId(authorId.orEmpty())
        .setOriginExerciseId(originExerciseId?.toString().orEmpty())
        .setTitle(title)
        .setDescription(description.orEmpty())
        .setInstructions(instructions.orEmpty())
        .setKind(kind.toExerciseKind())
        .setMuscleGroup(muscleGroup.orEmpty())
        .setMet(met.toDouble())
        .setDefaultSets(defaultSets)
        .setDefaultReps(defaultReps)
        .setDefaultMinutes(defaultMinutes)
        .setVisibility(visibility.toContentVisibility())
        .setLikesCount(likesCount)
        .setCopiesCount(copiesCount)
        .setImageId(imageId?.toString().orEmpty())
        .setVersion(version)
        .build()

/** Карточка из запроса телефона; id обязателен — его создаёт телефон, чтобы повтор не плодил копии. */
fun ExerciseProto.toCard(): ExerciseCard =
    ExerciseCard(
        id = UUID.fromString(id),
        authorType = "USER",
        authorId = null,
        originExerciseId = originExerciseId.takeIf { it.isNotBlank() }?.let(UUID::fromString),
        title = title,
        description = description.takeIf { it.isNotBlank() },
        instructions = instructions.takeIf { it.isNotBlank() },
        kind = kind.toKindName(),
        muscleGroup = muscleGroup.takeIf { it.isNotBlank() },
        met = BigDecimal.valueOf(met).setScale(2, RoundingMode.HALF_UP),
        defaultSets = defaultSets,
        defaultReps = defaultReps,
        defaultMinutes = defaultMinutes,
        visibility = "PRIVATE",
    )

fun ExerciseKind.toKindName(): String =
    when (this) {
        ExerciseKind.EXERCISE_KIND_STRENGTH -> "STRENGTH"
        ExerciseKind.EXERCISE_KIND_CARDIO -> "CARDIO"
        ExerciseKind.EXERCISE_KIND_MOBILITY -> "MOBILITY"
        ExerciseKind.EXERCISE_KIND_UNSPECIFIED,
        ExerciseKind.UNRECOGNIZED,
        -> "STRENGTH"
    }

private fun String.toExerciseKind(): ExerciseKind =
    when (this) {
        "CARDIO" -> ExerciseKind.EXERCISE_KIND_CARDIO
        "MOBILITY" -> ExerciseKind.EXERCISE_KIND_MOBILITY
        else -> ExerciseKind.EXERCISE_KIND_STRENGTH
    }

private fun String.toContentVisibility(): ContentVisibility =
    when (this) {
        "PUBLIC" -> ContentVisibility.CONTENT_VISIBILITY_PUBLIC
        "LINK_ONLY" -> ContentVisibility.CONTENT_VISIBILITY_LINK_ONLY
        else -> ContentVisibility.CONTENT_VISIBILITY_PRIVATE
    }

fun ContentVisibility.toVisibilityName(): String? =
    when (this) {
        ContentVisibility.CONTENT_VISIBILITY_PUBLIC -> "PUBLIC"
        ContentVisibility.CONTENT_VISIBILITY_LINK_ONLY -> "LINK_ONLY"
        ContentVisibility.CONTENT_VISIBILITY_PRIVATE -> "PRIVATE"
        ContentVisibility.CONTENT_VISIBILITY_UNSPECIFIED,
        ContentVisibility.UNRECOGNIZED,
        -> null
    }
