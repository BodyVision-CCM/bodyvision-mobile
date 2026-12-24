package fr.upjv.bodyvision.auth.domain

import org.junit.Assert.assertEquals
import org.junit.Test

private const val VALID_EMAIL = "vous@exemple.fr"
private const val VALID_PASSWORD = "squat-parfait"
private const val EMOJI = "🏋"

class AuthSkeletonTest {
    @Test
    fun `n allume rien en haut sans adresse, et tout avec une adresse valide`() {
        assertEquals(0, litJoints("", "", isSucceeded = false).upper)
        assertEquals(UPPER_JOINT_COUNT, litJoints(VALID_EMAIL, "", isSucceeded = false).upper)
    }

    /**
     * La septième articulation est la récompense de la validité, pas d'un caractère de plus : une
     * adresse incomplète plafonne à six, si longue soit-elle.
     */
    @Test
    fun `plafonne le haut a six tant que l adresse est incomplete`() {
        assertEquals(1, litJoints("abc", "", isSucceeded = false).upper)
        assertEquals(2, litJoints("abcdef", "", isSucceeded = false).upper)
        assertEquals(6, litJoints("a".repeat(18), "", isSucceeded = false).upper)
        assertEquals(6, litJoints("a".repeat(60), "", isSucceeded = false).upper)
    }

    @Test
    fun `allume le bas au prorata des dix caracteres attendus`() {
        assertEquals(0, litJoints(VALID_EMAIL, "", isSucceeded = false).lower)
        assertEquals(3, litJoints(VALID_EMAIL, "abcde", isSucceeded = false).lower)
        assertEquals(5, litJoints(VALID_EMAIL, "a".repeat(9), isSucceeded = false).lower)
        assertEquals(LOWER_JOINT_COUNT, litJoints(VALID_EMAIL, "a".repeat(10), isSucceeded = false).lower)
    }

    @Test
    fun `allume les treize a la reussite quelle que soit la saisie`() {
        val lit = litJoints("", "", isSucceeded = true)

        assertEquals(UPPER_JOINT_COUNT, lit.upper)
        assertEquals(LOWER_JOINT_COUNT, lit.lower)
        assertEquals(JOINT_COUNT, lit.total)
    }

    /**
     * Les vertèbres se comptent en points de code comme tout le reste : six émojis remplissent six
     * vertèbres, pas douze, et la colonne ne déborde pas des dix.
     */
    @Test
    fun `compte les vertebres en points de code et plafonne a dix`() {
        assertEquals(0, litVertebrae(""))
        assertEquals(1, litVertebrae("a"))
        assertEquals(VERTEBRA_COUNT, litVertebrae("a".repeat(10)))
        assertEquals(VERTEBRA_COUNT, litVertebrae("a".repeat(15)))
        assertEquals(6, litVertebrae(EMOJI.repeat(6)))
    }

    @Test
    fun `allume tout quand les deux champs sont valides`() {
        val lit = litJoints(VALID_EMAIL, VALID_PASSWORD, isSucceeded = false)

        assertEquals(JOINT_COUNT, lit.total)
    }
}
