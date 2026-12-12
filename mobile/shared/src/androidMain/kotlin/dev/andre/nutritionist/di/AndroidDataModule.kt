package dev.andre.nutritionist.di

import dev.andre.nutritionist.network.reconnectOnNetworkChange
import dev.andre.nutritionist.data.remote.CatalogRemoteDataSource
import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.AndroidCoachingGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.CoachingGrpcRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.CoachingGrpcServiceClient
import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.data.remote.ProfileRemoteDataSource
import dev.andre.nutritionist.data.remote.RecipeRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.AndroidCatalogGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidDiaryGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidPhotoGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidProfileGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidRecipeGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.CatalogGrpcRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.CatalogGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.DiaryGrpcRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.DiaryGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.GrpcClientFactory
import dev.andre.nutritionist.data.remote.grpc.GrpcErrorMapper
import dev.andre.nutritionist.data.remote.grpc.PhotoGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.ProfileGrpcRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.ProfileGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidSafetyGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.SafetyGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidSocialGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.SocialGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.RecipeGrpcRemoteDataSource
import dev.andre.nutritionist.data.remote.grpc.RecipeGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.auth.AuthCallCredentials
import dev.andre.nutritionist.data.remote.grpc.interceptor.AuthClientInterceptor
import dev.andre.nutritionist.data.remote.grpc.interceptor.TraceparentClientInterceptor
import dev.andre.nutritionist.data.remote.grpc.interceptors.UnifiedGrpcClientInterceptor
import dev.andre.nutritionist.domain.network.ConnectivityObserver
import dev.andre.nutritionist.domain.trace.DefaultTraceContextHolder
import dev.andre.nutritionist.domain.trace.TraceContextHolder
import dev.andre.nutritionist.network.AndroidConnectivityObserver
import org.koin.dsl.bind
import org.koin.dsl.module
import android.util.Log
import dev.andre.nutritionist.core.journal.EventJournal
import dev.andre.nutritionist.data.remote.grpc.AndroidAuthorStatusGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidCardMarkGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.CardMarkGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AuthorStatusGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.AndroidErrorReportGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.ErrorReportGrpcServiceClient

fun androidRemoteDataModule(host: String, port: Int = 9090, tls: Boolean = false) = module {
    single<TraceContextHolder> { DefaultTraceContextHolder() }
    single { AuthCallCredentials(tokenProvider = get(), dispatchers = get()) }
    single { AuthClientInterceptor(credentials = get<AuthCallCredentials>()) }
    single { TraceparentClientInterceptor(traceContextHolder = get()) }
    single {
        UnifiedGrpcClientInterceptor(
            tokenProvider = get(),
            traceContextHolder = get(),
            dispatchers = get(),
            requestLog = { line ->
                Log.i("FitApi", line)
                EventJournal.write("grpc", line)
            },
        )
    }
    single<ConnectivityObserver> { AndroidConnectivityObserver(context = get()) }
    single {
        GrpcClientFactory.createManagedChannel(
            host = host,
            port = port,
            unifiedInterceptor = get(),
            tls = tls,
        ).also { reconnectOnNetworkChange(get(), it) }
    } bind io.grpc.Channel::class
    single<ProfileGrpcServiceClient> { AndroidProfileGrpcServiceClient(channel = get()) }
    single<SocialGrpcServiceClient> { AndroidSocialGrpcServiceClient(channel = get()) }
    single<SafetyGrpcServiceClient> { AndroidSafetyGrpcServiceClient(channel = get()) }
    single<AuthorStatusGrpcServiceClient> { AndroidAuthorStatusGrpcServiceClient(channel = get()) }
    single<ErrorReportGrpcServiceClient> { AndroidErrorReportGrpcServiceClient(channel = get()) }
    single<CardMarkGrpcServiceClient> { AndroidCardMarkGrpcServiceClient(channel = get()) }
    single<dev.andre.nutritionist.data.remote.grpc.ProgressGrpcServiceClient> {
        dev.andre.nutritionist.data.remote.grpc.AndroidProgressGrpcServiceClient(channel = get())
    }
    single<PhotoGrpcServiceClient> { AndroidPhotoGrpcServiceClient(channel = get()) }
    single<dev.andre.nutritionist.domain.repository.ClientDiaryRepository> {
        dev.andre.nutritionist.data.repository.ClientDiaryRepositoryImpl(
            client = get(),
            dispatchers = get(),
            errorMapper = { GrpcErrorMapper.map(it) },
        )
    }
    single<dev.andre.nutritionist.data.remote.grpc.ProgressPhotoGrpcServiceClient> {
        dev.andre.nutritionist.data.remote.grpc.AndroidProgressPhotoGrpcServiceClient(channel = get())
    }
    single { ProfileGrpcRemoteDataSource(client = get(), dispatchers = get()) } bind ProfileRemoteDataSource::class

    single<CatalogGrpcServiceClient> { AndroidCatalogGrpcServiceClient(channel = get()) }
    single { CatalogGrpcRemoteDataSource(client = get(), dispatchers = get()) } bind CatalogRemoteDataSource::class

    single<DiaryGrpcServiceClient> { AndroidDiaryGrpcServiceClient(channel = get()) }
    single {
        DiaryGrpcRemoteDataSource(
            client = get(),
            dispatchers = get(),
            errorMapper = { GrpcErrorMapper.map(it) },
        )
    } bind DiaryRemoteDataSource::class

    single<RecipeGrpcServiceClient> { AndroidRecipeGrpcServiceClient(channel = get()) }
    single {
        RecipeGrpcRemoteDataSource(
            client = get(),
            dispatchers = get(),
            errorMapper = { GrpcErrorMapper.map(it) },
        )
    } bind RecipeRemoteDataSource::class

    single<CoachingGrpcServiceClient> { AndroidCoachingGrpcServiceClient(channel = get()) }
    single<dev.andre.nutritionist.data.remote.WorkoutRemoteDataSource> {
        dev.andre.nutritionist.data.remote.grpc.AndroidWorkoutRemoteDataSource(channel = get(), dispatchers = get())
    }
    single<dev.andre.nutritionist.data.remote.ExerciseRemoteDataSource> {
        dev.andre.nutritionist.data.remote.grpc.AndroidExerciseRemoteDataSource(channel = get(), dispatchers = get())
    }
    single<CoachingRemoteDataSource> {
        CoachingGrpcRemoteDataSource(
            client = get(),
            dispatchers = get(),
            errorMapper = { GrpcErrorMapper.map(it) },
        )
    }
}

val androidLocalDataModule = module {
    single<dev.andre.nutritionist.data.local.DatabaseBuilder<dev.andre.nutritionist.data.local.AppDatabase>> {
        dev.andre.nutritionist.data.local.AndroidDatabaseBuilder(context = get())
    }
}

