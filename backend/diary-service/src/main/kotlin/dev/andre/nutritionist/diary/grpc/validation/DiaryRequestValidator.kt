package dev.andre.nutritionist.diary.grpc.validation

import com.budgetntr.proto.diary.v1.AddEntryRequest
import com.budgetntr.proto.diary.v1.CostSnapshot
import com.budgetntr.proto.diary.v1.DeleteMealRequest
import com.budgetntr.proto.diary.v1.UpdateEntryRequest
import com.google.protobuf.Timestamp
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class DiaryRequestValidator {
    fun validate(request: AddEntryRequest) {
        validateId(request.entryId)
        if (request.hasSourceId() && request.sourceId.isNotBlank()) {
            validateId(request.sourceId)
        } else if (request.foodItemId.isNotBlank()) {
            validateId(request.foodItemId)
        }
        val name = if (request.nameSnapshot.isNotBlank()) request.nameSnapshot else request.foodName
        val weight = if (request.weightGrams > 0.0) request.weightGrams else request.quantityGrams
        validateEntryFields(
            name = name,
            weight = weight,
            hasNutrition = request.hasNutrition(),
            hasRecordedAt = request.hasRecordedAt(),
            recordedAt = request.recordedAt,
            hasCost = request.hasCost(),
            cost = request.cost,
        )
    }

    fun validate(request: UpdateEntryRequest) {
        validateId(request.entryId)
        if (request.hasSourceId() && request.sourceId.isNotBlank()) {
            validateId(request.sourceId)
        }
        validateEntryFields(
            name = request.nameSnapshot,
            weight = request.weightGrams,
            hasNutrition = request.hasNutrition(),
            hasRecordedAt = request.hasRecordedAt(),
            recordedAt = request.recordedAt,
            hasCost = request.hasCost(),
            cost = request.cost,
        )
    }

    private fun validateEntryFields(
        name: String,
        weight: Double,
        hasNutrition: Boolean,
        hasRecordedAt: Boolean,
        recordedAt: Timestamp,
        hasCost: Boolean,
        cost: CostSnapshot,
    ) {
        require(name.isNotBlank()) { "name_snapshot is required" }
        require(name.length <= 255) { "name_snapshot length must be <= 255" }
        require(weight > 0.0 && weight.isFinite()) { "weight_grams must be positive" }

        require(hasNutrition) { "nutrition is required" }
        require(hasRecordedAt) { "recorded_at is required" }
        require(recordedAt.seconds in -62_135_596_800L..253_402_300_799L) { "Invalid recorded_at" }
        require(recordedAt.nanos in 0..999_999_999) { "Invalid timestamp nanos" }
        if (hasCost) {
            require(cost.hasTotal()) { "cost.total is required" }
            require(cost.total.currencyCode == "RUB") { "Only RUB is supported" }
            if (cost.hasUnitPrice()) {
                require(cost.unitPrice.currencyCode == "RUB") { "Only RUB is supported" }
            }
            require(cost.hasUnitPrice() == cost.hasPriceBasisMilligrams()) { "Incomplete price basis" }
            // Стоимость считает телефон, но отрицательная сумма испортила бы статистику расходов.
            require(cost.total.amountMinor >= 0) { "cost.total must not be negative" }
            if (cost.hasUnitPrice()) {
                require(cost.unitPrice.amountMinor >= 0) { "cost.unit_price must not be negative" }
                require(cost.priceBasisMilligrams > 0) { "price_basis_milligrams must be positive" }
            }
        }
    }

    fun validate(request: DeleteMealRequest) {
        validateId(request.entryId)
    }

    private fun validateId(value: String) {
        require(UUID.fromString(value).toString().equals(value, ignoreCase = true)) { "Invalid UUID" }
    }
}
