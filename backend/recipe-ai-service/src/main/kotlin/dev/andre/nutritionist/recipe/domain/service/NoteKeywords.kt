package dev.andre.nutritionist.recipe.domain.service

/**
 * Слова пожелания, по которым ищут продукты и блюда.
 *
 * «Без», «не», «кроме», «аллергия на» запрещают следующее слово и перечисление за ним («без молока, яиц и орехов»);
 * служебные глаголы запрет не съедают («не люблю рыбу»), а запрет в конце фразы относится к названному перед ним
 * («рыбу не ем»). Прилагательное сужает запрет: «без жареного мяса» убирает только жареное мясо.
 */
internal class NoteKeywords private constructor(
    private val wanted: List<Term>,
    private val unwanted: List<List<Term>>,
) {
    /** Одно слово пожелания: подходит любая из его основ. */
    private data class Term(
        val stems: List<String>,
    )

    val hasWishes: Boolean
        get() = wanted.isNotEmpty()

    fun mentions(candidate: CatalogCandidate): Boolean = wanted.any { matches(candidate.product.name, candidate.category, it) }

    fun excludes(candidate: CatalogCandidate): Boolean =
        unwanted.any { group -> group.all { matches(candidate.product.name, candidate.category, it) } }

    /** Сколько названных слов есть в тексте, например в названии рецепта и его составе. */
    fun wishesIn(texts: List<String>): Int = wanted.count { term -> texts.any { matches(it, "", term) } }

    fun forbids(texts: List<String>): Boolean = unwanted.any { group -> texts.any { text -> group.all { matches(text, "", it) } } }

    /** Место названного слова в пожелании: чем раньше названо, тем меньше; не названо — null. */
    fun wishRank(candidate: CatalogCandidate): Int? =
        wanted.indexOfFirst { matches(candidate.product.name, candidate.category, it) }.takeIf { it >= 0 }

    private fun matches(
        name: String,
        category: String,
        term: Term,
    ): Boolean {
        val text = " ${normalize(name)} "
        // «Куриное яйцо» не мясо и не птица.
        val isEgg = eggStems.any(text::contains)
        return term.stems.any { stem ->
            text.contains(stem) ||
                foodGroups.any { group ->
                    group.isCalled(stem) &&
                        (category.uppercase() == group.category || (!(isEgg && group.isFlesh) && group.names.any(text::contains)))
                }
        }
    }

    /** Группа продуктов: [calls] — как её называют в пожелании, [names] — по чему узнают продукт без категории. */
    private class FoodGroup(
        val category: String,
        val calls: List<String>,
        val names: List<String> = emptyList(),
        val isFlesh: Boolean = false,
    ) {
        fun isCalled(stem: String): Boolean = calls.any { stem.startsWith(it) || it.startsWith(stem) }
    }

    companion object {
        private const val MIN_WORD = 3
        private const val MIN_STEM = 3
        private const val MIN_ADJECTIVE = 5
        private const val NOUN_ENDING = 2
        private const val COMMA = ","

        private val negations =
            setOf("без", "не", "кроме", "исключи", "исключить", "убери", "убрать", "нельзя", "аллергия", "аллергии", "непереносимость")
        private val connectors = setOf(COMMA, "и", "или", "ни")

        /** Слова между запретом и продуктом: «не хочу есть», «аллергия у меня на». */
        private val fillers =
            setOf(
                "люблю",
                "любим",
                "хочу",
                "хочется",
                "ем",
                "есть",
                "кушаю",
                "нужно",
                "надо",
                "нужен",
                "нужна",
                "нужны",
                "нравится",
                "нравятся",
                "переношу",
                "могу",
                "буду",
                "употребляю",
                "терплю",
                "очень",
                "на",
                "у",
                "меня",
                "добавляй",
                "добавлять",
                "добавляйте",
                "класть",
                "использовать",
                "используй",
                "включать",
                "включай",
            )

        /** «Не больше 300 рублей» ничего не запрещает. */
        private val quantities = setOf("меньше", "больше", "более", "менее", "дороже", "дешевле", "обязательно", "только")

        /** После этих слов перечисление запрещённого закончено. */
        private val positives =
            setOf(
                "хочу",
                "хочется",
                "можно",
                "добавь",
                "добавить",
                "давай",
                "побольше",
                "больше",
                "люблю",
                "с",
                "со",
                "но",
                "а",
                "зато",
                "лучше",
            )

        private val ignored =
            setOf(
                "блюд",
                "блюдо",
                "блюда",
                "больше",
                "меньше",
                "побольше",
                "поменьше",
                "простые",
                "хочу",
                "хочется",
                "чтобы",
                "можно",
                "меню",
                "день",
                "вариант",
                "подбери",
                "другой",
                "состав",
                "сделай",
                "его",
                "разнообразным",
                "для",
                "или",
                "при",
                "минут",
                "продуктов",
                "продукты",
                "пожалуйста",
                "люблю",
                "очень",
                "лучше",
                "давай",
                "добавь",
                "добавить",
                "зато",
                "что",
                "нибудь",
                "что-нибудь",
                "сегодня",
            )

        private val adjectiveEndings =
            listOf("ого", "его", "ой", "ый", "ий", "ая", "яя", "ое", "ее", "ые", "ие", "ую", "юю", "ых", "их", "ым", "им", "ными")

        private val eggStems = listOf("яйц", "яиц", "яич")

        private val poultry = listOf("курин", "куриц", "индейк")

        private val foodGroups =
            listOf(
                FoodGroup("VEGETABLE", listOf("овощ")),
                FoodGroup("FRUIT", listOf("фрукт")),
                FoodGroup("MEAT", listOf("мяс"), listOf("говяд", "свинин", "баранин", "телятин", "фарш") + poultry, isFlesh = true),
                FoodGroup("POULTRY", listOf("птиц"), poultry, isFlesh = true),
                FoodGroup(
                    "FISH",
                    listOf("рыб", "морепродукт"),
                    listOf("треск", "лосос", "горбуш", "семг", "форел", "тунец", "тунц", "сельд", "минта", "скумбр", "креветк", "кальмар"),
                ),
                FoodGroup(
                    "DAIRY",
                    listOf("молоч", "лактоз"),
                    listOf("молок", "творог", "творож", " сыр ", "сырн", "йогурт", "кефир", "сметан", "сливк", "сливочн", "ряженк"),
                ),
                FoodGroup("GRAIN", listOf("круп", "каш", "злак")),
            )

        fun parse(note: String): NoteKeywords {
            val wanted = mutableListOf<Term>()
            val unwanted = mutableListOf<List<Term>>()
            normalize(note).split(Regex("[.;!?\\n()]+")).forEach { parseClause(it, wanted, unwanted) }
            return NoteKeywords(wanted.distinct(), unwanted.distinct())
        }

        private fun parseClause(
            clause: String,
            wanted: MutableList<Term>,
            unwanted: MutableList<List<Term>>,
        ) {
            val tokens = Regex("[а-яa-z]+|,").findAll(clause).map { it.value }.toList()
            // mutable by design: a single pass over the words of one phrase.
            val named = mutableListOf<Pair<Int, Term>>()
            var isNegating = false
            var wasNegated = false
            var isListing = false
            var index = 0
            while (index < tokens.size) {
                val word = tokens[index]
                when {
                    word in negations && tokens.getOrNull(index + 1) != "только" -> {
                        isNegating = true
                        isListing = false
                    }

                    // «Рыбу не люблю, хочу курицу»: запятая закрывает запрет, оставшийся без слова после себя.
                    word == COMMA && isNegating && named.isNotEmpty() -> {
                        forbidNamedBefore(tokens, named, wanted, unwanted)
                        isNegating = false
                    }

                    word in connectors -> {
                        if (wasNegated && !isNegating) isListing = true
                    }

                    isNegating && word in fillers -> {
                        Unit
                    }

                    isNegating && word in quantities -> {
                        isNegating = false
                    }

                    word in positives -> {
                        isListing = false
                    }

                    word.length < MIN_WORD || word in ignored -> {
                        Unit
                    }

                    else -> {
                        val next = tokens.getOrNull(index + 1)
                        val noun = next?.takeIf { isAdjective(word) && isContent(it) }
                        val length = if (noun == null) 1 else 2
                        val after = tokens.getOrNull(index + length)
                        // В перечислении после запрета продолжением считается только слово без своих пояснений.
                        val isListed = isListing && (after == null || after in connectors)
                        if (isNegating || isListed) {
                            unwanted.add(listOfNotNull(term(word), noun?.let(::term)))
                            index += length - 1
                            isNegating = false
                            wasNegated = true
                            isListing = false
                        } else {
                            val added = term(word)
                            wanted.add(added)
                            named.add(index to added)
                            wasNegated = false
                            isListing = false
                        }
                    }
                }
                index++
            }
            if (isNegating) forbidNamedBefore(tokens, named, wanted, unwanted)
        }

        /** «Рыбу и мясо не ем»: запрет без слова после себя относится к названному перед ним. */
        private fun forbidNamedBefore(
            tokens: List<String>,
            named: MutableList<Pair<Int, Term>>,
            wanted: MutableList<Term>,
            unwanted: MutableList<List<Term>>,
        ) {
            var position = named.lastOrNull()?.first ?: return
            for ((at, term) in named.asReversed()) {
                val between = tokens.subList(at + 1, maxOf(at + 1, position))
                // Дальше назад запрет идёт только по перечислению через «и» и по прилагательному перед словом.
                val isJoined = if (between.isEmpty()) isAdjective(tokens[at]) else between.all { it == "и" || it == "или" }
                if (at != position && !isJoined) break
                wanted.remove(term)
                unwanted.add(listOf(term))
                position = at
            }
            named.clear()
        }

        private fun isContent(word: String): Boolean =
            word.length >= MIN_WORD && word !in ignored && word !in negations && word !in connectors && word !in positives &&
                word !in fillers

        private fun isAdjective(word: String): Boolean = word.length >= MIN_ADJECTIVE && adjectiveEndings.any(word::endsWith)

        // Окончание отбрасывается: «курицу» и «курица» — одно и то же.
        private fun term(word: String): Term {
            if (eggStems.any(word::startsWith)) return Term(eggStems)
            val ending = if (isAdjective(word)) adjectiveEndings.filter(word::endsWith).maxOf { it.length } else NOUN_ENDING
            return Term(listOf(word.take(maxOf(MIN_STEM, word.length - ending))))
        }

        fun normalize(text: String): String = text.lowercase().replace('ё', 'е')
    }
}
