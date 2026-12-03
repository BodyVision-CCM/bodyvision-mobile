package fr.upjv.bodyvision.pose.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import fr.upjv.bodyvision.core.domain.QuarterTurns
import fr.upjv.bodyvision.core.domain.minus
import fr.upjv.bodyvision.pose.domain.PoseFrame
import kotlinx.coroutines.flow.Flow

/** Assez épais pour rester lisible sur une image de caméra, assez fin pour ne pas cacher le corps. */
private val SEGMENT_WIDTH = 4.dp
private val JOINT_RADIUS = 5.dp

/**
 * Le squelette filaire, posé par-dessus l'aperçu et de la même taille que lui.
 *
 * **La pose ne passe pas par l'état de l'écran**, et c'est la raison d'être de ce composable :
 * trente poses par seconde dans un `LiveSessionUiState` recomposeraient tout l'écran — compteurs
 * et bandeau compris — trente fois par seconde. Ici la pose vit dans un état local qui n'est lu
 * que dans la **phase de dessin**, donc une nouvelle pose n'invalide que le dessin.
 *
 * [isMirrored] et les deux rotations sont tout ce qu'on dit du matériel : l'overlay ne connaît ni
 * objectif ni CameraX, et un quart de tour est de la géométrie. C'est l'écran qui déduit le miroir
 * de l'objectif réellement lié, et le `ViewModel` qui publie les deux rotations.
 *
 * **Les deux rotations, et pourquoi deux et pas leur différence.** [analysisRotation] est le repère
 * dans lequel les poses arrivent — l'orientation physique de l'appareil — et [displayRotation] celui
 * dans lequel l'aperçu est dessiné. Leur écart sert à projeter ; mais [analysisRotation] seule sert
 * à autre chose, et c'est pour ça qu'elle arrive entière : elle est une **clé de l'effet de
 * collecte**, parce qu'un changement de repère invalide la pose en main. [displayRotation] n'en est
 * pas une, et c'est exactement la distinction que SCRUM-113 introduit : la pose reste juste, c'est
 * la compensation qui change.
 */
@Composable
fun SkeletonOverlay(
    frames: Flow<PoseFrame>,
    isMirrored: Boolean,
    analysisRotation: QuarterTurns,
    displayRotation: QuarterTurns,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val overlayTurns = analysisRotation - displayRotation

    // `neverEqualPolicy` : la politique par défaut comparerait deux `PoseFrame`, soit une map de
    // 33 entrées, trente fois par seconde, pour un résultat toujours faux. C'est exactement ce
    // que `MlKitPoseSource` reproche à un `StateFlow`.
    val pose = remember { mutableStateOf<PoseFrame?>(null, neverEqualPolicy()) }

    // Lu en composition : la couleur du thème ne change pas d'une image à l'autre.
    val color = MaterialTheme.colorScheme.primary

    LaunchedEffect(frames, isMirrored, analysisRotation, lifecycleOwner) {
        // `repeatOnLifecycle` et non `flowWithLifecycle` : son bloc est **rejoué** à chaque
        // passage au-dessus de STARTED, donc la remise à zéro ci-dessous a lieu aussi au retour
        // depuis l'arrière-plan. Avec `flowWithLifecycle`, seule la collecte interne repartait, et
        // la pose d'avant la mise en veille était redessinée telle quelle pendant les quelques
        // centaines de millisecondes que CameraX met à réouvrir la caméra. Rien ne tourne pendant
        // ce temps : la collecte est annulée sous STARTED.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Trois raisons de repartir sans pose : le retour au premier plan ; la bascule
            // d'objectif, qui change [isMirrored] ; et un changement de rotation d'analyse, qui
            // change le repère des coordonnées. Les trois relancent l'effet entier, et dans les
            // trois cas la pose en main décrit autre chose que ce que l'aperçu montre.
            //
            // **Pour le troisième, l'ordre compte, et Compose le garantit sans le promettre** : la
            // recomposition qui publie le nouvel écart relance aussi cet effet, et si le dessin
            // passait entre les deux, la pose de l'ancien repère serait dessinée avec le nouvel
            // écart — tournée d'un quart de tour. Le `Recomposer` applique ses changements dans un
            // rappel d'animation du `Choreographer`, `AndroidUiDispatcher` vide son trampoline juste
            // après dans le même `doFrame`, `repeatOnLifecycle` reprend en ligne sur
            // `Main.immediate`, et le dessin n'arrive qu'à la traversée. Rien n'est donc dessiné
            // dans l'intervalle — mais c'est un détail du runtime de Compose, pas un contrat, comme
            // l'ordre dont dépend la bascule d'objectif dans `LiveSessionViewModel`. Le seul vrai
            // garde-fou est la vérification sur appareil.
            pose.value = null
            frames.collect { frame -> pose.value = frame }
        }
    }

    Canvas(modifier = modifier) {
        // **La lecture est ici, dans le lambda de dessin, et pas en tête du composable.** Compose
        // suit les trois phases composition → mise en page → dessin : un état lu dans la
        // dernière n'invalide que la dernière.
        val frame = pose.value ?: return@Canvas
        // Avant la première mise en page, la vue n'a pas de taille : l'échelle serait nulle et
        // tous les points se superposeraient en un seul.
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        drawSkeleton(frame, isMirrored, overlayTurns, color)
    }
}

/**
 * Les segments puis les points, comme dans le spike : les disques des articulations restent
 * visibles par-dessus les traits qui s'y rejoignent.
 *
 * Les points sont projetés une fois dans une map intermédiaire, et non à chaque segment : la
 * plupart des points appartiennent à deux segments ou plus, et une projection par extrémité
 * referait le même calcul deux fois par point, trente fois par seconde.
 */
private fun DrawScope.drawSkeleton(
    frame: PoseFrame,
    isMirrored: Boolean,
    quarterTurns: QuarterTurns,
    color: Color,
) {
    val points =
        frame.landmarks.mapValues { (_, landmark) ->
            val point =
                projectOnView(
                    normalizedX = landmark.x,
                    normalizedY = landmark.y,
                    imageSize = frame.imageSize,
                    quarterTurns = quarterTurns,
                    viewWidth = size.width,
                    viewHeight = size.height,
                    isMirrored = isMirrored,
                )
            Offset(point.x, point.y)
        }

    // Hors des boucles : `toPx()` est une conversion de densité, inutile à refaire 68 fois par
    // image.
    val segmentWidth = SEGMENT_WIDTH.toPx()
    val jointRadius = JOINT_RADIUS.toPx()

    POSE_CONNECTIONS.forEach { (start, end) ->
        // Un point non détecté est une clé absente : le segment n'est pas dessiné, et aucun `!!`
        // n'est même possible.
        val from = points[start] ?: return@forEach
        val to = points[end] ?: return@forEach
        drawLine(
            color = color,
            start = from,
            end = to,
            strokeWidth = segmentWidth,
            cap = StrokeCap.Round,
        )
    }

    points.values.forEach { point ->
        drawCircle(color = color, radius = jointRadius, center = point)
    }
}
