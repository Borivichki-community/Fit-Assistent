package dev.andre.nutritionist.recipe

import com.budgetntr.proto.recipe.v1.CardMarkKind
import com.budgetntr.proto.recipe.v1.ContentVisibility
import com.budgetntr.proto.recipe.v1.DeleteExerciseRequest
import com.budgetntr.proto.recipe.v1.ExerciseKind
import com.budgetntr.proto.recipe.v1.ExerciseProto
import com.budgetntr.proto.recipe.v1.GetExerciseRequest
import com.budgetntr.proto.recipe.v1.PublishExerciseRequest
import com.budgetntr.proto.recipe.v1.RecipeAiServiceGrpcKt
import com.budgetntr.proto.recipe.v1.RecipeSourceFilter
import com.budgetntr.proto.recipe.v1.SaveExerciseRequest
import com.budgetntr.proto.recipe.v1.SearchExercisesRequest
import com.budgetntr.proto.recipe.v1.SetExerciseMarkRequest
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeGrpcService
import dev.andre.nutritionist.recipe.infrastructure.grpc.RecipeIdentityInterceptor
import dev.andre.nutritionist.recipe.infrastructure.grpc.client.CatalogClient
import io.grpc.ManagedChannel
import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerInterceptors
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

/** Карточки упражнений ведут себя как рецепты: свои и чужие, публикация, отметки, копии и удаление. */
class ExerciseCardGrpcIntegrationTest : AbstractPostgresIntegrationTest() {
    @Autowired
    private lateinit var recipeGrpcService: RecipeGrpcService

    @Autowired
    private lateinit var recipeIdentityInterceptor: RecipeIdentityInterceptor

    private lateinit var server: Server
    private lateinit var channel: ManagedChannel

    @BeforeEach
    fun setUp() {
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(ServerInterceptors.intercept(recipeGrpcService, recipeIdentityInterceptor))
                .build()
                .start()
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
    }

    @AfterEach
    fun tearDown() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    private fun stubFor(userId: String): RecipeAiServiceGrpcKt.RecipeAiServiceCoroutineStub {
        val headers =
            Metadata().apply {
                put(CatalogClient.userHeader, userId)
                put(CatalogClient.devBypassHeader, "true")
                put(Metadata.Key.of("x-user-roles", Metadata.ASCII_STRING_MARSHALLER), "ROLE_USER")
            }
        return RecipeAiServiceGrpcKt
            .RecipeAiServiceCoroutineStub(channel)
            .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
    }

    private fun card(
        title: String,
        id: String = UUID.randomUUID().toString(),
        origin: String = "",
    ) = ExerciseProto
        .newBuilder()
        .setId(id)
        .setTitle(title)
        .setKind(ExerciseKind.EXERCISE_KIND_STRENGTH)
        .setMuscleGroup("Ноги")
        .setMet(5.0)
        .setDefaultSets(4)
        .setDefaultReps(10)
        .setOriginExerciseId(origin)
        .build()

    @Test
    fun `system exercises are in the catalog for everyone`() =
        runTest {
            val found =
                stubFor("usr_ex_reader").searchExercises(
                    SearchExercisesRequest.newBuilder().setSource(RecipeSourceFilter.RECIPE_SOURCE_FILTER_SYSTEM).setPageSize(50).build(),
                )
            assertTrue(found.exercisesCount >= 12)
            assertTrue(found.exercisesList.any { it.title == "Приседания со штангой" && it.defaultSets == 4 })
        }

    @Test
    fun `an own card is private until published, then others like and copy it`() =
        runTest {
            val author = stubFor("usr_ex_author")
            val reader = stubFor("usr_ex_other")
            val title = "Гоблет-присед ${UUID.randomUUID()}"
            val saved = author.saveExercise(SaveExerciseRequest.newBuilder().setExercise(card(title)).build()).exercise
            assertEquals(ContentVisibility.CONTENT_VISIBILITY_PRIVATE, saved.visibility)

            val hidden = assertThrows<StatusException> { reader.getExercise(GetExerciseRequest.newBuilder().setExerciseId(saved.id).build()) }
            assertEquals(Status.Code.PERMISSION_DENIED, hidden.status.code)
            val search = SearchExercisesRequest.newBuilder().setQuery(title).build()
            assertEquals(0, reader.searchExercises(search).exercisesCount)

            author.publishExercise(
                PublishExerciseRequest.newBuilder().setExerciseId(saved.id).setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC).build(),
            )
            assertEquals(1, reader.searchExercises(search).exercisesCount)

            val liked =
                reader.setExerciseMark(
                    SetExerciseMarkRequest.newBuilder().setExerciseId(saved.id).setKind(CardMarkKind.CARD_MARK_KIND_LIKE).setActive(true).build(),
                )
            assertEquals(1, liked.likesCount)

            reader.saveExercise(SaveExerciseRequest.newBuilder().setExercise(card("$title копия", origin = saved.id)).build())
            val original = author.getExercise(GetExerciseRequest.newBuilder().setExerciseId(saved.id).build()).exercise
            assertEquals(1, original.copiesCount)
        }

    @Test
    fun `only the author changes or deletes a card and a change takes it off the catalog`() =
        runTest {
            val author = stubFor("usr_ex_owner")
            val stranger = stubFor("usr_ex_stranger")
            val id = UUID.randomUUID().toString()
            author.saveExercise(SaveExerciseRequest.newBuilder().setExercise(card("Тяга гантели", id)).build())
            author.publishExercise(
                PublishExerciseRequest.newBuilder().setExerciseId(id).setVisibility(ContentVisibility.CONTENT_VISIBILITY_PUBLIC).build(),
            )

            val foreign = assertThrows<StatusException> {
                stranger.saveExercise(SaveExerciseRequest.newBuilder().setExercise(card("Чужая правка", id)).build())
            }
            assertEquals(Status.Code.PERMISSION_DENIED, foreign.status.code)

            val changed = author.saveExercise(SaveExerciseRequest.newBuilder().setExercise(card("Тяга гантели в наклоне", id)).build()).exercise
            assertEquals("Тяга гантели в наклоне", changed.title)
            assertEquals(ContentVisibility.CONTENT_VISIBILITY_PRIVATE, changed.visibility)

            assertTrue(author.deleteExercise(DeleteExerciseRequest.newBuilder().setExerciseId(id).build()).success)
            val gone = assertThrows<StatusException> { author.getExercise(GetExerciseRequest.newBuilder().setExerciseId(id).build()) }
            assertEquals(Status.Code.NOT_FOUND, gone.status.code)
            assertFalse(
                author
                    .searchExercises(SearchExercisesRequest.newBuilder().setSource(RecipeSourceFilter.RECIPE_SOURCE_FILTER_MINE).build())
                    .exercisesList
                    .any { it.id == id },
            )
        }
}
