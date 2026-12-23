# Sprint S6 — CD, RabbitMQ & ingestion (SCRUM-113)

Côté mobile, ce sprint porte **SCRUM-113** — l'analyse alignée sur la gravité — et **SCRUM-47**.
Le reste du sprint vit hors de ce dépôt.

Ce fichier grandit ticket par ticket. Il ne remplace ni `docs/plan-s3.md`, ni `docs/plan-s4.md`, ni
`docs/plan-s5.md`, qui restent les plans des sprints précédents, tels qu'ils ont été exécutés.

---

## SCRUM-113 — Analyse alignée sur la gravité, projection qui compense l'écart de rotation

Branche `feat/scrum-113-analyse-gravite`, depuis `main` à `5a1adda`.

### Contexte

Depuis SCRUM-36, `ImageAnalysis.targetRotation` suit la **rotation d'affichage**. Ce n'était pas un
oubli : la projection de l'overlay suppose que l'image analysée est orientée comme l'aperçu, et
`PreviewView` en mode `PERFORMANCE` suit l'affichage sans recours
(`PreviewView.java:243-249` et `735-744`). Deux repères différents auraient donné un squelette faux
dans tous les cas, y compris les plus courants.

Le prix de ce choix est la **limite connue n° 1 de `docs/plan-s4.md`**, et ce ticket la lève : rotation
automatique coupée et téléphone tourné d'un quart de tour, les coordonnées de `PoseFrame` sont dans le
repère de l'**écran** et non dans celui de la **gravité**. Sans effet sur un angle entre deux
segments, qui ne dépend pas de la rotation du repère ; **faux pour une inclinaison mesurée par
rapport à la verticale**, c'est-à-dire pour le buste penché de SCRUM-64 (S9). D'où l'échéance de ce
ticket : avant toute règle d'alerte fondée sur la verticale.

Après ce ticket, deux repères coexistent, chacun pour son usage :

- **l'analyse suit l'orientation physique** de l'appareil, par quart de tour, lue sur
  l'accéléromètre. ML Kit reçoit une personne debout, et `PoseFrame` comme la télémétrie sont dans ce
  repère, sans exception ;
- **l'affichage reste ce qu'il est.** L'overlay passe du repère de l'analyse à celui de l'aperçu en
  compensant l'écart, par quarts de tour, **au moment de la projection et nulle part ailleurs** —
  exactement comme le miroir de la frontale depuis SCRUM-36 : une affaire d'affichage, jamais de
  données.

Le contrat de télémétrie ne change pas, et aucune information de rotation n'y entre : il n'a pas de
champ pour ça.

### Ce que la relecture a changé

La relecture du plan, avant la première ligne de code, a changé cinq choses. Les deux premières sont
des défauts, pas des préférences.

1. **Le scénario sur appareil qui devait prouver la fin de série ne prouvait rien.** Il disait
   « enregistrement en cours, puis téléphone tête en bas, rotation automatique active ». Or un
   retournement à la main passe presque toujours par le **paysage** : la configuration change, la
   caméra est reliée, et c'est `onCameraUnbound` qui termine la série — le bon résultat par le
   mauvais chemin, c'est-à-dire exactement le piège rencontré le 17/11/2026 et déjà décrit dans le
   KDoc d'`onDisplayRotationChanged`. Le scénario 7 règle donc `accelerometer_rotation 0` **et**
   `user_rotation 0` **avant** de démarrer l'enregistrement, pour que l'affichage soit verrouillé et
   que seul le nouveau chemin puisse agir. Même correction au scénario 5 : le réglage lui-même relie
   la caméra, donc il se fait avant de toucher au bouton.
2. **Un repli manquait à la liaison.** `previewView.display` est nul tant que la vue n'est pas
   attachée à une fenêtre, et c'est précisément le cas au premier tour d'une liaison refaite par une
   rotation de configuration. Sans repli, l'état gardait la rotation d'affichage d'**avant** la
   recréation de l'activité, et aucun `onDisplayChanged` ne venait la corriger puisque la rotation
   avait déjà eu lieu : le squelette restait tourné d'un quart de tour jusqu'à la rotation suivante.
   Le repli est `displayManager.getDisplay(Display.DEFAULT_DISPLAY)`, journalisé.
3. **Une affirmation fausse a été retirée du KDoc.** « Une écriture de `mutableUiState` se propage au
   tour de boucle suivant du thread principal » est inexact : le chemin est `mutableUiState` →
   coroutine de `combine` → `stateIn` → `collectAsStateWithLifecycle` → recomposition → dessin, soit
   plusieurs passages par la file du thread principal, contre un seul pour la pose. C'est une seconde
   fenêtre d'une image, et elle est écrite dans les limites connues au lieu d'être niée.
4. **Un test qui ne pouvait pas échouer a été ajouté avant d'exister.** L'hystérésis était éprouvée à
   +14° et à +16° d'une limite ; avec ces deux cas seuls, remplacer `<=` par `<` dans la comparaison
   ne fait échouer aucun test. Le cas **+15° exactement** est le seul qui les distingue.
