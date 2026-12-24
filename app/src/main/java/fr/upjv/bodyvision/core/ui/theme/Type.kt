package fr.upjv.bodyvision.core.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import fr.upjv.bodyvision.R

/**
 * Archivo, en **fichiers statiques** et non en police variable.
 *
 * Avec `minSdk 24`, les axes d'une police variable ne sont appliqués qu'à partir de l'API 26 : sous
 * 24 et 25, une variable retomberait sur son instance par défaut — graisse 400, largeur 100 — et
 * les titres comme les boutons perdraient leur caractère. Cinq statiques coûtent 943 332 octets
 * contre 658 596 pour la variable ; c'est le prix d'un rendu identique sur toute la plage.
 *
 * Source : `googlefonts/Archivo`, dossier `fonts/ttf`. Ce **n'est pas** `google/fonts`, qui ne
 * publie d'Archivo que la variable. Licence OFL dans `licences/OFL-Archivo.txt`.
 *
 * **Les graisses 800 et 900 sont semi-étendues**, les autres de largeur normale. Ce n'est pas une
 * incohérence : la maquette demande `font-stretch` 112 % et 118 % sur les titres, le logo et les
 * boutons, et seulement sur eux. Conséquence à connaître — Compose choisit le fichier dont la
 * graisse est la plus proche de celle demandée, donc **demander 700 ici rendrait du semi-étendu
 * 800**. Les styles ci-dessous ne demandent jamais 700 : les liens, à 700 dans la maquette,
 * descendent volontairement à 600.
 */
val ArchivoFontFamily =
    FontFamily(
        Font(R.font.archivo_regular, FontWeight.Normal),
        Font(R.font.archivo_medium, FontWeight.Medium),
        Font(R.font.archivo_semibold, FontWeight.SemiBold),
        Font(R.font.archivo_semiexpanded_extrabold, FontWeight.ExtraBold),
        Font(R.font.archivo_semiexpanded_black, FontWeight.Black),
    )

/**
 * Les styles des écrans d'authentification, repris des styles en ligne de la maquette : les tailles
 * y sont en points CSS, lues comme des dp, et les interlettrages en pixels, lus comme des sp.
 *
 * Ils vivent ici, dans le thème, mais **ne sont pas installés dans `MaterialTheme.typography`** :
 * l'écran de séance live lit `labelLarge`, `bodyMedium` et `bodyLarge`, et les repeindre en Archivo
 * changerait son apparence, ce que ce ticket s'interdit.
 */
object AuthTypography {
    /** Le titre de chaque écran. Maquette : 31 px, 850, interligne 1,04. */
    val Title =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.Black,
            fontSize = 31.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.9).sp,
        )

    /** « BodyVision », en deux teintes. 21 px sur la connexion, 19 px sur l'inscription. */
    val Logo =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 21.sp,
            letterSpacing = (-0.4).sp,
        )

    val Body =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 21.75.sp,
        )

    /** Libellés de champ et bascule « Afficher ». */
    val Label =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )

    /** Texte saisi et texte d'indication. */
    val Field =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
        )

    val Button =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
            letterSpacing = 0.2.sp,
        )

    /** Écart assumé : la maquette met les liens en 700, qui rendrait du semi-étendu. */
    val Link =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )

    /** Mentions discrètes : « ou avec votre e-mail », « 0 / 13 points ». */
    val Caption =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            // Chiffres de largeur fixe : sans ça le compteur sautille à chaque frappe.
            fontFeatureSettings = "tnum",
        )

    /** La phrase sous la colonne couchée du bandeau compact. */
    val Hint =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
        )

    /** Le grand compteur « 0 / 10 » de l'inscription. */
    val Counter =
        TextStyle(
            fontFamily = ArchivoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 30.sp,
            fontFeatureSettings = "tnum",
        )

    /**
     * Le seul libellé en Roboto Medium, imposé par la charte du bouton Google.
     *
     * `FontFamily.SansSerif` et non un fichier embarqué : Roboto Medium statique n'existe ni dans
     * `google/fonts` — qui n'a que la variable, 488 584 octets — ni en fichier isolé, seulement
     * dans une archive de release de 29 Mo. Embarquer 477 Kio pour un libellé ne se défend pas.
     * Le prix : sur un appareil dont la police système n'est pas Roboto — le Honor, en particulier —
     * le bouton prendra celle du système. Écart écrit dans les limites connues.
     */
    val GoogleButton =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
        )
}
