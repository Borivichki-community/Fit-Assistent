package dev.andre.nutritionist.data.remote.grpc

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressPhotoMarshallingTest {

    @Test
    fun addRequestKeepsFieldNumbersOfTheContract() {
        val content = byteArrayOf(1, 2, 3)
        val input = CodedInputStream.newInstance(
            ProgressPhotoWire.addRequest(ProgressPhotoProto("id", "2026-12-04", 2), content),
        )

        assertEquals(1 shl 3 or 2, input.readTag())
        assertEquals("id", input.readString())
        assertEquals(2 shl 3 or 2, input.readTag())
        assertEquals("2026-12-04", input.readString())
        assertEquals(3 shl 3, input.readTag())
        assertEquals(2, input.readEnum())
        assertEquals(4 shl 3 or 2, input.readTag())
        assertArrayEquals(content, input.readByteArray())
        assertEquals(0, input.readTag())
    }

    @Test
    fun albumIsReadWithTheCoachSwitch() {
        val photo = message { output ->
            output.writeString(1, "p")
            output.writeString(2, "2026-12-01")
            output.writeEnum(3, 3)
        }
        val album = ProgressPhotoWire.album(
            message { output ->
                output.writeByteArray(1, photo)
                output.writeBool(2, true)
            },
        )

        assertEquals(ProgressAlbumProto(listOf(ProgressPhotoProto("p", "2026-12-01", 3)), true), album)
        assertEquals(ProgressAlbumProto(), ProgressPhotoWire.album(ByteArray(0)))
    }

    private fun message(write: (CodedOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        write(output)
        output.flush()
        return bytes.toByteArray()
    }
}
