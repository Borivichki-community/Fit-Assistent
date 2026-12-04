package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.catalog.v1.AveragePriceItemProto
import com.budgetntr.proto.catalog.v1.CatalogNutritionFactsProto
import com.budgetntr.proto.catalog.v1.CreateProductRequest
import com.budgetntr.proto.catalog.v1.CreateProductResponse
import com.budgetntr.proto.catalog.v1.GetAveragePricesRequest
import com.budgetntr.proto.catalog.v1.GetAveragePricesResponse
import com.budgetntr.proto.catalog.v1.GetProductRequest
import com.budgetntr.proto.catalog.v1.GetProductResponse
import com.budgetntr.proto.catalog.v1.ListRegionsRequest
import com.budgetntr.proto.catalog.v1.ListRegionsResponse
import com.budgetntr.proto.catalog.v1.ProductItemProto
import com.budgetntr.proto.catalog.v1.PublishProductRequest
import com.budgetntr.proto.catalog.v1.PublishProductResponse
import com.budgetntr.proto.catalog.v1.RegionItemProto
import com.budgetntr.proto.catalog.v1.RegionalPriceItemProto
import com.budgetntr.proto.catalog.v1.SearchProductsRequest
import com.budgetntr.proto.catalog.v1.SearchProductsResponse
import com.budgetntr.proto.catalog.v1.UpdateProductRequest
import com.budgetntr.proto.catalog.v1.UpdateProductResponse
import com.budgetntr.proto.profile.v1.TimestampProto
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.Channel
import io.grpc.MethodDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import io.grpc.StatusException
import io.grpc.StatusRuntimeException

class AndroidCatalogGrpcServiceClient(
    private val channel: Channel,
) : CatalogGrpcServiceClient {

    /** Ошибки приходят доменными: так отсутствие связи отличается от отказа сервера. */
    private suspend fun <Request, Response> call(
        method: MethodDescriptor<Request, Response>,
        request: Request,
    ): Response = try {
        channel.unaryCall(method, request)
    } catch (e: StatusException) {
        throw GrpcErrorMapper.map(e)
    } catch (e: StatusRuntimeException) {
        throw GrpcErrorMapper.map(e)
    }

    override suspend fun searchProducts(request: SearchProductsRequest): SearchProductsResponse {
        return call(searchProductsMethod, request)
    }

    override suspend fun getProduct(request: GetProductRequest): GetProductResponse {
        return call(getProductMethod, request)
    }

    override suspend fun getAveragePrices(request: GetAveragePricesRequest): GetAveragePricesResponse {
        return call(getAveragePricesMethod, request)
    }

    override suspend fun createProduct(request: CreateProductRequest): CreateProductResponse {
        return call(createProductMethod, request)
    }

    override suspend fun updateProduct(request: UpdateProductRequest): UpdateProductResponse {
        return call(updateProductMethod, request)
    }

    override suspend fun publishProduct(request: PublishProductRequest): PublishProductResponse {
        return call(publishProductMethod, request)
    }

    override suspend fun listRegions(request: ListRegionsRequest): ListRegionsResponse {
        return call(listRegionsMethod, request)
    }

    companion object {
        private const val SERVICE_NAME = "nutritionist.catalog.v1.CatalogService"

        val searchProductsMethod: MethodDescriptor<SearchProductsRequest, SearchProductsResponse> =
            MethodDescriptor.newBuilder<SearchProductsRequest, SearchProductsResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "SearchProducts"))
                .setRequestMarshaller(SearchProductsRequestMarshaller)
                .setResponseMarshaller(SearchProductsResponseMarshaller)
                .build()

        val getProductMethod: MethodDescriptor<GetProductRequest, GetProductResponse> =
            MethodDescriptor.newBuilder<GetProductRequest, GetProductResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "GetProduct"))
                .setRequestMarshaller(GetProductRequestMarshaller)
                .setResponseMarshaller(GetProductResponseMarshaller)
                .build()

        val getAveragePricesMethod: MethodDescriptor<GetAveragePricesRequest, GetAveragePricesResponse> =
            MethodDescriptor.newBuilder<GetAveragePricesRequest, GetAveragePricesResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "GetAveragePrices"))
                .setRequestMarshaller(GetAveragePricesRequestMarshaller)
                .setResponseMarshaller(GetAveragePricesResponseMarshaller)
                .build()

        val createProductMethod: MethodDescriptor<CreateProductRequest, CreateProductResponse> =
            MethodDescriptor.newBuilder<CreateProductRequest, CreateProductResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "CreateProduct"))
                .setRequestMarshaller(CreateProductRequestMarshaller)
                .setResponseMarshaller(CreateProductResponseMarshaller)
                .build()

        val updateProductMethod: MethodDescriptor<UpdateProductRequest, UpdateProductResponse> =
            MethodDescriptor.newBuilder<UpdateProductRequest, UpdateProductResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "UpdateProduct"))
                .setRequestMarshaller(UpdateProductRequestMarshaller)
                .setResponseMarshaller(UpdateProductResponseMarshaller)
                .build()

        val publishProductMethod: MethodDescriptor<PublishProductRequest, PublishProductResponse> =
            MethodDescriptor.newBuilder<PublishProductRequest, PublishProductResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "PublishProduct"))
                .setRequestMarshaller(PublishProductRequestMarshaller)
                .setResponseMarshaller(PublishProductResponseMarshaller)
                .build()

        val listRegionsMethod: MethodDescriptor<ListRegionsRequest, ListRegionsResponse> =
            MethodDescriptor.newBuilder<ListRegionsRequest, ListRegionsResponse>()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(MethodDescriptor.generateFullMethodName(SERVICE_NAME, "ListRegions"))
                .setRequestMarshaller(ListRegionsRequestMarshaller)
                .setResponseMarshaller(ListRegionsResponseMarshaller)
                .build()
    }
}

