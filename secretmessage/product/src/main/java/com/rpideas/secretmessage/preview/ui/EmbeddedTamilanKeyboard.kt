package com.rpideas.secretmessage.preview.ui

import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.text.SpannableStringBuilder
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.universalrp.tamilkeyboard.EmbeddedKeyboardController

/** Internal editor only: it never invokes Android's input-method picker or an external keyboard. */
@Composable
internal fun EmbeddedTamilanKeyboard(
    segments: List<InlineSegment>,
    onReplaceTrailingText: (String) -> Boolean,
    onBackspace: () -> Unit,
    onSend: () -> Unit,
    onDraw: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val replace by rememberUpdatedState(onReplaceTrailingText)
    val backspace by rememberUpdatedState(onBackspace)
    val send by rememberUpdatedState(onSend)
    val draw by rememberUpdatedState(onDraw)
    val currentVisible by rememberUpdatedState(visible)
    val editor = remember(context) { InternalKeyboardEditor(context, { replace(it) }, { backspace() }, { send() }) }
    val info = remember(editor) {
        EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEND
            initialSelStart = 0; initialSelEnd = 0
        }
    }
    val controller = remember(context, editor) {
        EmbeddedKeyboardController(context, object : EmbeddedKeyboardController.Host {
            override fun inputConnection(): InputConnection = editor
            override fun editorInfo(): EditorInfo = info
            override fun backspace() = editor.backspace()
            override fun showDrawingPad() = draw()
            override fun showAbout() {
                AlertDialog.Builder(context).setTitle("Tamilan Keyboard · தமிழன் விசைப்பலகை")
                    .setMessage("Built into Secret Message. Suggestions use included offline word lists; nothing is sent to another keyboard. " +
                        "The lists are modified selections from wordfreq 3.1.1 by Robyn Speer; licence and notices are included in the app.\n\n" +
                        "இது செயலிக்குள் இயங்கும் விசைப்பலகை. சொல் பரிந்துரைகள் சாதனத்திலேயே செயல்படும்.")
                    .setPositiveButton(android.R.string.ok, null).show()
            }
        }).also { keyboard ->
            editor.onSelection = { start, end, composingStart, composingEnd ->
                keyboard.onUpdateSelection(start, end, start, end, composingStart, composingEnd)
            }
            keyboard.onStartInput(info, false)
        }
    }
    DisposableEffect(lifecycle, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> controller.onFinishInputView(false)
                Lifecycle.Event.ON_RESUME -> if (currentVisible) controller.onStartInputView(info, false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.onFinishInputView(true); controller.onFinishInput(); controller.onDestroy()
            editor.close()
        }
    }
    LaunchedEffect(visible, controller) {
        if (visible && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) controller.onStartInputView(info, false)
        else controller.onFinishInputView(false)
    }
    // The original IME receives an exact window width. AndroidView otherwise measures this
    // weighted-key layout at its intrinsic width, which can shrink again when suggestions render.
    AndroidView(modifier = modifier.fillMaxWidth(), factory = {
        controller.onCreateInputView().also { if (currentVisible) controller.onStartInputView(info, false) }
    }, update = { editor.sync(segments) })
}

/** Only the trailing text segment is editable; drawings and preceding segments stay untouched. */
internal class InternalKeyboardEditor(
    context: Context,
    private val replace: (String) -> Boolean,
    private val deletePrevious: () -> Unit,
    private val send: () -> Unit,
) : BaseInputConnection(View(context), true) {
    private val buffer = SpannableStringBuilder()
    private val handler = Handler(Looper.getMainLooper())
    private var accepted = ""
    private var closed = false
    var onSelection: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> }

    init { Selection.setSelection(buffer, 0) }
    override fun getEditable(): Editable = buffer
    override fun beginBatchEdit(): Boolean = !closed
    override fun endBatchEdit(): Boolean = !closed

    private fun publish(): Boolean {
        if (closed) return false
        val next = buffer.toString()
        val ok = replace(next)
        if (ok) accepted = next else {
            BaseInputConnection.removeComposingSpans(buffer)
            buffer.replace(0, buffer.length, accepted)
            Selection.setSelection(buffer, buffer.length)
        }
        notifySelection()
        return ok
    }
    private fun notifySelection() {
        handler.post {
            if (!closed) onSelection(Selection.getSelectionStart(buffer), Selection.getSelectionEnd(buffer),
                BaseInputConnection.getComposingSpanStart(buffer), BaseInputConnection.getComposingSpanEnd(buffer))
        }
    }
    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        if (closed || !super.setComposingText(text, newCursorPosition)) false else publish()
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        if (closed || !super.commitText(text, newCursorPosition)) false else publish()
    override fun setComposingRegion(start: Int, end: Int): Boolean =
        if (closed || !super.setComposingRegion(start, end)) false else { notifySelection(); true }
    override fun finishComposingText(): Boolean =
        if (closed || !super.finishComposingText()) false else { notifySelection(); true }
    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
        if (closed || !super.deleteSurroundingText(beforeLength, afterLength)) false else publish()
    override fun performEditorAction(actionCode: Int): Boolean {
        if (closed || actionCode != EditorInfo.IME_ACTION_SEND) return false
        send(); return true
    }
    fun backspace() {
        if (closed) return
        if (buffer.isEmpty()) { deletePrevious(); return }
        if (super.deleteSurroundingTextInCodePoints(1, 0)) publish()
    }
    fun sync(segments: List<InlineSegment>) {
        if (closed) return
        val text = (segments.lastOrNull() as? InlineSegment.EnglishText)?.text.orEmpty()
        if (text == buffer.toString()) { accepted = text; return }
        BaseInputConnection.removeComposingSpans(buffer)
        buffer.replace(0, buffer.length, text)
        Selection.setSelection(buffer, buffer.length)
        accepted = text
        notifySelection()
    }
    fun close() {
        closed = true; handler.removeCallbacksAndMessages(null)
        BaseInputConnection.removeComposingSpans(buffer); buffer.clear(); accepted = ""
    }
}
