package dev.andre.nutritionist.di

import dev.andre.nutritionist.data.local.dao.OwnedFavoriteProductDao
import dev.andre.nutritionist.data.local.dao.OwnedSavedRecipeDao
import org.koin.core.scope.Scope
import kotlinx.coroutines.withTimeoutOrNull
import dev.andre.nutritionist.domain.notification.InboxIndicator
import dev.andre.nutritionist.domain.usecase.GetInboxUseCase
import dev.andre.nutritionist.presentation.inbox.InboxBadgeViewModel
import dev.andre.nutritionist.presentation.inbox.InboxCommandsFlowHandler
import dev.andre.nutritionist.presentation.inbox.InboxUiStateMapper
import dev.andre.nutritionist.presentation.inbox.InboxUpdate
import dev.andre.nutritionist.presentation.inbox.InboxViewModel
import kotlinx.coroutines.flow.first
import dev.andre.nutritionist.data.repository.PhotoRepositoryImpl
import dev.andre.nutritionist.domain.repository.PhotoRepository
import dev.andre.nutritionist.presentation.photo.PhotoCommandsFlowHandler
import dev.andre.nutritionist.presentation.photo.PhotoUiStateMapper
import dev.andre.nutritionist.presentation.photo.PhotoUpdate
import dev.andre.nutritionist.presentation.photo.PhotoViewModel
import dev.andre.nutritionist.presentation.settings.SettingsViewModel
import dev.andre.nutritionist.presentation.settings.SettingsUpdate
import dev.andre.nutritionist.presentation.settings.SettingsUiStateMapper
import dev.andre.nutritionist.presentation.settings.SettingsCommandsFlowHandler
import dev.andre.nutritionist.presentation.publications.MyPublicationsViewModel
import dev.andre.nutritionist.presentation.publications.MyPublicationsUpdate
import dev.andre.nutritionist.presentation.publications.MyPublicationsUiStateMapper
import dev.andre.nutritionist.presentation.publications.MyPublicationsCommandsFlowHandler
import dev.andre.nutritionist.presentation.publications.AuthorPageViewModel
import dev.andre.nutritionist.presentation.publications.AuthorPageUpdate
import dev.andre.nutritionist.presentation.publications.AuthorPageUiStateMapper
import dev.andre.nutritionist.presentation.publications.AuthorPageCommandsFlowHandler
import dev.andre.nutritionist.presentation.notifications.NotificationsViewModel
import dev.andre.nutritionist.presentation.notifications.NotificationsUpdate
import dev.andre.nutritionist.presentation.notifications.NotificationsUiStateMapper
import dev.andre.nutritionist.presentation.notifications.NotificationsCommandsFlowHandler
import dev.andre.nutritionist.domain.usecase.GetPublicationsUseCase
import dev.andre.nutritionist.domain.usecase.GetNotificationsUseCase
import dev.andre.nutritionist.domain.usecase.BuildDiaryReportUseCase
import dev.andre.nutritionist.domain.usecase.CopyFromAuthorUseCase
import dev.andre.nutritionist.domain.repository.LocalCacheRepository
import dev.andre.nutritionist.data.repository.LocalCacheRepositoryImpl
import dev.andre.nutritionist.data.local.AppDatabase
import dev.andre.nutritionist.data.local.DatabaseBuilder
import dev.andre.nutritionist.data.local.DiaryInitialSeeder
import dev.andre.nutritionist.data.local.RoomDiaryInitialSeeder
import dev.andre.nutritionist.data.local.dao.FavoriteProductDao
import dev.andre.nutritionist.data.local.dao.LocalMealPlanDao
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.dao.ProfileDao
import dev.andre.nutritionist.data.local.dao.SavedRecipeDao
import dev.andre.nutritionist.data.repository.CatalogRepositoryImpl
import dev.andre.nutritionist.data.repository.CatalogSearchHistoryRepositoryImpl
import dev.andre.nutritionist.data.repository.CoachingRepositoryImpl
import dev.andre.nutritionist.data.repository.DiaryRepositoryImpl
import dev.andre.nutritionist.data.repository.MealPlanRepositoryImpl
import dev.andre.nutritionist.data.repository.ProfileRepositoryImpl
import dev.andre.nutritionist.data.repository.RecipeCatalogRepositoryImpl
import dev.andre.nutritionist.data.repository.RecipePricer
import kotlinx.coroutines.flow.firstOrNull
import dev.andre.nutritionist.data.repository.RecipeRepositoryImpl
import dev.andre.nutritionist.data.repository.SocialRepositoryImpl
import dev.andre.nutritionist.data.repository.SafetyRepositoryImpl
import dev.andre.nutritionist.domain.repository.SafetyRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.repository.CatalogSearchHistoryRepository
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.CoachingRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.usecase.ApplyMealPlanDayToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuUseCase
import dev.andre.nutritionist.domain.usecase.GetNutritionAnalyticsUseCase
import dev.andre.nutritionist.domain.usecase.GetStatisticsUseCase
import dev.andre.nutritionist.presentation.statistics.StatisticsCommandsFlowHandler
import dev.andre.nutritionist.presentation.statistics.StatisticsUiStateMapper
import dev.andre.nutritionist.presentation.statistics.StatisticsUpdate
import dev.andre.nutritionist.presentation.statistics.StatisticsViewModel
import dev.andre.nutritionist.domain.usecase.LogRecipeToDiaryUseCase
import dev.andre.nutritionist.presentation.addmeal.AddMealCommandsFlowHandler
import dev.andre.nutritionist.presentation.addmeal.AddMealUiStateMapper
import dev.andre.nutritionist.presentation.addmeal.AddMealUpdate
import dev.andre.nutritionist.presentation.addmeal.AddMealViewModel
import dev.andre.nutritionist.presentation.airecipe.MenuCommandsFlowHandler
import dev.andre.nutritionist.presentation.airecipe.MenuUiStateMapper
import dev.andre.nutritionist.presentation.airecipe.MenuUpdate
import dev.andre.nutritionist.presentation.airecipe.MenuViewModel
import dev.andre.nutritionist.presentation.catalog.CatalogSearchCommandsFlowHandler
import dev.andre.nutritionist.presentation.catalog.CatalogSearchUiStateMapper
import dev.andre.nutritionist.presentation.catalog.CatalogSearchUpdate
import dev.andre.nutritionist.presentation.catalog.CatalogSearchViewModel
import dev.andre.nutritionist.presentation.coaching.CoachStudentsCommandsFlowHandler
import dev.andre.nutritionist.presentation.coaching.CoachStudentsUiStateMapper
import dev.andre.nutritionist.presentation.coaching.CoachStudentsUpdate
import dev.andre.nutritionist.presentation.coaching.CoachStudentsViewModel
import dev.andre.nutritionist.presentation.coaching.StudentCoachingCommandsFlowHandler
import dev.andre.nutritionist.presentation.coaching.StudentCoachingUiStateMapper
import dev.andre.nutritionist.presentation.coaching.StudentCoachingUpdate
import dev.andre.nutritionist.presentation.coaching.StudentCoachingViewModel
import dev.andre.nutritionist.presentation.dashboard.DiaryCommandsFlowHandler
import dev.andre.nutritionist.presentation.dashboard.DiaryUiStateMapper
import dev.andre.nutritionist.presentation.dashboard.DiaryUpdate
import dev.andre.nutritionist.presentation.dashboard.DiaryViewModel
import dev.andre.nutritionist.presentation.mealplans.MealPlansCommandsFlowHandler
import dev.andre.nutritionist.presentation.mealplans.MealPlansUiStateMapper
import dev.andre.nutritionist.presentation.mealplans.MealPlansUpdate
import dev.andre.nutritionist.presentation.mealplans.MealPlansViewModel
import dev.andre.nutritionist.presentation.profile.ProfileCommandsFlowHandler
import dev.andre.nutritionist.presentation.profile.ProfileUiStateMapper
import dev.andre.nutritionist.presentation.profile.ProfileUpdate
import dev.andre.nutritionist.presentation.profile.ProfileViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUpdate
import dev.andre.nutritionist.presentation.publications.AuthorBadgeCommandsFlowHandler
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiStateMapper
import dev.andre.nutritionist.presentation.publications.AuthorBadgeViewModel
import dev.andre.nutritionist.data.repository.AuthorStatusRepositoryImpl
import dev.andre.nutritionist.domain.repository.AuthorStatusRepository
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.data.repository.ErrorReportRepositoryImpl
import dev.andre.nutritionist.data.repository.CardMarkRepositoryImpl
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.presentation.report.ReportProblemUpdate
import dev.andre.nutritionist.presentation.report.ReportProblemCommandsFlowHandler
import dev.andre.nutritionist.presentation.report.ReportProblemViewModel

