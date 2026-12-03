package com.rpideas.secretmessage.preview.ui

import android.text.InputType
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
            main { assertTrue(find(root, "EN")!!.performClick()) }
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
