package com.example.gamepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Window overlay fokus-yang-membaca-gamepad.
 *
 * Di Android 12 (target device) AccessibilityService TIDAK bisa menerima onKeyEvent
 * (baru ada API 33) dan tidak pernah menerima motion event analog stick. Satu-satunya
 * cara membaca stik + tombol gamepad secara global adalah lewat View yang memegang
 * fokus input. Karena itu view ini focusable + FLAG_NOT_TOUCHABLE (sentuhan user
 * tetap tembus ke aplikasi di bawahnya, hanya gamepad yang ditangkap).
 *
 * Kursor yang digambar adalah pointer GAMBAR (bukan pointer sistem) karena app tidak
 * bisa memindahkan kursor sistem tanpa root. Aksi tap/scroll dieksekusi oleh service
 * lewat dispatchGesture() pada koordinat kursor ini.
 */
class GamepadOverlayView(context: Context) : View(context) {

    interface PadActionListener {
        fun onHome()
        fun onBack()
        fun onRecents()
        fun onTap(x: Float, y: Float)
        fun onLongPress(x: Float, y: Float)
        fun onScrollUp(x: Float, y: Float)
        fun onScrollDown(x: Float, y: Float)
        fun onScrollLeft(x: Float, y: Float)
        fun onScrollRight(x: Float, y: Float)
    }

    var listener: PadActionListener? = null

    var cursorX = 0f
    var cursorY = 0f

    private var selectionMode = false
    private var dPadDownCount = 0
    private var selX = 0f
    private var selY = 0f

    private val deadzone = 0.15f
    private val selStep = 64f