val domainModule: Module = module {
    factory {
        BuildDiaryReportUseCase(
            diaryRepository = get(),
            profileRepository = get(),
            dispatchers = get(),
            exercises = getOrNull(),
            progress = getOrNull(),
        )
    }
    factory {
        GetNotificationsUseCase(
            coachingRepository = get(),
            diaryRepository = get(),
            socialRepository = get(),
            dispatchers = get(),
        )
    }
    factory { GetPublicationsUseCase(recipeCatalogRepository = get(), catalogRepository = get(), dispatchers = get()) }
    factory {
        CopyFromAuthorUseCase(
            socialRepository = get(),
            recipeCatalogRepository = get(),
            recipeRepository = get(),
            catalogRepository = get(),
            dispatchers = get(),
            cardMarks = getOrNull(),
        )
    }
    factory { LogRecipeToDiaryUseCase(diaryRepository = get(), dispatchers = get()) }
    factory { ApplyMealPlanDayToDiaryUseCase(diaryRepository = get(), dispatchers = get(), exercises = getOrNull()) }
    factory {
        GenerateBudgetMenuUseCase(
            recipeRepository = get(),
            catalogRepository = get(),
            dispatchers = get(),
        )
    }
    factory {
        GetStatisticsUseCase(
            diaryRepository = get(),
            profileRepository = get(),
            dispatchers = get(),
        )
    }
    factory {
        GetNutritionAnalyticsUseCase(
            diaryRepository = get(),
            profileRepository = get(),
            dispatchers = get(),
        )
    }
}

