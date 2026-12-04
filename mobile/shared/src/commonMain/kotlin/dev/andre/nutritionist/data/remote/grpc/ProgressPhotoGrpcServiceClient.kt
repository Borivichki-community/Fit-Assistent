package dev.andre.nutritionist.data.remote.grpc

/** @param pose значение перечисления ProgressPose протокола. */
data class ProgressPhotoProto(val id: String = "", val day: String = "", val pose: Int = 0)

data class ProgressAlbumProto(val photos: List<ProgressPhotoProto> = emptyList(), val sharedWithCoach: Boolean = false)

interface ProgressPhotoGrpcServiceClient {
    suspend fun add(photo: ProgressPhotoProto, content: ByteArray)

    suspend fun list(userId: String): ProgressAlbumProto

    suspend fun delete(id: String)

    suspend fun setSharing(shared: Boolean)
}
