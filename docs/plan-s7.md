# Sprint S7 — Gateway & envoi séances

Côté mobile, ce sprint porte **SCRUM-47** — les écrans de connexion et d'inscription branchés sur
des mocks —, **SCRUM-117** et **SCRUM-53**. SCRUM-113, terminé au S7 et fusionné dans `main` le
23/12/2026 par la PR #10, est documenté dans [`docs/plan-s6.md`](plan-s6.md).

Ce fichier grandit ticket par ticket. Il ne remplace aucun plan précédent.

---

## SCRUM-47 — Écrans de connexion / inscription branchés sur des mocks

Branche `feat/scrum-47-ecrans-connexion`, depuis `main` à `29182f2`.

SCRUM-47 était annoncé au S6 — [`docs/plan-s6.md`](plan-s6.md) le dit encore dans sa première
phrase — et a été reporté au S7. Le plan du S6 n'est pas réécrit : il reste ce qu'il était au moment
où il a été exécuté.

### Contexte

Jusqu'ici l'application s'ouvrait sur `LiveSessionScreen`. Le jalon 2 demande une identité, mais le
client HTTP n'arrive qu'avec **SCRUM-53**, au même sprint, et la vraie connexion Google avec
**SCRUM-118**, au S10. Ce ticket pose donc **toute la chaîne sauf le réseau** : les deux écrans, la
validation, les états d'erreur, la navigation — derrière une interface de domaine dont la seule
implémentation est un faux en mémoire.

La conséquence qui compte : quand SCRUM-53 arrivera, il y aura **une interface à implémenter et
aucun écran à rouvrir**. `FakeAuthRepository` n'est choisi qu'à un seul endroit du **code de
production**, `BodyVisionApp.kt`, dans la fabrique du `ViewModel` ; son propre test le nomme aussi,
et aucun écran ne le fait.

Rien du réseau n'est anticipé : pas de client HTTP, pas de base locale, pas de permission nouvelle,
aucune dépendance d'exécution ajoutée.

### Ce que la relecture a changé

La relecture du plan, avant la première ligne de code, a corrigé quatre choses. Les trois premières
sont des erreurs de fait, pas des préférences.

1. **La source des polices était fausse.** Le ticket renvoyait à `google/fonts`, `ofl/archivo`, pour
   des fichiers **statiques** d'Archivo. Ce dossier ne contient que la variable
   `Archivo[wdth,wght].ttf` (658 596 o) et son italique (741 368 o). Les statiques vivent en amont,
   dans `googlefonts/Archivo`, `fonts/ttf/`. Même chose pour Roboto : `ofl/roboto` n'a que
   `Roboto[wdth,wght].ttf` (488 584 o), et le Medium statique n'existe que dans l'archive de release
   `Roboto_v3.016.zip` de `googlefonts/roboto-3-classic`, 29 162 959 o.
