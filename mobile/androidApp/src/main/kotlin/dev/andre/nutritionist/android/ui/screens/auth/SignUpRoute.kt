package dev.andre.nutritionist.android.ui.screens.auth

import dev.andre.nutritionist.android.BuildConfig
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.andre.nutritionist.android.auth.AuthEvent
import dev.andre.nutritionist.android.auth.AuthNews
import dev.andre.nutritionist.android.auth.AuthViewModel
import org.koin.androidx.compose.koinViewModel
import kotlinx.coroutines.flow.transformWhile

/**
 * Stateful контейнер экрана регистрации (SignUpRoute).
 * Запускает AppAuth регистрационный flow Keycloak (prompt=create или kc_idp_hint=google),
 * а по завершении перенаправляет в онбординг-визард.
 */
@Composable
fun SignUpRoute(
    onRegistrationSuccess: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AuthViewModel = koinViewModel(),
) {
    val context = LocalContext.current

    LaunchedEffect(viewModel.news) {
        // Канал новостей общий для экранов и отдаёт каждую одному подписчику: перейдя дальше, этот экран
        // перестаёт читать, иначе во время анимации перехода он забрал бы итог проверки профиля.
        viewModel.news.transformWhile { news ->
            emit(news)
            news != AuthNews.NavigateToMain
        }.collect { news ->
            when (news) {
                is AuthNews.LaunchAuthTab -> {
                    context.startActivity(news.intent)
                }
                is AuthNews.NavigateToMain -> {
                    onRegistrationSuccess("registered_user")
                }
                is AuthNews.NavigateAfterProfileCheck -> Unit
                is AuthNews.NavigateToAuth -> Unit
                is AuthNews.ShowSnackbar -> {
                    // Разовое уведомление об ошибке
                }
            }
        }
    }

    SignUpScreen(
        showGoogle = BuildConfig.GOOGLE_LOGIN_ENABLED,
        onRegisterKeycloakClick = {
            viewModel.dispatch(AuthEvent.Ui.StartLogin(prompt = "create"))
        },
        onNavigateBack = onNavigateBack,
        onGoogleSignUpClick = {
            viewModel.dispatch(AuthEvent.Ui.StartLogin(idpHint = "google", prompt = "login"))
        },
        modifier = modifier,
    )
}
