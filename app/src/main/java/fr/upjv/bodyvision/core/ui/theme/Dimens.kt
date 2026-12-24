package fr.upjv.bodyvision.core.ui.theme

import androidx.compose.ui.unit.dp

/**
 * La plus petite cible tactile acceptable.
 *
 * 48 dp est le minimum des règles d'accessibilité Android, et il **l'emporte sur la maquette** aux
 * deux endroits où celle-ci descend en dessous : la bascule « Afficher / Masquer », posée à 32 px,
 * et la flèche de retour de l'inscription, à 44 px. Les deux écarts sont écrits dans les limites
 * connues de `docs/plan-s7.md` — une maquette se corrige, un doigt non.
 */
val MINIMUM_TOUCH_TARGET = 48.dp

/** Marges communes aux deux écrans, reprises des `padding` de la maquette. */
val AUTH_SCREEN_PADDING_HORIZONTAL = 24.dp
val AUTH_SCREEN_PADDING_BOTTOM = 28.dp

/** Hauteurs de la maquette : les champs et le bouton Google, puis le bouton d'envoi. */
val AUTH_FIELD_HEIGHT = 52.dp
val AUTH_PRIMARY_BUTTON_HEIGHT = 56.dp

/**
 * Les mêmes hauteurs, **clavier ouvert**. Les maquettes de saisie les resserrent de deux et quatre
 * points : chaque dp regagné là est un dp de plus pour le bandeau qui montre le dessin.
 */
val AUTH_COMPACT_FIELD_HEIGHT = 50.dp
val AUTH_COMPACT_BUTTON_HEIGHT = 52.dp

/**
 * Hauteur du bandeau compact.
 *
 * **160 dp et non les 196 de la maquette**, et c'est un écart voulu, mesuré à la séance du 24/12.
 * Avec 196, le bouton d'envoi était coupé de 26 dp par le clavier de lettres sur le Honor 400 :
 * 781 dp de fenêtre, moins 39 de barre d'état et 295 de clavier, laissent **447 dp**, alors que le
 * bandeau plus le formulaire en demandaient 476.
 *
 * À 160 dp, le compte tombe à 440 dp et le bouton tient entièrement au-dessus du clavier de
 * lettres. Avec le panneau d'émojis, qui fait 386 dp, il reste sous la ligne de flottaison : c'est
 * une limite connue, et le champ en cours de saisie, lui, reste visible.
 */
val COMPACT_BAND_HEIGHT = 160.dp

/** Écart entre le bandeau compact et le formulaire, et marge haute de l'état compact. */
val COMPACT_BAND_SPACING = 14.dp
