package dev.andre.nutritionist.android.di

import dev.andre.nutritionist.android.media.AndroidPhotoCache
import dev.andre.nutritionist.android.media.AndroidPhotoProcessor
import dev.andre.nutritionist.android.media.PhotoLoader
import dev.andre.nutritionist.android.media.RepositoryPhotoLoader
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.PlatformCache
import dev.andre.nutritionist.domain.notification.ReminderScheduler
import dev.andre.nutritionist.android.work.WorkManagerReminderScheduler
import dev.andre.nutritionist.android.settings.AndroidFileCache
import dev.andre.nutritionist.android.notifications.SystemNotifier
import dev.andre.nutritionist.android.settings.SharedPreferencesAppSettingsRepository
import dev.andre.nutritionist.android.links.PendingCardLinks
import dev.andre.nutritionist.data.local.CardMarkOutbox
import dev.andre.nutritionist.data.local.FileCardMarkOutbox
import dev.andre.nutritionist.android.coaching.FileCoachDayNoteCache
import dev.andre.nutritionist.android.coaching.FileCoachLinkCache
import dev.andre.nutritionist.domain.repository.CoachDayNoteCache
import dev.andre.nutritionist.domain.repository.CoachLinkCache
import dev.andre.nutritionist.android.menu.FileMenuDraftStore
import dev.andre.nutritionist.domain.repository.MenuDraftStore
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.android.auth.AppAuthIntentProvider
import dev.andre.nutritionist.android.auth.AppAuthTokenExchanger
import dev.andre.nutritionist.android.auth.AuthConfig
import dev.andre.nutritionist.android.auth.AuthCommandsFlowHandler
import dev.andre.nutritionist.android.auth.AuthIntentProvider
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.auth.AuthRepositoryImpl
import dev.andre.nutritionist.android.auth.AuthStorage
import dev.andre.nutritionist.android.auth.KeycloakSessionTerminator
import dev.andre.nutritionist.android.auth.AuthUiStateMapper
import dev.andre.nutritionist.android.auth.AuthUpdate
import dev.andre.nutritionist.android.auth.AuthViewModel
import dev.andre.nutritionist.android.auth.KeystoreAuthStorage
import dev.andre.nutritionist.android.auth.KeycloakAccountRepository
import dev.andre.nutritionist.domain.repository.AccountRepository
import dev.andre.nutritionist.android.auth.PendingAuthorization
import dev.andre.nutritionist.android.auth.AppAuthConnectionBuilder
import dev.andre.nutritionist.android.auth.TokenExchanger
import dev.andre.nutritionist.android.work.WorkManagerSyncScheduler
import dev.andre.nutritionist.di.androidLocalDataModule
import dev.andre.nutritionist.di.androidPaymentModule
import dev.andre.nutritionist.android.BuildConfig
import dev.andre.nutritionist.di.androidRemoteDataModule
import dev.andre.nutritionist.domain.auth.AuthTokenProvider
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.sync.SyncScheduler
import net.openid.appauth.AppAuthConfiguration
import net.openid.appauth.AuthorizationService
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module
import dev.andre.nutritionist.android.media.AndroidAvatarStore
import dev.andre.nutritionist.domain.repository.AvatarStore
import android.content.Context
import android.os.Build
import java.io.File
import dev.andre.nutritionist.data.local.ErrorReportOutbox
import dev.andre.nutritionist.data.local.FileErrorReportOutbox
import dev.andre.nutritionist.domain.repository.DeviceInfo
import dev.andre.nutritionist.android.media.AndroidPendingPhotoStore
import dev.andre.nutritionist.domain.repository.PendingPhotoStore

