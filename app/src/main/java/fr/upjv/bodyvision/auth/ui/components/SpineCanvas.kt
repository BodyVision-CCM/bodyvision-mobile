package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.VERTEBRA_COUNT
import fr.upjv.bodyvision.core.ui.theme.AuthBlue
import fr.upjv.bodyvision.core.ui.theme.AuthBoneDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthJointDim
import fr.upjv.bodyvision.core.ui.theme.AuthNight
import kotlin.math.sin

/** Repère de la maquette : `viewBox="0 0 74 250"`, et la colonne l'occupe en entier. */
private const val VIEW_BOX_WIDTH = 74f
private const val VIEW_BOX_HEIGHT = 250f

private const val VERTEBRA_HEIGHT = 12f
private const val VERTEBRA_HALF_HEIGHT = VERTEBRA_HEIGHT / 2f
private const val HAIRLINE_WIDTH = 1.5f
private const val LIT_LINK_WIDTH = 2.4f
private const val DIM_LINK_WIDTH = 1.4f

private const val SNAP_DURATION_MS = 300
private const val SNAP_FROM = 0.5f
private val SNAP_EASING = CubicBezierEasing(0.2f, 1.6f, 0.4f, 1f)

private val DIM_LINK_DASH = floatArrayOf(2f, 4f)

/** Une vertèbre : son centre et sa largeur, dans le repère de la maquette. */
private data class Vertebra(
    val center: Offset,
    val width: Float,
)

/**
 * La colonne, calculée une fois au chargement de la classe par la formule de la maquette :
 * `y = 14 + 24i`, `x = 37 + 9·sin((i/9)·π·1,6 − 0,4)`, `largeur = 22 + 1,6i`.
 *
 * Le sinus donne l'ondulation, l'élargissement progressif donne la perspective d'une colonne vue de
 * face. Rien de tout ça ne dépend de la saisie, donc rien n'a à être recalculé au dessin.
 */
private val SPINE =
    List(VERTEBRA_COUNT) { index ->
        Vertebra(
            center =
                Offset(
                    x = 37f + 9f * sin((index / (VERTEBRA_COUNT - 1).toFloat()) * Math.PI.toFloat() * 1.6f - 0.4f),
                    y = 14f + index * 24f,
                ),
            width = 22f + index * 1.6f,
        )
    }

/**
 * La colonne de dix vertèbres de l'écran d'inscription, qui se remplit caractère par caractère.
 *
 * Comme le coureur, ne reçoit **qu'un entier** : le compte vient de `litVertebrae`, une fonction
 * pure du domaine. Le mot de passe ne descend pas jusqu'au dessin.
 */
@Composable
fun SpineCanvas(
    litCount: Int,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val snap = remember { Animatable(1f) }

    LaunchedEffect(litCount, areAnimationsEnabled) {
        if (!areAnimationsEnabled || litCount == 0) {
            snap.snapTo(1f)
            return@LaunchedEffect
        }
        snap.snapTo(SNAP_FROM)
        snap.animateTo(1f, tween(SNAP_DURATION_MS, easing = SNAP_EASING))
    }

    val description =
        pluralStringResource(
            R.plurals.auth_lit_vertebrae_description,
            litCount,
            litCount,
            VERTEBRA_COUNT,
        )

    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val scale = minOf(size.width / VIEW_BOX_WIDTH, size.height / VIEW_BOX_HEIGHT)
        val originX = (size.width - VIEW_BOX_WIDTH * scale) / 2f
        val originY = (size.height - VIEW_BOX_HEIGHT * scale) / 2f

        fun place(point: Offset) = Offset(originX + point.x * scale, originY + point.y * scale)

        // Les liaisons d'abord, pour qu'elles passent sous les vertèbres : elles partent du bas
        // d'une vertèbre et arrivent en haut de la suivante.
        SPINE.zipWithNext().forEachIndexed { index, (upper, lower) ->
            val isLit = index + 1 < litCount
            drawLine(
                color = if (isLit) AuthBlue else AuthBoneDim,
                start = place(upper.center.copy(y = upper.center.y + VERTEBRA_HALF_HEIGHT)),
                end = place(lower.center.copy(y = lower.center.y - VERTEBRA_HALF_HEIGHT)),
                strokeWidth = (if (isLit) LIT_LINK_WIDTH else DIM_LINK_WIDTH) * scale,
                cap = StrokeCap.Round,
                pathEffect =
                    if (isLit) {
                        null
                    } else {
                        PathEffect.dashPathEffect(DIM_LINK_DASH.map { it * scale }.toFloatArray())
                    },
            )
        }

        SPINE.forEachIndexed { index, vertebra ->
            val isLit = index < litCount
            // Seule la dernière allumée rebondit : c'est celle que le caractère vient de poser.
            val factor = if (isLit && index == litCount - 1) snap.value else 1f
            val width = vertebra.width * scale * factor
            val height = VERTEBRA_HEIGHT * scale * factor
            val center = place(vertebra.center)
            val topLeft = Offset(center.x - width / 2f, center.y - height / 2f)
            // Surtout pas `size` : ce nom est déjà celui de la zone de dessin dans un `DrawScope`,
            // et l'ombrer ici ferait un piège pour la prochaine ligne qui voudrait la vraie taille.
            val vertebraSize = Size(width, height)
            val corner = CornerRadius(height / 2f)

            if (isLit) {
                drawRoundRect(AuthGreen, topLeft, vertebraSize, corner)
            } else {
                drawRoundRect(AuthNight, topLeft, vertebraSize, corner)
                drawRoundRect(
                    color = AuthJointDim,
                    topLeft = topLeft,
                    size = vertebraSize,
                    cornerRadius = corner,
                    style = Stroke(width = HAIRLINE_WIDTH * scale),
                )
            }
        }
    }
}
