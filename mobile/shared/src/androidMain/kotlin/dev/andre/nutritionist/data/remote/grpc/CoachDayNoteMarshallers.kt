package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.CoachDayNoteProto
import com.budgetntr.proto.recipe.v1.ListCoachDayNotesRequest
import com.budgetntr.proto.recipe.v1.ListCoachDayNotesResponse
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.MethodDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

internal object ListCoachDayNotesRequestMarshaller : MethodDescriptor.Marshaller<ListCoachDayNotesRequest> {
    override fun stream(value: ListCoachDayNotesRequest): InputStream = encode {
        if (value.linkId.isNotEmpty()) writeString(1, value.linkId)
        if (value.from.isNotEmpty()) writeString(2, value.from)
        if (value.to.isNotEmpty()) writeString(3, value.to)
    }

    override fun parse(stream: InputStream): ListCoachDayNotesRequest {
        var request = ListCoachDayNotesRequest()
        CodedInputStream.newInstance(stream).fields { input, tag ->
            when (tag) {
                (1 shl 3) or 2 -> request = request.copy(linkId = input.readString())
                (2 shl 3) or 2 -> request = request.copy(from = input.readString())
                (3 shl 3) or 2 -> request = request.copy(to = input.readString())
                else -> input.skipField(tag)
            }
        }
        return request
    }
}

internal object ListCoachDayNotesResponseMarshaller : MethodDescriptor.Marshaller<ListCoachDayNotesResponse> {
    override fun stream(value: ListCoachDayNotesResponse): InputStream = encode {
        value.notes.forEach { note ->
            val bytes = encode {
                if (note.day.isNotEmpty()) writeString(1, note.day)
                if (note.comment.isNotEmpty()) writeString(2, note.comment)
                if (note.approved) writeBool(3, true)
            }.readBytes()
            writeByteArray(1, bytes)
        }
    }

    override fun parse(stream: InputStream): ListCoachDayNotesResponse {
        val notes = mutableListOf<CoachDayNoteProto>()
        CodedInputStream.newInstance(stream).fields { input, tag ->
            if (tag == ((1 shl 3) or 2)) notes.add(note(input.readByteArray())) else input.skipField(tag)
        }
        return ListCoachDayNotesResponse(notes)
    }

    private fun note(bytes: ByteArray): CoachDayNoteProto {
        var note = CoachDayNoteProto()
        CodedInputStream.newInstance(bytes).fields { input, tag ->
            when (tag) {
                (1 shl 3) or 2 -> note = note.copy(day = input.readString())
                (2 shl 3) or 2 -> note = note.copy(comment = input.readString())
                (3 shl 3) or 0 -> note = note.copy(approved = input.readBool())
                else -> input.skipField(tag)
            }
        }
        return note
    }
}

private fun encode(write: CodedOutputStream.() -> Unit): ByteArrayInputStream {
    val bytes = ByteArrayOutputStream()
    val output = CodedOutputStream.newInstance(bytes)
    output.write()
    output.flush()
    return ByteArrayInputStream(bytes.toByteArray())
}

private inline fun CodedInputStream.fields(read: (CodedInputStream, Int) -> Unit) {
    while (true) {
        val tag = readTag()
        if (tag == 0) break
        read(this, tag)
    }
}
