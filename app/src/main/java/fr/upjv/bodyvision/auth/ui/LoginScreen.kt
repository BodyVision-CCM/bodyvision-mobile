package fr.upjv.bodyvision.auth.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.JOINT_COUNT
import fr.upjv.bodyvision.auth.domain.LoginGuidance
import fr.upjv.bodyvision.auth.domain.PASSWORD_MAX_LENGTH
import fr.upjv.bodyvision.auth.domain.isEmailShapeValid
import fr.upjv.bodyvision.auth.domain.loginGuidance
import fr.upjv.bodyvision.auth.ui.components.AmberAlert
import fr.upjv.bodyvision.auth.ui.components.AuthFooterLink
import fr.upjv.bodyvision.auth.ui.components.AuthSeparator
import fr.upjv.bodyvision.auth.ui.components.AuthTextField
import fr.upjv.bodyvision.auth.ui.components.BodyVisionWordmark
import fr.upjv.bodyvision.auth.ui.components.CompactRunnerPanel
import fr.upjv.bodyvision.auth.ui.components.GoogleAuthButton
import fr.upjv.bodyvision.auth.ui.components.PasswordVisibilityToggle
import fr.upjv.bodyvision.auth.ui.components.PrimaryAuthButton
import fr.upjv.bodyvision.auth.ui.components.RunnerCanvas
import fr.upjv.bodyvision.auth.ui.components.dottedBackdrop
import fr.upjv.bodyvision.auth.ui.components.passwordTransformation
import fr.upjv.bodyvision.core.ui.theme.AUTH_COMPACT_BUTTON_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_COMPACT_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_PRIMARY_BUTTON_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_BOTTOM
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_HORIZONTAL
import fr.upjv.bodyvision.core.ui.theme.AuthDim
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthOnNight
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.COMPACT_BAND_SPACING

private val SCREEN_PADDING_TOP = 26.dp
private val RUNNER_HEIGHT = 226.dp
private val FORM_SPACING = 14.dp
private val COMPACT_FORM_SPACING = 12.dp
private val TITLE_SPACING = 10.dp
private val GOOGLE_SPACING = 18.dp
private val FOOTER_SPACING = 24.dp
internal const val HEADER_TRANSITION_MS = 220

/**
 * Câblage de l'écran de connexion : il collecte l'état et distribue des rappels. Toute la
 * décoration est dans [LoginContent], qui ne connaît ni `ViewModel` ni `Context`.
 */
@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val header by rememberAuthHeaderMode()

    LoginContent(
        state = uiState,
        header = header,
        areAnimationsEnabled = areAnimationsEnabled,
        onEmailChange = viewModel::onEmailChanged,
        onPasswordChange = viewModel::onPasswordChanged,
        onSubmit = viewModel::onSubmit,
        onRetry = viewModel::onRetry,
        onGoogleSignIn = viewModel::onGoogleSignIn,
        onGoToRegister = viewModel::onGoToRegister,
        modifier = modifier,
    )
}

@Composable
fun LoginContent(
    state: AuthUiState,
    header: AuthHeaderMode,
    areAnimationsEnabled: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoToRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Le seul `rememberSaveable` de l'écran, et il ne porte qu'un booléen d'affichage. Le mot de
    // passe, lui, n'approche pas le Bundle.
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    val isCompact = header != AuthHeaderMode.NORMAL

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .dottedBackdrop()
                // **Unique consommateur de l'encart du clavier.** `safeDrawing` inclut l'IME, et
                // `windowInsetsPadding` consomme ce qu'il applique — un `imePadding()` imbriqué
                // verrait l'encart déjà consommé et ajouterait zéro
                // (`WindowInsetsPadding.kt:51-53`). Un seul endroit, donc un seul comptage.
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = AUTH_SCREEN_PADDING_HORIZONTAL,
                    end = AUTH_SCREEN_PADDING_HORIZONTAL,
                    top = if (isCompact) COMPACT_BAND_SPACING else SCREEN_PADDING_TOP,
                    bottom = AUTH_SCREEN_PADDING_BOTTOM,
                ),
    ) {
        AnimatedContent(
            targetState = header,
            transitionSpec = headerTransition(areAnimationsEnabled),
            label = "enTeteConnexion",
        ) { mode ->
            when (mode) {
                AuthHeaderMode.NORMAL ->
                    NormalLoginHeader(
                        state = state,
                        areAnimationsEnabled = areAnimationsEnabled,
                        onGoogleSignIn = onGoogleSignIn,
                    )

                AuthHeaderMode.COMPACT ->
                    CompactRunnerPanel(
                        lit = state.litJoints,
                        guidance = stringResource(loginGuidance(state.litJoints).textResource()),
                        areAnimationsEnabled = areAnimationsEnabled,
                        modifier = Modifier.padding(bottom = COMPACT_BAND_SPACING),
                    )

                // Sous le seuil, il ne reste de la place que pour le formulaire. Montrer le
                // bandeau y pousserait hors de l'écran le champ qu'on remplit, c'est-à-dire
                // exactement ce qu'il est censé rendre visible.
                AuthHeaderMode.HIDDEN -> Spacer(modifier = Modifier.fillMaxWidth())
            }
        }

        Column(
            verticalArrangement =
                Arrangement.spacedBy(if (isCompact) COMPACT_FORM_SPACING else FORM_SPACING),
        ) {
            AuthTextField(
                label = stringResource(R.string.auth_email_label),
                value = state.email,
                onValueChange = onEmailChange,
                placeholder = stringResource(R.string.auth_email_placeholder),
                contentType = ContentType.EmailAddress,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
                isValid = isEmailShapeValid(state.email),
                fieldHeight = if (isCompact) AUTH_COMPACT_FIELD_HEIGHT else AUTH_FIELD_HEIGHT,
            )

            AuthTextField(
                label = stringResource(R.string.auth_password_label),
                value = state.password,
                onValueChange = onPasswordChange,
                placeholder = stringResource(R.string.auth_login_password_placeholder),
                contentType = ContentType.Password,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                visualTransformation = passwordTransformation(isPasswordVisible),
                // La touche de validation du clavier passe par le même rappel que le bouton, donc
                // par la même garde : elle ne peut pas ouvrir un second appel.
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                fieldHeight = if (isCompact) AUTH_COMPACT_FIELD_HEIGHT else AUTH_FIELD_HEIGHT,
                trailingAction = {
                    PasswordVisibilityToggle(
                        label =
                            stringResource(
                                if (isPasswordVisible) R.string.auth_hide_password else R.string.auth_show_password,
                            ),
                        onClick = { isPasswordVisible = !isPasswordVisible },
                    )
                },
            )

            state.failure?.let { failure ->
                AmberAlert(
                    failure = failure,
                    message = failure.message(),
                    onRetry = if (failure.isRetryable) onRetry else null,
                    retryLabel = stringResource(R.string.action_retry),
                )
            }

            PrimaryAuthButton(
                label =
                    stringResource(
                        if (state.isSubmitting) R.string.auth_login_busy else R.string.auth_login_action,
                    ),
                onClick = onSubmit,
                isEnabled = state.isSubmitEnabled,
                isSubmitting = state.isSubmitting,
                areAnimationsEnabled = areAnimationsEnabled,
                buttonHeight =
                    if (isCompact) AUTH_COMPACT_BUTTON_HEIGHT else AUTH_PRIMARY_BUTTON_HEIGHT,
            )
        }

        // Le pied de page disparaît avec le clavier ouvert : les maquettes de saisie ne le
        // montrent pas, et chaque ligne gagnée profite au champ.
        if (!isCompact) {
            Spacer(modifier = Modifier.height(FOOTER_SPACING))
            AuthFooterLink(
                question = stringResource(R.string.auth_no_account_yet),
                action = stringResource(R.string.auth_go_to_register),
                onClick = onGoToRegister,
            )
        }
    }
}

