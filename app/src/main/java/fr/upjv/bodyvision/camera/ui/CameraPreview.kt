package fr.upjv.bodyvision.camera.ui

import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.upjv.bodyvision.camera.data.CameraLens
import fr.upjv.bodyvision.camera.data.CameraSessionBinder
import fr.upjv.bodyvision.camera.data.FrameAnalysis
import fr.upjv.bodyvision.core.domain.QuarterTurns

/**
 * Aperçu de la caméra, pour l'objectif [lens].
 *
 * C'est aussi d'ici que vient l'affichage dont la liaison a besoin : la `PreviewView` est le seul
 * objet qui sache sur quel écran elle est posée. Depuis SCRUM-113 cet affichage n'oriente plus
 * l'analyse — il dit dans quel repère l'aperçu est dessiné, donc quel écart l'overlay doit
 * compenser.
 *
 * `PreviewView` est une `View` de l'ancien monde : [AndroidView] est le pont qui la pose dans
 * un arbre Compose. Le [DisposableEffect] est ce qui donne à la liaison la même durée de vie
 * que le composable — elle est faite quand il entre dans la composition et défaite quand il en
 * sort, y compris quand il en sort parce que l'écran affiche autre chose.
 *
 * [lens] fait partie des clés de cet effet : changer d'objectif défait la liaison et la refait,
 * ce qui est exactement ce que CameraX demande. Rien d'autre n'est recréé pour autant — ni le
 * détecteur ML Kit, ni son exécuteur, qui appartiennent au `ViewModel`.
 *
 * [analysis] vient du `ViewModel` et non d'un `remember` : l'analyseur et son exécuteur
 * survivent à la rotation, alors que cette liaison est refaite à chaque quart de tour.
 *
 * [onCameraUnbound] est appelé juste après que la liaison a été défaite. C'est le seul moment où
 * l'on sait qu'aucune image de la liaison précédente ne peut plus être livrée ; à qui ça sert et
 * pourquoi, c'est au `ViewModel` de le savoir — cette couche n'a pas à connaître la source de
 * poses.
 *
 * [onAnalysisRotationChanged] est la discontinuité qui ne passe **pas** par là : l'appareil tourné
 * sans que l'affichage suive ne change pas la configuration, donc cet effet n'est pas rejoué, alors
 * que l'analyse se met bien à rendre des coordonnées dans un autre repère.
 * [onDisplayRotationChanged], lui, n'annonce plus qu'un changement d'affichage : les données n'en
 * dépendent plus.
 *
 * [analysisRotation] est un **fournisseur** et surtout pas une clé de cet effet. Deux raisons, et
 * les deux comptent : une rotation ne doit pas refaire la liaison caméra — c'est tout l'objet de ce
 * ticket, l'appareil tourne sans que la session soit reconfigurée — et la valeur doit être lue au
 * moment de la liaison, pas à la composition, où elle serait périmée d'une trame.
 */
@Composable
fun CameraPreview(
    lens: CameraLens,
    analysis: FrameAnalysis,
    analysisRotation: () -> QuarterTurns,
    onCameraUnavailable: () -> Unit,
    onCameraRecoveringChanged: (Boolean) -> Unit,
    onCameraUnbound: () -> Unit,
    onAnalysisRotationChanged: (QuarterTurns) -> Unit,
    onDisplayRotationChanged: (QuarterTurns) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView =
        remember {
            PreviewView(context).also {
                // Explicite, alors que c'est déjà le défaut de `PreviewView` : la projection de
                // l'overlay reproduit ce mode d'échelle à la main, et les deux ne doivent pas
                // pouvoir diverger au gré d'un défaut de bibliothèque.
                it.scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }
    val binder = remember { CameraSessionBinder(context) }

    AndroidView(factory = { previewView }, modifier = modifier)

    // Les rappels et le fournisseur de rotation ne sont pas des clés, pas plus que les trois
    // autres : ils pointent tous vers le même `ViewModel`, et en faire des clés referait la liaison
    // caméra à chaque recomposition si leur identité changeait.
    DisposableEffect(binder, lifecycleOwner, previewView, analysis, lens) {
        binder.bind(
            lifecycleOwner = lifecycleOwner,
            surfaceProvider = previewView.surfaceProvider,
            lens = lens,
            // L'affichage de la vue, relu à chaque fois : il est nul tant que la vue n'est pas
            // attachée à une fenêtre, et c'est celui-là que `PreviewView` suit pour orienter
            // l'aperçu.
            displayProvider = { previewView.display },
            analysisRotation = analysisRotation,
            analysis = analysis,
            onUnavailable = onCameraUnavailable,
            onRecoveringChanged = onCameraRecoveringChanged,
            onAnalysisRotationChanged = onAnalysisRotationChanged,
            onDisplayRotationChanged = onDisplayRotationChanged,
        )
        onDispose {
            binder.unbind()
            onCameraUnbound()
        }
    }
}
