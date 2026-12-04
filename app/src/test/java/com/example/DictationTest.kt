package com.example

import android.app.Application
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioCaptureEngine
import com.example.data.GeminiApiClient
import com.example.data.SecurePreferences
import com.example.service.AuraAccessibilityService
import com.example.service.SelectionEdit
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

    @Test fun smartEditsTheDraftAndVerbatimSkipsEditing() = runTest {
        val draft = "Um, send it to us. Send it to us tomorrow."
        val polished = "Send it to us tomorrow."
        val requests = mutableListOf<okhttp3.Request>()
        val client = GeminiApiClient(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request)
            val isEdit = request.header("x-goog-api-key") != null
            if (isEdit) {
                val body = okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                assertTrue(body.contains(draft))
                assertFalse(body.contains("inline_data"))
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
    @Test fun richEditorReceivesImeCommitAfterItsOwnSubtreeRefresh() {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val root = mock(AccessibilityNodeInfo::class.java)
        val field = mock(AccessibilityNodeInfo::class.java)
        val ime = mock(android.accessibilityservice.InputMethod::class.java)
        val connection = org.robolectric.shadow.api.Shadow.newInstanceOf(android.accessibilityservice.InputMethod.AccessibilityInputConnection::class.java)
        val info = android.view.inputmethod.EditorInfo().apply { packageName = "chat.app" }
        doReturn(ime).`when`(service).inputMethod
        `when`(ime.currentInputEditorInfo).thenReturn(info)
        `when`(ime.currentInputConnection).thenReturn(connection)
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
        assertTrue(service.insertInCapturedEditor("hello"))
        assertEquals("hello", org.robolectric.shadow.api.Shadow.extract<ConnectionShadow>(connection).committedText)
    }

    @Test fun editorTextRefreshAllowsInsertion() = verifyEditorChange(benign = true)

    @Test fun chatChangeInvalidatesEvenAReusedEditorNode() = verifyEditorChange(benign = false)

    private fun verifyEditorChange(benign: Boolean) {
        val service = mock(AuraAccessibilityService::class.java, CALLS_REAL_METHODS)
        val root = mock(AccessibilityNodeInfo::class.java)
        val field = mock(AccessibilityNodeInfo::class.java)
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

    @Test fun doubleStopAndNetworkRetryUseOneRecording() = runTest {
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
            `when`(client.transcribeAudio("test-key", clip, "smart", "model"))
                .thenReturn(Result.failure(IOException("offline")), Result.success("hello"))
            `when`(client.resolveModel("model")).thenReturn("model")
            val model = MainViewModel(app, client, recorder, prefs)
            model.startSandboxRecording()
            model.stopSandboxRecording()
            model.stopSandboxRecording()
            runCurrent()
            assertTrue(model.uiState.value.canRetrySandbox)
            assertEquals("same encoded bytes", clip.readText())
            model.retrySandbox()
            model.retrySandbox()
            runCurrent()
            verify(recorder).startRecording()
            verify(recorder).stopRecording()
            verify(client, times(2)).transcribeAudio("test-key", clip, "smart", "model")
            assertEquals("hello", model.uiState.value.sandboxTranscribedText)
            assertFalse(clip.exists())
        } finally {
            clip.delete()
            Dispatchers.resetMain()
        }
    }
}
