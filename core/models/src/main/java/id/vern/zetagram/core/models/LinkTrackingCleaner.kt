package id.vern.zetagram.core.models

/**
 * Removes well-known tracking query parameters (the ClearURLs pattern) from
 * links in an outgoing message. Only parameters that exist purely for
 * attribution are dropped; anything that can change what the page shows
 * (ids, search terms, timestamps, pagination, language) is kept, and a URL
 * with nothing to remove is returned byte-identical.
 */
object LinkTrackingCleaner {
    private val urlRegex = Regex("""(?<![\w.@-])(?:https?://|www\.)[^\s<>"]+""", RegexOption.IGNORE_CASE)

    private val trackingPrefixes = listOf(
        "utm_", // Google Analytics campaign tags
        "pk_", // Matomo campaign tags
        "mtm_", // Matomo campaign tags
        "hsa_", // HubSpot ad tags
        "_hs", // HubSpot (_hsenc, _hsmi, ...)
        "vero_", // Vero
        "oly_", // Olytics
        "ga_", // Google Analytics cross-domain (ga_source, ...)
    )

    private val trackingNames = setOf(
        "fbclid", // Facebook click id
        "gclid", "dclid", "gclsrc", "wbraid", "gbraid", // Google Ads click ids
        "gad_source", "gad_campaignid", "srsltid", // Google Ads / Shopping
        "msclkid", // Microsoft Ads click id
        "twclid", // X/Twitter click id
        "ttclid", // TikTok click id
        "li_fat_id", // LinkedIn click id
        "igshid", "igsh", // Instagram share ids
        "yclid", "_openstat", // Yandex click ids
        "rb_clickid", // Russian ad networks
        "mkt_tok", // Marketo
        "mc_cid", "mc_eid", // Mailchimp
        "ml_subscriber", "ml_subscriber_hash", // MailerLite
        "hsctatracking", // HubSpot CTA tracking
        "wickedid", // Wicked Reports
        "__s", // Drip
        "epik", // Pinterest click id
        "cjevent", "cjdata", // CJ Affiliate
        "awc", "zanpid", // Awin / Zanox affiliate ids
        "spm", "scm", // Alibaba / AliExpress
        "ref_src", "ref_url", // X/Twitter share referrer
        "trk", "trkcampaign", // LinkedIn share tracking
        "icid", // internal campaign id (ClearURLs global rule)
        "ncxid", // Netcore
        "pvid", // AliExpress page view id
    )

