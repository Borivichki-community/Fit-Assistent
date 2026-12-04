package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.AbstractPostgresIntegrationTest
import dev.andre.nutritionist.profile.domain.model.CoachWork
import dev.andre.nutritionist.profile.domain.model.CoachWorkChange
import dev.andre.nutritionist.profile.domain.model.UserId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class CoachDirectoryIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var profiles: PublicProfileService

    private fun person() = UserId(UUID.randomUUID().toString())

    private fun everyCoach(caller: UserId): List<UserId> {
        val found = mutableListOf<UserId>()
        var token = ""
        do {
            val page = profiles.coaches(caller, 2, token)
            found += page.coaches.map { it.userId }
            token = page.nextPageToken
        } while (token.isNotEmpty())
        return found
    }

    @Test
    fun `only open profiles that offer coaching are listed page by page`() {
        val anna = person()
        val twin = person()
        val boris = person()
        val closed = person()
        val client = person()
        profiles.update(anna, "Анна", null, offersCoaching = true, coachingAbout = "  Помогаю с рационом  ")
        profiles.update(twin, "Анна", null, offersCoaching = true)
        profiles.update(boris, "Борис", null, offersCoaching = true)
        profiles.update(closed, "Вера", false, offersCoaching = true)
        profiles.update(client, "Глеб", null)

        val listed = everyCoach(client)

        assertEquals(listed, listed.distinct())
        assertEquals(setOf(anna, twin, boris), listed.filter { it in setOf(anna, twin, boris, closed, client) }.toSet())
        assertEquals(false, anna in everyCoach(anna))
        val card = profiles.find(listOf(anna), client).single()
        assertEquals("Помогаю с рационом", card.coachingAbout)
        assertThrows(IllegalArgumentException::class.java) { profiles.coaches(client, 2, "%%%") }
    }

    @Test
    fun `coaches are found by city gym and the way they work`() {
        val city = "Город-${UUID.randomUUID()}"
        val trainer = person()
        val remote = person()
        val client = person()
        profiles.update(
            trainer,
            "Ева",
            null,
            offersCoaching = true,
            work = CoachWorkChange(city = "  $city  ", gym = "Атлет", homeVisits = true, privateTrainer = true),
        )
        profiles.update(
            remote,
            "Жанна",
            null,
            offersCoaching = true,
            work = CoachWorkChange(city = city, plansOnly = true),
        )

        fun found(filter: CoachWork) = profiles.coaches(client, 50, "", filter).coaches.map { it.userId }

        assertEquals(listOf(trainer, remote), found(CoachWork(city = city.uppercase())))
        assertEquals(listOf(trainer), found(CoachWork(city = city, gym = "атл")))
        assertEquals(listOf(remote), found(CoachWork(city = city, plansOnly = true)))
        assertEquals(listOf(trainer), found(CoachWork(city = city, homeVisits = true, privateTrainer = true)))
        val renamed = profiles.update(trainer, "Ева", null)
        assertEquals(CoachWork(city, "Атлет", homeVisits = true, privateTrainer = true), renamed.work)
    }

    @Test
    fun `a change of the name keeps the coach card and leaving the list keeps the text`() {
        val coach = person()
        profiles.update(coach, "Дина", null, offersCoaching = true, coachingAbout = "О себе")

        val renamed = profiles.update(coach, "Дарья", null)
        val left = profiles.update(coach, null, null, offersCoaching = false)

        assertEquals(true, renamed.offersCoaching)
        assertEquals(false, left.offersCoaching)
        assertEquals("О себе", left.coachingAbout)
        assertEquals(1000, profiles.update(coach, null, null, coachingAbout = "я".repeat(1200)).coachingAbout.length)
    }
}
