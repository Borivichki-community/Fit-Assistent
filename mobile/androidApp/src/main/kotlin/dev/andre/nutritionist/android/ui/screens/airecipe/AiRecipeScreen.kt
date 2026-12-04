package dev.andre.nutritionist.android.ui.screens.airecipe

import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import androidx.compose.runtime.remember
import androidx.compose.foundation.ScrollState
import dev.andre.nutritionist.domain.model.MealType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeUiState
import dev.andre.nutritionist.presentation.airecipe.AiRecipeUiState.Content
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton

private val ResultBackdrop = Color(0xA6000000)
private val ResultSheetBg: Color @Composable get() = AiPalette.sheet
private val ResultCardBg: Color @Composable get() = AiPalette.card
private val ResultMint: Color @Composable get() = AiPalette.accent
private val ResultMintEnd: Color @Composable get() = AiPalette.accentEnd
private val ResultOutline: Color @Composable get() = AiPalette.outline

@Composable
fun AiRecipeScreen(state: AiRecipeUiState, onReport: () -> Unit = {}, onEvent: (Ui) -> Unit) {
    val scrim = when (state.content) {
        is Content.Configuring -> Color(0xBF000000)
        is Content.Generating, is Content.Success, is Content.PlanSuccess, is Content.Error -> ResultBackdrop
    }
    Box(Modifier.fillMaxSize().background(scrim)) {
        when (val content = state.content) {
            is Content.Configuring -> AiRecipeConfiguringContent(
                state = content,
                onEvent = onEvent,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            is Content.Generating -> AiRecipeGeneratingContent(
                state = content,
                onCancel = { onEvent(Ui.CancelClicked) },
            )
            is Content.Success, is Content.PlanSuccess, is Content.Error -> AiRecipeResult(state, onEvent, onReport)
        }
    }
}

@Composable
private fun AiRecipeResult(state: AiRecipeUiState, onEvent: (Ui) -> Unit, onReport: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ResultSheetBg,
        contentColor = AiPalette.title,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AiPalette.roundButton)
                        .border(1.dp, ResultOutline, CircleShape)
                        .clickable(role = Role.Button) { onEvent(Ui.BackClicked) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FitIcons.ChevronLeft,
                        contentDescription = "Назад",
                        modifier = Modifier.size(18.dp),
                        tint = AiPalette.softText,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Генерация с ИИ",
                        color = AiPalette.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = state.slot,
                        color = ResultMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            when (val c = state.content) {
                is Content.Configuring, is Content.Generating -> Unit
                is Content.Success -> {
                    val cardShape = RoundedCornerShape(20.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ResultCardBg)
                            .border(1.dp, ResultOutline, cardShape)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        c.notice?.let { AiTemplateNotice(it) }
                        Text(
                            text = c.title,
                            color = AiPalette.title,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = c.badges,
                            color = ResultMint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (c.description.isNotBlank()) {
                            Text(
                                text = c.description,
                                color = AiPalette.muted,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                        }
                        c.macros.forEach { (label, fraction) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = label, color = AiPalette.text, fontSize = 12.sp)
                                LinearProgressIndicator(
                                    progress = { fraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = ResultMint,
                                    trackColor = AiPalette.track,
                                    strokeCap = StrokeCap.Round,
                                )
                            }
                        }
                        if (c.ingredients.isNotEmpty()) {
                            Text(
                                text = "Ингредиенты",
                                color = AiPalette.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            c.ingredients.forEach { ingredientLine ->
                                Text(
                                    text = "• $ingredientLine",
                                    color = AiPalette.softText,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                )
                            }
                        }
                        if (c.instructions.isNotBlank()) {
                            Text(
                                text = "Приготовление",
                                color = AiPalette.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = c.instructions,
                                color = AiPalette.softText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        }
                        AiSafetyNote(onReport)
                    }

                    val ctaShape = RoundedCornerShape(16.dp)
                    Button(
                        onClick = { onEvent(Ui.AddRecipeToDiaryClicked) },
                        enabled = c.enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .shadow(14.dp, ctaShape, ambientColor = ResultMint.copy(alpha = 0.3f), spotColor = ResultMint.copy(alpha = 0.3f))
                            .background(Brush.horizontalGradient(listOf(ResultMint, ResultMintEnd)), ctaShape),
                        shape = ctaShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = AiPalette.onAccent,
                        ),
                    ) {
                        Icon(FitIcons.Sparkle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(text = c.addLabel, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = { onEvent(Ui.RegenerateClicked) },
                        enabled = c.enabled,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Перегенерировать", color = AiPalette.text)
                    }
                }
                is Content.PlanSuccess -> {
                    if (c.days.size > 1) {
                        AiPlanDayTabs(c.days, c.selectedDay) { onEvent(Ui.PlanDayShown(it)) }
                    }
                    val dayScroll = remember(c.selectedDay) { ScrollState(0) }
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(dayScroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        c.notice?.let { AiTemplateNotice(it) }
                        c.days.getOrNull(c.selectedDay)?.let { day ->
                            val index = c.selectedDay
                            AiPlanDayCard(
                                index = index,
                                day = day,
                                enabled = !c.isBusy,
                                onRegenerate = { onEvent(Ui.PlanDayRegenerateClicked(index)) },
                                onRemove = { meal -> onEvent(Ui.PlanMealRemoved(index, meal)) },
                                onSlot = { type, meal -> onEvent(Ui.PlanSlotGenerateClicked(index, type, meal)) },
                            )
                        }
                        if (c.selectedDay < c.days.lastIndex) {
                            TextButton(
                                onClick = { onEvent(Ui.PlanDayShown(c.selectedDay + 1)) },
                                modifier = Modifier.fillMaxWidth().testTag("ai_plan_next_day"),
                            ) { Text("Следующий день", color = ResultMint, fontWeight = FontWeight.Bold) }
                        }
                        AiSafetyNote(onReport)
                    }
                    Button(
                        onClick = { onEvent(Ui.AddPlanToDiaryClicked) },
                        enabled = c.canAdd,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_plan_add"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ResultMint,
                            contentColor = AiPalette.onAccent,
                        ),
                    ) {
                        Text(c.addLabel, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = { onEvent(Ui.RegenerateClicked) },
                        enabled = !c.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ResultMint.copy(alpha = 0.35f)),
                    ) {
                        Icon(FitIcons.Sparkle, contentDescription = null, tint = ResultMint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Перегенерировать всё", color = ResultMint, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { onEvent(Ui.NewMenuClicked) },
                        enabled = !c.isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("ai_plan_new"),
                    ) {
                        Text("Новое меню", color = AiPalette.muted)
                    }
                    c.slotSheet?.let { AiSlotRequestDialog(it, onEvent) }
                }
                is Content.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(ResultCardBg)
                            .border(1.dp, ResultOutline, RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = c.message,
                            color = AiPalette.error,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                        Button(
                            onClick = { onEvent(Ui.GenerateClicked) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ResultMint,
                                contentColor = AiPalette.onAccent,
                            ),
                        ) {
                            Text("Повторить", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** Что ответ составлен ИИ и не заменяет врача; пожаловаться можно, не выходя из приложения. */
@Composable
private fun AiSafetyNote(onReport: () -> Unit) {
    Column {
        Text(
            text = stringResource(R.string.ai_safety_note),
            color = AiPalette.muted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
        TextButton(onClick = onReport, modifier = Modifier.testTag("ai_report")) {
            Text(stringResource(R.string.ai_report), color = AiPalette.muted, fontSize = 12.sp)
        }
    }
}

/** Предупреждение, что результат собран без ИИ. */
@Composable
private fun AiTemplateNotice(text: String) {
    val shape = RoundedCornerShape(14.dp)
    Text(
        text = text,
        color = AiPalette.noticeText,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AiPalette.noticeSurface)
            .border(1.dp, AiPalette.noticeOutline, shape)
            .padding(12.dp)
            .testTag("ai_template_notice"),
    )
}

@Composable
private fun AiPlanDayTabs(days: List<AiRecipeUiState.PlanDay>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        days.forEachIndexed { index, day ->
            val shape = RoundedCornerShape(12.dp)
            val active = index == selected
            Text(
                day.chip,
                color = if (active) AiPalette.onAccent else AiPalette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(shape)
                    .background(if (active) ResultMint else ResultCardBg)
                    .border(1.dp, ResultOutline, shape)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("ai_plan_day_$index"),
            )
        }
    }
}

@Composable
private fun AiPlanDayCard(
    index: Int,
    day: AiRecipeUiState.PlanDay,
    enabled: Boolean,
    onRegenerate: () -> Unit,
    onRemove: (Int) -> Unit,
    onSlot: (MealType, Int?) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ResultCardBg)
            .border(1.dp, ResultOutline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.label,
                color = ResultMint,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRegenerate,
                enabled = enabled,
                modifier = Modifier.testTag("ai_plan_replace_$index"),
            ) {
                Text(if (day.isRegenerating) "Подбираем…" else "Заменить день", color = ResultMint, fontSize = 12.sp)
            }
        }
        // Каждый приём пищи отдельно: блюдо можно заменить, убрать или оставить слот пустым.
        day.slots.forEach { slot ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(slot.title, color = AiPalette.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (slot.meals.isEmpty()) {
                    TextButton(
                        onClick = { onSlot(slot.type, null) },
                        enabled = enabled,
                        modifier = Modifier.testTag("ai_plan_fill_${index}_${slot.type.name}"),
                    ) { Text("Подобрать", color = ResultMint, fontSize = 12.sp) }
                }
            }
            if (slot.meals.isEmpty()) Text("Пусто — в этот слот ничего не добавится", color = AiPalette.muted, fontSize = 12.sp)
            slot.meals.forEach { meal ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(6.dp).background(ResultMint, CircleShape))
                    Text(meal.label, color = AiPalette.title, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { onSlot(slot.type, meal.index) },
                        enabled = enabled,
                        modifier = Modifier.testTag("ai_plan_swap_${index}_${meal.index}"),
                    ) { Text("Другое", color = ResultMint, fontSize = 12.sp) }
                    IconButton(
                        onClick = { onRemove(meal.index) },
                        enabled = enabled,
                        modifier = Modifier.testTag("ai_plan_remove_${index}_${meal.index}"),
                    ) {
                        Icon(FitIcons.Close, contentDescription = "Убрать блюдо", tint = AiPalette.muted, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}
