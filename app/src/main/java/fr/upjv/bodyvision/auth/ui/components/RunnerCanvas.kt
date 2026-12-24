package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.JOINT_COUNT
import fr.upjv.bodyvision.auth.domain.LitJoints
import fr.upjv.bodyvision.core.ui.theme.AuthBlue
import fr.upjv.bodyvision.core.ui.theme.AuthBoneDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthJointDim
import fr.upjv.bodyvision.core.ui.theme.AuthNight

/**
 * Le repère de la maquette : `viewBox="20 0 270 300"`. Les coordonnées ci-dessous sont celles du
 * fichier, recopiées sans retouche ; c'est la transformation qui les amène à l'écran, une fois,
 * et nulle part ailleurs.
 */
private const val VIEW_BOX_X = 20f
private const val VIEW_BOX_WIDTH = 270f
private const val VIEW_BOX_HEIGHT = 300f

private const val HEAD_RADIUS = 7f
private const val JOINT_RADIUS = 5.5f
private const val HALO_RADIUS = 11f
private const val DIM_JOINT_RADIUS = 4.5f

private const val LIT_BONE_WIDTH = 2.6f
private const val DIM_BONE_WIDTH = 1.4f
private const val HAIRLINE_WIDTH = 1.5f

/** Rebond d'allumage : 300 ms, de 0,6 à 1, avec le dépassement de la maquette. */
private const val SNAP_DURATION_MS = 300
private const val SNAP_FROM = 0.6f
private val SNAP_EASING = CubicBezierEasing(0.2f, 1.6f, 0.4f, 1f)

/** Balayage : une ligne qui descend et remonte, de −40 à 300 dans le repère, en 3,2 s. */
private const val SCAN_DURATION_MS = 3200
private const val SCAN_FROM = -40f
private const val SCAN_TO = 300f
private const val SCAN_X_START = 40f
private const val SCAN_X_END = 270f
private const val SCAN_OPACITY = 0.55f
private const val SCAN_WIDTH = 1.2f
private val SCAN_EASING = CubicBezierEasing(0.5f, 0f, 0.5f, 1f)

private val DIM_BONE_DASH = floatArrayOf(3f, 5f)

/**
 * Le coureur de l'écran de connexion : treize articulations qui s'allument avec la saisie.
 *
 * **Ne reçoit que des entiers.** Ni l'e-mail ni le mot de passe ne descendent jusqu'ici : le
 * compte est calculé par la fonction pure `litJoints`, dans le `ViewModel`. Ce composable est donc
 * sautable, et une frappe qui n'allume rien de nouveau ne le redessine pas.
 *
 * Les deux valeurs animées — le rebond et le balayage — sont lues **dans la lambda de dessin**, pas
 * en composition : seule la phase de dessin est invalidée à chaque trame, l'écran n'est pas
 * recomposé.
 *
 * @param areAnimationsEnabled faux quand l'utilisateur a supprimé les animations. Le balayage n'est
 *   alors **pas dessiné du tout**, et le rebond est sauté. Voir `rememberAreAnimationsEnabled`.
 * @param showScanLine faux sur l'écran de réussite, où la maquette met l'opacité du balayage à zéro
 *   — la lecture est finie, il n'y a plus rien à balayer.
 */
