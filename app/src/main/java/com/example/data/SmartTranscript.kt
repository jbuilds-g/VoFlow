package com.example.data

// A dash marks an interruption. With a comma, only collapse a repeated English
// opening that trails off on a connector ("I was going to, I was going to call").
private val repeatedOpening = Regex(
    """(?<![\p{L}\p{M}\p{N}'])([\p{L}\p{M}']+(?:[ \t]+[\p{L}\p{M}']+){1,7})[ \t]*([—–,])[ \t]*\1(?=[ \t]+[\p{L}\p{M}])""",
    RegexOption.IGNORE_CASE
)

private val unfinishedEnding = Regex("""(?i)\b(?:the|a|an|to|my|your|our|their)\z""")

internal fun cleanSmartRestarts(text: String): String = repeatedOpening.replace(text) { match ->
    val opening = match.groupValues[1]
    if (match.groupValues[2] == "," && !unfinishedEnding.containsMatchIn(opening)) match.value else opening
}
