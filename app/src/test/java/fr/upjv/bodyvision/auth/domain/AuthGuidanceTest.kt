package fr.upjv.bodyvision.auth.domain

import org.junit.Assert.assertEquals
import org.junit.Test

private const val EMOJI = "🏋"

class AuthGuidanceTest {
    @Test
    fun `invite a completer l adresse tant que le haut du corps n est pas lu`() {
        assertEquals(LoginGuidance.CompleteEmail, loginGuidance(LitJoints(0, 0)))
        assertEquals(LoginGuidance.CompleteEmail, loginGuidance(LitJoints(6, 0)))
    }

    /** Le cas dessiné par la maquette : 10 sur 13, soit 7 en haut et 3 en bas. */
    @Test
    fun `annonce le haut du corps lu des que l adresse est valide`() {
        assertEquals(LoginGuidance.UpperBodyRead, loginGuidance(LitJoints(7, 0)))
        assertEquals(LoginGuidance.UpperBodyRead, loginGuidance(LitJoints(7, 3)))
        assertEquals(LoginGuidance.UpperBodyRead, loginGuidance(LitJoints(7, 5)))
    }

    @Test
    fun `annonce que tout est pret a treize sur treize`() {
        assertEquals(LoginGuidance.Ready, loginGuidance(LitJoints(UPPER_JOINT_COUNT, LOWER_JOINT_COUNT)))
    }

    /** Sept caractères sur dix : la maquette dit « Encore 3 caractères ». */
    @Test
    fun `compte les caracteres qui manquent a la colonne`() {
        assertEquals(PASSWORD_MIN_LENGTH, missingVertebrae(""))
        assertEquals(3, missingVertebrae("abcdefg"))
        assertEquals(1, missingVertebrae("abcdefghi"))
    }

    /**
     * Zéro dès que la colonne tient, et **jamais de nombre négatif** : la phrase est choisie sur
     * ce zéro, et un `-5` rendrait « Encore -5 caractères ».
     */
    @Test
    fun `ne descend jamais sous zero quand la colonne tient`() {
        assertEquals(0, missingVertebrae("a".repeat(10)))
        assertEquals(0, missingVertebrae("a".repeat(15)))
        assertEquals(0, missingVertebrae("a".repeat(200)))
    }

    /**
     * La borne du compteur change quand la question change : avant dix, il s'agit d'atteindre dix ;
     * au-delà de 128, il s'agit de redescendre. « 131 / 10 » ne dirait rien.
     */
    @Test
    fun `affiche dix comme borne tant qu on la vise, puis cent vingt huit`() {
        assertEquals(VERTEBRA_COUNT, passwordCounterBound(0))
        assertEquals(VERTEBRA_COUNT, passwordCounterBound(14))
        assertEquals(VERTEBRA_COUNT, passwordCounterBound(PASSWORD_MAX_LENGTH))
        assertEquals(PASSWORD_MAX_LENGTH, passwordCounterBound(PASSWORD_MAX_LENGTH + 1))
        assertEquals(PASSWORD_MAX_LENGTH, passwordCounterBound(131))
    }

    /** Le compte des manquants suit les points de code, comme tout le reste. */
    @Test
    fun `compte les manquants en points de code`() {
        assertEquals(4, missingVertebrae(EMOJI.repeat(6)))
    }
}
