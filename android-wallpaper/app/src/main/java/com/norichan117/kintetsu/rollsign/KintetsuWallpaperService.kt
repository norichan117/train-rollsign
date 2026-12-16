package com.norichan117.kintetsu.rollsign

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

/**
 * 近鉄 方向幕ライブ壁紙。
 * 待ち受けを見ている間だけ、設定した間隔で幕がモーターの回転のように切り替わる。
 */
class KintetsuWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = KintetsuEngine()

    inner class KintetsuEngine : Engine(), Choreographer.FrameCallback {

        private val appContext: Context = this@KintetsuWallpaperService.applicationContext
        private val renderer = BoardRenderer(appContext)
        private val handler = Handler(Looper.getMainLooper())
        private val choreographer: Choreographer = Choreographer.getInstance()

        private var visible = false
        private var width = 0
        private var height = 0

        private var intervalMs = WallpaperPrefs.DEFAULT_INTERVAL
        private var mode = WallpaperPrefs.DEFAULT_MODE
        private var lane = WallpaperPrefs.DEFAULT_LANE
        private var aging = WallpaperPrefs.DEFAULT_AGING

        private var pool: List<BoardFrame> = emptyList()
        private var current: BoardFrame? = null
        private var pending: BoardFrame? = null

        private var rolling = false
        private var rollStart = 0L
        private var bouncing = false
        private var bounceStart = 0L

        /* 蛍光灯の点灯演出（幕が現れたとき、グロー球がチカチカして点く） */
        private var lampStrikeStart = 0L
        private var lampStriking = false
        private var lastHiddenAt = 0L

        private val prefs: SharedPreferences by lazy {
            appContext.getSharedPreferences(WallpaperPrefs.NAME, Context.MODE_PRIVATE)
        }

        private val prefsListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                loadPrefs()
                rebuildPool()
                draw()
            }

        private val switchRunnable = Runnable {
            if (visible && !rolling && !bouncing) startRoll()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            loadPrefs()
            rebuildPool()
            current = pool.firstOrNull() ?: fallbackFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.removeCallbacks(switchRunnable)
            choreographer.removeFrameCallback(this)
            runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) }
            rolling = false
            bouncing = false
            pending = null
            if (visible) {
                prefs.registerOnSharedPreferenceChangeListener(prefsListener)
                loadPrefs()
                rebuildPool()
                val cur = current
                if (cur == null || pool.none { it == cur }) current = pool.firstOrNull() ?: fallbackFrame()
                val now = SystemClock.uptimeMillis()
                /* しばらく待ち受けを見ていなかったときだけ、蛍光灯が点く演出から始める */
                if (lastHiddenAt == 0L || now - lastHiddenAt > LAMP_RESTART_GAP_MS) {
                    lampStriking = true
                    lampStrikeStart = now
                    choreographer.postFrameCallback(this)
                } else {
                    lampStriking = false
                }
                draw()
                scheduleNext()
            } else {
                lastHiddenAt = SystemClock.uptimeMillis()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            draw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            handler.removeCallbacks(switchRunnable)
            choreographer.removeFrameCallback(this)
        }

        override fun onDestroy() {
            handler.removeCallbacks(switchRunnable)
            choreographer.removeFrameCallback(this)
            runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) }
            super.onDestroy()
        }

        /* ---------------- 設定 ---------------- */

        private fun loadPrefs() {
            intervalMs = prefs.getLong(WallpaperPrefs.KEY_INTERVAL, WallpaperPrefs.DEFAULT_INTERVAL)
            mode = prefs.getInt(WallpaperPrefs.KEY_MODE, WallpaperPrefs.DEFAULT_MODE)
            lane = prefs.getInt(WallpaperPrefs.KEY_LANE, WallpaperPrefs.DEFAULT_LANE)
            aging = prefs.getInt(WallpaperPrefs.KEY_AGING, WallpaperPrefs.DEFAULT_AGING)
        }

        private fun rebuildPool() {
            val specs = when (lane) {
                WallpaperPrefs.LANE_NARA -> KintetsuData.laneNara
                WallpaperPrefs.LANE_OSAKA -> KintetsuData.laneOsaka
                WallpaperPrefs.LANE_MINAMI -> KintetsuData.laneMinami
                else -> KintetsuData.laneNara + KintetsuData.laneOsaka + KintetsuData.laneMinami
            }
            pool = specs.mapNotNull { frameOf(it.type, it.dest) } + KintetsuData.specials.mapNotNull { frameOf(it.type, it.dest) }
        }

        private fun fallbackFrame(): BoardFrame {
            return frameOf("普通", "大阪難波") ?: BoardFrame(
                KintetsuData.ServiceType("普通", "LOCAL", 0xFF0075C2.toInt()),
                null
            )
        }

        private fun frameOf(typeJp: String, destLabel: String?): BoardFrame? {
            val t = KintetsuData.type(typeJp) ?: return null
            val d = if (destLabel == null) null else KintetsuData.dest(destLabel) ?: return null
            val keihanna = t.none || (d != null && d.grp == "keihanna")
            return BoardFrame(t, d, keihanna)
        }

        /* ---------------- 次の幕 ---------------- */

        private fun pickNext(): BoardFrame? {
            val list = if (mode == WallpaperPrefs.MODE_TIME) timePool() else pool
            if (list.isEmpty()) return null
            return if (mode == WallpaperPrefs.MODE_SEQUENCE) {
                val i = list.indexOfFirst { it == current }
                if (i < 0) list.first() else list[(i + 1) % list.size]
            } else {
                val others = list.filter { it != current }
                (if (others.isEmpty()) list else others).random()
            }
        }

        private fun timePool(): List<BoardFrame> {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val specs: List<Pair<String, String?>> = when (hour) {
                in 5..8 -> listOf(
                    "快速急行" to "大阪難波", "急行" to "大阪難波", "準急" to "大阪難波",
                    "普通" to "大阪難波", "快速急行" to "奈良", "急行" to "名古屋",
                    "快速急行" to "大阪阿部野橋"
                )
                in 9..15 -> listOf(
                    "普通" to "奈良", "準急" to "大和西大寺", "急行" to "奈良",
                    "普通" to "東花園", "普通" to "津新町", "急行" to "吉野", "普通" to "御所"
                )
                in 16..20 -> listOf(
                    "快速急行" to "神戸三宮", "急行" to "大阪難波", "急行" to "名古屋",
                    "準急" to "四日市", "快速急行" to "大阪阿部野橋", "急行" to "古市",
                    "特急" to "京都"
                )
                in 21..23 -> listOf(
                    "普通" to "天理", "普通" to "西大寺", "準急" to "大阪難波",
                    "普通" to "御所", "急行" to "橿原神宮前"
                )
                else -> listOf(
                    "回送" to null, "試運転" to null, "普通" to "大和西大寺"
                )
            }
            val frames = specs.mapNotNull { frameOf(it.first, it.second) }
            val filtered = frames.filter { laneMatches(it) }
            return if (filtered.isEmpty()) frames else filtered
        }

        private fun laneMatches(f: BoardFrame): Boolean {
            if (lane == WallpaperPrefs.LANE_ALL) return true
            if (f.type.plain) return true
            val grp = f.dest?.grp ?: return true
            return when (lane) {
                WallpaperPrefs.LANE_NARA ->
                    grp in setOf("nara", "karasuma", "ikoma", "tawaramoto", "shigi", "keihanna", "hanshin")
                WallpaperPrefs.LANE_OSAKA ->
                    grp in setOf("osaka", "nagoya", "iga", "yoro", "hokusei", "yunoyama", "suzuka", "naibu")
                WallpaperPrefs.LANE_MINAMI ->
                    grp in setOf("minami", "domyoji")
                else -> true
            }
        }

        /* ---------------- 回転（タイマー） ---------------- */

        private fun scheduleNext() {
            handler.removeCallbacks(switchRunnable)
            if (visible) handler.postDelayed(switchRunnable, intervalMs)
        }

        private fun startRoll() {
            if (!visible || rolling) return
            val next = pickNext() ?: return
            if (next == current) {
                scheduleNext()
                return
            }
            pending = next
            rolling = true
            rollStart = SystemClock.uptimeMillis()
            choreographer.postFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!visible) return
            val now = SystemClock.uptimeMillis()
            var struck = false
            if (lampStriking && now - lampStrikeStart >= LAMP_STRIKE_MS) {
                lampStriking = false
                struck = true
            }
            if (rolling && now - rollStart >= rollMs()) {
                rolling = false
                current = pending ?: current
                pending = null
                bouncing = true
                bounceStart = now
            }
            if (bouncing && now - bounceStart >= BOUNCE_MS) {
                bouncing = false
                draw()
                scheduleNext()
                return
            }
            draw()
            if (rolling || bouncing || lampStriking) choreographer.postFrameCallback(this)
            if (struck) scheduleNext()
        }

        private fun rollMs(): Long = 430L

        /* グロー球式蛍光灯の点灯：チカッ → 間 → チカチカッ → ボワッと安定（CSSの keyframes と同じ形） */
        private fun lampVeil(p: Float): Float {
            val pos = floatArrayOf(0f, 0.03f, 0.07f, 0.11f, 0.14f, 0.33f, 0.38f, 0.42f, 0.46f, 0.50f,
                0.54f, 0.59f, 0.65f, 0.73f, 0.83f, 1f)
            val val_ = floatArrayOf(1f, 0.06f, 1f, 0.5f, 1f, 1f, 0.28f, 1f, 0.15f, 0.92f,
                0.08f, 0.66f, 0.05f, 0.42f, 0.02f, 0f)
            for (i in 1 until pos.size) {
                if (p <= pos[i]) {
                    val t = (p - pos[i - 1]) / (pos[i] - pos[i - 1])
                    return val_[i - 1] + (val_[i] - val_[i - 1]) * t
                }
            }
            return 0f
        }

        private fun mechEase(p: Float): Float {
            val a = 0.10f
            val d = 0.30f
            val v = 1f / (1f - a / 2f - d / 2f)
            if (p <= 0f) return 0f
            if (p >= 1f) return 1f
            if (p < a) return v * p * p / (2f * a)
            if (p < 1f - d) return v * (a / 2f + (p - a))
            val q = (1f - p) / d
            return 1f - v * d * q * q / 2f
        }

        /* ---------------- 描画 ---------------- */

        private fun draw() {
            if (width <= 0 || height <= 0) return
            val holder = surfaceHolder
            val canvas = try {
                holder.lockCanvas()
            } catch (t: Throwable) {
                null
            }
            if (canvas == null) return
            try {
                paintScene(canvas)
            } catch (t: Throwable) {
                /* サーフェスが閉じた・ロックできない場合は何もしない */
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun paintScene(c: Canvas) {
            val cur = current ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            val now = SystemClock.uptimeMillis()

            var progress = 0f
            if (rolling) {
                val p = ((now - rollStart).toFloat() / rollMs()).coerceIn(0f, 1f)
                progress = mechEase(p)
            }
            var bounceOff = 0f
            if (bouncing) {
                val p = ((now - bounceStart).toFloat() / BOUNCE_MS).coerceIn(0f, 1f)
                bounceOff = (sin(p * PI) * 7.0).toFloat() * (h / 900f).coerceIn(0.6f, 2.2f)
            }

            renderer.drawBackground(c, w, h)
            val lay = renderer.layout(w, h)
            renderer.drawWindowShell(c, lay)

            val winH = lay.win.height()
            c.save()
            c.clipRect(lay.win)
            val pnd = pending
            if (rolling && pnd != null) {
                renderer.drawFrameAt(c, lay.win, cur, aging, -progress * winH - bounceOff)
                renderer.drawFrameAt(c, lay.win, pnd, aging, (1f - progress) * winH - bounceOff)
            } else {
                renderer.drawFrameAt(c, lay.win, cur, aging, -bounceOff)
            }
            c.restore()

            var lamp = when (aging) {
                Aging.AGED -> 0.60f
                Aging.VINTAGE -> 0.75f
                else -> 0.38f
            }
            var veil = 0f
            if (lampStriking) {
                val p = ((now - lampStrikeStart).toFloat() / LAMP_STRIKE_MS).coerceIn(0f, 1f)
                veil = lampVeil(p)
                lamp *= (1f - veil)
            }
            renderer.drawGlass(c, lay, aging, lamp, veil)
        }
    }

    companion object {
        private const val BOUNCE_MS = 160L
        private const val LAMP_STRIKE_MS = 1350L
        /* これ以上見ていなかったときだけ点灯演出（ちょっとアプリを開いた程度では光り直さない） */
        private const val LAMP_RESTART_GAP_MS = 60_000L
    }
}
