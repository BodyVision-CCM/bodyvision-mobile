package fr.upjv.bodyvision.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L'arithmétique des quarts de tour, sans Android ni CameraX.
 *
 * C'est elle qui donne l'écart analyse ↔ affichage que l'overlay compense : si elle se trompe d'un
 * cran, le squelette se dessine tourné d'un quart de tour sans qu'aucun message le dise.
 */
class QuarterTurnsTest {
    @Test
    fun `l'ecart de deux rotations est leur difference modulo quatre`() {
        // Les 16 combinaisons, écrites à la main et non calculées par la fonction testée : c'est la
        // seule façon pour l'oracle de pouvoir échouer. Lecture : ligne = analyse, colonne =
        // affichage, valeur attendue = quarts de tour qui mènent du repère de l'analyse à celui de
        // l'affichage.
        val expectedByPair =
            mapOf(
                (QuarterTurns.NONE to QuarterTurns.NONE) to QuarterTurns.NONE,
                (QuarterTurns.NONE to QuarterTurns.QUARTER) to QuarterTurns.THREE_QUARTERS,
                (QuarterTurns.NONE to QuarterTurns.HALF) to QuarterTurns.HALF,
                (QuarterTurns.NONE to QuarterTurns.THREE_QUARTERS) to QuarterTurns.QUARTER,
                (QuarterTurns.QUARTER to QuarterTurns.NONE) to QuarterTurns.QUARTER,
                (QuarterTurns.QUARTER to QuarterTurns.QUARTER) to QuarterTurns.NONE,
                (QuarterTurns.QUARTER to QuarterTurns.HALF) to QuarterTurns.THREE_QUARTERS,
                (QuarterTurns.QUARTER to QuarterTurns.THREE_QUARTERS) to QuarterTurns.HALF,
                (QuarterTurns.HALF to QuarterTurns.NONE) to QuarterTurns.HALF,
                (QuarterTurns.HALF to QuarterTurns.QUARTER) to QuarterTurns.QUARTER,
                (QuarterTurns.HALF to QuarterTurns.HALF) to QuarterTurns.NONE,
                (QuarterTurns.HALF to QuarterTurns.THREE_QUARTERS) to QuarterTurns.THREE_QUARTERS,
                (QuarterTurns.THREE_QUARTERS to QuarterTurns.NONE) to QuarterTurns.THREE_QUARTERS,
                (QuarterTurns.THREE_QUARTERS to QuarterTurns.QUARTER) to QuarterTurns.HALF,
                (QuarterTurns.THREE_QUARTERS to QuarterTurns.HALF) to QuarterTurns.QUARTER,
                (QuarterTurns.THREE_QUARTERS to QuarterTurns.THREE_QUARTERS) to QuarterTurns.NONE,
            )

        expectedByPair.forEach { (pair, expected) ->
            val (analysisRotation, displayRotation) = pair
            assertEquals(
                "analyse ${analysisRotation.degrees}°, affichage ${displayRotation.degrees}°",
                expected,
                analysisRotation - displayRotation,
            )
        }
    }
}