    // Names that are tracking only on specific hosts and functional elsewhere,
    // so they must never be removed globally.
    private val hostTrackingNames: List<Pair<(String) -> Boolean, Set<String>>> = listOf(
        ({ host: String -> host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" } to
            setOf("si", "feature", "pp", "embeds_referring_euri")),
        ({ host: String -> host == "open.spotify.com" } to setOf("si", "nd")),
        ({ host: String -> host == "x.com" || host.endsWith(".x.com") || host == "twitter.com" || host.endsWith(".twitter.com") } to
            setOf("s", "t")),
        ({ host: String -> host == "facebook.com" || host.endsWith(".facebook.com") } to
            setOf("__cft__", "__tn__", "mibextid")),
        ({ host: String -> host == "tiktok.com" || host.endsWith(".tiktok.com") } to
            setOf("_t", "_r", "is_from_webapp", "sender_device", "sender_web_id")),
        ({ host: String -> isAmazonHost(host) } to
            setOf("tag", "linkcode", "linkid", "ascsubtag", "creativeasin", "dib", "dib_tag", "refrid", "ref", "camp", "creative")),
    )

    private val hostTrackingPrefixes: List<Pair<(String) -> Boolean, List<String>>> = listOf(
        ({ host: String -> isAmazonHost(host) } to listOf("pd_rd_", "pf_rd_", "ref_")),
    )

    fun cleanUrl(url: String): String = cleanUrlWithSegments(url).text

    fun cleanIfEnabled(styled: StyledText, enabled: Boolean): StyledText =
        if (enabled) clean(styled) else styled

    fun cleanText(text: String): String = clean(StyledText(text)).text

    fun cleanTextIfEnabled(text: String, enabled: Boolean): String =
        if (enabled) cleanText(text) else text

    fun cleanChecklistIfEnabled(spec: ChecklistSendSpec, enabled: Boolean): ChecklistSendSpec =
        if (!enabled) spec else spec.copy(
            title = cleanText(spec.title),
            items = spec.items.map { cleanText(it) },
        )

    fun cleanPollIfEnabled(spec: PollSendSpec, enabled: Boolean): PollSendSpec =
        if (!enabled) spec else spec.copy(
            question = cleanText(spec.question),
            answers = spec.answers.map { cleanText(it) },
            solution = spec.solution?.let { cleanText(it) },
        )

    // Kept pieces of the original URL with their offsets in the cleaned text,
    // so entity positions inside a rewritten link map exactly instead of
    // widening to the whole link; positions in removed pieces collapse.
    private data class Segment(val origStart: Int, val origEnd: Int, val newStart: Int) {
        val newEnd: Int get() = newStart + (origEnd - origStart)
    }

    private data class CleanedUrl(val text: String, val segments: List<Segment>)

    private fun cleanUrlWithSegments(url: String): CleanedUrl {
        val unchanged = CleanedUrl(url, listOf(Segment(0, url.length, 0)))
        val fragmentStart = url.indexOf('#')
        val beforeFragmentEnd = if (fragmentStart >= 0) fragmentStart else url.length
        val queryStart = url.indexOf('?').takeIf { it in 0 until beforeFragmentEnd } ?: return unchanged
        if (queryStart == beforeFragmentEnd - 1) return unchanged
        val host = hostOf(url.substring(0, beforeFragmentEnd))
        val paramSpans = mutableListOf<IntRange>()
        var paramStart = queryStart + 1
        var index = paramStart
        while (index < beforeFragmentEnd) {
            if (url[index] == '&') {
                paramSpans += paramStart until index
                index += if (url.startsWith("amp;", index + 1)) 5 else 1
                paramStart = index
            } else {
                index++
            }
        }
        paramSpans += paramStart until beforeFragmentEnd
        val kept = paramSpans.filterNot { span ->
            val rawName = url.substring(span.first, span.last + 1).substringBefore('=')
            isTrackingParam(decodeName(rawName).lowercase(), host)
        }
        if (kept.size == paramSpans.size) return unchanged
        val segments = mutableListOf<Segment>()
        val text = buildString {
            fun keep(origStart: Int, origEnd: Int) {
                if (origEnd <= origStart) return
                segments += Segment(origStart, origEnd, length)
                append(url, origStart, origEnd)
            }
            keep(0, queryStart)
            if (kept.isNotEmpty()) {
                keep(queryStart, queryStart + 1)
                kept.forEachIndexed { keptIndex, span ->
                    if (keptIndex > 0) {
                        // The '&' that preceded this parameter in the original.
                        val separator = url.lastIndexOf('&', span.first - 1)
                        keep(separator, separator + 1)
                    }
                    keep(span.first, span.last + 1)
                }
            }
            if (fragmentStart >= 0) keep(fragmentStart, url.length)
        }
        return CleanedUrl(text, segments)
    }

    fun clean(styled: StyledText): StyledText {
        val codeRanges = styled.entities
            .filter { it.kind == "code" || it.kind == "pre" }
            .map { it.offset until it.offset + it.length }
        val replacements = mutableListOf<Replacement>()
        for (match in urlRegex.findAll(styled.text)) {
            val raw = match.value
            val trimmed = trimTrailingPunctuation(raw)
            if (trimmed.length < 8) continue
            val start = match.range.first
            val end = start + trimmed.length
            if (codeRanges.any { start < it.last + 1 && end > it.first }) continue
            val cleaned = cleanUrlWithSegments(trimmed)
            if (cleaned.text != trimmed) replacements += Replacement(start, end, cleaned)
        }
        val entitiesWithCleanHrefs = styled.entities.map { entity ->
            val href = entity.url
            if (entity.kind == "text_url" && href != null) {
                val cleaned = cleanUrl(href)
                if (cleaned != href) entity.copy(url = cleaned) else entity
            } else entity
        }
        if (replacements.isEmpty()) {
            return if (entitiesWithCleanHrefs == styled.entities) styled
            else styled.copy(entities = entitiesWithCleanHrefs)
        }
        val text = buildString {
            var cursor = 0
            for (replacement in replacements) {
                append(styled.text, cursor, replacement.start)
                append(replacement.cleaned.text)
                cursor = replacement.end
            }
            append(styled.text, cursor, styled.text.length)
        }
        val entities = entitiesWithCleanHrefs.mapNotNull { entity ->
            val start = mapPosition(entity.offset, replacements, isEnd = false)
            val end = mapPosition(entity.offset + entity.length, replacements, isEnd = true)
            entity.copy(offset = start, length = end - start).takeIf { it.length > 0 }
        }
        return StyledText(text, entities)
    }

    private data class Replacement(val start: Int, val end: Int, val cleaned: CleanedUrl) {
        val delta: Int get() = cleaned.text.length - (end - start)
    }

    private fun mapPosition(position: Int, replacements: List<Replacement>, isEnd: Boolean): Int {
        var shift = 0
        for (replacement in replacements) {
            when {
                position >= replacement.end -> shift += replacement.delta
                position > replacement.start ->
                    return replacement.start + shift +
                        mapInside(position - replacement.start, replacement.cleaned, isEnd)
                else -> return position + shift
            }
        }
        return position + shift
    }

    private fun mapInside(offset: Int, cleaned: CleanedUrl, isEnd: Boolean): Int {
        var collapse = cleaned.text.length
        for (segment in cleaned.segments) {
            when {
                offset < segment.origStart -> return collapse.coerceAtMost(segment.newStart)
                offset < segment.origEnd -> return segment.newStart + (offset - segment.origStart)
                offset == segment.origEnd && isEnd -> return segment.newEnd
                else -> collapse = segment.newEnd
            }
        }
        return collapse
    }

    // amazon.<tld> or amazon.<co|com|...>.<cc> as whole labels, so
    // notamazon.com and amazon.evil.com never match.
    private fun isAmazonHost(host: String): Boolean {
        val labels = host.split('.')
        val amazon = labels.indexOf("amazon")
        if (amazon < 0) return false
        val suffix = labels.drop(amazon + 1)
        return when (suffix.size) {
            1 -> suffix[0].isNotEmpty()
            2 -> suffix[0] in setOf("co", "com", "org", "net") && suffix[1].length == 2
            else -> false
        }
    }

    private fun isTrackingParam(name: String, host: String?): Boolean {
        if (name in trackingNames) return true
        if (trackingPrefixes.any { name.startsWith(it) }) return true
        if (host == null) return false
        if (hostTrackingNames.any { (matches, names) -> matches(host) && name in names }) return true
        return hostTrackingPrefixes.any { (matches, prefixes) ->
            matches(host) && prefixes.any { name.startsWith(it) }
        }
    }

    private fun hostOf(url: String): String? {
        val afterScheme = url.substringAfter("://", url)
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?')
        val host = authority.substringAfterLast('@').substringBefore(':')
        return host.lowercase().takeIf { it.isNotEmpty() }
    }

    private fun decodeName(raw: String): String {
        if ('%' !in raw) return raw
        val bytes = mutableListOf<Byte>()
        var index = 0
        while (index < raw.length) {
            val hex = if (raw[index] == '%' && index + 2 < raw.length) {
                raw.substring(index + 1, index + 3).toIntOrNull(16)
            } else null
            if (hex != null) {
                bytes += hex.toByte()
                index += 3
            } else {
                raw[index].toString().toByteArray(Charsets.UTF_8).forEach { bytes += it }
                index++
            }
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    private fun trimTrailingPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0) {
            val last = raw[end - 1]
            val strip = when (last) {
                '.', ',', ';', ':', '!', '?', '\'', '’', '*', '`' -> true
                ')' -> raw.count { it == ')' } > raw.count { it == '(' }
                ']' -> raw.count { it == ']' } > raw.count { it == '[' }
                '}' -> raw.count { it == '}' } > raw.count { it == '{' }
                else -> false
            }
            if (!strip) break
            end--
        }
        return raw.substring(0, end)
    }
}
