package fr.upjv.bodyvision.auth.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.upjv.bodyvision.auth.domain.AuthOutcome
import fr.upjv.bodyvision.auth.domain.AuthRepository
import fr.upjv.bodyvision.auth.domain.CredentialsProblem
import fr.upjv.bodyvision.auth.domain.TokenPair
import fr.upjv.bodyvision.auth.domain.characterCount
import fr.upjv.bodyvision.auth.domain.litJoints
import fr.upjv.bodyvision.auth.domain.litVertebrae
import fr.upjv.bodyvision.auth.domain.missingVertebrae
import fr.upjv.bodyvision.auth.domain.validateCredentials
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * **La seule clé écrite dans le `SavedStateHandle`.** Il n'y en a pas pour le mot de passe, et il
 * ne doit jamais y en avoir : un test de `AuthViewModelTest` échoue si quelqu'un en ajoute une.
 */
private const val EMAIL_KEY = "email"

/**
 * Laquelle des deux actions a été soumise en dernier.
 *
 * Sans ça, « Réessayer » rejouerait toujours l'envoi du formulaire : une panne survenue sur le
 * bouton Google renverrait vers `login()`, et si les champs sont vides l'envoi serait refusé **en
 * silence**, sans changer d'état ni écrire sa ligne de journal. Le bouton ne ferait rien, ce qui est
 * mot pour mot le critère d'échec du scénario 5 du protocole sur appareil.
 *
 * Latent tant que le faux dépôt fait toujours réussir Google ; atteignable dès SCRUM-53.
 */
private enum class SubmittedAction {
    CREDENTIALS,
    GOOGLE,
}

/** Ce qui change au fil d'un parcours, par opposition à ce que l'utilisateur tape. */
private data class AuthProgress(
    val destination: AuthDestination = AuthDestination.LOGIN,
    val isSubmitting: Boolean = false,
    val isSucceeded: Boolean = false,
    val failure: AuthFailure? = null,
)

/**
 * Décide de l'état des écrans d'authentification. Ne connaît ni `Context`, ni composable, ni
 * implémentation de dépôt : il reçoit une [AuthRepository] et ne sait pas ce qu'il y a derrière.
 *
 * **Où vit quoi, et pourquoi.** Trois propriétaires, un par valeur, jamais deux copies à
 * resynchroniser :
 * - l'**e-mail** appartient au [SavedStateHandle]. Il survit donc à la mort du processus, ce qui
 *   est commode et sans danger ;
 * - le **mot de passe** appartient à `password`, un champ ordinaire de ce `ViewModel`. Il survit à
 *   la rotation parce que le `ViewModel` y survit — `ComponentActivity` retient son
 *   `ViewModelStore` à travers la recréation — et **pas** à la mort du processus, ce qui est voulu.
 *   Le `Bundle` du `SavedStateHandle` est remis au système, qui le garde en mémoire hors du
 *   processus de l'application : un mot de passe n'y va pas ;
 * - les **jetons** appartiennent à `tokens`, en mémoire. Ils ne sont dans aucun état d'écran, donc
 *   rien ne peut les afficher ni les journaliser par inadvertance. Leur persistance est hors
 *   périmètre : après la mort du processus, l'application redemande la connexion.
 */
