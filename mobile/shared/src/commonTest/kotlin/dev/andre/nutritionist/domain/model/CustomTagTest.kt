package dev.andre.nutritionist.domain.model

import dev.andre.nutritionist.presentation.formatters.TagFormatter
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CustomTagTest {

    @Test
    fun `input becomes a hashtag or nothing`() {
        assertEquals("на_работу", CustomTag.normalize("  #На   работу "))
        assertEquals("пп-2", CustomTag.normalize("##ПП-2"))
        listOf("", "#", "я", "a,b", "<b>", "x".repeat(31)).forEach { assertNull(CustomTag.normalize(it), it) }
    }

    @Test
    fun `own and hidden tags share the stored codes with dietary ones`() {
        val extra = ExtraTags(custom = listOf("halal", "дача"), hidden = setOf(NutritionTag.LOW_FAT))

        val stored = DietTag.encode(setOf(DietTag.VEGAN), extra)

        // Хэштег «halal» не превращается в диетическую отметку.
        assertEquals(setOf(DietTag.VEGAN), DietTag.decode(stored))
        assertEquals(extra, ExtraTags.decode(stored))
        assertEquals(ExtraTags.NONE, ExtraTags.decode("VEGAN,HALAL"))
    }

    @Test
    fun `the list of own tags is limited`() {
        val full = (1..CustomTag.MAX_COUNT).fold(ExtraTags.NONE) { tags, n -> tags.adding("tag$n") }

        assertEquals(full, full.adding("one_more"))
        assertEquals(full, full.adding("tag1"))
    }

    @Test
    fun `author adds, removes and hides tags in the editor`() {
        val update = ProductDetailUpdate()
        val start = ProductDetailState(
            name = "Творог",
            isEditable = true,
            proteinsInput = "18",
            caloriesInput = "120",
            content = ProductDetailState.Content.Ready(),
        )
        fun ProductDetailState.on(event: ProductDetailEvent.Ui) = update.update(this, event).state ?: this

        val tagged = start
            .on(ProductDetailEvent.Ui.TagInputChanged("Мой перекус"))
            .on(ProductDetailEvent.Ui.CustomTagAdded)
            .on(ProductDetailEvent.Ui.AutoTagToggled(NutritionTag.HIGH_PROTEIN))

        assertEquals(listOf("мой_перекус"), tagged.extraTags.custom)
        assertEquals("", tagged.tagInput)
        val shown = ProductDetailUiStateMapper().map(tagged)
        assertEquals("#мой_перекус", shown.tags.first())
        assertEquals(false, shown.tags.contains(TagFormatter.title(NutritionTag.HIGH_PROTEIN)))
        assertEquals(false, shown.tagEditor?.auto?.first { it.tag == NutritionTag.HIGH_PROTEIN }?.isShown)

        val removed = tagged.on(ProductDetailEvent.Ui.CustomTagRemoved("мой_перекус"))
        assertEquals(emptyList(), removed.extraTags.custom)
    }
}