5. **Les numéros de ligne du plan ont été revérifiés sur `5a1adda`** après le `fetch`, et non sur la
   branche de SCRUM-41 où ils avaient été relevés. L'arbre est identique — `git diff --stat e7e08eb
   5a1adda` est vide — mais deux citations du plan étaient fausses de mon fait, pour avoir été
   relevées sur des fichiers lus concaténés.

Puis la relecture du code, par le sous-agent `revue-bodyvision`, a changé huit choses. Une seule
touche au comportement — aucune, en fait : **c'est un test qui manquait, pas du code qui était
faux.**

6. **Une barrière était nue : le repliement modulo 360 de `angularDistance`.** Aucun des cinq tests
   d'hystérésis ne l'atteignait, et celui qui prétendait le couvrir — « le passage par zéro degré » —
   sortait par le court-circuit « même secteur » sans jamais appeler la distance. La relecture l'a
   prouvé en rejouant les 16 assertions contre une version volontairement cassée : zéro échec. Le
   seul domaine qui les distingue est **300..314 avec `NONE`**, et la régression y serait
   **invisible sur l'appareil** — l'overlay compenserait, et seule la télémétrie sortirait tournée de
   90° par rapport à la gravité, c'est-à-dire exactement ce que ce ticket existe pour empêcher. Une
   assertion ajoutée à 310°, aucune attente existante touchée.
7. **`QuarterTurns.ofDegrees` n'avait aucun appelant de production** : `minus` refaisait la même
   recherche à la main. Une fonction morte née testée, et un test sur une table que l'application ne
   lisait pas. **Supprimés tous les deux**, et `minus` ne cherche plus rien : il soustrait les
   ordinaux modulo quatre. Aucune recherche dans la table, aucun `checkNotNull`, aucun chemin
   d'erreur — ce qui est la bonne réponse pour une fonction appelée trente fois par seconde pour
   chacun des 33 points, et où un cas qui lève ne pourrait jamais se produire. C'est ce qui fait
   descendre le compte de tests à 99.
8. **Trois phrases de KDoc promettaient plus que le code ne donne**, et sur un fichier dont toute la
   valeur est qu'on puisse croire ce qui y est écrit :
   - « le capteur n'est consommé que pendant qu'une caméra est liée » est faux. `unbind()` n'est
     atteint que par la disposition de `CameraPreview`, et l'arrêt de l'écran ne la dispose pas.
     L'écouteur reste donc enregistré écran éteint, comme celui de l'affichage depuis SCRUM-36. Sans
     conséquence fonctionnelle, et la phrase le dit maintenant ;
   - « ses rappels arrivent sur le looper du thread qui l'a activé » : le `SensorManager` sans
     `Handler` emploie le **looper principal**, pas celui de l'appelant. La conclusion était juste, le
     mécanisme non — et la garantie est en fait plus forte ;
   - « quelques dizaines de millisecondes » pour la première lecture : c'est **200 ms**
     (`SENSOR_DELAY_NORMAL`), ici et dans ce plan.
9. **Le KDoc de la projection revendiquait six tests pour une propriété que deux seuls gardent.**
   Corrigé ci-dessus, dans la démonstration.
10. **Le KDoc de `bind` promettait « seulement quand elle a vraiment changé » pour les deux rappels**,
    alors que l'asymétrie est justement ce qu'il faut savoir : l'analyse n'est jamais republiée à la
    liaison, l'affichage l'est toujours.
11. **Un avertissement de journal devenait une ligne de routine.** `previewView.display` est nul
    chaque fois que la liaison gagne la course contre la première traversée de la vue, pas seulement
    après une rotation de configuration : le repli passe en `Log.i`, sous une étiquette que le
    protocole fait compter.
12. **Un scénario sur appareil manquait**, et c'est celui qui éprouve la justification de
    l'hystérésis : le 6 compte les bascules à vide, alors que le coût qu'on lui oppose est de
    terminer une série. D'où le **scénario 6 bis**.

Deux constats sont **notés et non corrigés**, faute d'être du périmètre : `FULL_TURN_DEGREES` est
déclaré en privé dans deux fichiers, à côté des `QUARTER_TURN_DEGREES` de `pose/data` — à factoriser
dans `core/domain` le jour où une quatrième occurrence apparaîtra ; et la porte peut échouer sur
`os::commit_memory` quand le fichier de pagination de Windows sature, ce qui laisse des
`hs_err_pid*.log` et appellerait un `testOptions.unitTests.all { maxHeapSize = … }`.

### Décisions qui viennent de toi

- **L'écart est dérivé au dessin des deux rotations publiées dans l'état, et c'est la génération qui
  apparie la pose à son repère.** Les deux rotations vivent dans `LiveSessionUiState`, l'overlay en
  fait la différence, et un changement de rotation d'analyse écrit `targetRotation` **puis** avance la
  génération, donc les poses de l'ancien repère sont jetées. `PoseFrame` ne change pas.
- **L'option écartée, et pourquoi** : porter la rotation dans `PoseFrame`, remplie depuis
  `imageProxy.imageInfo.rotationDegrees`, aurait été exacte, sans aucune fenêtre. Elle est écartée
  parce qu'elle ferait entrer dans le domaine une valeur **relative au montage du capteur et à
  l'objectif** — `rotationDegrees` vaut `(capteur − cible)` en arrière et `(capteur + cible)` en
  frontale (`CameraOrientationUtil.java:47-54`) — qu'elle obligerait à manipuler un signe différent
  selon l'objectif, et qu'elle ne réglerait que le côté analyse. **À rouvrir au S9** si une règle
  d'alerte a besoin du repère image par image.
- **Une rotation d'affichage seule ne termine plus la série** et n'oublie plus les poses en vol. Voir
  « les deux discontinuités » plus bas.
- **Trois exigences sur l'appariement**, toutes tenues : la rotation d'analyse est publiée dans le
  **même rappel du thread principal** que `targetRotation` et `discardPendingFrames`, jamais par le
  battement d'une seconde ; les deux rotations sont publiées à chaque liaison **avant** que
  l'analyseur puisse émettre une pose ; et la fenêtre résiduelle est présentée comme une estimation,
  pas comme une mesure.
- **Un seul commit `feat:`**, et deux commits `docs:` séparés — ce plan, puis la dette de
  `CLAUDE.md`. Découper le `feat:` laisserait un état intermédiaire où l'analyse suit la gravité sans
  que l'overlay compense, c'est-à-dire une régression visible qui n'a jamais existé.

### Décisions qui viennent de moi

- **`QuarterTurns` vit dans `core/domain/`**, et c'est le seul endroit possible. Dans
  `camera/domain/`, `pose/ui` dépendrait de `camera/` — ce que SCRUM-36 a explicitement refusé en
  ne donnant à l'overlay qu'un booléen `isMirrored`. Dans `pose/domain/`, `camera/data` dépendrait de
  `pose/`, et comme `pose/data` dépend déjà de `camera/data` pour `FrameAnalysis`, on aurait un cycle
  entre fonctionnalités. Un quart de tour est de la géométrie : il n'appartient ni à la caméra ni à la
  pose.
- **L'hystérésis vit dans `camera/domain/`**, première couche `domain` de cette fonctionnalité. La
  relecture de SCRUM-36 l'appelait déjà de ses vœux pour `CameraLens` ; ce ticket ne déplace pas
  `CameraLens` pour autant, ce serait hors périmètre.
- **Les deux conversions `Surface.ROTATION_*` ↔ `QuarterTurns` restent privées dans
  `CameraSessionBinder.kt`.** Six lignes, un seul appelant, aucun comportement : une table de quatre
  constantes n'a pas plus à être testée que `POSE_CONNECTIONS`. Et surtout, `SurfaceRotation.kt` **ne
  ressuscite pas** : le fichier supprimé en SCRUM-36 portait la logique à seuils, qui vit maintenant
  dans `camera/domain`, testée, avec une hystérésis que l'ancienne n'avait pas.
- **La dernière orientation physique est détenue par le `ViewModel`, et par personne d'autre.** Elle
  doit survivre à la rotation de configuration et à la bascule d'objectif, qui refont toutes deux la
  liaison ; le `ViewModel` est déjà le propriétaire de tout ce qui doit leur survivre. Pas de
  `SavedStateHandle` : à la mort du processus, l'accéléromètre redonne l'angle en quelques dizaines de
  millisecondes, alors qu'un choix d'objectif, lui, n'est pas redevinable.
- **La liaison la lit par un fournisseur, `analysisRotation: () -> QuarterTurns`**, et non par une
  valeur — même motif que `displayProvider` de SCRUM-36 : la réponse change, et une valeur capturée à
  la composition serait périmée d'une trame. Le fournisseur lit `mutableUiState` et non `uiState`,
  comme le fait déjà `consumePendingPermissionRequest` : le flux dérivé peut valoir encore sa valeur
  initiale.
- **Rien n'est nullable dans cette chaîne.** Ce qui est posé sur l'`ImageAnalysis` tant qu'aucune
  lecture n'est arrivée, c'est la valeur du `ViewModel`, c'est-à-dire `QuarterTurns.NONE` au tout
  premier démarrage — ce que `ImageAnalysis` aurait pris de lui-même en portrait
  (`ImageAnalysis.java:537-539`). Un lancement en paysage analyse donc une image couchée pendant une
  période de capteur, **sans que l'overlay soit faux pour autant** : l'écart valant un quart de tour,
  la projection le compense et `uprightImageSizeOf` échange les axes de son côté. Le système est
  cohérent avant même la première lecture, et c'est ce qui permet de n'avoir aucun cas « inconnu » à
  traiter.
  **La période en question est de 200 ms**, le constructeur à un argument de
  l'`OrientationEventListener` demandant `SENSOR_DELAY_NORMAL` — pas « quelques dizaines de
  millisecondes », comme la relecture l'a relevé. La même latence vaut pour une vraie bascule, qui
  peut donc être vue jusqu'à 200 ms en retard.
- **Deux lignes de journal distinctes**, au plus une par changement et jamais par image, sous
  l'étiquette `CameraSessionBinder` : « Orientation physique N° : analyse en N°, écart d'affichage
  N° » et « Rotation d'affichage N° : écart d'affichage N° ». Ne pas les confondre est ce qui rend les
  scénarios 5 et 7 lisibles — l'un attend des lignes d'affichage et **aucune** ligne d'orientation,
  l'autre l'inverse. Que des entiers : aucun séparateur décimal n'est en jeu, donc aucun
  `String.format` à localiser.
- **La marge d'hystérésis vaut 15°**, soit une zone collante de 120° au lieu de 90. Quatre raisons, et
  la contrepartie est chiffrée :
  1. une main qui tient un téléphone dérive de quelques degrés, et l'`OrientationEventListener`
     rapporte des angles entiers bruités du même ordre : une marge de l'ordre du degré ne servirait à
     rien ;
  2. le coût d'une bascule n'est pas cosmétique — c'est une pose oubliée, une série terminée et un
     fichier écrit. Rater une vraie bascule de 50 ms coûte moins cher que d'en inventer dix ;
  3. la décision reste **non ambiguë** : pour atteindre le centre du secteur voisin, à 90°, il faut
     dépasser la limite de 45°, soit trois fois la marge. Aucun angle ne rend deux valeurs également
     collantes, et il n'existe aucun régime d'oscillation à moins de bouger de 30° ;
  4. `UseCase.snapToSurfaceRotation` (`UseCase.java:364-375`) existe et n'a **aucune** hystérésis :
     c'est pour ça qu'on écrit la nôtre. Ses seuils — 315/45, 225, 135 — sont repris à l'identique, ce
     qui vérifie gratuitement notre table « angle physique → quart de tour ».
  La contrepartie : l'erreur résiduelle maximale d'alignement passe de 45° à **60°**. Voir la limite
  connue n° 1.

### La démonstration, dans les sources de CameraX 1.4.2

Pas de supposition : les sources de `camera-core`, `camera-view` et `camera-camera2` 1.4.2 ont été
lues (jars de sources du cache Gradle). C'est la démonstration que **le même quart de tour sert aux
deux objectifs**, à condition d'appliquer le miroir avant la rotation.

Notations : `s` = `SENSOR_ORIENTATION`, `d` = rotation cible en degrés, `r(d)` = rotation relative que
CameraX met dans `ImageInfo.rotationDegrees`, `d_a` et `d_d` les rotations cibles de l'analyse et de
l'affichage.

1. `Camera2CameraInfoImpl.getSensorRotationDegrees(rotation)` appelle
   `CameraOrientationUtil.getRelativeImageRotation(surfaceRotationToDegrees(rotation), s,
   isOppositeFacingScreen)` avec `isOppositeFacingScreen = (LENS_FACING_BACK == lensFacing)` —
   `Camera2CameraInfoImpl.java:211-224`.
2. `CameraOrientationUtil.java:47-54` : si `isOppositeFacing`, `r = (s − d + 360) % 360` — l'arrière ;
   sinon `r = (s + d) % 360` — la frontale. Et `surfaceRotationToDegrees` rend 0/90/180/270
   (`CameraOrientationUtil.java:79-99`).
3. `ImageAnalysis.setTargetRotation(d)` → `tryUpdateRelativeRotation()` →
   `mImageAnalysisAbstractAnalyzer.setRelativeRotation(getRelativeRotation(camera))`
   (`ImageAnalysis.java:548-552` et `812-820`). L'image analysée est donc le tampon tourné de
   `r(d_a)`.
4. **L'aperçu a bien `d_d` pour référence, et ce n'est pas une déduction** :
   `mUseDisplayRotation` passe à `true` dès que l'implémentation est une `SurfaceView`, le défaut en
   mode `PERFORMANCE` (`PreviewView.java:243-249`), et `updateDisplayRotationIfNeeded()` pose
   `overrideWithDisplayRotation(mCameraInfoInternal.getSensorRotationDegrees(display.getRotation()),
   display.getRotation())` — `PreviewView.java:735-744`. L'image affichée est le tampon tourné de
   `r(d_d)`.
5. **Le miroir est un retournement horizontal de l'image redressée d'affichage.**
   `PreviewTransformation.java:305-325` : `getRectToRect(…, mPreviewRotationDegrees)` puis, en
   frontale, `preScale(1, −1)` si la rotation est 90/270 et `preScale(−1, 1)` sinon — avec le
   commentaire « mirroring the Surface around the **upright direction of the output image** ». La
   forme canonique est dans `TransformUtils.getRectToRect`
   (`TransformUtils.java:366-379`) : `postRotate(rotationDegrees)` **puis** `postScale(−1, 1)`, dans
   l'espace normalisé. Autrement dit CameraX fait lui-même la commutation dont on a besoin, avec
   l'échange d'axe pour 90/270.

En notant `R_θ` la rotation horaire de l'image, `M` le retournement horizontal et `F` le
`FILL_CENTER` :

```
image affichée = R_{r(d_d)}(tampon) = R_{r_d − r_a}( image analysée )
écran          = F( M( R_{r_d − r_a}( p_analyse ) ) )        [M seulement en frontale]
```

Et comme `M ∘ R_θ = R_{−θ} ∘ M` — vérifié à la main : `M(R_90(x, y)) = (y, x)` et
`R_270(M(x, y)) = (y, x)` — on peut sortir le miroir :

```
écran = F( R_{−(r_d − r_a)}( M( p_analyse ) ) )
```

Reste à remplacer `r` par son expression de l'étape 2 :

| Objectif | `r_d − r_a` | miroir d'abord ⇒ rotation à appliquer |
|---|---|---|
| arrière | `(s − d_d) − (s − d_a) = d_a − d_d` | `d_a − d_d` (pas de miroir) |
| frontale | `(s + d_d) − (s + d_a) = d_d − d_a` | `−(d_d − d_a) = d_a − d_d` |

**En appliquant `x → 1 − x` dans le repère de l'analyse *avant* la rotation, le même quart de tour
`δ = d_a − d_d` sert aux deux objectifs.** Le renversement de signe de `CameraOrientationUtil` est
exactement annulé par la commutation miroir/rotation. Ni `s` ni l'objectif n'apparaissent dans la
formule : l'overlay n'a besoin que des deux rotations cibles, que nous possédons toutes les deux.

**Ce que les tests gardent exactement**, la relecture ayant eu raison de refuser la formule large :
**deux** des six cas avec écart figent l'ordre — le quart de tour et les trois quarts de tour **avec
miroir**, qui échangent leurs valeurs si on inverse les deux étapes, et qui tombent donc ensemble. Le
demi-tour commute avec le miroir et donne la même valeur dans les deux ordres : il n'en garde rien.

**Le sens.** `δ` est un nombre de quarts de tour **horaires** appliqués à l'image, dans la convention
de `Surface.ROTATION_*` et de `rotationDegrees` — `TransformUtils` l'applique par `Matrix.postRotate`,
et un angle positif y tourne dans le sens horaire puisque l'axe des y descend. D'où la table :

| `δ` | `(x, y) →` | taille |
|---|---|---|
| 0° | `(x, y)` | inchangée |
| 90° | `(1 − y, x)` | échangée |
| 180° | `(1 − x, 1 − y)` | inchangée |
| 270° | `(y, 1 − x)` | échangée |

Vérification : à 90°, `(0, 0)` donne `(1, 0)` — le coin haut-gauche part en haut-droite, ce que fait
une image tournée d'un quart de tour horaire.

Et **pourquoi `ROTATION_270` répond à un quart de tour horaire de l'appareil** :
`Surface.ROTATION_*` décrit la rotation **de l'image** qui la remet droite, pas celle de l'appareil.
Tourner l'appareil de 90° dans le sens horaire oblige à tourner l'image de 270° horaire pour la
redresser. `UseCase.snapToSurfaceRotation` le dit noir sur blanc (`UseCase.java:366-374`) :
`orientation` dans `45..134` → `ROTATION_270`. C'est la table de l'ancien `surfaceRotationFor` de
SCRUM-31, à l'identique.

### L'appariement d'une pose avec son repère

Le défaut à éviter : pendant une transition, l'orientation physique change **avant** que l'affichage
tourne — avec l'animation de rotation entre les deux. Une pose de l'ancien repère dessinée avec le
nouvel écart apparaîtrait tournée d'un quart de tour.

Ce qui le garantit, dans l'ordre :

1. `onOrientationChanged` tourne sur le **thread principal** et écrit `analysis.targetRotation` ;
2. puis appelle `onAnalysisRotationChanged`, dont le corps est trois instructions synchrones, sans
   coroutine ni `delay` : `discardPendingFrames()`, `recording.stop()`, publication de l'état.

L'ordre des deux écritures est **écrit et commenté** : `targetRotation` d'abord, génération ensuite.
`generation` est un `AtomicInteger`, donc son incrément est une écriture volatile, et tout lecteur qui
observe la nouvelle génération voit aussi l'écriture de `mRelativeRotation` qui la précède
(`ImageAnalysisAbstractAnalyzer.java:66`, champ `volatile`).

La publication ne passe **pas** par le battement d'une seconde :
`combine(mutableUiState, poseCounters, recording.isRecording)` republie à chaque émission de chacune
de ses sources, et `poseCounters` n'alimente que `fps` et `detectedLandmarkCount`.

**À la liaison**, `bindUseCases` tourne sur le thread principal et, avant de rendre la main, lit
l'affichage — avec repli sur l'affichage par défaut — et publie la rotation d'affichage sans
condition : le `ViewModel` survit à la recréation de l'activité et garderait sinon la rotation
d'avant. La rotation d'analyse, elle, **vient** de l'état, et l'invariant est que l'état porte
toujours exactement ce qui est posé sur l'`ImageAnalysis` ; il n'y a donc rien à republier, et
`onAnalysisRotationChanged` garde son nom honnête — il ne se déclenche que sur un vrai changement,
donc aucun `recording.stop()` parasite par liaison. Aucune image ne peut atteindre `analyze()` avant :
la session de capture est configurée de façon asynchrone sur le thread caméra, et de toute façon une
pose n'arrive à l'overlay qu'après un passage par la file du thread principal, postérieur au nôtre.

### Les deux discontinuités, et ce que chacune termine

| Événement | `discardPendingFrames()` | `recording.stop()` | état publié |
|---|---|---|---|
| rotation d'**analyse** | **oui** | **oui** | `analysisRotation` |
| rotation d'**affichage** seule | non | **non**, et c'est le changement | `displayRotation` |

- **Rotation d'analyse** : le repère des coordonnées change pour de bon. Les poses en vol décrivent
  l'ancien repère, et la série doit se terminer — **y compris à 180°**, que la règle de taille du
  `SeriesRecorder` ne peut pas voir puisque la taille redressée est identique. C'est le défaut trouvé
  par la relecture de SCRUM-37 ; il change simplement de déclencheur, ce n'est plus l'affichage qui le
  produit mais l'orientation physique.
- **Affichage seul** : plus rien ne change dans les données. Les coordonnées restent dans le repère de
  l'analyse, la taille annoncée dans `capture` reste vraie, les `t` restent continus. Terminer la
  série serait détruire un enregistrement valide pour un événement purement visuel. Et
  `discardPendingFrames()` n'a plus de motif non plus : la dernière pose du cache de rejeu est dans le
  repère courant de l'analyse, donc juste pour un nouveau collecteur comme pour l'overlay, qui la
  redessinera avec le nouvel écart. C'est le gain de lisibilité du ticket — **une affaire d'affichage
  ne touche plus aux données.**
- Le cas courant ne change pas : rotation automatique active et quart de tour réel, la configuration
  change, l'écran est recréé, et `onCameraUnbound` termine la série comme aujourd'hui.
- Cette décision ne se teste pas sur la JVM : elle vit dans le `ViewModel`, que `MlKitPoseSource` rend
  non constructible hors appareil — constat déjà écrit en S4. Ce sont les scénarios 7 et 7 bis qui la
  vérifient.

### Ce qui est écrit

```
core/domain/QuarterTurns.kt          NOUVEAU : l'enum, ses degrés, et minus (ordinaux modulo 4)
camera/domain/AnalysisRotation.kt    NOUVEAU : angle physique → quart de tour, avec l'hystérésis
camera/data/CameraSessionBinder.kt   trackDisplayRotation ne rapporte plus que l'affichage ;
                                     trackAnalysisRotation (OrientationEventListener) ; repli
                                     d'affichage ; deux conversions privées ; deux lignes de journal