class AuthViewModel(
    private val repository: AuthRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val email = savedStateHandle.getStateFlow(EMAIL_KEY, "")
    private val password = MutableStateFlow("")
    private val progress = MutableStateFlow(AuthProgress())

    /** En mémoire seulement, et hors de l'état d'écran. Voir le commentaire de classe. */
    private var tokens: TokenPair? = null

    /**
     * L'appel en vol, gardé pour pouvoir l'annuler quand l'écran qui l'a lancé n'est plus là.
     * `null` quand rien n'est en cours.
     */
    private var submission: Job? = null

    /** Ce que « Réessayer » doit rejouer. Voir [SubmittedAction]. */
    private var lastSubmittedAction = SubmittedAction.CREDENTIALS

    /**
     * L'état, dérivé des trois sources ci-dessus. L'allumage est calculé **ici**, une fois, par les
     * fonctions pures du domaine : ni l'écran ni le dessin n'ont à le refaire.
     *
     * `Eagerly` et non `WhileSubscribed` : il n'y a aucun travail amont à suspendre quand personne
     * ne regarde — seulement trois flux de mémoire et deux additions. Avec une fenêtre de grâce, la
     * valeur pourrait retomber sur l'état initial pendant une rotation ; ici elle reste à jour.
     */
    val uiState: StateFlow<AuthUiState> =
        combine(email, password, progress) { currentEmail, currentPassword, currentProgress ->
            AuthUiState(
                destination = currentProgress.destination,
                email = currentEmail,
                password = currentPassword,
                isSubmitting = currentProgress.isSubmitting,
                isSucceeded = currentProgress.isSucceeded,
                failure = currentProgress.failure,
                litJoints = litJoints(currentEmail, currentPassword, currentProgress.isSucceeded),
                litVertebrae = litVertebrae(currentPassword),
                passwordLength = characterCount(currentPassword),
                missingVertebrae = missingVertebrae(currentPassword),
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthUiState())

    fun onEmailChanged(value: String) {
        savedStateHandle[EMAIL_KEY] = value
        onInputChanged()
    }

    fun onPasswordChanged(value: String) {
        password.value = value
        onInputChanged()
    }

    /**
     * Toute frappe efface l'erreur affichée — comme la maquette, qui repasse en veille à la saisie :
     * un message qui survit à la correction qu'il a provoquée accuse à tort.
     *
     * Le dépassement de 128 caractères est la seule erreur **sans appel** : elle se voit pendant la
     * frappe, donc elle est reposée ici aussitôt après l'effacement.
     */
    private fun onInputChanged() {
        val problem = validateCredentials(email.value, password.value)
        val isTooLong = problem == CredentialsProblem.PasswordTooLong
        progress.update {
            it.copy(failure = if (isTooLong) AuthFailure.PasswordTooLong else null)
        }
    }

    /**
     * Un envoi, et un seul.
     *
     * **La garde lit `progress` et non `uiState`**, et ce n'est pas un détail : `uiState` est
     * produit par `combine`, donc sa valeur n'est republiée qu'au tour de boucle suivant. Deux
     * tapes dans la même trame la liraient toutes les deux à « pas d'envoi en cours », et deux
     * appels partiraient. `progress` est un `MutableStateFlow` écrit ici même : sa valeur est
     * visible immédiatement. C'est pour la même raison que le drapeau est posé **avant** `launch`
     * et non dans le corps de la coroutine, qui ne s'exécute pas tout de suite.
     *
     * Le bouton désactivé est la deuxième barrière, pas la première.
     */
    fun onSubmit() {
        if (progress.value.isSubmitting) return
        val currentEmail = email.value
        val currentPassword = password.value
        if (validateCredentials(currentEmail, currentPassword) != null) return

        val destination = progress.value.destination
        lastSubmittedAction = SubmittedAction.CREDENTIALS
        progress.update { it.copy(isSubmitting = true, failure = null) }
        submission =
            viewModelScope.launch {
                val outcome =
                    if (destination == AuthDestination.REGISTER) {
                        repository.register(currentEmail, currentPassword)
                    } else {
                        repository.login(currentEmail, currentPassword)
                    }
                applyOutcome(outcome)
            }
    }

    /** Même garde que [onSubmit] : le bouton Google passe par le dépôt comme le reste. */
    fun onGoogleSignIn() {
        if (progress.value.isSubmitting) return
        lastSubmittedAction = SubmittedAction.GOOGLE
        progress.update { it.copy(isSubmitting = true, failure = null) }
        submission =
            viewModelScope.launch {
                applyOutcome(repository.signInWithGoogle())
            }
    }

    /**
     * Après une panne seulement : réessayer un 401 ou un 409 redonnerait la même réponse.
     *
     * Rejoue **l'action qui a échoué**, pas l'envoi du formulaire par défaut.
     */
    fun onRetry() {
        when (lastSubmittedAction) {
            SubmittedAction.CREDENTIALS -> onSubmit()
            SubmittedAction.GOOGLE -> onGoogleSignIn()
        }
    }

    /**
     * Aller à l'inscription **annule l'appel en vol**, exactement comme [onBackToLogin].
     *
     * La symétrie n'est pas une élégance : le lien « Créer un compte » reste cliquable pendant un
     * envoi, et sans cette garde l'écran d'inscription héritait d'un `isSubmitting` qui n'était pas
     * le sien — bouton grisé sur « Création du compte… », puis, 800 ms plus tard, un
     * « E-mail ou mot de passe incorrect. » venu de la connexion s'affichant sur le formulaire
     * d'inscription. Avec un mot de passe juste, c'était pire : l'écran de réussite, donc
     * l'utilisateur connecté, alors qu'il demandait à créer un compte.
     */
    fun onGoToRegister() {
        submission?.cancel()
        submission = null
        progress.update {
            it.copy(destination = AuthDestination.REGISTER, isSubmitting = false, failure = null)
        }
    }

    /**
     * Retour depuis l'inscription, et le cas qui demande du soin : **si un appel est en vol, il est
     * annulé**. Sans ça, un 409 d'inscription viendrait s'afficher sur l'écran de connexion, où il
     * ne veut rien dire.
     *
     * Ce que l'annulation ne fait pas : arrêter le travail côté serveur. Sans effet avec le faux
     * dépôt, qui ne fait qu'attendre. Avec le vrai, à partir de SCRUM-53, une inscription annulée
     * pourra avoir créé le compte quand même. C'est écrit dans les limites connues de
     * `docs/plan-s7.md`, à traiter là-bas.
     */
    fun onBackToLogin() {
        submission?.cancel()
        submission = null
        progress.update {
            it.copy(destination = AuthDestination.LOGIN, isSubmitting = false, failure = null)
        }
    }

    /** Le seul chemin vers la séance live, depuis l'écran de réussite. */
    fun onOpenCamera() {
        progress.update { it.copy(destination = AuthDestination.LIVE_SESSION) }
    }

    /**
     * **Ce `ViewModel` ne journalise pas**, et c'est délibéré. Le ticket ne demande aucun journal ;
     * une ligne de `Log` ici obligerait toute la suite de tests du module à tourner sur des souches
     * d'`android.jar` rendant des valeurs par défaut, et un paramètre de journalisation qui
     * n'existerait que pour le test serait le crochet de test en production qu'on s'interdit
     * ailleurs. Les scénarios sur appareil s'observent à l'écran.
     */
    private fun applyOutcome(outcome: AuthOutcome) {
        when (outcome) {
            is AuthOutcome.Succeeded -> {
                tokens = outcome.tokens
                // Le mot de passe a servi, il n'a plus de raison d'exister. Le `ViewModel` survit à
                // l'ouverture de la séance live, donc le garder le laisserait en clair dans le tas
                // pendant toute la séance, à la portée d'un débogueur ou d'un vidage de mémoire.
                // Le critère 6 ne demande que le Bundle, le journal et les fichiers ; cette ligne
                // est la moins chère de l'hygiène qui reste.
                password.value = ""
                progress.update {
                    it.copy(isSubmitting = false, isSucceeded = true, failure = null)
                }
            }

            AuthOutcome.InvalidCredentials -> failWith(AuthFailure.InvalidCredentials)

            AuthOutcome.EmailAlreadyRegistered -> failWith(AuthFailure.EmailAlreadyRegistered)

            AuthOutcome.ServiceUnreachable -> failWith(AuthFailure.ServiceUnreachable)
        }
    }

    private fun failWith(failure: AuthFailure) {
        progress.update { it.copy(isSubmitting = false, failure = failure) }
    }
}
