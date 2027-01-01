package com.mammadali.burnguard

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private fun release(url: String, name: String = "BurnGuard.apk") = """
        {"tag_name": "v1.1.0", "body": "New things\n", "assets": [
          {"name": "notes.txt", "browser_download_url": "https://github.com/x", "size": 1},
          {"name": "$name", "browser_download_url": "$url", "size": 2000}]}
    """

    @Test
    fun `reads the apk from a release`() {
        val url = "https://github.com/Mammad-Ali/burn-guard/releases/download/v1.1.0/BurnGuard.apk"
        assertEquals(Update("1.1.0", "New things", url, 2000), parseRelease(release(url)))
    }

    @Test
    fun `refuses other places and releases without an apk`() {
        assertNull(parseRelease(release("https://example.com/BurnGuard.apk")))
        assertNull(parseRelease(release("http://github.com/BurnGuard.apk")))
        assertNull(parseRelease(release("https://github.com/a", name = "source.zip")))
        assertNull(parseRelease("""{"message": "Not Found"}"""))
    }

    @Test
    fun `compares versions as numbers`() {
        assertTrue(isNewer("1.10.0", "1.9.2"))
        assertTrue(isNewer("v1.0.1", "1.0"))
        assertTrue(isNewer("2", "1.9.9"))
        assertFalse(isNewer("1.0.0", "1.0"))
        assertFalse(isNewer("0.9", "1.0.0"))
        assertFalse(isNewer("", "1.0.0"))
    }

    @Test
    fun `the summary comes once, on sunday evening`() {
        val sunday = LocalDateTime.of(2027, 1, 3, 18, 5)
        assertTrue(summaryIsDue(sunday, null))
        assertTrue(summaryIsDue(sunday, "2026-12-27"))
        assertFalse(summaryIsDue(sunday, "2027-01-03"))
        assertFalse(summaryIsDue(sunday.withHour(12), null))
        assertFalse(summaryIsDue(sunday.plusDays(1), null))
    }

    @Test
    fun `the hardest app gave off the most light`() {
        val week = listOf(
            mapOf("video" to Saved(100f, 80f), "chat" to Saved(50f, 0f)),
            mapOf("video" to Saved(10f, 5f)),
        )
        assertEquals("chat", hardestApp(week))
        assertNull(hardestApp(emptyList()))
    }
}