internal object SearchProductsRequestMarshaller : MethodDescriptor.Marshaller<SearchProductsRequest> {
    override fun stream(value: SearchProductsRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.query.isNotEmpty()) cos.writeString(1, value.query)
        if (value.category.isNotEmpty()) cos.writeString(2, value.category)
        value.minCalories?.let { cos.writeDouble(3, it) }
        value.maxCalories?.let { cos.writeDouble(4, it) }
        value.minProteins?.let { cos.writeDouble(5, it) }
        value.regionId?.let { cos.writeString(6, it) }
        if (value.pageSize != 0) cos.writeInt32(7, value.pageSize)
        if (value.pageToken.isNotEmpty()) cos.writeString(8, value.pageToken)
        value.maxProteins?.let { cos.writeDouble(9, it) }
        value.sortBy?.let { cos.writeString(10, it) }
        value.minFats?.let { cos.writeDouble(11, it) }
        value.maxFats?.let { cos.writeDouble(12, it) }
        value.minCarbs?.let { cos.writeDouble(13, it) }
        value.maxCarbs?.let { cos.writeDouble(14, it) }
        if (value.source != 0) cos.writeEnum(15, value.source)
        value.authorId?.let { cos.writeString(16, it) }
        value.tags.forEach { cos.writeString(17, it) }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): SearchProductsRequest {
        val cis = CodedInputStream.newInstance(stream)
        var query = ""
        var category = ""
        var minCalories: Double? = null
        var maxCalories: Double? = null
        var minProteins: Double? = null
        var regionId: String? = null
        var pageSize = 0
        var pageToken = ""
        var maxProteins: Double? = null
        var sortBy: String? = null

        var minFats: Double? = null
        var maxFats: Double? = null
        var minCarbs: Double? = null
        var maxCarbs: Double? = null
        var source = 0
        var authorId: String? = null
        val tags = mutableListOf<String>()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> query = cis.readString()
                (2 shl 3) or 2 -> category = cis.readString()
                (3 shl 3) or 1 -> minCalories = cis.readDouble()
                (4 shl 3) or 1 -> maxCalories = cis.readDouble()
                (5 shl 3) or 1 -> minProteins = cis.readDouble()
                (6 shl 3) or 2 -> regionId = cis.readString()
                (7 shl 3) or 0 -> pageSize = cis.readInt32()
                (8 shl 3) or 2 -> pageToken = cis.readString()
                (9 shl 3) or 1 -> maxProteins = cis.readDouble()
                (10 shl 3) or 2 -> sortBy = cis.readString()
                (11 shl 3) or 1 -> minFats = cis.readDouble()
                (12 shl 3) or 1 -> maxFats = cis.readDouble()
                (13 shl 3) or 1 -> minCarbs = cis.readDouble()
                (14 shl 3) or 1 -> maxCarbs = cis.readDouble()
                (15 shl 3) -> source = cis.readEnum()
                (16 shl 3) or 2 -> authorId = cis.readString()
                (17 shl 3) or 2 -> tags.add(cis.readString())
                else -> cis.skipField(tag)
            }
        }
        return SearchProductsRequest(
            query = query,
            category = category,
            minCalories = minCalories,
            maxCalories = maxCalories,
            minProteins = minProteins,
            regionId = regionId,
            pageSize = pageSize,
            pageToken = pageToken,
            maxProteins = maxProteins,
            sortBy = sortBy,
            minFats = minFats,
            maxFats = maxFats,
            minCarbs = minCarbs,
            maxCarbs = maxCarbs,
            source = source,
            authorId = authorId,
            tags = tags,
        )
    }
}

