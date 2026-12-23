package fr.upjv.bodyvision.pose.ui

import fr.upjv.bodyvision.core.domain.QuarterTurns
import fr.upjv.bodyvision.pose.domain.UprightImageSize
import kotlin.math.max

/**
 * Projette un point normalisé 0..1 de l'image **analysée** vers les pixels de la vue, en
 * reproduisant le `FILL_CENTER` de `PreviewView`.
 *
 * Trois étapes, dans cet ordre, et l'ordre est le sujet de ce fichier : le miroir, puis l'écart de
 * rotation, puis l'échelle.
 *
 * **1. Le miroir est un retournement d'affichage, jamais de données** : [isMirrored] remplace x par
 * `1 - x` dans le repère de l'analyse, et nulle part ailleurs. Les coordonnées de la pose restent
 * dans le repère de l'image, ce que le contrat de télémétrie exige.
 *
 * **2. [quarterTurns] est l'écart entre le repère de l'analyse et celui de l'affichage**, en quarts
 * de tour horaires : `analysisRotation - displayRotation`. Depuis SCRUM-113 l'analyse suit
 * l'orientation physique de l'appareil et l'aperçu suit la rotation d'affichage ; les deux
 * coïncident la plupart du temps, l'écart est alors nul, et cette fonction se comporte exactement
 * comme avant. Ils divergent quand la rotation automatique est coupée, quand l'appareil refuse une
 * orientation — le portrait inversé du Honor 400 — ou le temps d'une animation de rotation.
 *
 * **Pourquoi le miroir *avant* la rotation, et pourquoi le même écart sert aux deux objectifs.**
 * `PreviewView` retourne l'image frontale horizontalement dans le repère de l'**affichage**, donc
 * après rotation. Or un retournement et une rotation ne commutent pas : `M ∘ R_θ = R_−θ ∘ M`. En
 * sortant le miroir vers l'amont, l'angle change donc de signe — et ce changement de signe annule
 * exactement celui que CameraX applique à la frontale, où la rotation relative vaut
 * `capteur + cible` contre `capteur − cible` en arrière. Le même quart de tour sert ainsi aux deux
 * objectifs, sans aucun `if` sur l'objectif. La démonstration complète, sources de CameraX à
 * l'appui, est dans `docs/plan-s6.md`.
 *
 * Ce que les tests gardent exactement, parce qu'une promesse trop large ne vaut rien : **deux** des
 * six cas avec écart figent l'ordre — le quart de tour et les trois quarts de tour **avec** miroir,
 * qui échangent leurs résultats si on inverse les deux étapes. Le demi-tour, lui, commute avec le
 * miroir et n'en garde rien : son résultat est le même dans les deux ordres.
 *
 * **3. L'échelle est le `max` des deux rapports**, et c'est tout le sujet de `FILL_CENTER` : il
 * remplit la vue et laisse déborder l'axe en trop hors du cadre, là où un `min` laisserait deux
 * bandes vides. Le débord est centré, d'où un décalage négatif sur l'axe rogné. Elle est calculée
 * sur la taille **après** rotation : un écart d'un quart de tour échange largeur et hauteur, et
 * l'oublier donnerait une échelle calculée sur une image couchée.
 *
 * **Aucun bornage** : un point hors cadre se projette hors de la vue, et c'est voulu. ML Kit
 * continue d'estimer un point sorti du cadre ; le ramener sur le bord poserait un poignet au milieu
 * de l'écran.
 *
 * Suppose que l'aperçu et l'analyse couvrent la même zone du capteur, ce qui tient parce que les
 * deux cas d'usage sont en 4:3, et qu'aucun `ViewPort` n'est posé — avec un `ViewPort`, l'aperçu
 * n'afficherait qu'un recadrage de l'image et il faudrait le projeter lui aussi.
 */
fun projectOnView(
    normalizedX: Float,
    normalizedY: Float,
    imageSize: UprightImageSize,
    quarterTurns: QuarterTurns,
    viewWidth: Float,
    viewHeight: Float,
    isMirrored: Boolean,
): ViewPoint {
    val mirroredX = if (isMirrored) 1f - normalizedX else normalizedX
    val (rotatedX, rotatedY) = rotatedNormalized(mirroredX, normalizedY, quarterTurns)
    val displayedSize = imageSize.rotatedBy(quarterTurns)

    val imageWidth = displayedSize.width.toFloat()
    val imageHeight = displayedSize.height.toFloat()

    val scale = max(viewWidth / imageWidth, viewHeight / imageHeight)
    val horizontalOffset = (viewWidth - imageWidth * scale) / 2f
    val verticalOffset = (viewHeight - imageHeight * scale) / 2f

    return ViewPoint(
        x = rotatedX * imageWidth * scale + horizontalOffset,
        y = rotatedY * imageHeight * scale + verticalOffset,
    )
}

/**
 * Le point tourné de [quarterTurns] dans le sens **horaire**, en coordonnées normalisées.
 *
 * La table se vérifie sur un coin : à 90°, `(0, 0)` donne `(1, 0)`, c'est-à-dire le coin haut gauche
 * qui part en haut à droite — ce que fait une image tournée d'un quart de tour horaire.
 *
 * Une seule table pour les deux coordonnées, et non deux fonctions : écrites séparément, elles
 * pourraient décrire deux sens de rotation opposés sans qu'aucun appel ne s'en plaigne.
 */
private fun rotatedNormalized(
    normalizedX: Float,
    normalizedY: Float,
    quarterTurns: QuarterTurns,
): Pair<Float, Float> =
    when (quarterTurns) {
        QuarterTurns.NONE -> normalizedX to normalizedY
        QuarterTurns.QUARTER -> (1f - normalizedY) to normalizedX
        QuarterTurns.HALF -> (1f - normalizedX) to (1f - normalizedY)
        QuarterTurns.THREE_QUARTERS -> normalizedY to (1f - normalizedX)
    }

/**
 * La taille de l'image une fois tournée : les axes sont échangés pour un quart de tour, gardés pour
 * une rotation droite.
 *
 * Privée et locale, alors que `uprightImageSizeOf` fait le même échange dans `pose/data` : l'une
 * part d'une rotation d'image ML Kit, l'autre d'un écart d'affichage. Deux raisons différentes de
 * faire la même chose aujourd'hui, donc pas une duplication à factoriser.
 */
private fun UprightImageSize.rotatedBy(quarterTurns: QuarterTurns): UprightImageSize =
    when (quarterTurns) {
        QuarterTurns.QUARTER, QuarterTurns.THREE_QUARTERS -> UprightImageSize(width = height, height = width)
        QuarterTurns.NONE, QuarterTurns.HALF -> this
    }
