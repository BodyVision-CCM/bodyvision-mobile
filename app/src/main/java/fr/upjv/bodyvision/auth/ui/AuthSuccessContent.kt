package fr.upjv.bodyvision.auth.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.LOWER_JOINT_COUNT
import fr.upjv.bodyvision.auth.domain.LitJoints
import fr.upjv.bodyvision.auth.domain.UPPER_JOINT_COUNT
import fr.upjv.bodyvision.auth.ui.components.BodyVisionWordmark
import fr.upjv.bodyvision.auth.ui.components.PrimaryAuthButton
import fr.upjv.bodyvision.auth.ui.components.RunnerCanvas
import fr.upjv.bodyvision.auth.ui.components.dottedBackdrop
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_BOTTOM
import fr.upjv.bodyvision.core.ui.theme.AUTH_SCREEN_PADDING_HORIZONTAL
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthOnGreen
import fr.upjv.bodyvision.core.ui.theme.AuthOnNight
import fr.upjv.bodyvision.core.ui.theme.AuthTypography

private val SCREEN_PADDING_TOP = 26.dp

/** Marge entre le logo et la zone du squelette, reprise du `margin-top: 18px` de la maquette. */
private val SKELETON_AREA_SPACING = 18.dp

/**
 * Hauteur du squelette **en portrait**, celle de la maquette.
 *
 * C'est un plafond, pas une hauteur figée : en paysage, 430 dp dépassent à eux seuls la hauteur
 * utile de l'écran, et le bouton « Ouvrir la caméra » — le seul chemin vers la séance live — se
 * retrouverait posé sous le bord, sans que rien ne le laisse deviner.
 */
private val SKELETON_AREA_HEIGHT = 430.dp

/** Le squelette ne prend jamais plus de la moitié de la hauteur disponible. */
private const val SKELETON_MAX_HEIGHT_FRACTION = 0.55f

/**
 * Proportions du cadre de visée dans sa zone, relevées sur `Bienvenue.dc.html` : un cadre de
 * 320 x 420 dans une zone de 342 de large — 390 moins deux fois 24 de marge — et 430 de haut.
 *
 * Il est **encastré**, et c'est l'écart E4 de la séance du 24/12 : rempli à ras bord, il venait
 * toucher le logo au-dessus et le titre en dessous.
 */
private const val FRAME_WIDTH_FRACTION = 320f / 342f
private const val FRAME_HEIGHT_FRACTION = 420f / 430f

/** Le cadre de visée se resserre à l'arrivée : de 1,18 à 1 en 700 ms. */
private const val FRAME_DURATION_MS = 700
private const val FRAME_FROM = 1.18f
private val FRAME_EASING = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)
private const val FRAME_STROKE_WIDTH = 3f
private const val FRAME_CORNER = 48f
private const val FRAME_VIEW_BOX = 420f

private val TITLE_SPACING = 18.dp
private val SUBTITLE_SPACING = 10.dp
private val BUTTON_SPACING = 24.dp
private val CAMERA_ICON_SIZE = 20.dp

/**
 * Ce qui remplace le formulaire quand la connexion ou l'inscription a réussi.
 *
 * **Ce n'est pas une destination**, c'est un état de l'écran courant : la navigation ne bouge
 * qu'au bouton « Ouvrir la caméra », qui est le seul chemin vers la séance live.
 *
 * Le squelette est le coureur de la connexion, allumé en entier et sans balayage — la lecture est
 * finie, il n'y a plus rien à parcourir.
 */
