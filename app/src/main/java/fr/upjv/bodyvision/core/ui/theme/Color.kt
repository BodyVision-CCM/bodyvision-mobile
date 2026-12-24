package fr.upjv.bodyvision.core.ui.theme

import androidx.compose.ui.graphics.Color

internal val BodyVisionBackground = Color(0xFF101010)
internal val BodyVisionOnBackground = Color(0xFFF2F2F2)

/** Vert repris du squelette du spike : c'est la teinte qui reste lisible sur une image de caméra. */
internal val BodyVisionAccent = Color(0xFF00E676)

// --- Palette de la maquette v2 (SCRUM-47) ---------------------------------------------------
//
// Ces jetons habillent **les écrans d'authentification seulement**, et ils sont lus directement
// par leurs composables, sans passer par `MaterialTheme.colorScheme`.
//
// C'est délibéré, et c'est ce qui garantit que la séance live ne change pas d'apparence : la
// couleur du squelette *est* `colorScheme.primary` (`pose/ui/SkeletonOverlay.kt`), et l'écran de
// session lit `surface`, `onSurface` et `error`. Reposer `primary` sur le vert du logo repeindrait
// le squelette — or #00E676 a été choisi parce qu'il reste lisible sur une image de caméra, ce qui
// n'est pas le cas de #95DB3B. `BodyVisionColorScheme` n'est donc pas touché.

/** Le fond des deux écrans, et celui de la fenêtre avant le premier dessin (`values/themes.xml`). */
internal val AuthNight = Color(0xFF06101B)

/** La trame de points du fond : un point d'un pixel tous les 22 dp. */
internal val AuthGrid = Color(0x214E97D8)

/** Les deux teintes du logo. Le bleu porte aussi les os allumés du coureur. */
internal val AuthBlue = Color(0xFF3D8FDB)
internal val AuthGreen = Color(0xFF95DB3B)

internal val AuthOnNight = Color(0xFFEAF2F8)
internal val AuthMuted = Color(0xFF9FB6CC)
internal val AuthDim = Color(0xFF8EA6BF)
internal val AuthLabel = Color(0xFFC3D4E4)

internal val AuthFieldBackground = Color(0xFF0B1828)
internal val AuthFieldBorder = Color(0xFF1C3653)
internal val AuthFieldBorderValid = Color(0xFF2F6E3A)
internal val AuthPlaceholder = Color(0xFF58718C)

/** Les os éteints, et le contour d'une articulation éteinte. */
internal val AuthBoneDim = Color(0xFF183452)
internal val AuthJointDim = Color(0xFF2B4C70)

/**
 * L'ambre des écarts. **Jamais de rouge** : c'est la couleur des écarts de posture, et elle n'est
 * jamais seule — une icône et une phrase l'accompagnent toujours.
 */
internal val AuthAmber = Color(0xFFF6C66A)
internal val AuthAmberBackground = Color(0xFF2A2010)
internal val AuthAmberBorder = Color(0xFF5C4517)

/**
 * Le panneau du bandeau compact, quand le clavier est ouvert : un voile translucide sur le fond,
 * pour que le dessin se détache sans masquer la trame de points.
 */
internal val AuthPanelBackground = Color(0xB80B1828)
internal val AuthPanelBorder = Color(0xFF16304C)

/** Le bouton d'envoi actif, et le texte posé dessus. */
internal val AuthButtonIdle = Color(0xFF1A3450)
internal val AuthOnGreen = Color(0xFF0A1A05)

/** Charte du bouton Google : fond, texte et bordure imposés. */
internal val GoogleButtonBackground = Color(0xFF131314)
internal val GoogleButtonContent = Color(0xFFE3E3E3)
internal val GoogleButtonBorder = Color(0xFF8E918F)
