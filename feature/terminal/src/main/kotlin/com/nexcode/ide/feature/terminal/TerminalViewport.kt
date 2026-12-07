package com.nexcode.ide.feature.terminal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.text.InputType
import com.termux.terminal.TextStyle
import com.termux.view.TerminalRenderer
import kotlin.math.roundToInt

/** Renders the shared grid and forwards Android input to the PTY. */
internal class TerminalViewport(context: Context) : View(context) {
    private val backgroundPaint = Paint()
    private val renderer = TerminalRenderer(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics).roundToInt(),
        Typeface.MONOSPACE,
    )
    private val cellWidth = renderer.fontWidth
    private val cellHeight = renderer.fontLineSpacing
    private var scrollRemainder = 0f
    private var session: TerminalSession? = null
    private var drawnRevision = -1
    var onCharacter: (String, Boolean, Boolean) -> Unit = { _, _, _ -> }
    var onKey: (Int, Boolean, Boolean, Boolean) -> Boolean = { _, _, _, _ -> false }
    var onSelectText: () -> Unit = {}
    var onPaste: () -> Unit = {}

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scrollRemainder = 0f
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean = performClick()

        override fun onLongPress(e: MotionEvent) {
            onSelectText()
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            scrollRemainder += distanceY
            val rows = (scrollRemainder / cellHeight).toInt()
            if (rows != 0) {
                scrollRemainder -= rows * cellHeight
                scrollRows(rows)
            }
            return true
        }
    })

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        revealOnFocusHint = false
        contentDescription = "Terminal input and output"
    }

    fun bind(active: TerminalSession, theme: TerminalAppearance) {
        if (session !== active) {
            session = active
            drawnRevision = -1
            updateSize()
            if (hasFocus()) imm.restartInput(this)
        }
        if (active.appearance != theme) {
            theme.applyTo(active)
            active.appearance = theme
            invalidate()
        }
    }

    fun refresh(revision: Int) {
        if (drawnRevision == revision) return
        drawnRevision = revision
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateSize()
    }

    private fun updateSize() {
        val columns = ((width - paddingLeft - paddingRight) / cellWidth).toInt()
        val rows = (height - paddingTop - paddingBottom) / cellHeight
        if (columns < 4 || rows < 2) return
        session?.resize(TerminalSize(columns.coerceAtMost(256), rows.coerceAtMost(256),
            cellWidth.roundToInt(), cellHeight))
    }

    override fun onDraw(canvas: Canvas) {
        val active = session ?: return
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        backgroundPaint.color = active.emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
        canvas.clipRect(paddingLeft, paddingTop, width - paddingRight, height - paddingBottom)
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        renderer.render(active.emulator, canvas, active.viewportRow, -9999, -9999, -1, -1)
        canvas.restore()
    }

    private fun scrollRows(rows: Int) {
        val active = session ?: return
        if (active.emulator.isAlternateBufferActive) {
            repeat(kotlin.math.abs(rows).coerceAtMost(12)) {
                active.key(if (rows < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN)
            }
        } else {
            active.scrollTo(active.viewportRow + rows)
            invalidate()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(
            event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL,
        )
        return gestures.onTouchEvent(event) || super.onTouchEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(event)
        scrollRows((-3 * event.getAxisValue(MotionEvent.AXIS_VSCROLL)).roundToInt())
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        showKeyboard()
        return true
    }

    fun showKeyboard() {
        if (requestFocus()) imm.showSoftInput(this, 0)
    }

    private val imm get() = context.getSystemService(InputMethodManager::class.java)

    override fun getFocusedRect(rect: Rect) {
        val active = session ?: return super.getFocusedRect(rect)
        val x = paddingLeft + (active.emulator.cursorCol * cellWidth).toInt()
        val y = paddingTop + (active.emulator.cursorRow - active.viewportRow) * cellHeight
        val left = x.coerceIn(0, (width - 1).coerceAtLeast(0))
        val top = y.coerceIn(0, (height - cellHeight).coerceAtLeast(0))
        rect.set(left, top, (left + cellWidth.roundToInt()).coerceAtMost(width),
            (top + cellHeight).coerceAtMost(height))
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
            EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            private var composing = ""

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                composing = text?.take(MAX_PASTE_CHARS)?.toString().orEmpty()
                return true
            }

            override fun finishComposingText(): Boolean {
                if (composing.isNotEmpty()) onCharacter(safePaste(composing), false, false)
                composing = ""
                return true
            }

            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                composing = ""
                val committed = text?.take(MAX_PASTE_CHARS)?.toString().orEmpty()
                onCharacter(safePaste(committed), false, false)
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (composing.isNotEmpty()) {
                    composing = composing.dropLast(beforeLength.coerceIn(0, composing.length))
                } else {
                    repeat(beforeLength.coerceIn(0, 64)) { onKey(KeyEvent.KEYCODE_DEL, false, false, false) }
                    repeat(afterLength.coerceIn(0, 64)) { onKey(KeyEvent.KEYCODE_FORWARD_DEL, false, false, false) }
                }
                return true
            }

            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int) =
                deleteSurroundingText(beforeLength, afterLength)

            override fun performEditorAction(actionCode: Int) = onKey(KeyEvent.KEYCODE_ENTER, false, false, false)

            override fun performContextMenuAction(id: Int): Boolean {
                if (id != android.R.id.paste && id != android.R.id.pasteAsPlainText) return false
                onPaste()
                return true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyDown(keyCode, event)
        if (event.isCtrlPressed && event.isShiftPressed && keyCode == KeyEvent.KEYCODE_V) {
            onPaste()
            return true
        }
        if (onKey(keyCode, event.isCtrlPressed, event.isAltPressed, event.isShiftPressed)) return true
        val meta = event.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_MASK).inv()
        val codePoint = event.getUnicodeChar(meta)
        if (!Character.isValidCodePoint(codePoint) || codePoint == 0) return super.onKeyDown(keyCode, event)
        onCharacter(String(Character.toChars(codePoint)), event.isCtrlPressed, event.isAltPressed)
        return true
    }
}

