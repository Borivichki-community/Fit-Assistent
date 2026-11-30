package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ListProgressResponse
import com.budgetntr.proto.recipe.v1.ProgressEntryProto
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest
import kotlin.test.Test
import kotlin.test.assertEquals

class ProgressMarshallingTest {

    private val full = ProgressEntryProto("2026-11-30", 79.5, 90.0, 100.5, 98.0, "После пробежки")
    private val partial = ProgressEntryProto("2026-11-29", waistCm = 91.0)

    @Test
    fun entriesKeepAbsentNumbersAbsent() {
        val marshaller = AndroidProgressGrpcServiceClient.listResponseMarshaller
        val response = ListProgressResponse(listOf(full, partial))

        assertEquals(response, marshaller.parse(marshaller.stream(response)))
    }

    @Test
    fun requestsRoundTrip() {
        val save = AndroidProgressGrpcServiceClient.saveRequestMarshaller
        val list = AndroidProgressGrpcServiceClient.listRequestMarshaller
        val saving = SaveProgressEntryRequest(partial)
        val listing = ListProgressRequest("student", "2025-11-30", "2026-12-01")

        assertEquals(saving, save.parse(save.stream(saving)))
        assertEquals(listing, list.parse(list.stream(listing)))
    }
}
