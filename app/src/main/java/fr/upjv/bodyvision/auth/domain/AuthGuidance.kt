package fr.upjv.bodyvision.auth.domain

/**
 * Ce que le bandeau compact dit à l'utilisateur pendant qu'il tape.
 *
 * Le **choix** de la phrase est ici, en Kotlin pur et testable ; les phrases elles-mêmes vivent
 * dans `strings.xml`, parce qu'elles sont du texte d'interface.
 *
 * Les maquettes `SaisieConnexion` et `SaisieInscription` ne dessinent **qu'un cas chacune** —
 * « Le haut du corps est lu… » à 10/13, et « Encore 3 caractères… » à 7/10. Les autres états ont
 * été proposés puis validés le 24/12 ; ils ne viennent donc pas de la maquette, et c'est écrit
 * dans `docs/plan-s7.md`.
 */
sealed interface LoginGuidance {
    /** L'adresse n'est pas encore valide : c'est elle qui allume le haut du corps. */
    data object CompleteEmail : LoginGuidance

    /** L'adresse est lue, le mot de passe reste à faire. Le cas dessiné par la maquette. */
    data object UpperBodyRead : LoginGuidance

    /** Treize sur treize : il ne reste qu'à envoyer. */
    data object Ready : LoginGuidance
}

/** Ce que dit le bandeau de la connexion, d'après le seul compte d'articulations allumées. */
fun loginGuidance(lit: LitJoints): LoginGuidance =
    when {
        lit.upper < UPPER_JOINT_COUNT -> LoginGuidance.CompleteEmail
        lit.lower < LOWER_JOINT_COUNT -> LoginGuidance.UpperBodyRead
        else -> LoginGuidance.Ready
    }

/**
 * La borne que le compteur affiche à droite de la barre oblique.
 *
 * Dix tant qu'on la vise, **128 dès qu'on la dépasse** : la question change, et « 131 / 10 » ne
 * dirait rien. C'est la même règle dans les deux états de l'écran — au repos et dans le bandeau
 * compact — et elle vit ici pour qu'il n'y ait qu'un endroit où la lire.
 */
fun passwordCounterBound(length: Int): Int = if (length > PASSWORD_MAX_LENGTH) PASSWORD_MAX_LENGTH else VERTEBRA_COUNT

/**
 * Combien de caractères manquent à la colonne pour tenir debout, ou `0` quand elle tient.
 *
 * Un entier plutôt qu'un type fermé : la phrase de l'inscription **porte ce nombre**, et un zéro
 * distingue déjà sans ambiguïté le cas « elle tient debout ». C'est aussi ce nombre que le pluriel
 * de `strings.xml` consomme — « Encore 1 caractère » au singulier.
 */
fun missingVertebrae(password: String): Int = (PASSWORD_MIN_LENGTH - characterCount(password)).coerceAtLeast(0)
