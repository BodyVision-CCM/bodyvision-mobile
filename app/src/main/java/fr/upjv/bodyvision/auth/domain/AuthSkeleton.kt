package fr.upjv.bodyvision.auth.domain

/** Les treize articulations du coureur de la maquette : sept en haut du corps, six en bas. */
const val UPPER_JOINT_COUNT = 7
const val LOWER_JOINT_COUNT = 6
const val JOINT_COUNT = UPPER_JOINT_COUNT + LOWER_JOINT_COUNT

/** Les dix vertèbres de la colonne de l'inscription, une par caractère attendu. */
const val VERTEBRA_COUNT = 10

/** En deçà, le haut du coureur progresse d'une articulation tous les trois caractères saisis. */
private const val EMAIL_CHARACTERS_PER_JOINT = 3

/**
 * Combien d'articulations sont allumées, en haut et en bas.
 *
 * Deux entiers et rien d'autre : c'est tout ce que le dessin a besoin de savoir. Ni l'e-mail ni le
 * mot de passe ne descendent jusqu'au `Canvas`.
 */
data class LitJoints(
    val upper: Int,
    val lower: Int,
) {
    val total: Int get() = upper + lower
}

/**
 * L'allumage du coureur, d'après la saisie. Règle reprise de la maquette : **l'e-mail allume les
 * sept points du haut du corps, le mot de passe les six du bas**.
 *
 * Chaque moitié ne se complète qu'une fois son champ valide — le dernier point est la récompense de
 * la validité, pas d'un caractère de plus. Avant ça, la progression est plafonnée à un point en
 * dessous : six sur sept en haut, cinq sur six en bas.
 *
 * Fonction pure, donc testable sur la JVM, et appelée par le `ViewModel` : le composable de dessin
 * ne reçoit que le résultat, ce qui lui permet d'être sauté quand la saisie change sans changer le
 * compte.
 *
 * À la réussite, les treize s'allument quelle que soit la saisie.
 *
 * Écart assumé avec la maquette : elle compte le haut sur `email.length`, donc en unités UTF-16,
 * alors qu'elle compte déjà le bas en points de code. Les deux moitiés comptent ici de la même
 * façon, en points de code, comme [characterCount] et comme le serveur.
 */
fun litJoints(
    email: String,
    password: String,
    isSucceeded: Boolean,
): LitJoints {
    if (isSucceeded) return LitJoints(UPPER_JOINT_COUNT, LOWER_JOINT_COUNT)

    val upper =
        if (isEmailShapeValid(email)) {
            UPPER_JOINT_COUNT
        } else {
            minOf(UPPER_JOINT_COUNT - 1, characterCount(email) / EMAIL_CHARACTERS_PER_JOINT)
        }

    val passwordLength = characterCount(password)
    val lower =
        if (passwordLength >= PASSWORD_MIN_LENGTH) {
            LOWER_JOINT_COUNT
        } else {
            minOf(LOWER_JOINT_COUNT - 1, passwordLength * LOWER_JOINT_COUNT / PASSWORD_MIN_LENGTH)
        }

    return LitJoints(upper, lower)
}

/**
 * Le nombre de vertèbres allumées : une par caractère, plafonné à dix.
 *
 * C'est la colonne de l'inscription, et elle se remplit **caractère par caractère** — d'où le
 * plafond plutôt qu'un pourcentage : à dix caractères la colonne est pleine, et les caractères
 * suivants ne la changent plus.
 */
fun litVertebrae(password: String): Int = minOf(VERTEBRA_COUNT, characterCount(password))
