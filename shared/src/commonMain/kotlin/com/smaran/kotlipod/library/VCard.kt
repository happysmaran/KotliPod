package com.smaran.kotlipod.library

import com.smaran.kotlipod.core.Contact

// Reads every card in a .vcf file. Cards without a name are skipped.
fun parseVCards(text: String): List<Contact> {
    val contacts = mutableListOf<Contact>()
    var lines: MutableList<String>? = null
    for (line in unfold(text)) {
        when {
            line.equals("BEGIN:VCARD", ignoreCase = true) -> lines = mutableListOf()
            line.equals("END:VCARD", ignoreCase = true) -> {
                lines?.let { toContact(it) }?.let { contacts += it }
                lines = null
            }
            else -> lines?.add(line)
        }
    }
    return contacts
}

// A line starting with a space or tab continues the previous one.
private fun unfold(text: String): List<String> {
    val result = mutableListOf<String>()
    for (raw in text.lines()) {
        if ((raw.startsWith(" ") || raw.startsWith("\t")) && result.isNotEmpty()) {
            result[result.lastIndex] += raw.drop(1)
        } else {
            result += raw.trimEnd()
        }
    }
    return result
}

private fun toContact(lines: List<String>): Contact? {
    fun values(property: String) = lines.mapNotNull { line ->
        val colon = line.indexOf(':')
        if (colon < 0) return@mapNotNull null
        val name = line.substring(0, colon).substringBefore(';').substringAfterLast('.')
        if (name.equals(property, ignoreCase = true)) unescape(line.substring(colon + 1)).trim() else null
    }.filter { it.isNotEmpty() }

    // N is "Family;Given;Additional;Prefix;Suffix"; FN is already the display name.
    val name = values("FN").firstOrNull()
        ?: values("N").firstOrNull()?.split(';')?.let { parts -> listOf(parts.getOrNull(1), parts.getOrNull(0)) }
            ?.filterNotNull()?.filter { it.isNotBlank() }?.joinToString(" ")
    if (name.isNullOrBlank()) return null
    return Contact(name, values("TEL"), values("EMAIL"))
}

private fun unescape(value: String) = value
    .replace("\\n", "\n").replace("\\N", "\n")
    .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")
