package dev.andre.nutritionist.domain.model

/**
 * Регион расчёта средних цен на продукты.
 */
data class Region(
    val id: RegionId,
    val name: String,
)

/**
 * Справочник регионов по умолчанию (совпадает с catalog_db.regions, используется как fallback в офлайне).
 */
object DefaultRegions {
    val ALL: List<Region> = listOf(
        Region(RegionId("10000000-0000-0000-0000-000000000001"), "Москва"),
        Region(RegionId("10000000-0000-0000-0000-000000000002"), "Санкт-Петербург"),
        Region(RegionId("10000000-0000-0000-0000-000000000003"), "Новосибирская область"),
        Region(RegionId("10000000-0000-0000-0000-000000000004"), "Свердловская область"),
        Region(RegionId("10000000-0000-0000-0000-000000000005"), "Краснодарский край"),
        Region(RegionId("10000000-0000-0000-0000-000000000006"), "Республика Татарстан"),
    )

    const val AVERAGE_LABEL: String = "Средняя цена (вся РФ)"

    fun resolveName(regionId: RegionId?, regions: List<Region> = ALL): String =
        regionId?.raw?.takeIf { it.isNotBlank() }?.let { raw ->
            regions.firstOrNull { it.id.raw == raw }?.name
                ?: ALL.firstOrNull { it.id.raw == raw }?.name
        } ?: AVERAGE_LABEL
}
