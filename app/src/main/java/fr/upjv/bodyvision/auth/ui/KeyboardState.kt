package fr.upjv.bodyvision.auth.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Les trois formes de l'en-tête, communes aux deux écrans d'authentification. */
enum class AuthHeaderMode {
    /** Clavier fermé : le coureur ou la colonne en grand, le titre, l'accroche, Google. */
    NORMAL,

    /** Clavier ouvert, et une fenêtre assez haute : le bandeau compact. */
    COMPACT,

    /** Clavier ouvert sur une fenêtre trop courte : plus que les champs et le bouton. */
    HIDDEN,
}

/**
 * Hauteur de **fenêtre** en deçà de laquelle le bandeau compact n'est pas montré.
 *
 * **Pourquoi la hauteur de fenêtre et non la place qui reste au-dessus du clavier.** La seconde
 * serait plus directe, mais elle **change à chaque trame** pendant l'animation du clavier, et elle
 * traverse le seuil en chemin : en paysage elle part de 361 dp, donc au-dessus de n'importe quel
 * seuil utile, avant de tomber à 151. On verrait le bandeau commencer à apparaître puis se replier
 * à chaque ouverture, et de nouveau à chaque fermeture. La hauteur de fenêtre, elle, ne bouge pas
 * quand le clavier monte : la décision est prise une fois et s'y tient.
 *
 * `WindowInsets.imeAnimationTarget` donnerait la hauteur d'arrivée sans attendre et réglerait le
 * problème autrement, mais il est `@ExperimentalLayoutApi` en Compose 1.11.4, au même titre
 * qu'`isImeVisible`.
 *
 * **D'où vient le chiffre, mesuré sur le Honor 400 le 24/12** et non estimé. Fenêtre de 781 dp en
 * portrait, 361 en paysage. Encart du clavier relevé par `dumpsys window displays`, champ
 * `mType=ime … mInsetsHint` : **295 dp** pour les lettres, **386 dp** pour le panneau d'émojis,
 * **196 dp** en paysage. Barre d'état : **39 dp**, et `safeDrawing` la prend aussi — c'est ce que
 * la première version de ce calcul oubliait.
 *
 * Il faut loger, sous le clavier d'un portrait : le bandeau (160 dp), l'écart qui le sépare du
 * formulaire (14), un groupe « libellé + champ » pour que le champ en cours de saisie reste
 * visible (74), un écart (12), le bouton d'envoi (52), les marges haute et basse de l'écran
 * (14 + 28), la barre d'état (39) et le clavier de lettres (295). Soit **688 dp**, arrondis à 690.
 *
 * **Ce que le seuil ne couvre pas, et c'est une limite connue** : avec le panneau d'émojis, qui
 * fait 91 dp de plus, le bouton d'envoi passe sous la ligne de flottaison. Le champ en cours de
 * saisie, lui, reste visible, et la touche de validation du clavier envoie le formulaire — c'est
 * ce qui rend la situation acceptable plutôt que bloquante.
 *
 * Les deux cas réels sont loin de la limite : 781 dp en portrait sur le Honor, 361 en paysage. Le
 * seuil ne départage pas un cas limite, il sépare deux situations franches.
 */
val COMPACT_BAND_MINIMUM_WINDOW_HEIGHT = 690.dp

/**
 * La forme de l'en-tête, d'après l'état du clavier et la hauteur de la fenêtre.
 *
 * Fonction pure, donc testée sur la JVM : c'est la seule logique de R1 qui puisse l'être.
 */
fun headerModeFor(
    isKeyboardOpen: Boolean,
    windowHeight: Dp,
): AuthHeaderMode =
    when {
        !isKeyboardOpen -> AuthHeaderMode.NORMAL
        windowHeight >= COMPACT_BAND_MINIMUM_WINDOW_HEIGHT -> AuthHeaderMode.COMPACT
        else -> AuthHeaderMode.HIDDEN
    }

/**
 * Observe le clavier **sans API expérimentale**, et rend directement la forme de l'en-tête.
 *
 * `WindowInsets.isImeVisible` serait plus direct, mais il est marqué `@ExperimentalLayoutApi` en
 * Compose 1.11.4 (`WindowInsets.android.kt:294`). `WindowInsets.ime` et `getBottom` sont, eux,
 * publics et stables — `getBottom` est déclaré sur l'interface `WindowInsets` elle-même.
 *
 * **Pourquoi rendre un [AuthHeaderMode] et non les mesures brutes.** La hauteur de l'encart change
 * à chaque trame de l'animation du clavier. Une valeur dérivée qui la contiendrait serait
 * différente à chaque trame, et `derivedStateOf` ne filtrerait rien : l'écran entier se
 * recomposerait quinze à vingt fois par ouverture. Réduite à une énumération de trois valeurs,
 * l'égalité structurelle fait son travail et **seule la bascule recompose**. C'est la leçon de D1,
 * où une valeur de mise en page relue trop souvent avait suffi à dérégler l'écran.
 *
 * La hauteur de fenêtre vient de `LocalWindowInfo.containerSize` : une valeur de **composition**,
 * pas de mesure, donc rien n'est réinjecté d'une phase vers la précédente. Et non de
 * `Configuration.screenHeightDp`, que lint signale à juste titre
 * (`ConfigurationScreenWidthHeight`) — cette valeur applique les encarts différemment selon le
 * `targetSdk` et elle est arrondie au dp, là où le KDoc de `containerSize` recommande son usage
 * « as a breakpoint when changing between UI configurations ».
 */
@Composable
fun rememberAuthHeaderMode(): State<AuthHeaderMode> {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val imeInsets = WindowInsets.ime

    return remember(density, windowInfo, imeInsets) {
        derivedStateOf {
            headerModeFor(
                isKeyboardOpen = imeInsets.getBottom(density) > 0,
                windowHeight = with(density) { windowInfo.containerSize.height.toDp() },
            )
        }
    }
}
