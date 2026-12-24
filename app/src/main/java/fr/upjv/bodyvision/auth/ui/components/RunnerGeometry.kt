package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.ui.geometry.Offset
import fr.upjv.bodyvision.auth.domain.LitJoints
import fr.upjv.bodyvision.auth.domain.UPPER_JOINT_COUNT

/**
 * Les coordonnées du coureur, partagées par les deux dessins : celui de l'état au repos et celui
 * du bandeau compact.
 *
 * Ce sont bien les **mêmes données** dans les deux maquettes — seuls le repère de projection et les
 * rayons changent. Les dupliquer ferait deux sources de vérité pour une seule silhouette, et la
 * première retouche les ferait diverger.
 *
 * **L'ordre est le contrat** avec `litJoints` du domaine, qui ne rend que deux comptes : les sept
 * articulations du haut du corps d'abord, les six du bas ensuite.
 */
internal val RUNNER_JOINTS =
    listOf(
        Offset(200f, 40f), // tête
        Offset(210f, 88f), // épaule droite
        Offset(176f, 92f), // épaule gauche
        Offset(238f, 124f), // coude droit
        Offset(148f, 126f), // coude gauche
        Offset(264f, 94f), // poignet droit
        Offset(126f, 100f), // poignet gauche
        Offset(186f, 182f), // hanche droite
        Offset(166f, 180f), // hanche gauche
        Offset(232f, 216f), // genou droit
        Offset(140f, 238f), // genou gauche
        Offset(220f, 284f), // cheville droite
        Offset(92f, 264f), // cheville gauche
    )

/** Les quatorze os, par indices dans [RUNNER_JOINTS]. Un os s'allume quand ses deux bouts le sont. */
internal val RUNNER_BONES =
    listOf(
        0 to 1,
        0 to 2,
        1 to 2,
        1 to 3,
        3 to 5,
        2 to 4,
        4 to 6,
        1 to 7,
        2 to 8,
        7 to 8,
        7 to 9,
        9 to 11,
        8 to 10,
        10 to 12,
    )

/** La tête est la seule articulation d'un rayon différent. */
internal const val RUNNER_HEAD_INDEX = 0

/**
 * L'articulation d'index donné est-elle allumée ? Les sept premières suivent le compte du haut, les
 * six suivantes celui du bas. C'est le seul endroit, côté dessin, qui connaît ce découpage.
 */
internal fun isRunnerJointLit(
    index: Int,
    lit: LitJoints,
): Boolean =
    if (index < UPPER_JOINT_COUNT) {
        index < lit.upper
    } else {
        index - UPPER_JOINT_COUNT < lit.lower
    }

/**
 * Vrai pour la dernière articulation allumée de chaque moitié : ce sont celles qui viennent
 * d'apparaître, et donc celles qui rebondissent.
 */
internal fun isRunnerJointMostRecentlyLit(
    index: Int,
    lit: LitJoints,
): Boolean = index == lit.upper - 1 || index == UPPER_JOINT_COUNT + lit.lower - 1