/** L'en-tête de l'écran au repos : compteur, coureur en grand, titre, accroche, Google. */
@Composable
private fun NormalLoginHeader(
    state: AuthUiState,
    areAnimationsEnabled: Boolean,
    onGoogleSignIn: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BodyVisionWordmark()
            Text(
                text = stringResource(R.string.auth_joint_counter, state.litJoints.total, JOINT_COUNT),
                style = AuthTypography.Caption,
                color = AuthDim,
            )
        }

        RunnerCanvas(
            lit = state.litJoints,
            areAnimationsEnabled = areAnimationsEnabled,
            modifier = Modifier.fillMaxWidth().height(RUNNER_HEIGHT),
        )

        Text(
            text = stringResource(R.string.auth_login_title),
            style = AuthTypography.Title,
            color = AuthOnNight,
        )
        Text(
            text = stringResource(R.string.auth_login_subtitle),
            style = AuthTypography.Body,
            color = AuthMuted,
            modifier = Modifier.padding(top = TITLE_SPACING),
        )

        GoogleAuthButton(
            label = stringResource(R.string.auth_continue_with_google),
            onClick = onGoogleSignIn,
            isEnabled = !state.isSubmitting,
            modifier = Modifier.padding(top = GOOGLE_SPACING),
        )
        AuthSeparator(modifier = Modifier.padding(top = FORM_SPACING, bottom = FORM_SPACING))
    }
}

/** La phrase d'aide du bandeau compact, pour chacun des trois cas du domaine. */
private fun LoginGuidance.textResource(): Int =
    when (this) {
        LoginGuidance.CompleteEmail -> R.string.auth_compact_login_complete_email
        LoginGuidance.UpperBodyRead -> R.string.auth_compact_login_upper_read
        LoginGuidance.Ready -> R.string.auth_compact_login_ready
    }

/** La phrase que chaque cas doit à l'utilisateur. `when` interdit d'en oublier un. */
@Composable
fun AuthFailure.message(): String =
    when (this) {
        AuthFailure.InvalidCredentials -> stringResource(R.string.auth_error_invalid_credentials)
        AuthFailure.EmailAlreadyRegistered ->
            stringResource(R.string.auth_error_email_already_registered)
        AuthFailure.ServiceUnreachable -> stringResource(R.string.auth_error_service_unreachable)
        AuthFailure.PasswordTooLong ->
            stringResource(R.string.auth_error_password_too_long, PASSWORD_MAX_LENGTH)
    }

/**
 * Fondu et resserrement entre les deux états — et **rien du tout** quand l'utilisateur a supprimé
 * les animations, par la même détection qu'au scénario 10 de la séance du 24/12.
 */
internal fun headerTransition(
    areAnimationsEnabled: Boolean,
): AnimatedContentTransitionScope<AuthHeaderMode>.() -> ContentTransform =
    {
        if (areAnimationsEnabled) {
            fadeIn(tween(HEADER_TRANSITION_MS)) togetherWith
                fadeOut(tween(HEADER_TRANSITION_MS)) + shrinkVertically(tween(HEADER_TRANSITION_MS))
        } else {
            EnterTransition.None togetherWith ExitTransition.None
        }
    }
