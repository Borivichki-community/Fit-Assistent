package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest
import com.budgetntr.proto.profile.v1.ClientErrorReportResponse
import dev.andre.nutritionist.data.local.ErrorReportOutbox
import dev.andre.nutritionist.data.remote.grpc.ErrorReportGrpcServiceClient
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.repository.DeviceInfo
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ErrorReportRepositoryTest {

    private class MemoryOutbox : ErrorReportOutbox {
        val reports = linkedMapOf<String, ClientErrorReportRequest>()
        override fun save(report: ClientErrorReportRequest) {
            reports[report.reportId] = report
        }
        override fun list(): List<ClientErrorReportRequest> = reports.values.toList()
        override fun remove(reportId: String) {
            reports.remove(reportId)
        }
    }

    private class Server : ErrorReportGrpcServiceClient {
        var failure: Throwable? = null
        var accepts = true
        val received = mutableListOf<ClientErrorReportRequest>()
        override suspend fun reportClientError(request: ClientErrorReportRequest): ClientErrorReportResponse {
            failure?.let { throw it }
            received.add(request)
            return ClientErrorReportResponse(accepts)
        }
    }

    private val outbox = MemoryOutbox()
    private val server = Server()
    private val repository = ErrorReportRepositoryImpl(
        outbox = outbox,
        client = server,
        device = DeviceInfo("1.0", "14", "Pixel"),
        dispatchers = TestCoroutineDispatchers(),
        now = { 42L },
    )

    @Test
    fun `crash keeps its trace without addresses and tokens`() {
        repository.recordCrash(
            IllegalStateException("user anna@example.com sent Bearer abc.def-ghi"),
        )

        val saved = outbox.list().single()

        assertEquals("CRASH", saved.kind)
        assertContains(saved.stackTrace, "IllegalStateException")
        assertFalse((saved.message + saved.stackTrace).contains("anna@example.com"))
        assertFalse((saved.message + saved.stackTrace).contains("abc.def"))
        assertEquals(Triple("1.0", "Pixel", 42L), Triple(saved.appVersion, saved.deviceModel, saved.occurredAtEpochMs))
    }

    @Test
    fun `reports wait for the network and leave the queue once taken`() = runTest {
        repository.reportProblem("recipe 1: Борщ", " Неверные калории ").getOrThrow()
        val id = outbox.list().single().reportId
        server.failure = DomainError.NetworkUnavailable("offline")
        assertTrue(repository.sendPending().isFailure)

        server.failure = null
        server.accepts = false
        assertTrue(repository.sendPending().isSuccess)
        assertTrue(repository.hasPending())

        server.accepts = true
        assertTrue(repository.sendPending().isSuccess)

        assertFalse(repository.hasPending())
        assertEquals(id to "Неверные калории", server.received.last().reportId to server.received.last().comment)
    }
}
