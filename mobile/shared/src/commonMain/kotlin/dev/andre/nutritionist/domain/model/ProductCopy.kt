package dev.andre.nutritionist.domain.model

/**
 * Личная копия чужой карточки: свой идентификатор и ссылка на оригинал, не опубликована.
 * Штрихкод принадлежит оригиналу (в каталоге он уникален), отметки читателей остаются у него.
 */
fun Product.asOwnCopy(id: ProductId, owner: UserId?, source: ProductId = this.id): Product = copy(
    id = id,
    originId = source,
    authorId = owner,
    visibility = ContentVisibility.PRIVATE,
    barcode = null,
    isVerified = false,
    likesCount = 0,
    copiesCount = 0,
    prices = prices.map { it.copy(productId = id) },
)
