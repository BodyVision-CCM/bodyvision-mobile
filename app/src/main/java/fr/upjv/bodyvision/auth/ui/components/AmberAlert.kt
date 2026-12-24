package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.ui.AuthFailure
import fr.upjv.bodyvision.core.ui.theme.AuthAmber
import fr.upjv.bodyvision.core.ui.theme.AuthAmberBackground
import fr.upjv.bodyvision.core.ui.theme.AuthAmberBorder
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.MINIMUM_TOUCH_TARGET

private val ALERT_SHAPE = RoundedCornerShape(12.dp)
private val ALERT_PADDING_HORIZONTAL = 14.dp
private val ALERT_PADDING_VERTICAL = 12.dp
private val ICON_SPACING = 10.dp
private val RETRY_SPACING = 10.dp

/**
 * L'annonce d'un écart, en ambre.
 *
 * **Jamais la couleur seule** : une icône et une phrase l'accompagnent toujours. C'est la règle de
 * la maquette, et c'est aussi ce qui la rend lisible pour qui ne distingue pas l'ambre du reste.
 *
 * `liveRegion` : un lecteur d'écran annonce le message dès qu'il apparaît, sans que l'utilisateur
 * ait à aller le chercher — une erreur qui ne s'annonce pas est une erreur invisible.
 * `Polite` et non `Assertive` : le message n'interrompt pas la lecture en cours, il s'y ajoute.
 *
 * L'icône change avec le cas : un triangle pour un refus, des ondes barrées pour un service muet.
 * Deux situations différentes ne méritent pas le même signe.
 */
@Composable
fun AmberAlert(
    failure: AuthFailure,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "",
) {
    val iconResource =
        when (failure) {
            AuthFailure.ServiceUnreachable -> R.drawable.ic_service_unreachable
            AuthFailure.InvalidCredentials,
            AuthFailure.EmailAlreadyRegistered,
            AuthFailure.PasswordTooLong,
            -> R.drawable.ic_alert_triangle
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(AuthAmberBackground, ALERT_SHAPE)
                .border(1.dp, AuthAmberBorder, ALERT_SHAPE)
                .padding(horizontal = ALERT_PADDING_HORIZONTAL, vertical = ALERT_PADDING_VERTICAL)
                .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(RETRY_SPACING),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ICON_SPACING),
        ) {
            Icon(
                painter = painterResource(iconResource),
                // L'icône ne dit rien que la phrase ne dise déjà : l'annoncer serait un doublon.
                contentDescription = null,
                tint = AuthAmber,
            )
            Text(text = message, style = AuthTypography.Body, color = AuthAmber)
        }

        if (onRetry != null) {
            OutlinedAuthButton(
                label = retryLabel,
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().heightIn(min = MINIMUM_TOUCH_TARGET),
            )
        }
    }
}