camera/ui/CameraPreview.kt           fournisseur de rotation d'analyse, deux rappels de rotation
pose/ui/PoseProjection.kt            projectOnView(..., quarterTurns) : miroir, rotation, FILL_CENTER
pose/ui/SkeletonOverlay.kt           reçoit les deux rotations ; analysisRotation est une clé d'effet
pose/domain/PoseFrame.kt             KDoc : le repère est celui de la gravité, au quart de tour près
pose/domain/UprightImageSize.kt      KDoc : « redressée » veut dire « par rapport à la gravité »
pose/data/MlKitPoseSource.kt         KDoc : cinquième discontinuité, et l'invariant d'ordre d'écriture
session/ui/LiveSessionUiState.kt     + analysisRotation, + displayRotation
session/ui/LiveSessionViewModel.kt   onAnalysisRotationChanged ; onDisplayRotationChanged ne publie
                                     plus que l'état ; currentAnalysisRotation
session/ui/LiveSessionScreen.kt      câblage des deux rotations
```

Rien n'est supprimé. La configuration ML Kit, `STRATEGY_KEEP_ONLY_LATEST`, le rappel de capture de la
sonde de débit et `angleDegrees` ne bougent pas. `preview.targetRotation` n'est toujours pas posé :
l'aperçu doit continuer de suivre l'affichage.

### Tests JVM — 99 au total (87 au départ, 12 ajoutés, 0 supprimé)

`QuarterTurnsTest` (1) : l'écart des 16 couples (analyse, affichage) vaut la différence modulo quatre,
sur une table écrite à la main et non rappelée depuis la fonction testée. Un seul test, parce qu'il
n'y a qu'un comportement : `minus` est une soustraction d'ordinaux, sans cas d'échec à éprouver.

`AnalysisRotationTest` (5) : chaque centre de secteur rend son quart de tour — 0 → `NONE`,
90 → `THREE_QUARTERS`, 180 → `HALF`, 270 → `QUARTER`, et c'est le test du **sens**, celui qui tombe si
quelqu'un « corrige » l'inversion ; une limite franchie sans la marge garde l'orientation courante,
aux quatre limites, à +1°, +14° et **+15° exactement** — sans ce dernier cas, remplacer `<=` par `<`
ne ferait échouer aucun test ; une limite franchie avec la marge bascule, à +16° ;
`ORIENTATION_UNKNOWN` (−1) garde l'orientation courante, comme 360 et −400 ; et le repliement
modulo 360 de la distance angulaire, **à 310° avec `NONE`** — c'est la relecture qui a trouvé ce
dernier, voir plus haut, et c'est le seul domaine, 300..314, où le repliement change la décision.

`PoseProjectionTest` (6 ajoutés) : écart de 90°, 180° et 270°, chacun avec et sans miroir, sur un
point **près du coin haut gauche** d'une image 480x640 et une vue 1000x1000, dont la position attendue
est calculée à la main dans le test. L'écart de 90° vérifie du même coup l'échange largeur/hauteur
**avant** le `FILL_CENTER`. Les **6 tests de SCRUM-36 deviennent le cas « écart 0 »** : seul le helper
`project` change, et aucune valeur attendue ne bouge.

Pas de test ajouté sur les conversions `Surface.ROTATION_*` ↔ `QuarterTurns` : une table de quatre
constantes n'a pas de comportement, et un oracle qui la relirait referait l'erreur qu'il surveille.

### Vérification

```powershell
.\gradlew.bat clean build test lint --rerun-tasks
.\gradlew.bat ktlintCheck --rerun-tasks
```

Attendu : `BUILD SUCCESSFUL`, 99 tests verts, **0 erreur** lint, **0 violation** ktlint. Les 12
avertissements — `GradleDependency` 8, `AndroidGradlePluginVersion` 2, `OldTargetApi` 1,
`NewerVersionAvailable` 1 — sont attendus : c'est la chaîne d'outils volontairement figée, pas une
liste de tâches.

**La porte a échoué deux fois pour une raison d'environnement**, et il faut le savoir avant de
chercher un défaut dans le diff : `Gradle build daemon disappeared unexpectedly`, puis un
`hs_err_pid*.log` disant « There is insufficient memory for the Java Runtime Environment to continue
— The system is out of physical RAM or swap space ». La machine a 16 Go, mais la limite de validation
mémoire de Windows ne laissait que ~3,4 Go libres, Android Studio en tenant à lui seul ~1,9 Go. Le
repli à `-Xmx640m` prévu dans `CLAUDE.md` **ne suffit pas** à AGP 9 : il a produit le second plantage.
Ce qui passe :

```powershell
.\gradlew.bat clean build test lint --rerun-tasks --max-workers=1 `
  "-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" `
  "-Dkotlin.daemon.jvmargs=-Xmx1024m"