    // Kecepatan kursor per detik (integrasi berbasis frame, bukan per-event,
    // supaya gerakan mulus 60fps & tidak patah-patak walau laju event stik rendah/berubah-ubah).
    private var stickVX = 0f
    private var stickVY = 0f
    private var lastMoveNanos = 0L
    private var lastFrameNanos = 0L
    private val maxSpeedPxPerSec = 1750f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f }
    private val boxFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 59, 130, 246); style = Paint.Style.FILL }
    private val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3B82F6"); style = Paint.Style.STROKE; strokeWidth = 4f }
    private val cursorPath = Path()
    private val boxRect = RectF()

    private fun currentX(): Float = if (selectionMode) selX + selSize / 2f else cursorX
    private fun currentY(): Float = if (selectionMode) selY + selSize / 2f else cursorY
    private val selSize = 96f

    fun centerCursor() {
        cursorX = width / 2f
        cursorY = height / 2f
        selX = cursorX - selSize / 2f
        selY = cursorY - selSize / 2f
        invalidate()
    }

    // Loop animasi: gerakkan kursor tiap frame berdasarkan kecepatan stik terakhir.
    private val frameCb = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            if (lastFrameNanos != 0L) {
                val dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f
                if (frameTimeNanos - lastMoveNanos > 130_000_000L) { stickVX = 0f; stickVY = 0f }
                if (!selectionMode && (abs(stickVX) > deadzone || abs(stickVY) > deadzone)) {
                    cursorX = (cursorX + stickVX * maxSpeedPxPerSec * dt).coerceIn(0f, width.toFloat())
                    cursorY = (cursorY + stickVY * maxSpeedPxPerSec * dt).coerceIn(0f, height.toFloat())
                    invalidate()
                }
            }
            lastFrameNanos = frameTimeNanos
            android.view.Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameNanos = 0L
        android.view.Choreographer.getInstance().postFrameCallback(frameCb)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stickVX = 0f
        stickVY = 0f
        try {
            android.view.Choreographer.getInstance().removeFrameCallback(frameCb)
        } catch (_: Exception) {
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val l = listener ?: return false
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_Y -> { l.onHome(); return true }
            KeyEvent.KEYCODE_BUTTON_B -> { l.onBack(); return true }
            KeyEvent.KEYCODE_BUTTON_X -> { l.onRecents(); return true }
            KeyEvent.KEYCODE_BUTTON_A -> { l.onTap(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_THUMBL -> { l.onTap(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_THUMBR -> { l.onLongPress(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_DPAD_CENTER -> { l.onTap(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_L1 -> { l.onScrollUp(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { l.onScrollDown(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_L2 -> { l.onScrollLeft(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_BUTTON_R2 -> { l.onScrollRight(currentX(), currentY()); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.repeatCount == 0) enterSelection()
                moveSelection(keyCode)
                return true
            }
            else -> return false
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                dPadDownCount = (dPadDownCount - 1).coerceAtLeast(0)
                if (dPadDownCount == 0) { selectionMode = false; invalidate() }
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun enterSelection() {
        if (!selectionMode) {
            selX = cursorX - selSize / 2f
            selY = cursorY - selSize / 2f
            selectionMode = true
        }
        dPadDownCount++
    }

    private fun moveSelection(keyCode: Int) {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> selX -= selStep
            KeyEvent.KEYCODE_DPAD_RIGHT -> selX += selStep
            KeyEvent.KEYCODE_DPAD_UP -> selY -= selStep
            KeyEvent.KEYCODE_DPAD_DOWN -> selY += selStep
        }
        selX = selX.coerceIn(0f, (width - selSize).coerceAtLeast(0f))
        selY = selY.coerceIn(0f, (height - selSize).coerceAtLeast(0f))
        invalidate()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val src = event.source
        val isPad = (src and (android.view.InputDevice.SOURCE_JOYSTICK or android.view.InputDevice.SOURCE_GAMEPAD)) != 0
        if (!isPad) return super.onGenericMotionEvent(event)
        var moved = false

        // Stik kiri = kursor (simpan kecepatan; integrasi dilakukan di frame loop)
        val lx = event.getAxisValue(MotionEvent.AXIS_X)
        val ly = event.getAxisValue(MotionEvent.AXIS_Y)
        if (abs(lx) > deadzone || abs(ly) > deadzone) {
            stickVX = lx
            stickVY = ly
            lastMoveNanos = System.nanoTime()
            moved = true
        } else {
            stickVX = 0f
            stickVY = 0f
        }

        // Stik kanan = scroll vertikal/horizontal
        var rx = event.getAxisValue(MotionEvent.AXIS_Z)
        var ry = event.getAxisValue(MotionEvent.AXIS_RZ)
        if (abs(rx) < deadzone) rx = event.getAxisValue(MotionEvent.AXIS_RX)
        if (abs(ry) < deadzone) ry = event.getAxisValue(MotionEvent.AXIS_RY)
        val l = listener
        if (l != null && (abs(rx) > 0.5f || abs(ry) > 0.5f)) {
            if (abs(ry) >= abs(rx)) {
                if (ry > 0) l.onScrollDown(cursorX, cursorY) else l.onScrollUp(cursorX, cursorY)
            } else {
                if (rx > 0) l.onScrollRight(cursorX, cursorY) else l.onScrollLeft(cursorX, cursorY)
            }
            moved = true
        }

        if (moved) invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (selectionMode) {
            boxRect.set(selX, selY, selX + selSize, selY + selSize)
            canvas.drawRoundRect(boxRect, 16f, 16f, boxFill)
            canvas.drawRoundRect(boxRect, 16f, 16f, boxStroke)
        } else {
            canvas.save()
            canvas.translate(cursorX, cursorY)
            canvas.drawPath(buildCursorArrow(), fillPaint)
            canvas.drawPath(buildCursorArrow(), strokePaint)
            canvas.restore()
        }
    }

    private fun buildCursorArrow(): Path {
        cursorPath.reset()
        cursorPath.moveTo(0f, 0f)
        cursorPath.lineTo(0f, 36f)
        cursorPath.lineTo(9.5f, 27f)
        cursorPath.lineTo(16f, 41f)
        cursorPath.lineTo(22f, 38f)
        cursorPath.lineTo(15.5f, 24f)
        cursorPath.lineTo(27f, 24f)
        cursorPath.close()
        return cursorPath
    }
}