internal object SearchProductsResponseMarshaller : MethodDescriptor.Marshaller<SearchProductsResponse> {
    override fun stream(value: SearchProductsResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        for (product in value.products) {
            val productBytes = ProductItemMarshallerHelper.toByteArray(product)
            cos.writeByteArray(1, productBytes)
        }
        if (value.nextPageToken.isNotEmpty()) cos.writeString(2, value.nextPageToken)
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): SearchProductsResponse {
        val cis = CodedInputStream.newInstance(stream)
        val products = mutableListOf<ProductItemProto>()
        var nextPageToken = ""
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> {
                    val bytes = cis.readByteArray()
                    products.add(ProductItemMarshallerHelper.fromByteArray(bytes))
                }
                (2 shl 3) or 2 -> nextPageToken = cis.readString()
                else -> cis.skipField(tag)
            }
        }
        return SearchProductsResponse(products = products, nextPageToken = nextPageToken)
    }
}

internal object GetProductRequestMarshaller : MethodDescriptor.Marshaller<GetProductRequest> {
    override fun stream(value: GetProductRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.productId.isNotEmpty()) cos.writeString(1, value.productId)
        value.regionId?.let { cos.writeString(2, it) }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): GetProductRequest {
        val cis = CodedInputStream.newInstance(stream)
        var productId = ""
        var regionId: String? = null
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> productId = cis.readString()
                (2 shl 3) or 2 -> regionId = cis.readString()
                else -> cis.skipField(tag)
            }
        }
        return GetProductRequest(productId = productId, regionId = regionId)
    }
}

internal object GetProductResponseMarshaller : MethodDescriptor.Marshaller<GetProductResponse> {
    override fun stream(value: GetProductResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        val bytes = ProductItemMarshallerHelper.toByteArray(value.product)
        cos.writeByteArray(1, bytes)
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): GetProductResponse {
        val cis = CodedInputStream.newInstance(stream)
        var product = ProductItemProto()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> {
                    val bytes = cis.readByteArray()
                    product = ProductItemMarshallerHelper.fromByteArray(bytes)
                }
                else -> cis.skipField(tag)
            }
        }
        return GetProductResponse(product = product)
    }
}

internal object GetAveragePricesRequestMarshaller : MethodDescriptor.Marshaller<GetAveragePricesRequest> {
    override fun stream(value: GetAveragePricesRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        for (id in value.productIds) {
            cos.writeString(1, id)
        }
        value.regionId?.let { cos.writeString(2, it) }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): GetAveragePricesRequest {
        val cis = CodedInputStream.newInstance(stream)
        val ids = mutableListOf<String>()
        var regionId: String? = null
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> ids.add(cis.readString())
                (2 shl 3) or 2 -> regionId = cis.readString()
                else -> cis.skipField(tag)
            }
        }
        return GetAveragePricesRequest(productIds = ids, regionId = regionId)
    }
}

internal object GetAveragePricesResponseMarshaller : MethodDescriptor.Marshaller<GetAveragePricesResponse> {
    override fun stream(value: GetAveragePricesResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        for (price in value.prices) {
            val itemBaos = ByteArrayOutputStream()
            val itemCos = CodedOutputStream.newInstance(itemBaos)
            if (price.productId.isNotEmpty()) itemCos.writeString(1, price.productId)
            if (price.averagePrice != 0.0) itemCos.writeDouble(2, price.averagePrice)
            if (price.currency.isNotEmpty()) itemCos.writeString(3, price.currency)
            if (price.regionCount != 0) itemCos.writeInt32(4, price.regionCount)
            if (price.unit.isNotEmpty()) itemCos.writeString(5, price.unit)
            itemCos.flush()
            cos.writeByteArray(1, itemBaos.toByteArray())
        }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): GetAveragePricesResponse {
        val cis = CodedInputStream.newInstance(stream)
        val prices = mutableListOf<AveragePriceItemProto>()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> {
                    val itemBytes = cis.readByteArray()
                    val itemCis = CodedInputStream.newInstance(itemBytes)
                    var productId = ""
                    var averagePrice = 0.0
                    var currency = "RUB"
                    var regionCount = 0
                    var unit = "KG"
                    while (true) {
                        val itemTag = itemCis.readTag()
                        if (itemTag == 0) break
                        when (itemTag) {
                            (1 shl 3) or 2 -> productId = itemCis.readString()
                            (2 shl 3) or 1 -> averagePrice = itemCis.readDouble()
                            (3 shl 3) or 2 -> currency = itemCis.readString()
                            (4 shl 3) or 0 -> regionCount = itemCis.readInt32()
                            (5 shl 3) or 2 -> unit = itemCis.readString()
                            else -> itemCis.skipField(itemTag)
                        }
                    }
                    prices.add(
                        AveragePriceItemProto(
                            productId = productId,
                            averagePrice = averagePrice,
                            currency = currency,
                            regionCount = regionCount,
                            unit = unit,
                        )
                    )
                }
                else -> cis.skipField(tag)
            }
        }
        return GetAveragePricesResponse(prices = prices)
    }
}

