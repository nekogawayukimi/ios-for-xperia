package fr.librexperia.privacy.filter

/**
 * Catégories de pistage filtrées par l'app. [defaultOn] : état à la première ouverture.
 *
 * Sources (vérifiées en décembre 2026) : liste « Android Enterprise network requirements »
 * de Google pour les services indispensables, liste pihole-antitelemetry (MoralCode) et
 * l'étude de D. Leith (Trinity College Dublin) pour les domaines de télémétrie et leur
 * niveau de risque de casse.
 */
enum class TrackerCategory(val label: String, val description: String, val defaultOn: Boolean) {
    Ads(
        "Publicité",
        "Régies et mesure publicitaire (DoubleClick, AdMob, AdSense, Ad Manager). " +
            "Les liens « Sponsorisé » des résultats Google ne s'ouvrent plus.",
        true,
    ),
    Analytics(
        "Mesure d'audience et télémétrie",
        "Google Analytics et Firebase Analytics intégrés aux apps : écrans vus, " +
            "durée d'utilisation, identifiants d'installation.",
        true,
    ),
    Marketing(
        "Marketing et promotions",
        "Balises marketing (Tag Manager), tests A/B publicitaires, promotions " +
            "poussées dans les apps Google.",
        true,
    ),
    CrashReports(
        "Rapports de plantage",
        "Crashlytics : modèle, état du téléphone et contexte envoyés à chaque plantage. " +
            "Les développeurs des apps ne reçoivent plus vos rapports.",
        true,
    ),
    Strict(
        "Mode strict",
        "Journaux système de Google (Firebase Logging, qualité Wi-Fi, fiabilité réseau, " +
            "variantes de Chrome) et DNS chiffré dns.google qui contourne le filtrage. " +
            "Peut gêner certaines fonctions : à désactiver en cas de souci.",
        false,
    ),
}

/** Règle de filtrage : [domain] et tous ses sous-domaines. */
data class BlockRule(val domain: String, val category: TrackerCategory)

object DomainLists {

    /** Domaines de pistage bloqués, par catégorie. Un domaine couvre ses sous-domaines. */
    val blockRules: List<BlockRule> = buildList {
        fun add(c: TrackerCategory, vararg d: String) = d.forEach { add(BlockRule(it, c)) }

        add(
            TrackerCategory.Ads,
            "doubleclick.net", // googleads.g., ad., stats.g., pubads.g., securepubads.g. …
            "googleadservices.com",
            "googlesyndication.com", // pagead2., tpc., ade. …
            "googletagservices.com",
            "adservice.google.com",
            "admob.com",
            "2mdn.net",
            "imasdk.googleapis.com", // publicités vidéo intégrées aux apps
            "pagead-googlehosted.l.google.com",
            "partnerad.l.doubleclick.net",
        )
        add(
            TrackerCategory.Analytics,
            "google-analytics.com", // ssl., region1., www. …
            "analytics.google.com",
            "app-measurement.com", // Firebase Analytics (dont region1.app-measurement.com du Play Store)
            "app-analytics-services.com",
            "app-analytics-services-att.com",
            "firebaselogging-pa.googleapis.com",
        )
        add(
            TrackerCategory.Marketing,
            "googletagmanager.com",
            "googleoptimize.com",
            "growth-pa.googleapis.com", // promotions des apps Google (Docs, Messages…)
        )
        add(
            TrackerCategory.CrashReports,
            "crashlytics.com", // firebase-settings., settings., reports. …
            "crashlyticsreports-pa.googleapis.com",
        )
        add(
            TrackerCategory.Strict,
            "firebaselogging.googleapis.com",
            "mobilenetworkscoring-pa.googleapis.com",
            "clientservices.googleapis.com",
            "beacons.gvt2.com",
            "beacons2.gvt2.com",
            "beacons3.gvt2.com",
            "beacons4.gvt2.com",
            "beacons5.gvt2.com",
            "beacons.gcp.gvt2.com",
            "dns.google", // DNS chiffré de Google codé en dur dans certaines apps : contourne le filtrage
        )
    }

