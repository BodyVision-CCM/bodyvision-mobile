package fr.upjv.bodyvision.auth.ui

/**
 * Les trois destinations de l'application, et il n'y en a pas de quatrième.
 *
 * **La réussite n'en est pas une** : c'est un état de l'écran de connexion ou d'inscription, porté
 * par `isSucceeded` dans [AuthUiState]. En faire une destination obligerait à retenir d'où l'on
 * vient pour savoir quoi afficher, alors que l'écran qui a réussi est déjà celui qui est là.
 *
 * Pas de bibliothèque de navigation : trois valeurs dans un état suffisent, et `navigation-compose`
 * est explicitement hors périmètre.
 */
enum class AuthDestination {
    LOGIN,
    REGISTER,
    LIVE_SESSION,
}
