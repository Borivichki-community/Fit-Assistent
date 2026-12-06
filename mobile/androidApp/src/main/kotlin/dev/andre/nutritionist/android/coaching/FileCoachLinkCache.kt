package dev.andre.nutritionist.android.coaching

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachLinkCache
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Связи каждого пользователя лежат отдельным файлом приложения. */
class FileCoachLinkCache(
    private val directory: File,
    private val dispatchers: CoroutineDispatchers,
) : CoachLinkCache {

    override suspend fun read(userId: UserId): List<CoachStudentLink>? = withContext(dispatchers.io) {
        val file = fileOf(userId)
        if (!file.isFile) return@withContext null
        try {
            val links = JSONArray(file.readText())
            List(links.length()) { read(links.getJSONObject(it)) }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            file.delete()
            null
        } catch (_: IllegalArgumentException) {
            // Незнакомое значение: такую копию лучше убрать, чем показать наполовину.
            file.delete()
            null
        }
    }

    override suspend fun write(userId: UserId, links: List<CoachStudentLink>) {
        withContext(dispatchers.io) {
            try {
                directory.mkdirs()
                fileOf(userId).writeText(JSONArray(links.map(::write)).toString())
            } catch (_: IOException) {
                // Без копии список просто не откроется без сети.
            }
        }
    }

    private fun fileOf(userId: UserId): File =
        File(directory, userId.raw.encodeToByteArray().joinToString("") { "%02x".format(it) } + ".json")

    // JSONObject.put с null убирает ключ, поэтому необязательные поля читаются через text().
    private fun write(link: CoachStudentLink): JSONObject = JSONObject()
        .put("id", link.id.raw)
        .put("coachId", link.coachId.raw)
        .put("studentId", link.studentId.raw)
        .put("status", link.status.name)
        .put("canViewDiary", link.canViewDiary)
        .put("createdAt", link.createdAt?.toString())
        .put("updatedAt", link.updatedAt?.toString())
        .put("feedback", link.feedback)
        .put("initiator", link.initiator.name)
        .put("canViewProgress", link.canViewProgress)

    private fun read(json: JSONObject): CoachStudentLink = CoachStudentLink(
        id = CoachLinkId(json.getString("id")),
        coachId = UserId(json.getString("coachId")),
        studentId = UserId(json.getString("studentId")),
        status = CoachLinkStatus.valueOf(json.getString("status")),
        canViewDiary = json.getBoolean("canViewDiary"),
        createdAt = json.text("createdAt")?.let(Instant::parse),
        updatedAt = json.text("updatedAt")?.let(Instant::parse),
        feedback = json.text("feedback"),
        initiator = CoachLinkInitiator.valueOf(json.getString("initiator")),
        canViewProgress = json.optBoolean("canViewProgress", false),
    )

    private fun JSONObject.text(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
}
