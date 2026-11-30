package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListCoachesResponse
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import com.budgetntr.proto.recipe.v1.SearchMealPlansRequest
import kotlin.test.Test
import kotlin.test.assertEquals

class CoachDirectoryMarshallingTest {

    @Test
    fun coachListAndCardRoundTrip() {
        val request = ListCoachesRequest(pageSize = 5, pageToken = "next")
        val response = ListCoachesResponse(
            listOf(PublicProfileProto("coach", "Анна", isOpen = true, offersCoaching = true, coachingAbout = "О себе")),
            "more",
        )
        val requests = AndroidSocialGrpcServiceClient.listCoachesRequestMarshaller
        val responses = AndroidSocialGrpcServiceClient.listCoachesResponseMarshaller

        assertEquals(request, requests.parse(requests.stream(request)))
        assertEquals(response, responses.parse(responses.stream(response)))
    }

    @Test
    fun cardChangeKeepsAbsentFieldsAbsent() {
        val method = AndroidSocialGrpcServiceClient.updatePublicProfileMethod
        val request = UpdatePublicProfileRequest(offersCoaching = false, coachingAbout = "")

        assertEquals(request, method.parseRequest(method.streamRequest(request)))
    }

    @Test
    fun planSearchCarriesTheAuthor() {
        val request = SearchMealPlansRequest(authorId = "coach")

        val parsed = SearchMealPlansRequestMarshaller.parse(SearchMealPlansRequestMarshaller.stream(request))

        assertEquals(request, parsed)
    }
}
