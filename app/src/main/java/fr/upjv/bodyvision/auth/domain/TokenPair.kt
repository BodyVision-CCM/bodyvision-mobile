package fr.upjv.bodyvision.auth.domain

/**
 * Le couple de jetons rendu par une connexion ou une inscription réussie.
 *
 * Repris du schéma `TokenPair` du contrat OpenAPI (`bodyvision-contracts`, branche `main`) :
 * `accessToken`, `refreshToken` et `expiresIn`, une durée **en secondes**. Le nom du champ porte
 * ici son unité, parce qu'un entier nu appelle la question à chaque lecture.
 *
 * Ce type ne sait pas se rafraîchir : `/auth/refresh` et l'expiration arrivent avec SCRUM-53.
 */
data class TokenPair(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Int,
)
