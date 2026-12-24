package fr.upjv.bodyvision

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.upjv.bodyvision.auth.data.FakeAuthRepository
import fr.upjv.bodyvision.auth.ui.AuthDestination
import fr.upjv.bodyvision.auth.ui.AuthSuccessContent
import fr.upjv.bodyvision.auth.ui.AuthViewModel
import fr.upjv.bodyvision.auth.ui.LoginScreen
import fr.upjv.bodyvision.auth.ui.RegisterScreen
import fr.upjv.bodyvision.auth.ui.rememberAreAnimationsEnabled
import fr.upjv.bodyvision.session.ui.LiveSessionScreen

/**
 * **Le seul point de câblage du projet** : la seule fois où `FakeAuthRepository` est choisi dans
 * le code de production. Son propre test le nomme aussi, et c'est normal ; aucun écran ne le fait.
 *
 * C'est tout l'intérêt de l'interface de domaine : le jour où SCRUM-53 apportera un vrai dépôt,
 * c'est cette ligne qui change, et elle seule. Aucun écran, aucun `ViewModel`, aucun test n'a à
 * être rouvert — les écrans ne connaissent que `AuthRepository`, et le test du `ViewModel` écrit
 * son propre faux.
 *
 * Une fabrique est nécessaire ici, là où `LiveSessionViewModel` s'en passe : la fabrique par défaut
 * de `viewModel()` sait fournir un `SavedStateHandle`, mais pas un dépôt.
 */
private val authViewModelFactory =
    viewModelFactory {
        initializer { AuthViewModel(FakeAuthRepository(), createSavedStateHandle()) }
    }

/**
 * L'aiguillage de l'application : trois destinations dans un état, sans bibliothèque de navigation.
 *
 * Le `ViewModel` est créé **ici**, donc au-dessus des deux écrans d'authentification : il est le
 * même pour la connexion et l'inscription, ce qui fait qu'une adresse déjà saisie suit l'utilisateur
 * d'un écran à l'autre, et qu'un appel en vol n'est pas détruit par un changement d'écran.
 *
 * La séance live, elle, garde son propre `ViewModel` et sa fabrique par défaut : rien de ce ticket
 * ne la touche.
 */
@Composable
fun BodyVisionApp() {
    val viewModel: AuthViewModel = viewModel(factory = authViewModelFactory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val areAnimationsEnabled = rememberAreAnimationsEnabled()

    // Aucun `BackHandler` sur la séance live : le système reprend la main, donc Retour quitte
    // l'application avec son animation prédictive, et ne ramène pas à la connexion.
    if (uiState.destination == AuthDestination.LIVE_SESSION) {
        LiveSessionScreen()
        return
    }

    // La réussite est un état des deux écrans, pas une destination : elle est donc traitée une
    // fois, avant l'aiguillage, plutôt que recopiée dans chaque branche.
    if (uiState.isSucceeded) {
        AuthSuccessContent(
            areAnimationsEnabled = areAnimationsEnabled,
            onOpenCamera = viewModel::onOpenCamera,
        )
        return
    }

    when (uiState.destination) {
        AuthDestination.LOGIN ->
            LoginScreen(viewModel = viewModel, areAnimationsEnabled = areAnimationsEnabled)

        AuthDestination.REGISTER ->
            RegisterScreen(viewModel = viewModel, areAnimationsEnabled = areAnimationsEnabled)

        // Traité plus haut par un retour anticipé ; `when` exige la branche.
        AuthDestination.LIVE_SESSION -> Unit
    }
}
