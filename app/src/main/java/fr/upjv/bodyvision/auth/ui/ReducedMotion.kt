package fr.upjv.bodyvision.auth.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Vrai tant que l'utilisateur n'a pas supprimé les animations sur son téléphone.
 *
 * **Comment c'est détecté.** `Settings.Global.ANIMATOR_DURATION_SCALE`, le même réglage que lit
 * Compose lui-même : `WindowRecomposer.android.kt` l'interroge ligne 97 et observe son URI ligne
 * 106, pour alimenter le `MotionDurationScale` de la composition. Lire ailleurs reviendrait à
 * détecter autre chose que ce que le runtime applique.
 *
 * Ça vit dans la couche UI parce qu'il faut un `ContentResolver`, donc un `Context` — même motif
 * que les lectures déjà faites par `LiveSessionScreen` pour les objectifs et le dossier de
 * télémétrie. Le `ViewModel` n'en a pas et ne doit pas en avoir.
 *
 * L'observateur est là pour que basculer le réglage pendant que l'application tourne prenne effet
 * tout de suite : c'est exactement ce que fait le scénario d'accessibilité sur appareil.
 *
 * **Pourquoi ne pas simplement laisser le runtime faire.** Parce qu'il ne fait pas ce qu'on
 * attend. À l'échelle 0, `InfiniteTransition.run()` appelle `skipToEnd()` sur chaque animation puis
 * se suspend (`InfiniteTransition.kt:182-194`) : une animation infinie ne s'arrête pas au départ,
 * elle **saute à sa valeur de fin** et s'y fige. Le balayage resterait donc figé en bas du
 * coureur, bien visible, alors que le critère demande qu'il soit absent. D'où cette lecture
 * explicite, qui permet de ne pas dessiner la ligne du tout.
 */
@Composable
fun rememberAreAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    var scale by remember(context) { mutableFloatStateOf(context.animatorDurationScale()) }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scale = context.animatorDurationScale()
                }
            }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    return scale > 0f
}

/** 1 quand le réglage est absent : une animation de durée normale est le défaut d'Android. */
private fun Context.animatorDurationScale(): Float =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
