package fr.upjv.bodyvision.camera.domain

import fr.upjv.bodyvision.core.domain.QuarterTurns
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ce que rend l'`OrientationEventListener` quand l'appareil est à plat. */
private const val ORIENTATION_UNKNOWN = -1

/**
 * Les quatre limites de secteur, et le quart de tour qui attend de l'autre côté de chacune : à 45°
 * on quitte `NONE` pour `THREE_QUARTERS`, à 135° on quitte `THREE_QUARTERS` pour `HALF`, et ainsi de
 * suite jusqu'au retour en `NONE` à 315°.
 */
private val SECTOR_LIMITS =
    listOf(
        Triple(45, QuarterTurns.NONE, QuarterTurns.THREE_QUARTERS),
        Triple(135, QuarterTurns.THREE_QUARTERS, QuarterTurns.HALF),
        Triple(225, QuarterTurns.HALF, QuarterTurns.QUARTER),
        Triple(315, QuarterTurns.QUARTER, QuarterTurns.NONE),
    )

/**
 * L'orientation physique traduite en quart de tour d'analyse, sans Android ni capteur.
 *
 * Deux choses s'y jouent et aucune ne se voit à l'œil sur un appareil : le **sens** de la rotation,
 * qui est inversé, et l'**hystérésis**, dont l'absence se traduirait par une série interrompue à
 * chaque tremblement de la main.
 */
class AnalysisRotationTest {
    @Test
    fun `chaque centre de secteur donne le quart de tour qui redresse l'image`() {
        // Le test du sens, et le seul qui tombe si quelqu'un « corrige » l'inversion. À 90°,
        // l'appareil est tourné d'un quart de tour horaire, donc l'image doit être tournée de 270°
        // pour revenir droite — c'est la convention de `Surface.ROTATION_*`, pas celle de
        // l'appareil. La rotation courante n'a aucune influence ici : chaque angle est au centre de
        // son secteur, donc à 90° de la limite la plus proche.
        assertEquals(QuarterTurns.NONE, analysisRotationFor(QuarterTurns.HALF, 0))
        assertEquals(QuarterTurns.THREE_QUARTERS, analysisRotationFor(QuarterTurns.NONE, 90))
        assertEquals(QuarterTurns.HALF, analysisRotationFor(QuarterTurns.NONE, 180))
        assertEquals(QuarterTurns.QUARTER, analysisRotationFor(QuarterTurns.NONE, 270))
    }

    @Test
    fun `une limite franchie sans depasser la marge garde l'orientation courante`() {
        SECTOR_LIMITS.forEach { (limitDegrees, currentRotation, _) ->
            // +1 : la limite vient d'être franchie, c'est le tremblement qu'on refuse de suivre.
            // +15 : la marge est atteinte **exactement**, et c'est le cas qui distingue `<=` de
            // `<`. Sans lui, la comparaison pourrait changer sans qu'aucun test ne le voie.
            listOf(1, 14, 15).forEach { excessDegrees ->
                assertEquals(
                    "limite $limitDegrees° dépassée de $excessDegrees°",
                    currentRotation,
                    analysisRotationFor(currentRotation, limitDegrees + excessDegrees),
                )
            }
        }
    }

    @Test
    fun `une limite franchie au-dela de la marge fait basculer l'analyse`() {
        SECTOR_LIMITS.forEach { (limitDegrees, currentRotation, nextRotation) ->
            assertEquals(
                "limite $limitDegrees° dépassée de 16°",
                nextRotation,
                analysisRotationFor(currentRotation, limitDegrees + 16),
            )
        }
    }

    @Test
    fun `une orientation indeterminee garde l'orientation courante`() {
        // L'appareil posé à plat : son orientation n'a pas de sens, et la seule conduite juste est
        // de ne toucher à rien. N'importe quelle valeur de repli écrirait une rotation possiblement
        // fausse, et une image tournée de 90° ne se signale par aucun message.
        assertEquals(QuarterTurns.HALF, analysisRotationFor(QuarterTurns.HALF, ORIENTATION_UNKNOWN))
        // Hors contrat de l'écouteur, traité de la même façon plutôt que par une levée : la
        // détection ne doit pas s'arrêter pour une valeur de capteur absurde.
        assertEquals(QuarterTurns.HALF, analysisRotationFor(QuarterTurns.HALF, 360))
        assertEquals(QuarterTurns.HALF, analysisRotationFor(QuarterTurns.HALF, -400))
    }

    @Test
    fun `le passage par zero degre ne cree pas de fausse distance`() {
        // **C'est 310° qui éprouve le repliement, et lui seul.** L'appareil y est à 50° de la
        // verticale, donc dans la zone collante de `NONE` — mais `|310 − 0|` vaut 310, et une
        // distance qui ne replierait pas modulo 360 ferait basculer l'analyse en `QUARTER`. Le
        // domaine 300..314 avec `NONE` est le seul où la décision change, et la régression y est
        // **invisible à l'écran** : l'overlay compenserait, et seule la télémétrie sortirait tournée
        // de 90° par rapport à la gravité, c'est-à-dire exactement ce que ce ticket existe pour
        // empêcher.
        assertEquals(QuarterTurns.NONE, analysisRotationFor(QuarterTurns.NONE, 310))

        // Ces deux-là sont vrais, mais par le court-circuit « même secteur » et non par la
        // distance : 350° et 10° tombent déjà dans le secteur de `NONE`.
        assertEquals(QuarterTurns.NONE, analysisRotationFor(QuarterTurns.NONE, 350))
        assertEquals(QuarterTurns.NONE, analysisRotationFor(QuarterTurns.NONE, 10))

        // Et de l'autre côté, 359° est bien à 179° de 180° : l'hystérésis ne doit pas retenir une
        // rotation que l'appareil a vraiment quittée.
        assertEquals(QuarterTurns.NONE, analysisRotationFor(QuarterTurns.HALF, 359))
    }
}
