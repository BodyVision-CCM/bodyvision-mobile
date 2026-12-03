package fr.upjv.bodyvision.pose.data

import android.media.Image
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import fr.upjv.bodyvision.camera.data.FrameAnalysis
import fr.upjv.bodyvision.metrics.data.ThroughputProbe
import fr.upjv.bodyvision.pose.domain.PoseFrame
import fr.upjv.bodyvision.pose.domain.UprightImageSize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "MlKitPoseSource"

/**
 * Nom du thread d'analyse, court à dessein : `ps` tronque les noms de thread à 15 caractères, et
 * c'est par ce nom qu'on vérifie sur l'appareil qu'aucun thread d'analyse ne survit à [close].
 */
private const val ANALYSIS_THREAD_NAME = "bv-pose"

/**
 * Une panne de l'analyse se répète à chaque image : on journalise la première occurrence, puis
 * une sur cent. Trente lignes par seconde noieraient le logcat et masqueraient le reste.
 */
private const val THROTTLED_LOG_PERIOD = 100

/**
 * Une inférence lancée, et ce qu'il faut garder de l'image pour lire son résultat : les
 * dimensions redressées et l'horodatage, qui ne seront plus lisibles sur l'`ImageProxy` une fois
 * celui-ci fermé.
 *
 * [startNanos] est l'instant pris **juste avant** `process()` : c'est l'origine de la latence
 * d'inférence, et elle est portée ici parce que c'est l'écouteur de succès, sur un autre tour de
 * l'exécuteur, qui la refermera.
 */
private class StartedInference(
    val task: Task<Pose>,
    val size: UprightImageSize,
    val timestampNanos: Long,
    val startNanos: Long,
)

/**
 * La boucle de détection, reprise du spike SCRUM-22 dont elle garde le cœur mesuré.
 *
 * Possède le détecteur ML Kit **et** l'exécuteur d'analyse : les écouteurs de `Task` tournent
 * sur cet exécuteur, donc les deux ont la même durée de vie. Rien ici n'est créé dans un
 * composable, même avec `remember` : un `remember` ne survit pas à un changement de
 * configuration, et chaque rotation recréerait le détecteur en redéclenchant les 30 secondes
 * de chauffe ML Kit.
 *
 * Aucun `Context` n'est demandé — `PoseDetection.getClient` n'en a pas besoin — donc le
 * `ViewModel` qui possède cette source reste constructible par la fabrique par défaut de
 * `viewModel()`.
 *
 * [probe] reçoit ce que cette boucle observe — images reçues, images jetées, inférences réussies et
 * leur latence — et c'est elle qui écrit la ligne de mesure. Elle est **donnée** et non créée ici :
 * son rappel de capture doit vivre aussi longtemps que la liaison caméra, et c'est le `ViewModel`
 * qui a cette durée de vie.
 */