val localDataModule: Module = module {
    single<AppDatabase> { get<DatabaseBuilder<AppDatabase>>().build() }
    single<ProfileDao> { get<AppDatabase>().profileDao() }
    single<MealRecordDao> { get<AppDatabase>().mealRecordDao() }
    single<LocalRecipeDao> { get<AppDatabase>().localRecipeDao() }
    single<LocalMealPlanDao> { get<AppDatabase>().localMealPlanDao() }
    single<dev.andre.nutritionist.data.local.dao.AssignedPlanDao> { get<AppDatabase>().assignedPlanDao() }
    single<dev.andre.nutritionist.domain.repository.CoachPlanRepository> {
        dev.andre.nutritionist.data.repository.CoachPlanRepositoryImpl(dao = get(), remote = get(), dispatchers = get())
    }
    factory {
        dev.andre.nutritionist.domain.usecase.ApplyAssignedPlanDayUseCase(applyDay = get(), coachPlans = get())
    }
    factory {
        dev.andre.nutritionist.domain.usecase.ReplaceWithOwnCopyUseCase(
            catalogRepository = get(),
            mealPlanRepository = get(),
            dispatchers = get(),
            cardMarks = getOrNull(),
            recipeRepository = get(),
        )
    }
    single<FavoriteProductDao> { OwnedFavoriteProductDao(get<AppDatabase>().favoriteProductRoomDao(), sessionUser()) }
    single<dev.andre.nutritionist.data.local.dao.DeviceProductDao> { get<AppDatabase>().deviceProductDao() }
    single<SavedRecipeDao> { OwnedSavedRecipeDao(get<AppDatabase>().savedRecipeRoomDao(), sessionUser()) }
    single<dev.andre.nutritionist.data.local.dao.ProgressDao> { get<AppDatabase>().progressDao() }
    single<dev.andre.nutritionist.data.local.dao.ExerciseDao> { get<AppDatabase>().exerciseDao() }
    single<dev.andre.nutritionist.data.local.dao.ExerciseCardDao> { get<AppDatabase>().exerciseCardDao() }
    single<dev.andre.nutritionist.data.local.dao.CoachCoverDao> { get<AppDatabase>().coachCoverDao() }
    single<dev.andre.nutritionist.domain.repository.ExerciseCardRepository> {
        dev.andre.nutritionist.data.repository.ExerciseCardRepositoryImpl(
            dao = get(),
            remote = get(),
            dispatchers = get(),
            userIdProvider = sessionUser(),
            syncScheduler = getOrNull(),
        )
    }
    single<dev.andre.nutritionist.domain.repository.ExerciseRepository> {
        // Пока тренер в дневнике клиента, тренировки читаются и правятся в дневнике клиента.
        dev.andre.nutritionist.data.repository.TargetAwareExerciseRepository(
            own = dev.andre.nutritionist.data.repository.ExerciseRepositoryImpl(
                dao = get(),
                dispatchers = get(),
                userIdProvider = getOrNull() ?: UserIdProvider { null },
                remote = getOrNull(),
                syncScheduler = getOrNull(),
            ),
            target = get(),
            remote = getOrNull(),
        )
    }
    single<DiaryInitialSeeder> {
        RoomDiaryInitialSeeder(mealRecordDao = get(), dispatchers = get(), userIdProvider = get())
    }
}

