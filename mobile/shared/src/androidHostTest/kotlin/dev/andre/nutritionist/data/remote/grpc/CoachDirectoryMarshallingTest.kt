package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListCoachesResponse
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import com.budgetntr.proto.recipe.v1.CreateMealPlanRequest
import com.budgetntr.proto.recipe.v1.MealPlanTemplateDtoProto
import com.budgetntr.proto.recipe.v1.SearchMealPlansRequest
import kotlin.test.Test
import kotlin.test.assertEquals

class CoachDirectoryMarshallingTest {

    @Test
    fun coachListAndCardRoundTrip() {
        val request = ListCoachesRequest(5, "next", "Казань", "Атлет", plansOnly = true, homeVisits = true, privateTrainer = true)
        val response = ListCoachesResponse(
            listOf(
                PublicProfileProto("coach", "Анна", isOpen = true, offersCoaching = true, coachingAbout = "О себе")
                    .copy(coachCity = "Казань", coachGym = "Атлет", plansOnly = true, homeVisits = true, privateTrainer = true),
            ),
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
        val request = UpdatePublicProfileRequest(offersCoaching = false, coachingAbout = "", coachCity = "", plansOnly = false)

        assertEquals(request, method.parseRequest(method.streamRequest(request)))
    }

    @Test
    fun clientOfAPlanTravelsBothWays() {
        val request = CreateMealPlanRequest(title = "План", durationDays = 1, currency = "RUB", clientId = "anna")
        val plan = MealPlanTemplateDtoProto(id = "plan", authorId = "coach", clientId = "anna")

        val sent = CreateMealPlanRequestMarshaller.parse(CreateMealPlanRequestMarshaller.stream(request))
        val received = RecipeCatalogWireCodec.mealPlanTemplateFromBytes(
            RecipeCatalogWireCodec.mealPlanTemplateToBytes(plan),
        )

        assertEquals("anna", sent.clientId)
        assertEquals("anna", received.clientId)
    }

    @Test
    fun planSearchCarriesTheAuthor() {
        val request = SearchMealPlansRequest(authorId = "coach")

        val parsed = SearchMealPlansRequestMarshaller.parse(SearchMealPlansRequestMarshaller.stream(request))

        assertEquals(request, parsed)
    }
}
