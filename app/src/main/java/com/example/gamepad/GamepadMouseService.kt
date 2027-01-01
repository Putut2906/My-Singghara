package com.example.gamepad

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Engine "Gamepad Mouse" untuk My Singghara.
 *
 * Strategi (tanpa root, targetSdk 34, device Android 12):
 *  - Tombol gamepad & analog stik dibaca lewat overlay View yang memegang fokus
 *    (GamepadOverlayView), BUKAN lewat AccessibilityService.onKeyEvent yang baru
 *    tersedia API 33 dan tak pernah menerima motion event stik.
 *  - Aksi nyata (tap / scroll / long-press) dijalankan lewat dispatchGesture(),
 *    Home/Back/Recent lewat performGlobalAction().
 *  - "Auto-off saat game": service memantau TYPE_WINDOW_STATE_CHANGED; jika paket
 *    foreground terdeteksi game (FLAG_IS_GAME atau masuk daftar manual) overlay
 *    dilepas agar controller bebas dipakai game, dan dipasang lagi saat keluar.
 *  - Kursor adalah pointer gambar, bukan pointer sistem (app tak bisa memindahkan
 *    pointer sistem tanpa root).
 */
class GamepadMouseService : AccessibilityService(), GamepadOverlayView.PadActionListener {

    private var wm: WindowManager? = null
    private var overlay: GamepadOverlayView? = null
    private var screenW = 1080
    private var screenH = 1920
    private var currentForeground: String = ""
    private var scrollBusy = false
    private var scrollStart = 0L

    companion object {
        @Volatile
        var instance: GamepadMouseService? = null
            private set

        private const val PREFS = "gamepad_mouse_prefs"
        private const val KEY_ACTIVE = "active"
        private const val KEY_AUTO_OFF = "auto_off_game"
        private const val KEY_EXEMPT = "exempt_games"

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val mine = "${context.packageName}/${GamepadMouseService::class.java.name}"
            return enabled.split(':').any { it.equals(mine, ignoreCase = true) }
        }

