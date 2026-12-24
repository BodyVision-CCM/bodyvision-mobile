package fr.upjv.bodyvision.auth.ui

import androidx.lifecycle.SavedStateHandle
import fr.upjv.bodyvision.auth.domain.AuthOutcome
import fr.upjv.bodyvision.auth.domain.AuthRepository
import fr.upjv.bodyvision.auth.domain.TokenPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val VALID_EMAIL = "vous@exemple.fr"
private const val VALID_PASSWORD = "mot-de-passe-long"
private const val CALL_DURATION_MS = 800L

/**
 * Le faux est **écrit ici**, et pas emprunté à `auth/data` : un test qui réutiliserait
 * l'implémentation de production ne prouverait plus que l'écran ne dépend que de l'interface.
 * Il compte ses appels, ce que le vrai faux ne fait pas.
 */
private class CountingAuthRepository(
    private val outcome: AuthOutcome =
        AuthOutcome.Succeeded(TokenPair("acces", "rafraichissement", 900)),
) : AuthRepository {
    var loginCount = 0
        private set
    var registerCount = 0
        private set
    var googleCount = 0
        private set

    override suspend fun login(
        email: String,
        password: String,
    ): AuthOutcome {
        loginCount++
        delay(CALL_DURATION_MS)
        return outcome
    }

    override suspend fun register(
        email: String,
        password: String,
    ): AuthOutcome {
        registerCount++
        delay(CALL_DURATION_MS)
        return outcome
    }

    override suspend fun signInWithGoogle(): AuthOutcome {
        googleCount++
        delay(CALL_DURATION_MS)
        return outcome
    }
}

