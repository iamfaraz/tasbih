package app.tasbih.counter.shared.update

/** One GitHub release as the updater sees it. [notes] is the release body in Markdown. */
data class ReleaseInfo(
    val version: String,
    val notes: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
)

/** How many releases' notes the update card lists at most. */
const val MAX_RELEASES_SHOWN = 10

/** Release notes longer than this are cut, so one bad release can't flood the screen. */
const val MAX_NOTES_CHARS = 4000

/**
 * The published releases newer than [current], up to and including [upTo] when it's given,
 * newest first. Drafts, pre-releases and versions that can't be read are left out.
 */
fun releasesSince(
    releases: List<ReleaseInfo>,
    current: String?,
    upTo: String? = null,
    limit: Int = MAX_RELEASES_SHOWN,
): List<ReleaseInfo> = releases
    .asSequence()
    .filter { !it.draft && !it.prerelease && parseVersion(it.version) != null }
    .filter { current == null || isNewerVersion(it.version, current) }
    .filter { upTo == null || !isNewerVersion(it.version, upTo) }
    .distinctBy { parseVersion(it.version) }
    .sortedWith { a, b -> compareVersions(b.version, a.version) }
    .take(limit)
    .toList()

/** The release whose version is [version], ignoring a leading "v". */
fun releaseFor(releases: List<ReleaseInfo>, version: String): ReleaseInfo? {
    val wanted = parseVersion(version) ?: return null
    return releases.firstOrNull { !it.draft && parseVersion(it.version) == wanted }
}

/** Shows a version the way people read it, such as 0.2.0, whether or not the tag has a "v". */
fun displayVersion(version: String): String = version.trim().removePrefix("v")

/** Orders versions such as 0.10.2 number by number. Unreadable versions sort first. */
fun compareVersions(a: String, b: String): Int {
    val left = parseVersion(a)
    val right = parseVersion(b)
    if (left == null || right == null) return compareValues(left != null, right != null)
    for (index in 0 until maxOf(left.size, right.size)) {
        val difference = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
        if (difference != 0) return difference
    }
    return 0
}

private fun parseVersion(version: String): List<Int>? {
    val parts = version.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }
    // 0.2 and 0.2.0 are the same version.
    return parts.dropLastWhile { it == 0 }.ifEmpty { listOf(0) }
}

/**
 * Whether to show the one-time "What's new" sheet on this launch.
 *
 * [lastSeen] is the version that was running when the app last checked, or null if it never has.
 * A fresh install has nothing new to tell, and neither does a downgrade or the same version.
 * An update from a version that predates this check has no [lastSeen], so it still shows once.
 */
fun shouldShowWhatsNew(current: String, lastSeen: String?, freshInstall: Boolean): Boolean = when {
    freshInstall && lastSeen == null -> false
    lastSeen == null -> true
    else -> isNewerVersion(current, lastSeen)
}

/** A piece of a line of release notes. Links keep only their words. */
data class NoteSpan(val text: String, val bold: Boolean = false)

sealed interface NoteBlock {
    data class Heading(val text: String) : NoteBlock
    data class Bullet(val spans: List<NoteSpan>) : NoteBlock
    data class Paragraph(val spans: List<NoteSpan>) : NoteBlock
}

/**
 * Turns a release body into simple blocks: headings, bullets and paragraphs with bold text.
 * The install section and the comparison link are dropped, because they're about GitHub,
 * not about what changed in the app.
 */
fun parseReleaseNotes(markdown: String): List<NoteBlock> {
    val blocks = mutableListOf<NoteBlock>()
    val pending = StringBuilder()
    var pendingBullet = false
    var skipping = false

    fun flush() {
        val spans = parseInline(pending.toString())
        if (spans.isNotEmpty()) blocks += if (pendingBullet) NoteBlock.Bullet(spans) else NoteBlock.Paragraph(spans)
        pending.clear()
        pendingBullet = false
    }

    val text = markdown.replace("\r\n", "\n").let {
        if (it.length > MAX_NOTES_CHARS) it.take(MAX_NOTES_CHARS).substringBeforeLast('\n') + "\n\n…" else it
    }
    for (raw in text.lines()) {
        val line = raw.trim()
        val heading = Regex("^#{1,6}\\s+(.*)$").find(line)?.groupValues?.get(1)?.trim()
        if (heading != null) {
            flush()
            skipping = heading.equals("Install", ignoreCase = true)
            if (!skipping) blocks += NoteBlock.Heading(plainText(heading))
            continue
        }
        if (skipping) continue
        when {
            line.isEmpty() || line.startsWith("**Full comparison:**") -> flush()
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ") -> {
                flush()
                pendingBullet = true
                pending.append(line.drop(2))
            }
            // A line that follows straight on continues the bullet or paragraph above it.
            else -> pending.append(' ').append(line)
        }
    }
    flush()
    return blocks
}

/** Splits **bold** from plain text, keeps a link's words and drops bare addresses. */
fun parseInline(text: String): List<NoteSpan> {
    val cleaned = text
        .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
        .replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("<?https?://\\S+>?"), "")
        .replace('`', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.isEmpty()) return emptyList()
    val parts = cleaned.split("**")
    // An unmatched ** would leave the rest bold, which reads worse than plain text.
    if (parts.size % 2 == 0) return listOf(NoteSpan(cleaned.replace("**", "")))
    return parts.mapIndexedNotNull { index, part ->
        if (part.isEmpty()) null else NoteSpan(part, bold = index % 2 == 1)
    }
}

private fun plainText(text: String) = parseInline(text).joinToString("") { it.text }.trim()
