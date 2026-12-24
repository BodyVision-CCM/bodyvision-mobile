package fr.upjv.bodyvision.auth.ui

import fr.upjv.bodyvision.auth.domain.LitJoints
import fr.upjv.bodyvision.auth.domain.validateCredentials

/**
 * Tout ce que les écrans d'authentification affichent, et rien d'autre.
 *
 * [litJoints] et [litVertebrae] sont **dérivés** de la saisie par les fonctions pures du domaine, et
 * recopiés ici pour une raison précise : les deux `Canvas` ne reçoivent alors que des entiers. Ni
 * l'e-mail ni le mot de passe ne descendent jusqu'au dessin, et un composable qui ne dépend que
 * d'entiers est sauté tant qu'ils ne changent pas.
 */
data class AuthUiState(
    val destination: AuthDestination = AuthDestination.LOGIN,
    val email: String = "",
    /**
     * Le mot de passe en clair, parce qu'il faut bien le rendre dans son champ. Il vit ici, dans un
     * état détenu par le `ViewModel`, **et nulle part ailleurs** : ni `SavedStateHandle`, ni
     * `rememberSaveable`, ni journal, ni fichier. Voir [toString], qui n'est pas une coquetterie.
     */
    val password: String = "",
    /** Vrai du moment où l'envoi est accepté jusqu'au résultat. Verrouille le bouton et la garde. */
    val isSubmitting: Boolean = false,
    /** Vrai après une réussite : l'écran courant montre le squelette complet au lieu du formulaire. */
    val isSucceeded: Boolean = false,
    val failure: AuthFailure? = null,
    val litJoints: LitJoints = LitJoints(0, 0),
    /**
     * Le nombre de vertèbres **allumées**, donc plafonné à dix : c'est ce que le dessin consomme,
     * et il n'a que dix vertèbres à allumer.
     *
     * À ne pas confondre avec [passwordLength], et c'est exactement la confusion qui a produit
     * l'écart E6 de la séance du 24/12 : le compteur du bandeau compact affichait cette
     * valeur-ci, donc « 10 / 10 » pour un mot de passe de quatorze caractères, et il ne pouvait
     * pas signaler le dépassement de 128.
     */
    val litVertebrae: Int = 0,
    /**
     * Le nombre **réel** de caractères du mot de passe, en points de code. C'est lui que les deux
     * compteurs affichent, au repos comme en compact.
     */
    val passwordLength: Int = 0,
    /**
     * Combien de caractères manquent au mot de passe, pour la phrase du bandeau compact.
     *
     * Dérivé **ici** et non dans le composable, pour la même raison que les deux comptes
     * ci-dessus : aucune dérivation de la saisie ne doit se refaire à chaque recomposition, et le
     * mot de passe ne doit pas redescendre dans l'arbre pour y être recompté.
     */
    val missingVertebrae: Int = 0,
) {
    /**
     * Le bouton d'envoi est actif quand la saisie est valide et qu'aucun appel n'est en vol.
     *
     * C'est la barrière d'**affichage** du « un seul appel par envoi ». L'autre, celle qui compte,
     * est dans le `ViewModel` : une règle qui ne tient que par un bouton grisé ne tient pas.
     */
    val isSubmitEnabled: Boolean
        get() = !isSubmitting && validateCredentials(email, password) == null

    /**
     * Masque le mot de passe.
     *
     * `data class` fabrique un `toString()` qui recopie tous les champs. Il suffirait alors d'un
     * `Log.d(TAG, "$uiState")` — le réflexe de n'importe qui en train de déboguer — pour écrire le
     * mot de passe dans logcat, d'où il part dans les rapports de bogue. La longueur suffit à
     * déboguer ; le contenu ne sert à rien.
     */
    override fun toString(): String =
        "AuthUiState(destination=$destination, email=$email, password=<${password.length} car.>, " +
            "isSubmitting=$isSubmitting, isSucceeded=$isSucceeded, failure=$failure, " +
            "litJoints=$litJoints, litVertebrae=$litVertebrae)"
}
