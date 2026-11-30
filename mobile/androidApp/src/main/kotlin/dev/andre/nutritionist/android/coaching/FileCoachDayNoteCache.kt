package dev.andre.nutritionist.android.coaching

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.repository.CoachDayNoteCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Замечания каждой связи лежат отдельным файлом приложения. */
class FileCoachDayNoteCache(
    private val directory: File,
    private val dispatchers: CoroutineDispatchers,
) : CoachDayNoteCache {

    // Две недели одной связи могут записываться одновременно: без очереди одна затрёт другую.
    private val writing = Mutex()

    override suspend fun read(linkId: CoachLinkId): List<CoachDayNote>? = withContext(dispatchers.io) {
        load(fileOf(linkId))
    }

    override suspend fun write(linkId: CoachLinkId, from: LocalDate, to: LocalDate, notes: List<CoachDayNote>) {
        withContext(dispatchers.io) {
            writing.withLock {
                val file = fileOf(linkId)
                val outside = load(file).orEmpty().filter { it.date < from || it.date > to }
                val saved = JSONArray((outside + notes).sortedBy { it.date }.map(::toJson))
                try {
                    directory.mkdirs()
                    file.writeText(saved.toString())
                } catch (_: IOException) {
                    // Без копии замечания просто не покажутся без сети.
                }
            }
        }
    }

    private fun load(file: File): List<CoachDayNote>? {
        if (!file.isFile) return null
        return try {
            val notes = JSONArray(file.readText())
            List(notes.length()) { fromJson(notes.getJSONObject(it)) }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            file.delete()
            null
        } catch (_: IllegalArgumentException) {
            // Непонятная дата: такую копию лучше убрать, чем показать наполовину.
            file.delete()
            null
        }
    }

    private fun fileOf(linkId: CoachLinkId): File =
        File(directory, linkId.raw.encodeToByteArray().joinToString("") { "%02x".format(it) } + ".json")

    private fun toJson(note: CoachDayNote): JSONObject = JSONObject()
        .put("date", note.date.toString())
        .put("comment", note.comment)
        .put("approved", note.approved)

    private fun fromJson(json: JSONObject) = CoachDayNote(
        date = LocalDate.parse(json.getString("date")),
        comment = json.getString("comment"),
        approved = json.getBoolean("approved"),
    )
}
