package dev.andre.nutritionist.diary.grpc.validation

import com.budgetntr.proto.diary.v1.AddEntryRequest
import com.budgetntr.proto.diary.v1.CostSnapshot
import com.budgetntr.proto.diary.v1.Money
import com.budgetntr.proto.diary.v1.NutritionSummary
import com.google.protobuf.Timestamp
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import java.util.UUID

class DiaryCostValidationTest {
    private val validator = DiaryRequestValidator()

    private fun rub(minor: Long) =
        Money
            .newBuilder()
            .setAmountMinor(minor)
            .setCurrencyCode("RUB")
            .build()

    private fun priced(
        total: Long,
        unit: Long,
        basis: Long,
    ) = CostSnapshot
        .newBuilder()
        .setTotal(rub(total))
        .setUnitPrice(rub(unit))
        .setPriceBasisMilligrams(basis)
        .build()

    private fun request(cost: CostSnapshot) =
        AddEntryRequest
            .newBuilder()
            .setEntryId(UUID.randomUUID().toString())
            .setNameSnapshot("Гречка")
            .setWeightGrams(150.0)
            .setNutrition(NutritionSummary.newBuilder().setCalories(200))
            .setRecordedAt(Timestamp.newBuilder().setSeconds(1_765_000_000))
            .setCost(cost)
            .build()

    @Test
    fun `ordinary cost passes`() {
        assertDoesNotThrow {
            validator.validate(request(priced(total = 1_500, unit = 1_000, basis = 100_000)))
        }
    }

    @Test
    fun `negative total is refused`() {
        assertThrows<IllegalArgumentException> {
            validator.validate(request(CostSnapshot.newBuilder().setTotal(rub(-100)).build()))
        }
    }

    @Test
    fun `negative unit price and zero basis are refused`() {
        assertThrows<IllegalArgumentException> {
            validator.validate(request(priced(total = 100, unit = -1, basis = 1)))
        }
        assertThrows<IllegalArgumentException> {
            validator.validate(request(priced(total = 100, unit = 10, basis = 0)))
        }
    }
}
