package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.upjv.bodyvision.R
import fr.upjv.bodyvision.auth.domain.PASSWORD_MAX_LENGTH
import fr.upjv.bodyvision.auth.domain.VERTEBRA_COUNT
import fr.upjv.bodyvision.auth.domain.passwordCounterBound
import fr.upjv.bodyvision.core.ui.theme.AuthAmber
import fr.upjv.bodyvision.core.ui.theme.AuthBlue
import fr.upjv.bodyvision.core.ui.theme.AuthBoneDim
import fr.upjv.bodyvision.core.ui.theme.AuthDim
import fr.upjv.bodyvision.core.ui.theme.AuthGreen
import fr.upjv.bodyvision.core.ui.theme.AuthJointDim
import fr.upjv.bodyvision.core.ui.theme.AuthMuted
import fr.upjv.bodyvision.core.ui.theme.AuthNight
import fr.upjv.bodyvision.core.ui.theme.AuthPanelBackground
import fr.upjv.bodyvision.core.ui.theme.AuthPanelBorder
import fr.upjv.bodyvision.core.ui.theme.AuthPlaceholder
import fr.upjv.bodyvision.core.ui.theme.AuthTypography
import kotlin.math.sin

/** Repère de `SaisieInscription.dc.html` : `viewBox="0 0 300 48"`. */
private const val VIEW_BOX_WIDTH = 300f
private const val VIEW_BOX_HEIGHT = 48f

private val PANEL_SHAPE = RoundedCornerShape(18.dp)
private val SPINE_HEIGHT = 48.dp

private const val VERTEBRA_THICKNESS = 12f
private const val HAIRLINE_WIDTH = 1.5f
private const val LIT_LINK_WIDTH = 2.4f
private const val DIM_LINK_WIDTH = 1.4f

private const val SNAP_DURATION_MS = 300
private const val SNAP_FROM = 0.5f
private val SNAP_EASING = CubicBezierEasing(0.2f, 1.6f, 0.4f, 1f)

private val DIM_LINK_DASH = floatArrayOf(2f, 4f)

private val COUNTER_SIZE = 30.sp
private val COUNTER_TOTAL_SIZE = 19.sp

/** Une vertèbre couchée : son centre, et sa longueur le long de l'axe vertical. */
private data class LyingVertebra(
    val center: Offset,
    val length: Float,
)

/**
 * La colonne **couchée**, calculée une fois par la formule relevée dans la maquette compacte :
 * centre x = 19 + 30i, centre y = 24 + 4,94·sin((i/9)·π·1,6 − 0,4), longueur = 14 + 0,9i.
 *
 * C'est la **même courbe** que la colonne verticale de l'état au repos, transposée d'un quart de
 * tour et d'amplitude réduite — le bandeau ne fait que 48 dp de haut, contre 250 pour la colonne
 * debout. La vertèbre garde son grand axe perpendiculaire à la colonne : horizontale quand la
 * colonne est debout, verticale quand elle est couchée.
 */
private val LYING_SPINE =
    List(VERTEBRA_COUNT) { index ->
        LyingVertebra(
            center =
                Offset(
                    x = 19f + index * 30f,
                    y = 24f + 4.94f * sin((index / (VERTEBRA_COUNT - 1).toFloat()) * Math.PI.toFloat() * 1.6f - 0.4f),
                ),
            length = 14f + index * 0.9f,
        )
    }

/**
 * Le bandeau de l'écran d'inscription quand le clavier est ouvert.
 *
 * Même raison d'être que [CompactRunnerPanel] : au repos, la colonne est en haut et le champ qu'on
 * remplit est sous le clavier. Elle se couche pour tenir dans la hauteur qui reste.
 *
 * Lit le **même** `litVertebrae` que l'état au repos : seuls le repère et l'orientation changent.
 */
@Composable
fun CompactSpinePanel(
    litCount: Int,
    passwordLength: Int,
    missingCount: Int,
    areAnimationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(PANEL_SHAPE)
                .background(AuthPanelBackground)
                .border(1.dp, AuthPanelBorder, PANEL_SHAPE)
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(R.string.auth_compact_spine_title),
                style = AuthTypography.Caption,
                color = AuthMuted,
            )
            // **Le compte réel**, et non `litCount`, qui est plafonné à dix parce qu'il n'y a
            // que dix vertèbres à allumer. Afficher le compte plafonné donnait « 10 / 10 » pour
            // quatorze caractères et rendait le dépassement de 128 invisible : c'est l'écart E6
            // de la séance du 24/12. La borne et la couleur suivent la même règle qu'au repos.
            val isTooLong = passwordLength > PASSWORD_MAX_LENGTH
            Text(
                text =
                    buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = if (isTooLong) AuthAmber else AuthDim,
                                fontSize = COUNTER_SIZE,
                            ),
                        ) {
                            append(passwordLength.toString())
                        }
                        withStyle(SpanStyle(color = AuthPlaceholder, fontSize = COUNTER_TOTAL_SIZE)) {
                            append(" / ${passwordCounterBound(passwordLength)}")
                        }
                    },
                style = AuthTypography.Counter,
            )
        }

        LyingSpineCanvas(
            litCount = litCount,
            areAnimationsEnabled = areAnimationsEnabled,
            modifier = Modifier.fillMaxWidth().height(SPINE_HEIGHT).padding(top = 8.dp),
        )

        Text(
            text =
                if (missingCount == 0) {
                    stringResource(R.string.auth_compact_spine_standing)
                } else {
                    pluralStringResource(
                        R.plurals.auth_compact_spine_missing,
                        missingCount,
                        missingCount,
                    )
                },
            style = AuthTypography.Hint,
            color = AuthDim,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun LyingSpineCanvas(
    litCount: Int,
    areAnimationsEnabled: Boolean,
    modifier: Modifier,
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

        // Les liaisons d'abord, pour qu'elles passent sous les vertèbres. Elles relient le flanc
        // droit d'une vertèbre au flanc gauche de la suivante.
        LYING_SPINE.zipWithNext().forEachIndexed { index, (left, right) ->
            val isLit = index + 1 < litCount
            drawLine(
                color = if (isLit) AuthBlue else AuthBoneDim,
                start = place(left.center.copy(x = left.center.x + VERTEBRA_THICKNESS / 2f)),
                end = place(right.center.copy(x = right.center.x - VERTEBRA_THICKNESS / 2f)),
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

        LYING_SPINE.forEachIndexed { index, vertebra ->
            val isLit = index < litCount
            val factor = if (isLit && index == litCount - 1) snap.value else 1f
            val width = VERTEBRA_THICKNESS * scale * factor
            val height = vertebra.length * scale * factor
            val center = place(vertebra.center)
            val topLeft = Offset(center.x - width / 2f, center.y - height / 2f)
            val vertebraSize = Size(width, height)
            val corner = CornerRadius(width / 2f)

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
