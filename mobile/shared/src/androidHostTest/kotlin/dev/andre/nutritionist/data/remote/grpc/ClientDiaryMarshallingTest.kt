package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.diary.v1.AddEntryRequest
import com.budgetntr.proto.diary.v1.DeleteMealRequest
import com.budgetntr.proto.diary.v1.UpdateEntryRequest
import com.google.protobuf.CodedInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClientDiaryMarshallingTest {

    @Test
    fun clientFieldUsesItsOwnNumberInEveryRequest() {
        assertEquals(13, clientField(AddEntryRequestMarshaller.stream(AddEntryRequest(targetUserId = "c")).readBytes()))
        assertEquals(10, clientField(UpdateEntryRequestMarshaller.stream(UpdateEntryRequest(targetUserId = "c")).readBytes()))
        assertEquals(2, clientField(DeleteMealRequestMarshaller.stream(DeleteMealRequest("e", "c")).readBytes()))
        assertNull(clientField(UpdateEntryRequestMarshaller.stream(UpdateEntryRequest(entryId = "e")).readBytes()))

        val parsed = UpdateEntryRequestMarshaller.parse(
            UpdateEntryRequestMarshaller.stream(UpdateEntryRequest(entryId = "e", targetUserId = "c")),
        )
        assertEquals("e" to "c", parsed.entryId to parsed.targetUserId)
    }

    /** Номер поля, в котором лежит строка «c». */
    private fun clientField(bytes: ByteArray): Int? {
        val input = CodedInputStream.newInstance(bytes)
        while (true) {
            val tag = input.readTag()
            if (tag == 0) return null
            if (tag and 7 == 2 && input.readByteArray().decodeToString() == "c") return tag ushr 3
            if (tag and 7 != 2) input.skipField(tag)
        }
    }
}