@Composable
fun AuthSuccessContent(
    areAnimationsEnabled: Boolean,
    onOpenCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .dottedBackdrop()
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // La hauteur disponible est lue ici, **hors du défilement** : à l'intérieur d'une colonne
        // défilante elle n'est plus bornée. Elle ne sert qu'à plafonner le squelette, et n'est
        // jamais réinjectée comme hauteur minimale — c'est ce que faisait le squelette de
        // disposition retiré après la séance du 24/12.
        val skeletonHeight = minOf(SKELETON_AREA_HEIGHT, maxHeight * SKELETON_MAX_HEIGHT_FRACTION)

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = AUTH_SCREEN_PADDING_HORIZONTAL,
                        end = AUTH_SCREEN_PADDING_HORIZONTAL,
                        top = SCREEN_PADDING_TOP,
                        bottom = AUTH_SCREEN_PADDING_BOTTOM,
                    ),
        ) {
            BodyVisionWordmark()

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = SKELETON_AREA_SPACING)
                        .height(skeletonHeight)
                        // Le cadre de visée **part à 1,18** et se resserre : sans découpe, il
                        // déborderait de 33 dp en haut et en bas pendant 700 ms, donc par-dessus
                        // le logo et le titre. C'est l'écart E4, qui n'était corrigé qu'à l'état
                        // d'arrivée.
                        .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                ViewfinderFrame(
                    areAnimationsEnabled = areAnimationsEnabled,
                    modifier =
                        Modifier
                            .fillMaxWidth(FRAME_WIDTH_FRACTION)
                            .fillMaxHeight(FRAME_HEIGHT_FRACTION),
                )
                RunnerCanvas(
                    lit = LitJoints(UPPER_JOINT_COUNT, LOWER_JOINT_COUNT),
                    areAnimationsEnabled = areAnimationsEnabled,
                    showScanLine = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Text(
                text = stringResource(R.string.auth_success_title),
                style = AuthTypography.Title,
                color = AuthOnNight,
                modifier = Modifier.padding(top = TITLE_SPACING),
            )
            Text(
                text = stringResource(R.string.auth_success_subtitle),
                style = AuthTypography.Body,
                color = AuthMuted,
                modifier = Modifier.padding(top = SUBTITLE_SPACING),
            )

            // Un écart fixe, et non un `weight` : celui-ci est illégal dans une colonne défilante,
            // dont la hauteur n'est pas bornée.
            Spacer(modifier = Modifier.height(BUTTON_SPACING))

            PrimaryAuthButton(
                label = stringResource(R.string.auth_open_camera),
                onClick = onOpenCamera,
                isEnabled = true,
                isSubmitting = false,
                areAnimationsEnabled = areAnimationsEnabled,
                leadingIcon = { CameraIcon() },
            )
        }
    }
}

/**
 * Les quatre coins du cadre de visée, qui se resserrent à l'arrivée.
 *
 * Animation **finie** : quand les animations sont supprimées, le cadre est simplement dessiné à sa
 * taille d'arrivée. Contrairement au balayage, il n'y a rien à retirer — un cadre immobile est son
 * état normal.
 */
@Composable
private fun ViewfinderFrame(
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(1f) }

    LaunchedEffect(areAnimationsEnabled) {
        if (!areAnimationsEnabled) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        scale.snapTo(FRAME_FROM)
        scale.animateTo(1f, tween(FRAME_DURATION_MS, easing = FRAME_EASING))
    }

    Canvas(modifier = modifier) {
        val unit = minOf(size.width, size.height) / FRAME_VIEW_BOX
        // `scale.value` est lu ici, dans le dessin : la trame qui change n'invalide que le dessin.
        val factor = scale.value
        val halfWidth = size.width / 2f * factor
        val halfHeight = size.height / 2f * factor
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val corner = FRAME_CORNER * unit

        val left = centerX - halfWidth
        val right = centerX + halfWidth
        val top = centerY - halfHeight
        val bottom = centerY + halfHeight

        val path =
            Path().apply {
                moveTo(left, top + corner)
                lineTo(left, top)
                lineTo(left + corner, top)

                moveTo(right - corner, top)
                lineTo(right, top)
                lineTo(right, top + corner)

                moveTo(right, bottom - corner)
                lineTo(right, bottom)
                lineTo(right - corner, bottom)

                moveTo(left + corner, bottom)
                lineTo(left, bottom)
                lineTo(left, bottom - corner)
            }

        drawPath(
            path = path,
            color = AuthGreen,
            style =
                Stroke(
                    width = FRAME_STROKE_WIDTH * unit,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
        )
    }
}

/** L'icône de caméra du bouton, pour que l'action se lise aussi sans le texte. */
@Composable
private fun CameraIcon() {
    Icon(
        painter = painterResource(R.drawable.ic_camera),
        contentDescription = null,
        tint = AuthOnGreen,
        modifier = Modifier.size(CAMERA_ICON_SIZE),
    )
}