internal object ProductItemMarshallerHelper {
    fun toByteArray(value: ProductItemProto): ByteArray {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.id.isNotEmpty()) cos.writeString(1, value.id)
        if (value.name.isNotEmpty()) cos.writeString(2, value.name)
        if (value.barcode.isNotEmpty()) cos.writeString(3, value.barcode)
        if (value.category.isNotEmpty()) cos.writeString(4, value.category)

        // nutrition: 5
        val nutBaos = ByteArrayOutputStream()
        val nutCos = CodedOutputStream.newInstance(nutBaos)
        if (value.nutrition.caloriesPer100g != 0.0) nutCos.writeDouble(1, value.nutrition.caloriesPer100g)
        if (value.nutrition.proteinsPer100g != 0.0) nutCos.writeDouble(2, value.nutrition.proteinsPer100g)
        if (value.nutrition.fatsPer100g != 0.0) nutCos.writeDouble(3, value.nutrition.fatsPer100g)
        if (value.nutrition.carbsPer100g != 0.0) nutCos.writeDouble(4, value.nutrition.carbsPer100g)
        nutCos.flush()
        cos.writeByteArray(5, nutBaos.toByteArray())

        if (value.version != 0L) cos.writeInt64(6, value.version)

        // created_at: 7
        val tsBaos = ByteArrayOutputStream()
        val tsCos = CodedOutputStream.newInstance(tsBaos)
        if (value.createdAt.seconds != 0L) tsCos.writeInt64(1, value.createdAt.seconds)
        if (value.createdAt.nanos != 0) tsCos.writeInt32(2, value.createdAt.nanos)
        tsCos.flush()
        cos.writeByteArray(7, tsBaos.toByteArray())

        // prices: 8 (repeated)
        for (price in value.prices) {
            val priceBaos = ByteArrayOutputStream()
            val priceCos = CodedOutputStream.newInstance(priceBaos)
            if (price.id.isNotEmpty()) priceCos.writeString(1, price.id)
            if (price.productId.isNotEmpty()) priceCos.writeString(2, price.productId)
            if (price.regionId.isNotEmpty()) priceCos.writeString(3, price.regionId)
            if (price.price != 0.0) priceCos.writeDouble(4, price.price)
            if (price.currency.isNotEmpty()) priceCos.writeString(5, price.currency)
            if (price.unit.isNotEmpty()) priceCos.writeString(6, price.unit)
            if (price.regionName.isNotEmpty()) priceCos.writeString(8, price.regionName)
            priceCos.flush()
            cos.writeByteArray(8, priceBaos.toByteArray())
        }

        if (value.authorId.isNotEmpty()) cos.writeString(9, value.authorId)
        if (value.visibility.isNotEmpty()) cos.writeString(10, value.visibility)
        if (value.description.isNotEmpty()) cos.writeString(11, value.description)
        if (value.manufacturer.isNotEmpty()) cos.writeString(12, value.manufacturer)
        if (value.country.isNotEmpty()) cos.writeString(13, value.country)
        if (value.shelfLife.isNotEmpty()) cos.writeString(14, value.shelfLife)
        if (value.storageConditions.isNotEmpty()) cos.writeString(15, value.storageConditions)
        if (value.isVerified) cos.writeBool(16, value.isVerified)
        value.tags.forEach { cos.writeString(17, it) }
        if (value.imageId.isNotEmpty()) cos.writeString(18, value.imageId)
        if (value.likesCount != 0) cos.writeInt32(19, value.likesCount)
        if (value.copiesCount != 0) cos.writeInt32(20, value.copiesCount)
        if (value.originProductId.isNotEmpty()) cos.writeString(21, value.originProductId)
        value.pieceWeightGrams?.let { cos.writeDouble(22, it) }

