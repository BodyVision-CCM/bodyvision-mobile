package fr.upjv.bodyvision.auth.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.PASSWORD_MAX_LENGTH
import fr.upjv.bodyvision.auth.domain.PASSWORD_MIN_LENGTH
import fr.upjv.bodyvision.auth.domain.isEmailShapeValid
import fr.upjv.bodyvision.auth.domain.passwordCounterBound
import fr.upjv.bodyvision.auth.ui.components.AmberAlert
import fr.upjv.bodyvision.auth.ui.components.AuthFooterLink
import fr.upjv.bodyvision.auth.ui.components.AuthSeparator
import fr.upjv.bodyvision.auth.ui.components.AuthTextField
import fr.upjv.bodyvision.auth.ui.components.BackButton
import fr.upjv.bodyvision.auth.ui.components.BodyVisionWordmark
import fr.upjv.bodyvision.auth.ui.components.CompactSpinePanel
import fr.upjv.bodyvision.auth.ui.components.GoogleAuthButton
import fr.upjv.bodyvision.auth.ui.components.PasswordVisibilityToggle
import fr.upjv.bodyvision.auth.ui.components.PrimaryAuthButton
import fr.upjv.bodyvision.auth.ui.components.PrivacyNote
import fr.upjv.bodyvision.auth.ui.components.SpineCanvas
import fr.upjv.bodyvision.auth.ui.components.dottedBackdrop
import fr.upjv.bodyvision.auth.ui.components.passwordTransformation
import fr.upjv.bodyvision.core.ui.theme.AUTH_COMPACT_BUTTON_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_COMPACT_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_PRIMARY_BUTTON_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_BOTTOM
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_HORIZONTAL
import fr.upjv.bodyvision.core.ui.theme.AuthAmber
import fr.upjv.bodyvision.core.ui.theme.AuthDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthOnNight
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.COMPACT_BAND_SPACING
import fr.upjv.bodyvision.core.ui.theme.MINIMUM_TOUCH_TARGET

private val SCREEN_PADDING_TOP = 18.dp
private val SPINE_WIDTH = 74.dp
private val SPINE_HEIGHT = 250.dp
private val SPINE_SPACING = 18.dp
private val HEADLINE_SPACING = 12.dp
private val FORM_SPACING = 14.dp
private val COMPACT_FORM_SPACING = 12.dp
private val GOOGLE_SPACING = 20.dp
private val PRIVACY_SPACING = 16.dp
private val FOOTER_SPACING = 24.dp
private val REGISTER_LOGO_SIZE = 19.sp
private val COMPACT_LOGO_SIZE = 17.sp

/**
 * Câblage de l'écran d'inscription.
 *
 * **Le `BackHandler` est ici et nulle part ailleurs**, et il n'est actif que sur le formulaire : à
 * l'écran de réussite, Retour quitte l'application, parce qu'un compte vient d'être créé et que
 * revenir au formulaire qui l'a créé n'aurait pas de sens. Validé sur appareil le 24/12.
 *
 * Avec `targetSdk 36`, `android:enableOnBackInvokedCallback` vaut `true` par défaut et
 * `onBackPressed()` est ignoré : seul un `OnBackPressedCallback` d'AndroidX est encore appelé,
 * ce qu'est `BackHandler`.
 */
@Composable
fun RegisterScreen(
    viewModel: AuthViewModel,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val header by rememberAuthHeaderMode()

    BackHandler(enabled = !uiState.isSucceeded) { viewModel.onBackToLogin() }

    RegisterContent(
        state = uiState,
        header = header,
        areAnimationsEnabled = areAnimationsEnabled,
        onEmailChange = viewModel::onEmailChanged,
        onPasswordChange = viewModel::onPasswordChanged,
        onSubmit = viewModel::onSubmit,
        onRetry = viewModel::onRetry,
        onGoogleSignIn = viewModel::onGoogleSignIn,
        onBackToLogin = viewModel::onBackToLogin,
        modifier = modifier,
    )
}

