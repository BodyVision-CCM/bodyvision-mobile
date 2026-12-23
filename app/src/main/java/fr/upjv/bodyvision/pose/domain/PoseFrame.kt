package fr.upjv.bodyvision.pose.domain

/**
 * Une pose détectée sur une image.
 *
 * Un point non détecté est une **clé absente** de [landmarks], jamais une valeur nulle :
 * les appelants ne peuvent donc pas déréférencer un point manquant par accident.
 * Une image sans personne donne une pose à [landmarks] vide.
 *
 * [imageSize] est la taille de l'image **redressée** dans laquelle les coordonnées de
 * [landmarks] ont été normalisées. Elle fait partie de la pose et non de son contexte : sans
 * elle, un x de 0,5 ne permet ni de projeter le point sur une vue, ni de savoir ce qu'un écart
 * en x vaut par rapport au même écart en y.
 *
 * **Le repère est celui de la gravité, au quart de tour près** (SCRUM-113) : l'analyse suit
 * l'orientation physique de l'appareil, donc le haut de cette image est le haut du monde réel, à la
 * précision d'un quart de tour. C'est ce repère que la télémétrie décrit, et c'est lui qui permettra
 * de mesurer une inclinaison par rapport à la verticale. Ce n'est **pas** forcément le repère de
 * l'aperçu : l'écart, quand il y en a un, est compensé au moment de la projection et nulle part
 * ailleurs. Aucune information de rotation n'entre ici — le contrat de télémétrie n'a pas de champ
 * pour ça, et la taille suffit à la projection.
 *
 * [timestampMs] est l'horodatage de l'image, relatif au démarrage de l'appareil.
 */
data class PoseFrame(
    val landmarks: Map<PoseLandmarkType, NormalizedLandmark>,
    val imageSize: UprightImageSize,
    val timestampMs: Long,
)