        fun openAccessibilitySettings(context: Context) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }

        private fun prefs(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun isActive(context: Context): Boolean =
            prefs(context).getBoolean(KEY_ACTIVE, true)

        fun setActive(context: Context, value: Boolean) {
            prefs(context).edit().putBoolean(KEY_ACTIVE, value).apply()
            instance?.applyActiveState()
        }

        fun isAutoOffGame(context: Context): Boolean =
            prefs(context).getBoolean(KEY_AUTO_OFF, true)

        fun setAutoOffGame(context: Context, value: Boolean) {
            prefs(context).edit().putBoolean(KEY_AUTO_OFF, value).apply()
            instance?.applyActiveState()
        }

        fun getExemptGames(context: Context): Set<String> =
            prefs(context).getStringSet(KEY_EXEMPT, emptySet()) ?: emptySet()

        fun addExemptGame(context: Context, pkg: String) {
            val s = getExemptGames(context).toMutableSet()
            s.add(pkg)
            prefs(context).edit().putStringSet(KEY_EXEMPT, s).apply()
        }

        fun removeExemptGame(context: Context, pkg: String) {
            val s = getExemptGames(context).toMutableSet()
            s.remove(pkg)
            prefs(context).edit().putStringSet(KEY_EXEMPT, s).apply()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val dm = resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        applyActiveState()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideOverlay()
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotEmpty() && pkg != currentForeground) {
                currentForeground = pkg
                applyActiveState()
            }
        }
    }

    override fun onInterrupt() {}

    /** Tampilkan/sembunyikan overlay sesuai master switch + aturan auto-off game. */
    fun applyActiveState() {
        val ctx = applicationContext ?: return
        val wantActive = isActive(ctx) && !isGameForeground(ctx)
        if (wantActive) {
            showOverlay()
            overlay?.requestFocus()
        } else {
            hideOverlay()
        }
    }

    val isOverlayActive: Boolean get() = overlay != null

    private fun isGameForeground(ctx: Context): Boolean {
        if (!isAutoOffGame(ctx)) return false
        val pkg = currentForeground
        if (pkg.isEmpty() || pkg == ctx.packageName) return false
        return isGamePackage(ctx, pkg)
    }

    private fun isGamePackage(ctx: Context, pkg: String): Boolean {
        if (getExemptGames(ctx).contains(pkg)) return true
        return try {
            val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
            (ai.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0
        } catch (_: Exception) {
            false
        }
    }

    private fun showOverlay() {
        if (overlay != null) return
        val view = GamepadOverlayView(this).apply {
            listener = this@GamepadMouseService
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // focusable (tanpa FLAG_NOT_FOCUSABLE) supaya gamepad tertangkap;
            // NOT_TOUCHABLE + NOT_TOUCH_MODAL supaya sentuhan user tembus.
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        try {
            wm?.addView(view, params)
            overlay = view
            view.post { view.centerCursor(); view.requestFocus() }
        } catch (_: Exception) {
            overlay = null
        }
    }

    private fun hideOverlay() {
        overlay?.let {
            it.listener = null
            try {
                wm?.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlay = null
    }

    // === PadActionListener ===

    override fun onHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun onBack() {
        // Overlay kita adalah jendela aktif/berfokus, sehingga GLOBAL_ACTION_BACK bisa
        // terserap ke overlay (bukan menavigasi aplikasi di belakangnya). Lepas fokus
        // sebentar agar "back" benar-benar mengenai aplikasi aktif, lalu pulihkan fokus
        // supaya gamepad tetap tertangkap.
        val v = overlay
        val w = wm
        val params = v?.layoutParams as? WindowManager.LayoutParams
        if (v == null || w == null || params == null) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { w.updateViewLayout(v, params) }
        v.post {
            performGlobalAction(GLOBAL_ACTION_BACK)
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            runCatching { w.updateViewLayout(v, params) }
            v.requestFocus()
        }
    }

    override fun onRecents() {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    override fun onTap(x: Float, y: Float) {
        val p = Path()
        val cx = x.coerceIn(1f, (screenW - 1).toFloat())
        val cy = y.coerceIn(1f, (screenH - 1).toFloat())
        p.moveTo(cx, cy)
        p.lineTo(cx + 1f, cy + 1f)
        dispatchGesture(GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(p, 0, 60)
        ).build(), null, null)
    }

    override fun onLongPress(x: Float, y: Float) {
        val p = Path()
        val cx = x.coerceIn(1f, (screenW - 1).toFloat())
        val cy = y.coerceIn(1f, (screenH - 1).toFloat())
        p.moveTo(cx, cy)
        p.lineTo(cx + 1f, cy + 1f)
        dispatchGesture(GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(p, 0, 600)
        ).build(), null, null)
    }

    override fun onScrollUp(x: Float, y: Float) = swipe(x, y, x, y - 340f)
    override fun onScrollDown(x: Float, y: Float) = swipe(x, y, x, y + 340f)
    override fun onScrollLeft(x: Float, y: Float) = swipe(x, y, x - 340f, y)
    override fun onScrollRight(x: Float, y: Float) = swipe(x, y, x + 340f, y)

    // Scroll berkelanjutan: satu gesture swipe harus selesai dulu sebelum berikutnya
    // agar tidak tumpang-tindih/antre (penyebab patah-patah). Ada guard waktu (900ms)
    // supaya tidak bisa macet bila callback tidak terpanggil.
    private fun swipe(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val now = System.currentTimeMillis()
        if (scrollBusy && now - scrollStart < 900) return
        scrollBusy = true
        scrollStart = now
        val p = Path()
        p.moveTo(fromX.coerceIn(0f, screenW.toFloat()), fromY.coerceIn(0f, screenH.toFloat()))
        p.lineTo(toX.coerceIn(0f, screenW.toFloat()), toY.coerceIn(0f, screenH.toFloat()))
        val gesture = GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(p, 0, 280)
        ).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(strokeDescription: GestureDescription.StrokeDescription?) { scrollBusy = false }
            override fun onCancelled(strokeDescription: GestureDescription.StrokeDescription?) { scrollBusy = false }
        }, null)
    }
}