@Composable
fun RegisterContent(
    state: AuthUiState,
    header: AuthHeaderMode,
    areAnimationsEnabled: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    val isCompact = header != AuthHeaderMode.NORMAL

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .dottedBackdrop()
                // Unique consommateur de l'encart du clavier : voir le commentaire jumeau dans
                // `LoginContent`.
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = AUTH_SCREEN_PADDING_HORIZONTAL,
                    end = AUTH_SCREEN_PADDING_HORIZONTAL,
                    top = if (isCompact) COMPACT_BAND_SPACING else SCREEN_PADDING_TOP,
                    bottom = AUTH_SCREEN_PADDING_BOTTOM,
                ),
    ) {
        // La barre de retour reste dans les deux états : sans elle, clavier ouvert, il n'y aurait
        // plus aucun moyen visible de revenir à la connexion.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = onBackToLogin)
            BodyVisionWordmark(fontSize = if (isCompact) COMPACT_LOGO_SIZE else REGISTER_LOGO_SIZE)
            Spacer(modifier = Modifier.size(MINIMUM_TOUCH_TARGET))
        }

        AnimatedContent(
            targetState = header,
            transitionSpec = headerTransition(areAnimationsEnabled),
            label = "enTeteInscription",
        ) { mode ->
            when (mode) {
                AuthHeaderMode.NORMAL ->
                    NormalRegisterHeader(
                        state = state,
                        areAnimationsEnabled = areAnimationsEnabled,
                        onGoogleSignIn = onGoogleSignIn,
                    )

                AuthHeaderMode.COMPACT ->
                    CompactSpinePanel(
                        litCount = state.litVertebrae,
                        passwordLength = state.passwordLength,
                        missingCount = state.missingVertebrae,
                        areAnimationsEnabled = areAnimationsEnabled,
                        modifier =
                            Modifier.padding(
                                top = COMPACT_BAND_SPACING,
                                bottom = COMPACT_BAND_SPACING,
                            ),
                    )

                AuthHeaderMode.HIDDEN -> Spacer(modifier = Modifier.height(COMPACT_BAND_SPACING))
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
                placeholder = stringResource(R.string.auth_register_password_placeholder),
                // `NewPassword` et non `Password` : c'est ce qui fait proposer la génération d'un
                // mot de passe plutôt que le rappel d'un ancien.
                contentType = ContentType.NewPassword,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                visualTransformation = passwordTransformation(isPasswordVisible),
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
                        if (state.isSubmitting) R.string.auth_register_busy else R.string.auth_register_action,
                    ),
                onClick = onSubmit,
                isEnabled = state.isSubmitEnabled,
                isSubmitting = state.isSubmitting,
                areAnimationsEnabled = areAnimationsEnabled,
                buttonHeight =
                    if (isCompact) AUTH_COMPACT_BUTTON_HEIGHT else AUTH_PRIMARY_BUTTON_HEIGHT,
            )
        }

        if (!isCompact) {
            PrivacyNote(modifier = Modifier.padding(top = PRIVACY_SPACING))
            Spacer(modifier = Modifier.height(FOOTER_SPACING))
            AuthFooterLink(
                question = stringResource(R.string.auth_already_registered),
                action = stringResource(R.string.auth_go_to_login),
                onClick = onBackToLogin,
            )
        }
    }
}

/** L'en-tête au repos : la colonne debout, le titre, l'accroche, le compteur, Google. */
@Composable
private fun NormalRegisterHeader(
    state: AuthUiState,
    areAnimationsEnabled: Boolean,
    onGoogleSignIn: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = SPINE_SPACING),
            horizontalArrangement = Arrangement.spacedBy(SPINE_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpineCanvas(
                litCount = state.litVertebrae,
                areAnimationsEnabled = areAnimationsEnabled,
                modifier = Modifier.width(SPINE_WIDTH).height(SPINE_HEIGHT),
            )
            Column(verticalArrangement = Arrangement.spacedBy(HEADLINE_SPACING)) {
                Text(
                    text = stringResource(R.string.auth_register_title),
                    style = AuthTypography.Title,
                    color = AuthOnNight,
                )
                Text(
                    text = stringResource(R.string.auth_register_subtitle),
                    style = AuthTypography.Body,
                    color = AuthMuted,
                )
                CharacterCounter(state.passwordLength)
            }
        }

        GoogleAuthButton(
            label = stringResource(R.string.auth_register_with_google),
            onClick = onGoogleSignIn,
            isEnabled = !state.isSubmitting,
            modifier = Modifier.padding(top = GOOGLE_SPACING),
        )
        AuthSeparator(modifier = Modifier.padding(top = FORM_SPACING, bottom = FORM_SPACING))
    }
}

/**
 * « 4 / 10 » pendant la construction, « 131 / 128 » au-delà de la borne haute.
 *
 * La borne affichée change parce que la question change : avant dix caractères il s'agit
 * d'atteindre dix, au-delà de 128 il s'agit de redescendre. Montrer « 131 / 10 » ne dirait rien.
 */
@Composable
private fun CharacterCounter(length: Int) {
    val isTooLong = length > PASSWORD_MAX_LENGTH
    Box {
        Text(
            text = stringResource(R.string.auth_character_counter, length, passwordCounterBound(length)),
            style = AuthTypography.Counter,
            color =
                when {
                    isTooLong -> AuthAmber
                    length >= PASSWORD_MIN_LENGTH -> AuthGreen
                    else -> AuthDim
                },
        )
    }
}