```

Le sous-agent de relecture est tombé sur le même mur et en est sorti par le même chemin. Un
`testOptions.unitTests.all { maxHeapSize = … }` serait le vrai correctif, dans un ticket dédié : il
touche `app/build.gradle.kts`, que ce ticket n'a pas le droit d'ouvrir.

### Protocole sur appareil

Honor 400 (DNY-NX9), **Android 17 (API 37)**, `compileSdk 36` figé, **appareil physique uniquement** :
un émulateur n'a ni vraie caméra, ni vrai accéléromètre, ni vraie `SurfaceView`, donc un test
d'orientation n'y prouve rien. Les fiches de séance vivent hors du dépôt.

Préparation :

```powershell
Set-Alias adb "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
adb logcat -G 16M
adb logcat -c
```

`-G 16M` n'est pas une précaution de style : le tampon fait 256 Ko par défaut, le système émet deux
lignes `RenderEngine` par image affichée, et la ligne cherchée est chassée avant d'être lue. C'est le
piège qui a coûté la première série du 17/11.

Une seule étiquette suffit — la ligne de liaison et les deux lignes de rotation sortent toutes de
`CameraSessionBinder` :

```powershell
adb logcat -s CameraSessionBinder
```

Scénarios 7 et 7 bis : `adb logcat -s CameraSessionBinder TelemetryRecording`. Scénario 8 :
`adb logcat -s BvThroughput`.

| # | Scénario | Ce qu'il prouve | Ce qui serait un échec |
|---|---|---|---|
| 1 | Portrait puis paysage, rotation auto **active**, arrière puis frontale | non-régression de SCRUM-36 : l'écart est nul, la projection est celle d'avant | squelette décalé, mains ou pieds qui quittent le corps près des bords du cadre |
| 2 | Rotation auto **coupée**, téléphone tourné d'un quart de tour dans chaque sens, arrière puis frontale | le cœur du ticket : l'aperçu montre la scène couchée, le squelette reste posé sur le corps, et le journal montre l'analyse passée à l'orientation physique | squelette tourné d'un quart de tour. Si l'erreur change avec le **sens** de rotation, la compensation est de mauvais signe ; si elle n'apparaît qu'en **frontale**, l'ordre miroir/rotation est inversé |
| 3 | Rotation auto active, téléphone tête en bas en portrait | le Honor ne tourne pas l'affichage en portrait inversé (`mAllowAllRotations=false`), l'analyse passe à 180° et l'overlay compense. **L'écart à lire dépend d'où l'affichage s'est arrêté**, puisqu'un retournement à la main passe par le paysage : affichage resté en portrait → `analyse 180°, écart 180°` ; affichage resté dans le paysage traversé → `écart 90°` depuis `ROTATION_90`, `écart 270°` depuis `ROTATION_270`. Dans ces deux cas une **ligne de liaison est normale** | squelette à l'envers ; aucune ligne d'orientation ; ou un écart qui ne vaut pas `180 − rotation d'affichage` |
| 4 | Demi-tour paysage → paysage inversé à la main, rotation auto active, le plus vite possible pour ne pas passer par le portrait | la transition, avec l'animation de rotation : aucun squelette à l'envers, **pendant** ni après | un quart ou un demi-tour visible plus d'une trame |
| 5 | Demi-tour d'**affichage** forcé, téléphone immobile : `adb shell settings put system accelerometer_rotation 0`, puis `user_rotation 1`, puis `user_rotation 3`. Remettre `adb shell settings put system accelerometer_rotation 1` à la fin | la compensation de l'overlay **seule** : l'analyse ne bouge pas, l'écart change de 180°, le squelette reste posé sur le corps. Attendu au journal : **deux lignes de rotation d'affichage, aucune ligne d'orientation** | squelette à l'envers ; ou une ligne d'orientation, qui dirait que l'analyse a bougé alors qu'elle ne devait pas |
| 6 | Téléphone tenu vers 45° et légèrement agité, 30 s | l'hystérésis : l'analyse ne bascule pas d'avant en arrière — compter les lignes d'orientation | plus de deux ou trois lignes ; une bascule par tremblement est un échec |
| 6 bis | Le scénario 6 **avec un enregistrement en cours**, et le cas réaliste du projet : téléphone calé sur un banc, incliné de 50 à 60°, une personne qui fait ses squats | ce que l'hystérésis protège vraiment, et c'est l'argument même qui justifie sa largeur : une bascule termine la série et écrit son fichier. Attendu : aucune ligne d'orientation, série toujours vivante au bout de 30 s | une série terminée sans autre signe que la disparition de « ● Enregistrement » — exactement ce que la marge existe pour éviter |
| 7 | **`onAnalysisRotationChanged` seul.** `accelerometer_rotation 0` **et** `user_rotation 0` réglés **avant** de démarrer l'enregistrement ; puis enregistrement démarré ; puis téléphone tourné d'un quart de tour, et dans un second essai d'un demi-tour | la fin de série par le **nouveau** chemin : l'affichage est verrouillé, donc la configuration ne change pas et la caméra n'est pas reliée. Attendu : **une ligne d'orientation, aucune ligne de liaison**, l'indicateur « ● Enregistrement » qui disparaît seul, et le fichier écrit. Le demi-tour est le cas que la règle de taille du `SeriesRecorder` ne peut pas voir | une ligne de liaison — le scénario ne prouve alors rien, c'est `onCameraUnbound` qui a agi ; ou une série qui survit |
| 7 bis | Enregistrement pendant le scénario 5, **mêmes précautions** : `accelerometer_rotation 0` et le premier `user_rotation` réglés **avant** de démarrer l'enregistrement | la décision côté affichage : la série **continue** par-dessus le demi-tour d'affichage, et son fichier n'est écrit qu'à l'arrêt | une série terminée — un enregistrement valide détruit pour un événement purement visuel |
| 8 | Débit en arrière, personne cadrée, 2 minutes, 30 premières secondes exclues, ligne `BvThroughput` de SCRUM-41 | aucune régression de débit : `w0_med_fps` autour de **30,00**, à comparer au scénario 1 de la séance des 27 et 30/11/2026 (30,00 médian, latence médiane 24,3 ms) | débit ou latence qui bougent : l'écouteur d'orientation ne doit rien coûter à `bv-pose` |

