package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.FavoriteProductDao
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.local.dao.SavedRecipeDao
import dev.andre.nutritionist.data.remote.grpc.PhotoGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class PhotoRepositoryImpl(
    private val client: PhotoGrpcServiceClient,
    private val cache: PhotoCache,
    private val favoriteProductDao: FavoriteProductDao,
    private val localRecipeDao: LocalRecipeDao,
    private val savedRecipeDao: SavedRecipeDao,
    private val dispatchers: CoroutineDispatchers,
) : PhotoRepository {

    override suspend fun load(ref: PhotoRef): Result<ByteArray> = guarded {
        cache.read(ref.id) ?: client.download(ref).also { content ->
            require(content.isNotEmpty()) { "Photo ${ref.id.raw} is empty" }
            cache.write(ref.id, content)
        }
    }

    override suspend fun upload(target: PhotoTarget, content: ByteArray): Result<ImageId?> = guarded {
        val imageId = client.upload(target, content).takeIf { it.isNotBlank() }?.let(::ImageId)
        rememberLocally(target, imageId)
        imageId
    }

    /** Обновляет локальные копии карточки, чтобы «Избранное» сразу показывало новое фото. */
    private suspend fun rememberLocally(target: PhotoTarget, imageId: ImageId?) {
        when (target) {
            is PhotoTarget.OfProduct -> favoriteProductDao.getById(target.id.raw)?.let {
                favoriteProductDao.upsert(it.copy(imageId = imageId?.raw))
            }

            is PhotoTarget.OfRecipe -> {
                localRecipeDao.getRecipeWithIngredients(target.id.raw)?.let {
                    localRecipeDao.upsertRecipeWithIngredients(
                        recipe = it.recipe.copy(imageId = imageId?.raw),
                        ingredients = it.ingredients,
                    )
                }
                savedRecipeDao.getById(target.id.raw)?.let {
                    savedRecipeDao.upsert(it.copy(imageId = imageId?.raw))
                }
            }

            is PhotoTarget.OfUser -> Unit
        }
    }

    private suspend fun <T> guarded(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
