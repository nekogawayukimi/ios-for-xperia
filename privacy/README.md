# Confidentialité (`:privacy`, `fr.librexperia.privacy`)

Analyse et bloque le pistage de Google (publicité, mesure d'audience, marketing,
rapports de plantage) sur tout le téléphone, **sans root**, sans casser le Play Store,
Maps, Gmail, Drive, YouTube ni les notifications.

## Fonctionnement

- **VPN local DNS seulement** (`VpnService`) : seule l'adresse du DNS virtuel
  `10.111.222.2` est routée dans le tunnel ; le reste du trafic va directement au
  Wi-Fi ou au réseau mobile, sans passer par l'app. Aucun serveur distant.
- Chaque requête DNS est confrontée aux listes. Domaine de pistage : réponse
  `0.0.0.0` / `::` (la connexion échoue aussitôt). Sinon : transmise au DNS du réseau
  (box, opérateur) par un socket protégé ; Quad9 en secours si le réseau n'en annonce aucun.
- Règle la plus précise gagnante : `analytics.google.com` (pistage) l'emporte sur
  `google.com` (protégé), `beacons.gvt2.com` sur `gvt2.com`. Les règles de
  l'utilisateur passent avant les listes.
- `setMetered(false)` + réseaux sous-jacents suivis : le Play Store ne croit pas être
  sur un réseau limité.
- Cache DNS local respectant les durées de vie (plafond 1 h, 2 000 entrées), vidé à
  chaque changement de règles ou de réseau.
- Choix du serveur DNS pour les requêtes autorisées : DNS du réseau (défaut), Quad9
  ou Cloudflare.
- Pause de 5 minutes (app, notification, tuile), apps exclues du filtrage
  (`addDisallowedApplication`), tuile des réglages rapides.
- Compatible « VPN permanent » d'Android et relance au démarrage. Alerte si
  « Bloquer les connexions sans VPN » est activé (ce filtre ne transporte que le DNS).

## Catégories

| Catégorie | Par défaut | Exemples |
| --- | --- | --- |
| Publicité | oui | doubleclick.net, googlesyndication.com, googleadservices.com, admob.com, imasdk.googleapis.com |
| Mesure d'audience et télémétrie | oui | google-analytics.com, app-measurement.com (Firebase Analytics), firebaselogging-pa.googleapis.com |
| Marketing et promotions | oui | googletagmanager.com, googleoptimize.com, growth-pa.googleapis.com |
| Rapports de plantage | oui | crashlytics.com, crashlyticsreports-pa.googleapis.com |
| Mode strict | non | firebaselogging.googleapis.com, mobilenetworkscoring-pa.googleapis.com, beacons*.gvt2.com, clientservices.googleapis.com, dns.google |

Sources : liste « Android Enterprise network requirements » de Google (services à
laisser passer), liste pihole-antitelemetry et étude de D. Leith (TCD) pour la
télémétrie et les risques de casse.

## Écrans

Tableau de bord (état, pause, compteurs, répartition par catégorie, domaines les plus
bloqués, test du blocage), journal des 500 dernières requêtes (en mémoire seulement,
filtre et recherche), règles personnelles, apps exclues, serveur DNS, services
protégés, export/import JSON des règles, raccourcis vers les réglages Google (ID publicitaire, utilisation et
diagnostics, localisation, Mon Centre publicitaire, commandes de l'activité, Check-up
Confidentialité).

## Limites connues

- Les journaux envoyés aux serveurs Google indispensables (`play.googleapis.com/log`,
  `www.googleapis.com/experimentsandconfigs`, `android.clients.google.com/checkin`)
  ne peuvent pas être séparés du service au niveau DNS : ils restent permis.
- Les publicités YouTube viennent des mêmes serveurs que les vidéos.
- Les liens « Sponsorisé » des résultats Google ne s'ouvrent plus (googleadservices.com).
- Un « DNS privé » imposé (nom d'hôte) et les apps à DNS chiffré propre contournent
  le filtrage ; l'app prévient pour le DNS privé.
- Un seul VPN actif à la fois sur Android.
- DNS sur TCP non pris en charge : une réponse tronquée (plus de 1 232 octets, rare)
  n'est pas relayée en TCP.