2. **La maquette n'était pas à l'emplacement annoncé.** `~\Documents\BodyVision\maquette-scrum-47\`
   n'existe pas ; l'archive est sous `~\OneDrive\Documents\BodyVision\maquette-scrum-47.zip`. Elle a
   été lue entrée par entrée **sans être extraite** dans le dépôt, seule la capture ayant dû l'être,
   vers un dossier temporaire hors du dépôt.
3. **`main` local était en retard d'un commit** (`5a1adda`), la PR #10 n'ayant pas été tirée.
4. **Le `Bundle` d'`onSaveInstanceState` n'est pas écrit sur disque** dans le cas général : le
   système le garde **en mémoire**, hors du processus de l'application. Seul un `PersistableBundle`
   va sur disque. La conclusion ne change pas — le mot de passe n'y va pas — mais la raison est
   « hors de notre contrôle », pas « écrit sur disque ».

### Décisions qui viennent de toi

- **Cinq statiques d'Archivo plutôt que la variable**, pour 943 332 octets (921 Kio) contre 658 596.
  L'argument est juste : avec `minSdk 24`, `FontVariation.Settings` n'est appliqué qu'à partir de
  l'API 26, donc une variable retomberait sur `wght 400 / wdth 100` sur les API 24 et 25, et les
  titres perdraient leur graisse.
- **Le bouton Google en police système** (`FontFamily.SansSerif` + `FontWeight.Medium`), 0 octet,
  plutôt que 477 Kio de Roboto variable pour un seul libellé.
- **`kotlinx-coroutines-test` en 1.9.0, et seulement après preuve.** La preuve a été produite avant
  l'ajout de la ligne, et elle est reproduite plus bas.
- **Retour simple, sans aperçu prédictif**, sur l'inscription.
- **La réussite est un état de l'écran courant**, pas une quatrième destination.
- **Aucun journal dans `AuthViewModel`**, et donc aucun bloc `testOptions`. Voir « Pourquoi ce
  `ViewModel` ne journalise pas ».
- **Le bleu nuit accepté dans les deux états vides de la séance live**, plutôt que de modifier
  `session/`. Voir « Ce qui garantit que la séance live ne bouge pas ».
- **Les pieds de page collés en bas quand il reste de la place**, sans renoncer au défilement en
  paysage. Voir « Le pied de page collé en bas, et le défilement en paysage ».

### Décisions qui viennent de moi

- **Les écrans d'authentification ne passent pas par `MaterialTheme`**, ni pour les couleurs ni pour
  la typographie. C'est ce qui garantit mécaniquement que la séance live ne change pas d'apparence.
  Voir « Ce qui garantit que la séance live ne bouge pas ».
- **Pas de `TextFieldState`.** Le ticket l'autorisait dans le `ViewModel` ; un `String` suffit, et un
  `TextFieldState` est un objet du runtime Compose, dont la place est la composition. La surcharge
  `BasicTextField(value, onValueChange)` n'est pas dépréciée en foundation 1.11.4
  (`BasicTextField.kt`, lignes 758 et 915 ; seules les surcharges `DeprecationLevel.HIDDEN` des
  lignes 959 et 999 le sont).
- **La garde d'envoi lit `progress`, pas `uiState`.** `uiState` est produit par `combine`, donc sa
  valeur n'est republiée qu'au tour de boucle suivant : deux tapes dans la même trame la liraient
  toutes les deux à « rien en cours ». Le drapeau est posé sur le `MutableStateFlow` **avant**
  `launch`, pas dans le corps de la coroutine.
- **Le balayage n'est pas dessiné quand les animations sont coupées**, au lieu d'être laissé au
  runtime. Voir « Ce que fait une animation infinie à l'échelle 0 ».
- **Les deux `Canvas` ne reçoivent que des entiers**, calculés par des fonctions pures du domaine
  appelées dans le `ViewModel`.

### Où vit le mot de passe

Trois propriétaires, un par valeur, jamais deux copies à resynchroniser :

| Valeur | Propriétaire | Survit à la rotation | Survit à la mort du processus |
|---|---|---|---|
| E-mail | `SavedStateHandle` | oui | **oui** |
| Mot de passe | champ du `ViewModel` | oui | **non, et c'est voulu** |
| Jetons | champ privé du `ViewModel`, hors de l'état d'écran | oui | non |

**Pourquoi la rotation n'a pas besoin du `Bundle`.** Une rotation détruit l'activité, pas le
`ViewModel` : `ComponentActivity` retient son `ViewModelStore` à travers la recréation. L'état
survit parce que son propriétaire survit. Le `Bundle`, lui, ne sert qu'à la **mort du processus**,
et c'est exactement ce qu'on ne veut pas pour un mot de passe : `onSaveInstanceState` le remet au
système, qui le garde en mémoire **hors du processus de l'application**.

**Ce que devient la saisie après la mort du processus** : l'e-mail revient, le mot de passe est
perdu, l'écran est de nouveau la connexion. La persistance des jetons et le stockage sécurisé sont
hors périmètre, donc l'application redemande la connexion.

Deux garde-fous plutôt qu'un seul :

- `AuthUiState.toString()` est **réécrit** pour masquer le mot de passe. Sans ça, un
  `Log.d(TAG, "$uiState")` — le réflexe de n'importe qui en train de déboguer — l'écrirait dans
  logcat, d'où il partirait dans les rapports de bogue ;
- un test cherche **la valeur du mot de passe sous n'importe quelle clé** du `SavedStateHandle`, et
  pas une clé nommée « password » : la renommer ne suffirait pas à le contourner.

### Compter en points de code

`codePointCount` et jamais `length`. Les deux côtés comptent alors la même chose : `len()` d'une
`str` Python compte des points de code, et c'est sur `len()` que s'appuie la contrainte
`min_length` de Pydantic côté serveur.

| Entrée | `length` | points de code | Verdict |
|---|---|---|---|
| 9 ASCII | 9 | 9 | refusé |
| 10 ASCII | 10 | 10 | accepté |
| 128 ASCII | 128 | 128 | accepté |
| 129 ASCII | 129 | 129 | refusé |
| 6 émojis (U+1F3CB) | **12** | **6** | **refusé** |
| 10 émojis | 20 | 10 | accepté |
| `e` + U+0301, ×5 | 10 | 10 | accepté |
| `é` précomposé, ×5 | 5 | 5 | refusé |

**Le caractère composé, et ce que le serveur en ferait.** Les deux dernières lignes sont le trou
assumé : ni le client ni le serveur ne normalisent en NFC, donc « ééééé » compte 10 ou 5 selon le
clavier qui l'a tapé — et les deux côtés sont d'accord entre eux sur ce compte-là. Ce n'est pas
vérifié contre le serveur en exécution : c'est une lecture de la sémantique de Pydantic, pas une
mesure.

**La validation de l'e-mail reste simple, et le dit.** Une forme minimale, reprise de la maquette :
`^[^\s@]+@[^\s@]+\.[^\s@]{2,}$`. C'est le serveur qui fait foi — le contrat déclare `format: email`
et répond 422. Une expression plus riche ne gagnerait rien et refuserait des adresses légales.

### Un seul appel par envoi

Deux barrières, et l'ordre compte : la règle est dans le `ViewModel`, le bouton désactivé n'en est
que la trace visible.

L'écran qui change pendant l'appel :

- **rotation** : rien à faire. Le `ViewModel` survit, `viewModelScope` n'est pas annulé, le résultat
  arrive dans l'état. Ni relancé, ni perdu ;
- **Retour depuis l'inscription** : le `Job` en vol est **annulé**, `isSubmitting` repasse à faux et
  la destination redevient la connexion. Le résultat tardif n'existe pas, la coroutine étant morte
  avant d'écrire. Sans ça, un 409 d'inscription s'afficherait sur l'écran de connexion.

### Ce que fait une animation infinie à l'échelle 0

Le réglage est lu sur `Settings.Global.ANIMATOR_DURATION_SCALE`, avec un `ContentObserver` pour que
la bascule prenne effet sans relancer l'application. C'est le même réglage que lit Compose
lui-même : `WindowRecomposer.android.kt:97` pour la valeur, `:106` pour l'observateur
(`ui-android-1.11.4-sources.jar`).

Et le runtime ne fait **pas** ce qu'on attendrait. Dans `InfiniteTransition.run()`
(`animation-core-android-1.11.4-sources.jar`,
`commonMain/androidx/compose/animation/core/InfiniteTransition.kt:182-194`) :

```kotlin
if (durationScale == 0f) {
    // Finish right away
    _animations.forEach { it.skipToEnd() }
} else { … }
// Suspend until duration scale is non-zero
if (durationScale == 0f) {
    snapshotFlow { coroutineContext.durationScale }.first { it > 0f }
}
```

Une animation infinie **ne s'arrête pas au départ : elle saute à sa valeur de fin et s'y fige**. La
fin du balayage étant `translateY(300)`, s'en remettre au runtime laisserait **une ligne verte
immobile en bas du coureur**, bien visible, alors que le critère demande qu'il soit absent. D'où la
lecture explicite : à l'échelle 0, aucune `InfiniteTransition` n'entre en composition et la ligne
n'est pas dessinée.

Le rebond d'allumage (300 ms) et le cadre de visée (700 ms) sont des animations **finies** : ils
reçoivent directement leur valeur d'arrivée. L'indicateur d'attente du bouton, lui, est dessiné
**immobile** plutôt que retiré : c'est la seule marque visible qu'un appel est en cours, alors que
le balayage ne porte aucune information.

**Reste à vérifier sur l'appareil** : rien ne garantit que « Supprimer les animations » du Honor
passe par ce réglage global et pas par un réglage maison. Si le balayage bouge encore une fois le
réglage activé, c'est la détection qui est en cause, pas le dessin.

### Ce qui garantit que la séance live ne bouge pas

La couleur du squelette **est** `MaterialTheme.colorScheme.primary`
(`pose/ui/SkeletonOverlay.kt:65`), et `LiveSessionScreen.kt` lit `surface`, `onSurface`, `error`,
`typography.labelLarge`, `bodyMedium` et `bodyLarge`. Reposer `primary` sur le vert du logo
repeindrait le squelette — or #00E676 a été choisi parce qu'il reste lisible sur une image de
caméra, ce que #95DB3B n'est pas. Installer Archivo dans `MaterialTheme(typography = …)` changerait
les trois styles de texte de l'écran live.

Donc : les jetons v2 et les styles Archivo entrent bien dans `core/ui/theme/`, mais **aucun rôle
Material n'est rebranché**. `BodyVisionTheme` et son `darkColorScheme` sont inchangés. Les écrans
d'authentification lisent les jetons directement ; ils sont entièrement dessinés à la main et n'ont
pas besoin des rôles M3.

La garantie se relit en une commande : `git diff --stat main` ne montre **aucun fichier sous
`session/`, `pose/`, `camera/`, `metrics/` ou `telemetry/`**, et `Theme.kt` est intact. Le thème
reste **sombre uniquement**.

Seule exception : `values/themes.xml` passe de `#FF101010` à `#FF06101B`, sans quoi le démarrage à
froid afficherait un éclair #101010 avant la connexion.

