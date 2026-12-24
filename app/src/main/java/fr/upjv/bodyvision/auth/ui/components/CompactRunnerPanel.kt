package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.JOINT_COUNT
import fr.upjv.bodyvision.auth.domain.LitJoints
import fr.upjv.bodyvision.core.ui.theme.AuthBlue
import fr.upjv.bodyvision.core.ui.theme.AuthBoneDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthJointDim
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthNight
import fr.upjv.bodyvision.core.ui.theme.AuthPanelBackground
import fr.upjv.bodyvision.core.ui.theme.AuthPanelBorder
import fr.upjv.bodyvision.core.ui.theme.AuthPlaceholder
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import fr.upjv.bodyvision.core.ui.theme.COMPACT_BAND_HEIGHT

/**
 * Repère de `SaisieConnexion.dc.html` : `viewBox="70 22 216 276"`. Plus serré que celui de l'état
 * au repos, pour que le coureur remplisse un panneau deux fois moins large.
 */
private const val VIEW_BOX_X = 70f
private const val VIEW_BOX_Y = 22f
private const val VIEW_BOX_WIDTH = 216f
private const val VIEW_BOX_HEIGHT = 276f

/**
 * Largeur du panneau du coureur. Réduite avec la hauteur du bandeau — voir [COMPACT_BAND_HEIGHT] —
 * pour que le repère du coureur le remplisse sans bandes vides : 216 sur 276 dans le repère donne
 * un rapport de 0,78, soit 125 dp pour 160 de haut.
 */
private val PANEL_WIDTH = 132.dp
private val PANEL_SHAPE = RoundedCornerShape(18.dp)
private val PANEL_SPACING = 14.dp

/** Rayons de la maquette compacte : plus gros qu'au repos, pour rester lisibles en petit. */
private const val HEAD_RADIUS = 9f
private const val JOINT_RADIUS = 7.5f
private const val HALO_RADIUS = 14f
private const val DIM_JOINT_RADIUS = 6f
private const val HALO_WIDTH = 2f
private const val LIT_BONE_WIDTH = 3.4f
private const val DIM_BONE_WIDTH = 2f

private const val SNAP_DURATION_MS = 300
private const val SNAP_FROM = 0.6f
private val SNAP_EASING = CubicBezierEasing(0.2f, 1.6f, 0.4f, 1f)

/** Le balayage part de 0 et non de −40 : dans un panneau découpé, il n'a plus à entrer par le haut. */
private const val SCAN_DURATION_MS = 3200
private const val SCAN_FROM = 0f
private const val SCAN_TO = 300f
private const val SCAN_X_START = 40f
private const val SCAN_X_END = 300f
private const val SCAN_OPACITY = 0.55f
private const val SCAN_WIDTH = 1.6f
private val SCAN_EASING = CubicBezierEasing(0.5f, 0f, 0.5f, 1f)

private val DIM_BONE_DASH = floatArrayOf(4f, 6f)

private val COUNTER_SIZE = 44.sp
private val COUNTER_TOTAL_SIZE = 26.sp
private val LOGO_SIZE = 18.sp

/**
 * Le bandeau de l'écran de connexion quand le clavier est ouvert.
 *
 * Il existe pour une raison précise : au repos, le coureur est en haut et le champ qu'on remplit
 * est en bas, sous le clavier — l'animation la plus parlante de l'écran est donc invisible au
 * moment exact où elle a un sens. C'est la remarque R1 de la séance du 24/12.
 *
 * **Lit exactement les mêmes valeurs que l'état au repos** : le `LitJoints` du `ViewModel`, calculé
 * par la fonction pure du domaine. Seuls le repère et les rayons changent.
 */
