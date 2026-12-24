package fr.upjv.bodyvision.auth.ui

/**
 * Ce que l'écran a à annoncer en ambre, et rien de plus.
 *
 * Distinct d'`AuthOutcome` : celui-là décrit ce que le dépôt a répondu, celui-ci ce que l'écran
 * montre. Les deux se ressemblent aujourd'hui et vont diverger — `AuthOutcome` suivra le contrat,
 * [AuthFailure] suivra la maquette. [PasswordTooLong] n'a d'ailleurs aucune réponse serveur
 * derrière lui : il est levé pendant la saisie, avant tout appel.
 *
 * Fermé, donc l'écran ne peut pas oublier d'en traiter un.
 */
sealed interface AuthFailure {
    /** 401. Le même message pour un e-mail inconnu et un mauvais mot de passe : règle anti-énumération. */
    data object InvalidCredentials : AuthFailure

    /** 409, à l'inscription seulement. */
    data object EmailAlreadyRegistered : AuthFailure

    /** Pas de réponse du tout. Le seul cas où « Réessayer » a un sens. */
    data object ServiceUnreachable : AuthFailure

    /** Levé pendant la frappe, sans appel : au-delà de 128 caractères, le serveur refuserait. */
    data object PasswordTooLong : AuthFailure
}

/** Seule une panne se réessaie : réessayer un 401 ou un 409 redonnerait la même réponse. */
val AuthFailure.isRetryable: Boolean
    get() = this == AuthFailure.ServiceUnreachable