**La relecture a pris cette exception en défaut : la séance live *est* concernée, dans deux de ses
états.** `BodyVisionTheme` n'est qu'un `MaterialTheme`, sans `Surface` : il ne peint rien. Or
`LiveSessionScreen.kt:171` et `:186` affichent chacun un `Box(Modifier.fillMaxSize())` vide —
pendant le dialogue système de permission, et pendant l'énumération des objectifs. Ces deux états
laissent voir le fond de fenêtre, qui passe donc du quasi-noir au bleu nuit.

**Décision, et elle vient de toi : le bleu nuit est accepté dans ces deux états.** Trois raisons.
L'écart entre #101010 et #06101B est à peine visible, et seulement sur deux états transitoires.
Il va dans le sens de la direction artistique, qui sera étendue à toute l'application. Et il évite
le clignotement noir au démarrage, qui est le cas courant maintenant que l'application s'ouvre sur
la connexion.

`themes.xml` reste donc à `#FF06101B`, et **`session/` n'est pas touché** : peindre ces deux `Box`
aurait coûté la garantie mécanique qui fait tout l'intérêt du critère 7. `MessagePane`
(`LiveSessionScreen.kt:514`) utilise un `Surface` : les écrans « permission refusée » et
« caméra indisponible » ne sont pas concernés.

### Pourquoi ce `ViewModel` ne journalise pas

Une première version écrivait une ligne par résultat d'appel, pour suivre les scénarios sur
appareil. Elle est retirée, et c'est ta décision.

La raison est en chaîne. L'`android.jar` des tests JVM n'a que des souches qui lèvent, donc un seul
`Log.d` dans le `ViewModel` faisait échouer dix tests sur douze. Les deux rattrapages possibles
coûtaient chacun plus cher que la ligne ne valait : `unitTests.isReturnDefaultValues = true` est un
interrupteur **à l'échelle du module**, qui aurait fait rendre `null`, `0` ou `false` à toute
méthode du framework appelée par erreur dans n'importe lequel des 99 tests préexistants — l'inverse
du « échouer tôt et bruyamment » du projet ; et injecter un `log: (String) -> Unit` aurait ajouté au
code de production un paramètre dont la seule raison d'être est le test, c'est-à-dire exactement le
crochet de test qu'on a retiré par ailleurs (`retainedPasswordLength`).