        cos.flush()
        return baos.toByteArray()
    }

    fun writeNutritionFacts(nutrition: CatalogNutritionFactsProto): ByteArray {
        val nutBaos = ByteArrayOutputStream()
        val nutCos = CodedOutputStream.newInstance(nutBaos)
        if (nutrition.caloriesPer100g != 0.0) nutCos.writeDouble(1, nutrition.caloriesPer100g)
        if (nutrition.proteinsPer100g != 0.0) nutCos.writeDouble(2, nutrition.proteinsPer100g)
        if (nutrition.fatsPer100g != 0.0) nutCos.writeDouble(3, nutrition.fatsPer100g)
        if (nutrition.carbsPer100g != 0.0) nutCos.writeDouble(4, nutrition.carbsPer100g)
        nutCos.flush()
        return nutBaos.toByteArray()
    }

    fun readNutritionFacts(nutBytes: ByteArray): CatalogNutritionFactsProto {
        val nutCis = CodedInputStream.newInstance(nutBytes)
        var c = 0.0
        var p = 0.0
        var f = 0.0
        var cb = 0.0
        while (true) {
            val nutTag = nutCis.readTag()
            if (nutTag == 0) break
            when (nutTag) {
                (1 shl 3) or 1 -> c = nutCis.readDouble()
                (2 shl 3) or 1 -> p = nutCis.readDouble()
                (3 shl 3) or 1 -> f = nutCis.readDouble()
                (4 shl 3) or 1 -> cb = nutCis.readDouble()
                else -> nutCis.skipField(nutTag)
            }
        }
        return CatalogNutritionFactsProto(caloriesPer100g = c, proteinsPer100g = p, fatsPer100g = f, carbsPer100g = cb)
    }

    fun fromByteArray(bytes: ByteArray): ProductItemProto {
        val cis = CodedInputStream.newInstance(bytes)
        var id = ""
        var name = ""
        var barcode = ""
        var category = ""
        var nutrition = CatalogNutritionFactsProto()
        var version = 0L
        var createdAt = TimestampProto()
        val prices = mutableListOf<RegionalPriceItemProto>()
        var authorId = ""
        var visibility = "PUBLIC"
        var description = ""
        var manufacturer = ""
        var country = ""
        var shelfLife = ""
        var storageConditions = ""
        var isVerified = false
        val tags = mutableListOf<String>()
        var imageId = ""
        var likesCount = 0
        var copiesCount = 0
        var originProductId = ""
        var pieceWeightGrams: Double? = null

        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> id = cis.readString()
                (2 shl 3) or 2 -> name = cis.readString()
                (3 shl 3) or 2 -> barcode = cis.readString()
                (4 shl 3) or 2 -> category = cis.readString()
                (5 shl 3) or 2 -> nutrition = readNutritionFacts(cis.readByteArray())
                (6 shl 3) or 0 -> version = cis.readInt64()
                (7 shl 3) or 2 -> {
                    val tsBytes = cis.readByteArray()
                    val tsCis = CodedInputStream.newInstance(tsBytes)
                    var sec = 0L
                    var nanos = 0
                    while (true) {
                        val tsTag = tsCis.readTag()
                        if (tsTag == 0) break
                        when (tsTag) {
                            (1 shl 3) or 0 -> sec = tsCis.readInt64()
                            (2 shl 3) or 0 -> nanos = tsCis.readInt32()
                            else -> tsCis.skipField(tsTag)
                        }
                    }
                    createdAt = TimestampProto(seconds = sec, nanos = nanos)
                }
                (8 shl 3) or 2 -> {
                    val priceBytes = cis.readByteArray()
                    val priceCis = CodedInputStream.newInstance(priceBytes)
                    var prId = ""
                    var prodId = ""
                    var regId = ""
                    var price = 0.0
                    var curr = "RUB"
                    var unit = "кг"
                    var regName = ""
                    while (true) {
                        val priceTag = priceCis.readTag()
                        if (priceTag == 0) break
                        when (priceTag) {
                            (1 shl 3) or 2 -> prId = priceCis.readString()
                            (2 shl 3) or 2 -> prodId = priceCis.readString()
                            (3 shl 3) or 2 -> regId = priceCis.readString()
                            (4 shl 3) or 1 -> price = priceCis.readDouble()
                            (5 shl 3) or 2 -> curr = priceCis.readString()
                            (6 shl 3) or 2 -> unit = priceCis.readString()
                            (8 shl 3) or 2 -> regName = priceCis.readString()
                            else -> priceCis.skipField(priceTag)
                        }
                    }
                    prices.add(
                        RegionalPriceItemProto(
                            id = prId,
                            productId = prodId,
                            regionId = regId,
                            price = price,
                            currency = curr,
                            unit = unit,
                            regionName = regName,
                        )
                    )
                }
                (9 shl 3) or 2 -> authorId = cis.readString()
                (10 shl 3) or 2 -> visibility = cis.readString()
                (11 shl 3) or 2 -> description = cis.readString()
                (12 shl 3) or 2 -> manufacturer = cis.readString()
                (13 shl 3) or 2 -> country = cis.readString()
                (14 shl 3) or 2 -> shelfLife = cis.readString()
                (15 shl 3) or 2 -> storageConditions = cis.readString()
                (16 shl 3) or 0 -> isVerified = cis.readBool()
                (17 shl 3) or 2 -> tags.add(cis.readString())
                (18 shl 3) or 2 -> imageId = cis.readString()
                (19 shl 3) or 0 -> likesCount = cis.readInt32()
                (20 shl 3) or 0 -> copiesCount = cis.readInt32()
                (21 shl 3) or 2 -> originProductId = cis.readString()
                (22 shl 3) or 1 -> pieceWeightGrams = cis.readDouble()
                else -> cis.skipField(tag)
            }
        }
        return ProductItemProto(
            id = id,
            name = name,
            barcode = barcode,
            category = category,
            nutrition = nutrition,
            version = version,
            createdAt = createdAt,
            prices = prices,
            authorId = authorId,
            visibility = visibility,
            description = description,
            manufacturer = manufacturer,
            country = country,
            shelfLife = shelfLife,
            storageConditions = storageConditions,
            isVerified = isVerified,
            tags = tags,
            imageId = imageId,
            likesCount = likesCount,
            copiesCount = copiesCount,
            originProductId = originProductId,
            pieceWeightGrams = pieceWeightGrams,
        )
    }

    /** Сообщение TagSelection: повторяющееся поле 1. */
    fun writeTagSelection(tags: List<String>): ByteArray {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        tags.forEach { cos.writeString(1, it) }
        cos.flush()
        return baos.toByteArray()
    }

    fun readTagSelection(bytes: ByteArray): List<String> {
        val cis = CodedInputStream.newInstance(bytes)
        val tags = mutableListOf<String>()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> tags.add(cis.readString())
                else -> cis.skipField(tag)
            }
        }
        return tags
    }
}