/**
 * `Dispatchers.setMain`, `advanceUntilIdle` et `advanceTimeBy` sont encore marqués expérimentaux
 * dans kotlinx-coroutines 1.9.0. L'opt-in est posé une fois, sur la classe, parce qu'il n'y a rien
 * à corriger : ce sont les API prévues pour ce qu'elles font, et aucune non expérimentale ne les
 * remplace.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun installMainDispatcher() {
        // `viewModelScope` tourne sur `Dispatchers.Main`, qui n'existe pas sur la JVM : sans cette
        // substitution, toute coroutine du ViewModel lèverait au premier `launch`.
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restoreMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun viewModelWith(repository: AuthRepository) = AuthViewModel(repository, SavedStateHandle())

    private fun AuthViewModel.fillValidCredentials() {
        onEmailChanged(VALID_EMAIL)
        onPasswordChanged(VALID_PASSWORD)
    }

    /**
     * Le critère 4, et le cas que seul le garde du `ViewModel` attrape : les deux tapes arrivent
     * avant que `uiState` ait eu le temps de republier `isSubmitting`.
     */
    @Test
    fun `deux tapes rapides ne produisent qu un seul appel`() =
        runTest {
            val repository = CountingAuthRepository()
            val viewModel = viewModelWith(repository)
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            viewModel.onSubmit()
            advanceUntilIdle()

            assertEquals(1, repository.loginCount)
        }

    @Test
    fun `desactive le bouton pendant l appel`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())
            viewModel.fillValidCredentials()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isSubmitEnabled)

            viewModel.onSubmit()
            advanceTimeBy(CALL_DURATION_MS / 2)

            assertTrue(viewModel.uiState.value.isSubmitting)
            assertFalse(viewModel.uiState.value.isSubmitEnabled)
        }

    @Test
    fun `n appelle pas le depot quand la saisie est invalide`() =
        runTest {
            val repository = CountingAuthRepository()
            val viewModel = viewModelWith(repository)
            viewModel.onEmailChanged(VALID_EMAIL)
            // Cinq caractères. « trop-court » en ferait dix, donc un mot de passe valide : le test
            // passait alors pour une raison qui n'était pas la sienne.
            viewModel.onPasswordChanged("court")

            viewModel.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repository.loginCount)
        }

    @Test
    fun `annonce des identifiants invalides apres un 401`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository(AuthOutcome.InvalidCredentials))
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceUntilIdle()

            assertEquals(AuthFailure.InvalidCredentials, viewModel.uiState.value.failure)
            assertFalse(viewModel.uiState.value.isSucceeded)
        }

    @Test
    fun `annonce une adresse deja inscrite apres un 409`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository(AuthOutcome.EmailAlreadyRegistered))
            viewModel.onGoToRegister()
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceUntilIdle()

            assertEquals(AuthFailure.EmailAlreadyRegistered, viewModel.uiState.value.failure)
        }

    @Test
    fun `propose de reessayer apres un service injoignable, et le reessai rappelle le depot`() =
        runTest {
            val repository = CountingAuthRepository(AuthOutcome.ServiceUnreachable)
            val viewModel = viewModelWith(repository)
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceUntilIdle()
            val failure = viewModel.uiState.value.failure
            assertEquals(AuthFailure.ServiceUnreachable, failure)
            assertTrue(requireNotNull(failure).isRetryable)

            viewModel.onRetry()
            advanceUntilIdle()

            assertEquals(2, repository.loginCount)
        }

    /** Le critère 1 : la réussite ne change pas de destination, c'est le bouton qui le fait. */
    @Test
    fun `la reussite reste sur l ecran courant et seul le bouton mene a la seance live`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isSucceeded)
            assertEquals(AuthDestination.LOGIN, viewModel.uiState.value.destination)

            viewModel.onOpenCamera()
            advanceUntilIdle()

            assertEquals(AuthDestination.LIVE_SESSION, viewModel.uiState.value.destination)
        }

    /**
     * L'écran change pendant l'appel : le résultat ne doit pas être livré à un écran qui n'est plus
     * là. Le temps est avancé jusqu'au milieu de l'appel pour que le dépôt ait bien été sollicité —
     * sans ça, le test ne prouverait que l'absence d'appel.
     */
    @Test
    fun `le retour depuis l inscription annule l appel en vol et n affiche aucun resultat tardif`() =
        runTest {
            val repository = CountingAuthRepository(AuthOutcome.EmailAlreadyRegistered)
            val viewModel = viewModelWith(repository)
            viewModel.onGoToRegister()
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceTimeBy(CALL_DURATION_MS / 2)
            assertEquals(1, repository.registerCount)

            viewModel.onBackToLogin()
            advanceUntilIdle()

            assertEquals(AuthDestination.LOGIN, viewModel.uiState.value.destination)
            assertFalse(viewModel.uiState.value.isSubmitting)
            assertNull(viewModel.uiState.value.failure)
            assertFalse(viewModel.uiState.value.isSucceeded)
        }

    /**
     * Le symétrique du test ci-dessus, et il manquait : le lien « Créer un compte » reste
     * cliquable pendant un envoi. Sans annulation, l'écran d'inscription héritait d'un
     * `isSubmitting` qui n'était pas le sien, puis affichait le message de la **connexion**.
     */
    @Test
    fun `aller a l inscription annule l appel en vol et n affiche aucun resultat tardif`() =
        runTest {
            val repository = CountingAuthRepository(AuthOutcome.InvalidCredentials)
            val viewModel = viewModelWith(repository)
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceTimeBy(CALL_DURATION_MS / 2)
            assertEquals(1, repository.loginCount)

            viewModel.onGoToRegister()
            advanceUntilIdle()

            assertEquals(AuthDestination.REGISTER, viewModel.uiState.value.destination)
            assertFalse(viewModel.uiState.value.isSubmitting)
            assertNull(viewModel.uiState.value.failure)
            assertFalse(viewModel.uiState.value.isSucceeded)
        }

    /**
     * La variante la plus dommageable : avec des identifiants justes, l'utilisateur qui demandait
     * le formulaire d'inscription se retrouvait **connecté**, sur l'écran de réussite, sans avoir
     * rien créé.
     */
    @Test
    fun `aller a l inscription pendant un appel qui reussira ne connecte personne`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())
            viewModel.fillValidCredentials()

            viewModel.onSubmit()
            advanceTimeBy(CALL_DURATION_MS / 2)
            viewModel.onGoToRegister()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSucceeded)
            assertEquals(AuthDestination.REGISTER, viewModel.uiState.value.destination)
        }

    @Test
    fun `le bouton Google passe par le depot`() =
        runTest {
            val repository = CountingAuthRepository()
            val viewModel = viewModelWith(repository)

            viewModel.onGoogleSignIn()
            viewModel.onGoogleSignIn()
            advanceUntilIdle()

            assertEquals(1, repository.googleCount)
            assertTrue(viewModel.uiState.value.isSucceeded)
        }

    /**
     * Le critère 6, et le test qui doit échouer le jour où quelqu'un écrit
     * `savedStateHandle["password"] = …`.
     *
     * Il ne cherche pas une clé nommée « password » — la renommer suffirait à le contourner — mais
     * **la valeur du mot de passe sous n'importe quelle clé**.
     */
    @Test
    fun `n ecrit jamais le mot de passe dans le SavedStateHandle`() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val viewModel = AuthViewModel(CountingAuthRepository(), savedStateHandle)

            viewModel.onEmailChanged(VALID_EMAIL)
            viewModel.onPasswordChanged(VALID_PASSWORD)
            viewModel.onSubmit()
            advanceUntilIdle()

            val stored = savedStateHandle.keys().map { savedStateHandle.get<Any?>(it) }
            assertFalse(stored.contains(VALID_PASSWORD))
            assertTrue(stored.contains(VALID_EMAIL))
        }

    /**
     * Le mot de passe est retenu tant qu'il sert — c'est ce qui le fait survivre à une rotation —
     * et **effacé dès qu'il a servi**. Le `ViewModel` survivant à l'ouverture de la séance live, le
     * garder le laisserait en clair pendant toute la séance.
     */
    @Test
    fun `retient le mot de passe pendant la saisie et l efface a la reussite`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())
            viewModel.fillValidCredentials()
            advanceUntilIdle()
            assertEquals(VALID_PASSWORD, viewModel.uiState.value.password)

            viewModel.onSubmit()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isSucceeded)
            assertEquals("", viewModel.uiState.value.password)
        }

    /**
     * « Réessayer » doit rejouer **l'action qui a échoué**. Sans mémoire de cette action, une panne
     * survenue sur le bouton Google renverrait vers `login()` — et, les champs étant vides ici,
     * l'envoi serait refusé en silence : aucun appel, aucun changement d'état, un bouton inerte.
     */
    @Test
    fun `le reessai apres une panne du bouton Google rappelle Google et non la connexion`() =
        runTest {
            val repository = CountingAuthRepository(AuthOutcome.ServiceUnreachable)
            val viewModel = viewModelWith(repository)

            viewModel.onGoogleSignIn()
            advanceUntilIdle()
            assertEquals(AuthFailure.ServiceUnreachable, viewModel.uiState.value.failure)

            viewModel.onRetry()
            advanceUntilIdle()

            assertEquals(2, repository.googleCount)
            assertEquals(0, repository.loginCount)
        }

    /**
     * L'écart E6 de la séance du 24/12. Le compteur du bandeau compact affichait `litVertebrae`,
     * plafonné à dix : « 10 / 10 » pour quatorze caractères. Ce test échoue sur un compteur
     * plafonné, puisqu'il exige les deux valeurs **côte à côte et différentes**.
     */
    @Test
    fun `distingue le compte reel de caracteres du compte plafonne de vertebres`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())

            viewModel.onPasswordChanged("a".repeat(14))
            advanceUntilIdle()

            assertEquals(14, viewModel.uiState.value.passwordLength)
            assertEquals(10, viewModel.uiState.value.litVertebrae)
        }

    /**
     * Et le cas que l'état compact ne savait pas signaler du tout : au-delà de 128, le compte
     * affiché doit porter le dépassement, pas rester figé sur « 10 ».
     *
     * L'adresse est renseignée, et ce n'est pas un détail de confort : `validateCredentials` rend
     * le **premier** problème rencontré, et l'e-mail est examiné d'abord. Avec une adresse vide,
     * le problème remonté serait `MalformedEmail` et le bandeau ambre n'apparaîtrait pas — seul le
     * compteur signalerait alors le dépassement, ce qui reste exact mais ne teste pas ce cas-ci.
     */
    @Test
    fun `porte le depassement de cent vingt huit dans le compte affiche`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository())

            viewModel.onEmailChanged(VALID_EMAIL)
            viewModel.onPasswordChanged("a".repeat(131))
            advanceUntilIdle()

            assertEquals(131, viewModel.uiState.value.passwordLength)
            assertEquals(10, viewModel.uiState.value.litVertebrae)
            assertEquals(AuthFailure.PasswordTooLong, viewModel.uiState.value.failure)
        }

    @Test
    fun `efface l erreur affichee des la frappe suivante`() =
        runTest {
            val viewModel = viewModelWith(CountingAuthRepository(AuthOutcome.InvalidCredentials))
            viewModel.fillValidCredentials()
            viewModel.onSubmit()
            advanceUntilIdle()
            assertEquals(AuthFailure.InvalidCredentials, viewModel.uiState.value.failure)

            viewModel.onPasswordChanged(VALID_PASSWORD + "x")
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.failure)
        }

    @Test
    fun `annonce le depassement de cent vingt huit caracteres sans appeler le depot`() =
        runTest {
            val repository = CountingAuthRepository()
            val viewModel = viewModelWith(repository)
            viewModel.onEmailChanged(VALID_EMAIL)
            viewModel.onPasswordChanged("a".repeat(129))
            advanceUntilIdle()

            assertEquals(AuthFailure.PasswordTooLong, viewModel.uiState.value.failure)

            viewModel.onSubmit()
            advanceUntilIdle()

            assertEquals(0, repository.loginCount)
        }
}
