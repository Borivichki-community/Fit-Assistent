package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesResponse
import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListCoachesResponse
import com.budgetntr.proto.profile.v1.ListFollowingRequest
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.SearchPeopleRequest
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest

/** Социальные методы ProfileService. */
interface SocialGrpcServiceClient {
    suspend fun getPublicProfiles(request: GetPublicProfilesRequest): GetPublicProfilesResponse

    suspend fun updatePublicProfile(request: UpdatePublicProfileRequest): PublicProfileProto

    suspend fun setFollow(request: SetFollowRequest): PublicProfileProto

    suspend fun searchPeople(request: SearchPeopleRequest): GetPublicProfilesResponse =
        GetPublicProfilesResponse()

    suspend fun listCoaches(request: ListCoachesRequest): ListCoachesResponse = ListCoachesResponse()

    /** Ответ устроен так же, как список тренеров. */
    suspend fun listFollowing(request: ListFollowingRequest): ListCoachesResponse = ListCoachesResponse()
}
