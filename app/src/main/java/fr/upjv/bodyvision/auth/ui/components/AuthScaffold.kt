package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.core.ui.theme.AuthBlue
import fr.upjv.bodyvision.core.ui.theme.AuthDim
import fr.upjv.bodyvision.core.ui.theme.AuthFieldBorder
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthLabel
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.MINIMUM_TOUCH_TARGET

private val SEPARATOR_SPACING = 12.dp
private val FOOTER_SPACING = 6.dp
private val BACK_ICON_SIZE = 22.dp

/**
 * « BodyVision », bleu puis vert.
 *
 * Deux chaînes et non une découpée à l'affichage : un découpage par index casserait à la première
 * traduction, et le nom du produit n'a pas à être traité comme du texte à trancher.
 */
@Composable
fun BodyVisionWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = AuthTypography.Logo.fontSize,
) {
    val wordmark: AnnotatedString =
        buildAnnotatedString {
            withStyle(SpanStyle(color = AuthBlue)) { append(stringResource(R.string.logo_first_half)) }
            withStyle(SpanStyle(color = AuthGreen)) { append(stringResource(R.string.logo_second_half)) }
        }
    Text(text = wordmark, style = AuthTypography.Logo.copy(fontSize = fontSize), modifier = modifier)
}

/** La ligne « ou avec votre e-mail », entre deux filets. */
@Composable
fun AuthSeparator(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SEPARATOR_SPACING),
    ) {
        Rule(Modifier.weight(1f))
        Text(text = stringResource(R.string.auth_separator), style = AuthTypography.Caption, color = AuthDim)
        Rule(Modifier.weight(1f))
    }
}

@Composable
private fun Rule(modifier: Modifier) {
    Box(modifier = modifier.height(1.dp).background(AuthFieldBorder))
}

/** « Pas encore de compte ? » suivi du lien qui change d'écran. */
@Composable
fun AuthFooterLink(
    question: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = question, style = AuthTypography.Link, color = AuthMuted)
        TextButton(onClick = onClick) {
            Text(text = action, style = AuthTypography.Link, color = AuthGreen)
        }
    }
}

/**
 * La flèche de retour de l'inscription.
 *
 * **48 dp et non les 44 de la maquette** : minimum d'une cible tactile. L'icône, elle, garde ses
 * 22 dp — c'est la zone sensible qui grandit, pas le dessin.
 */
@Composable
fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.auth_back_to_login_description)
    TextButton(
        onClick = onClick,
        modifier = modifier.size(MINIMUM_TOUCH_TARGET),
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = description,
            tint = AuthLabel,
            modifier = Modifier.size(BACK_ICON_SIZE),
        )
    }
}

/** Le bandeau de confidentialité de l'inscription : un cadenas et une phrase. */
@Composable
fun PrivacyNote(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            tint = AuthGreen,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.auth_privacy_note),
            style = AuthTypography.Caption,
            color = AuthMuted,
            modifier = Modifier.padding(start = FOOTER_SPACING),
        )
    }
}
