package fr.upjv.bodyvision.session.ui

import fr.upjv.bodyvision.camera.data.CameraLens
import fr.upjv.bodyvision.core.domain.QuarterTurns

/**
 * Tout ce que l'écran de session affiche ou donne à ses composants, et rien d'autre. Les deux
 * rotations sont la seule exception à « affiche » : elles ne se lisent nulle part à l'écran, elles
 * décident de la projection de l'overlay et de ce qu'il oublie.
 *
 * Scalaires uniquement : les 33 landmarks ne passeront jamais par ici. Publier un nouvel état
 * 30 fois par seconde recomposerait l'écran à chaque image, pour des chiffres qu'un œil lit une
 * fois par seconde. Les poses, elles, passent par le flux de `MlKitPoseSource`.
 */
data class LiveSessionUiState(
    val permission: CameraPermissionStatus = CameraPermissionStatus.UNKNOWN,
    /**
     * L'objectif à lier, et celui dont l'aperçu est affiché. `null` tant que les objectifs de
     * l'appareil ne sont pas connus.
     *
     * Ce `null` est un état, pas un oubli d'initialisation : l'écran n'affiche alors rien et ne
     * lie aucune caméra. Partir de [CameraLens.BACK] « en attendant » ferait un battement de
     * caméra arrière à chaque lancement pour qui a choisi la frontale, et un écran « caméra
     * indisponible » sur un appareil sans caméra arrière — pour une absence d'objectif, pas pour
     * une panne. C'est [resolveCameraLens] qui le décide.
     *
     * C'est aussi lui qui décide du miroir de l'overlay, parce que c'est lui qui est lié : les
     * coordonnées des poses, elles, restent dans le repère de l'image.
     */
    val lens: CameraLens? = null,
    /**
     * Vrai seulement quand l'appareil a les deux objectifs. Faux tant qu'on ne le sait pas
     * encore, parce qu'un bouton qui apparaît puis disparaît est pire qu'un bouton qui arrive
     * une fraction de seconde après l'aperçu.
     */
    val isLensSwitchAvailable: Boolean = false,
    /**
     * Le repère dans lequel les poses arrivent : l'orientation physique de l'appareil, au dernier
     * quart de tour franchi, telle que la liaison l'a posée sur l'`ImageAnalysis`.
     *
     * **C'est la source de vérité du projet pour cette valeur**, et elle vit ici parce que le
     * `ViewModel` est le seul à survivre à une rotation de configuration comme à une bascule
     * d'objectif, qui refont toutes deux la liaison. Celle-ci la relit à chaque fois, et l'invariant
     * est qu'elle porte exactement ce qui est posé sur l'analyse.
     *
     * `NONE` au tout premier démarrage, avant la première lecture du capteur — pas un « inconnu »,
     * mais ce qu'`ImageAnalysis` aurait pris de lui-même en portrait.
     */
    val analysisRotation: QuarterTurns = QuarterTurns.NONE,
    /**
     * Le repère dans lequel l'aperçu est dessiné : la rotation de l'affichage que `PreviewView`
     * suit, et que nous ne choisissons pas.
     *
     * Sa **différence** avec [analysisRotation] est ce que l'overlay compense à la projection. C'est
     * une affaire d'affichage, jamais de données : les coordonnées des poses et de la télémétrie ne
     * dépendent pas de ce champ.
     */
    val displayRotation: QuarterTurns = QuarterTurns.NONE,
    /**
     * Vrai quand la caméra est durablement inutilisable : la liaison a échoué, ou CameraX a
     * signalé une erreur critique. C'est bien un état et non un message ponctuel :
     * l'indisponibilité dure tant qu'on ne réessaie pas, et une notification passagère
     * laisserait un écran noir sans explication ni moyen de reprendre.
     *
     * Verrouillé jusqu'à `onRetryCamera()` : seul l'utilisateur le désarme.
     */
    val isCameraUnavailable: Boolean = false,
    /**
     * Vrai pendant une erreur *récupérable*, dont CameraX se relève seul — typiquement une
     * autre application qui tient la caméra.
     *
     * Distinct de [isCameraUnavailable] parce que la conduite à tenir est l'inverse : ici il
     * n'y a rien à faire qu'attendre, et surtout rien à démonter. L'écran garde donc l'aperçu
     * et se contente d'un bandeau par-dessus ; se désarme tout seul au retour de la caméra.
     */
    val isCameraRecovering: Boolean = false,
    /**
     * Images analysées par seconde, publié une fois par seconde par le battement du
     * `ViewModel`. C'est le débit de l'inférence, comparable aux 29,4 FPS mesurés en SCRUM-22,
     * et non ce qui survit au tampon du flux de poses.
     */
    val fps: Int = 0,
    /**
     * Vrai tant qu'une série est en cours d'enregistrement. Un scalaire, et c'est tout ce que
     * l'écran a besoin de savoir : les images collectées ne passent pas par ici, elles vont
     * directement de la source de poses à l'accumulateur de la série.
     *
     * Repasse à faux dès que la série est close, y compris quand elle se termine **sans que
     * personne n'ait touché le bouton** — rotation, bascule d'objectif, ou 900e image gardée. Le
     * bouton revient alors de lui-même sur « Démarrer », et l'indicateur disparaît : montrer un
     * enregistrement qui n'existe plus ferait croire qu'on capte encore.
     */
    val isRecording: Boolean = false,
    /**
     * Vrai quand un enregistrement est possible, c'est-à-dire quand le dossier d'écriture est
     * connu. Faux le temps que l'écran le demande au système, et durablement sur un appareil sans
     * stockage externe monté.
     *
     * L'écran en fait un bouton **inactif** plutôt qu'un bouton sans effet : collecter une série
     * qu'on ne saurait pas écrire serait pire que ne rien faire, et une action refusée doit se
     * voir.
     */
    val isRecordingAvailable: Boolean = false,
    /**
     * Nombre de points du squelette dans la dernière pose analysée : 33 quand quelqu'un est
     * dans le cadre, 0 sinon.
     *
     * Vaut 0 dès qu'un battement ne compte aucune image analysée. Sans cette remise à zéro, un
     * aperçu figé — une autre application tient la caméra — afficherait « 0 FPS, 33 points »,
     * c'est-à-dire un compte périmé présenté comme une mesure.
     */
    val detectedLandmarkCount: Int = 0,
)
