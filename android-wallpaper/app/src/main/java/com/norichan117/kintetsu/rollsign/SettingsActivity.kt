package com.norichan117.kintetsu.rollsign

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

/**
 * ライブ壁紙の設定画面。
 * 壁紙選択画面の「設定」から、またはアプリ一覧から開ける。
 */
class SettingsActivity : Activity() {

    private val prefs by lazy { getSharedPreferences(WallpaperPrefs.NAME, Context.MODE_PRIVATE) }
    private lateinit var renderer: BoardRenderer
    private lateinit var preview: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderer = BoardRenderer(applicationContext)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF111315.toInt())
            val p = (resources.displayMetrics.density * 20).toInt()
            setPadding(p, p, p, p)
        }

        root.addView(title("近鉄 方向幕ライブ壁紙"))
        root.addView(
            note(
                "待ち受けを見ている間、方向幕がモーターの回転のように切り替わります。" +
                    "画面を消している間は止まるので、電池はほとんど減りません。"
            )
        )

        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14); bottomMargin = dp(6) }
        }
        root.addView(preview)

        val agingGroup = addSection(root, "幕の状態", WallpaperPrefs.AGING_LABELS, WallpaperPrefs.KEY_AGING)
        agingGroup.setOnCheckedChangeListener { group, checkedId ->
            val idx = group.indexOfChild(group.findViewById(checkedId))
            save(WallpaperPrefs.KEY_AGING, idx)
            drawPreview()
        }

        addSection(root, "切替間隔", WallpaperPrefs.INTERVAL_LABELS, WallpaperPrefs.KEY_INTERVAL, WallpaperPrefs.INTERVALS)
        root.addView(note("長くするほど、幕が変わる回数が減って電池にやさしくなります。"))

        addSection(root, "切替モード", WallpaperPrefs.MODE_LABELS, WallpaperPrefs.KEY_MODE, null, WallpaperPrefs.MODE_HINTS)

        addSection(root, "路線", WallpaperPrefs.LANE_LABELS, WallpaperPrefs.KEY_LANE)

        val setBtn = Button(this).apply {
            text = "この壁紙を設定する"
            setBackgroundColor(0xFF0075C2.toInt())
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(20) }
            setOnClickListener { openWallpaperChooser() }
        }
        root.addView(setBtn)

        root.addView(
            note(
                "うまく開かないときは、Galaxyの「設定」→「壁紙とスタイル」→「壁紙を変更」→" +
                    "「ライブ壁紙」から「近鉄 方向幕ライブ壁紙」を選んでください。"
            )
        )

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        drawPreview()
    }

    private fun openWallpaperChooser() {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this@SettingsActivity, KintetsuWallpaperService::class.java)
            )
        }
        runCatching { startActivity(intent) }
            .onFailure {
                runCatching {
                    startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                }
            }
    }

    private fun drawPreview() {
        val w = 1000
        val h = (w / BoardRenderer.AR).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val frame = KintetsuData.laneNara.firstNotNullOfOrNull { spec ->
            KintetsuData.type(spec.type)?.let { t ->
                BoardFrame(t, spec.dest?.let { KintetsuData.dest(it) })
            }
        }
        if (frame != null) {
            val win = RectF(0f, 0f, w.toFloat(), h.toFloat())
            renderer.drawFrameAt(c, win, frame, prefs.getInt(WallpaperPrefs.KEY_AGING, 0), 0f)
            renderer.drawGlass(
                c,
                BoardLayout(win, win, win, 0f),
                prefs.getInt(WallpaperPrefs.KEY_AGING, 0),
                0.5f
            )
        }
        preview.setImageBitmap(bmp)
    }

    /* ---------------- UI 部品 ---------------- */

    private fun addSection(
        parent: LinearLayout,
        titleText: String,
        labels: Array<String>,
        key: String,
        values: LongArray? = null,
        hints: Array<String>? = null
    ): RadioGroup {
        parent.addView(sectionTitle(titleText))
        val group = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }
        val current = if (values != null) prefs.getLong(key, -1L) else prefs.getInt(key, -1).toLong()
        for (i in labels.indices) {
            val rb = RadioButton(this).apply {
                text = labels[i]
                id = i + 1
                setTextColor(0xFFE8EAEC.toInt())
                textSize = 16f
            }
            group.addView(rb)
            val active = if (values != null) current == values[i] else current == i.toLong()
            if (active || (current < 0 && i == 0)) rb.isChecked = true
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            val idx = g.indexOfChild(g.findViewById(checkedId))
            if (values != null) {
                prefs.edit().putLong(key, values[idx]).apply()
            } else {
                prefs.edit().putInt(key, idx).apply()
            }
        }
        parent.addView(group)
        if (hints != null) {
            hints.forEach { parent.addView(normal("・$it")) }
        }
        return group
    }

    private fun save(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    private fun title(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.WHITE)
        textSize = 21f
        gravity = Gravity.START
    }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t
        setTextColor(0xFF7FD0FF.toInt())
        textSize = 15f
        setPadding(0, dp(22), 0, dp(2))
    }

    private fun note(t: String) = TextView(this).apply {
        text = t
        setTextColor(0xFF9AA3A8.toInt())
        textSize = 12.5f
        setPadding(0, dp(6), 0, 0)
    }

    private fun normal(t: String) = TextView(this).apply {
        text = t
        setTextColor(0xFF9AA3A8.toInt())
        textSize = 12.5f
        setPadding(dp(8), dp(2), 0, 0)
    }

    private fun dp(v: Int): Int = (resources.displayMetrics.density * v).toInt()
}
