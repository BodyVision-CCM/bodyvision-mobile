package fr.upjv.bodyvision.pose.ui

import fr.upjv.bodyvision.core.domain.QuarterTurns
import fr.upjv.bodyvision.pose.domain.UprightImageSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tolérance d'un calcul en virgule flottante, sans rapport avec un seuil métier. */
private const val DELTA = 1e-3f

/** L'image redressée du projet en portrait : 640x480 analysé, axes échangés par la rotation. */
private val IMAGE = UprightImageSize(width = 480, height = 640)

/**
 * Un point **près du coin haut gauche** de l'image analysée, et volontairement pas au centre : un
 * point central est invariant par rotation, donc il ne distingue aucun des quatre écarts.
 */
private const val CORNER_X = 0.1f
private const val CORNER_Y = 0.05f

/** Vue carrée : avec une image en 3:4 ou en 4:3, elle garantit un recadrage sur un axe ou l'autre. */
private const val SQUARE_VIEW_SIDE = 1000f

/**
 * La projection `FILL_CENTER`, sans Compose ni appareil.
 *
 * C'est la fonction qui décide si le squelette tombe sur le corps ou à côté, et elle est pure :
 * elle se teste donc entièrement sur la JVM, là où la vérification sur l'appareil ne dit que
 * « ça a l'air bon ».
 */
class PoseProjectionTest {
    @Test
    fun `un meme rapport d'aspect ne recadre rien`() {
        // Vue deux fois l'image, même rapport : les deux échelles valent 2, donc aucun débord et
        // aucun décalage. L'image remplit exactement la vue.
        val topLeft = project(0f, 0f, viewWidth = 960f, viewHeight = 1280f)
        val bottomRight = project(1f, 1f, viewWidth = 960f, viewHeight = 1280f)

        assertEquals(0f, topLeft.x, DELTA)
        assertEquals(0f, topLeft.y, DELTA)
        assertEquals(960f, bottomRight.x, DELTA)
        assertEquals(1280f, bottomRight.y, DELTA)
    }

    @Test
    fun `une vue plus large que l'image la recadre en haut et en bas`() {
        // Vue carrée 1000x1000 pour une image en 3:4. L'échelle retenue est celle de la largeur
        // (2,083), donc la hauteur dessinée fait 1333 px pour 1000 disponibles : 167 px sortent
        // en haut et autant en bas. Avec le `min`, on aurait deux bandes vides à la place.
        val top = project(0f, 0f, viewWidth = 1000f, viewHeight = 1000f)
        val bottom = project(1f, 1f, viewWidth = 1000f, viewHeight = 1000f)

        assertEquals("la largeur est remplie", 0f, top.x, DELTA)
        assertEquals("la largeur est remplie", 1000f, bottom.x, DELTA)
        assertEquals(-166.667f, top.y, DELTA)
        assertEquals(1166.667f, bottom.y, DELTA)
    }

    @Test
    fun `une vue plus haute que l'image la recadre a gauche et a droite`() {
        // Vue 480x1000 : l'échelle retenue est celle de la hauteur (1,5625), donc la largeur
        // dessinée fait 750 px pour 480 disponibles, et 135 px sortent de chaque côté.
        val left = project(0f, 0f, viewWidth = 480f, viewHeight = 1000f)
        val right = project(1f, 1f, viewWidth = 480f, viewHeight = 1000f)

        assertEquals(-135f, left.x, DELTA)
        assertEquals(615f, right.x, DELTA)
        assertEquals("la hauteur est remplie", 0f, left.y, DELTA)
        assertEquals("la hauteur est remplie", 1000f, right.y, DELTA)
    }

    @Test
    fun `le centre de l'image tombe au centre de la vue malgre le recadrage`() {
        // Le débord est centré, donc le milieu reste le milieu. C'est ce qui attrape un décalage
        // oublié : avec un décalage à zéro, ce point partirait vers le haut de la vue.
        val center = project(0.5f, 0.5f, viewWidth = 1000f, viewHeight = 1000f)

        assertEquals(500f, center.x, DELTA)
        assertEquals(500f, center.y, DELTA)
    }

    @Test
    fun `le miroir echange les deux moities de la vue sans toucher a la hauteur`() {
        // Un point à 0,2 vu en miroir doit se poser là où se poserait un point à 0,8 sans
        // miroir : c'est la définition d'un retournement horizontal autour du milieu.
        val mirrored = project(0.2f, 0.3f, viewWidth = 960f, viewHeight = 1280f, isMirrored = true)
        val expected = project(0.8f, 0.3f, viewWidth = 960f, viewHeight = 1280f)

        assertEquals(expected.x, mirrored.x, DELTA)
        assertEquals("le miroir ne touche pas l'axe vertical", expected.y, mirrored.y, DELTA)
    }

    @Test
    fun `un point hors cadre se projette hors de la vue sans etre borne`() {
        // ML Kit continue d'estimer un poignet sorti du cadre. Le borner le poserait sur le bord
        // de l'écran, au milieu d'un segment, et le squelette aurait l'air cassé plutôt
        // qu'incomplet.
        val beyondRight = project(1.25f, 0.5f, viewWidth = 960f, viewHeight = 1280f)
        val beforeLeft = project(-0.1f, 0.5f, viewWidth = 960f, viewHeight = 1280f)

        assertEquals(1200f, beyondRight.x, DELTA)
        assertEquals(-96f, beforeLeft.x, DELTA)
        assertTrue("au-delà du bord droit", beyondRight.x > 960f)
        assertTrue("avant le bord gauche", beforeLeft.x < 0f)
    }

