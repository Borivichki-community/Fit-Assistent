package dev.andre.nutritionist.android.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalTelemetryTest {
    private class RecordingClient : TelemetryClient {
        val events = mutableListOf<Pair<String, Map<String, String>>>()
        val breadcrumbs = mutableListOf<String>()
        val keys = mutableMapOf<String, String>()
        val nonFatals = mutableListOf<Pair<String, String>>()
        var enabled: Boolean? = null

        override fun logEvent(name: String, params: Map<String, String>) {
            events += name to params
        }

        override fun breadcrumb(text: String) {
            breadcrumbs += text
        }

        override fun setKey(key: String, value: String) {
            keys[key] = value
        }

        override fun recordNonFatal(kind: String, message: String) {
            nonFatals += kind to message
        }

        override fun setCollectionEnabled(enabled: Boolean) {
            this.enabled = enabled
        }
    }

    private val client = RecordingClient()
    private val telemetry = JournalTelemetry(client)

    @Test
    fun anActionSendsOnlyTheScreenAndTheActionNotItsContent() {
        telemetry.accept("ui", "CatalogUpdate SearchQueryChanged(query=борщ мамин)")
        telemetry.accept("ui", "DiaryUpdate DeleteRecord(id=MealRecordId(raw=42), title=Творог)")

        // Ввод текста не считается: набранная строка не событие.
        assertEquals(listOf(JournalTelemetry.EVENT_ACTION), client.events.map { it.first })
        assertEquals(
            mapOf("store" to "DiaryUpdate", "action" to "DeleteRecord"),
            client.events.single().second,
        )
        assertTrue(client.breadcrumbs.none { it.contains("борщ") || it.contains("Творог") })
        assertEquals("DiaryUpdate", client.keys[JournalTelemetry.KEY_SCREEN])
        assertEquals("DiaryUpdate.DeleteRecord", client.keys[JournalTelemetry.KEY_ACTION])
    }

    @Test
    fun onlyFailedOrSlowServerCallsAreCounted() {
        telemetry.accept("grpc", "nutritionist.catalog.v1.CatalogService/GetProduct OK 120 ms trace=abc")
        telemetry.accept("grpc", "nutritionist.catalog.v1.CatalogService/SearchProducts CANCELLED 900 ms trace=abc")
        telemetry.accept("grpc", "com.budgetntr.diary.v1.DiaryService/AddEntry UNAVAILABLE 800 ms trace=abc")
        telemetry.accept("grpc", "com.budgetntr.profile.v1.ProfileService/GetProfile OK 7200 ms trace=abc")
        telemetry.accept("grpc", "com.budgetntr.recipe.v1.RecipeAiService/ListCoachLinks CANCELLED 17000 ms trace=abc")

        assertEquals(
            listOf(
                JournalTelemetry.EVENT_CALL_FAILED to mapOf("method" to "AddEntry", "status" to "UNAVAILABLE", "duration" to "lt_1s"),
                JournalTelemetry.EVENT_CALL_SLOW to mapOf("method" to "GetProfile", "status" to "OK", "duration" to "5_15s"),
                JournalTelemetry.EVENT_CALL_SLOW to mapOf("method" to "ListCoachLinks", "status" to "CANCELLED", "duration" to "gt_15s"),
            ),
            client.events,
        )
        assertEquals("ListCoachLinks CANCELLED", client.keys[JournalTelemetry.KEY_CALL])
    }

    @Test
    fun successfulEventsAreSkippedButFailuresKeepTheirReason() {
        telemetry.accept("event", "DiaryUpdate RecordsLoaded")
        telemetry.accept("event", "CatalogUpdate OnlineLoadFailed(error=NetworkUnavailable(details=UNAVAILABLE))")

        assertEquals(
            listOf(
                JournalTelemetry.EVENT_FAILURE to mapOf(
                    "store" to "CatalogUpdate",
                    "action" to "OnlineLoadFailed",
                    "cause" to "NetworkUnavailable",
                ),
            ),
            client.events,
        )
    }

    @Test
    fun anErrorBecomesANonFatalReportWithItsExceptionType() {
        telemetry.accept("error", "ProfileUpdate cannot handle LoadProfile: java.lang.IllegalStateException: no user")

        assertEquals("IllegalStateException", client.nonFatals.single().first)
        assertTrue(client.nonFatals.single().second.startsWith("ProfileUpdate cannot handle"))
        assertEquals(JournalTelemetry.EVENT_ERROR, client.events.single().first)
    }

    @Test
    fun backgroundWorkIsCountedByNameAndResult() {
        telemetry.accept("work", "SyncDiaryWorker retry attempt=2")

        assertEquals(
            JournalTelemetry.EVENT_WORK to mapOf("name" to "SyncDiaryWorker", "result" to "retry"),
            client.events.single(),
        )
    }

    @Test
    fun nothingIsSentAfterTheUserOptsOutAndItResumesOnOptIn() {
        telemetry.setEnabled(false)
        telemetry.accept("ui", "DiaryUpdate DateSelected(dateEpochMs=1)")
        telemetry.accept("error", "X cannot handle Y: java.lang.IllegalStateException: z")

        assertEquals(false, client.enabled)
        assertTrue(client.events.isEmpty())
        assertTrue(client.breadcrumbs.isEmpty())
        assertTrue(client.nonFatals.isEmpty())

        telemetry.setEnabled(true)
        telemetry.accept("ui", "DiaryUpdate DateSelected(dateEpochMs=1)")
        assertEquals(true, client.enabled)
        assertFalse(client.events.isEmpty())
    }
}
