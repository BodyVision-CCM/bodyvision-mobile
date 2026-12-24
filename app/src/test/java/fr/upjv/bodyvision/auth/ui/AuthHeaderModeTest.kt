package fr.upjv.bodyvision.auth.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Hauteurs de fenêtre réelles du Honor 400, à 1264 x 2736 px et 560 dpi. */
private val HONOR_PORTRAIT = 781.dp
private val HONOR_LANDSCAPE = 361.dp

class AuthHeaderModeTest {
    /** Clavier fermé, l'en-tête est complet quelle que soit la taille de l'écran. */
    @Test
    fun `garde l en-tete complet tant que le clavier est ferme`() {
        assertEquals(AuthHeaderMode.NORMAL, headerModeFor(isKeyboardOpen = false, windowHeight = HONOR_PORTRAIT))
        assertEquals(AuthHeaderMode.NORMAL, headerModeFor(isKeyboardOpen = false, windowHeight = HONOR_LANDSCAPE))
        assertEquals(AuthHeaderMode.NORMAL, headerModeFor(isKeyboardOpen = false, windowHeight = 10.dp))
    }

    @Test
    fun `montre le bandeau compact en portrait sur l appareil cible`() {
        assertEquals(
            AuthHeaderMode.COMPACT,
            headerModeFor(isKeyboardOpen = true, windowHeight = HONOR_PORTRAIT),
        )
    }

    /**
     * Le cas que la séance du 24/12 n'avait pas pu voir, R1 n'existant pas encore : en paysage il
     * reste environ 150 dp au-dessus du clavier, moins que les 196 dp du bandeau.
     */
    @Test
    fun `masque le bandeau en paysage sur l appareil cible`() {
        assertEquals(
            AuthHeaderMode.HIDDEN,
            headerModeFor(isKeyboardOpen = true, windowHeight = HONOR_LANDSCAPE),
        )
    }

    /** La frontière est inclusive : à la hauteur exacte, la place est encore suffisante. */
    @Test
    fun `montre le bandeau a la hauteur exacte du seuil`() {
        assertEquals(
            AuthHeaderMode.COMPACT,
            headerModeFor(isKeyboardOpen = true, windowHeight = COMPACT_BAND_MINIMUM_WINDOW_HEIGHT),
        )
    }

    @Test
    fun `masque le bandeau juste en dessous du seuil`() {
        assertEquals(
            AuthHeaderMode.HIDDEN,
            headerModeFor(
                isKeyboardOpen = true,
                windowHeight = COMPACT_BAND_MINIMUM_WINDOW_HEIGHT - 1.dp,
            ),
        )
    }
}
