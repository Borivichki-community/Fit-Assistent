package dev.andre.nutritionist.recipe.infrastructure.llm.prompt

import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import dev.andre.nutritionist.recipe.domain.model.WeightGoal

/** Образцы меню под цель по весу: модель берёт из них структуру, а продукты только из каталога. */
object GoalMenuTemplates {
    private class Template(
        val focus: String,
        val breakfast: String,
        val lunch: String,
        val dinner: String,
        val snack: String,
    )

    /** Одна строка запроса: для отдельного приёма пищи приводится только его образец. */
    fun guide(
        goal: WeightGoal,
        period: TargetPeriod,
    ): String {
        val template = template(goal)
        val example =
            when (period) {
                TargetPeriod.BREAKFAST -> {
                    "завтрак — ${template.breakfast}"
                }

                TargetPeriod.LUNCH -> {
                    "обед — ${template.lunch}"
                }

                TargetPeriod.DINNER -> {
                    "ужин — ${template.dinner}"
                }

                TargetPeriod.SNACK -> {
                    "перекус — ${template.snack}"
                }

                TargetPeriod.DAY, TargetPeriod.UNSPECIFIED -> {
                    "завтрак — ${template.breakfast}; обед — ${template.lunch}; " +
                        "ужин — ${template.dinner}; перекус — ${template.snack}"
                }
            }
        return "${template.focus} Образец: $example. " +
            "Это пример структуры, а не обязательные блюда; целевые КБЖУ и бюджет важнее образца."
    }

    private fun template(goal: WeightGoal): Template =
        when (goal) {
            WeightGoal.LOSE_WEIGHT -> {
                Template(
                    focus = "Цель пользователя — снижение веса: сытные блюда с белком и овощами, умеренно крупы и масла.",
                    breakfast = "омлет с овощами",
                    lunch = "куриная грудка с гречкой и овощным салатом",
                    dinner = "запечённая рыба с тушёными овощами",
                    snack = "творог с ягодами",
                )
            }

            WeightGoal.MAINTAIN -> {
                Template(
                    focus = "Цель пользователя — поддержание веса: разнообразные сбалансированные блюда.",
                    breakfast = "овсяная каша с фруктом и орехами",
                    lunch = "суп и мясо с крупой",
                    dinner = "рыба или птица с овощами и гарниром",
                    snack = "йогурт с фруктом",
                )
            }

            WeightGoal.GAIN_WEIGHT -> {
                Template(
                    focus = "Цель пользователя — набор веса: плотные блюда с белком и сложными углеводами.",
                    breakfast = "каша на молоке и яйца",
                    lunch = "мясо с рисом, овощами и хлебом",
                    dinner = "макароны с курицей и сыром",
                    snack = "творог с бананом",
                )
            }
        }
}
