package com.example.service

import com.example.data.GeminiApiClient

internal fun dictationErrorMessage(exception: Throwable?): String = when (exception) {
    is GeminiApiClient.IncompleteTranscript -> "Incomplete transcription. Retry or record a shorter clip."
    is GeminiApiClient.QuotaExceededException -> "Gemini rate limit reached. Retry after the countdown."
    is GeminiApiClient.RequestFailure -> when (exception.status) {
        401, 403 -> "Check your Gemini API key and model access in Settings."
        400, 404 -> "Check the API key or select another model in Settings."
        else -> "Gemini unavailable. Retry shortly."
    }
    is java.io.IOException -> "Check your connection, then retry."
    is IllegalArgumentException -> "Recording too large. Record a shorter clip."
    else -> "Could not transcribe. Check your model and API key."
}
