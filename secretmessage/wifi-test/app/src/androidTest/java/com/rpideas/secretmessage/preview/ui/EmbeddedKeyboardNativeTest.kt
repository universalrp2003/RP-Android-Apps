package com.rpideas.secretmessage.preview.ui

import android.content.Intent
import android.text.InputType
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rpideas.secretmessage.wifitest.WifiTestActivity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rpideas.secretmessage.preview.chat.ComposerPolicy
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.universalrp.tamilkeyboard.EmbeddedKeyboardController
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedKeyboardNativeTest {
    private fun find(view: View, text: String): View? {
        if (view is TextView && view.text.toString() == text) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i), text)?.let { return it }
        return null
    }
    @Test fun composeKeyboardUsesAvailableWidthAfterTypingAndLanguageChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val intent = Intent(context, WifiTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as WifiTestActivity
        var segments by mutableStateOf(emptyList<InlineSegment>())
        var width by mutableStateOf(320.dp)
        fun main(block: () -> Unit) { instrumentation.runOnMainSync(block); instrumentation.waitForIdleSync() }
        fun findKey(label: String): View? = find(activity.findViewById(android.R.id.content), label)
            ?: if (label == "q") find(activity.findViewById(android.R.id.content), "Q") else null
        fun key(label: String): View = findKey(label) ?: error("Key not found: $label")
        // Compose's first frame and later AndroidView layout can happen after the main queue is idle.
        fun awaitWidth(label: String, dp: Int) {
            val deadline = android.os.SystemClock.uptimeMillis() + 10_000
            while (android.os.SystemClock.uptimeMillis() < deadline) {
                var ready = false
                instrumentation.runOnMainSync {
                    val view = findKey(label)
                    val root = (view?.parent as? View)?.parent as? View
                    val expected = (dp * activity.resources.displayMetrics.density + .5f).toInt()
                    ready = root != null && kotlin.math.abs(root.width - expected) <= 1
                }
                if (ready) return
                Thread.sleep(50)
            }
            error("Keyboard not laid out at $dp dp for $label")
        }
        fun keyboardWidth(label: String): Int = ((key(label).parent as View).parent as View).width
        fun expectWidth(label: String, dp: Int) {
            val expected = (dp * activity.resources.displayMetrics.density + .5f).toInt()
            assertTrue("Keyboard must fill its Compose container", kotlin.math.abs(expected - keyboardWidth(label)) <= 1)
            assertTrue("Keys should have usable width", key(label).width >= expected / 15)
        }
        try {
            main {
                activity.setContent {
                    Box(Modifier.width(width)) {
                        EmbeddedTamilanKeyboard(segments, { text ->
                            val next = ComposerPolicy.replaceTrailingText(segments, text)
                            if (next == null) false else { segments = next; true }
                        }, { segments = ComposerPolicy.backspace(segments) }, {}, {})
                    }
                }
            }
            awaitWidth("q", 320)
            main { expectWidth("q", 320); assertTrue(key("q").performClick()) }
            awaitWidth("q", 320)
            main { expectWidth("q", 320); assertTrue(key("தமிழ்").performClick()) }
            awaitWidth("க", 320)
            main { expectWidth("க", 320); width = 280.dp }
            awaitWidth("க", 280)
            main { expectWidth("க", 280); assertTrue(key("EN").performClick()) }
            awaitWidth("q", 280)
            main { expectWidth("q", 280) }
        } finally { main { activity.finish() } }
    }

    @Test fun tamilCompositionBackspaceAndDrawingStayInsideApp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        var segments = emptyList<InlineSegment>()
        var draws = 0; var sends = 0
        lateinit var editor: InternalKeyboardEditor
        lateinit var controller: EmbeddedKeyboardController
        lateinit var root: View
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT; imeOptions = EditorInfo.IME_ACTION_SEND; initialSelStart = 0; initialSelEnd = 0 }
        fun main(block: () -> Unit) { instrumentation.runOnMainSync(block); instrumentation.waitForIdleSync() }
        try {
            main {
                editor = InternalKeyboardEditor(context, { text ->
                    val next = ComposerPolicy.replaceTrailingText(segments, text)
                    if (next == null) false else { segments = next; true }
                }, { segments = ComposerPolicy.backspace(segments) }, { sends++ })
                controller = EmbeddedKeyboardController(context, object : EmbeddedKeyboardController.Host {
                    override fun inputConnection(): InputConnection = editor
                    override fun editorInfo(): EditorInfo = info
                    override fun backspace() = editor.backspace()
                    override fun showDrawingPad() { draws++ }
                    override fun showAbout() = Unit
                })
                editor.onSelection = { a, b, c, d -> controller.onUpdateSelection(a, b, a, b, c, d) }
                controller.onStartInput(info, false)
                root = controller.onCreateInputView()
                controller.onStartInputView(info, false)
                editor.sync(segments)
            }
            main { assertTrue(find(root, "✎")!!.performClick()); assertEquals(1, draws) }
            main { assertTrue(find(root, "தமிழ்")!!.performClick()) }
            main { assertTrue(find(root, "க")!!.performClick()) }
            main { assertTrue(find(root, "கா")!!.performClick()) }
            assertEquals("கா", (segments.single() as InlineSegment.EnglishText).text)
            main { assertTrue(find(root, "↵")!!.performClick()); assertEquals(1, sends) }
            main { editor.backspace() }
            assertEquals("க", (segments.single() as InlineSegment.EnglishText).text)
        } finally {
            main { runCatching { controller.onFinishInput(); controller.onDestroy() }; runCatching { editor.close() } }
        }
    }
}