internal object CreateProductRequestMarshaller : MethodDescriptor.Marshaller<CreateProductRequest> {
    override fun stream(value: CreateProductRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.name.isNotEmpty()) cos.writeString(1, value.name)
        if (value.barcode.isNotEmpty()) cos.writeString(2, value.barcode)
        if (value.category.isNotEmpty()) cos.writeString(3, value.category)
        cos.writeByteArray(4, ProductItemMarshallerHelper.writeNutritionFacts(value.nutrition))
        if (value.visibility.isNotEmpty()) cos.writeString(5, value.visibility)
        if (value.description.isNotEmpty()) cos.writeString(6, value.description)
        if (value.manufacturer.isNotEmpty()) cos.writeString(7, value.manufacturer)
        if (value.country.isNotEmpty()) cos.writeString(8, value.country)
        if (value.shelfLife.isNotEmpty()) cos.writeString(9, value.shelfLife)
        if (value.storageConditions.isNotEmpty()) cos.writeString(10, value.storageConditions)
        value.price?.let { cos.writeDouble(11, it) }
        if (value.currency.isNotEmpty()) cos.writeString(12, value.currency)
        if (value.unit.isNotEmpty()) cos.writeString(13, value.unit)
        if (value.regionId.isNotEmpty()) cos.writeString(14, value.regionId)
        value.tags.forEach { cos.writeString(15, it) }
        if (value.productId.isNotEmpty()) cos.writeString(16, value.productId)
        if (value.originProductId.isNotEmpty()) cos.writeString(17, value.originProductId)
        value.pieceWeightGrams?.let { cos.writeDouble(18, it) }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): CreateProductRequest {
        val cis = CodedInputStream.newInstance(stream)
        var name = ""
        var barcode = ""
        var category = ""
        var nutrition = CatalogNutritionFactsProto()
        var visibility = "PRIVATE"
        var description = ""
        var manufacturer = ""
        var country = ""
        var shelfLife = ""
        var storageConditions = ""
        var price: Double? = null
        var currency = "RUB"
        var unit = "100G"
        var regionId = ""
        val tags = mutableListOf<String>()
        var productId = ""
        var originProductId = ""
        var pieceWeightGrams: Double? = null
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> name = cis.readString()
                (2 shl 3) or 2 -> barcode = cis.readString()
                (3 shl 3) or 2 -> category = cis.readString()
                (4 shl 3) or 2 -> nutrition = ProductItemMarshallerHelper.readNutritionFacts(cis.readByteArray())
                (5 shl 3) or 2 -> visibility = cis.readString()
                (6 shl 3) or 2 -> description = cis.readString()
                (7 shl 3) or 2 -> manufacturer = cis.readString()
                (8 shl 3) or 2 -> country = cis.readString()
                (9 shl 3) or 2 -> shelfLife = cis.readString()
                (10 shl 3) or 2 -> storageConditions = cis.readString()
                (11 shl 3) or 1 -> price = cis.readDouble()
                (12 shl 3) or 2 -> currency = cis.readString()
                (13 shl 3) or 2 -> unit = cis.readString()
                (14 shl 3) or 2 -> regionId = cis.readString()
                (15 shl 3) or 2 -> tags.add(cis.readString())
                (16 shl 3) or 2 -> productId = cis.readString()
                (17 shl 3) or 2 -> originProductId = cis.readString()
                (18 shl 3) or 1 -> pieceWeightGrams = cis.readDouble()
                else -> cis.skipField(tag)
            }
        }
        return CreateProductRequest(
            name = name,
            barcode = barcode,
            category = category,
            nutrition = nutrition,
            visibility = visibility,
            description = description,
            manufacturer = manufacturer,
            country = country,
            shelfLife = shelfLife,
            storageConditions = storageConditions,
            price = price,
            currency = currency,
            unit = unit,
            regionId = regionId,
            tags = tags,
            productId = productId,
            originProductId = originProductId,
            pieceWeightGrams = pieceWeightGrams,
        )
    }
}

