package com.smikkelvriend.inbox

import com.smikkelvriend.inbox.data.Dedup
import com.smikkelvriend.inbox.data.Source
import com.smikkelvriend.inbox.listen.Parser
import com.smikkelvriend.inbox.ui.Format
import com.smikkelvriend.inbox.update.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PureTest {
    @Test fun versions() {
        assertTrue(Versions.isNewer("v1.2.10", "1.2.9"))
        assertTrue(Versions.isNewer("v0.2.0", "0.1.9"))
        assertTrue(Versions.isNewer("1.0", "0.9.9"))
        assertFalse(Versions.isNewer("v1.0.0", "1.0.0"))
        assertFalse(Versions.isNewer("v0.9.0", "1.0.0"))
        assertFalse(Versions.isNewer("nightly", "1.0.0"))
        assertFalse(Versions.isNewer("", "1.0.0"))
        assertTrue(Versions.isNewer("v1.0.1", "1.0.0-debug"))
    }

    @Test fun sources() {
        assertEquals(Source.WHATSAPP, Source.of("com.whatsapp", null))
        assertEquals(Source.WHATSAPP, Source.of("com.whatsapp.w4b", null))
        assertEquals(Source.INSTAGRAM, Source.of("com.instagram.android", null))
        assertEquals(Source.FACEBOOK, Source.of("com.facebook.orca", null))
        assertEquals(Source.SIGNAL, Source.of("org.thoughtcrime.securesms", null))
        // Signal blijft Signal, ook als het de standaard-sms-app is.
        assertEquals(Source.SIGNAL, Source.of("org.thoughtcrime.securesms", "org.thoughtcrime.securesms"))
        assertEquals(Source.SMS, Source.of("com.google.android.apps.messaging", null))
        assertEquals(Source.SMS, Source.of("com.example.mysms", "com.example.mysms"))
        assertEquals(null, Source.of("com.spotify.music", "com.google.android.apps.messaging"))
    }

    @Test fun dedupKeys() {
        val a = Dedup.key("c", "Jan", 1000, "hoi")
        assertEquals(a, Dedup.key("c", "Jan", 1000, "hoi"))
        assertNotEquals(a, Dedup.key("c", "Jan", 1001, "hoi"))
        assertNotEquals(a, Dedup.key("c", "Piet", 1000, "hoi"))
        assertNotEquals(a, Dedup.key("d", "Jan", 1000, "hoi"))
        // Scheidingsteken: "a"+"bc" en "ab"+"c" mogen niet dezelfde sleutel geven.
        assertNotEquals(Dedup.key("a", "bc", 1, "x"), Dedup.key("ab", "c", 1, "x"))
    }

    @Test fun ownEcho() {
        val sent = listOf("Ik kom eraan" to 10_000L)
        assertTrue(Dedup.isOwnEcho("Ik kom eraan", 12_000L, sent))
        assertTrue(Dedup.isOwnEcho(" Ik kom eraan ", 9_000L, sent))
        assertFalse(Dedup.isOwnEcho("Ik kom eraan", 10_000L + Dedup.OWN_ECHO_WINDOW_MS + 1, sent))
        assertFalse(Dedup.isOwnEcho("Iets anders", 10_000L, sent))
    }

    @Test fun repeat() {
        assertTrue(Dedup.isRepeat("Jan", "hoi", "Jan" to "hoi"))
        assertFalse(Dedup.isRepeat("Jan", "hoi", "Piet" to "hoi"))
        assertFalse(Dedup.isRepeat("Jan", "hoi", null))
    }

    @Test fun titles() {
        assertEquals("Jan", Parser.cleanTitle("Jan (3 berichten)"))
        assertEquals("Jan", Parser.cleanTitle("Jan (2 messages)"))
        assertEquals("Familie", Parser.cleanTitle("Familie"))
        assertTrue(Parser.isNoise("Checking for new messages"))
        assertFalse(Parser.isNoise("Zullen we morgen afspreken?"))
    }

    @Test fun onlyRealMessages() {
        assertTrue(Parser.isMessage(Source.SMS, false, null, false))
        assertTrue(Parser.isMessage(Source.WHATSAPP, true, null, false))
        assertTrue(Parser.isMessage(Source.INSTAGRAM, false, null, true))
        assertTrue(Parser.isMessage(Source.INSTAGRAM, false, "msg", false))
        assertFalse(Parser.isMessage(Source.INSTAGRAM, false, "social", false))
        assertFalse(Parser.isMessage(Source.FACEBOOK, false, null, false))
    }

    @Test fun initials() {
        assertEquals("JV", Format.initials("Jan de Vries"))
        assertEquals("M", Format.initials("Mama"))
        assertEquals("#", Format.initials("+31 6 12345678"))
        assertEquals("ÉB", Format.initials("émile bos"))
        assertEquals("#", Format.initials(""))
    }

    @Test fun times() {
        val zone = ZoneId.of("Europe/Amsterdam")
        fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-16T15:00:00")
        assertEquals("09:05", Format.listTime(at("2026-12-16T09:05:00"), now, zone))
        assertEquals("gisteren", Format.listTime(at("2026-12-15T23:59:00"), now, zone))
        assertEquals("za", Format.listTime(at("2026-12-12T10:00:00"), now, zone))
        assertEquals("Vandaag", Format.day(at("2026-12-16T00:01:00"), now, zone))
        assertEquals("Gisteren", Format.day(at("2026-12-15T12:00:00"), now, zone))
        assertTrue(Format.listTime(at("2025-03-01T10:00:00"), now, zone).endsWith("2025"))
    }
}