Le ticket ne demandait aucun journal. Les scénarios sur appareil s'observent donc **à l'écran**,
ce qui est de toute façon ce que l'utilisateur voit. `app/build.gradle.kts` n'a pas de bloc
`testOptions`.

### Les polices

Source : **`googlefonts/Archivo`, `fonts/ttf/`**, forké d'`Omnibus-Type/Archivo` au commit
`b5d63988ce19` d'après `google/fonts:ofl/archivo/upstream_info.md`. Licence OFL recopiée dans
[`licences/OFL-Archivo.txt`](../licences/OFL-Archivo.txt), 4 388 octets.

| Fichier dans `res/font/` | Octets | Graisse | Usage |
|---|---|---|---|
| `archivo_regular.ttf` | 183 540 | 400 | paragraphes |
| `archivo_medium.ttf` | 184 324 | 500 | champs de saisie |
| `archivo_semibold.ttf` | 186 700 | 600 | libellés, bascule, liens |
| `archivo_semiexpanded_extrabold.ttf` | 192 212 | 800 | logo, boutons |
| `archivo_semiexpanded_black.ttf` | 196 556 | 900 | titres |
| **Total** | **943 332** | | |

Les graisses 800 et 900 sont **semi-étendues**, les autres de largeur normale. Conséquence à
connaître : Compose choisit le fichier dont la graisse est la plus proche, donc **demander 700
rendrait du semi-étendu 800**. Aucun style ne demande 700.

### Tests JVM — 134 au total (99 au départ, 35 ajoutés, 0 supprimé)

| Classe | Tests | Ce que la classe ferait échouer |
|---|---|---|
| `CredentialsValidationTest` | 10 | les bornes 10 et 128 décalées d'un ; `length` au lieu de `codePointCount` (six émojis) ; un comptage par grappes de graphèmes (dix émojis) ; une expression d'e-mail vide ou inversée |
| `AuthSkeletonTest` | 6 | la règle d'allumage inversée ; le plafond à six avant validité ; le rapport 6/10 du bas du corps ; l'écrasement par la réussite ; un plafond de vertèbres manquant |
| `FakeAuthRepositoryTest` | 7 | une distinction réintroduite entre e-mail inconnu et mauvais mot de passe ; un compte créé mais pas rangé ; l'adresse de panne inopérante à l'inscription |
| `AuthViewModelTest` | 12 | **deux tapes rapides qui produiraient deux appels** ; un message mal apparié à son cas ; un appel parti sur une saisie invalide ; un résultat tardif affiché après Retour ; **le mot de passe écrit dans le `SavedStateHandle`** |

Le faux de `AuthViewModelTest` est **écrit dans le test** et compte ses appels : réutiliser
`FakeAuthRepository` ne prouverait plus que les écrans ne dépendent que de l'interface.

### Vérification

Preuve de version, produite **avant** l'ajout de la dépendance :

```
> Task :app:dependencyInsight
org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0
   Selection reasons:
      - By constraint
      - By conflict resolution: between versions 1.9.0, 1.3.4 et 1.7.3
org.jetbrains.kotlinx:kotlinx-coroutines-core:1.3.4 -> 1.9.0
BUILD SUCCESSFUL in 11s
```

Porte complète :

```powershell
.\gradlew.bat clean build test lint --rerun-tasks --max-workers=1 `
  "-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" `
  "-Dkotlin.daemon.jvmargs=-Xmx1024m"
.\gradlew.bat ktlintCheck checkNoAppCompat --rerun-tasks --max-workers=1 `
  "-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" `
  "-Dkotlin.daemon.jvmargs=-Xmx1024m"
```

`--rerun-tasks` n'est pas une précaution de style : un `check` servi `UP-TO-DATE` laisse le rapport
précédent sur le disque, et on lit alors un compte périmé sans aucun signe que c'en est un. C'est
arrivé pendant ce ticket, sur la mesure de référence des 99 tests.

### Les avertissements de lint, comptés et non supposés

`CLAUDE.md` nomme **trois** catégories attendues — `GradleDependency`, `AndroidGradlePluginVersion`
et `OldTargetApi` — et le critère reste `0 errors`. `NewerVersionAvailable` n'y figure pas, alors
qu'elle est présente. L'écart a donc été **mesuré** plutôt que supposé : `lint --rerun-tasks` lancé
sur un arbre de travail à `main` (`29182f2`), puis les deux rapports `lint-results-debug.xml`
comparés issue par issue, sur le triplet (identifiant, fichier, ligne).

| | `main` | branche |
|---|---|---|
| `GradleDependency` | 9 | 9 |
| `AndroidGradlePluginVersion` | 2 | 2 |
| `NewerVersionAvailable` | 2 | 3 |
| `OldTargetApi` | 1 | 1 |
| **Total** | **14** | **15** |

**Un seul avertissement est nouveau**, et aucun n'a disparu :

