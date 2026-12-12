package dev.andre.nutritionist.domain.settings

import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage { SYSTEM, RUSSIAN, ENGLISH }

/**
 * Локальные настройки приложения на этом устройстве.
 * Секреты и токены здесь не хранятся.
 */
data class AppSettings(
    /** Планы, отмеченные к показу в дневнике, в порядке добавления. */
    val shownMealPlanIds: List<MealPlanTemplateId> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    /** Приёмы пищи, о которых нужно напоминать. */
    val mealReminders: Set<MealType> = emptySet(),
    /** Присылать ли системные уведомления о приглашениях тренера и ошибках синхронизации. */
    val systemAlertsEnabled: Boolean = true,
    /** Ключи уведомлений, о которых система уже сообщала, чтобы не повторяться. */
    val announcedNotificationKeys: Set<String> = emptySet(),
    /** Время самого нового просмотренного события входящих, по идентификатору пользователя. */
    val inboxSeenAt: Map<String, Long> = emptyMap(),
    /** Системный запрос разрешения на уведомления уже показывали: повторно после входа не спрашиваем. */
    val notificationPermissionAsked: Boolean = false,
    /** Видимость своего профиля, чтобы настройки показывали и меняли её без связи. */
    val profileVisibility: SavedVisibility? = null,
    /** Гирлянда при запуске и снег в новогодний сезон. */
    val festiveEffectsEnabled: Boolean = true,
    /** Анонимная статистика и отчёты о сбоях в Firebase: имена экранов и вызовов, без содержимого записей. */
    val telemetryEnabled: Boolean = true,
    /** Человек уже решил, отправлять ли статистику; до этого ничего не уходит. */
    val telemetryAsked: Boolean = false,
    /** Редакция документов, принятая пользователем и записанная на сервере, по идентификатору пользователя. */
    val acceptedLegal: Map<String, String> = emptyMap(),
    /** Возраст из анкеты по пользователям: в профиле на сервере он не хранится, а анкета должна его подставлять. */
    val ages: Map<String, String> = emptyMap(),
    /** Принятое на устройстве, но ещё не отправленное. */
    val pendingLegal: Map<String, String> = emptyMap(),
    /** Редакция, принятая на экране регистрации до появления аккаунта. */
    val signUpLegal: String? = null,
    /** Чёрные списки вошедших на этом устройстве: «владелец|заблокированный». */
    val blockedUsers: Set<String> = emptySet(),
    /** Последнее время отдыха между подходами по карточкам упражнений, секунды. */
    val exerciseRestSeconds: Map<String, Int> = emptyMap(),
)

/** [isPending] — изменение ещё не отправлено на сервер. */
data class SavedVisibility(
    val userId: UserId,
    val isOpen: Boolean,
    val followersCount: Long,
    val isPending: Boolean = false,
)