**La règle qui vaut pour les scénarios 5, 7 et 7 bis, et qui est le piège du 17/11** : tout réglage de
`accelerometer_rotation` ou de `user_rotation` qui change la rotation effective **relie la caméra**,
donc passe par `onCameraUnbound`, donc termine la série en cours. Les réglages se font **avant** de
toucher au bouton d'enregistrement, jamais pendant. Sans cette précaution, les trois scénarios
renvoient un succès qui ne prouve rien.

### Limites connues

**1. L'alignement sur la gravité est au quart de tour près, et la limite n° 1 de
`docs/plan-s4.md` est levée *dans cette mesure seulement*.** Un téléphone incliné de θ — moins de 45°,
plus la marge d'hystérésis, donc **jusqu'à 60°** — donne une image, donc une télémétrie, **tournée de
θ par rapport à la verticale**. Toute règle fondée sur la verticale (SCRUM-64) héritera de cette
erreur. La corriger demanderait de lire l'angle de roulis de l'accéléromètre et de le transmettre :
hors périmètre ici.

**Et ce n'est plus une borne théorique : la séance du 17/12/2026 l'a mesurée en situation réelle.**
Scénario 6 bis, téléphone calé sur un support à l'inclinaison d'usage, une personne faisant des
squats : le journal donne `10:34:22.428 Orientation physique 299° : analyse en 90°`, et le fichier de
série `a1d26062-8a8a-487b-8a6d-b62428811319.json` annonce `capture.analysisWidth: 640,
analysisHeight: 480`. L'analyse a donc été retenue en `ROTATION_90`, dont le secteur a pour centre
270°, pendant que l'appareil était physiquement à 299° : **la télémétrie de cette série est inclinée
de 29° par rapport à la verticale vraie**, et rien dans le fichier ne le dit. Pour SCRUM-64, c'est
l'ordre de grandeur de l'erreur à attendre dans le cas d'usage nominal — pas les 60° du pire cas, mais
pas zéro non plus.

