package fr.upjv.bodyvision.auth.domain

/**
 * Bornes du mot de passe, reprises du schéma `Credentials` du contrat OpenAPI :
 * `minLength: 10`, `maxLength: 128`.
 */
const val PASSWORD_MIN_LENGTH = 10
const val PASSWORD_MAX_LENGTH = 128

/**
 * Forme minimale d'une adresse : du texte, une arobase, du texte, un point, deux caractères.
 * Reprise telle quelle de la maquette.
 *
 * **Elle est volontairement simple, et c'est le serveur qui fait foi** : le contrat déclare
 * `format: email` et répond 422 pour une adresse qu'il refuse. Une expression plus riche ne
 * gagnerait rien ici et refuserait des adresses valides — les adresses légales sont bien plus
 * variées que ce que l'intuition suggère. Son seul rôle est d'éviter un aller-retour pour une
 * saisie manifestement incomplète, et de décider quand le haut du coureur s'allume.
 */
private val EMAIL_SHAPE = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]{2,}$""")

/**
 * Ce qui empêche un couple d'être envoyé.
 *
 * Fermé : l'écran doit une phrase à chacun de ces cas, et `when` le lui rappellera.
 */
sealed interface CredentialsProblem {
    data object MalformedEmail : CredentialsProblem

    data object PasswordTooShort : CredentialsProblem

    data object PasswordTooLong : CredentialsProblem
}

/**
 * Le nombre de **caractères** d'une chaîne, au sens où le serveur les compte.
 *
 * `codePointCount` et non `length` : `String.length` rend des unités UTF-16, et tout caractère
 * hors du plan multilingue de base — un émoji, par exemple — en occupe **deux**. Six émojis font
 * donc 12 selon `length` et 6 ici, et ce sont les 6 qui comptent : `len()` d'une `str` Python
 * compte des points de code, et c'est sur `len()` que s'appuie la contrainte `min_length` de
 * Pydantic côté serveur. Compter en UTF-16 accepterait ici un mot de passe que le serveur
 * refuserait.
 *
 * Trou assumé : ni le client ni le serveur ne normalisent en NFC. « é » précomposé vaut 1 des deux
 * côtés, « e » suivi d'un accent combinant vaut 2 des deux côtés — les deux restent d'accord entre
 * eux, mais le même mot de passe tapé sur deux claviers différents peut ne pas avoir la même
 * longueur. Voir les limites connues de `docs/plan-s7.md`.
 */
fun characterCount(text: String): Int = text.codePointCount(0, text.length)

/** Vrai si l'adresse a la forme attendue. Voir [EMAIL_SHAPE] pour ce que « forme » veut dire ici. */
fun isEmailShapeValid(email: String): Boolean = EMAIL_SHAPE.matches(email)

/**
 * Le premier problème qui empêche l'envoi, ou `null` si le couple peut partir.
 *
 * L'e-mail est examiné d'abord parce que c'est le premier champ : signaler le mot de passe d'un
 * formulaire dont l'adresse est vide désignerait le mauvais endroit.
 */
fun validateCredentials(
    email: String,
    password: String,
): CredentialsProblem? {
    if (!isEmailShapeValid(email)) return CredentialsProblem.MalformedEmail
    val length = characterCount(password)
    if (length < PASSWORD_MIN_LENGTH) return CredentialsProblem.PasswordTooShort
    if (length > PASSWORD_MAX_LENGTH) return CredentialsProblem.PasswordTooLong
    return null
}
