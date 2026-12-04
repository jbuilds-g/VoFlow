package com.example.service

internal data class SelectionEdit(val text: String, val cursor: Int)

internal fun selectionEdit(text: String, start: Int, end: Int, transcript: String): SelectionEdit? {
    if (text.isEmpty()) return SelectionEdit(transcript, transcript.length)
    if (start !in 0..text.length || end !in 0..text.length) return null
    val from = minOf(start, end)
    val to = maxOf(start, end)
    val insertion = if (from == text.length && !text.last().isWhitespace()) " $transcript" else transcript
    return SelectionEdit(text.replaceRange(from, to, insertion), from + insertion.length)
}
