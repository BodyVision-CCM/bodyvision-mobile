package fr.upjv.bodyvision.camera.domain

import fr.upjv.bodyvision.core.domain.QuarterTurns
import kotlin.math.abs
import kotlin.math.min

private const val FULL_TURN_DEGREES = 360

private const val LANDSCAPE_START_DEGREES = 45
private const val REVERSE_PORTRAIT_START_DEGREES = 135
private const val REVERSE_LANDSCAPE_START_DEGREES = 225
private const val PORTRAIT_START_DEGREES = 315

/**
 * Demi-largeur d'un secteur. Vaut 45 comme [LANDSCAPE_START_DEGREES], et ce n'est pas une
 * duplication : les deux disent la même géométrie sous deux angles — la limite du premier secteur
 * d'un côté, la distance d'une limite au centre de son secteur de l'autre. Seule la seconde a un
 * sens ici.
 */
private const val SECTOR_HALF_WIDTH_DEGREES = 45

/**
 * Zone morte ajoutée de part et d'autre du secteur courant : on n'en sort qu'après avoir dépassé sa
 * limite de 15°, ce qui rend le secteur collant sur 120° au lieu de 90.
 *
 * **Pourquoi une marge du tout.** Avec des limites sèches, un téléphone tenu à 44-46° bascule à
 * chaque tremblement, et une bascule n'est pas cosmétique : elle oublie la pose en vol, termine la
 * série en cours et écrit son fichier. Rater une vraie bascule un court instant coûte moins cher que
 * d'en inventer dix — et ce court instant n'est pas la marge qui fixe le plancher, c'est la période
 * du capteur : `OrientationEventListener` demande `SENSOR_DELAY_NORMAL`, soit 200 ms.
 *
 * **Pourquoi 15 et pas 5 ni 40.** Une main qui tient un téléphone dérive de quelques degrés, et
 * l'`OrientationEventListener` rapporte des angles entiers bruités du même ordre : une marge de
 * l'ordre du degré ne servirait à rien. Et 15° garde la décision non ambiguë — pour atteindre le
 * centre du secteur voisin, à 90°, il faut dépasser la limite de 45°, soit trois fois la marge.
 * Aucun angle ne rend donc deux valeurs également collantes, et il n'existe aucun régime
 * d'oscillation à moins de bouger de 30°.
 *
 * **Ce qu'elle coûte, et c'est écrit dans `docs/plan-s6.md`** : l'erreur d'alignement maximale de
 * l'image analysée passe de 45° à 60° par rapport à la verticale.
 */
private const val HYSTERESIS_MARGIN_DEGREES = 15

/**
 * L'orientation physique de l'appareil, telle que la rend un `OrientationEventListener`, traduite en
 * quart de tour à poser sur `ImageAnalysis.targetRotation` — **avec hystérésis**.
 *
 * Le sens est inversé, et c'est voulu : un appareil tourné d'un quart de tour horaire donne
 * [QuarterTurns.THREE_QUARTERS], parce que la valeur décrit la rotation **de l'image** qu'il faut
 * appliquer pour la remettre droite, pas celle de l'appareil. Les quatre limites — 45, 135, 225 et
 * 315 — sont celles de `UseCase.snapToSurfaceRotation` de CameraX, égalités comprises ; on écrit la
 * nôtre uniquement parce que celle de CameraX n'a aucune hystérésis.
 *
 * [orientationDegrees] vaut `ORIENTATION_UNKNOWN` ou 0..359, c'est le contrat de
 * l'`OrientationEventListener`. Tout ce qui sort de 0..359 — donc le `-1` de l'appareil posé à plat,
 * dont l'orientation est indéterminée — **garde la rotation courante**, comme le faisait
 * `surfaceRotationFor` avant SCRUM-36 : n'importe quelle valeur de repli écrirait une rotation
 * possiblement fausse, et une image tournée de 90° ne se signale par aucun message. C'est aussi ce
 * qui évite d'importer `android.view.OrientationEventListener` ici, et donc ce qui garde cette
 * fonction testable sur la JVM.
 *
 * Fonction pure, sans `Context` ni `ImageAnalysis` : c'est l'une des deux décisions à risque de
 * SCRUM-113, et la seule des deux qui soit entièrement éprouvable hors appareil — l'autre, la
 * projection, vit dans `pose/ui`.
 */
fun analysisRotationFor(
    currentRotation: QuarterTurns,
    orientationDegrees: Int,
): QuarterTurns {
    if (orientationDegrees !in 0 until FULL_TURN_DEGREES) return currentRotation

    val snappedRotation = snappedRotationFor(orientationDegrees)
    if (snappedRotation == currentRotation) return currentRotation

    val distanceToCurrent = angularDistance(orientationDegrees, uprightOrientationOf(currentRotation))
    val isCurrentStillSticky = distanceToCurrent <= SECTOR_HALF_WIDTH_DEGREES + HYSTERESIS_MARGIN_DEGREES
    return if (isCurrentStillSticky) currentRotation else snappedRotation
}

/** Le quart de tour du secteur dans lequel tombe l'angle, sans hystérésis : les limites sèches. */
private fun snappedRotationFor(orientationDegrees: Int): QuarterTurns =
    when {
        orientationDegrees < LANDSCAPE_START_DEGREES -> QuarterTurns.NONE
        orientationDegrees < REVERSE_PORTRAIT_START_DEGREES -> QuarterTurns.THREE_QUARTERS
        orientationDegrees < REVERSE_LANDSCAPE_START_DEGREES -> QuarterTurns.HALF
        orientationDegrees < PORTRAIT_START_DEGREES -> QuarterTurns.QUARTER
        else -> QuarterTurns.NONE
    }

/**
 * L'angle physique auquel [rotation] est la bonne : c'est **ici, et à un seul endroit**, que vit le
 * renversement de sens. Un appareil à 90° — tourné d'un quart de tour horaire — demande une image
 * tournée de 270°.
 */
private fun uprightOrientationOf(rotation: QuarterTurns): Int =
    (FULL_TURN_DEGREES - rotation.degrees) % FULL_TURN_DEGREES

/**
 * La plus courte distance angulaire entre deux angles, dans 0..180. C'est elle qui traite le passage
 * par 0° sans condition particulière : 359° est à 1° de 0°, et non à 359°.
 */
private fun angularDistance(
    from: Int,
    to: Int,
): Int {
    val gap = abs(from - to) % FULL_TURN_DEGREES
    return min(gap, FULL_TURN_DEGREES - gap)
}
