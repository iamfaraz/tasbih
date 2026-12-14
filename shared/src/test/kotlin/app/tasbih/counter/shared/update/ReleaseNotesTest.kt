package app.tasbih.counter.shared.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    private val releases = listOf(
        ReleaseInfo("v0.1.0", "first"),
        ReleaseInfo("v0.3.0-beta", "unreadable"),
        ReleaseInfo("v0.2.0", "second"),
        ReleaseInfo("v0.4.0", "draft", draft = true),
        ReleaseInfo("v0.10.0", "tenth"),
        ReleaseInfo("v0.5.0", "pre", prerelease = true),
        ReleaseInfo("v0.1.1", "patch"),
    )

    @Test
    fun `newer published releases are listed newest first`() {
        assertEquals(
            listOf("v0.10.0", "v0.2.0", "v0.1.1"),
            releasesSince(releases, current = "0.1.0").map { it.version },
        )
    }

    @Test
    fun `drafts, pre-releases and unreadable versions are skipped`() {
        val versions = releasesSince(releases, current = null).map { it.version }
        assertFalse("v0.4.0" in versions)
        assertFalse("v0.5.0" in versions)
        assertFalse("v0.3.0-beta" in versions)
    }

    @Test
    fun `nothing is listed when already up to date`() {
        assertTrue(releasesSince(releases, current = "0.10.0").isEmpty())
    }

    @Test
    fun `the list can stop at a version and is capped`() {
        assertEquals(
            listOf("v0.2.0", "v0.1.1"),
            releasesSince(releases, current = "0.1.0", upTo = "0.2.0").map { it.version },
        )
        assertEquals(listOf("v0.10.0"), releasesSince(releases, current = "0.1.0", limit = 1).map { it.version })
    }

    @Test
    fun `the same version tagged twice is listed once`() {
        val twice = listOf(ReleaseInfo("v0.2.0", "a"), ReleaseInfo("0.2", "b"))
        assertEquals(1, releasesSince(twice, current = "0.1.0").size)
    }

    @Test
    fun `a release is found by its version with or without the v`() {
        assertEquals("second", releaseFor(releases, "0.2.0")?.notes)
        assertEquals("second", releaseFor(releases, "v0.2")?.notes)
        assertNull(releaseFor(releases, "0.4.0"))
        assertNull(releaseFor(releases, "dev"))
    }

    @Test
    fun `versions compare number by number`() {
        assertTrue(compareVersions("0.10.0", "0.9.9") > 0)
        assertTrue(compareVersions("v0.2.0", "0.2") == 0)
        assertTrue(compareVersions("0.1.0", "0.1.1") < 0)
        assertTrue(compareVersions("dev", "0.1.0") < 0)
        assertEquals("0.2.0", displayVersion("v0.2.0"))
    }

    @Test
    fun `what's new shows once after an update`() {
        assertTrue(shouldShowWhatsNew("0.3.0", lastSeen = "0.2.0", freshInstall = false))
        assertFalse(shouldShowWhatsNew("0.3.0", lastSeen = "0.3.0", freshInstall = false))
        assertFalse(shouldShowWhatsNew("0.2.0", lastSeen = "0.3.0", freshInstall = false))
    }

    @Test
    fun `what's new skips a fresh install but not an update from before this check`() {
        assertFalse(shouldShowWhatsNew("0.3.0", lastSeen = null, freshInstall = true))
        assertTrue(shouldShowWhatsNew("0.3.0", lastSeen = null, freshInstall = false))
    }

    @Test
    fun `release notes keep headings, bullets and bold, and drop GitHub-only parts`() {
        val body = """
            Jummah and forbidden prayer times.

            - **Jummah:** Dhuhr is shown as Jummah on Fridays.
            - **Forbidden times:** marked in the
            list.

            ## Changes

            - Add an optional list of voluntary prayer times

            **Full comparison:** https://github.com/iamfaraz/tasbih/compare/v0.1.1...v0.2.0

            ## Install

            See the [README](https://github.com/iamfaraz/tasbih#install). Install both APKs.
        """.trimIndent()
        assertEquals(
            listOf(
                NoteBlock.Paragraph(listOf(NoteSpan("Jummah and forbidden prayer times."))),
                NoteBlock.Bullet(listOf(NoteSpan("Jummah:", bold = true), NoteSpan(" Dhuhr is shown as Jummah on Fridays."))),
                NoteBlock.Bullet(listOf(NoteSpan("Forbidden times:", bold = true), NoteSpan(" marked in the list."))),
                NoteBlock.Heading("Changes"),
                NoteBlock.Bullet(listOf(NoteSpan("Add an optional list of voluntary prayer times"))),
            ),
            parseReleaseNotes(body),
        )
    }

    @Test
    fun `links keep their words and addresses are dropped`() {
        assertEquals(listOf(NoteSpan("See the README for more.")), parseInline("See the [README](https://x.example/a) for more."))
        assertEquals(listOf(NoteSpan("Read it at")), parseInline("Read it at https://x.example/a"))
        assertEquals(listOf(NoteSpan("half bold")), parseInline("half **bold"))
    }

    @Test
    fun `very long notes are cut`() {
        val body = (1..2000).joinToString("\n") { "- line $it" }
        val blocks = parseReleaseNotes(body)
        assertTrue(blocks.size < 2000)
        assertEquals(NoteBlock.Paragraph(listOf(NoteSpan("…"))), blocks.last())
    }
}
