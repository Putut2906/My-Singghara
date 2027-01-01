package com.example.gamepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
 * fokus input. View ini focusable + FLAG_NOT_TOUCHABLE (sentuhan user tetap tembus,
 * hanya gamepad yang ditangkap).
 *
 * Kursor adalah pointer GAMBAR (bukan pointer sistem). Aksi tap/scroll/long-press
 * dieksekusi service lewat dispatchGesture() pada koordinat kursor.
 *
 * Pemetaan (label PlayStation, keycode Android):
 *  Segitiga(Y)=Home, Bulat(B)=Back, Kotak(X)=Recent, Silang(A)/L3/Dpad-Center=Tap,
 *  R3=LongPress(menu), L1/R1=Scroll Atas/Bawah, L2/R2=Scroll Kiri/Kanan,
 *  D-Pad=Scroll (Atas/Bawah=vertikal, Kiri/Kanan=horizontal),
 *  Stik Kiri=kursor, Stik Kanan=Scroll vertikal/horizontal.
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

    private val deadzone = 0.18f
    private val scrollThreshold = 0.5f

    // Stik kiri -> kecepatan kursor (integrasi per-frame agar mulus).
    private var stickVX = 0f
    private var stickVY = 0f
    // Stik kanan -> kecepatan scroll (didorong dari frame loop, service anti-overlap).
    private var scrollVX = 0f
    private var scrollVY = 0f
    private var lastMoveNanos = 0L
    private var lastFrameNanos = 0L
    private val maxSpeedPxPerSec = 1750f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f }
    private val cursorPath = Path()

    fun centerCursor() {
        cursorX = width / 2f
        cursorY = height / 2f
        invalidate()
    }

    private val frameCb = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            if (lastFrameNanos != 0L) {
                val dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f
                // Input macet (stik dilepas tanpa event nol) -> nol-kan kecepatan.
                if (frameTimeNanos - lastMoveNanos > 130_000_000L) {
                    stickVX = 0f; stickVY = 0f; scrollVX = 0f; scrollVY = 0f
                }
                if (abs(stickVX) > deadzone || abs(stickVY) > deadzone) {
                    cursorX = (cursorX + stickVX * maxSpeedPxPerSec * dt).coerceIn(0f, width.toFloat())
                    cursorY = (cursorY + stickVY * maxSpeedPxPerSec * dt).coerceIn(0f, height.toFloat())
                    invalidate()
                }
                val l = listener
                if (l != null && (abs(scrollVX) > scrollThreshold || abs(scrollVY) > scrollThreshold)) {
                    if (abs(scrollVY) >= abs(scrollVX)) {
                        if (scrollVY > 0) l.onScrollDown(cursorX, cursorY) else l.onScrollUp(cursorX, cursorY)
                    } else {
                        if (scrollVX > 0) l.onScrollRight(cursorX, cursorY) else l.onScrollLeft(cursorX, cursorY)
                    }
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
        stickVX = 0f; stickVY = 0f; scrollVX = 0f; scrollVY = 0f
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
            KeyEvent.KEYCODE_BUTTON_A -> { l.onTap(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_BUTTON_THUMBL -> { l.onTap(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_BUTTON_THUMBR -> { l.onLongPress(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_DPAD_CENTER -> { l.onTap(cursorX, cursorY); return true }
            // Bumper = scroll vertikal, Trigger = scroll horizontal.
            KeyEvent.KEYCODE_BUTTON_L1 -> { l.onScrollUp(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { l.onScrollDown(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_BUTTON_L2 -> { l.onScrollLeft(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_BUTTON_R2 -> { l.onScrollRight(cursorX, cursorY); return true }
            // D-Pad = scroll (menggantikan selection box).
            KeyEvent.KEYCODE_DPAD_UP -> { l.onScrollUp(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { l.onScrollDown(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { l.onScrollLeft(cursorX, cursorY); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { l.onScrollRight(cursorX, cursorY); return true }
            else -> return false
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val src = event.source
        val isPad = (src and (android.view.InputDevice.SOURCE_JOYSTICK or android.view.InputDevice.SOURCE_GAMEPAD)) != 0
        if (!isPad) return super.onGenericMotionEvent(event)

        // Stik kiri -> kursor
        val lx = event.getAxisValue(MotionEvent.AXIS_X)
        val ly = event.getAxisValue(MotionEvent.AXIS_Y)
        if (abs(lx) > deadzone || abs(ly) > deadzone) {
            stickVX = lx; stickVY = ly
            lastMoveNanos = System.nanoTime()
        } else {
            stickVX = 0f; stickVY = 0f
        }

        // Stik kanan -> scroll
        var rx = event.getAxisValue(MotionEvent.AXIS_Z)
        var ry = event.getAxisValue(MotionEvent.AXIS_RZ)
        if (abs(rx) < deadzone) rx = event.getAxisValue(MotionEvent.AXIS_RX)
        if (abs(ry) < deadzone) ry = event.getAxisValue(MotionEvent.AXIS_RY)
        if (abs(rx) > deadzone || abs(ry) > deadzone) {
            scrollVX = rx; scrollVY = ry
            lastMoveNanos = System.nanoTime()
        } else {
            scrollVX = 0f; scrollVY = 0f
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save()
        canvas.translate(cursorX, cursorY)
        val p = buildCursorArrow()
        canvas.drawPath(p, fillPaint)
        canvas.drawPath(p, strokePaint)
        canvas.restore()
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
