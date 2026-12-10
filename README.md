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
| `:phone` | `libre-xperia-phone` | App d'appel par défaut (rôles DIALER et filtrage d'appels) | ✅ v0.1 |
| `:contacts` | `libre-xperia-contacts` | Contacts | à venir |
| `:messages` | `libre-xperia-messages` | App SMS/MMS par défaut (rôle SMS) | ✅ v0.1 |
| `:weather` | `libre-xperia-weather` | Météo (Open-Meteo) + widgets | à venir |
| `:calculator` | `libre-xperia-calculator` | Calculatrice (standard en portrait, scientifique en paysage) + widget 2 × 2 | ✅ v0.1 |
| `:clock` | `libre-xperia-clock` | Horloge, alarmes, chrono, minuteurs + widgets | ✅ v0.1 |
| `:calendar` | `libre-xperia-calendar` | Agenda (CalendarContract) + widgets | ✅ |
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

## Horloge (v0.1)

- Quatre onglets dans une barre flottante en verre : Horloges, Alarmes, Chrono, Minuteurs.
- Alarmes exactes (`setAlarmClock`, `USE_EXACT_ALARM`), répétition par jour, libellé,
  sonnerie du téléphone, vibration, répétition (5 à 15 min), alarme « Réveil » en tête.
  Sonnerie sur le flux alarme avec volume progressif, écran plein page même verrouillé,
  touches de volume = Répéter, arrêt automatique et notification « Alarme manquée ».
  Reprogrammation au redémarrage, à la mise à jour et au changement d'heure ou de fuseau.
- Chrono : tours (meilleur en vert, plus lent en rouge), cadran analogique en balayant,
  notification avec Tour/Arrêter, reprise après redémarrage du téléphone.