internal object CreateProductResponseMarshaller : MethodDescriptor.Marshaller<CreateProductResponse> {
    override fun stream(value: CreateProductResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        cos.writeByteArray(1, ProductItemMarshallerHelper.toByteArray(value.product))
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): CreateProductResponse {
        val cis = CodedInputStream.newInstance(stream)
        var product = ProductItemProto()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> product = ProductItemMarshallerHelper.fromByteArray(cis.readByteArray())
                else -> cis.skipField(tag)
            }
        }
        return CreateProductResponse(product = product)
    }
}

internal object UpdateProductRequestMarshaller : MethodDescriptor.Marshaller<UpdateProductRequest> {
    override fun stream(value: UpdateProductRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.productId.isNotEmpty()) cos.writeString(1, value.productId)
        if (value.name.isNotEmpty()) cos.writeString(2, value.name)
        if (value.barcode.isNotEmpty()) cos.writeString(3, value.barcode)
        if (value.category.isNotEmpty()) cos.writeString(4, value.category)
        cos.writeByteArray(5, ProductItemMarshallerHelper.writeNutritionFacts(value.nutrition))
        if (value.visibility.isNotEmpty()) cos.writeString(6, value.visibility)
        if (value.description.isNotEmpty()) cos.writeString(7, value.description)
        if (value.manufacturer.isNotEmpty()) cos.writeString(8, value.manufacturer)
        if (value.country.isNotEmpty()) cos.writeString(9, value.country)
        if (value.shelfLife.isNotEmpty()) cos.writeString(10, value.shelfLife)
        if (value.storageConditions.isNotEmpty()) cos.writeString(11, value.storageConditions)
        value.price?.let { cos.writeDouble(12, it) }
        if (value.currency.isNotEmpty()) cos.writeString(13, value.currency)
        if (value.unit.isNotEmpty()) cos.writeString(14, value.unit)
        if (value.regionId.isNotEmpty()) cos.writeString(15, value.regionId)
        value.tagSelection?.let { cos.writeByteArray(16, ProductItemMarshallerHelper.writeTagSelection(it)) }
        value.pieceWeightGrams?.let { cos.writeDouble(17, it) }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): UpdateProductRequest {
        val cis = CodedInputStream.newInstance(stream)
        var productId = ""
        var name = ""
        var barcode = ""
        var category = ""
        var nutrition = CatalogNutritionFactsProto()
        var visibility = ""
        var description = ""
        var manufacturer = ""
        var country = ""
        var shelfLife = ""
        var storageConditions = ""
        var price: Double? = null
        var currency = "RUB"
        var unit = "100G"
        var regionId = ""
        var tagSelection: List<String>? = null
        var pieceWeightGrams: Double? = null
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> productId = cis.readString()
                (2 shl 3) or 2 -> name = cis.readString()
                (3 shl 3) or 2 -> barcode = cis.readString()
                (4 shl 3) or 2 -> category = cis.readString()
                (5 shl 3) or 2 -> nutrition = ProductItemMarshallerHelper.readNutritionFacts(cis.readByteArray())
                (6 shl 3) or 2 -> visibility = cis.readString()
                (7 shl 3) or 2 -> description = cis.readString()
                (8 shl 3) or 2 -> manufacturer = cis.readString()
                (9 shl 3) or 2 -> country = cis.readString()
                (10 shl 3) or 2 -> shelfLife = cis.readString()
                (11 shl 3) or 2 -> storageConditions = cis.readString()
                (12 shl 3) or 1 -> price = cis.readDouble()
                (13 shl 3) or 2 -> currency = cis.readString()
                (14 shl 3) or 2 -> unit = cis.readString()
                (15 shl 3) or 2 -> regionId = cis.readString()
                (16 shl 3) or 2 ->
                    tagSelection = ProductItemMarshallerHelper.readTagSelection(cis.readByteArray())
                (17 shl 3) or 1 -> pieceWeightGrams = cis.readDouble()
                else -> cis.skipField(tag)
            }
        }
        return UpdateProductRequest(
            productId = productId,
            name = name,
            barcode = barcode,
            category = category,
            nutrition = nutrition,
            visibility = visibility,
            description = description,
            manufacturer = manufacturer,
            country = country,
            shelfLife = shelfLife,
            storageConditions = storageConditions,
            price = price,
            currency = currency,
            unit = unit,
            regionId = regionId,
            tagSelection = tagSelection,
            pieceWeightGrams = pieceWeightGrams,
        )
    }
}