**2. Deux fenêtres d'une image, toutes deux estimées et jamais mesurées.** Elles sont le prix de
l'appariement par la génération :

- **l'échantillonnage de la rotation par CameraX.** `ImmutableImageInfo.create(…, mRelativeRotation,
  …)` est construit **sur `bv-pose`**, dans la même tâche d'exécuteur qui appelle `analyzer.analyze(…)`
  juste après (`ImageAnalysisAbstractAnalyzer.java:272-284`). La rotation de l'image est donc
  échantillonnée **avant** notre lecture de `generation`, et aucun ordre d'écriture ne referme ce
  croisement. Entre les deux lectures il y a un constructeur de `SettableImageProxy`, un test de
  `cropRect`, un appel virtuel, le comptage de la sonde, un accès à `imageProxy.image` et un CAS :
  **de l'ordre de la microseconde sur 33 ms**, donc un ordre de grandeur de `10⁻⁵` par changement
  d'orientation. **Estimation, pas relevé.** Elle est **rigoureusement la même** que celle que
  `onDisplayRotationChanged` portait depuis SCRUM-37 — mêmes deux écritures, même ordre, même thread,
  mêmes deux lectures — et **analogue mais de mécanisme différent** à la fenêtre assumée de la bascule
  d'objectif décrite dans `docs/plan-s4.md`, qui vient d'une image déjà soumise à l'exécuteur avant
  `clearAnalyzer()`. Ce ticket ne crée donc pas la première, il la déplace sur l'écouteur
  d'orientation ;
- **la publication de l'écart.** Le chemin est `mutableUiState` → coroutine de `combine` → `stateIn` →
  `collectAsStateWithLifecycle` → recomposition → dessin, soit plusieurs passages par la file du
  thread principal, contre un seul pour la pose. Les deux courent dans la même file et celui de
  l'écart est le plus long : thread principal chargé, une pose du nouveau repère peut être dessinée
  **une trame** avec l'ancien écart. **Estimation également.**
  Un chemin voisin, lui, est **fermé**, et la relecture a vérifié par quoi : à la recomposition qui
  publie le nouvel écart, l'effet de collecte de l'overlay redémarre et remet la pose à `null`, et le
  dessin ne passe pas entre les deux — le `Recomposer` applique ses changements dans un rappel
  d'animation du `Choreographer`, `AndroidUiDispatcher` vide son trampoline dans le même `doFrame`,
  et le dessin n'arrive qu'à la traversée. C'est un détail du runtime de Compose et non un contrat,
  exactement comme l'ordre dont dépend la bascule d'objectif depuis SCRUM-36 ; le scénario 4 est son
  seul vrai garde-fou.

Dans les deux cas : une image, pendant une transition d'orientation, c'est-à-dire pendant que l'aperçu
lui-même est en train d'animer sa rotation.

**3. Une lecture d'orientation aberrante peut terminer une série, et rien ne la filtre.**
L'`OrientationEventListener` déduit l'angle de l'accéléromètre, qui mesure la gravité **plus**
l'accélération propre de l'appareil : un mouvement vif ajoute un vecteur arbitraire et produit des
angles faux. L'hystérésis n'y peut rien — elle compare un angle à un secteur, et n'a aucun moyen de
distinguer une lecture fausse d'une vraie rotation.

Observé **cinq fois** pendant la séance du 17/12/2026, dans quatre scénarios, toujours pendant une
manipulation du téléphone :

```
09:59:27.000 / .012   136° puis 273°    12 ms
10:02:21.120           65° → 10° → 74° 100 ms
10:23:31.490 / .493    23° puis 291°     3 ms
10:42:44.419 / .421   254° puis 202°     2 ms
10:54:34.729 / .732   108° puis 309°     3 ms
```

Chacune fait basculer le repère d'analyse, donc oublie la pose en vol et **terminerait une série en
cours**. Conséquence concrète : un téléphone heurté, repris en main ou reposé pendant un
enregistrement peut clore la série sans autre signe que la disparition de l'indicateur. Aucune
occurrence n'est tombée pendant une série au cours de la séance, mais la conjonction n'a pas été
éprouvée.

Le correctif — n'accepter un changement d'orientation que s'il se maintient pendant environ 300 ms —
fera l'objet d'un **ticket séparé**. Rien n'est fait ici.

**4. L'écouteur d'orientation survit à l'arrêt de l'écran.** `unbind()` n'est atteint que par la
disposition de `CameraPreview`, et l'arrêt de l'écran ne la dispose pas — c'est la discontinuité que
`onScreenStopped` décrit depuis SCRUM-36. Le capteur reste donc enregistré, et un téléphone en poche
peut écrire une ligne de journal par quart de tour franchi. Sans conséquence fonctionnelle : la série
est déjà close et écrire `targetRotation` sur un cas d'usage détaché est sans effet. L'écouteur
d'affichage a la même propriété depuis SCRUM-36 ; la refermer demanderait d'écouter le cycle de vie
dans la liaison, pour un gain de batterie qui n'a pas été mesuré.

**5. Sans accéléromètre, il n'y a pas d'alignement sur la gravité.** Si `canDetectOrientation()` rend
faux, un avertissement est journalisé une fois et l'analyse reste sur la rotation posée à la liaison.
L'overlay reste **juste**, puisque l'écart est compensé de toute façon ; c'est l'alignement sur la
verticale qui est perdu. Limite physique, pas défaut de code.

**6. L'écart est publié par le thread principal, `PreviewView` applique sa transformation à son
rythme.** Une ou deux trames de désaccord sont possibles sur un changement d'affichage pur. Inhérent à
deux vues distinctes qui ne partagent pas d'horloge.

**7. La limite n° 2 de `docs/plan-s4.md` reste entière** : `preview.targetRotation` n'est pas posé,
donc sur un appareil que les quirks de CameraX forcent en `TextureView` — les pliables — l'aperçu peut
rester figé sur la rotation lue à la construction. Hors périmètre, faute d'appareil pour le vérifier.

### Hors périmètre, assumé

Calcul d'angle métier, inclinaison du tronc, règle ou affichage d'alerte (SCRUM-64, S9) ; correction
du roulis au degré près ; seuil de `visibility` ; `preview.targetRotation` et les pliables ; réseau et
file hors ligne (SCRUM-53, S7) ; changement du contrat de télémétrie ; base locale ; injection de
dépendances ; montée de version de la chaîne d'outils.

### Résultats de la séance du 17/12/2026 (sprint S7)

Honor 400 (DNY-NX9), **Android 17, API 37**, appareil physique, binaire du commit `dc58657`. **Un
seul opérateur** a mené la séance, caméra arrière, en se plaçant lui-même dans le cadre à 2 mètres —
lumière naturelle du matin, volets ouverts. La fiche complète, les journaux et la capture d'écran
vivent **hors du dépôt**.

#### Verdicts

| # | Scénario | Verdict |
|---|---|---|
| 1 | Portrait et paysage, rotation auto active, arrière puis frontale | **OK** |
| 2 | Rotation auto coupée, quart de tour dans les deux sens, arrière puis frontale | **OK** sur les 4 cas |
| 3 | Tête en bas en portrait | **OK** |
| 4 | Demi-tour paysage → paysage inversé, 4 cycles | **OK** |
| 5 | Demi-tour d'affichage forcé, téléphone immobile | **OK** |
| 6 | Hystérésis, téléphone tenu à la main | **non concluant** |
| 6 bis | Hystérésis, téléphone calé, enregistrement en cours | **OK** |
| 7 | Fin de série sur rotation d'analyse, 3 essais | **OK partiel** |
| 7 bis | Demi-tour d'affichage pendant un enregistrement | **OK** |
| 8 | Débit sur 2 minutes, appareil tiède | **non concluant** le 17/12 |
| 8 | Débit sur 10 minutes, appareil froid | **OK** à la reprise du 23/12 |

#### Ce que la séance a prouvé

**Le signe de la compensation et l'ordre miroir → rotation.** Scénario 2, quatre cas : arrière et
frontale, un quart de tour dans chaque sens, affichage verrouillé. Une erreur de signe aurait donné
un sens juste et l'autre faux de 180° ; un ordre miroir/rotation inversé aurait donné un squelette
tête-bêche, en frontale et à un quart de tour seulement. Les quatre cas sont posés sur le corps.

```
10:06:16.282 Orientation physique 298° : analyse en  90°, écart d'affichage  90°   arrière
10:07:28.672 Orientation physique  64° : analyse en 270°, écart d'affichage 270°   arrière
10:08:28.678 Orientation physique  64° : analyse en 270°, écart d'affichage 270°   frontale
10:09:16.075 Orientation physique 286° : analyse en  90°, écart d'affichage  90°   frontale
```

Et ce scénario a bien emprunté le chemin qu'il prétend : **2 liaisons sur tout le scénario**, celle du
démarrage et une bascule d'objectif volontaire. Aucune rotation n'a recréé l'activité. **La
démonstration tirée des sources de CameraX est donc vérifiée sur l'appareil**, ce que les tests JVM ne
pouvaient pas rendre seuls : ils figent le calcul tel qu'il est démontré, pas le fait que
`PreviewView` mirroite réellement « autour de la direction droite de l'image de sortie ».

**Le demi-tour.** Scénario 3 : `analyse 180°, écart 180°`, affichage resté `ROTATION_0`, conforme à la
formule `180 − rotation d'affichage`. La description de l'opérateur contredisait le journal ; la
contradiction a été levée par trois preuves supplémentaires — écart arithmétique, absence de liaison,
`dumpsys window displays → mRotation=0` — et par une capture d'écran de 1264 × 2736 montrant un tampon
portrait, une image de caméra retournée de 180° et le squelette posé sur le corps.

