package fr.upjv.bodyvision.core.domain

/**
 * Un quart de tour, dans le sens **horaire**, appliqué à une image.
 *
 * C'est la convention de `Surface.ROTATION_*` et de `ImageInfo.rotationDegrees` : la valeur décrit
 * la rotation **de l'image** qui la remet droite, et non celle de l'appareil. Un appareil tourné
 * d'un quart de tour horaire demande donc 270°, et c'est `analysisRotationFor` qui porte ce
 * renversement.
 *
 * Un type et non un `Int`, parce que trois conventions de rotation se croisent dans ce projet : les
 * constantes `Surface.ROTATION_*`, qui valent 0 à 3 ; les degrés, 0 à 270 ; et les angles physiques
 * de l'`OrientationEventListener`, 0 à 359. Un entier ne dirait pas laquelle, et les trois se
 * compileraient.
 *
 * Dans `core/domain` et nulle part ailleurs : un quart de tour est de la géométrie, il n'appartient
 * ni à la caméra ni à la pose. Le mettre dans `camera/domain` ferait dépendre `pose/ui` de
 * `camera/`, ce que SCRUM-36 a refusé en ne donnant à l'overlay qu'un booléen `isMirrored` ; le
 * mettre dans `pose/domain` ferait dépendre `camera/data` de `pose/`, donc un cycle entre
 * fonctionnalités, puisque `pose/data` dépend déjà de `camera/data` pour `FrameAnalysis`.
 *
 * **L'ordre de déclaration a ici un sens**, contrairement à celui de `PoseLandmarkType`, dont le
 * KDoc interdit `ordinal` : chaque valeur est le nombre de quarts de tour qu'elle nomme, donc
 * `ordinal` *est* ce nombre. C'est ce qui rend [minus] exact sans recherche ni cas d'échec. Insérer
 * une valeur au milieu de cette liste serait donc une faute, et c'est écrit pour que personne ne
 * s'autorise à la trier.
 */
enum class QuarterTurns(
    val degrees: Int,
) {
    NONE(0),
    QUARTER(90),
    HALF(180),
    THREE_QUARTERS(270),
}

/**
 * L'écart entre deux quarts de tour, ramené dans 0..270.
 *
 * C'est l'opération dont l'overlay a besoin : `analyse - affichage` donne la rotation horaire qui
 * mène du repère de l'image analysée à celui de l'aperçu. La démonstration est dans
 * `docs/plan-s6.md`.
 *
 * **Une soustraction sur les ordinaux, modulo quatre, et rien d'autre** : aucune recherche dans la
 * table, aucun cas d'échec, aucune levée. `Int.mod` et non `%`, parce que `mod` rend toujours un
 * résultat positif là où `%` garde le signe du dividende — un écart négatif sortirait de la table.
 * Cette fonction est sur le chemin du dessin, trente fois par seconde et pour chacun des 33 points :
 * un chemin d'erreur qui ne peut jamais se produire n'y a pas sa place.
 */
operator fun QuarterTurns.minus(other: QuarterTurns): QuarterTurns =
    QuarterTurns.entries[(ordinal - other.ordinal).mod(QuarterTurns.entries.size)]