class MlKitPoseSource(
    private val probe: ThroughputProbe,
) {
    private val detector = PoseDetection.getClient(mlKitPoseDetectorOptions())
    private val analysisExecutor =
        Executors.newSingleThreadExecutor { runnable -> Thread(runnable, ANALYSIS_THREAD_NAME) }

    /**
     * Le portillon du spike : une image qui arrive pendant une inférence est fermée et
     * abandonnée, jamais mise en file. Une file ferait croître la latence sans fin sous charge
     * thermique, et l'alerte posturale porterait alors sur une position vieille de plusieurs
     * secondes ; une image jetée ne coûte que son tour.
     *
     * Atomique et non un simple booléen, bien que tout tourne sur l'exécuteur d'analyse :
     * `process()` est asynchrone, donc le portillon est pris sur un tour et rendu sur un autre.
     *
     * **Redondant aujourd'hui** avec `STRATEGY_KEEP_ONLY_LATEST`, qui ne livre pas d'image tant
     * que la précédente n'est pas fermée — et elle ne l'est qu'après l'inférence, donc le
     * portillon n'est jamais contendu en pratique. Gardé comme invariant local : c'est lui qui
     * rend lisible l'ordre d'arrêt de [close], et il tient si la stratégie de contre-pression
     * change un jour.
     */
    private val isInferenceInFlight = AtomicBoolean(false)

    /** Garde d'idempotence de [close] : le deuxième appel ne fait rien. */
    private val isCloseRequested = AtomicBoolean(false)

    /**
     * Change à chaque discontinuité du flux caméra, et c'est [discardPendingFrames] qui l'avance.
     * Atomique parce qu'il est avancé sur le thread principal et lu sur l'exécuteur d'analyse.
     */
    private val generation = AtomicInteger(0)

    /** Lu par le `ViewModel`, sur un autre thread que l'analyse, d'où l'atomique. */
    private val analyzedFrameCount = AtomicInteger(0)

    /** Même raison : écrit par l'analyse, lu par le `ViewModel` à son battement. */
    @Volatile
    var lastLandmarkCount: Int = 0
        private set

    /** Écrits et lus seulement sur l'exécuteur d'analyse, donc sans synchronisation. */
    private var isClosing = false
    private var rejectedFrameCount = 0
    private var failedInferenceStartCount = 0

    private val mutableFrames =
        MutableSharedFlow<PoseFrame>(
            replay = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /**
     * Les poses détectées. `replay = 1` garde la dernière disponible pour un collecteur qui
     * arrive en retard — ce dont l'overlay de S4 aura besoin après une recomposition — et
     * `DROP_OLDEST` garantit qu'une émission ne bloque jamais l'analyse.
     *
     * Un `SharedFlow` et non un `StateFlow` : ce dernier appelle `equals()` à chaque
     * affectation pour décider s'il publie, soit une comparaison de map de 33 entrées 30 fois
     * par seconde, pour un résultat toujours faux.
     *
     * Collecté par l'overlay depuis SCRUM-36, et par lui seul : les compteurs à l'écran, eux,
     * passent par l'état de l'écran. Une pose dont la liaison caméra a changé entre temps n'est
     * pas émise — voir [discardPendingFrames].
     */
    val frames: SharedFlow<PoseFrame> = mutableFrames.asSharedFlow()

    /** À passer à la liaison caméra, qui en tire l'`ImageAnalysis`. */
    val frameAnalysis =
        FrameAnalysis(
            analyzer = ImageAnalysis.Analyzer { analyze(it) },
            executor = analysisExecutor,
            sessionCaptureCallback = probe.sessionCaptureCallback,
        )

    /**
     * Rend le nombre d'images analysées depuis le dernier appel, et le remet à zéro — le nom le
     * dit. C'est le `ViewModel` qui en fait un FPS, à son battement d'une seconde.
     */
    fun consumeAnalyzedFrameCount(): Int = analyzedFrameCount.getAndSet(0)

    /**
     * Oublie la dernière pose publiée, et n'émettra pas celles dont l'inférence a commencé avant
     * cet appel. À appeler à chaque **discontinuité** du flux caméra : liaison défaite — bascule
     * d'objectif ou rotation de configuration —, entrée en reprise caméra, arrêt de l'écran, et
     * depuis SCRUM-113 **changement de la rotation d'analyse**, qui change le repère des
     * coordonnées sans défaire la liaison.
     *
     * **Un invariant pèse sur l'appelant de ce dernier cas** : il doit écrire `targetRotation`
     * **avant** d'appeler ici. `generation` est atomique, donc l'avancer est une écriture volatile,
     * et tout lecteur qui observe la nouvelle génération voit aussi l'écriture de rotation qui la
     * précède. Dans l'autre ordre, une pose de l'ancien repère survivrait au test de génération,
     * pour être dessinée avec le nouvel écart — tournée d'un quart de tour. L'ordre est écrit dans
     * `CameraSessionBinder.trackAnalysisRotation`, et la fenêtre qui reste malgré lui est dans
     * `docs/plan-s6.md`. Un changement de rotation d'**affichage** seul, lui, n'appelle plus ici :
     * il ne change rien aux données.
     *
     * Le `replay = 1` de [frames] sert à survivre à une recomposition, jamais à une
     * discontinuité : sans cet oubli, un collecteur qui redémarre après une bascule recevrait
     * aussitôt la dernière pose de l'**ancien** objectif, et l'overlay la dessinerait en miroir
     * par-dessus la nouvelle caméra — un squelette faux et immobile, jusqu'à la première pose du
     * nouvel objectif.
     *
     * À appeler **après** que la liaison a été défaite, et non au moment où l'utilisateur
     * demande la bascule : tant que l'ancienne caméra est liée, une image peut encore être
     * livrée, et elle démarrerait avec la nouvelle génération.
     *
     * `resetReplayCache` est marqué expérimental dans kotlinx.coroutines et n'a pas d'équivalent
     * stable : il n'y a pas d'autre façon de vider un cache de rejeu. L'annotation est écrite en
     * nom complet parce que ce fichier importe déjà l'`OptIn` d'androidx, pour
     * `ExperimentalGetImage`, et que les deux ne sont pas interchangeables.
     */
    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    fun discardPendingFrames() {
        generation.incrementAndGet()
        mutableFrames.resetReplayCache()
    }

    /**
     * Ferme le détecteur et arrête l'exécuteur, **depuis l'exécuteur lui-même**.
     *
     * C'est le point délicat de tout ce fichier. `shutdown()` laisse finir ce qui est déjà en
     * file mais refuse toute nouvelle soumission — or l'écouteur de fin n'est soumis qu'au
     * moment où `process()` se termine. Quitter l'application pendant une inférence, ce qui
     * arrive presque à chaque fois puisqu'une inférence occupe 26 ms sur 33, ferait rejeter cet
     * écouteur : `imageProxy.close()` n'aurait jamais lieu et l'exception partirait dans un
     * thread de Play Services. D'où cette mise en ordre : l'arrêt est une tâche de la même file
     * que l'analyse, et c'est le dernier écouteur de fin qui arrête l'exécuteur s'il reste une
     * inférence en vol. `shutdownNow()` serait exactement le défaut qu'on cherche à éviter.
     *
     * Fermer le détecteur pendant une inférence n'en perd pas la fin : ML Kit annule la `Task`
     * en cours, et une annulation reste une fin — l'écouteur de complétion est appelé, ceux de
     * succès et d'échec ne le sont pas.
     *
     * Idempotente : le deuxième appel ne fait rien. Sans cette garde, il soumettrait une tâche à
     * un exécuteur déjà arrêté, donc lèverait un `RejectedExecutionException` sur le thread
     * appelant — le thread principal, dans `onCleared()`.
     */
    fun close() {
        if (isCloseRequested.getAndSet(true)) return
        analysisExecutor.execute {
            isClosing = true
            detector.close()
            if (!isInferenceInFlight.get()) analysisExecutor.shutdown()
        }
    }

    /**
     * Tourne sur l'exécuteur d'analyse, jamais sur le thread principal.
     *
     * **`imageProxy.close()` est appelé sur les trois chemins** : sortie anticipée, succès et
     * échec — les deux derniers par l'écouteur de complétion, qui couvre aussi l'annulation. Un
     * `close()` manqué gèle la caméra au bout de quelques images, sans aucun message.
     *
     * **La première instruction du corps doit rester non levante**, et c'est le comptage de la
     * sonde : il est avant le premier `close()` et hors de tout `try`, donc une levée y laisserait
     * l'image jamais rendue au pool de CameraX — le gel sans message, encore. La sonde est écrite
     * pour ça : lecture d'horloge, lecture d'un `StateFlow`, incréments, écriture dans un tableau
     * préalloué, et au plus un `Log.i` par fenêtre. Rien qui lève. À relire si elle change.
     */
    @OptIn(ExperimentalGetImage::class)
    private fun analyze(imageProxy: ImageProxy) {
        // Comptée avant toute décision et pour **toutes** les images, y compris celles qu'on
        // abandonne juste après : c'est ce qui rend vrai `recv = drop_gate + drop_other + inf +
        // fail` dans la ligne de mesure, donc l'écart avec le compte du capteur égal à ce que
        // CameraX a jeté en silence.
        probe.onFrameReceived(imageProxy.imageInfo.timestamp)

        val mediaImage = imageProxy.image
        if (isClosing || mediaImage == null) {
            // Comptées à part du portillon, et c'est la mesure qui l'exige : celui-ci est une
            // contre-pression attendue, là où une fermeture en cours et une image sans tampon sont
            // une fin de vie et une anomalie. Les trois causes d'un `drop_other` non nul — ces
            // deux et une dimension refusée plus bas — se distinguent dans les lignes étranglées
            // de cette classe, et non dans la colonne, qui ne sert qu'à dire qu'il y en a eu.
            probe.onFrameDroppedOtherwise()
            imageProxy.close()
            return
        }

        if (!isInferenceInFlight.compareAndSet(false, true)) {
            // Aucun portillon à rendre : il n'a pas été pris.
            probe.onFrameDroppedByGate()
            imageProxy.close()
            return
        }

        // La génération au moment où cette image est prise en charge. Si une discontinuité
        // survient pendant l'inférence, la pose qui en sort décrira une image que l'aperçu ne
        // montre plus : elle est comptée, mais pas émise.
        val frameGeneration = generation.get()

        // Le portillon est pris et aucun `close()` n'est encore programmé : c'est la seule
        // fenêtre du fichier où une levée laisserait le portillon fermé pour toujours et l'image
        // jamais rendue au pool de CameraX, c'est-à-dire un aperçu gelé sans aucun message.
        // L'enregistrement des écouteurs reste **en dehors** du try : une levée après eux
        // fermerait l'image une deuxième fois.
        val inference =
            try {
                startInference(imageProxy, mediaImage)
            } catch (cause: Exception) {
                logFailedInferenceStart(cause)
                null
            }

        if (inference == null) {
            // Rejet ou levée : un seul endroit rend le portillon et ferme l'image, parce que
            // c'est ici, et nulle part ailleurs, qu'on sait qu'il a été pris.
            probe.onFrameDroppedOtherwise()
            isInferenceInFlight.set(false)
            imageProxy.close()
            return
        }

        inference.task
            // L'exécuteur d'analyse est passé explicitement : sans lui, les écouteurs tournent
            // sur le thread principal, et la conversion des 33 landmarks y tomberait 30 fois
            // par seconde.
            .addOnSuccessListener(analysisExecutor) { pose ->
                // **En premier, avant toute conversion** : la latence mesurée doit être celle de
                // `process()`, comme au spike SCRUM-22, et non celle de `process()` plus la
                // construction d'une map de 33 entrées. C'est aussi ici que la sonde clôt une
                // fenêtre échue, donc l'écriture de la ligne de mesure a lieu entre deux inférences
                // et jamais pendant l'une d'elles.
                probe.onInferenceSucceeded(inference.startNanos)
                val frame = pose.toPoseFrame(inference.size, inference.timestampNanos)
                // Compté avant l'émission, comme `onFrameAnalyzed` dans le spike : ce chiffre
                // doit rester comparable aux 29,4 FPS de SCRUM-22, qui comptaient les succès de
                // `process()` et non ce qui survit à un tampon. Une image écartée ci-dessous
                // reste comptée ici : elle a bien été analysée, et retirer son tour ferait
                // mentir le débit.
                analyzedFrameCount.incrementAndGet()
                if (frameGeneration != generation.get()) return@addOnSuccessListener
                // Le compte de points suit la pose, lui, et pas l'image : publier celui d'une
                // pose écartée afficherait pendant une seconde les points de l'ancien objectif.
                lastLandmarkCount = frame.landmarks.size
                // `tryEmit` et non une coroutine par image : avec `replay = 1` et
                // `DROP_OLDEST`, il réussit toujours et ne suspend jamais.
                mutableFrames.tryEmit(frame)
            }.addOnFailureListener(analysisExecutor) { cause ->
                // Comptée, et pas seulement journalisée : le relevé de débit ne garde que
                // l'étiquette de mesure, donc une perte qui n'existe que dans cette ligne-ci est
                // une perte invisible pendant une séance de dix minutes.
                probe.onInferenceFailed()
                Log.w(TAG, "Échec de l'inférence de pose", cause)
            }.addOnCompleteListener(analysisExecutor) {
                isInferenceInFlight.set(false)
                imageProxy.close()
                // Inférence en vol au moment de la fermeture : c'est ici, et seulement ici, que
                // l'exécuteur peut s'arrêter sans perdre ce `close()`.
                if (isClosing) analysisExecutor.shutdown()
            }
    }

    /**
     * Lance l'inférence, ou rend `null` pour une image rejetée — une dimension absurde — après
     * l'avoir journalisée.
     *
     * Ne ferme rien et ne rend pas le portillon : c'est [analyze] qui s'en charge, au même
     * endroit pour le rejet et pour la levée.
     */
    private fun startInference(
        imageProxy: ImageProxy,
        mediaImage: Image,
    ): StartedInference? {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val size = uprightImageSizeOf(imageProxy.width, imageProxy.height, rotationDegrees)
        if (size == null) {
            logRejectedFrame(imageProxy.width, imageProxy.height)
            return null
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)
        // Pris juste avant `process()` et avec `elapsedRealtimeNanos`, exactement comme au spike
        // SCRUM-22 : c'est la définition qui a produit les 26,4 ms, et la changer rendrait les deux
        // chiffres incomparables.
        val startNanos = SystemClock.elapsedRealtimeNanos()
        return StartedInference(
            task = detector.process(inputImage),
            size = size,
            timestampNanos = imageProxy.imageInfo.timestamp,
            startNanos = startNanos,
        )
    }

    private fun logRejectedFrame(
        imageWidth: Int,
        imageHeight: Int,
    ) {
        rejectedFrameCount++
        if (rejectedFrameCount == 1 || rejectedFrameCount % THROTTLED_LOG_PERIOD == 0) {
            Log.w(
                TAG,
                "Image rejetée, dimensions ${imageWidth}x$imageHeight : " +
                    "$rejectedFrameCount depuis le démarrage",
            )
        }
    }

    private fun logFailedInferenceStart(cause: Throwable) {
        failedInferenceStartCount++
        if (failedInferenceStartCount == 1 || failedInferenceStartCount % THROTTLED_LOG_PERIOD == 0) {
            Log.e(
                TAG,
                "Inférence non lancée, image abandonnée : " +
                    "$failedInferenceStartCount depuis le démarrage",
                cause,
            )
        }
    }
}
