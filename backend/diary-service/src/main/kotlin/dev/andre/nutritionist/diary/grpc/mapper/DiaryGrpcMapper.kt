package dev.andre.nutritionist.diary.grpc.mapper

import com.budgetntr.proto.diary.v1.AddEntryRequest
import com.budgetntr.proto.diary.v1.DiaryEntryItem
import com.budgetntr.proto.diary.v1.DiaryEntryProto
import com.budgetntr.proto.diary.v1.UpdateEntryRequest
import com.google.protobuf.Timestamp
import dev.andre.nutritionist.diary.domain.model.AddEntryCommand
import dev.andre.nutritionist.diary.domain.model.CostSnapshot
import dev.andre.nutritionist.diary.domain.model.DiaryEntry
import dev.andre.nutritionist.diary.domain.model.DiaryEntryId
import dev.andre.nutritionist.diary.domain.model.EntrySourceType
import dev.andre.nutritionist.diary.domain.model.IdempotencyKey
import dev.andre.nutritionist.diary.domain.model.MealNutritionSummary
import dev.andre.nutritionist.diary.domain.model.MealType
import dev.andre.nutritionist.diary.domain.model.Money
import dev.andre.nutritionist.diary.domain.model.NutritionSummary
import dev.andre.nutritionist.diary.domain.model.SourceId
import dev.andre.nutritionist.diary.domain.model.UpdateEntryCommand
import dev.andre.nutritionist.diary.domain.model.UserId
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.time.Instant
import com.budgetntr.proto.diary.v1.CostSnapshot as CostSnapshotProto
import com.budgetntr.proto.diary.v1.EntrySourceType as EntrySourceTypeProto
import com.budgetntr.proto.diary.v1.MealNutritionSummary as MealNutritionSummaryProto
import com.budgetntr.proto.diary.v1.Money as MoneyProto
import com.budgetntr.proto.diary.v1.NutritionSummary as NutritionSummaryProto

@Component
class DiaryGrpcMapper {
    fun toCommand(
        request: AddEntryRequest,
        userId: UserId,
        key: IdempotencyKey,
    ): AddEntryCommand {
        val sourceType =
            when (request.sourceType) {
                EntrySourceTypeProto.ENTRY_SOURCE_TYPE_RECIPE -> EntrySourceType.RECIPE
                EntrySourceTypeProto.ENTRY_SOURCE_TYPE_CUSTOM -> EntrySourceType.CUSTOM
                else -> EntrySourceType.PRODUCT
            }
        val sourceId =
            when {
                request.hasSourceId() && request.sourceId.isNotBlank() -> SourceId(UUID.fromString(request.sourceId))
                request.foodItemId.isNotBlank() -> SourceId(UUID.fromString(request.foodItemId))
                else -> null
            }
        val nameSnapshot = if (request.nameSnapshot.isNotBlank()) request.nameSnapshot else request.foodName
        val weightGrams = if (request.weightGrams > 0.0) request.weightGrams else request.quantityGrams

        return AddEntryCommand(
            entryId = DiaryEntryId(UUID.fromString(request.entryId)),
            userId = userId,
            idempotencyKey = key,
            sourceType = sourceType,
            sourceId = sourceId,
            nameSnapshot = nameSnapshot,
            weightGrams = weightGrams,
            nutrition =
                NutritionSummary(
                    request.nutrition.calories,
                    request.nutrition.proteins,
                    request.nutrition.fats,
                    request.nutrition.carbs,
                ),
            mealType = MealType.valueOf(request.mealType),
            recordedAt = Instant.fromEpochSeconds(request.recordedAt.seconds, request.recordedAt.nanos),
            cost = extractCostSnapshot(request.takeIf { it.hasCost() }?.cost),
        )
    }

    fun toUpdateCommand(
        request: UpdateEntryRequest,
        userId: UserId,
    ): UpdateEntryCommand =
        UpdateEntryCommand(
            entryId = DiaryEntryId(UUID.fromString(request.entryId)),
            userId = userId,
            sourceType = mapSourceType(request.sourceType),
            sourceId =
                request
                    .takeIf { it.hasSourceId() && it.sourceId.isNotBlank() }
                    ?.let { SourceId(UUID.fromString(it.sourceId)) },
            nameSnapshot = request.nameSnapshot,
            weightGrams = request.weightGrams,
            nutrition =
                NutritionSummary(
                    request.nutrition.calories,
                    request.nutrition.proteins,
                    request.nutrition.fats,
                    request.nutrition.carbs,
                ),
            mealType = MealType.valueOf(request.mealType),
            recordedAt = Instant.fromEpochSeconds(request.recordedAt.seconds, request.recordedAt.nanos),
            cost = extractCostSnapshot(request.takeIf { it.hasCost() }?.cost),
        )

    private fun mapSourceType(sourceType: EntrySourceTypeProto): EntrySourceType =
        when (sourceType) {
            EntrySourceTypeProto.ENTRY_SOURCE_TYPE_RECIPE -> EntrySourceType.RECIPE
            EntrySourceTypeProto.ENTRY_SOURCE_TYPE_CUSTOM -> EntrySourceType.CUSTOM
            else -> EntrySourceType.PRODUCT
        }

