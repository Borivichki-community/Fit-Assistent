package dev.andre.nutritionist.data.local

import dev.andre.nutritionist.domain.repository.CardMarkKind
import java.io.File
import java.io.IOException

/** Каждая отметка — пустой по смыслу файл: имя задаёт карточку и вид, содержимое — стоит ли она. */
class FileCardMarkOutbox(
    private val directory: File,
) : CardMarkOutbox {

    @Synchronized
    override fun save(mark: PendingCardMark) {
        try {
            directory.mkdirs()
            fileOf(mark).writeText(mark.active.toString())
        } catch (_: IOException) {
            // Отметка не стоит того, чтобы из-за неё прерывать действие пользователя.
        }
    }

    @Synchronized
    override fun list(): List<PendingCardMark> = directory.listFiles().orEmpty().mapNotNull(::read)

    @Synchronized
    override fun remove(mark: PendingCardMark) {
        val file = fileOf(mark)
        if (read(file) == mark) file.delete()
    }

    // Идентификатор карточки проверен CardLink: в нём только буквы, цифры, «-» и «_».
    private fun fileOf(mark: PendingCardMark): File =
        File(directory, "${mark.type.name}.${mark.kind.name}.${mark.cardId}")

    private fun read(file: File): PendingCardMark? {
        val parts = file.name.split('.', limit = 3)
        if (parts.size != 3 || !file.isFile) return null
        val type = MarkedCardType.entries.firstOrNull { it.name == parts[0] } ?: return null
        val kind = CardMarkKind.entries.firstOrNull { it.name == parts[1] } ?: return null
        val active = try {
            file.readText().toBooleanStrictOrNull()
        } catch (_: IOException) {
            null
        }
        return active?.let { PendingCardMark(type, parts[2], kind, it) }
    }
}