- **`NewerVersionAvailable`, `gradle/libs.versions.toml:24`** — « A newer version of
  `org.jetbrains.kotlinx:kotlinx-coroutines-test` than 1.9.0 is available: 1.11.0 ».
  **Cause** : la ligne ajoutée par ce ticket. 1.9.0 n'est pas un retard mais un **alignement** sur
  ce que le classpath résout déjà pour `kotlinx-coroutines-core`, par la contrainte de
  `lifecycle` 2.10.0. Monter le test à 1.11.0 le ferait tourner sur un moteur de coroutines que
  l'application n'embarque pas. Laissé tel quel, aucune version n'est montée.

Les deux `NewerVersionAvailable` qui **préexistaient** sont `libs.versions.toml:6`
(`kotlin.plugin.compose` 2.2.10 → 2.5.0) et `:7` (`ktlint` 14.2.0 → 15.0.1) : ils viennent du palier
figé du 21/10/2026 et ne sont pas de ce ticket. **`CLAUDE.md` gagnerait à nommer cette quatrième
catégorie** avec les trois autres ; ce n'est pas fait ici, la dette documentaire de ce ticket étant
limitée à ce que tu as listé.

### Protocole sur appareil

Honor 400 (DNY-NX9), **Android 17 (API 37)**, `compileSdk 36` figé, **appareil physique
uniquement**. Les fiches de séance vivent hors du dépôt.

Préparation :

```powershell
Set-Alias adb "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
adb logcat -c
```

**Les écrans d'authentification n'écrivent rien dans le journal** : tout ce qui suit s'observe à
l'écran. Le journal ne sert qu'au scénario 1, pour la reprise de la caméra :

```powershell
adb logcat -s CameraSessionBinder
```

| # | Scénario | Ce qu'il prouve | Ce qui serait un échec |
|---|---|---|---|
| 1 | Premier lancement. Saisir l'e-mail, puis le mot de passe, en regardant le coureur. Puis `demo@bodyvision.test` / `squat-parfait`, réussite, « Ouvrir la caméra » | le critère 1 de bout en bout : l'application s'ouvre sur la connexion, le haut du coureur suit l'e-mail et le bas le mot de passe, et la séance live est **inchangée** — caméra, squelette, compteurs | un écran de session différent d'avant ; un squelette d'une autre couleur ; des compteurs dans une autre police |
| 2 | Mauvais mot de passe sur `demo@`, puis e-mail inconnu | la règle anti-énumération : **le même message ambre**, avec son icône, dans les deux cas | deux messages différents, ou une couleur sans icône |
| 3 | Inscription de `demo@bodyvision.test` | le 409 : « Un compte existe déjà avec cet e-mail. Connectez-vous plutôt. » | le message du 401, ou une réussite |
| 4 | Inscription, mot de passe de **six émojis** puis de **dix** | le comptage en points de code : six sont refusés et la colonne n'est pas pleine, dix sont acceptés | six émojis acceptés — c'est `length` qui compte, pas `codePointCount` |
| 5 | `panne@bodyvision.test`, puis « Réessayer » | le chemin de panne : « Le service ne répond pas », icône d'ondes barrées, bouton de réessai qui relance | un réessai sans effet, ou l'icône du triangle |
| 6 | **Double tape rapide** sur « Se connecter », avec un mauvais mot de passe pour que le résultat soit visible | le critère 4 sur l'appareil : **un seul** indicateur d'attente, qui part et revient **une seule fois**, et un seul bandeau ambre. Avec `panne@bodyvision.test`, le même essai est plus net : deux appels donneraient deux attentes de 800 ms bout à bout, soit une attente visiblement double | deux cycles d'attente enchaînés, ou un second bandeau qui remplace le premier |
| 7 | Rotation pendant la saisie, puis rotation **pendant le chargement** | la saisie survit, et l'appel n'est ni perdu ni doublé : l'indicateur d'attente est **toujours là** après la rotation, et il se termine une fois, au bout du temps restant et non d'un nouveau cycle complet | une saisie vidée, un chargement reparti de zéro, ou un chargement qui ne se termine jamais |
| 8 | Retour depuis l'inscription, puis depuis la séance live, **au geste prédictif** | Retour revient à la connexion ; depuis la séance live il **quitte** et ne ramène pas à la connexion. Attendu : pas d'aperçu animé sur l'inscription, animation système complète sur la séance live | un retour qui ramène à la connexion depuis la séance live |
| 9 | Le bouton Google sur les deux écrans | il passe par le dépôt comme le reste : **l'indicateur d'attente apparaît pendant 800 ms** — la même attente que l'envoi du formulaire — puis la réussite. C'est cette attente qui prouve le passage par le dépôt | une réussite immédiate, sans attente : le bouton court-circuiterait le dépôt |
| 10 | **« Supprimer les animations » activé** dans les options pour développeurs, puis les deux écrans. Remettre le réglage après | rien ne bouge, **et le balayage est absent** — pas figé en bas | une ligne verte immobile en travers du coureur : `skipToEnd()` aurait pris la main |
| 11 | TalkBack activé, saisie des deux champs puis un mauvais mot de passe | la description du coureur se met à jour au fil de la saisie, et l'erreur est annoncée seule | une description figée, ou une erreur silencieuse |
| 12 | Comparaison avec `capture-connexion-inscription.png`, une capture par écran | la fidélité à la maquette | voir les écarts déjà connus ci-dessous, qui ne comptent pas comme des échecs |
| 13 | **Les trois écrans en paysage**, et en particulier : se connecter téléphone déjà en paysage, puis tourner en paysage **depuis l'écran de réussite** | que « Ouvrir la caméra » reste atteignable, en défilant au besoin. Ce scénario existe parce que la relecture a trouvé le défaut qu'il attrape : l'écran de réussite ne défilait pas, et en paysage le bouton passait sous le bord sans aucun indice | un bouton inatteignable, donc un utilisateur coincé sur la réussite sans chemin vers la séance live |