- Minuteurs : plusieurs à la fois, +1 min, préréglages récents, notification à rebours.
- Horloges du monde : noms de villes en français (données ICU d'Android), décalage horaire.
- Intentions Android standard (`SET_ALARM`, `SET_TIMER`, `SHOW_ALARMS`…) : le bouton
  Minuteur du Centre de contrôle et les assistants ouvrent l'Horloge.
- Widgets : cadran analogique 2×2, 4 villes 4×2, heure et date, chrono, minuteur,
  prochaine alarme. Les aiguilles et les compteurs sont animés par Android.
- Balayer vers la gauche pour supprimer (alarmes, minuteurs, récents, villes).
- « Ignorer la prochaine » pour une alarme répétée, notification « Alarme à venir »
  une heure avant avec « Ignorer », rappel de l'heure du coucher pour l'alarme Réveil.
- Volume des alarmes réglable dans l'app ; une alarme à volume nul sonne à mi-volume.
- Tests sur Android simulé (Robolectric) : programmation système, sonnerie et
  répétition, minuteurs, chrono, intentions, redémarrage, widgets et écrans.

## Téléphone (v0.1)

- Onglets flottants en verre : Favoris, Récents, Contacts, Clavier, Messagerie.
- Récents : Tous / Manqués, manqués en rouge, regroupement, bouton « i » (historique,
  message, fiche, blocage), balayer pour supprimer.
- Clavier : touches rondes de 80 dp avec lettres, suggestion de contact (numéro ou T9),
  appui long sur 0 pour « + » et sur 1 pour la messagerie, codes opérateur (*#21#…).
- Écran d'appel (au-dessus du verrouillage) : entrant (glisser pour répondre si verrouillé),
  en cours (haut-parleur ou sortie audio, silence, ajouter, clavier DTMF, transférer),
  boutons « Me rappeler », « Message » et « Renvoyer » vers le numéro de renvoi rapide
  (Call.deflect, sinon refus pour déclencher le renvoi « si occupé »).
- Double appel : Refuser, Raccrocher et répondre, Attente et répondre ; puis Permuter et
  Fusionner. Transfert d'un appel décroché : direct ou « parler d'abord », si l'opérateur
  l'accepte (capacités Telecom), sinon bouton grisé avec explication.
- Choix de la SIM à chaque appel (ou SIM par défaut), capteur de proximité.
- Blocage : liste ARCEP du démarchage, séries « commence par », « contient » et plages
  (+33, 0033 et 0 normalisés), numéros masqués, numéros un par un (liste d'Android),
  journal des appels bloqués. Les contacts ne sont jamais bloqués. Option SMS exposée à
  l'app Messages par le fournisseur `content://fr.librexperia.phone.blocking/check?number=…`
  (permission de signature `fr.librexperia.permission.READ_BLOCK_RULES`).
- Renvoi d'appel par SIM via les codes GSM (**21*, **67*, **61* avec délai, **62*, ##002#,
  vérification *#..#), double appel *43#, repli vers les réglages d'appel d'Android.
- Sonnerie générale et sonneries par contact (jouées par Android), réponses par message.
- Appels vidéo opérateur (ViLTE) : passage en vidéo, réponse en audio seul, aperçu caméra,
  caméra avant/arrière, retour en audio. Conférence : liste des participants, « Privé », « Fin ».
- Recherche et « Effacer tout » dans Récents ; détail : vidéo, copier, partager, favori,
  ligne préférée par numéro. Clavier : pause (appui long *), attente (appui long #), coller.
- Accessibilité et confidentialité : annonce vocale des appels (toujours ou avec casque),
  réponse automatique, silence pour les appels inconnus, masquer mon numéro (#31#),
  accès aux réglages RTT/ATS d'Android. Raccourcis « Réglages » et « Clavier » sur l'icône.

## Messages (v0.1)

- App SMS et MMS par défaut (rôle SMS d'Android) : réception, envoi, accusés « Envoyé /
  Distribué », nouvel essai en cas d'échec, double SIM (choix par conversation).
- Liste : pastille bleue des non-lus, aperçu sur deux lignes, conversations épinglées,
  filtres (connus, inconnus, non lus), recherche et « Nouveau message » flottants,
  mode Modifier (tout lire, supprimer).
- Conversation : bulles vertes à droite, grises à gauche, horodatage groupé, liens et
  numéros cliquables, photos et vidéos, groupes MMS, copie du code de vérification.
- MMS : codage et décodage des PDU dans l'app (`mms/Pdu.kt`), photos recompressées pour
  tenir dans la limite de l'opérateur, téléchargement par le service MMS d'Android.
- Notifications : réponse rapide, « Marquer comme lu », « Copier le code » ; réponse
  par message à un appel refusé ; sauvegarde et restauration des SMS en JSON.
- RCS : pas d'API pour les apps tierces sur Android 14. La couche d'envoi
  (`transport/`) choisit entre RCS, SMS et MMS ; `RcsTransport` est l'emplacement
  prévu pour brancher le RCS le jour où Android l'ouvrira.

## Agenda

- Lit et écrit les agendas déjà synchronisés sur le téléphone (Google, Exchange) et les
  agendas locaux, via `CalendarContract` (autorisations READ/WRITE_CALENDAR).
- Vues année, mois (points ou titres des événements), semaine et jour (grille horaire
  zoomable en pinçant, ligne de l'heure actuelle, appui long pour créer, appui long puis
  glisser pour déplacer un événement par pas de 15 min), liste « À venir » avec
  recherche, invitations à accepter, refuser ou « peut-être ».
- Création et modification : lieu, toute la journée, début et fin, répétition
  (préréglages ou personnalisée : tous les N jours/semaines/mois/ans, jours de la
  semaine, « le 2e jeudi du mois », fin à une date ou après N fois), agenda, invités
  (suggestions depuis les contacts, facultatif), disponibilité, deux alertes, notes ;
  pour un événement répété, cette occurrence seulement ou toute la série.
- Partager un événement en `.ics`, le dupliquer, importer un fichier `.ics` (un ou
  plusieurs événements).
- Agendas masquables ; agendas locaux à créer, renommer, recolorer ou supprimer ;
  semaine commençant le lundi ou le dimanche ; durée et alertes par défaut ; numéros de
  semaine ; événements refusés affichés ou non.
- Widgets 2×2, 4×2 et 4×4 (date du jour et prochains événements).
- Rappels en notification facultatifs (désactivés par défaut pour ne pas doubler
  ceux de Google Agenda).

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