**La transition, et c'est le chiffre que le plan ne pouvait pas estimer.** Scénario 4, quatre
demi-tours : l'affichage traîne derrière l'orientation physique de **337, 435, 369 et 462 ms**.
Pendant tout ce temps l'écart vaut 180° et **seul l'overlay** tient le squelette sur le corps. Aucun
squelette à l'envers, ni pendant ni après : la fenêtre d'une trame de la limite connue n° 2 n'a jamais
été visible.

**La compensation isolée.** Scénario 5 : deux rotations d'affichage forcées, **0 ligne d'orientation**,
0 liaison. L'analyse n'a pas bougé d'un degré.

**Les deux moitiés de la décision sur les discontinuités.** Rotation d'analyse → série terminée en 730
à 800 ms, fichier écrit, **aucune liaison**, dans les trois essais. Rotation d'affichage seule → série
**intacte** : au scénario 7 bis, le demi-tour forcé de `10:59:53.725` tombe 13,8 s après le début de la
série (`startedAt` 10:59:39.973) et 33,6 s avant sa fin (`endedAt` 11:00:27.332).

#### Scénario 6 — non concluant, et le critère change

Deux essais : **37 lignes d'orientation en 71 s**, puis **4 lignes en 30 s** après une consigne
resserrée, contre un critère qui en tolérait deux ou trois. **Les deux essais sont conservés ici parce
qu'ils ne mesurent pas ce que le scénario annonçait** : les angles lus couvrent 26° à 351°, avec des
inclinaisons opposées — 61° et 299° — soit 80 à 100° d'amplitude réelle. Une zone collante de 120° ne
peut pas, par construction, absorber une oscillation de cette taille, et ce n'est pas ce qu'on lui
demande.

**Le critère de l'hystérésis devient donc le scénario 6 bis** : téléphone calé, inclinaison d'usage,
une personne faisant des squats à côté. Résultat : **0 bascule pendant les 43 secondes de la série**,
la seule bascule de ce scénario étant 57 secondes antérieure à son début. C'est le cas d'usage du
produit, et c'est lui qui juge.

Ce que les deux essais ont révélé en revanche, et qui compte, est la **limite connue n° 3**.

#### Scénario 7 — ce qu'il prouve, et ce qu'il ne prouve pas

**Prouvé, trois essais sur trois** : une rotation de l'analyse termine la série et fait écrire son
fichier, **sans aucune liaison caméra**. `onCameraUnbound` est hors de cause, et le piège du 17/11 est
évité.

| essai | orientation | série écrite | délai |
|---|---|---|---|
| quart de tour | `10:45:07.658` | `10:45:08.388`, 200 images | 730 ms |
| demi-tour | `10:48:10.745` | `10:48:11.544`, 284 images | 800 ms |
| paysage → paysage inversé | `10:56:33.180` | `10:56:33.975`, 200 images | 795 ms |

**Non prouvé, et c'est un trou assumé** : que ce soit `onAnalysisRotationChanged` qui agisse, plutôt
que la **règle de taille du `SeriesRecorder`**, antérieure à ce ticket. Les trois essais passent par un
changement de taille de l'image redressée — `0° → 270°` et `90° → 180°` échangent tous deux 480x640 et
640x480 — que la règle de taille suffit à détecter. Le cas que SCRUM-113 existe pour couvrir, un
changement d'analyse de 180° **sans** changement de taille, n'a donc pas été isolé.

Il paraît inatteignable à la main sur cet appareil : le capteur échantillonne à au moins 10 Hz — deux
lectures séparées de 100 ms dans le troisième essai — un demi-tour à la main dure 300 à 500 ms, et les
deux chemins possibles, par le portrait ou par le portrait inversé, changent tous deux la taille.