### Le pied de page : une tentative, puis un retour en arrière

> **Cette section décrit une approche abandonnée.** Elle est conservée parce qu'elle explique
> pourquoi `AuthScreenScaffold` a existé entre le 23 et le 24/12. Ce qui s'applique aujourd'hui est
> plus bas, dans « L'arbitrage n° 4 est retiré ».

La maquette colle le pied de page en bas par `margin-top: auto`. Dans une colonne défilante, la
hauteur n'est pas bornée, donc `Modifier.weight` y est illégal : la première version avait donc
remplacé ce collage par un écart fixe.

L'arbitrage du 23/12 a demandé de le rétablir. Un **`Arrangement` n'ayant pas la contrainte d'un
poids** — il répartit l'espace restant *après* la mesure des enfants —, `AuthScreenScaffold` lisait
la hauteur du viewport dans un `BoxWithConstraints` **avant** le défilement, la donnait en hauteur
minimale à une colonne intérieure, et arrangeait ses deux enfants en `SpaceBetween`.

**La séance du 24/12 a montré que ça ne tenait pas**, pour deux raisons sans rapport l'une avec
l'autre : ce montage amplifiait le défaut D1, et il ne se déclenchait de toute façon jamais sur
l'appareil cible, dont l'écran est plus court que le contenu. Il a été supprimé.

Ce qui en reste : l'écran de réussite garde son plafond de 55 % de la hauteur disponible pour le
squelette — 430 dp figés dépassaient à eux seuls la hauteur utile en paysage, et le bouton
« Ouvrir la caméra » s'en trouvait inatteignable. **C'est ce que vérifie le scénario 13.**

### Limites connues

**1. L'annulation du Retour n'arrête que l'attente, pas le serveur.** `onBackToLogin()` annule le
`Job`, donc le résultat n'est jamais affiché. Sans effet avec le faux dépôt, qui ne fait
qu'attendre. **Avec le vrai, à partir de SCRUM-53, une inscription annulée par Retour pourra avoir
créé le compte quand même**, et la tentative suivante prendra un 409 incompréhensible pour
l'utilisateur. À traiter par SCRUM-53, avec le reste de la sémantique d'idempotence.

**2. Trois écarts à la maquette, tous assumés.**

- **La largeur des titres.** La maquette demande `font-stretch: 112 %` pour le logo et les boutons
  et `118 %` pour les titres. Une famille **statique** n'a qu'une largeur par fichier :
  `SemiExpanded` sert les deux, donc titres et boutons ont la même largeur là où la maquette les
  distingue de six points. Irréductible sans la police variable, que `minSdk 24` écarte.
- **Les liens sont en 600 et non en 700.** Demander 700 rendrait du semi-étendu 800, faute de
  `Archivo-Bold.ttf` dans la liste retenue.

**3. Deux corrections volontaires de la maquette, au nom de l'accessibilité.** La bascule
« Afficher / Masquer » passe de 32 à 48 dp, et la flèche de retour de 44 à 48 dp. C'est le minimum
d'une cible tactile : une maquette se corrige, un doigt non.

**4. Le bouton Google n'est en Roboto que là où Roboto est la police système.** Sur le Honor, il
prendra la police du système. Le corriger coûterait 477 Kio de Roboto variable, sans Medium sous
l'API 26.

**5. La licence OFL est dans le dépôt, pas dans l'application.** L'OFL demande que la licence
accompagne les fichiers de police ; un écran d'attributions dans l'application reste à faire.

**6. L'appareil cible est plus petit que la maquette.** Le Honor 400 fait 1264 x 2736 px à
560 dpi, soit **361 x 781 dp** ; les maquettes au repos sont dessinées en **390 x 844 dp**. Le
contenu de la connexion n'y tient donc pas : **au repos, le bouton d'envoi est sous la ligne de
flottaison**, et l'écran défile toujours. Mesuré à la séance du 24/12 — écart E1. Conséquence
annexe : le titre de l'inscription passe sur quatre lignes au lieu de trois.

**7. Le bandeau compact disparaît sous 350 dp de hauteur disponible.** En paysage, clavier ouvert,
il reste environ 150 dp au-dessus du clavier — moins que les 196 dp du bandeau. Le seuil est donc
`COMPACT_BAND_MINIMUM_HEIGHT = 350.dp`, et il vient d'une addition : 196 pour le bandeau, 14
d'écart, 74 pour un groupe « libellé + champ », 12 d'écart, 52 pour le bouton, soit 348.

En deçà, afficher le bandeau pousserait hors de l'écran soit le champ qu'on remplit, soit le
bouton — ce qui le retournerait contre lui-même, puisqu'il n'existe que pour être vu **pendant** la
frappe. Les deux cas réels sont loin de la limite : environ 431 dp en portrait, environ 150 en
paysage. Le seuil ne départage pas un cas limite, il sépare deux situations franches.

