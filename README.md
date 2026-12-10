# Libre Xperia

Launcher et apps Android au style visuel inspiré d'iOS 27, en mode sombre par défaut,
pour le **Sony Xperia 10 IV (XQ-CC54)** sous Android 14. Aucun asset, pictogramme,
police ou nom d'Apple n'est utilisé : icônes et pictogrammes sont dessinés pour le
projet, la police est Inter (SIL OFL).

Références : cahier des charges et maquettes du projet (artifacts claude.ai).

## Modules

| Module | APK | Rôle Android | État |
| --- | --- | --- | --- |
| `:core:design` | – | Système visuel « Libre Xperia » : couleurs, typographie Inter, verre, icônes au trait, ressorts | ✅ |
| `:core:data` | – | Réglages partagés (thème), évaluateur de calculs | ✅ |
| `:launcher` | `libre-xperia-launcher` | Accueil (rôle HOME) + couche d'écran de verrouillage | ✅ v0.1 |
| `:phone` | `libre-xperia-phone` | App d'appel par défaut (rôle DIALER) | à venir |
| `:contacts` | `libre-xperia-contacts` | Contacts | à venir |
| `:messages` | `libre-xperia-messages` | App SMS par défaut (rôle SMS) | à venir |
| `:weather` | `libre-xperia-weather` | Météo (Open-Meteo) + widgets | à venir |
| `:calculator` | `libre-xperia-calculator` | Calculatrice | à venir |
| `:clock` | `libre-xperia-clock` | Horloge, alarmes, chrono, minuteurs + widgets | à venir |
| `:calendar` | `libre-xperia-calendar` | Agenda (CalendarContract) + widgets | ✅ v0.1 |
| `:files` | `libre-xperia-files` | Fichiers | à venir |

Pile : Kotlin 2.2, Jetpack Compose, minSdk 31, targetSdk/compileSdk 36, arm64.

## Launcher (v0.1)

- Accueil en pages, grille 4 × 6 (ou 5 × 6), dossiers, pastilles de notification,
  bouton « Rechercher », dock de 4 apps en verre flottant.
- Vue widgets à gauche de la page 1 (agenda, batterie, horloge, média, suggestions).
- Bibliothèque d'apps après la dernière page : dossiers automatiques (Suggestions,
  Ajouts récents, catégories déclarées par les apps), liste A-Z avec index.
- Recherche (balayer vers le bas au milieu) : apps, contacts, réglages Android,
  calculs, assistant du téléphone (« Demander »), web.
- Centre de contrôle (coin haut droit ↓) et centre de notifications (coin haut gauche ↓).
- Mode édition (appui long) : icônes qui oscillent, badges « – », glisser-déposer
  avec réorganisation par ressorts, changement de page au bord, dock, création de
  dossier par superposition, feuille « Personnaliser » (rendu des icônes défaut,
  sombre, teinté, clair ; taille ; curseur de verre ; couleur de teinte).
- Animations : appui (90 %, rebond), ouverture depuis l'icône, cascade 118 % → 100 %
  au retour, pastilles en rebond. Remplacées par des fondus si « Supprimer les
  animations » est activé dans Android.
