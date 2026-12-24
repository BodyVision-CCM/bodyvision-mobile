package fr.upjv.bodyvision.auth.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import fr.upjv.bodyvision.core.ui.theme.AuthGrid
import fr.upjv.bodyvision.core.ui.theme.AuthNight

/** Maquette : `background-size: 22px 22px`, un point d'un pixel à chaque croisement. */
private val GRID_STEP = 22.dp
private val DOT_DIAMETER = 2.dp

/**
 * Le fond des écrans d'authentification : la nuit #06101B et sa trame de points.
 *
 * `drawWithCache` et non `drawBehind` : la liste des points ne dépend que de la taille, donc elle
 * est construite une fois par mesure et non à chaque dessin. Sans ça, chaque trame du balayage
 * reconstruirait plusieurs centaines d'`Offset` pour un fond qui ne bouge jamais.
 *
 * `drawPoints` et non une boucle de `drawCircle` : un seul appel de dessin au lieu de sept cents.
 */
fun Modifier.dottedBackdrop(): Modifier =
    this.drawWithCache {
        val step = GRID_STEP.toPx()
        // `area` et non `size` : dans `buildList`, le receveur est la liste en construction, donc
        // `size` y désigne son nombre d'éléments. Le piège compile silencieusement si les deux
        // types se rencontrent.
        val area = size
        val dots =
            buildList {
                var y = 0f
                while (y < area.height + step) {
                    var x = 0f
                    while (x < area.width + step) {
                        add(Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }

        onDrawBehind {
            drawRect(AuthNight)
            drawPoints(
                points = dots,
                pointMode = PointMode.Points,
                color = AuthGrid,
                strokeWidth = DOT_DIAMETER.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
