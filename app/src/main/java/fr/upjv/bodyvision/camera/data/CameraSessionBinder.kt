package fr.upjv.bodyvision.camera.data

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.Log
import android.util.Size
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import fr.upjv.bodyvision.camera.domain.analysisRotationFor
import fr.upjv.bodyvision.core.domain.QuarterTurns
import fr.upjv.bodyvision.core.domain.minus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val TAG = "CameraSessionBinder"

/** Résolution d'analyse mesurée et figée en SCRUM-22 : 29,4 FPS, latence médiane 26,4 ms. */
private val ANALYSIS_RESOLUTION = Size(640, 480)

/**
 * De quoi distinguer deux rapports d'aspect sans se faire piéger par l'arrondi : 4:3 vaut 1,333
 * et 16:9 vaut 1,778, donc tout écart réel est cent fois plus grand que ce seuil.
 */
private const val ASPECT_RATIO_TOLERANCE = 0.01f

/**
 * Lie et délie les cas d'usage CameraX. Reprend la configuration mesurée du spike SCRUM-22.
 *
 * Ne garde aucune référence au [LifecycleOwner] : c'est lui qui est passé à chaque [bind], et
 * CameraX libère la caméra tout seul quand il part en arrière-plan.
 */
class CameraSessionBinder(
    private val context: Context,
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var orientationListener: OrientationEventListener? = null

    /**
     * La dernière rotation d'affichage **rapportée**, pour ne signaler que les changements réels :
     * `onDisplayChanged` se déclenche aussi pour une fréquence de rafraîchissement ou une
     * luminosité, et la rotation y est le plus souvent la même.
     *
     * `null` seulement si aucun affichage n'a pu être lu à la liaison, ce qui est une panne et non
     * un état d'attente : [trackAnalysisRotation] le journalise, et l'écart de l'overlay reste
     * alors celui d'avant. Depuis SCRUM-113, cette valeur ne sert plus à orienter quoi que ce
     * soit — elle sert à l'écart que l'overlay compense.
     */
    private var trackedDisplayRotation: QuarterTurns? = null

    /**
     * La dernière rotation **posée sur l'analyse**, c'est-à-dire l'orientation physique de
     * l'appareil au dernier quart de tour franchi.
     *
     * Copie locale et non source de vérité : la graine est lue à chaque liaison dans l'état du
     * `ViewModel`, qui est le seul à survivre à une rotation de configuration et à une bascule
     * d'objectif. Elle existe ici parce que l'hystérésis a besoin de la valeur courante à chaque
     * rappel du capteur, et qu'un aller-retour par l'état à cette fréquence n'apporterait rien.
     */
    private var trackedAnalysisRotation: QuarterTurns = QuarterTurns.NONE

    /**
     * L'état de la caméra **de la liaison courante**, et son observateur.
     *
     * Gardés tous les deux parce qu'il faut l'un pour retirer l'autre. Le cycle de vie ne suffit
     * pas : voir [watchCameraState].
     */
    private var cameraState: LiveData<CameraState>? = null
    private var cameraStateObserver: Observer<CameraState>? = null

    /**
     * Identifie la demande de liaison courante. Le fournisseur de caméra arrive de façon
     * asynchrone, donc l'écouteur doit pouvoir dire si c'est encore *sa* demande qui est en
     * cours : un booléen « une demande est en cours » ne le dirait pas, et l'écouteur d'une
     * demande annulée relierait un écran déjà disparu — ou, pire, écraserait une liaison plus
     * récente avec l'ancien `surfaceProvider`.
     *
     * Lu et écrit uniquement sur le thread principal — [bind], [unbind] et l'écouteur y tournent
     * tous — d'où l'absence de `@Volatile`.
     */
    private var currentBindToken = 0

    /**
     * Lie l'aperçu, et l'analyse d'image seulement si [analysis] est fourni — lier un flux
     * d'analyse que personne ne consomme ne coûterait que de la batterie.
     *
     * [onUnavailable] est appelé sur le thread principal dans les deux cas où la caméra est
     * durablement inutilisable : l'échec de la liaison elle-même, et une erreur **critique**
     * signalée ensuite par l'état de la caméra. Le second n'est pas un détail : après une
     * liaison réussie, c'est CameraX qui réouvre la caméra à chaque retour au premier plan,
     * dans son propre observateur de cycle de vie — donc hors de toute exception que ce code
     * pourrait rattraper.
     *
     * Une erreur *récupérable* passe par [onRecoveringChanged] et jamais par [onUnavailable],
     * CameraX s'en relevant seul : voir [watchCameraState].
     *
     * Le détail de la panne va dans le logcat, que l'écran ne peut pas montrer ; l'écran n'a
     * besoin de savoir que « indisponible », d'où un rappel sans paramètre.
     *
     * [lens] est l'objectif à lier. C'est un paramètre et non une constante parce que la bascule
     * arrière/frontale refait la liaison : l'appelant délie, puis relie avec l'autre objectif.
     *
     * [displayProvider] rend l'affichage **de la vue d'aperçu**, et non un affichage par défaut :
     * c'est celui que `PreviewView` suit, donc le seul qui dise dans quel repère l'aperçu est
     * dessiné. Une fonction et non une valeur, parce que la réponse change : elle est nulle tant que
     * la vue n'est pas attachée à une fenêtre, et elle change si la fenêtre passe sur un autre
     * écran.
     *
     * **Et quand elle est nulle à la liaison, il y a un repli, journalisé.** Le cas n'est pas
     * théorique : une liaison refaite par une rotation de configuration part d'une vue qui n'est pas
     * encore attachée. Sans repli, l'état garderait la rotation d'affichage d'**avant** la
     * recréation de l'activité, et aucun `onDisplayChanged` ne viendrait la corriger puisque la
     * rotation a déjà eu lieu : le squelette resterait tourné d'un quart de tour jusqu'à la rotation
     * suivante. Le repli est l'affichage par défaut, c'est-à-dire exactement ce que CameraX prend
     * lui-même quand aucune rotation cible n'est posée.
     *
     * [analysisRotation] rend la dernière orientation **physique** connue, détenue par le
     * `ViewModel` — le seul à survivre à une rotation de configuration comme à une bascule
     * d'objectif, qui refont toutes deux cette liaison. Une fonction et non une valeur, pour la même
     * raison que [displayProvider] : la réponse change, et une valeur capturée à la composition
     * serait périmée d'une trame.
     *
     * **L'invariant qui en découle, et sur lequel l'overlay compte** : ce qui est posé sur
     * l'`ImageAnalysis` à la liaison est exactement ce que l'état porte déjà. Il n'y a donc rien à
     * republier, et [onAnalysisRotationChanged] garde son nom honnête — il ne se déclenche que sur
     * un vrai changement, jamais une fois par liaison.
     *
     * [onAnalysisRotationChanged] et [onDisplayRotationChanged] ne se valent pas, et c'est tout le
     * sujet de SCRUM-113 : le premier annonce un **changement de repère des données**, le second un
     * simple changement d'affichage. À qui ça sert et ce qu'il faut en faire, c'est à l'appelant de
     * le savoir ; cette couche se contente de dire laquelle a changé.
     *
     * **Et les deux ne sont pas symétriques à la liaison** : [onAnalysisRotationChanged] n'est
     * **jamais** appelé par une liaison — la valeur en vient, l'état la porte donc déjà, et le
     * rappel ne parle que de vrais changements. [onDisplayRotationChanged] l'est **toujours**, parce
     * que l'affichage a pu tourner pendant la recréation de l'activité et que son gestionnaire n'a
     * aucun effet de bord.
     */
    fun bind(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lens: CameraLens,
        displayProvider: () -> Display?,
        analysisRotation: () -> QuarterTurns,
        analysis: FrameAnalysis? = null,
        onUnavailable: () -> Unit,
        onRecoveringChanged: (Boolean) -> Unit,
        onAnalysisRotationChanged: (QuarterTurns) -> Unit,
        onDisplayRotationChanged: (QuarterTurns) -> Unit,
    ) {
        val bindToken = ++currentBindToken
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (bindToken != currentBindToken) return@addListener
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                bindUseCases(
                    provider,
                    lifecycleOwner,
                    surfaceProvider,
                    lens,
                    displayProvider,
                    analysisRotation,
                    analysis,
                    onUnavailable,
                    onRecoveringChanged,
                    onAnalysisRotationChanged,
                    onDisplayRotationChanged,
                )
            } catch (e: Exception) {
                // Rattrapée parce qu'on sait quoi en faire : l'écran propose de réessayer.
                val requested = if (analysis == null) "aperçu seul" else "aperçu et analyse"
                Log.e(TAG, "Liaison CameraX impossible (objectif $lens, $requested)", e)
                onUnavailable()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun unbind() {
        // Invalide la demande en vol, s'il y en a une.
        currentBindToken++
        unregisterDisplayListener()
        disableOrientationListener()
        unobserveCameraState()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        cameraProvider?.unbindAll()
        cameraProvider = null
    }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        lens: CameraLens,
        displayProvider: () -> Display?,
        analysisRotation: () -> QuarterTurns,
        analysis: FrameAnalysis?,
        onUnavailable: () -> Unit,
        onRecoveringChanged: (Boolean) -> Unit,
        onAnalysisRotationChanged: (QuarterTurns) -> Unit,
        onDisplayRotationChanged: (QuarterTurns) -> Unit,
    ) {
        provider.unbindAll()

        val preview = newPreview(surfaceProvider)
        val newAnalysis = analysis?.let(::newImageAnalysis)
        imageAnalysis = newAnalysis

        val useCases = listOfNotNull<UseCase>(preview, newAnalysis)
        val camera =
            provider.bindToLifecycle(
                lifecycleOwner,
                lens.toCameraSelector(),
                *useCases.toTypedArray(),
            )

        watchCameraState(camera, lifecycleOwner, onUnavailable, onRecoveringChanged)
        // L'affichage d'abord : la rotation d'analyse journalise l'écart, qui a besoin des deux.
        newAnalysis?.let {
            trackDisplayRotation(displayProvider, onDisplayRotationChanged)
            trackAnalysisRotation(it, analysisRotation, onAnalysisRotationChanged)
        }
        logBoundUseCases(lens, preview, newAnalysis)
    }

    /**
     * L'aperçu, avec son format **écrit explicitement**.
     *
     * Les deux stratégies reproduisent à l'identique `Preview.Defaults` de CameraX 1.4.2 — 4:3
     * avec repli automatique, et la plus haute résolution disponible — donc le comportement ne
     * change pas, il devient seulement lisible. Ne poser que l'`AspectRatioStrategy` ne serait
     * pas équivalent : le sélecteur est une **option unique** de la configuration, celui de
     * l'application remplace celui du défaut, et `HIGHEST_AVAILABLE_STRATEGY` disparaîtrait en
     * silence.
     *
     * Pourquoi l'écrire du tout : la projection de l'overlay n'est juste que si l'aperçu et
     * l'analyse couvrent la même zone du capteur, donc partagent le même rapport d'aspect. C'est
     * une hypothèse de l'affichage, elle doit se lire ici et pas seulement dans les sources de
     * CameraX.
     */
    private fun newPreview(surfaceProvider: Preview.SurfaceProvider): Preview {
        val resolutionSelector =
            ResolutionSelector
                .Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()

        return Preview
            .Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
            .also { it.surfaceProvider = surfaceProvider }
    }

    /**
     * Une ligne par liaison — à l'ouverture, à chaque rotation, à chaque bascule — et jamais par
     * image.
     *
     * Elle existe pour une raison précise : `RATIO_4_3_FALLBACK_AUTO_STRATEGY` autorise un autre
     * rapport d'aspect quand le 4:3 n'est pas disponible, et deux rapports différents veulent dire
     * deux zones du capteur différentes. Ce cas passe donc en avertissement et s'annonce lui-même,
     * au lieu de laisser deux résolutions à comparer de tête.
     *
     * Attention à ce qu'elle prouve, et à ce qu'elle ne prouve pas : un rapport identique est une
     * condition **nécessaire** pour que les deux cas d'usage couvrent la même zone, pas une
     * condition suffisante. La ligne rapporte donc ce qu'elle a lu, et laisse le diagnostic à qui
     * la lit.
     *
     * `resolutionInfo` est nullable — la liaison vient tout juste d'être faite — et il est lu
     * sans `!!` : une résolution manquante se journalise telle quelle, sans comparaison.
     */
    private fun logBoundUseCases(
        lens: CameraLens,
        preview: Preview,
        analysis: ImageAnalysis?,
    ) {
        val previewResolution = preview.resolutionInfo?.resolution
        val analysisResolution = analysis?.resolutionInfo?.resolution
        val details = "objectif $lens, aperçu $previewResolution, analyse $analysisResolution"

        val previewRatio = previewResolution?.sideRatio()
        val analysisRatio = analysisResolution?.sideRatio()
        val isAspectRatioMismatch =
            previewRatio != null &&
                analysisRatio != null &&
                abs(previewRatio - analysisRatio) > ASPECT_RATIO_TOLERANCE

        if (isAspectRatioMismatch) {
            Log.w(
                TAG,
                "Rapports d'aspect différents entre l'aperçu et l'analyse ($details) : " +
                    "premier suspect si le squelette est décalé",
            )
        } else {
            Log.i(TAG, "Liaison faite ($details)")
        }
    }

    /**
     * Seule source qui réponde à « la caméra est-elle réellement ouverte ».
     *
     * Observée avec le [lifecycleOwner], qui couvre la destruction de l'écran, **et retirée
     * explicitement dans [unbind]**. Les deux sont nécessaires, et c'est la bascule d'objectif
     * qui l'a rendu vrai : jusqu'ici, relier sans détruire l'activité était rare. Chaque
     * bascule laisserait sinon un observateur définitif sur l'état de l'objectif qu'on vient de
     * quitter — et cet état continue de vivre. L'objectif arrière libre repasse en
     * `PENDING_OPEN`, sans erreur ; l'observateur périmé y lirait « tout va bien » et ferait
     * disparaître le bandeau de reprise de la **frontale**, qui serait toujours indisponible.
     * Un observateur d'un objectif ne doit pas pouvoir parler de l'état d'un autre.
     *
     * **Deux conduites opposées, et c'est CameraX qui tranche.** Il classe lui-même ses codes
     * en `RECOVERABLE` (caméra occupée, trop de caméras ouvertes, autre panne temporaire) et
     * `CRITICAL` (configuration de flux refusée, caméra désactivée par politique d'appareil,
     * panne fatale, mode Ne pas déranger). On s'appuie sur ce classement plutôt que sur une
     * liste de codes recopiée ici, qui se périmerait au prochain code ajouté à la
     * bibliothèque.
     *
     * - `CRITICAL` → [onUnavailable]. La caméra ne reviendra pas d'elle-même.
     * - `RECOVERABLE` → [onRecoveringChanged] à `true`. CameraX reste en `PENDING_OPEN` et
     *   réouvre seul dès que la caméra se libère. Surtout **ne pas** passer par
     *   [onUnavailable] ici : l'écran basculerait sur son panneau, retirerait `CameraPreview`
     *   de la composition, donc appellerait `unbind()` — on démonterait la caméra en pleine
     *   reprise, pour un défaut intermittent donc irreproductible sur commande.
     * - Plus d'erreur, et caméra ouverte ou en attente d'ouverture → [onRecoveringChanged] à
     *   `false`, ce qui fait disparaître le bandeau tout seul.
     *
     * Les deux cas d'erreur sont journalisés, y compris le récupérable qu'on n'affiche qu'en
     * bandeau : un message qui apparaît sans raison visible sur l'appareil doit laisser
     * quelque chose à lire.
     */
    private fun watchCameraState(
        camera: Camera,
        lifecycleOwner: LifecycleOwner,
        onUnavailable: () -> Unit,
        onRecoveringChanged: (Boolean) -> Unit,
    ) {
        // Celui d'une liaison précédente parlerait de l'état d'un objectif qu'on ne regarde plus.
        unobserveCameraState()

        val observer =
            Observer<CameraState> { state ->
                val error = state.error
                if (error == null) {
                    val isBackOnTrack =
                        state.type == CameraState.Type.OPEN || state.type == CameraState.Type.PENDING_OPEN
                    if (isBackOnTrack) onRecoveringChanged(false)
                    return@Observer
                }

                val details = "code ${error.code}, type ${error.type}, phase ${state.type}"
                if (error.type == CameraState.ErrorType.CRITICAL) {
                    Log.e(TAG, "Caméra fermée sur erreur critique ($details)", error.cause)
                    onUnavailable()
                } else {
                    Log.w(TAG, "Caméra en erreur récupérable, CameraX réouvrira ($details)", error.cause)
                    onRecoveringChanged(true)
                }
            }

        cameraState = camera.cameraInfo.cameraState
        cameraStateObserver = observer
        camera.cameraInfo.cameraState.observe(lifecycleOwner, observer)
    }

    /** Idempotente : sans observateur enregistré, elle ne fait rien. */
    private fun unobserveCameraState() {
        val observer = cameraStateObserver ?: return
        cameraState?.removeObserver(observer)
        cameraStateObserver = null
        cameraState = null
    }

    /**
     * L'analyse d'image, avec la résolution et la contre-pression figées en SCRUM-22, et le rappel
     * de capture de la mesure.
     *
     * **Ce rappel est la seule façon de compter les images que le capteur produit.** Avec
     * `STRATEGY_KEEP_ONLY_LATEST`, CameraX en jette avant de nous les livrer — dans la file de
     * l'`ImageReader` puis dans son cache d'une image — et l'analyseur ne voit jamais ces pertes.
     * `Camera2Interop` le pose sur la configuration du cas d'usage ; CameraX l'enregistre alors sur
     * la requête **répétée** de la session, donc il est appelé une fois par image complétée par le
     * HAL. Le chemin est écrit, sources à l'appui, dans `docs/plan-s5.md`.
     *
     * `Camera2Interop` est marqué expérimental et n'a pas d'équivalent stable : il n'existe pas
     * d'autre façon d'atteindre un rappel de capture camera2 depuis CameraX. Rien n'est **posé** sur
     * la requête pour autant — pas de `setCaptureRequestOption` — donc aucun réglage de la caméra
     * ne change, et la mesure ne peut pas déplacer ce qu'elle mesure.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    private fun newImageAnalysis(analysis: FrameAnalysis): ImageAnalysis {
        val resolutionSelector =
            ResolutionSelector
                .Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        ANALYSIS_RESOLUTION,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    ),
                ).build()

        val builder =
            ImageAnalysis
                .Builder()
                .setResolutionSelector(resolutionSelector)
                // Décision figée : toute autre valeur fait s'accumuler les frames et fausse la latence.
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)

        Camera2Interop.Extender(builder).setSessionCaptureCallback(analysis.sessionCaptureCallback)

        return builder
            .build()
            .also { it.setAnalyzer(analysis.executor, analysis.analyzer) }
    }

    /**
     * Rapporte la rotation de **l'affichage**, et ne touche plus à l'`ImageAnalysis`.
     *
     * C'est le changement central de SCRUM-113, et il se lit avec son pendant,
     * [trackAnalysisRotation]. Jusqu'ici cette fonction orientait l'analyse sur l'affichage, pour
     * que l'overlay projette dans le même repère que l'aperçu ; le prix en était que les coordonnées
     * de la télémétrie suivaient l'écran et non la gravité. Deux repères coexistent maintenant,
     * chacun pour son usage, et c'est l'overlay qui compense leur écart au moment de la projection.
     *
     * Ce qui ne change pas : **l'aperçu suit l'affichage, sans recours.** `PreviewView` aligne
     * l'aperçu sur la rotation d'affichage dès que son implémentation est une `SurfaceView` — le cas
     * en mode `PERFORMANCE`, son défaut — et il la lui applique par
     * `getSensorRotationDegrees(display.getRotation())`. Poser `preview.targetRotation` n'y
     * changerait rien. L'affichage est donc une entrée pour nous, jamais une sortie.
     *
     * **L'affichage suivi est celui de la vue**, et les événements sont filtrés sur son
     * identifiant — exactement ce que fait le `DisplayRotationListener` de `PreviewView`. Prendre
     * l'affichage par défaut suffirait sur un téléphone et divergerait dès que la fenêtre vit sur un
     * écran externe, en mode bureau : l'aperçu suivrait un écran et l'écart de l'overlay un autre.
     * Le repli de la liaison est l'exception, et il est journalisé — voir [bind].
     *
     * [onDisplayRotationChanged] **n'est plus une discontinuité des données**, et c'est tout ce que
     * SCRUM-113 change ici : les coordonnées ne dépendent plus de l'affichage, donc une série en
     * cours d'enregistrement n'a aucune raison de s'arrêter, et la dernière pose du cache de rejeu
     * reste juste. Il ne reste qu'un écart à republier. Le demi-tour — paysage vers paysage
     * inversé — reste le seul changement d'affichage qui ne passe par aucune nouvelle liaison, et
     * c'est `onDisplayChanged` qui le voit : vérifié sur le Honor 400 le 17/11/2026.
     */
    private fun trackDisplayRotation(
        displayProvider: () -> Display?,
        onDisplayRotationChanged: (QuarterTurns) -> Unit,
    ) {
        // Celui d'une liaison précédente rapporterait à un écran déjà disparu.
        unregisterDisplayListener()
        trackedDisplayRotation = null

        val displayManager = ContextCompat.getSystemService(context, DisplayManager::class.java)
        if (displayManager == null) {
            // Rien à rattraper et rien à inventer : sans gestionnaire d'affichage, on ne sait pas
            // dans quel repère l'aperçu est dessiné, et un écart inventé tournerait le squelette.
            Log.w(TAG, "Rotation d'affichage non suivie : gestionnaire d'affichage introuvable")
            return
        }

        // Publiée tout de suite et **sans condition** : le `ViewModel` survit à la recréation de
        // l'activité, donc il garderait la rotation d'avant celle qui vient d'avoir lieu, et aucun
        // événement ne viendrait la corriger — elle a déjà eu lieu.
        val boundRotation = initialDisplayRotation(displayProvider, displayManager)
        if (boundRotation == null) {
            Log.w(TAG, "Rotation d'affichage inconnue à la liaison : l'écart garde sa valeur d'avant")
        } else {
            trackedDisplayRotation = boundRotation
            onDisplayRotationChanged(boundRotation)
        }

        displayListener =
            object : DisplayManager.DisplayListener {
                override fun onDisplayChanged(displayId: Int) {
                    // L'affichage est relu à chaque événement, et c'est voulu : la vue peut
                    // n'avoir été attachée qu'après la liaison, ou avoir changé d'écran.
                    val display = displayProvider() ?: return
                    if (displayId != display.displayId) return

                    val rotation = quarterTurnsOfSurfaceRotation(display.rotation)
                    if (rotation == null) {
                        Log.w(TAG, "Rotation d'affichage ignorée : valeur inconnue ${display.rotation}")
                        return
                    }
                    if (rotation == trackedDisplayRotation) return

                    trackedDisplayRotation = rotation
                    Log.i(
                        TAG,
                        "Rotation d'affichage ${rotation.degrees}° : " +
                            "écart d'affichage ${displayGapLabelOf(trackedAnalysisRotation)}",
                    )
                    onDisplayRotationChanged(rotation)
                }

                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit
                // Un `Handler` nul veut dire « sur le looper du thread appelant », c'est-à-dire
                // ici le thread principal, puisque c'est de là que la liaison est faite.
            }.also { displayManager.registerDisplayListener(it, null) }
    }

    /**
     * Aligne la rotation de l'analyse sur l'**orientation physique** de l'appareil, lue sur
     * l'accéléromètre, et non sur la rotation d'affichage.
     *
     * C'est ce que recommande la javadoc d'`ImageAnalysis.setTargetRotation`, et SCRUM-36 allait
     * sciemment contre ce conseil : il fallait alors que l'analyse et l'aperçu partagent un repère,
     * sans quoi l'overlay était faux dans tous les cas. Ce qui a changé, c'est que l'overlay sait
     * maintenant passer d'un repère à l'autre. ML Kit reçoit donc une personne debout, et les
     * coordonnées de `PoseFrame` comme celles de la télémétrie sont alignées sur la gravité — **au
     * quart de tour près**, limite écrite dans `docs/plan-s6.md`.
     *
     * **Le sens est inversé, et ce n'est pas une inattention** : un appareil tourné d'un quart de
     * tour horaire donne `ROTATION_270`, parce que `Surface.ROTATION_*` décrit la rotation **de
     * l'image** qui la remet droite, et non celle de l'appareil. La traduction, limites comprises,
     * vit dans [analysisRotationFor], avec l'hystérésis sans laquelle un téléphone tenu à 44-46°
     * ferait basculer l'analyse à chaque tremblement — et chaque bascule oublie une pose et termine
     * la série en cours.
     *
     * **La graine vient de l'état, pas du capteur** : rien n'a encore été lu au moment de la
     * liaison. La valeur posée est donc la dernière orientation connue du `ViewModel`, et
     * `QuarterTurns.NONE` au tout premier démarrage — exactement ce qu'`ImageAnalysis` aurait pris
     * de lui-même en portrait. Un lancement en paysage analyse donc une image couchée **jusqu'à
     * 200 ms**, le constructeur à un argument de l'`OrientationEventListener` demandant
     * `SENSOR_DELAY_NORMAL` ; et **sans que l'overlay soit faux pour autant** : l'écart valant un
     * quart de tour, la projection le compense, et `uprightImageSizeOf` échange les axes de son
     * côté. La même latence vaut pour une vraie bascule, qui peut donc être vue jusqu'à 200 ms en
     * retard.
     *
     * **Tout tourne sur le thread principal.** L'`OrientationEventListener` s'enregistre auprès du
     * `SensorManager` sans `Handler`, et celui-ci emploie alors le **looper principal** — pas celui
     * du thread appelant, contrairement à ce qu'on pourrait croire. La garantie est donc plus forte
     * que ce que la liaison apporte : la rotation cible, l'avance de génération et la publication de
     * l'état sont écrites dans le même tour du thread principal, d'où que l'écouteur ait été activé.
     * L'analyse, elle, reste sur `bv-pose`.
     *
     * Activé ici et désactivé dans [unbind], de façon idempotente, comme l'écouteur d'affichage.
     * **Ce qui ne veut pas dire « seulement pendant que la caméra est ouverte »** : [unbind] n'est
     * atteint que par la disposition de `CameraPreview`, et l'arrêt de l'écran ne la dispose pas —
     * c'est la discontinuité que `LiveSessionViewModel.onScreenStopped` décrit. Le capteur reste
     * donc enregistré écran éteint, et un téléphone en poche peut y écrire une ligne de journal par
     * quart de tour franchi. Sans conséquence fonctionnelle : la série est déjà close, et écrire
     * `targetRotation` sur un cas d'usage détaché est sans effet. L'écouteur d'affichage a la même
     * propriété depuis SCRUM-36 ; la refermer demanderait d'écouter le cycle de vie ici, pour un
     * gain de batterie qui n'a pas été mesuré.
     */
    private fun trackAnalysisRotation(
        analysis: ImageAnalysis,
        analysisRotation: () -> QuarterTurns,
        onAnalysisRotationChanged: (QuarterTurns) -> Unit,
    ) {
        // Celui d'une liaison précédente écrirait sur un `ImageAnalysis` démonté, et continuerait de
        // consommer le capteur.
        disableOrientationListener()

        // Rien n'est republié : la graine *vient* de l'état, donc l'état porte déjà exactement ce
        // qui est posé ici. C'est l'invariant annoncé par [bind], et c'est lui qui permet à
        // [onAnalysisRotationChanged] de ne parler que de vrais changements.
        val seedRotation = analysisRotation()
        analysis.targetRotation = surfaceRotationOf(seedRotation)
        trackedAnalysisRotation = seedRotation

        val listener =
            object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    val currentRotation = trackedAnalysisRotation
                    val nextRotation = analysisRotationFor(currentRotation, orientation)
                    if (nextRotation == currentRotation) return

                    // **L'ordre de ces deux écritures est un invariant**, et il se relit dans
                    // `MlKitPoseSource.discardPendingFrames` : la rotation cible d'abord, l'avance
                    // de génération ensuite — c'est [onAnalysisRotationChanged] qui la déclenche.
                    // `generation` est un `AtomicInteger`, donc l'avancer est une écriture
                    // volatile : tout lecteur qui observe la nouvelle génération voit aussi
                    // l'écriture de la rotation, qui la précède. Dans l'autre ordre, une pose de
                    // l'ancien repère survivrait au test de génération pour être dessinée avec le
                    // nouvel écart, c'est-à-dire tournée d'un quart de tour.
                    analysis.targetRotation = surfaceRotationOf(nextRotation)
                    trackedAnalysisRotation = nextRotation
                    Log.i(
                        TAG,
                        "Orientation physique $orientation° : analyse en ${nextRotation.degrees}°, " +
                            "écart d'affichage ${displayGapLabelOf(nextRotation)}",
                    )
                    onAnalysisRotationChanged(nextRotation)
                }
            }

        // Interrogé avant `enable()` : sans capteur d'orientation, l'écouteur ne rappellerait jamais
        // rien, et le garder en champ ferait croire le contraire à [unbind].
        if (!listener.canDetectOrientation()) {
            Log.w(
                TAG,
                "Orientation physique non suivie : aucun capteur d'orientation. L'analyse reste en " +
                    "${seedRotation.degrees}°, donc l'overlay reste juste mais l'image n'est pas " +
                    "alignée sur la gravité",
            )
            return
        }
        orientationListener = listener.also { it.enable() }
    }

    /** Idempotente : sans écouteur enregistré, elle ne fait rien. */
    private fun disableOrientationListener() {
        orientationListener?.disable()
        orientationListener = null
    }

    /**
     * La rotation d'affichage au moment de la liaison, avec le repli expliqué dans [bind] : celui de
     * la vue si elle est attachée, l'affichage par défaut sinon.
     *
     * `null` si même l'affichage par défaut est introuvable, ce qui n'arrive pas sur un appareil
     * doté d'un écran — mais l'API le permet, et un repli inventé tournerait le squelette.
     */
    private fun initialDisplayRotation(
        displayProvider: () -> Display?,
        displayManager: DisplayManager,
    ): QuarterTurns? {
        val viewDisplay = displayProvider()
        if (viewDisplay == null) {
            // `Log.i` et non un avertissement : la vue n'est pas encore attachée chaque fois que la
            // liaison gagne la course contre la première traversée de la vue, ce qui est courant et
            // non une anomalie. Sous une étiquette que le protocole fait compter, un avertissement
            // de routine use la seule chose qui fasse lever les yeux.
            Log.i(TAG, "Affichage de la vue inconnu à la liaison : repli sur l'affichage par défaut")
        }
        val display = viewDisplay ?: displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        return quarterTurnsOfSurfaceRotation(display.rotation)
    }

    /**
     * L'écart tel que l'overlay va le calculer, pour que les deux lignes de journal se lisent sans
     * soustraction de tête — c'est sur elles que repose le protocole sur appareil.
     *
     * « inconnu » plutôt qu'un zéro de repli : un écart faux dans le journal ferait conclure à
     * l'envers pendant une séance.
     */
    private fun displayGapLabelOf(analysisRotation: QuarterTurns): String {
        val displayRotation = trackedDisplayRotation ?: return "inconnu"
        return "${(analysisRotation - displayRotation).degrees}°"
    }

    /** Idempotente : sans écouteur enregistré, elle ne fait rien. */
    private fun unregisterDisplayListener() {
        val listener = displayListener ?: return
        val displayManager = ContextCompat.getSystemService(context, DisplayManager::class.java)
        displayManager?.unregisterDisplayListener(listener)
        displayListener = null
    }
}

