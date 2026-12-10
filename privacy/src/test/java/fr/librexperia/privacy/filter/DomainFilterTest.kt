package fr.librexperia.privacy.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainFilterTest {
    private val f = DomainFilter()

    @Test fun bloqueLaPubliciteEtSesSousDomaines() {
        assertEquals(Verdict.Blocked, f.decide("googleads.g.doubleclick.net").verdict)
        assertEquals(TrackerCategory.Ads, f.decide("pagead2.googlesyndication.com").category)
        assertTrue(f.decide("WWW.GoogleAdServices.com.").blocked)
        assertTrue(f.decide("adservice.google.com").blocked)
    }

    @Test fun bloqueLaTelemetrie() {
        assertTrue(f.decide("region1.app-measurement.com").blocked)
        assertTrue(f.decide("ssl.google-analytics.com").blocked)
        assertTrue(f.decide("firebase-settings.crashlytics.com").blocked)
        // analytics.google.com est plus précis que google.com (protégé)
        assertTrue(f.decide("analytics.google.com").blocked)
    }

    @Test fun laisseLesServicesUtiles() {
        listOf(
            "play.googleapis.com", "android.clients.google.com", "accounts.google.com",
            "www.googleapis.com", "fcm.googleapis.com", "mtalk.google.com",
            "maps.googleapis.com", "mail.google.com", "drive.google.com",
            "r3---sn-abc.gvt1.com", "connectivitycheck.gstatic.com",
            "firebaseinstallations.googleapis.com", "www.google.com", "myadcenter.google.com",
        ).forEach { assertFalse(it, f.decide(it).blocked) }
        assertEquals(Verdict.Protected, f.decide("play-lh.googleusercontent.com").verdict)
    }

    @Test fun modeStrictDesactiveParDefaut() {
        assertFalse(f.decide("firebaselogging.googleapis.com").blocked)
        assertFalse(f.decide("beacons.gvt2.com").blocked)
        val strict = DomainFilter(enabled = TrackerCategory.entries.toSet())
        assertTrue(strict.decide("firebaselogging.googleapis.com").blocked)
        // beacons.gvt2.com est plus précis que gvt2.com (protégé)
        assertTrue(strict.decide("beacons.gvt2.com").blocked)
        assertFalse(strict.decide("r1---sn-x.gvt2.com").blocked)
        assertTrue(strict.decide("dns.google").blocked)
        assertFalse(f.decide("dns.google").blocked)
    }

    @Test fun categorieDesactivee() {
        val noAds = DomainFilter(enabled = setOf(TrackerCategory.Analytics))
        assertFalse(noAds.decide("doubleclick.net").blocked)
        assertTrue(noAds.decide("app-measurement.com").blocked)
    }

    @Test fun reglesUtilisateurPrioritaires() {
        val u = DomainFilter(userAllow = setOf("doubleclick.net"), userBlock = setOf("tracker.example.org", "youtube.com"))
        assertEquals(Verdict.UserAllowed, u.decide("googleads.g.doubleclick.net").verdict)
        assertEquals(Verdict.UserBlocked, u.decide("a.tracker.example.org").verdict)
        assertTrue(u.decide("www.youtube.com").blocked)
        val both = DomainFilter(userAllow = setOf("a.example.org"), userBlock = setOf("example.org"))
        assertFalse(both.decide("x.a.example.org").blocked)
        assertTrue(both.decide("b.example.org").blocked)
    }

    @Test fun suffixes() {
        assertEquals(listOf("a.b.com", "b.com", "com"), DomainFilter.suffixesOf("a.b.com"))
        assertEquals(emptyList<String>(), DomainFilter.suffixesOf(""))
    }

    @Test fun validation() {
        assertTrue(DomainFilter.isValidDomain("exemple.com"))
        assertTrue(DomainFilter.isValidDomain(" Sub.Exemple.COM "))
        assertFalse(DomainFilter.isValidDomain("exemple"))
        assertFalse(DomainFilter.isValidDomain("-a.com"))
        assertFalse(DomainFilter.isValidDomain("a..com"))
        assertFalse(DomainFilter.isValidDomain("http://a.com"))
    }

    @Test fun aucunDomaineEnDoubleEntreListes() {
        val blocked = DomainLists.blockRules.map { it.domain }
        assertEquals(blocked.size, blocked.toSet().size)
        assertTrue(blocked.none { it in DomainLists.protectedDomains })
    }
}