    private fun extractCostSnapshot(cost: CostSnapshotProto?): CostSnapshot? =
        cost?.let {
            CostSnapshot(
                total = Money(it.total.amountMinor),
                unitPrice = if (it.hasUnitPrice()) Money(it.unitPrice.amountMinor) else null,
                priceBasisMilligrams = it.takeIf { c -> c.hasPriceBasisMilligrams() }?.priceBasisMilligrams,
            )
        }

    fun toProto(entry: DiaryEntry): DiaryEntryItem {
        val builder =
            DiaryEntryItem
                .newBuilder()
                .setId(entry.id.raw.toString())
                .setSourceType(
                    when (entry.sourceType) {
                        EntrySourceType.PRODUCT -> EntrySourceTypeProto.ENTRY_SOURCE_TYPE_PRODUCT
                        EntrySourceType.RECIPE -> EntrySourceTypeProto.ENTRY_SOURCE_TYPE_RECIPE
                        EntrySourceType.CUSTOM -> EntrySourceTypeProto.ENTRY_SOURCE_TYPE_CUSTOM
                    },
                ).setNameSnapshot(entry.nameSnapshot)
                .setWeightGrams(entry.weightGrams)
                .setNutrition(toProto(entry.nutrition))
                .setRecordedAt(
                    Timestamp
                        .newBuilder()
                        .setSeconds(entry.recordedAt.epochSeconds)
                        .setNanos(entry.recordedAt.nanosecondsOfSecond),
                ).setMealType(entry.mealType.name)

        entry.sourceId?.let { builder.setSourceId(it.raw.toString()) }
        entry.sourceId?.let { builder.setFoodItemId(it.raw.toString()) }
        builder.setFoodName(entry.nameSnapshot)
        builder.setQuantityGrams(entry.weightGrams)

        entry.cost?.let { cost ->
            val snapshot = CostSnapshotProto.newBuilder().setTotal(toProto(cost.total))
            cost.unitPrice?.let { snapshot.setUnitPrice(toProto(it)) }
            cost.priceBasisMilligrams?.let(snapshot::setPriceBasisMilligrams)
            builder.setCost(snapshot)
        }
        return builder.build()
    }

    fun toLegacyProto(entry: DiaryEntry): DiaryEntryProto {
        val builder =
            DiaryEntryProto
                .newBuilder()
                .setId(entry.id.raw.toString())
                .setFoodName(entry.nameSnapshot)
                .setNameSnapshot(entry.nameSnapshot)
                .setQuantityGrams(entry.weightGrams)
                .setWeightGrams(entry.weightGrams)
                .setNutrition(toProto(entry.nutrition))
                .setRecordedAt(
                    Timestamp
                        .newBuilder()
                        .setSeconds(entry.recordedAt.epochSeconds)
                        .setNanos(entry.recordedAt.nanosecondsOfSecond),
                ).setMealType(entry.mealType.name)
        entry.sourceId?.let {
            builder.setFoodItemId(it.raw.toString())
            builder.setSourceId(it.raw.toString())
        }
        entry.cost?.let { cost ->
            val snapshot = CostSnapshotProto.newBuilder().setTotal(toProto(cost.total))
            cost.unitPrice?.let { snapshot.setUnitPrice(toProto(it)) }
            cost.priceBasisMilligrams?.let(snapshot::setPriceBasisMilligrams)
            builder.setCost(snapshot)
        }
        return builder.build()
    }

    fun toProto(nutrition: NutritionSummary): NutritionSummaryProto =
        NutritionSummaryProto
            .newBuilder()
            .setCalories(nutrition.calories)
            .setProteins(nutrition.proteins)
            .setFats(nutrition.fats)
            .setCarbs(nutrition.carbs)
            .build()

    fun toProto(meal: MealNutritionSummary): MealNutritionSummaryProto =
        MealNutritionSummaryProto
            .newBuilder()
            .setMealType(meal.mealType.name)
            .setNutrition(toProto(meal.nutrition))
            .build()

    fun dateBounds(
        startDate: String,
        endDate: String,
        timeZone: String,
    ): Pair<Instant, Instant> {
        val start = LocalDate.parse(startDate)
        val end = LocalDate.parse(endDate)
        require(start.year in 1..9999 && end.year in 1..9999 && start <= end) { "Invalid date range" }
        val zone = ZoneId.of(timeZone)
        val from = start.atStartOfDay(zone).toInstant()
        val until = end.plusDays(1).atStartOfDay(zone).toInstant()
        return Instant.fromEpochSeconds(from.epochSecond, from.nano) to
            Instant.fromEpochSeconds(until.epochSecond, until.nano)
    }

    private fun toProto(money: Money): MoneyProto =
        MoneyProto
            .newBuilder()
            .setAmountMinor(money.amountMinor)
            .setCurrencyCode(money.currency.name)
            .build()
}