- Menu d'appui long : raccourcis de l'app, modifier l'accueil, partager, infos, supprimer.
- Réglages (pincer sur l'accueil) : grille, icônes, verre, fond d'écran (intégrés ou
  photo), mode sombre, gestes, moteur de recherche, autorisations, sauvegarde et
  restauration JSON.
- Écran de verrouillage (option) : couche au-dessus du verrouillage Android ;
  le code et l'empreinte restent ceux du système.

## Agenda (v0.1)

- Lit et écrit les agendas déjà synchronisés sur le téléphone (Google, Exchange) et les
  agendas locaux, via `CalendarContract` (autorisations READ/WRITE_CALENDAR).
- Vues année (zoom sur un mois), mois (points sous les jours chargés, jour courant en
  rouge, événements du jour choisi), semaine et jour (grille horaire, chevauchements en
  colonnes, ligne de l'heure actuelle, appui long pour créer), liste « À venir » avec
  recherche, invitations à accepter, refuser ou « peut-être ».
- Création et modification : lieu, toute la journée, début et fin (calendrier et roues),
  répétition (et fin de répétition), agenda, invités, deux alertes, notes. Pour un
  événement répété : modifier ou supprimer cette occurrence seulement, ou toute la série.
- Agendas : masquer un agenda (dans l'app et les widgets), créer un agenda local,
  agenda et alertes par défaut, numéros de semaine, thème sombre par défaut.
- Widgets 2×2, 4×2 et 4×4 (date du jour et prochains événements), redimensionnables.
- Ouvre les liens d'événements des autres apps (`content://com.android.calendar/...`)
  et répond aux demandes « Ajouter à l'agenda ».
- Rappels : notifications facultatives (désactivées par défaut pour ne pas doubler
  celles de Google Agenda).

## Télécharger les APK

Chaque push lance le workflow **Construire les APK** (onglet *Actions*) :

1. Ouvrir la dernière exécution réussie et télécharger l'artefact `libre-xperia-apk-N`
   (un zip contenant un APK par app).
2. Sur la branche `main`, les APK sont aussi publiés dans une version
   (onglet *Releases*, `build-N`), téléchargeable directement depuis le téléphone.

## Installer sur le Xperia 10 IV

1. Copier l'APK sur le téléphone (ou le télécharger depuis *Releases*).
2. L'ouvrir avec le gestionnaire de fichiers et autoriser « Installer des applis
   inconnues » pour ce gestionnaire. Ou : `adb install -r libre-xperia-launcher-*.apk`.
3. Au premier lancement, l'assistant guide les accès :
   - écran d'accueil par défaut ;
   - **paramètres restreints** (Android 13+, APK installé hors store) :
     Réglages › Applis › Libre Xperia › ⋮ › *Autoriser les paramètres restreints*,
     sans quoi l'accès aux notifications reste grisé ;
   - accès aux notifications ;
   - écran de verrouillage (option) : affichage par-dessus les autres apps.
4. Revenir au launcher Xperia : Réglages › Applis › Applis par défaut ›
   Appli d'écran d'accueil.

Les mises à jour s'installent par-dessus (même clé de signature, numéro de version
croissant), sans perdre la disposition.

## Signature

- Par défaut, les APK sont signés avec la clé de **développement** publique du dépôt
  (`keystore/libre-xperia-dev.jks`, mot de passe `libre-xperia-dev-public`) : pratique pour les
  essais, mais n'importe qui peut signer avec. Ne pas l'utiliser pour une diffusion.
- Pour une clé de release privée, ajouter dans les secrets GitHub du dépôt :
  `LIBRE_XPERIA_KEYSTORE_BASE64` (fichier .jks encodé en base64), `LIBRE_XPERIA_KEYSTORE_PASSWORD`,
  `LIBRE_XPERIA_KEY_ALIAS`, `LIBRE_XPERIA_KEY_PASSWORD`. Attention : passer d'une clé à l'autre
  oblige à désinstaller les apps une fois.

## Construire en local

```bash
./gradlew testDebugUnitTest assembleRelease
```

JDK 17+ et SDK Android (plateforme 36) requis.

## Limites connues (Android 14, sans root)

- L'écran Récents, la barre d'état et le volet système restent ceux de Sony.
- L'animation exacte d'ouverture d'app est réservée au launcher système ; Libre Xperia
  utilise une ouverture depuis les bornes de l'icône, très proche.
- Wi-Fi, données et mode avion ouvrent les panneaux Android (une app ne peut pas
  les changer elle-même).
- Le flou du verre utilise une copie floutée pré-calculée du fond d'écran.