val dataModule: Module = module {
    single<CatalogSearchHistoryRepository> {
        CatalogSearchHistoryRepositoryImpl(get<AppDatabase>().catalogSearchHistoryDao())
    }
    single<ProfileRepository> {
        ProfileRepositoryImpl(
            dao = get(),
            remoteDataSource = get(),
            dispatchers = get(),
            syncScheduler = getOrNull(),
        )
    }
    single { dev.andre.nutritionist.domain.coaching.DiaryWriteTarget() }
    single<DiaryRepository> {
        dev.andre.nutritionist.data.repository.TargetAwareDiaryRepository(
            own = DiaryRepositoryImpl(
                dao = get(),
                remoteDataSource = get(),
                dispatchers = get(),
                userIdProvider = get(),
                syncScheduler = getOrNull(),
            ),
            target = get(),
            clientDiary = getOrNull(),
        )
    }
    single<CatalogRepository> {
        CatalogRepositoryImpl(
            remoteDataSource = get(),
            favoriteProductDao = get(),
            dispatchers = get(),
            cardMarks = getOrNull(),
            deviceProductDao = get(),
            userIdProvider = getOrNull(),
            syncScheduler = getOrNull(),
            hiddenAuthors = { getOrNull<SafetyRepository>()?.savedBlockedUsers().orEmpty() },
        )
    }
    single<RecipeRepository> {
        RecipeRepositoryImpl(
            remoteDataSource = get(),
            savedRecipeDao = get(),
            dispatchers = get(),
            cardMarks = getOrNull(),
        )
    }
    single<RecipeCatalogRepository> {
        RecipeCatalogRepositoryImpl(
            localRecipeDao = get(),
            remoteDataSource = get(),
            dispatchers = get(),
            syncScheduler = getOrNull(),
            userIdProvider = sessionUser(),
            pricer = RecipePricer(
                prices = { ids, region -> get<CatalogRepository>().getAveragePriceItems(ids, region) },
                region = {
                    sessionUser().getUserId()
                        ?.let { get<ProfileRepository>().observeProfile(it).firstOrNull() }
                        ?.regionId
                },
            ),
        )
    }
    // Появляется там, где платформа даёт очередь и клиента отметок.
    single<CardMarkRepository> {
        CardMarkRepositoryImpl(outbox = get(), client = get(), dispatchers = get(), syncScheduler = getOrNull())
    }
    single<dev.andre.nutritionist.domain.repository.ProgressRepository> {
        dev.andre.nutritionist.data.repository.ProgressRepositoryImpl(
            dao = get(),
            client = get(),
            dispatchers = get(),
            syncScheduler = getOrNull(),
        )
    }
    single<dev.andre.nutritionist.domain.repository.ProgressPhotoRepository> {
        dev.andre.nutritionist.data.repository.ProgressPhotoRepositoryImpl(
            client = get(),
            dispatchers = get(),
            queue = getOrNull(),
            cache = getOrNull(),
            userIdProvider = getOrNull(),
            syncScheduler = getOrNull(),
        )
    }
    single<MealPlanRepository> {
        MealPlanRepositoryImpl(
            localMealPlanDao = get(),
            remoteDataSource = get(),
            dispatchers = get(),
            syncScheduler = getOrNull(),
            settings = getOrNull(),
        )
    }
    single<AuthorStatusRepository> { AuthorStatusRepositoryImpl(client = get(), dispatchers = get()) }
    single<SafetyRepository> {
        SafetyRepositoryImpl(client = get(), settings = get(), userIdProvider = sessionUser(), dispatchers = get())
    }
    factory { dev.andre.nutritionist.presentation.legal.LegalUpdate() }
    factory { dev.andre.nutritionist.presentation.legal.LegalCommandsFlowHandler(safety = get(), settings = get()) }
    factory { dev.andre.nutritionist.presentation.legal.LegalUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.legal.LegalViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.blocked.BlockedUpdate() }
    factory { dev.andre.nutritionist.presentation.blocked.BlockedCommandsFlowHandler(safety = get(), social = get()) }
    factory { dev.andre.nutritionist.presentation.blocked.BlockedUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.blocked.BlockedViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    single<SocialRepository> {
        SocialRepositoryImpl(
            client = get(),
            dispatchers = get(),
            settings = getOrNull(),
            userIdProvider = getOrNull(),
            syncScheduler = getOrNull(),
        )
    }
    single<PhotoRepository> {
        PhotoRepositoryImpl(
            client = get(),
            cache = get(),
            favoriteProductDao = get(),
            localRecipeDao = get(),
            savedRecipeDao = get(),
            dispatchers = get(),
            avatars = get(),
            syncScheduler = getOrNull(),
            pendingPhotos = getOrNull(),
            deviceProductDao = get(),
            exerciseCardDao = getOrNull(),
        )
    }
    single<LocalCacheRepository> {
        val database = get<AppDatabase>()
        LocalCacheRepositoryImpl(
            searchHistoryDao = database.catalogSearchHistoryDao(),
            progressDao = database.progressDao(),
            localRecipeDao = database.localRecipeDao(),
            localMealPlanDao = database.localMealPlanDao(),
            assignedPlanDao = database.assignedPlanDao(),
            dispatchers = get(),
            platformCache = getOrNull(),
            deviceProductDao = database.deviceProductDao(),
        )
    }
    single { InboxIndicator(coachingRepository = get(), settingsRepository = get()) }
    single<dev.andre.nutritionist.domain.repository.InboxCache> {
        dev.andre.nutritionist.data.repository.InboxCacheImpl(dao = get<AppDatabase>().inboxEventDao(), dispatchers = get())
    }
    factory {
        GetInboxUseCase(
            coachingRepository = get(),
            socialRepository = get(),
            settingsRepository = get(),
            cache = get(),
            dispatchers = get(),
        )
    }
    single<CoachingRepository> {
        CoachingRepositoryImpl(
            remoteDataSource = get(),
            coaching = get(),
            dispatchers = get(),
            linkCache = getOrNull(),
            userIdProvider = getOrNull(),
            dayNoteCache = getOrNull(),
        )
    }
}

val presentationModule: Module = module {
    factory { PhotoUpdate() }
    factory {
        PhotoCommandsFlowHandler(photoRepository = get(), photoProcessor = get(), socialRepository = get())
    }
    factory { PhotoUiStateMapper() }
    factory { PhotoViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { StatisticsUpdate() }
    factory {
        val indicator = get<InboxIndicator>()
        StatisticsCommandsFlowHandler(
            getStatistics = get(),
            hasNotifications = { userId ->
                // Статистика не ждёт сервер ради точки на колокольчике.
                withTimeoutOrNull(2_000L) { indicator.refreshIfStale(userId) }
                indicator.hasUnread(userId).first()
            },
        )
    }
    factory { StatisticsUiStateMapper() }
    factory { StatisticsViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { SettingsUpdate() }
    factory {
        SettingsCommandsFlowHandler(
            settingsRepository = get(),
            profileRepository = get(),
            catalogRepository = get(),
            socialRepository = get(),
            localCacheRepository = get(),
            buildDiaryReport = get(),
            errorReports = getOrNull(),
        )
    }
    factory { SettingsUiStateMapper() }
    factory { SettingsViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { InboxUpdate() }
    factory { InboxCommandsFlowHandler(getInbox = get(), coachingRepository = get(), indicator = get(), cache = get()) }
    factory { InboxUiStateMapper() }
    factory { InboxViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }
    factory { InboxBadgeViewModel(indicator = get()) }

    factory { NotificationsUpdate() }
    factory {
        NotificationsCommandsFlowHandler(
            getNotifications = get(),
            coachingRepository = get(),
            diaryRepository = get(),
            settingsRepository = get(),
            reminderScheduler = get(),
        )
    }
    factory { NotificationsUiStateMapper() }
    factory { NotificationsViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { MyPublicationsUpdate() }
    factory {
        MyPublicationsCommandsFlowHandler(
            authorStatusRepository = getOrNull(),
            getPublications = get(),
            recipeCatalogRepository = get(),
            catalogRepository = get(),
        )
    }
    factory { MyPublicationsUiStateMapper() }
    factory { MyPublicationsViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { AuthorPageUpdate() }
    factory {
        AuthorPageCommandsFlowHandler(
            socialRepository = get(),
            getPublications = get(),
            copyFromAuthor = get(),
            profileRepository = get(),
            userIdProvider = getOrNull() ?: UserIdProvider { null },
            safety = getOrNull(),
            covers = getOrNull(),
        )
    }
    factory { AuthorPageUiStateMapper() }
    factory { AuthorPageViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    single<ErrorReportRepository> {
        ErrorReportRepositoryImpl(
            outbox = get(),
            client = get(),
            device = get(),
            dispatchers = get(),
            syncScheduler = getOrNull(),
        )
    }
    factory { ReportProblemUpdate() }
    factory { ReportProblemCommandsFlowHandler(reports = get()) }
    factory { ReportProblemViewModel(update = get(), commandsFlowHandler = get()) }

    factory { AuthorBadgeUpdate() }
    factory { AuthorBadgeCommandsFlowHandler(socialRepository = get()) }
    factory { AuthorBadgeUiStateMapper() }
    factory { AuthorBadgeViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { ProfileUpdate() }
    factory { ProfileCommandsFlowHandler(profileRepository = get(), dispatchers = get(), social = get()) }
    factory { ProfileUiStateMapper() }
    factory { ProfileViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { CatalogSearchUpdate() }
    factory { CatalogSearchCommandsFlowHandler(catalogRepository = get(), dispatchers = get()) }
    factory { CatalogSearchUiStateMapper() }
    factory {
        CatalogSearchViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { MenuUpdate() }
    factory { MenuCommandsFlowHandler(generateBudgetMenuUseCase = get(), dispatchers = get()) }
    factory { MenuUiStateMapper() }
    factory { MenuViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { DiaryUpdate() }
    factory {
        DiaryCommandsFlowHandler(
            exerciseRepository = getOrNull(),
            diaryRepository = get(),
            dispatchers = get(),
            profileRepository = getOrNull(),
            userIdProvider = { getOrNull<UserIdProvider>()?.getUserId() },
            diaryInitialSeeder = getOrNull(),
            catalogRepository = getOrNull(),
            recipeRepository = getOrNull(),
            recipeCatalogRepository = getOrNull(),
            mealPlanRepository = getOrNull(),
            settingsRepository = getOrNull(),
            applyPlanDay = get(),
        )
    }
    factory { DiaryUiStateMapper() }
    factory { DiaryViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }

    factory { dev.andre.nutritionist.presentation.airecipe.AiRecipeUpdate() }
    factory {
        dev.andre.nutritionist.presentation.airecipe.AiRecipeCommandsFlowHandler(
            generate = get(),
            catalog = get(),
            logRecipe = get(),
            profileRepository = getOrNull(),
            userIdProvider = getOrNull(),
            recipeCatalog = getOrNull(),
            mealPlans = getOrNull(),
            drafts = getOrNull(),
            savedRecipes = getOrNull(),
            diary = getOrNull(),
            writeTarget = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.airecipe.AiRecipeUiStateMapper() }
    factory { params -> dev.andre.nutritionist.presentation.airecipe.AiRecipeViewModel(params.get(), get(), get(), get()) }

    factory { AddMealUpdate() }
    factory { AddMealCommandsFlowHandler() }
    factory { AddMealUiStateMapper() }
    factory {
        AddMealViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.catalog.CatalogUpdate() }
    factory {
        dev.andre.nutritionist.presentation.catalog.CatalogCommandsFlowHandler(
            catalogRepository = get(),
            recipeCatalogRepository = get(),
            recipeRepository = get(),
            profileRepository = get(),
            connectivityObserver = get(),
            userIdProvider = getOrNull() ?: UserIdProvider { null },
            dispatchers = get(),
            historyRepository = get(),
            socialRepository = getOrNull(),
            diaryRepository = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.catalog.CatalogUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.catalog.CatalogViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase(get()) }
    factory { dev.andre.nutritionist.presentation.productdetail.ProductDetailUpdate() }
    factory {
        dev.andre.nutritionist.presentation.productdetail.ProductDetailCommandsFlowHandler(
            catalogRepository = get(),
            diaryRepository = get(),
            profileRepository = get(),
            userIdProvider = getOrNull() ?: UserIdProvider { null },
            dispatchers = get(),
            placeFoodInMealPlans = get(),
            replaceWithOwnCopy = get(),
            photoRepository = getOrNull(),
            writeTarget = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.productdetail.ProductDetailViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUpdate() }
    factory {
        dev.andre.nutritionist.presentation.recipedetail.RecipeDetailCommandsFlowHandler(
            recipeCatalogRepository = get(),
            recipeRepository = get(),
            catalogRepository = get(),
            diaryRepository = get(),
            profileRepository = get(),
            logRecipeToDiaryUseCase = get(),
            userIdProvider = getOrNull() ?: UserIdProvider { null },
            dispatchers = get(),
            placeFoodInMealPlans = get(),
            replaceWithOwnCopy = get(),
            photoRepository = getOrNull(),
            writeTarget = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.recipedetail.RecipeDetailViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { CoachStudentsUpdate() }
    factory {
        CoachStudentsCommandsFlowHandler(
            coachingRepository = get(),
            dispatchers = get(),
            diaryRepository = get(),
            socialRepository = get(),
            coachPlans = get(),
        )
    }
    factory { CoachStudentsUiStateMapper() }
    factory {
        CoachStudentsViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { StudentCoachingUpdate() }
    factory {
        StudentCoachingCommandsFlowHandler(
            coachingRepository = get(),
            socialRepository = get(),
            dispatchers = get(),
        )
    }
    factory { StudentCoachingUiStateMapper() }
    factory { dev.andre.nutritionist.presentation.assignedplans.AssignedPlansUpdate() }
    factory {
        dev.andre.nutritionist.presentation.assignedplans.AssignedPlansCommandsFlowHandler(
            coachPlans = get(),
            coachingRepository = get(),
            socialRepository = get(),
            applyDay = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.assignedplans.AssignedPlansUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.assignedplans.AssignedPlansViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory {
        StudentCoachingViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.coaching.ClientDiaryUpdate() }
    factory {
        dev.andre.nutritionist.presentation.coaching.ClientDiaryCommandsFlowHandler(
            coachingRepository = get(),
            coachPlans = get(),
            mealPlanRepository = get(),
            diaryRepository = get(),
            socialRepository = get(),
            dispatchers = get(),
            workouts = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.coaching.ClientDiaryUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.coaching.ClientDiaryViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.progress.ProgressUpdate() }
    factory { dev.andre.nutritionist.presentation.progress.ProgressCommandsFlowHandler(repository = get()) }
    factory { dev.andre.nutritionist.presentation.progress.ProgressUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.progress.ProgressViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.daynote.CoachNotesUpdate() }
    factory {
        dev.andre.nutritionist.presentation.daynote.CoachNotesCommandsFlowHandler(
            coachingRepository = get(),
            socialRepository = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.daynote.CoachNotesUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.daynote.CoachNotesViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosUpdate() }
    factory {
        dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosCommandsFlowHandler(
            repository = get(),
            processor = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.progressphotos.ProgressPhotosViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.subscriptions.SubscriptionsUpdate() }
    factory { dev.andre.nutritionist.presentation.subscriptions.SubscriptionsCommandsFlowHandler(social = get()) }
    factory { dev.andre.nutritionist.presentation.subscriptions.SubscriptionsUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.subscriptions.SubscriptionsViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.exercises.ExerciseCatalogUpdate() }
    factory {
        dev.andre.nutritionist.presentation.exercises.ExerciseCatalogCommandsFlowHandler(
            cards = get(),
            placeInPlans = getOrNull(),
            userIdProvider = sessionUser(),
            exercises = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.exercises.ExerciseCatalogUiStateMapper(userIdProvider = sessionUser()) }
    factory {
        dev.andre.nutritionist.presentation.exercises.ExerciseCatalogViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.exercises.ExerciseDetailUpdate() }
    factory {
        dev.andre.nutritionist.presentation.exercises.ExerciseDetailCommandsFlowHandler(
            cards = get(),
            exercises = get(),
            profiles = get(),
            userIdProvider = sessionUser(),
            placeInPlans = getOrNull(),
            settings = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.exercises.ExerciseDetailUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.exercises.ExerciseDetailViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.coaching.ClientAnalyticsUpdate() }
    factory {
        dev.andre.nutritionist.presentation.coaching.ClientAnalyticsCommandsFlowHandler(
            coaching = get(),
            diary = get(),
            workouts = getOrNull(),
            progress = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.coaching.ClientAnalyticsUiStateMapper() }
    factory { dev.andre.nutritionist.presentation.coaching.ClientAnalyticsViewModel(update = get(), commandsFlowHandler = get(), uiStateMapper = get()) }
    factory { dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsUpdate() }
    factory { dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsCommandsFlowHandler(exercises = get(), cards = getOrNull()) }
    factory { dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.statistics.WorkoutStatisticsViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.activity.ActivityUpdate() }
    factory {
        dev.andre.nutritionist.presentation.activity.ActivityCommandsFlowHandler(
            exercises = get(),
            health = getOrNull(),
            cards = getOrNull(),
            profiles = getOrNull(),
            userIdProvider = sessionUser(),
        )
    }
    factory { dev.andre.nutritionist.presentation.activity.ActivityUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.activity.ActivityViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.account.AccountUpdate() }
    factory { dev.andre.nutritionist.presentation.account.AccountCommandsFlowHandler(accounts = get(), social = get()) }
    factory { dev.andre.nutritionist.presentation.account.AccountUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.account.AccountViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
    factory { dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryUpdate() }
    factory {
        dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryCommandsFlowHandler(socialRepository = get())
    }
    factory { dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.coachoffer.CoachOfferUpdate() }
    factory {
        dev.andre.nutritionist.presentation.coachoffer.CoachOfferCommandsFlowHandler(socialRepository = get(), mealPlanRepository = get(), coachingRepository = get())
    }
    factory { dev.andre.nutritionist.presentation.coachoffer.CoachOfferUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.coachoffer.CoachOfferViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { dev.andre.nutritionist.presentation.coachcard.CoachCardUpdate() }
    factory {
        dev.andre.nutritionist.presentation.coachcard.CoachCardCommandsFlowHandler(
            socialRepository = get(),
            covers = getOrNull(),
            photoProcessor = getOrNull(),
        )
    }
    single<dev.andre.nutritionist.domain.repository.CoachCoverRepository> {
        dev.andre.nutritionist.data.repository.CoachCoverRepositoryImpl(
            dao = get(),
            social = get(),
            dispatchers = get(),
            photoCache = getOrNull(),
            syncScheduler = getOrNull(),
        )
    }
    factory { dev.andre.nutritionist.presentation.coachcard.CoachCardUiStateMapper() }
    factory {
        dev.andre.nutritionist.presentation.coachcard.CoachCardViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }

    factory { MealPlansUpdate() }
    factory {
        MealPlansCommandsFlowHandler(
            mealPlanRepository = get(),
            recipeCatalogRepository = get(),
            coachingRepository = get(),
            logRecipeToDiaryUseCase = get(),
            applyMealPlanDayToDiaryUseCase = get(),
            dispatchers = get(),
            profileRepository = getOrNull(),
            catalogRepository = getOrNull(),
            recipeRepository = getOrNull(),
            settingsRepository = getOrNull(),
            cardMarks = getOrNull(),
        )
    }
    // Платные планы появятся вместе с оплатой: в выпуске для магазина их выбрать нельзя.
    factory { MealPlansUiStateMapper(paidAccessEnabled = true) }
    factory {
        MealPlansViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
}

val sharedModule: Module = module {
    single<CoroutineDispatchers> { DefaultCoroutineDispatchers() }
    includes(domainModule, localDataModule, dataModule, presentationModule, paymentModule)
}

/**
 * Инициализация Koin DI для KMP (Android / iOS).
 */
fun initKoin(appDeclaration: KoinAppDeclaration = {}) =
    startKoin {
        appDeclaration()
        modules(sharedModule)
    }

/** Кто вошёл, спрашивается при каждом обращении: аккаунт меняется без перезапуска приложения. */
private fun Scope.sessionUser(): UserIdProvider {
    val koin = this
    return UserIdProvider { koin.getOrNull<UserIdProvider>()?.getUserId() }
}