@Composable
fun CompactRunnerPanel(
    lit: LitJoints,
    guidance: String,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(COMPACT_BAND_HEIGHT),
        horizontalArrangement = Arrangement.spacedBy(PANEL_SPACING),
    ) {
        CompactRunnerCanvas(
            lit = lit,
            areAnimationsEnabled = areAnimationsEnabled,
            modifier =
                Modifier
                    .width(PANEL_WIDTH)
                    .fillMaxHeight()
                    .clip(PANEL_SHAPE)
                    .background(AuthPanelBackground)
                    .border(1.dp, AuthPanelBorder, PANEL_SHAPE),
        )

        Column(
            modifier = Modifier.fillMaxHeight().padding(top = 4.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BodyVisionWordmark(fontSize = LOGO_SIZE)
            Column {
                Text(
                    text =
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = AuthGreen, fontSize = COUNTER_SIZE)) {
                                append(lit.total.toString())
                            }
                            withStyle(SpanStyle(color = AuthPlaceholder, fontSize = COUNTER_TOTAL_SIZE)) {
                                append(" / $JOINT_COUNT")
                            }
                        },
                    style = AuthTypography.Counter,
                )
                Text(
                    text = guidance,
                    style = AuthTypography.Caption,
                    color = AuthMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun CompactRunnerCanvas(
    lit: LitJoints,
    areAnimationsEnabled: Boolean,
    modifier: Modifier,
) {
    val snap = remember { Animatable(1f) }

    LaunchedEffect(lit, areAnimationsEnabled) {
        if (!areAnimationsEnabled || lit.total == 0) {
            snap.snapTo(1f)
            return@LaunchedEffect
        }
        snap.snapTo(SNAP_FROM)
        snap.animateTo(1f, tween(SNAP_DURATION_MS, easing = SNAP_EASING))
    }

    val scanY: State<Float>? =
        if (areAnimationsEnabled) {
            val transition = rememberInfiniteTransition(label = "balayageCompact")
            transition.animateFloat(
                initialValue = SCAN_FROM,
                targetValue = SCAN_TO,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(SCAN_DURATION_MS, easing = SCAN_EASING),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "balayageCompactY",
            )
        } else {
            null
        }

    val description =
        pluralStringResource(R.plurals.auth_lit_joints_description, lit.total, lit.total, JOINT_COUNT)

    // `clip(PANEL_SHAPE)` est déjà posé par l'appelant sur ce même nœud : le balayage est donc
    // découpé au cadre du panneau, et ne peut pas en sortir. C'est l'écart E2 traité ici aussi.
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val scale = minOf(size.width / VIEW_BOX_WIDTH, size.height / VIEW_BOX_HEIGHT)
        val originX = (size.width - VIEW_BOX_WIDTH * scale) / 2f
        val originY = (size.height - VIEW_BOX_HEIGHT * scale) / 2f

        fun place(point: Offset) =
            Offset(
                x = originX + (point.x - VIEW_BOX_X) * scale,
                y = originY + (point.y - VIEW_BOX_Y) * scale,
            )

        if (scanY != null) {
            val y = originY + (scanY.value - VIEW_BOX_Y) * scale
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
                val factor = if (isRunnerJointMostRecentlyLit(index, lit)) snap.value else 1f
                drawCompactLitJoint(center, index, factor, scale)
            } else {
                drawCompactDimJoint(center, scale)
            }
        }
    }
}

private fun DrawScope.drawCompactLitJoint(
    center: Offset,
    index: Int,
    factor: Float,
    scale: Float,
) {
    drawCircle(
        color = AuthGreen.copy(alpha = 0.35f),
        radius = HALO_RADIUS * scale * factor,
        center = center,
        style = Stroke(width = HALO_WIDTH * scale),
    )
    val radius = if (index == RUNNER_HEAD_INDEX) HEAD_RADIUS else JOINT_RADIUS
    drawCircle(color = AuthGreen, radius = radius * scale * factor, center = center)
}

private fun DrawScope.drawCompactDimJoint(
    center: Offset,
    scale: Float,
) {
    drawCircle(color = AuthNight, radius = DIM_JOINT_RADIUS * scale, center = center)
    drawCircle(
        color = AuthJointDim,
        radius = DIM_JOINT_RADIUS * scale,
        center = center,
        style = Stroke(width = HALO_WIDTH * scale),
    )
}