**8. Avec le panneau d'émojis, le bouton d'envoi passe sous la ligne de flottaison.** Mesuré le
24/12 : l'encart du clavier vaut **295 dp** pour les lettres mais **386 dp** pour le panneau
d'émojis, soit 91 dp de plus. Le bandeau compact a été ramené de 196 à 160 dp pour que le bouton
tienne au-dessus du clavier de **lettres** ; avec les émojis, il reste 91 dp de trop.

Ce qui rend la situation acceptable plutôt que bloquante : **le champ en cours de saisie reste
visible** — c'était l'exigence de R1 —, le bouton s'atteint d'un glissement puisque la colonne
défile, et **la touche de validation du clavier envoie le formulaire** sans qu'on ait à aller
chercher le bouton. À rouvrir si la démonstration passe par les émojis.

**9. Rien n'est persisté.** Après la mort du processus, l'application redemande la connexion, et le
mot de passe saisi est perdu. Hors périmètre, comme la déconnexion, le mot de passe oublié et le
profil.

### Hors périmètre, assumé

Client HTTP, envoi réel, `/auth/refresh` et expiration (SCRUM-53 et suivants) ; persistance des
jetons et stockage sécurisé ; déconnexion, mot de passe oublié, profil ; vraie connexion Google
(SCRUM-118, au S10) — ni Credential Manager, ni identifiant OAuth, ni dépendance Google.

### Résultats de la séance du 24/12/2026

**Les 13 scénarios passent.** Aucun critère d'acceptation n'est mis en défaut. La fiche détaillée,
avec les mesures et les huit captures, vit hors du dépôt, dans
`~/Documents/BodyVision/seance-scrum-47/`.

Ce que la séance prouve et que la JVM ne pouvait pas : le comptage en points de code **à l'écran**
— six émojis donnent 6, pas 12 — ; un seul cycle d'attente sur trois essais de double tape ; la
non-régression de la séance live ; le retour prédictif dans ses trois cas, dont celui que l'AC ne
couvrait pas et que tu as validé ; l'accessibilité, singulier compris ; et le paysage.

**Le Honor écrit bien `animator_duration_scale`** : « Supprimer les animations » le fait passer de
*non défini* à `0.0`, et les deux autres échelles de `1.0` à `0.0`. C'est la clé que lit le code,
et celle que Compose lui-même utilise — la crainte principale du plan est levée. À l'écran, aucune
ligne verte, ni mobile ni figée : le traitement explicite était bien nécessaire, puisque s'en
remettre au runtime aurait laissé le balayage figé en bas par `skipToEnd()`.

#### D1 — la mise en page ne suivait pas l'encart du clavier

Deux manifestations du même désordre, et c'est leur confrontation qui a donné la cause :

| | D1, connexion | D1 bis, inscription |
|---|---|---|
| Geste | défilement, clavier ouvert | bascule vers le panneau des émojis |
| Zone de contenu mesurée | **1920 px** | **2595 px** |
| Haut du clavier | ≈ 1800 px | ≈ 1390 px |
| Effet | les derniers enfants ne sont plus posés, fond nu sur 785 px | le fond déborde par-dessus le clavier |

**Cause racine confirmée : le manifeste ne déclarait pas `android:windowSoftInputMode`.** D1 bis le
prouve à lui seul — une fenêtre qui ne se redimensionne pas quand le clavier monte est une décision
du système, qu'aucun code Compose ne peut provoquer. Le KDoc de `WindowInsets.Companion.ime`
(`foundation-layout` 1.11.4, `WindowInsets.android.kt:156-158`) le demande explicitement :

> *Developers should set `android:windowSoftInputMode="adjustResize"` in their
> `AndroidManifest.xml` file and call `WindowCompat.setDecorFitsSystemWindows(window, false)` in
> their `Activity.onCreate`.*

La seconde moitié était déjà faite par `enableEdgeToEdge()`. **`adjustResize` est ajouté.** Le
squelette de disposition n'était pas innocent pour autant : à D1 la fenêtre *était* encartée, et
c'est bien son `heightIn(min = …)` qui a cessé de poser les derniers enfants. Manifeste = cause
racine, squelette = amplificateur.

#### L'arbitrage n° 4 est retiré

Le pied de page collé en bas, décidé le 23/12, est **annulé**, et c'est ta décision. Deux raisons,
toutes deux issues de la séance : son `BoxWithConstraints` + `heightIn(min = …)` + `SpaceBetween`
amplifiait D1, et la limite n° 6 montre qu'il **ne se déclenche jamais sur le Honor**, le contenu y
étant toujours plus haut que l'écran. Il coûtait un défaut et ne rendait rien.
`AuthScreenScaffold` est supprimé ; les trois écrans reviennent à une colonne qui défile, pied de
page à la suite du contenu.

**Qui consomme l'encart du clavier, et il n'y en a qu'un** : le
`windowInsetsPadding(WindowInsets.safeDrawing)` de chaque écran. `safeDrawing` inclut l'IME, et
`windowInsetsPadding` consomme ce qu'il applique — *« insets will be consumed for child layouts as
well »*, `WindowInsetsPadding.kt:51-53`. Un `imePadding()` imbriqué verrait donc l'encart déjà
consommé et ajouterait zéro ; il n'est pas ajouté, pour qu'il n'y ait qu'un seul endroit à lire.

