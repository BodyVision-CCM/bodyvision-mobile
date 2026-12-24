package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.core.ui.theme.AUTH_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AUTH_PRIMARY_BUTTON_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AuthButtonIdle
import fr.upjv.bodyvision.core.ui.theme.AuthDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthOnGreen
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.GoogleButtonBackground
import fr.upjv.bodyvision.core.ui.theme.GoogleButtonBorder
import fr.upjv.bodyvision.core.ui.theme.GoogleButtonContent
import fr.upjv.bodyvision.core.ui.theme.MINIMUM_TOUCH_TARGET

private val BUTTON_SHAPE = RoundedCornerShape(16.dp)
private val OUTLINED_BUTTON_SHAPE = RoundedCornerShape(14.dp)
private val CONTENT_SPACING = 10.dp
private val GOOGLE_CONTENT_SPACING = 12.dp
private val SPINNER_SIZE = 18.dp
private const val SPINNER_SWEEP_DEGREES = 90f
private const val SPINNER_PERIOD_MS = 900
private const val SPINNER_TRACK_ALPHA = 0.25f
private const val SPINNER_STROKE_WIDTH = 2f

/**
 * Le bouton d'envoi des deux écrans.
 *
 * **Vert dès que la saisie est valide, et vert aussi pendant l'appel** : la maquette garde la
 * couleur active pendant le chargement, parce que l'action a bien été acceptée. C'est `enabled` qui
 * porte le refus, pas la teinte.
 *
 * `enabled = false` pendant l'appel, c'est la barrière d'affichage du « un seul appel par envoi ».
 * La vraie est dans le `ViewModel` ; celle-ci est là pour que le refus se voie.
 */
@Composable
fun PrimaryAuthButton(
    label: String,
    onClick: () -> Unit,
    isEnabled: Boolean,
    isSubmitting: Boolean,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = AUTH_PRIMARY_BUTTON_HEIGHT,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val isActiveLooking = isEnabled || isSubmitting
    Button(
        onClick = onClick,
        enabled = isEnabled,
        shape = BUTTON_SHAPE,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (isActiveLooking) AuthGreen else AuthButtonIdle,
                contentColor = if (isActiveLooking) AuthOnGreen else AuthDim,
                // Le bouton désactivé pendant l'appel doit rester vert : les couleurs désactivées
                // par défaut de Material le grisent, ce qui ferait croire que la tape a été perdue.
                disabledContainerColor = if (isActiveLooking) AuthGreen else AuthButtonIdle,
                disabledContentColor = if (isActiveLooking) AuthOnGreen else AuthDim,
            ),
        modifier = modifier.fillMaxWidth().height(buttonHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CONTENT_SPACING),
        ) {
            // L'attente remplace l'icône : deux signes côte à côte diraient deux choses là où il
            // n'y en a qu'une à dire.
            if (isSubmitting) {
                Spinner(areAnimationsEnabled = areAnimationsEnabled, color = AuthOnGreen)
            } else {
                leadingIcon?.invoke()
            }
            Text(text = label, style = AuthTypography.Button)
        }
    }
}

/** Le bouton « Réessayer » : un contour vert sur fond transparent, comme la maquette. */
@Composable
fun OutlinedAuthButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = OUTLINED_BUTTON_SHAPE,
        border = BorderStroke(1.5.dp, AuthGreen),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = AuthGreen,
            ),
        modifier = modifier.heightIn(min = MINIMUM_TOUCH_TARGET),
    ) {
        Text(text = label, style = AuthTypography.Link)
    }
}

/**
 * Le bouton Google, à la charte : fond #131314, bordure #8E918F, libellé en Roboto Medium 16, logo
 * multicolore à gauche.
 *
 * Il **passe par le dépôt comme le reste** et ne fait rien d'autre : aucune dépendance Google,
 * aucun identifiant OAuth, pas de Credential Manager. La vraie connexion Google est SCRUM-118, au
 * S10.
 */
@Composable
fun GoogleAuthButton(
    label: String,
    onClick: () -> Unit,
    isEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = isEnabled,
        shape = BUTTON_SHAPE,
        border = BorderStroke(1.dp, GoogleButtonBorder),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = GoogleButtonBackground,
                contentColor = GoogleButtonContent,
                disabledContainerColor = GoogleButtonBackground,
                disabledContentColor = GoogleButtonContent.copy(alpha = 0.6f),
            ),
        modifier = modifier.fillMaxWidth().height(AUTH_FIELD_HEIGHT),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GOOGLE_CONTENT_SPACING),
        ) {
            GoogleLogo(painterResource(R.drawable.ic_google_logo))
            Text(text = label, style = AuthTypography.GoogleButton)
        }
    }
}

/** `Icon` teinterait le logo d'une seule couleur : ses quatre teintes sont imposées par la charte. */
@Composable
private fun GoogleLogo(painter: Painter) {
    Icon(
        painter = painter,
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = Modifier.size(20.dp),
    )
}

/**
 * L'indicateur d'attente du bouton : un arc qui tourne.
 *
 * Quand les animations sont supprimées, l'arc est **dessiné immobile** plutôt que retiré : il reste
 * la seule marque visible que quelque chose est en cours, puisque le libellé seul ne suffit pas à
 * distinguer un bouton qui travaille d'un bouton inerte. C'est l'inverse du balayage, qui lui
 * disparaît, parce que le balayage ne porte aucune information.
 */
@Composable
private fun Spinner(
    areAnimationsEnabled: Boolean,
    color: Color,
) {
    val angle: State<Float>? =
        if (areAnimationsEnabled) {
            val transition = rememberInfiniteTransition(label = "attente")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec =
                    infiniteRepeatable(animation = tween(SPINNER_PERIOD_MS, easing = LinearEasing)),
                label = "attenteAngle",
            )
        } else {
            null
        }

    Canvas(modifier = Modifier.size(SPINNER_SIZE)) {
        val stroke = Stroke(width = SPINNER_STROKE_WIDTH * density, cap = StrokeCap.Round)
        val inset = stroke.width / 2f
        val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
        val topLeft = Offset(inset, inset)

        drawArc(
            color = color.copy(alpha = SPINNER_TRACK_ALPHA),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
        drawArc(
            color = color,
            // Lu dans le dessin, donc seule la phase de dessin est invalidée à chaque trame.
            startAngle = angle?.value ?: -90f,
            sweepAngle = SPINNER_SWEEP_DEGREES,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
    }
}
