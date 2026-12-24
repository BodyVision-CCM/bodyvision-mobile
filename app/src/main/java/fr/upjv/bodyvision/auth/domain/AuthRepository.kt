package fr.upjv.bodyvision.auth.domain

/**
 * Le guichet unique de l'authentification. **C'est le seul type d'authentification que les écrans
 * connaissent** : ils ne savent pas si derrière il y a un faux en mémoire, un client HTTP ou autre
 * chose, et c'est ce qui permettra à SCRUM-53 de brancher le vrai service sans toucher à un seul
 * composable.
 *
 * Kotlin pur : ni `Context`, ni Android, ni ML Kit. Les dépendances pointent vers l'intérieur.
 *
 * Les trois fonctions suspendent et **ne lèvent pas** pour un échec attendu : les quatre issues
 * font partie du type de retour ([AuthOutcome]). Une panne inattendue, elle, remonte.
 */
interface AuthRepository {
    /** Vérifie un couple déjà validé en forme. Rend [AuthOutcome.EmailAlreadyRegistered] jamais. */
    suspend fun login(
        email: String,
        password: String,
    ): AuthOutcome

    /** Crée un compte. Rend [AuthOutcome.InvalidCredentials] jamais. */
    suspend fun register(
        email: String,
        password: String,
    ): AuthOutcome

    /**
     * Le bouton Google passe par ici comme le reste, pour que l'écran n'ait qu'un seul
     * interlocuteur. La vraie connexion Google est SCRUM-118, au S10 : rien n'est anticipé ici, ni
     * Credential Manager, ni identifiant OAuth.
     */
    suspend fun signInWithGoogle(): AuthOutcome
}
