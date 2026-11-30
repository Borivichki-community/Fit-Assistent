package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.domain.model.UserId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class PeopleSearchIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var profiles: PublicProfileService

    private fun person() = UserId(UUID.randomUUID().toString())

    @Test
    fun `people are found by the start of a username or by the whole address`() {
        val marker =
            "u" +
                UUID
                    .randomUUID()
                    .toString()
                    .filter { it.isLetterOrDigit() }
                    .take(8)
        val anna = person()
        val boris = person()
        profiles.update(anna, "Анна", null, username = "${marker.uppercase()}.anna", email = "$marker@Example.ru")
        profiles.update(boris, "Борис", false, username = "${marker}_boris", email = null)

        val byName = profiles.search("@$marker", boris)
        val byAddress = profiles.search("$marker@example.ru", boris)

        assertEquals(listOf(anna), byName.map { it.userId })
        assertEquals("$marker.anna", byName.single().username)
        assertEquals(listOf(anna), byAddress.map { it.userId })
        // Часть адреса человека не находит, а «%» не превращается в подстановку.
        assertEquals(emptyList<UserId>(), profiles.search("$marker@example", anna).map { it.userId })
        assertEquals(emptyList<UserId>(), profiles.search("%%%", anna).map { it.userId })
        assertEquals(listOf(boris), profiles.search(marker, anna).map { it.userId })
    }

    @Test
    fun `the login name follows its owner and an address is never stored as a name`() {
        val name = "n-" + UUID.randomUUID().toString().take(10)
        val first = person()
        val second = person()
        profiles.update(first, "Первый", null, username = name, email = "$name@example.ru")

        // Keycloak отдал имя другой учётной записи.
        val moved = profiles.update(second, "Второй", null, username = name.uppercase())

        assertEquals(name, moved.username)
        assertEquals(null, profiles.find(listOf(first), second).single().username)
        val google = profiles.update(first, null, null, username = "$name@gmail.com", email = "$name@gmail.com")
        assertEquals(null, google.username)
        listOf("ab", "with space", "x".repeat(31)).forEach { wrong ->
            assertEquals(null, profiles.update(first, null, null, username = wrong).username)
        }
        assertThrows(IllegalArgumentException::class.java) { profiles.search("ab", first) }
        assertEquals(listOf(first), profiles.search("$name@gmail.com", second).map { it.userId })
    }
}
