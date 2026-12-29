package id.vern.zetagram.core.models

data class ContactSendSpec(
    val phone: String,
    val firstName: String,
    val lastName: String = "",
    val vcard: String = "",
) {
    val displayName: String get() = ContactCard(phone, firstName, lastName).displayName

    fun requireValid() {
        val digits = phone.removePrefix("+")
        require(digits.length in 3..15 && digits.all { it in '0'..'9' })
        require(firstName.isNotBlank() && firstName.length <= 256 && lastName.length <= 256)
        require(vcard.toByteArray(Charsets.UTF_8).size <= 65536)
    }
}

data class ContactImportSpec(
    val clientId: Long, val phone: String, val firstName: String, val lastName: String = ""
)

data class ContactImportMatch(val clientId: Long, val userId: PeerId)
data class ContactImportPopularity(val clientId: Long, val importers: Int)
data class ContactImportResult(
    val imported: List<ContactImportMatch>,
    val retryClientIds: List<Long>,
    val popular: List<ContactImportPopularity>,
)

/** Normalizes a typed or device-contact phone to the `+digits` form [ContactSendSpec] requires. */
fun normalizeContactPhone(raw: String): String? {
    val trimmed = raw.trim()
    val digits = trimmed.filter { it in '0'..'9' }
    if (digits.length !in 3..15) return null
    if (trimmed.any { it !in '0'..'9' && it !in "+ -()." }) return null
    if (trimmed.count { it == '+' } > 1 || (trimmed.contains('+') && !trimmed.startsWith("+"))) return null
    return "+$digits"
}

/** Builds a valid spec from a display name and raw phone, or null when either is unusable. */
fun contactSendSpec(displayName: String, rawPhone: String): ContactSendSpec? {
    val phone = normalizeContactPhone(rawPhone) ?: return null
    val name = displayName.trim().replace(Regex("\\s+"), " ")
    if (name.isEmpty()) return null
    val first = name.substringBefore(' ')
    val last = name.substringAfter(' ', "").trim()
    return ContactSendSpec(phone, first.take(256), last.take(256)).takeIf {
        runCatching { it.requireValid() }.isSuccess
    }
}