@Composable
fun RunnerCanvas(
    lit: LitJoints,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    showScanLine: Boolean = true,
) {
    val snap = remember { Animatable(1f) }

    // Rejoué à chaque articulation nouvellement allumée, comme la maquette rejoue son animation
    // CSS quand l'élément apparaît.
    LaunchedEffect(lit, areAnimationsEnabled) {
        if (!areAnimationsEnabled || lit.total == 0) {
            snap.snapTo(1f)
            return@LaunchedEffect
        }
        snap.snapTo(SNAP_FROM)
        snap.animateTo(1f, tween(SNAP_DURATION_MS, easing = SNAP_EASING))
    }

    // `null` quand les animations sont coupées : il n'y a alors aucune `InfiniteTransition` en
    // composition, donc rien qui puisse sauter à sa valeur de fin et laisser une ligne figée.
    val scanY: State<Float>? =
        if (areAnimationsEnabled && showScanLine) {
            val transition = rememberInfiniteTransition(label = "balayage")
            transition.animateFloat(
                initialValue = SCAN_FROM,
                targetValue = SCAN_TO,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(SCAN_DURATION_MS, easing = SCAN_EASING),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "balayageY",
            )
        } else {
            null
        }

    val description =
        pluralStringResource(R.plurals.auth_lit_joints_description, lit.total, lit.total, JOINT_COUNT)

    // `clipToBounds` règle l'écart E2 de la séance du 24/12 : le balayage part de −40 dans le
    // repère, donc au-dessus du cadre. Un SVG découpe à ses bords de lui-même ; un `Canvas` de
    // Compose ne découpe rien, et la ligne allait se dessiner par-dessus l'en-tête de l'écran.
    Canvas(
        modifier =
            modifier
                .clipToBounds()
                .semantics { contentDescription = description },
    ) {
        // `min` et centrage : c'est ce que fait un SVG avec son `preserveAspectRatio` par défaut.
        // Sans ça le coureur serait étiré, puisque la zone de dessin n'a pas le rapport du repère.
        val scale = minOf(size.width / VIEW_BOX_WIDTH, size.height / VIEW_BOX_HEIGHT)
        val originX = (size.width - VIEW_BOX_WIDTH * scale) / 2f
        val originY = (size.height - VIEW_BOX_HEIGHT * scale) / 2f

        fun place(point: Offset) =
            Offset(
                x = originX + (point.x - VIEW_BOX_X) * scale,
                y = originY + point.y * scale,
            )

        // Le balayage passe derrière le squelette, comme dans la maquette où il est tracé en
        // premier. `scanY.value` est lu ici, donc dans la phase de dessin.
        if (scanY != null) {
            val y = originY + scanY.value * scale
            drawLine(
                color = AuthGreen.copy(alpha = SCAN_OPACITY),
                start = Offset(originX + (SCAN_X_START - VIEW_BOX_X) * scale, y),
                end = Offset(originX + (SCAN_X_END - VIEW_BOX_X) * scale, y),
                strokeWidth = SCAN_WIDTH * scale,
            )
        }

        RUNNER_BONES.forEach { (from, to) ->
            val isLit = isRunnerJointLit(from, lit) && isRunnerJointLit(to, lit)
            drawLine(
                color = if (isLit) AuthBlue else AuthBoneDim,
                start = place(RUNNER_JOINTS[from]),
                end = place(RUNNER_JOINTS[to]),
                strokeWidth = (if (isLit) LIT_BONE_WIDTH else DIM_BONE_WIDTH) * scale,
                cap = StrokeCap.Round,
                pathEffect =
                    if (isLit) {
                        null
                    } else {
                        PathEffect.dashPathEffect(DIM_BONE_DASH.map { it * scale }.toFloatArray())
                    },
            )
        }

        RUNNER_JOINTS.forEachIndexed { index, joint ->
            val center = place(joint)
            if (isRunnerJointLit(index, lit)) {
                // Le rebond ne s'applique qu'à la dernière articulation allumée de chaque moitié :
                // c'est celle qui vient d'apparaître, et c'est elle que la maquette fait rebondir.
                val factor = if (isRunnerJointMostRecentlyLit(index, lit)) snap.value else 1f
                drawLitJoint(center, index, factor, scale)
            } else {
                drawDimJoint(center, scale)
            }
        }
    }
}

private fun DrawScope.drawLitJoint(
    center: Offset,
    index: Int,
    factor: Float,
    scale: Float,
) {
    drawCircle(
        color = AuthGreen.copy(alpha = 0.35f),
        radius = HALO_RADIUS * scale * factor,
        center = center,
        style = Stroke(width = HAIRLINE_WIDTH * scale),
    )
    val radius = if (index == RUNNER_HEAD_INDEX) HEAD_RADIUS else JOINT_RADIUS
    drawCircle(color = AuthGreen, radius = radius * scale * factor, center = center)
}

private fun DrawScope.drawDimJoint(
    center: Offset,
    scale: Float,
) {
    drawCircle(color = AuthNight, radius = DIM_JOINT_RADIUS * scale, center = center)
    drawCircle(
        color = AuthJointDim,
        radius = DIM_JOINT_RADIUS * scale,
        center = center,
        style = Stroke(width = HAIRLINE_WIDTH * scale),
    )
}