internal object UpdateProductResponseMarshaller : MethodDescriptor.Marshaller<UpdateProductResponse> {
    override fun stream(value: UpdateProductResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        cos.writeByteArray(1, ProductItemMarshallerHelper.toByteArray(value.product))
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): UpdateProductResponse {
        val cis = CodedInputStream.newInstance(stream)
        var product = ProductItemProto()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> product = ProductItemMarshallerHelper.fromByteArray(cis.readByteArray())
                else -> cis.skipField(tag)
            }
        }
        return UpdateProductResponse(product = product)
    }
}

internal object PublishProductRequestMarshaller : MethodDescriptor.Marshaller<PublishProductRequest> {
    override fun stream(value: PublishProductRequest): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        if (value.productId.isNotEmpty()) cos.writeString(1, value.productId)
        if (value.visibility.isNotEmpty()) cos.writeString(2, value.visibility)
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): PublishProductRequest {
        val cis = CodedInputStream.newInstance(stream)
        var productId = ""
        var visibility = "PUBLIC"
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> productId = cis.readString()
                (2 shl 3) or 2 -> visibility = cis.readString()
                else -> cis.skipField(tag)
            }
        }
        return PublishProductRequest(productId = productId, visibility = visibility)
    }
}

internal object PublishProductResponseMarshaller : MethodDescriptor.Marshaller<PublishProductResponse> {
    override fun stream(value: PublishProductResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        cos.writeByteArray(1, ProductItemMarshallerHelper.toByteArray(value.product))
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): PublishProductResponse {
        val cis = CodedInputStream.newInstance(stream)
        var product = ProductItemProto()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> product = ProductItemMarshallerHelper.fromByteArray(cis.readByteArray())
                else -> cis.skipField(tag)
            }
        }
        return PublishProductResponse(product = product)
    }
}

internal object ListRegionsRequestMarshaller : MethodDescriptor.Marshaller<ListRegionsRequest> {
    override fun stream(value: ListRegionsRequest): InputStream = ByteArrayInputStream(ByteArray(0))

    override fun parse(stream: InputStream): ListRegionsRequest = ListRegionsRequest()
}

internal object ListRegionsResponseMarshaller : MethodDescriptor.Marshaller<ListRegionsResponse> {
    override fun stream(value: ListRegionsResponse): InputStream {
        val baos = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(baos)
        for (region in value.regions) {
            val itemBaos = ByteArrayOutputStream()
            val itemCos = CodedOutputStream.newInstance(itemBaos)
            if (region.id.isNotEmpty()) itemCos.writeString(1, region.id)
            if (region.name.isNotEmpty()) itemCos.writeString(2, region.name)
            itemCos.flush()
            cos.writeByteArray(1, itemBaos.toByteArray())
        }
        cos.flush()
        return ByteArrayInputStream(baos.toByteArray())
    }

    override fun parse(stream: InputStream): ListRegionsResponse {
        val cis = CodedInputStream.newInstance(stream)
        val regions = mutableListOf<RegionItemProto>()
        while (true) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag) {
                (1 shl 3) or 2 -> {
                    val itemBytes = cis.readByteArray()
                    val itemCis = CodedInputStream.newInstance(itemBytes)
                    var id = ""
                    var name = ""
                    while (true) {
                        val itemTag = itemCis.readTag()
                        if (itemTag == 0) break
                        when (itemTag) {
                            (1 shl 3) or 2 -> id = itemCis.readString()
                            (2 shl 3) or 2 -> name = itemCis.readString()
                            else -> itemCis.skipField(itemTag)
                        }
                    }
                    regions.add(RegionItemProto(id = id, name = name))
                }
                else -> cis.skipField(tag)
            }
        }
        return ListRegionsResponse(regions = regions)
    }
}
