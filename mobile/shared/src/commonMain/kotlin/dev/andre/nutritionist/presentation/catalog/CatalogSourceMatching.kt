package dev.andre.nutritionist.presentation.catalog

import dev.andre.nutritionist.domain.model.CatalogSearchSource
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId

internal fun Product.matchesCatalogSources(sources: Set<CatalogSearchSource>, user: UserId?): Boolean =
    matchesCatalogSources(sources, user, authorId, authorId == null, visibility)

internal fun Recipe.matchesCatalogSources(sources: Set<CatalogSearchSource>, user: UserId?): Boolean =
    matchesCatalogSources(sources, user, authorId, authorType == RecipeAuthorType.SYSTEM, visibility)

private fun matchesCatalogSources(
    sources: Set<CatalogSearchSource>,
    user: UserId?,
    author: UserId?,
    system: Boolean,
    visibility: ContentVisibility,
): Boolean {
    if (sources.isEmpty()) return true
    val own = user != null && author == user
    return sources.any { source ->
        when (source) {
            CatalogSearchSource.ALL -> true
            CatalogSearchSource.SYSTEM -> system
            CatalogSearchSource.MINE -> own
            CatalogSearchSource.COMMUNITY -> !system && !own && visibility == ContentVisibility.PUBLIC
        }
    }
}
