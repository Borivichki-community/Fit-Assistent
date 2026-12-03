package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.ClientErrorReportRequest
import com.budgetntr.proto.profile.v1.ClientErrorReportResponse

interface ErrorReportGrpcServiceClient {
    suspend fun reportClientError(request: ClientErrorReportRequest): ClientErrorReportResponse
}
