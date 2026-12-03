package dev.andre.nutritionist.recipe.domain.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DietaryTagsTest {
    @Test
    fun `own hashtags and hidden marks are accepted next to dietary codes`() {
        assertEquals(
            setOf("VEGAN", "#на_работу", "#пп-2", "-LOW_FAT"),
            DietaryTags.parse(listOf(" vegan ", "#На_Работу", "#пп-2", "-low_fat", "")),
        )
    }

    @Test
    fun `unknown codes, unsafe hashtags and too many of them are refused`() {
        listOf(
            listOf("PALEO"),
            listOf("-VEGAN"),
            listOf("#a"),
            listOf("#<script>"),
            listOf("#two words"),
            listOf("#" + "x".repeat(31)),
            List(11) { "#tag$it" },
        ).forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) { DietaryTags.parse(raw) }
        }
    }
}