/**
 * Grand côté sur petit côté : comparé dans ce sens, l'orientation du tampon ne fait pas passer un
 * 4:3 et un 3:4 pour deux rapports différents.
 */
private fun Size.sideRatio(): Float = max(width, height).toFloat() / min(width, height)

/**
 * La frontière Android → domaine. Un `when` explicite et non une multiplication par 90 : c'est la
 * conversion que fait `CameraOrientationUtil.surfaceRotationToDegrees` de CameraX, et l'égalité
 * numérique entre `ROTATION_90` et 1 n'est pas une promesse de la plateforme.
 *
 * `null` pour une valeur inconnue — impossible aujourd'hui, `Surface` n'en a que quatre. L'appelant
 * garde alors la rotation courante : poser une rotation au hasard orienterait une image sans qu'un
 * seul message le dise.
 */
private fun quarterTurnsOfSurfaceRotation(rotation: Int): QuarterTurns? =
    when (rotation) {
        Surface.ROTATION_0 -> QuarterTurns.NONE
        Surface.ROTATION_90 -> QuarterTurns.QUARTER
        Surface.ROTATION_180 -> QuarterTurns.HALF
        Surface.ROTATION_270 -> QuarterTurns.THREE_QUARTERS
        else -> null
    }

/** Et la frontière inverse, totale celle-là : les quatre quarts de tour ont tous leur constante. */
private fun surfaceRotationOf(quarterTurns: QuarterTurns): Int =
    when (quarterTurns) {
        QuarterTurns.NONE -> Surface.ROTATION_0
        QuarterTurns.QUARTER -> Surface.ROTATION_90
        QuarterTurns.HALF -> Surface.ROTATION_180
        QuarterTurns.THREE_QUARTERS -> Surface.ROTATION_270
    }