#### R1 — le corps reste visible pendant la saisie

Clavier ouvert, on ne voyait ni le coureur ni la colonne pendant qu'on remplissait le champ,
c'est-à-dire au moment précis où l'animation a un sens. Traité **dans ce ticket**, d'après
`maquette-scrum-47-saisie`.

Le titre, l'accroche, le bouton Google et le séparateur s'effacent au profit d'un bandeau compact
de 196 dp : sur la connexion, le coureur entier dans un panneau de 160 dp, avec le compteur en
grand à droite ; sur l'inscription, la colonne **couchée**, dix vertèbres de gauche à droite. Les
deux lisent **exactement les mêmes valeurs** qu'au repos, `litJoints` et `litVertebrae` du
domaine : seuls le repère, l'échelle et, pour la colonne, l'orientation changent.

La détection passe par `WindowInsets.ime.getBottom()`, et non par `WindowInsets.isImeVisible`, qui
est `@ExperimentalLayoutApi` en Compose 1.11.4 (`WindowInsets.android.kt:294`). Le résultat est
enveloppé dans un `derivedStateOf` : la hauteur de l'encart change à chaque trame de l'animation du
clavier, et seule la bascule du booléen doit recomposer. La hauteur de fenêtre vient de
`LocalWindowInfo.containerSize`, que lint recommande contre `Configuration.screenHeightDp` — cette
dernière applique les encarts différemment selon le `targetSdk` et arrondit au dp.

**Les phrases d'aide ne viennent pas toutes de la maquette.** Celle-ci n'en dessine qu'une par
écran — « Le haut du corps est lu… » à 10/13, « Encore 3 caractères… » à 7/10. Les trois autres ont
été proposées puis validées le 24/12 : « Continuez votre adresse… », « Treize sur treize. Vous
pouvez vous connecter. » et « La colonne tient debout. »

#### E1 à E4, et leurs arbitrages

| | Constat | Décision |
|---|---|---|
| **E1** | appareil 361 x 781 dp contre 390 x 844 pour la maquette | rien d'autre que R1 ; écrit en limite n° 6 |
| **E2** | le balayage débordait du coureur sur l'en-tête | `clipToBounds()` — un SVG découpe à ses bords, un `Canvas` de Compose non |
| **E3** | « Réessayer » dans le bandeau, la maquette le met en dessous | **ta décision : il y reste** — plus compact sur un écran déjà trop petit, et l'alerte demeure un seul bloc annoncé |
| **E4** | le cadre de visée remplissait sa zone et touchait le logo | proportions de la maquette rétablies, 320 x 420 dans une zone de 342 x 430 |

### Résultats de la séance du 24/12/2026, après-midi

Deuxième passage sur le Honor, après les correctifs de D1, de R1 et du bloquant de relecture.
**Les huit scénarios passent.** Fiche détaillée et captures hors du dépôt.

Ce que la séance confirme : **D1 et D1 bis sont corrigés**, ce qui valide `adjustResize` comme
cause racine ; **le bloquant de la relecture est corrigé** — « Se connecter » puis « Créer un
compte » dans les 800 ms donne un écran d'inscription vierge et ne connecte personne ; **R1
fonctionne**, le corps reste visible pendant la saisie sur les deux écrans ; **aucun clignotement**
du bandeau, ni en portrait ni en paysage, ce qui valide la décision prise sur la hauteur de fenêtre
plutôt que sur la place restante ; E2 et E4 tiennent, y compris pendant les 700 ms d'animation du
cadre.

#### Les mesures du clavier, qui remplacent une hypothèse

`dumpsys window displays`, champ `mType=ime … mInsetsHint`. Écran 1264 x 2736, densité 3,5.

| | Encart IME | En dp | Place restante |
|---|---|---|---|
| Clavier de lettres, portrait | 1034 px | **295 dp** | 447 dp |
| Panneau d'émojis, portrait | 1352 px | **386 dp** | 356 dp |
| Clavier, paysage | 688 px | **196 dp** | 126 dp |

La barre d'état fait **39 dp**, et `safeDrawing` la prend aussi : c'est ce que la première version
du calcul du seuil oubliait. Le seuil reste à 690 dp — il donne le bon résultat dans les trois
configurations — mais sa justification a été réécrite sur ces chiffres.

#### Les deux écarts trouvés, et leurs arbitrages

| | Constat | Décision |
|---|---|---|
| **E5** | le bouton d'envoi était coupé par le clavier en état compact : 26 dp avec les lettres, 43 avec les émojis | **bandeau ramené de 196 à 160 dp**, écart voulu à la maquette, pour que le bouton tienne au-dessus du clavier de lettres. Le cas des émojis passe en limite n° 8 |
| **E6** | le compteur de caractères différait entre les deux états — « 14 / 10 » au repos contre « 10 / 10 » en compact — et le compact ne pouvait pas signaler le dépassement de 128 | **corrigé** : le compte réel vit dans `AuthUiState.passwordLength`, calculé à un seul endroit, et les deux compteurs l'affichent. Le dessin garde son compte plafonné, `litVertebrae`. Deux tests font échouer un compteur plafonné |

E6 était une faute d'implémentation : la même valeur avait été passée au dessin et au compteur,
alors que leurs besoins ne coïncident qu'en dessous de dix. La maquette ne pouvait pas le révéler,
`SaisieInscription` étant dessinée à 7 sur 10.
