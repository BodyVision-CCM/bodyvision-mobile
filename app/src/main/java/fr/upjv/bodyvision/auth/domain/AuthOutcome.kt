package fr.upjv.bodyvision.auth.domain

/**
 * Ce qu'une tentative d'authentification peut donner, et rien d'autre.
 *
 * Fermé (`sealed`) pour que `when` oblige à traiter chaque cas : le jour où le contrat ajoutera une
 * réponse, le compilateur désignera tous les endroits à reprendre, au lieu de laisser une branche
 * `else` l'avaler en silence.
 *
 * Les trois échecs reprennent les réponses du contrat, et **ne distinguent pas** l'e-mail inconnu
 * du mauvais mot de passe : c'est la même règle anti-énumération que le serveur, qui répond 401
 * `INVALID_CREDENTIALS` dans les deux cas (`bodyvision-user-service`, `app/routers/auth.py:83`).
 * Un type qui saurait faire la différence serait déjà la fuite.
 */
sealed interface AuthOutcome {
    /** 200 sur `/auth/login`, 201 sur `/auth/register`. */
    data class Succeeded(
        val tokens: TokenPair,
    ) : AuthOutcome

    /** 401 `INVALID_CREDENTIALS`. */
    data object InvalidCredentials : AuthOutcome

    /** 409 `EMAIL_ALREADY_REGISTERED`, propre à l'inscription. */
    data object EmailAlreadyRegistered : AuthOutcome

    /**
     * Le service n'a pas répondu. Hors contrat : c'est l'absence de réponse, pas une réponse.
     * Seul échec dont on propose de réessayer, parce que c'est le seul que réessayer peut lever.
     */
    data object ServiceUnreachable : AuthOutcome
}