    /**
     * Services Google utiles, jamais bloqués par les listes (une règle de blocage plus précise,
     * ex. analytics.google.com, l'emporte sur google.com). Couvre Play Store et ses
     * téléchargements, comptes, notifications push, Maps, Gmail, Drive, Photos, YouTube,
     * contrôles de connectivité, heure et Navigation sécurisée.
     */
    val protectedDomains: List<String> = listOf(
        // Compte, Play Store, Play Services
        "google.com", "www.google.com", "accounts.google.com", "myaccount.google.com",
        "android.clients.google.com", "clients.google.com",
        "clients1.google.com", "clients2.google.com", "clients3.google.com",
        "clients4.google.com", "clients5.google.com", "clients6.google.com",
        "play.google.com", "play.googleapis.com", "play-fe.googleapis.com",
        "www.googleapis.com", "android.googleapis.com", "android.apis.google.com",
        "device-provisioning.googleapis.com", "digitalassetlinks.googleapis.com",
        "update.googleapis.com", "dl.google.com", "dl-ssl.google.com",
        "gvt1.com", "gvt2.com", "gvt3.com", "gstatic.com", "ggpht.com", "googleusercontent.com",
        // Notifications push (FCM)
        "fcm.googleapis.com", "fcm-xmpp.googleapis.com", "gcm-http.googleapis.com",
        "gcm-xmpp.googleapis.com", "firebaseinstallations.googleapis.com",
        "mtalk.google.com", "mtalk4.google.com",
        "alt1-mtalk.google.com", "alt2-mtalk.google.com", "alt3-mtalk.google.com",
        "alt4-mtalk.google.com", "alt5-mtalk.google.com", "alt6-mtalk.google.com",
        "alt7-mtalk.google.com", "alt8-mtalk.google.com",
        // Réseau et sécurité
        "connectivitycheck.gstatic.com", "connectivitycheck.android.com", "time.google.com",
        "safebrowsing.googleapis.com", "android-safebrowsing.google.com", "safebrowsing.google.com",
        "pki.goog", "pki.google.com",
        // Apps utiles
        "maps.google.com", "maps.googleapis.com", "maps.gstatic.com",
        "mail.google.com", "inbox.google.com", "gmail.googleapis.com",
        "drive.google.com", "docs.google.com", "drive.googleapis.com", "docs.googleapis.com",
        "photos.google.com", "photos.googleapis.com", "photoslibrary.googleapis.com",
        "calendar.google.com", "keep.google.com", "meet.google.com", "chat.google.com",
        "translate.googleapis.com", "fonts.googleapis.com",
        "youtube.com", "youtubei.googleapis.com", "googlevideo.com", "ytimg.com",
        // Pages de réglages de confidentialité ouvertes par l'app
        "myactivity.google.com", "myadcenter.google.com", "adssettings.google.com",
        "takeout.google.com", "policies.google.com",
    )

    /** Services utiles affichés dans l'app (« toujours autorisés »). */
    val protectedServicesSummary: List<Pair<String, String>> = listOf(
        "Play Store et mises à jour" to "play.google.com, android.clients.google.com, gvt1.com",
        "Compte Google" to "accounts.google.com",
        "Notifications push" to "fcm.googleapis.com, mtalk.google.com",
        "Maps" to "maps.googleapis.com, maps.gstatic.com",
        "Gmail" to "mail.google.com, gmail.googleapis.com",
        "Drive, Docs, Photos" to "drive.google.com, docs.google.com, photos.google.com",
        "YouTube" to "youtube.com, googlevideo.com, ytimg.com",
        "Agenda, Keep, Meet" to "calendar.google.com, keep.google.com, meet.google.com",
        "Réseau et sécurité" to "connectivitycheck.gstatic.com, time.google.com, safebrowsing",
    )
}
