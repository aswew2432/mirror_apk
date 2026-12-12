package com.mirrorstore.app.download

/** A resumed response must start exactly where our verified partial file ends. */
internal fun isMatchingContentRange(value: String?, offset: Long): Boolean {
    if (offset <= 0 || value == null) return false
    val match = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        .matchEntire(value.trim()) ?: return false
    val start = match.groupValues[1].toLongOrNull() ?: return false
    val end = match.groupValues[2].toLongOrNull() ?: return false
    val totalText = match.groupValues[3]
    val total = totalText.toLongOrNull()
    return start == offset && end >= start && (totalText == "*" || (total != null && end < total))
}
