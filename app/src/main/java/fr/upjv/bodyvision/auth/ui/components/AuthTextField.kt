package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.core.ui.theme.AUTH_FIELD_HEIGHT
import fr.upjv.bodyvision.core.ui.theme.AuthFieldBackground
import fr.upjv.bodyvision.core.ui.theme.AuthFieldBorder
import fr.upjv.bodyvision.core.ui.theme.AuthFieldBorderValid
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthLabel
import fr.upjv.bodyvision.core.ui.theme.AuthOnNight
import fr.upjv.bodyvision.core.ui.theme.AuthPlaceholder
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.MINIMUM_TOUCH_TARGET

private val FIELD_SHAPE = RoundedCornerShape(14.dp)
private val FIELD_PADDING_HORIZONTAL = 16.dp
private val LABEL_SPACING = 7.dp
private val FIELD_BORDER_WIDTH = 1.5.dp

/**
 * Un champ de la maquette : son libellé, sa boîte arrondie, et éventuellement une action à droite
 * du libellé.
 *
 * `BasicTextField` avec une valeur et un rappel, et non un `TextFieldState` : **le mot de passe ne
 * doit vivre que dans le `ViewModel`**, et un `TextFieldState` est un objet du runtime Compose, qui
 * a sa place dans la composition, pas dans un porteur d'écran. Un `String` immuable suffit, et la
 * surcharge utilisée ici n'est pas dépréciée en foundation 1.11.4.
 *
 * Ni `TextField` ni `OutlinedTextField` de Material : ils imposent leurs marges internes et leurs
 * couleurs de rôle, et la maquette demande une boîte de 52 dp qu'ils ne savent pas faire sans
 * contorsion.
 */
@Composable
fun AuthTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    contentType: ContentType,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
    isValid: Boolean = false,
    fieldHeight: Dp = AUTH_FIELD_HEIGHT,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LABEL_SPACING),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = AuthTypography.Label, color = AuthLabel)
            trailingAction?.invoke()
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = AuthTypography.Field.copy(color = AuthOnNight),
            cursorBrush = SolidColor(AuthGreen),
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = keyboardActions,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(fieldHeight)
                    .background(AuthFieldBackground, FIELD_SHAPE)
                    .border(
                        width = FIELD_BORDER_WIDTH,
                        color = if (isValid) AuthFieldBorderValid else AuthFieldBorder,
                        shape = FIELD_SHAPE,
                    ).padding(horizontal = FIELD_PADDING_HORIZONTAL)
                    // Le remplissage automatique est bien exposé en Compose 1.11.4, et sans opt-in :
                    // `ContentType.EmailAddress`, `.Password` et `.NewPassword` sont publics, et la
                    // propriété sémantique `contentType` aussi.
                    .semantics { this.contentType = contentType },
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = AuthTypography.Field,
                            color = AuthPlaceholder,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/**
 * La bascule « Afficher / Masquer » posée à droite du libellé du mot de passe.
 *
 * **48 dp et non les 32 px de la maquette** : c'est le minimum d'une cible tactile, et la maquette
 * a tort ici. `widthIn` autant que `heightIn`, parce qu'un libellé court ne doit pas faire une
 * cible étroite.
 */
@Composable
fun PasswordVisibilityToggle(
    label: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = MINIMUM_TOUCH_TARGET).widthIn(min = MINIMUM_TOUCH_TARGET),
    ) {
        Text(text = label, style = AuthTypography.Label, color = AuthGreen)
    }
}

/** Les points à la place des caractères, quand le mot de passe est masqué. */
fun passwordTransformation(isVisible: Boolean): VisualTransformation =
    if (isVisible) VisualTransformation.None else PasswordVisualTransformation()