val authModule = module {
    single {
        when (BuildConfig.BUILD_TYPE) {
            "release" -> AuthConfig.forRealm("https://auth.fit-assistent.ru/realms/FitAssistant")
            else -> AuthConfig.forHost(BuildConfig.DEV_BACKEND_HOST)
        }
    }
    single {
        val appAuthConfig = AppAuthConfiguration.Builder()
            .setConnectionBuilder(AppAuthConnectionBuilder)
            .setSkipIssuerHttpsCheck(true)
            .build()
        AuthorizationService(get(), appAuthConfig)
    }
    single<AuthStorage> { KeystoreAuthStorage(context = get<android.content.Context>(), dispatchers = get()) }
    single { PendingAuthorization(get()) }
    single<TokenExchanger> { AppAuthTokenExchanger(authService = get()) }
    single<AuthIntentProvider> {
        AppAuthIntentProvider(
            authConfig = get(),
            authService = get(),
            dispatchers = get(),
            connectionBuilder = AppAuthConnectionBuilder,
            pendingAuthorization = get(),
        )
    }
    single {
        AuthRepositoryImpl(
            authStorage = get(),
            tokenExchanger = get(),
            dispatchers = get(),
            authConfig = get(),
            pendingAuthorization = get(),
            sessionTerminator = KeycloakSessionTerminator(
                authConfig = get(),
                connectionBuilder = AppAuthConnectionBuilder,
                dispatchers = get(),
            ),
        )
    } bind AuthRepository::class bind AuthTokenProvider::class
    single<UserIdProvider> { UserIdProvider { get<AuthRepository>().getUserId() } }
    single<AccountRepository> {
        KeycloakAccountRepository(
            authConfig = get(),
            tokens = get(),
            connectionBuilder = AppAuthConnectionBuilder,
            dispatchers = get(),
        )
    }

    single { AuthUpdate() }
    single { AuthUiStateMapper() }
    single {
        AuthCommandsFlowHandler(
            authRepository = get(),
            authIntentProvider = get(),
            dispatchers = get(),
            profileRepository = get(),
        )
    }
    viewModel {
        AuthViewModel(
            update = get(),
            commandsFlowHandler = get(),
            uiStateMapper = get(),
        )
    }
}

val workModule = module {
    single { PendingCardLinks() }
    single<SyncScheduler> { WorkManagerSyncScheduler(context = get()) }
}

val settingsModule = module {
    single<AppSettingsRepository> {
        SharedPreferencesAppSettingsRepository(context = get(), dispatchers = get())
    }
    single<PlatformCache> { AndroidFileCache(context = get(), dispatchers = get()) }
    single<CoachLinkCache> {
        FileCoachLinkCache(File(get<Context>().filesDir, "coach_links"), dispatchers = get())
    }
    single<CoachDayNoteCache> {
        FileCoachDayNoteCache(File(get<Context>().filesDir, "coach_day_notes"), dispatchers = get())
    }
    single<MenuDraftStore> {
        FileMenuDraftStore(File(get<Context>().filesDir, "menu_drafts"), dispatchers = get())
    }
    single<PhotoCache> { AndroidPhotoCache(context = get(), dispatchers = get()) }
    single<AvatarStore> { AndroidAvatarStore(context = get(), dispatchers = get()) }
    single<dev.andre.nutritionist.domain.activity.HealthActivityGateway> {
        dev.andre.nutritionist.android.health.AndroidHealthConnectGateway(context = get(), dispatchers = get())
    }
    single<PendingPhotoStore> { AndroidPendingPhotoStore(context = get(), dispatchers = get()) }
    single<dev.andre.nutritionist.domain.repository.ProgressPhotoQueue> {
        dev.andre.nutritionist.android.media.AndroidProgressPhotoQueue(context = get(), dispatchers = get())
    }
    single<CardMarkOutbox> { FileCardMarkOutbox(File(get<Context>().filesDir, "card_marks")) }
    single<ErrorReportOutbox> {
        FileErrorReportOutbox(File(get<Context>().filesDir, "error_reports"))
    }
    single {
        val context = get<Context>()
        DeviceInfo(
            appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }
    single<PhotoProcessor> { AndroidPhotoProcessor(context = get(), dispatchers = get()) }
    single<PhotoLoader> { RepositoryPhotoLoader(repository = get(), dispatchers = get()) }
    single<ReminderScheduler> { WorkManagerReminderScheduler(context = get()) }
    single { SystemNotifier(context = get()) }
}

val androidAppModule = module {
    val grpcPort = when (BuildConfig.BUILD_TYPE) {
        "release" -> 443
        else -> 9090
    }
    includes(
        androidLocalDataModule,
        androidPaymentModule,
        authModule,
        androidRemoteDataModule(BuildConfig.DEV_BACKEND_HOST, grpcPort, tls = BuildConfig.BUILD_TYPE == "release"),
        workModule,
        settingsModule,
    )
}
