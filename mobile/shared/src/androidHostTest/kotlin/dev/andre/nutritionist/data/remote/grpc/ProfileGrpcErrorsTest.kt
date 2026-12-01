package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.GetProfileRequest
import dev.andre.nutritionist.domain.error.DomainError
import io.grpc.CallOptions
import io.grpc.ClientCall
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.MethodDescriptor
import io.grpc.Status
import kotlinx.coroutines.test.runTest
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertIs

class ProfileGrpcErrorsTest {

    private suspend fun failureOf(status: Status): Throwable? {
        val client = AndroidProfileGrpcServiceClient(ClosingChannel(status))
        return runCatching { client.getProfile(GetProfileRequest(userId = "new-user")) }.exceptionOrNull()
    }

    @Test
    fun missingProfileIsNotFound() = runTest {
        assertIs<DomainError.NotFound>(failureOf(Status.NOT_FOUND.withDescription("Profile not found")))
    }

    @Test
    fun silentServerIsNoNetwork() = runTest {
        assertIs<DomainError.NetworkUnavailable>(failureOf(Status.DEADLINE_EXCEEDED))
        assertIs<DomainError.NetworkUnavailable>(failureOf(Status.UNAVAILABLE))
    }
}

/** Канал, каждый вызов которого сразу завершается статусом [status]. */
private class ClosingChannel(private val status: Status) : ManagedChannel() {
    override fun <Req, Resp> newCall(method: MethodDescriptor<Req, Resp>, options: CallOptions): ClientCall<Req, Resp> =
        object : ClientCall<Req, Resp>() {
            override fun start(responseListener: Listener<Resp>, headers: Metadata) =
                responseListener.onClose(status, Metadata())

            override fun request(numMessages: Int) = Unit
            override fun cancel(message: String?, cause: Throwable?) = Unit
            override fun halfClose() = Unit
            override fun sendMessage(message: Req) = Unit
        }

    override fun authority(): String = "test"
    override fun shutdown(): ManagedChannel = this
    override fun shutdownNow(): ManagedChannel = this
    override fun isShutdown(): Boolean = false
    override fun isTerminated(): Boolean = false
    override fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = true
}
