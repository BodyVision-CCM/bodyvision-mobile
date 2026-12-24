package fr.upjv.bodyvision.auth.data

import fr.upjv.bodyvision.auth.domain.AuthOutcome
import fr.upjv.bodyvision.auth.domain.AuthRepository
import fr.upjv.bodyvision.auth.domain.TokenPair
import kotlinx.coroutines.delay

/**
 * Compte de démonstration, **pré-inscrit**. Ce n'est pas un secret : l'adresse est dans un domaine
 * réservé aux tests, le mot de passe ne déverrouille rien, et il n'existe que dans cette classe.
 * Il est documenté dans le README parce que la démonstration du jalon 1 commence par lui.
 */
const val DEMO_EMAIL = "demo@bodyvision.test"
const val DEMO_PASSWORD = "squat-parfait"

/**
 * Adresse réservée qui simule un service injoignable, à la connexion comme à l'inscription. Elle
 * donne un moyen de montrer le chemin de panne et le bouton « Réessayer » sans débrancher quoi que
 * ce soit.
 */
const val UNREACHABLE_EMAIL = "panne@bodyvision.test"

/**
 * Ce que coûte un appel : assez pour qu'un état de chargement se voie et que la double tape soit
 * un vrai cas, assez peu pour ne pas lasser en démonstration.
 */
private const val CALL_DURATION_MS = 800L

/**
 * L'implémentation factice de [AuthRepository]. **Les comptes vivent en mémoire** et disparaissent
 * avec le processus : il n'y a ni réseau, ni base locale, et c'est le périmètre du ticket.
 *
 * `delay` nu, sans dispatcher imposé : le temps est alors virtualisable par `runTest`, donc les
 * tests de cette classe et du `ViewModel` ne durent pas huit dixièmes de seconde par cas.
 *
 * Les jetons rendus sont des étiquettes lisibles, pas des JWT : rien ici ne les vérifie, et un
 * faux JWT donnerait l'illusion d'une signature.
 */
class FakeAuthRepository : AuthRepository {
    private val passwordsByEmail = mutableMapOf(DEMO_EMAIL to DEMO_PASSWORD)

    override suspend fun login(
        email: String,
        password: String,
    ): AuthOutcome {
        delay(CALL_DURATION_MS)
        val normalized = email.normalizedEmail()
        if (normalized == UNREACHABLE_EMAIL) return AuthOutcome.ServiceUnreachable

        // Une seule comparaison pour « e-mail inconnu » et « mauvais mot de passe » : ce n'est pas
        // une simplification, c'est la règle anti-énumération. Deux branches ici feraient deux
        // messages demain.
        val isKnown = passwordsByEmail[normalized] == password
        return if (isKnown) AuthOutcome.Succeeded(tokensFor(normalized)) else AuthOutcome.InvalidCredentials
    }

    override suspend fun register(
        email: String,
        password: String,
    ): AuthOutcome {
        delay(CALL_DURATION_MS)
        val normalized = email.normalizedEmail()
        if (normalized == UNREACHABLE_EMAIL) return AuthOutcome.ServiceUnreachable
        if (passwordsByEmail.containsKey(normalized)) return AuthOutcome.EmailAlreadyRegistered

        passwordsByEmail[normalized] = password
        return AuthOutcome.Succeeded(tokensFor(normalized))
    }

    override suspend fun signInWithGoogle(): AuthOutcome {
        delay(CALL_DURATION_MS)
        return AuthOutcome.Succeeded(tokensFor("google@bodyvision.test"))
    }

    private fun tokensFor(email: String) =
        TokenPair(
            accessToken = "faux-jeton-acces-$email",
            refreshToken = "faux-jeton-rafraichissement-$email",
            expiresInSeconds = 900,
        )
}

/**
 * Les adresses se comparent sans tenir compte de la casse : quelqu'un qui s'inscrit en
 * « Demo@… » et se connecte en « demo@… » doit retrouver son compte. Le serveur fait de même.
 */
private fun String.normalizedEmail() = trim().lowercase()