    // Les six tests ci-dessus sont ceux de SCRUM-36 : ils décrivent maintenant le cas « écart nul »,
    // c'est-à-dire l'analyse et l'aperçu dans le même repère. Aucune de leurs valeurs attendues n'a
    // changé. Les six qui suivent couvrent les trois autres écarts, avec et sans miroir.
    //
    // L'échelle est la même partout : image 480x640 ou 640x480 dans une vue carrée de 1000, donc
    // `max(1000/480, 1000/640) = 2,0833`. Le grand côté dessiné fait alors 1333 px pour 1000
    // disponibles, d'où 166,67 px rognés de chaque côté sur cet axe-là, et rien sur l'autre.

    @Test
    fun `un ecart d'un quart de tour tourne le point et echange les axes de l'image`() {
        // Écart de 90° : (x, y) devient (1 − y, x), soit (0,95 ; 0,1), dans une image **640x480**.
        // L'échange largeur/hauteur doit avoir lieu avant le FILL_CENTER, sinon l'échelle serait
        // calculée sur l'image debout. x = 0,95 × 640 × 2,0833 − 166,67 ; y = 0,1 × 480 × 2,0833.
        // Le point sort de la vue par la droite, et c'est juste : les 166,67 px de débord sont
        // rognés, donc 95 % de la largeur est au-delà du bord.
        val point = projectCorner(QuarterTurns.QUARTER)

        assertEquals(1100f, point.x, DELTA)
        assertEquals(100f, point.y, DELTA)
    }

    @Test
    fun `un ecart d'un demi-tour renverse les deux axes sans echanger l'image`() {
        // (x, y) devient (1 − x, 1 − y), soit (0,9 ; 0,95), dans une image restée **480x640**.
        // x = 0,9 × 480 × 2,0833 ; y = 0,95 × 640 × 2,0833 − 166,67.
        val point = projectCorner(QuarterTurns.HALF)

        assertEquals(900f, point.x, DELTA)
        assertEquals(1100f, point.y, DELTA)
    }

    @Test
    fun `un ecart de trois quarts de tour tourne dans l'autre sens`() {
        // (x, y) devient (y, 1 − x), soit (0,05 ; 0,9), dans une image **640x480**. C'est ce test
        // et celui du quart de tour qui, ensemble, figent le **sens** : avec le sens inverse, leurs
        // deux résultats s'échangent.
        val point = projectCorner(QuarterTurns.THREE_QUARTERS)

        assertEquals(-100f, point.x, DELTA)
        assertEquals(900f, point.y, DELTA)
    }

    @Test
    fun `le miroir precede le quart de tour`() {
        // Le miroir s'applique dans le repère de l'**analyse** : x devient 0,9 d'abord, et c'est
        // seulement ensuite que la rotation l'emmène sur l'autre axe. (0,9 ; 0,05) tourné d'un quart
        // de tour donne (0,95 ; 0,9), donc le même x qu'en arrière et un y renversé.
        //
        // **Ce test et celui des trois quarts de tour avec miroir sont les deux seuls qui figent
        // l'ordre** : avec l'ordre inverse — rotation puis miroir — leurs deux résultats
        // s'échangent, et ils tombent ensemble. Le demi-tour avec miroir, lui, donne la même valeur
        // dans les deux ordres, parce qu'un demi-tour commute avec un retournement : il ne garde
        // rien de cette propriété, et il ne faut pas compter sur lui pour ça.
        val point = projectCorner(QuarterTurns.QUARTER, isMirrored = true)

        assertEquals(1100f, point.x, DELTA)
        assertEquals(900f, point.y, DELTA)
    }

    @Test
    fun `le miroir precede le demi-tour`() {
        // (0,9 ; 0,05) renversé deux fois donne (0,1 ; 0,95) dans une image 480x640.
        val point = projectCorner(QuarterTurns.HALF, isMirrored = true)

        assertEquals(100f, point.x, DELTA)
        assertEquals(1100f, point.y, DELTA)
    }

    @Test
    fun `le miroir precede les trois quarts de tour`() {
        // (0,9 ; 0,05) tourné de trois quarts de tour donne (0,05 ; 0,1) dans une image 640x480.
        val point = projectCorner(QuarterTurns.THREE_QUARTERS, isMirrored = true)

        assertEquals(-100f, point.x, DELTA)
        assertEquals(100f, point.y, DELTA)
    }
}

private fun project(
    normalizedX: Float,
    normalizedY: Float,
    viewWidth: Float,
    viewHeight: Float,
    isMirrored: Boolean = false,
    quarterTurns: QuarterTurns = QuarterTurns.NONE,
): ViewPoint =
    projectOnView(
        normalizedX = normalizedX,
        normalizedY = normalizedY,
        imageSize = IMAGE,
        quarterTurns = quarterTurns,
        viewWidth = viewWidth,
        viewHeight = viewHeight,
        isMirrored = isMirrored,
    )

/** Le point du coin, projeté dans la vue carrée, pour l'écart donné. */
private fun projectCorner(
    quarterTurns: QuarterTurns,
    isMirrored: Boolean = false,
): ViewPoint =
    project(
        normalizedX = CORNER_X,
        normalizedY = CORNER_Y,
        viewWidth = SQUARE_VIEW_SIDE,
        viewHeight = SQUARE_VIEW_SIDE,
        isMirrored = isMirrored,
        quarterTurns = quarterTurns,
    )
