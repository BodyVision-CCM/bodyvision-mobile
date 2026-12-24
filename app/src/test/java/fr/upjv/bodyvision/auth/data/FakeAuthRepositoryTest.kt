package fr.upjv.bodyvision.auth.data

import fr.upjv.bodyvision.auth.domain.AuthOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NEW_EMAIL = "nouvelle@exemple.fr"
private const val LONG_ENOUGH_PASSWORD = "dix-caracteres"

class FakeAuthRepositoryTest {
    @Test
    fun `connecte le compte de demonstration`() =
        runTest {
            val outcome = FakeAuthRepository().login(DEMO_EMAIL, DEMO_PASSWORD)

            assertTrue(outcome is AuthOutcome.Succeeded)
            val tokens = (outcome as AuthOutcome.Succeeded).tokens
            assertTrue(tokens.accessToken.isNotEmpty())
            assertTrue(tokens.refreshToken.isNotEmpty())
        }

    /**
     * Le cœur de la règle anti-énumération : un mot de passe faux et une adresse inconnue doivent
     * rendre **la même valeur**, pas seulement deux échecs. Comparer les deux issues entre elles,
     * et pas chacune à une constante, est ce qui ferait échouer une distinction réintroduite.
     */
    @Test
    fun `ne distingue pas un mauvais mot de passe d une adresse inconnue`() =
        runTest {
            val repository = FakeAuthRepository()

            val wrongPassword = repository.login(DEMO_EMAIL, "mauvais-mot-de-passe")
            val unknownEmail = repository.login("inconnu@exemple.fr", DEMO_PASSWORD)

            assertEquals(AuthOutcome.InvalidCredentials, wrongPassword)
            assertEquals(wrongPassword, unknownEmail)
        }

    @Test
    fun `refuse d inscrire une adresse deja prise`() =
        runTest {
            val outcome = FakeAuthRepository().register(DEMO_EMAIL, LONG_ENOUGH_PASSWORD)

            assertEquals(AuthOutcome.EmailAlreadyRegistered, outcome)
        }

    /** Un compte créé doit être rangé : l'inscription qui ne mémorise rien passerait sans ce test. */
    @Test
    fun `range le compte cree et le reconnait ensuite`() =
        runTest {
            val repository = FakeAuthRepository()

            assertTrue(repository.register(NEW_EMAIL, LONG_ENOUGH_PASSWORD) is AuthOutcome.Succeeded)
            assertTrue(repository.login(NEW_EMAIL, LONG_ENOUGH_PASSWORD) is AuthOutcome.Succeeded)
            assertEquals(
                AuthOutcome.InvalidCredentials,
                repository.login(NEW_EMAIL, "un-autre-mot-de-passe"),
            )
        }

    @Test
    fun `simule un service injoignable a la connexion comme a l inscription`() =
        runTest {
            val repository = FakeAuthRepository()

            assertEquals(
                AuthOutcome.ServiceUnreachable,
                repository.login(UNREACHABLE_EMAIL, LONG_ENOUGH_PASSWORD),
            )
            assertEquals(
                AuthOutcome.ServiceUnreachable,
                repository.register(UNREACHABLE_EMAIL, LONG_ENOUGH_PASSWORD),
            )
        }

    @Test
    fun `reussit toujours la connexion Google`() =
        runTest {
            assertTrue(FakeAuthRepository().signInWithGoogle() is AuthOutcome.Succeeded)
        }

    @Test
    fun `ignore la casse de l adresse`() =
        runTest {
            val outcome = FakeAuthRepository().login("Demo@BodyVision.test", DEMO_PASSWORD)

            assertTrue(outcome is AuthOutcome.Succeeded)
        }
}
