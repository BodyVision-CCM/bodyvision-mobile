package fr.upjv.bodyvision.auth.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une adresse valide, pour isoler le mot de passe dans les cas qui ne portent que sur lui. */
private const val VALID_EMAIL = "vous@exemple.fr"

/** U+1F3CB, « haltérophile » : hors du plan multilingue de base, donc **deux** unités UTF-16. */
private const val EMOJI = "🏋"

class CredentialsValidationTest {
    @Test
    fun `refuse un mot de passe de neuf caracteres`() {
        assertEquals(
            CredentialsProblem.PasswordTooShort,
            validateCredentials(VALID_EMAIL, "a".repeat(9)),
        )
    }

    @Test
    fun `accepte un mot de passe de dix caracteres`() {
        assertNull(validateCredentials(VALID_EMAIL, "a".repeat(10)))
    }

    @Test
    fun `accepte un mot de passe de cent vingt huit caracteres`() {
        assertNull(validateCredentials(VALID_EMAIL, "a".repeat(128)))
    }

    @Test
    fun `refuse un mot de passe de cent vingt neuf caracteres`() {
        assertEquals(
            CredentialsProblem.PasswordTooLong,
            validateCredentials(VALID_EMAIL, "a".repeat(129)),
        )
    }

    /**
     * Le cas nommé par le ticket. Six émojis occupent douze unités UTF-16, donc `String.length`
     * vaut 12 et les accepterait ; ils ne font que six caractères, et le serveur les refuserait.
     */
    @Test
    fun `refuse six emojis malgre leurs douze unites UTF-16`() {
        val password = EMOJI.repeat(6)

        assertEquals(12, password.length)
        assertEquals(6, characterCount(password))
        assertEquals(
            CredentialsProblem.PasswordTooShort,
            validateCredentials(VALID_EMAIL, password),
        )
    }

    /** Le cas symétrique : dix émojis font bien dix caractères, et rien ne doit les replier. */
    @Test
    fun `accepte dix emojis`() {
        val password = EMOJI.repeat(10)

        assertEquals(20, password.length)
        assertEquals(10, characterCount(password))
        assertNull(validateCredentials(VALID_EMAIL, password))
    }

    /**
     * Cinq « e » suivis chacun d'un accent aigu combinant (U+0301) font dix points de code, et sont
     * acceptés. `len()` d'une `str` Python compte de la même façon, donc le serveur est d'accord.
     *
     * Ce test fige aussi le trou assumé : sans normalisation NFC, « éééée » précomposé ne ferait
     * que cinq caractères et serait refusé, pour un mot de passe identique à l'œil.
     */
    @Test
    fun `accepte dix points de code formes de lettres et d accents combinants`() {
        // Les deux littéraux sont écrits en échappements, et ce n'est pas du zèle : « é » décomposé
        // et « é » précomposé sont indiscernables à l'œil, et un éditeur qui normaliserait le
        // fichier en NFC rendrait ce test vert pour la mauvaise raison, sans un mot.
        val password = "é".repeat(5) // e + U+0301, donc 2 points de code chacun
        assertEquals(10, characterCount(password))
        assertNull(validateCredentials(VALID_EMAIL, password))

        val precomposed = "é".repeat(5) // U+00E9, donc 1 point de code chacun
        assertEquals(5, characterCount(precomposed))
    }

    @Test
    fun `refuse une adresse sans arobase`() {
        assertFalse(isEmailShapeValid("vous.exemple.fr"))
        assertEquals(
            CredentialsProblem.MalformedEmail,
            validateCredentials("vous.exemple.fr", "a".repeat(10)),
        )
    }

    @Test
    fun `accepte une adresse ordinaire`() {
        assertTrue(isEmailShapeValid(VALID_EMAIL))
    }

    @Test
    fun `refuse une saisie vide par l adresse d abord`() {
        assertEquals(CredentialsProblem.MalformedEmail, validateCredentials("", ""))
    }
}