Restent deux demi-preuves, écrites comme telles :

1. le rappel **se déclenche bien** sur un vrai changement de 180° sans changement de taille : la
   transition `270° → 90°` a eu lieu à `10:54:34.729 → .732`, mais aucun enregistrement ne tournait ;
2. l'arrêt de la série est **le même appel** pour un quart de tour et pour un demi-tour —
   `onAnalysisRotationChanged` ne distingue pas les deux cas — et il est prouvé pour le quart de tour.

#### Scénario 8 — non concluant, mesure à refaire

`w0_med_fps = 26,52`, minimum 25,13, 26 fenêtres, latence médiane 31,5 à 35,7 ms, `recv/sensor ≈ 0,87`,
contre **30,00 / 18,36 / 119 fenêtres / 24,3 ms / 1,000** pour le scénario 1 de la séance des 27 et
30/11/2026. Le critère n'est pas tenu.

**La mesure n'est pas comparable** : l'appareil est parti à `Thermal Status: 0` mais avec le CPU à
39,6 °C, après une heure de caméra et 27 minutes de repos seulement, et il a atteint `MODERATE` en
2 min 30 là où la référence y mettait 10 minutes. Aucune anomalie de notre code — `drop_gate`,
`drop_other` et `fail` à **0 sur les 26 fenêtres** — et les images manquantes ne sont pas jetées par
nous : la latence d'inférence, 32 ms, atteint la période d'image de 33,3 ms, et CameraX cesse alors de
livrer, ce qui est le comportement attendu de `STRATEGY_KEEP_ONLY_LATEST`.

**Refait le 23/12 sur appareil froid : voir la sous-section suivante.**

#### Scénario 8, reprise du 23/12/2026 — appareil froid : **non-régression établie**

La mesure du 17/12 était inexploitable, l'appareil ayant enchaîné une heure de caméra. Reprise le
23/12 après une nuit de repos, même binaire `dc58657`, protocole du scénario 1 de
`docs/plan-s5.md` : caméra arrière, portrait, personne cadrée, sans enregistrement, 10 minutes,
30 premières secondes exclues.

État avant lancement : `Thermal Status: 0`, CPU0 à CPU3 entre **37,2 et 38,0 °C**, CPU4 à CPU7 entre
36,0 et 36,8 °C, GPU 35,1 et 35,5 °C, batterie **33,0 °C** à 88 %. Le téléphone **charge** —
`AC powered: true` — ce qui est inhérent au protocole puisque `adb` passe par l'USB, et vaut donc
aussi pour la séance de référence. La capture de journal a été vérifiée vivante à mi-parcours et à
la fin, après l'incident du 17/12.

Dernière ligne, en entier :

```
12-23 10:09:23.571 I BvThroughput: phase=mesure t=688.7 win_ms=5012.6 sensor=150 recv=147
  drop_gate=0 drop_other=0 inf=147 fail=0 fps=29.33 lat_n=147 lat_med_ms=26.2 lat_p95_ms=48.7
  dt_min_ms=33.3 fdur_ms=33.3 expo_ms=10.0 ae=7-30 thermal=MODERATE rec=0 w0_med_fps=29.28
  w0_min_fps=21.55 w0_n=131 w1_med_fps=0.00 w1_min_fps=0.00 w1_n=0
```

Progression, une fenêtre sur seize :

```
t= 36.8  sensor=150 recv=143  fps=28.46  lat_med=29.6 ms  NONE
t=117.0  sensor=150 recv=150  fps=29.91  lat_med=24.4 ms  NONE
t=197.3  sensor=150 recv=145  fps=28.87  lat_med=25.2 ms  NONE
t=277.5  sensor=151 recv=146  fps=29.18  lat_med=24.5 ms  NONE
t=357.7  sensor=150 recv=150  fps=29.94  lat_med=25.1 ms  LIGHT
t=437.9  sensor=149 recv=146  fps=29.20  lat_med=23.3 ms  LIGHT
t=518.2  sensor=150 recv=146  fps=29.15  lat_med=27.4 ms  LIGHT
t=598.4  sensor=151 recv=136  fps=27.01  lat_med=31.7 ms  LIGHT
t=678.6  sensor=149 recv=144  fps=28.73  lat_med=26.6 ms  MODERATE
```

Comparaison avec la référence, `docs/plan-s5.md` ligne 618 — séance des 27 et 30/11/2026,
scénario 1 : `| 1 — capture seule, Android 17 | 30,00 | 18,36 | 119 | 24,3 ms | 40,1 ms | 1,000 |
NONE → MODERATE |`.

| | 23/12, `dc58657` | référence S5 |
|---|---|---|
| **médiane `w0_med_fps`** | **29,28** | **30,00** |
| minimum `w0_min_fps` | 21,55 | 18,36 |
| latence médiane | 26,2 ms | 24,3 ms |
| latence p95 | 48,7 ms | 40,1 ms |
| `recv/sensor` médian | 0,980 | 1,000 |
| fenêtres de mesure | 131 | 119 |
| thermique | `NONE` → `MODERATE` | `NONE` → `MODERATE` |

**Médiane 29,28, donc ≥ 28 : la non-régression de débit est établie.** L'écart à la référence tombe
à 0,72 image par seconde, contre 3,48 le 17/12, et les deux runs partagent enfin la même courbe
thermique — `NONE` jusqu'à t≈350, `LIGHT` ensuite, `MODERATE` en toute fin, là où la mesure du 17/12
atteignait `MODERATE` en 2 min 30.

**Aucune anomalie** : `drop_gate`, `drop_other` et `fail` à **0 sur les 136 fenêtres** du fichier.

Trois fenêtres descendent sous 24 images/s, groupées en fin de run. Par le critère d'imputation de
`docs/plan-s5.md`, elles reviennent toutes à la chaîne — le plafond que la caméra imposait y
dépassait 24 :

```
t=573.3  sensor=139 recv=108  fps=21.55  plafond caméra 27,7  LIGHT
t=578.3  sensor=147 recv=121  fps=23.93  plafond caméra 29,1  LIGHT
t=593.4  sensor=142 recv=119  fps=23.71  plafond caméra 28,3  LIGHT
```

Soit **3 sur 136, 2,2 %**, contre 15 sur 358, 4,2 %, à la séance de référence. Le second critère du
S5 — « aucune fenêtre sous 24 » — reste donc non atteint, mais il l'était déjà avant ce ticket et le
taux ne s'est pas dégradé. Ce point appartient au S5, pas à SCRUM-113.

**Un écart non expliqué, signalé pour ne pas le perdre** : le fichier porte **136** lignes
`phase=mesure` alors que l'agrégat de la dernière ligne annonce `w0_n=131`. Les cinq de différence
ne changent aucune conclusion, et l'origine n'a pas été cherchée.

#### Écarts au protocole

Deux tiennent à l'outillage de la séance, pas au produit : la capture de journal en direct est morte
en cours de scénario 6 bis — contenu intégralement récupéré depuis le tampon de 16 Mio de l'appareil,
méthode changée ensuite pour un vidage après coup — et une capture d'écran a été corrompue par la
redirection PowerShell, refaite par `adb shell screencap` puis `adb pull`.

Trois tiennent au déroulé : une bascule d'objectif involontaire au lancement du scénario 1, une sortie
accidentelle de l'application pendant le deuxième essai du scénario 7 — seul le dernier enregistrement
est retenu — et le scénario 6 refait une fois avec une consigne resserrée.

Un dernier tient à l'appareil : **`user_rotation` a été réécrit par le système** entre deux relevés,
posé à 1 à 10:20:39 et relu à 0 à 10:26:58 sans action de notre part. Le verrou d'affichage a donc été
revérifié avant chaque scénario qui en dépend.