internal data class TerminalAppearance(val foreground: Int, val background: Int, val cursor: Int, val dark: Boolean) {
    fun applyTo(session: TerminalSession) {
        val palette = session.emulator.mColors.mCurrentColors
        val basic = if (dark) darkAnsi else lightAnsi
        basic.copyInto(palette)
        palette[TextStyle.COLOR_INDEX_FOREGROUND] = foreground
        palette[TextStyle.COLOR_INDEX_BACKGROUND] = background
        palette[TextStyle.COLOR_INDEX_CURSOR] = cursor
    }

    private companion object {
        val darkAnsi = intArrayOf(
            0xff465669.toInt(), 0xffff7c78.toInt(), 0xff6adc88.toInt(), 0xffe9c269.toInt(),
            0xff79a8ff.toInt(), 0xffcb9dff.toInt(), 0xff69d3e5.toInt(), 0xffe6edf5.toInt(),
            0xff8190a1.toInt(), 0xffffa0a0.toInt(), 0xffa2efa8.toInt(), 0xffffdb83.toInt(),
            0xffa9c7ff.toInt(), 0xffe0bfff.toInt(), 0xff9ae4ee.toInt(), 0xffffffff.toInt(),
        )
        val lightAnsi = intArrayOf(
            0xff222d39.toInt(), 0xffa92c2c.toInt(), 0xff176536.toInt(), 0xff735200.toInt(),
            0xff234db3.toInt(), 0xff753a9c.toInt(), 0xff116675.toInt(), 0xff475766.toInt(),
            0xff526071.toInt(), 0xffa23536.toInt(), 0xff1f623b.toInt(), 0xff755100.toInt(),
            0xff2b53a4.toInt(), 0xff7a3e9c.toInt(), 0xff226373.toInt(), 0xff314051.toInt(),
        )
    }
}
