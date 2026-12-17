package com.example

import android.app.Application
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioCaptureEngine
import com.example.data.GeminiApiClient
import com.example.data.SecurePreferences
import com.example.service.AuraAccessibilityService
import com.example.service.OverlayService
import com.example.service.OverlayState
import com.example.service.SelectionEdit
import org.robolectric.Robolectric
import org.robolectric.util.ReflectionHelpers
import com.example.service.selectionEdit
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class DictationTest {
    @Test fun optionalCopyExpiresAndAnOldTimeoutCannotClearANewerPendingTake() {
        val service = org.robolectric.Robolectric.buildService(com.example.service.OverlayService::class.java).get()
        val pending = org.robolectric.util.ReflectionHelpers.getField<kotlinx.coroutines.flow.MutableStateFlow<String?>>(
            service, "pendingTranscript"
        )
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())

        pending.value = "inserted"
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(service, "offerCopyAfterInsertion")
        main.idleFor(4, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("inserted", pending.value)
        main.idleFor(1, java.util.concurrent.TimeUnit.SECONDS)
        assertNull(pending.value)

        pending.value = "first take"
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(service, "offerCopyAfterInsertion")
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(service, "clearPendingTranscript")
        pending.value = "awaiting insertion"
        main.idleFor(6, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("awaiting insertion", pending.value)
    }

    @Test fun incompleteAudioIsRetryableAndIncompleteEditingPreservesDraft() = runTest {
        val partial = """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"partial"}]}}]}"""
        var count = 0
        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val response = if (++count == 1) """{"text":"complete draft"}""" else partial
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(response.toResponseBody()).build()
        }.build())
        val clip = File.createTempFile("draft", ".m4a")
        try {
            clip.writeText("test")
            var fallback = false
            val result = client.transcribeAudio("key", clip, "smart") { fallback = true }
            assertTrue(fallback)
            assertEquals("complete draft", result.getOrThrow())
            assertTrue(client.transcribeAudio("key", clip, "verbatim").exceptionOrNull() is GeminiApiClient.IncompleteTranscript)
            assertTrue(client.parseCandidatesText("{}").exceptionOrNull() is GeminiApiClient.IncompleteTranscript)
            java.io.RandomAccessFile(clip, "rw").use { it.setLength(GeminiApiClient.MAX_AUDIO_BYTES + 1) }
            assertTrue(client.transcribeAudio("key", clip).isFailure)
            assertEquals(3, count)
        } finally {
            clip.delete()
        }
    }

    @Test fun greetingsStayDictationEvenWhenSmartEditorAnswers() = runTest {
        val greeting = "Yo, what's up?"
        val reply = "Yo! Not much, just here and ready to help. What's up with you?"
        var requests = 0
        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            val request = chain.request()
            val json = org.json.JSONObject(okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8())
            val system = json.getJSONObject("systemInstruction").getJSONArray("parts")
                .getJSONObject(0).getString("text")
            assertTrue(system.contains("Never reply to greetings, answer questions"))
            val input = json.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0)
            val audio = input.has("inline_data")
            if (!audio) assertEquals("Draft to edit (quoted): " + org.json.JSONObject.quote(greeting), input.getString("text"))
            val result = org.json.JSONObject().put("text", if (audio) greeting else reply)
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(result.toString().toResponseBody()).build()
        }.build())
        val clip = File.createTempFile("greeting", ".m4a")
        try {
            clip.writeText("mock audio")
            for (mode in listOf("verbatim", "quick", "smart")) {
                var fallback = false
                val result = client.transcribeAudio("key", clip, mode) { fallback = true }
                assertEquals(greeting, result.getOrThrow())
                assertEquals(mode == "smart", fallback)
            }
            assertEquals(4, requests)
        } finally {
            clip.delete()
        }
    }

    @Test fun quickModeUsesOneRequestWithVocabularyAndSkipsThoughts() = runTest {
        var calls = 0
        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            val request = chain.request()
            val payload = okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            assertTrue(payload.contains("VoFlow"))
            assertTrue(payload.contains("Remove fillers"))
            val response = """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"thought":true,"text":"hidden"},{"text":"VoFlow"}]}}]}"""
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(response.toResponseBody()).build()
        }.build())
        val clip = File.createTempFile("quick", ".m4a")
        try {
            clip.writeText("test")
            assertEquals("VoFlow", client.transcribeAudio("key", clip, "quick", vocabulary = "VoFlow").getOrThrow())
            assertEquals(1, calls)
        } finally {
            clip.delete()
        }
    }

    @Test fun unreadableHistoryNeverDestroysRecordings() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val history = com.example.data.TranscriptionHistory
        history.initialize(app)
        history.clear(app)
        val directory = File(app.filesDir, "transcription_history")
        val clip = File.createTempFile("voice", ".m4a", app.cacheDir).apply { writeText("original") }
        val entry = requireNotNull(history.save(app, clip, "transcript", 300, "test", "smart"))
        val audio = File(directory, entry.audioFileName)
        val index = File(directory, "index.json")
        val temp = File(directory, "index.json.tmp")
        assertTrue(temp.mkdir())
        clip.writeText("unsaved")
        assertNull(history.save(app, clip, "unsaved", 100, "test", "smart"))
        assertTrue(temp.delete())
        assertEquals(entry, history.getAll(app).single())
        index.writeText("[")
        assertEquals(entry, history.getAll(app).single())
        File(directory, "index.json.bak").writeText("[{}]")
        assertFalse(history.cleanupExpired())
        assertFalse(history.delete(app, entry.id))
        clip.writeText("new")
        assertNull(history.save(app, clip, "new", 500, "test", "smart"))
        assertEquals("original", audio.readText())
        assertEquals("[", index.readText())
        history.clear(app)
        assertFalse(audio.exists())
        clip.delete()
    }

    @Test fun selectionPreservesSurroundingTextAndCaret() {
        assertEquals(SelectionEdit("a🦊z", 3), selectionEdit("aXXz", 3, 1, "🦊"))
        assertEquals(SelectionEdit("aXb", 2), selectionEdit("ab", 1, 1, "X"))
        assertNull(selectionEdit("draft", -1, -1, "X"))
    }

    @Test fun smartModeCleansMarkedRestartsAndKeepsMeaningfulRepetition() {
        assertEquals("Can you send us ours?", com.example.data.cleanSmartRestarts("Can you—can you send us ours?"))
        assertEquals("I was going to call.", com.example.data.cleanSmartRestarts("I was going to, I was going to call."))
        val deliberate = "It was very, very good. What I had had mattered."
        assertEquals(deliberate, com.example.data.cleanSmartRestarts(deliberate))
    }

    @Test fun modelCatalogFollowsPagesAndPicksUpNewModelsOnRefresh() = runTest {
        val requests = mutableListOf<okhttp3.Request>()
        val pageToken = "next+/= page"
        var newerModelReleased = false
        fun model(id: String, name: String = id, method: String = "generateContent") =
            org.json.JSONObject()
                .put("name", "models/$id")
                .put("displayName", name)
                .put("supportedGenerationMethods", org.json.JSONArray().put(method))

        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request)
            assertEquals("test-key", request.header("x-goog-api-key"))
            assertNull(request.url.queryParameter("key"))
            val models = org.json.JSONArray()
            val page = org.json.JSONObject().put("models", models)
            if (request.url.queryParameter("pageToken") == null) {
                models.put(model("gemini-12.1-pro-preview", "Gemini 12.1 Pro Preview"))
                models.put(model("gemini-12.1-flash-image"))
                models.put(model("gemini-12.1-native-audio"))
                models.put(model("gemini-embedding", method = "embedContent"))
                page.put("nextPageToken", pageToken)
            } else {
                assertEquals(pageToken, request.url.queryParameter("pageToken"))
                models.put(model("gemini-12.1-pro-preview"))
                models.put(model("gemini-flash-latest", "Gemini Flash Latest"))
                if (newerModelReleased) models.put(model("gemini-13.0-flash-preview"))
            }
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(page.toString().toResponseBody()).build()
        }.build())

        val first = client.getAvailableModels("test-key").getOrThrow()
        assertEquals(listOf("gemini-flash-latest", "gemini-12.1-pro-preview"), first.map { it.id })
        assertEquals("Gemini 12.1 Pro Preview", first.last().displayName)
        newerModelReleased = true
        val refreshed = client.getAvailableModels("test-key").getOrThrow()
        assertEquals("gemini-13.0-flash-preview", refreshed[1].id)
        assertEquals(4, requests.size)
    }

    @Test fun smartEditsTheDraftAndVerbatimSkipsEditing() = runTest {
        val draft = "Hi, man, what's up? I was thinking maybe we should go tomorrow. Or no, no, you know what? Never mind. We'll go Tuesday."
        val polished = "Hi, man, what's up? We'll go Tuesday."
        val requests = mutableListOf<okhttp3.Request>()
        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request)
            assertEquals("key", request.header("x-goog-api-key"))
            assertNull(request.url.queryParameter("key"))
            val body = okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            val isEdit = !body.contains("inline_data")
            if (isEdit) {
                assertTrue(body.contains(draft))
                assertFalse(body.contains("inline_data"))
                assertTrue(body.contains("Remove the retracted material"))
            } else {
                assertTrue(body.contains("VERBATIM"))
            }
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(org.json.JSONObject()
                    .put("text", if (isEdit) polished else draft).toString().toResponseBody()).build()
        }.build())
        val clip = File.createTempFile("audio", ".m4a")
        try {
            clip.writeBytes(byteArrayOf(1))
            val model = "gemini-3.5-transcribe"
            assertEquals(polished, client.transcribeAudio("key", clip, "smart", model).getOrThrow())
            assertEquals(2, requests.size)
            assertEquals(draft, client.transcribeAudio("key", clip, "verbatim", model).getOrThrow())
            assertEquals(3, requests.size)
        } finally {
            clip.delete()
        }
    }

    @org.robolectric.annotation.Implements(android.accessibilityservice.InputMethod.AccessibilityInputConnection::class, minSdk = 33)
    class ConnectionShadow {
        var committedText: CharSequence? = null

        @org.robolectric.annotation.Implementation
        fun commitText(text: CharSequence, newCursorPosition: Int, attributes: android.view.inputmethod.TextAttribute?) {
            committedText = text
        }
    }

    @Config(sdk = [33], shadows = [ConnectionShadow::class])
    @Test fun richEditorAutomaticallyReceivesImeCommitAfterKeyboardRestartAndRedraw() = runTest {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val root = mock(AccessibilityNodeInfo::class.java)
        val field = mock(AccessibilityNodeInfo::class.java)
        val ime = mock(android.accessibilityservice.InputMethod::class.java)
        val connection = org.robolectric.shadow.api.Shadow.newInstanceOf(android.accessibilityservice.InputMethod.AccessibilityInputConnection::class.java)
        fun editorInfo() = android.view.inputmethod.EditorInfo().apply {
            packageName = "chat.app"
            fieldId = 42
        }
        doReturn(ime).`when`(service).inputMethod
        `when`(ime.currentInputEditorInfo).thenReturn(editorInfo(), editorInfo())
        `when`(ime.currentInputConnection).thenReturn(connection)
        doReturn(emptyList<android.view.accessibility.AccessibilityWindowInfo>()).`when`(service).windows
        doReturn(root).`when`(service).rootInActiveWindow
        `when`(root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)).thenReturn(field)
        `when`(field.isEditable).thenReturn(true)
        `when`(field.isEnabled).thenReturn(true)
        `when`(field.isFocused).thenReturn(true)
        `when`(field.isVisibleToUser).thenReturn(true)
        `when`(field.refresh()).thenReturn(true)
        `when`(field.packageName).thenReturn("chat.app")
        service.captureEditor()
        val event = mock(AccessibilityEvent::class.java)
        `when`(event.source).thenReturn(field)
        `when`(event.eventType).thenReturn(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        `when`(event.contentChangeTypes).thenReturn(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
        service.onAccessibilityEvent(event)
        assertTrue(service.deliverTranscription("hello"))
        assertEquals("hello", org.robolectric.shadow.api.Shadow.extract<ConnectionShadow>(connection).committedText)
        assertFalse(service.confirmDelivery())
        assertFalse(service.hasUndo())
    }

    @Test fun undoRequiresTheOriginalEditorTextAndCaret() {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val field = mock(AccessibilityNodeInfo::class.java)
        doReturn(emptyList<android.view.accessibility.AccessibilityWindowInfo>()).`when`(service).windows
        doReturn(field).`when`(service).rootInActiveWindow
        `when`(field.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)).thenReturn(field)
        `when`(field.isEditable).thenReturn(true)
        `when`(field.isFocused).thenReturn(true)
        `when`(field.isVisibleToUser).thenReturn(true)
        `when`(field.isEnabled).thenReturn(true)
        `when`(field.refresh()).thenReturn(true)
        `when`(field.packageName).thenReturn("chat.app")
        `when`(field.performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())).thenReturn(true)
        fun content(value: String) {
            `when`(field.text).thenReturn(value)
            `when`(field.textSelectionStart).thenReturn(value.length)
            `when`(field.textSelectionEnd).thenReturn(value.length)
        }
        fun insert() {
            content("one")
            service.captureEditor()
            assertTrue(service.insertInCapturedEditor("two"))
        }
        insert()
        content("one two!")
        assertFalse(service.undoLast())
        insert()
        content("one two")
        assertTrue(service.undoLast())
        assertFalse(service.undoLast())
        verify(field, times(3)).performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())
    }

    @Test fun cancelDiscardsRecordingWithoutUpload() {
        val service = Robolectric.buildService(OverlayService::class.java).get()
        val recorder = mock(AudioCaptureEngine::class.java)
        val prefs = mock(SecurePreferences::class.java)
        val clip = File.createTempFile("cancel", ".m4a")
        `when`(prefs.getApiKey()).thenReturn("key")
        `when`(recorder.startRecording()).thenReturn(Result.success(clip))
        ReflectionHelpers.setField(service, "audioCaptureEngine", recorder)
        ReflectionHelpers.setField(service, "securePreferences", prefs)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "startRecording")
        ReflectionHelpers.callInstanceMethod<Unit>(service, "discardResult")
        verify(recorder).cancelRecording()
        assertFalse(clip.exists())
        assertEquals(OverlayState.IDLE, OverlayService.overlayState.value)
    }

    @Test fun micWindowAndEditorRedrawStillDeliverAutomatically() = runTest {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val app = mock(android.view.accessibility.AccessibilityWindowInfo::class.java)
        val root = mock(AccessibilityNodeInfo::class.java)
        val field = mock(AccessibilityNodeInfo::class.java)
        doReturn(listOf(app)).`when`(service).windows
        // Accessibility-active root belongs to the mic. The app retains keyboard focus.
        doReturn(mock(AccessibilityNodeInfo::class.java)).`when`(service).rootInActiveWindow
        `when`(app.type).thenReturn(android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION)
        `when`(app.isFocused).thenReturn(true)
        `when`(app.id).thenReturn(7)
        `when`(app.root).thenReturn(root)
        `when`(root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)).thenReturn(field)
        `when`(field.windowId).thenReturn(7)
        `when`(field.isEditable).thenReturn(true)
        `when`(field.isEnabled).thenReturn(true)
        `when`(field.isFocused).thenReturn(true)
        `when`(field.isVisibleToUser).thenReturn(true)
        `when`(field.packageName).thenReturn("chat.app")
        `when`(field.refresh()).thenReturn(false, true)
        `when`(field.performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())).thenReturn(true)
        service.captureEditor()
        val overlay = mock(AccessibilityEvent::class.java)
        `when`(overlay.windowId).thenReturn(9)
        `when`(overlay.eventType).thenReturn(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        service.onAccessibilityEvent(overlay)
        val redraw = mock(AccessibilityEvent::class.java)
        `when`(redraw.source).thenReturn(field)
        `when`(redraw.windowId).thenReturn(7)
        `when`(redraw.eventType).thenReturn(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        `when`(redraw.contentChangeTypes).thenReturn(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
        service.onAccessibilityEvent(redraw)
        assertTrue(service.deliverTranscription("hello"))
        verify(field).performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())
    }

    @Test fun editorTextRefreshAllowsInsertion() = verifyEditorChange(benign = true)

    @Test fun chatChangeInvalidatesEvenAReusedEditorNode() = verifyEditorChange(benign = false)

    private fun verifyEditorChange(benign: Boolean) {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val root = mock(AccessibilityNodeInfo::class.java)
        val field = mock(AccessibilityNodeInfo::class.java)
        doReturn(emptyList<android.view.accessibility.AccessibilityWindowInfo>()).`when`(service).windows
        doReturn(root).`when`(service).rootInActiveWindow
        `when`(root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)).thenReturn(field)
        `when`(field.isEditable).thenReturn(true)
        `when`(field.isEnabled).thenReturn(true)
        `when`(field.isFocused).thenReturn(true)
        `when`(field.isVisibleToUser).thenReturn(true)
        `when`(field.packageName).thenReturn("chat.app")
        `when`(field.windowId).thenReturn(7)
        service.captureEditor()
        val change = mock(AccessibilityEvent::class.java)
        `when`(change.windowId).thenReturn(7)
        `when`(change.eventType).thenReturn(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        if (benign) {
            `when`(change.source).thenReturn(field)
            `when`(change.contentChangeTypes).thenReturn(AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT)
        }
        `when`(field.refresh()).thenReturn(true)
        `when`(field.performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())).thenReturn(true)
        service.onAccessibilityEvent(change)
        assertEquals(benign, service.insertInCapturedEditor("private"))
        verify(field, times(if (benign) 1 else 0)).performAction(eq(AccessibilityNodeInfo.ACTION_SET_TEXT), any())
    }

    @Test fun failedStopDiscardsEvenANonemptyFile() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val engine = AudioCaptureEngine(app)
        val recorder = mock(android.media.MediaRecorder::class.java)
        val clip = File.createTempFile("partial", ".m4a", app.cacheDir)
        clip.writeBytes(byteArrayOf(1, 2, 3))
        val caller = Thread.currentThread()
        doAnswer {
            assertNotSame(caller, Thread.currentThread())
            throw RuntimeException("No valid frames")
        }.`when`(recorder).stop()
        org.robolectric.util.ReflectionHelpers.setField(engine, "mediaRecorder", recorder)
        org.robolectric.util.ReflectionHelpers.setField(engine, "outputFile", clip)
        assertNull(engine.stopRecording())
        verify(recorder).release()
        assertFalse(clip.exists())
    }

    @Test fun floatingMicDoubleStopAndRetryUseOneRecording() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Application>()
        val clip = File.createTempFile("dictation", ".m4a", app.cacheDir)
        try {
            clip.writeText("same encoded bytes")
            val recorder = mock(AudioCaptureEngine::class.java)
            val client = mock(GeminiApiClient::class.java)
            val prefs = mock(SecurePreferences::class.java)
            `when`(prefs.getApiKey()).thenReturn("test-key")
            `when`(prefs.getSelectedModel()).thenReturn("model")
            `when`(prefs.getTranscriptionMode()).thenReturn("smart")
            `when`(recorder.startRecording()).thenReturn(Result.success(clip))
            `when`(recorder.stopRecording()).thenReturn(clip)
            `when`(prefs.vocabulary()).thenReturn("")
            suspend fun GeminiApiClient.request() = transcribeAudio(
                eq("test-key") ?: "", eq(clip) ?: clip, eq("smart") ?: "", eq("model") ?: "",
                eq("") ?: "", any<() -> Unit>() ?: {}
            )
            `when`(client.request())
                .thenReturn(Result.failure(IOException("offline")), Result.success("hello"))
            `when`(client.resolveModel("model")).thenReturn("model")
            val service = Robolectric.buildService(OverlayService::class.java).get()
            ReflectionHelpers.setField(service, "historyScope", this)
            ReflectionHelpers.setField(service, "audioCaptureEngine", recorder)
            ReflectionHelpers.setField(service, "securePreferences", prefs)
            ReflectionHelpers.setField(service, "geminiApiClient", client)

            fun tapMic() = ReflectionHelpers.callInstanceMethod<Unit>(service, "onMicButtonClicked")
            tapMic()
            tapMic()
            tapMic()
            runCurrent()
            assertTrue(OverlayService.canRetry.value)
            assertEquals("same encoded bytes", clip.readText())
            repeat(2) { ReflectionHelpers.callInstanceMethod<Unit>(service, "retryLastAttempt") }
            runCurrent()
            verify(recorder).startRecording()
            verify(recorder).stopRecording()
            verify(client, times(2)).request()
            assertEquals(OverlayState.COPY, OverlayService.overlayState.value)
            assertFalse(clip.exists())
            ReflectionHelpers.callInstanceMethod<Unit>(service, "discardResult")
        } finally {
            clip.delete()
            Dispatchers.resetMain()
        }
    }
}
