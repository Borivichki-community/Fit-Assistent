package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.ReportPeriod
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsTest {

    private val update = SettingsUpdate()
    private val me = UserId("me")
    private val open = VisibilityState.Loaded(PublicProfile(me, "Андрей", isOpen = true, followersCount = 1))
    private val ready = SettingsState(userId = me, visibility = open, content = SettingsState.Content.Ready)

    @Test
    fun visibilityChangeIsSentOnceAndReportsTheResult() {
        val changing = update.update(ready, SettingsEvent.Ui.ProfileOpenChanged(false))
        assertEquals(SettingsCommand.SetProfileOpen(false), changing.commands.single())

        val busy = requireNotNull(changing.state)
        assertTrue(update.update(busy, SettingsEvent.Ui.ProfileOpenChanged(false)).commands.isEmpty())

        val saved = update.update(
            busy,
            SettingsEvent.Internal.VisibilityLoaded(PublicProfile(me, "Андрей", isOpen = false)),
        )
        assertEquals(
            listOf<SettingsNews>(SettingsNews.ShowMessage("Профиль закрыт для подписок и копирования")),
            saved.news,
        )
    }

    @Test
    fun failedChangeKeepsThePreviousVisibility() {
        val failed = update.update(ready.copy(isBusy = true), SettingsEvent.Internal.VisibilityFailed(wasChange = true))

        assertEquals(open, failed.state?.visibility)
        assertEquals(false, failed.state?.isBusy)
    }

    @Test
    fun languageIsAppliedOnlyWhenItChanges() {
        val changed = update.update(
            ready,
            SettingsEvent.Internal.SettingsChanged(AppSettings(language = AppLanguage.ENGLISH)),
        )

        assertEquals(listOf<SettingsNews>(SettingsNews.ApplyLanguage(AppLanguage.ENGLISH)), changed.news)
        assertTrue(
            update.update(ready, SettingsEvent.Ui.LanguageSelected(AppLanguage.SYSTEM)).commands.isEmpty(),
        )
    }

    @Test
    fun exportAsksForThePeriodAndWarnsWhenThereIsNothingToPrint() {
        val chosen = update.update(
            ready.copy(displayName = "Анна", dialog = SettingsDialog.EXPORT),
            SettingsEvent.Ui.ExportPeriodSelected(ReportPeriod.WEEK),
        )

        assertEquals(SettingsCommand.Export(me, ReportPeriod.WEEK, "Анна"), chosen.commands.single())
        assertEquals(null, chosen.state?.dialog)
        val empty = update.update(requireNotNull(chosen.state), SettingsEvent.Internal.ExportEmpty)
        assertEquals(false, empty.state?.isBusy)
        assertTrue(empty.news.single() is SettingsNews.ShowMessage)
    }

    @Test
    fun statisticsSwitchIsOnByDefaultAndAsksToSaveTheChoice() {
        assertTrue(AppSettings().telemetryEnabled)

        val off = update.update(ready, SettingsEvent.Ui.TelemetryToggled(false))

        assertEquals(SettingsCommand.SetTelemetry(false), off.commands.single())
    }
}
