package com.norichan117.kintetsu.rollsign

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min

/** 幕1コマ分（種別＋行先）。けいはんな線は種別なしの黒幕。 */
data class BoardFrame(
    val type: KintetsuData.ServiceType,
    val dest: KintetsuData.Destination?,
    val keihanna: Boolean = false
)

object Aging {
    const val CLEAN = 0
    const val AGED = 1
    const val VINTAGE = 2
}

class BoardLayout(val win: RectF, val metal: RectF, val gasket: RectF, val boltR: Float)

class BoardRenderer(context: Context) {

    private val tfBold: Typeface = Typeface.createFromAsset(context.assets, "fonts/RSG-SemiBold.ttf")
    private val tfMedium: Typeface = Typeface.createFromAsset(context.assets, "fonts/RSG-Medium.ttf")
    private val tfFbBold: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val tfFb: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    private val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tfBold; isSubpixelText = true }
    private val pMedium = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tfMedium; isSubpixelText = true }
    private val pFbBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tfFbBold; isSubpixelText = true }
    private val pFb = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tfFb; isSubpixelText = true }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val glyphCache = HashMap<Char, Boolean>()

    /* RSG（Noto Sans JP）の字面：ベースラインから上 0.845em、下 0.085em */
    private val INK_TOP = 0.845f
    private val INK_BOTTOM = 0.085f
    private val LINE_FROM_TOP = 0.936f   /* line-height:1 の行頭からベースラインまで */

    companion object {
        val INK_WHITE = 0xFFFFFDF6.toInt()
        val INK_MAIN = 0xFF15170F.toInt()
        val INK_PRE = 0xFF191B15.toInt()
        val INK_EN = 0xFF23261C.toInt()
        val INK_MAIN_AGED = 0xFF1D1F17.toInt()
        val INK_EN_AGED = 0xFF242720.toInt()
        val WHITE_BOARD = 0xFFFFFFFF.toInt()
        val WANMAN_GREEN = 0xFF006352.toInt()
        const val AR = 4.0f
    }

    /* ---------------- 画面上の配置 ---------------- */

    fun layout(w: Float, h: Float): BoardLayout {
        val winW = w * 0.90f
        val winH = winW / AR
        val padG = winH * 0.040f
        val padM = winH * 0.052f
        val metalW = winW + 2f * (padG + padM)
        val metalH = winH + 2f * (padG + padM)
        val cx = w / 2f
        val cy = h * 0.56f
        val metal = RectF(cx - metalW / 2f, cy - metalH / 2f, cx + metalW / 2f, cy + metalH / 2f)
        val gasket = RectF(metal.left + padM, metal.top + padM, metal.right - padM, metal.bottom - padM)
        val win = RectF(gasket.left + padG, gasket.top + padG, gasket.right - padG, gasket.bottom - padG)
        return BoardLayout(win, metal, gasket, winH * 0.024f)
    }

    /* ---------------- 背景（待ち受けの壁） ---------------- */

    fun drawBackground(canvas: Canvas, w: Float, h: Float) {
        fill.reset()
        fill.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF1C2126.toInt(), 0xFF121618.toInt(), 0xFF07090A.toInt(), 0xFF0E1113.toInt()),
            floatArrayOf(0f, 0.34f, 0.82f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fill)

        fill.shader = RadialGradient(
            w * 0.50f, h * 0.10f, w * 1.05f,
            intArrayOf(0x1AFFFFFF, 0x0AFFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fill)

        fill.shader = RadialGradient(
            w * 0.5f, h * 0.42f, max(w, h) * 0.95f,
            intArrayOf(0x00000000, 0x00000000, 0x7A000000.toInt()),
            floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    /* ---------------- 幕窓（金属枠・ガスケット・ボルト） ---------------- */

    fun drawWindowShell(canvas: Canvas, lay: BoardLayout) {
        val m = lay.metal
        val r = (m.height() * 0.055f)

        /* 影 */
        for (i in 6 downTo 1) {
            fill.reset()
            fill.color = 0x00000000
            fill.style = Paint.Style.FILL
            fill.color = (0x0C000000 * i / 6)
            val g = m.height() * 0.012f * i
            canvas.drawRoundRect(
                RectF(m.left - g * 0.6f, m.top + m.height() * 0.10f + g, m.right + g * 0.6f, m.bottom + g * 1.2f),
                r + g, r + g, fill
            )
        }

        /* ステンレス枠 */
        fill.reset()
        fill.shader = LinearGradient(
            m.top, m.top, m.top, m.bottom,
            intArrayOf(0xFFB7BCBE.toInt(), 0xFF8B9295.toInt(), 0xFF656C6F.toInt(), 0xFF494F52.toInt(), 0xFF3B4144.toInt()),
            floatArrayOf(0f, 0.22f, 0.58f, 0.88f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(m, r, r, fill)
        fill.shader = null

        /* 上端のハイライト */
        fill.color = 0x8CFFFFFF.toInt()
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = m.height() * 0.006f
        canvas.drawRoundRect(RectF(m.left + r * 0.3f, m.top + fill.strokeWidth, m.right - r * 0.3f, m.bottom - r * 0.3f), r, r, fill)
        fill.style = Paint.Style.FILL

        /* ボルト */
        val br = lay.boltR
        val bxs = floatArrayOf(m.left + m.width() * 0.012f + br, m.right - m.width() * 0.012f - br)
        val bys = floatArrayOf(m.top + m.height() * 0.08f + br, m.bottom - m.height() * 0.08f - br)
        for (bx in bxs) for (by in bys) {
            fill.shader = RadialGradient(
                bx - br * 0.3f, by - br * 0.35f, br * 1.6f,
                intArrayOf(0xFFE6EAEB.toInt(), 0xFF8C9295.toInt(), 0xFF3E4446.toInt()),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by, br, fill)
        }
        fill.shader = null

        /* 黒いゴムパッキン */
        val gk = lay.gasket
        fill.shader = LinearGradient(
            gk.top, gk.top, gk.top, gk.bottom,
            intArrayOf(0xFF161616.toInt(), 0xFF080808.toInt(), 0xFF0D0D0D.toInt(), 0xFF1A1A1A.toInt()),
            floatArrayOf(0f, 0.46f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(gk, r * 0.7f, r * 0.7f, fill)
        fill.shader = null
        fill.style = Paint.Style.STROKE
        fill.strokeWidth = gk.height() * 0.012f
        fill.color = 0x14FFFFFF
        canvas.drawRoundRect(RectF(gk.left + fill.strokeWidth, gk.top + fill.strokeWidth, gk.right - fill.strokeWidth, gk.bottom - fill.strokeWidth), r * 0.7f, r * 0.7f, fill)
        fill.style = Paint.Style.FILL
    }

    /* ---------------- ガラス・蛍光灯 ---------------- */

    fun drawGlass(canvas: Canvas, lay: BoardLayout, aging: Int, lamp: Float, veil: Float = 0f) {
        val win = lay.win
        val w = win.width()
        val h = win.height()

        /* 点灯前・点灯途中の暗さ（フィルムの裏の蛍光灯がまだ点いていない状態） */
        if (veil > 0f) {
            fill.reset()
            fill.shader = RadialGradient(
                win.left + w * 0.5f, win.top + h * 0.46f, max(w, h) * 0.72f,
                intArrayOf(((0.42f * veil * 255).toInt() shl 24) or 0x001A2016, ((0.86f * veil * 255).toInt() shl 24) or 0x000E120C),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(win, fill)
            fill.shader = null
        }

        /* 蛍光灯の暖かい光だまり（幕の中央がほんのり浮く） */
        if (lamp > 0f) {
            fill.reset()
            fill.shader = RadialGradient(
                win.left + w * 0.5f, win.top + h * 0.47f, w * 0.62f,
                intArrayOf((0.13f * lamp * 255).toInt() shl 24 or 0x00FFFBEB, 0x00FFFBEB),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(win, fill)
            fill.shader = null
        }

        /* 内側の陰り（枠際・四隅が黒ずむ） */
        val vA = when (aging) { Aging.AGED -> 0.92f; Aging.VINTAGE -> 1f; else -> 0.55f }
        fill.reset()
        fill.shader = RadialGradient(
            win.left + w * 0.5f, win.top + h * 0.47f, max(w, h) * 0.62f,
            intArrayOf(0x00000000, 0x00000000, ((0.30f * vA * 255).toInt() shl 24), ((0.62f * vA * 255).toInt() shl 24)),
            floatArrayOf(0f, 0.52f, 0.80f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(win, fill)
        fill.shader = null

        /* 上下の縁の陰り */
        fill.shader = LinearGradient(
            win.top, win.top, win.top, win.bottom,
            intArrayOf(((0.55f * vA * 255).toInt() shl 24), 0x00000000, 0x00000000, ((0.58f * vA * 255).toInt() shl 24)),
            floatArrayOf(0f, 0.06f, 0.94f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(win, fill)
        fill.shader = null

        /* ガラスに映る光（上端の白い帯・斜めの反射） */
        fill.shader = LinearGradient(
            win.top, win.top, win.top, win.top + h * 0.16f,
            intArrayOf(0x2EFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(win.left, win.top, win.right, win.top + h * 0.16f, fill)
        fill.shader = null

        fill.shader = RadialGradient(
            win.left + w * 0.22f, win.top - h * 0.10f, w * 0.62f,
            intArrayOf(0x1CFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(win, fill)
        fill.shader = null

        /* 下辺に溜まる黄ばんだ反射 */
        fill.shader = LinearGradient(
            win.bottom - h * 0.22f, win.top, win.top, win.bottom,
            intArrayOf(0x00000000, 0x24504A24), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(win.left, win.bottom - h * 0.22f, win.right, win.bottom, fill)
        fill.shader = null
    }

    /* ---------------- 幕 1 コマ ---------------- */

    fun drawFrameAt(canvas: Canvas, win: RectF, frame: BoardFrame, aging: Int, dy: Float) {
        val w = win.width()
        val h = win.height()
        canvas.save()
        canvas.translate(win.left, win.top + dy)
        canvas.clipRect(0f, 0f, w, h)

        val dark = frame.keihanna && !frame.type.plain
        drawBoardBackground(canvas, w, h, aging, dark)

        if (frame.type.plain) {
            drawPlain(canvas, w, h, frame)
        } else if (frame.keihanna) {
            drawOnlyDestination(canvas, w, h, frame, aging)
        } else {
            val t = frame.type
            var blockW = 0f
            if (t.wanman) {
                blockW = 0.300f * w
                drawWanmanBlock(canvas, t, blockW, h)
            } else if (!t.none) {
                blockW = 0.395f * w
                if (t.invbox != null) drawSplitBlock(canvas, t, blockW, h, t.invbox == "head")
                else drawNormalBlock(canvas, t, blockW, h)
            }
            val destX = if (t.none) w * 0.035f else blockW + w * 0.014f
            val destW = w - destX - (if (t.none) w * 0.035f else w * 0.016f)
            frame.dest?.let { drawDestination(canvas, it, destX, destW, h, false, aging) }
        }

        drawFilmWear(canvas, w, h, aging, dark)
        canvas.restore()
    }

    private fun drawBoardBackground(canvas: Canvas, w: Float, h: Float, aging: Int, dark: Boolean) {
        fill.reset()
        val cx = w * 0.27f
        val cy = -h * 0.08f
        val rad = max(w, h) * 1.35f
        if (dark) {
            fill.shader = RadialGradient(
                cx, cy, rad,
                intArrayOf(0xFF3A3D3F.toInt(), 0xFF1C1E20.toInt(), 0xFF0D0E0F.toInt()),
                floatArrayOf(0f, 0.36f, 1f), Shader.TileMode.CLAMP
            )
        } else {
            val colors = when (aging) {
                Aging.AGED -> intArrayOf(0xFFF0EFE2.toInt(), 0xFFE6E4D7.toInt(), 0xFFD9D7C7.toInt(), 0xFFCDCBB9.toInt())
                Aging.VINTAGE -> intArrayOf(0xFFE9E7DA.toInt(), 0xFFDBD9C8.toInt(), 0xFFCAC8B3.toInt(), 0xFFB8B6A0.toInt())
                else -> intArrayOf(0xFFFDFCF2.toInt(), 0xFFF7F5E4.toInt(), 0xFFEFEEDC.toInt(), 0xFFE6E5D0.toInt())
            }
            fill.shader = RadialGradient(
                cx, cy, rad, colors,
                floatArrayOf(0f, 0.32f, 0.60f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null

        /* 布地の織り目（ごく薄い横筋） */
        fill.color = if (dark) 0x08FFFFFF else 0x0A786E50
        var y = 0f
        val step = max(2f, h * 0.012f)
        while (y < h) {
            canvas.drawRect(0f, y, w, y + step * 0.35f, fill)
            y += step
        }
    }

    /* 種別枠（特急・急行・準急・普通など） */
    private fun drawNormalBlock(canvas: Canvas, t: KintetsuData.ServiceType, w: Float, h: Float) {
        fill.reset()
        fill.color = t.color
        canvas.drawRect(0f, 0f, w, h, fill)

        val n = max(1, t.jp.length)
        val inkH = (if (n >= 4) 0.62f else 0.66f) * h
        val inkTop = h * 0.075f
        val jpSize = inkH / 0.94f
        val padX = w * 0.05f
        val fit = (w - padX * 2f) / (n * jpSize)
        val sx = min(0.86f, fit)
        val baseJp = inkTop + INK_TOP * jpSize
        drawCentered(canvas, t.jp, true, jpSize, INK_WHITE, -0.01f, w / 2f, baseJp, sx, 0f)

        val en = t.en
        if (en.isNotEmpty()) {
            val enSize = min(h * 0.17f, (w * 0.92f) / (max(1, en.length) * 0.60f))
            val nat = en.length * enSize * 0.60f
            var enLs = 0f
            if (nat < w * 0.90f && en.length > 1) enLs = min(enSize * 0.30f, (w * 0.90f - nat) / (en.length - 1))
            val baseEn = h - h * 0.015f - enSize * 0.02f
            drawCentered(canvas, en, false, enSize, INK_WHITE, enLs / enSize, w / 2f, baseEn, 1f, 0f)
        }
    }

    /* 4文字種別（快速急行・区間急行など）：白の大書き＋白抜きの縦2文字。
       寸法は実物写真（快速急行｜大阪上本町）の実測に合わせる：
       大書き字面高さ 0.685h、白抜き枠 0.68h×0.28h（縦:横＝1:0.412）、左右余白 0.095w、すき間 0.022w。 */
    private fun drawSplitBlock(canvas: Canvas, t: KintetsuData.ServiceType, w: Float, h: Float, invFirst: Boolean) {
        fill.reset()
        fill.color = t.color
        canvas.drawRect(0f, 0f, w, h, fill)

        val padX = w * 0.095f
        val gap = w * 0.022f
        var inkH = h * 0.685f
        var inkTop = h * 0.080f
        val boxH0 = h * 0.680f
        var boxTop = h * 0.090f
        var boxW = boxH0 * 0.412f
        var boxH = boxH0
        var rap = inkH / 0.94f
        val avail = w - padX * 2f - gap - boxW
        var sx = avail / (2f * rap)
        if (sx > 0.95f) sx = 0.95f
        if (sx < 0.68f) {
            var k = avail / (0.68f * 2f * rap)
            if (k < 0.40f) k = 0.40f
            inkH *= k; boxH *= k; boxW *= k; rap *= k
            sx = min(0.95f, (w - padX * 2f - gap - boxW) / (2f * rap))
            boxTop = (h - boxH) / 2f
            inkTop = (h - inkH) / 2f
        }
        val bigW = 2f * rap * sx
        val rowW = bigW + gap + boxW
        val left = (w - rowW) / 2f

        val boxLeft = if (invFirst) left else left + bigW + gap
        val bigLeft = if (invFirst) left + boxW + gap else left

        /* 白抜きの枠 */
        fill.color = WHITE_BOARD
        canvas.drawRect(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH, fill)

        val boxChars = if (invFirst) t.jp.substring(0, 2) else t.jp.substring(2, 4)
        val vSize = boxH * 0.44f
        val vPadTop = boxH * 0.004f
        val vPadBot = boxH * 0.055f
        val upperTop = boxTop + vPadTop + vSize * 0.03f
        val lowerBottom = boxTop + boxH - vPadBot
        val cx = boxLeft + boxW / 2f
        drawCentered(canvas, boxChars.substring(0, 1), true, vSize, t.color, 0f, cx, upperTop + INK_TOP * vSize, 0.82f, 0f)
        drawCentered(canvas, boxChars.substring(1, 2), true, vSize, t.color, 0f, cx, lowerBottom - INK_BOTTOM * vSize, 0.82f, 0f)

        /* 大書き（左寄せ） */
        val big = if (invFirst) t.jp.substring(2, 4) else t.jp.substring(0, 2)
        val baseBig = inkTop + INK_TOP * rap
        drawLeft(canvas, big, true, rap, INK_WHITE, 0f, bigLeft, baseBig, sx, 0.018f)

        val en = t.en
        if (en.isNotEmpty()) {
            val enSize = min(h * 0.160f, (w * 0.86f) / (en.length * 0.60f))
            val nat = en.length * enSize * 0.60f
            var enLs = 0f
            if (nat < w * 0.86f && en.length > 1) enLs = min(enSize * 0.22f, (w * 0.86f - nat) / (en.length - 1))
            drawCentered(canvas, en, false, enSize, INK_WHITE, enLs / enSize, w / 2f, h - h * 0.015f - enSize * 0.02f, 1f, 0f)
        }
    }

    /* ワンマン：上の白地に「ワンマン」、その下の色枠に「普　通 / LOCAL」 */
    private fun drawWanmanBlock(canvas: Canvas, t: KintetsuData.ServiceType, blockW: Float, h: Float) {
        val x = blockW * 0.030f
        val y = h * 0.058f
        val w = blockW * 0.94f
        val hh = h * 0.884f

        val bandH = hh * 0.275f
        val boxY = bandH + hh * 0.030f
        val boxH = hh - boxY

        /* 上段：ワンマン */
        val wmW = w * 0.76f
        val wmSize = min(bandH * 1.20f, wmW / 4f)
        prepareFor(true, wmSize, WANMAN_GREEN, 0f)
        val wmNat = measureChars("ワンマン", true, wmSize, 0f)
        val wmLs = if (wmNat < wmW) (wmW - wmNat) / 3f else 0f
        val wmInkH = wmSize * (INK_TOP + INK_BOTTOM) * 0.92f
        val wmTop = y + (bandH - wmInkH) / 2f
        val wmBase = wmTop + INK_TOP * wmSize * 0.92f
        canvas.save()
        canvas.scale(1f, 0.92f, x + w / 2f, wmBase)
        drawCentered(canvas, "ワンマン", true, wmSize, WANMAN_GREEN, wmLs / wmSize, x + w / 2f, wmBase, 1f, 0f)
        canvas.restore()

        /* 下段：種別色の枠 */
        fill.reset()
        fill.color = t.color
        canvas.drawRect(x, y + boxY, x + w, y + boxY + boxH, fill)

        val jpSize = boxH * 0.44f
        val jpLs = jpSize * 0.30f
        val jpNat = measureChars(t.jp, true, jpSize, jpLs / jpSize)
        val jpSX = min(1f, (w * 0.86f) / max(1f, jpNat))
        val jpTop = boxH * 0.06f
        drawCentered(canvas, t.jp, true, jpSize, INK_WHITE, jpLs / jpSize, x + w / 2f, y + boxY + jpTop + INK_TOP * jpSize, jpSX, 0f)

        val en = if (t.en.isEmpty()) "LOCAL" else t.en
        val enSize = min(boxH * 0.42f, (w * 0.92f) / (max(1, en.length) * 0.62f))
        val enNat = measureChars(en, true, enSize, 0f)
        val enLs = if (enNat < w * 0.91f) (w * 0.91f - enNat) / max(1, en.length - 1) else 0f
        drawCentered(canvas, en, true, enSize, INK_WHITE, enLs / enSize, x + w / 2f, y + boxY + boxH - boxH * 0.055f - enSize * 0.02f, 1f, 0f)
    }

    /* 回送・試運転：種別枠なしで中央に大きく */
    private fun drawPlain(canvas: Canvas, w: Float, h: Float, frame: BoardFrame) {
        val t = frame.type
        val color = if (frame.keihanna) 0xFFFBFAF4.toInt() else 0xFF1B1D17.toInt()
        val size = h * 0.70f
        val boxW = 4f * size
        val kx = min(1f, (w * 0.92f) / boxW)
        val en = t.en
        val enSize = min(h * 0.145f, (w * 0.90f) / (max(1, en.length) * 0.62f))
        val totalH = size + h * 0.035f + enSize
        val top = (h - totalH) / 2f
        val baseJp = top + INK_TOP * size

        canvas.save()
        canvas.scale(kx, 1f, w / 2f, baseJp)
        drawSpread(canvas, t.jp, size, color, w / 2f, baseJp, boxW)
        canvas.restore()

        if (en.isNotEmpty()) {
            drawCentered(canvas, en, false, enSize, color, 0.10f, w / 2f, top + size + h * 0.035f + INK_TOP * enSize, 1f, 0f)
        }
    }

    /* けいはんな線：種別なしの黒幕に行先だけ */
    private fun drawOnlyDestination(canvas: Canvas, w: Float, h: Float, frame: BoardFrame, aging: Int) {
        val d = frame.dest ?: return
        val destX = w * 0.035f
        val destW = w - destX * 2f
        drawDestination(canvas, d, destX, destW, h, true, aging)
    }

    /* 行先（冠称・大書き・小書き・英語） */
    private fun drawDestination(
        canvas: Canvas, d: KintetsuData.Destination, x: Float, w: Float, h: Float, onDark: Boolean, aging: Int
    ) {
        val head = d.head
        val tail = d.tail
        val pre = d.pre
        val en = d.en

        val cMain = when {
            onDark -> 0xFFFBFAF2.toInt()
            aging == Aging.CLEAN -> INK_MAIN
            aging == Aging.AGED -> 0xFF191B14.toInt()
            else -> INK_MAIN_AGED
        }
        val cPre = when {
            onDark -> 0xFFFBFAF2.toInt()
            aging == Aging.CLEAN -> INK_PRE
            aging == Aging.AGED -> 0xFF1E211A.toInt()
            else -> 0xFF242720.toInt()
        }
        val cEn = when {
            onDark -> 0xFFFBFAF2.toInt()
            aging == Aging.CLEAN -> INK_EN
            aging == Aging.AGED -> 0xFF1E211A.toInt()
            else -> INK_EN_AGED
        }

        val hasNote = d.noteA.isNotEmpty() || d.noteB.isNotEmpty()
        val twoChar = pre.isEmpty() && tail.isEmpty() && head.length == 2
        val TWO_GAP = 0.65f
        var cap = h * 0.70f
        if (hasNote) cap = h * 0.50f   /* 側面幕の注記（後部車両は 富田林 行）を下に収める */
        if (twoChar) cap = min(cap, w * 0.86f / (2f + TWO_GAP))
        val preR = if (pre == "大阪" || pre == "大和") 0.78f else 0.56f
        val gapEm = 0.05f
        val baseLsEm = -0.06f

        var s = cap
        var preSize = s * preR
        var preGap = s * gapEm

        fun widthAt(sz: Float, extraPx: Float): Float {
            var ww = 0f
            if (pre.isNotEmpty()) ww += measureChars(pre, true, sz * preR, 0f) + sz * gapEm
            ww += measureChars(head, true, sz, baseLsEm) + extraPx * max(0, head.length - 1)
            if (tail.isNotEmpty()) {
                ww += measureChars(tail, true, sz * 0.76f, baseLsEm * 0.76f) + max(0, tail.length - 1) * 0f + sz * 0.02f
                ww += extraPx * max(0, tail.length - 1)
            }
            return ww
        }

        val natFull = widthAt(s, if (twoChar) (TWO_GAP + 0.06f) * s else 0f)
        var kx = 1f
        if (natFull > w * 0.99f) kx = max(0.40f, (w * 0.99f) / natFull)

        var extra = 0f
        if (kx >= 1f) {
            if (twoChar) {
                extra = (TWO_GAP + 0.06f) * s
            } else if (pre.isEmpty() && head.length > 1) {
                val natW = widthAt(s, 0f)
                if (natW < w * 0.90f) extra = min((w * 0.94f - natW) / (head.length - 1), s * 0.80f)
            }
        }
        var lsMain = baseLsEm * s + extra

        /* 英語 */
        prepareFor(false, 1f, cEn, 0f)
        val enUnit = if (en.isNotEmpty()) measureChars(en, false, 1f, 0f) else 1f
        var enSize = min(if (hasNote) h * 0.105f else h * 0.145f, (w - 2f) / max(0.001f, enUnit))
        if (enSize < h * 0.05f) enSize = h * 0.05f
        var enLs = enSize * 0.035f
        if (head.length <= 2 && en.length > 1) {
            val enNat = measureChars(en, false, enSize, 0f)
            enLs = min(enSize * 0.45f, max(enSize * 0.035f, (w * 0.80f - enNat) / (en.length - 1)))
        }

        /* 全体が縦に収まるよう調整 */
        val gapJpEn = h * 0.018f
        var noteSize = if (hasNote) h * 0.112f else 0f
        val noteStation = noteSize * 1.26f
        val noteGap = if (hasNote) h * 0.026f else 0f
        val noteLineH = if (hasNote) noteSize * 1.18f else 0f
        val needH = s * 1.02f + gapJpEn + enSize * 1.34f + (if (hasNote) noteGap + noteLineH else 0f)
        val availH = h * 0.965f
        if (needH > availH) {
            val kf = availH / needH
            s *= kf; preSize *= kf; preGap *= kf; lsMain *= kf
            enSize *= kf; enLs *= kf
            noteSize *= kf
        }

        val totalH = s + gapJpEn + enSize + (if (hasNote) noteGap + noteSize * 1.18f else 0f)
        val top = (h - totalH) / 2f
        val baseJp = top + LINE_FROM_TOP * s
        val baseEn = top + s + gapJpEn + LINE_FROM_TOP * enSize
        val baseNote = top + s + gapJpEn + enSize + noteGap + LINE_FROM_TOP * noteSize

        prepareFor(true, s, cMain, 0f)
        val jpNat = widthAt(s, extra)
        canvas.save()
        if (kx < 1f) canvas.scale(kx, 1f, x + w / 2f, baseJp)
        var cx = x + w / 2f - jpNat / 2f
        if (pre.isNotEmpty()) {
            drawLeft(canvas, pre, true, preSize, cPre, 0f, cx, baseJp, 1f, 0f)
            cx += measureChars(pre, true, preSize, 0f) + preGap
        }
        drawLeft(canvas, head, true, s, cMain, lsMain / s, cx, baseJp, 1f, 0f)
        cx += measureChars(head, true, s, lsMain / s)
        if (tail.isNotEmpty()) {
            cx += s * 0.02f
            drawLeft(canvas, tail, true, s * 0.76f, cMain, baseLsEm, cx, baseJp, 1f, 0f)
        }
        canvas.restore()

        if (en.isNotEmpty()) {
            drawCentered(canvas, en, false, enSize, cEn, enLs / enSize, x + w / 2f, baseEn, 1f, 0f)
        }

        /* 側面幕の注記：「後部車両は [富田林] 行」（駅名だけ大きめ） */
        if (hasNote) {
            val stSize = noteSize * 1.26f
            val sep = noteSize * 0.34f
            prepareFor(true, noteSize, cMain, 0f)
            val wA = if (d.noteA.isNotEmpty()) measureChars(d.noteA, true, noteSize, 0f) else 0f
            val wB = if (d.noteB.isNotEmpty()) measureChars(d.noteB, true, stSize, 0f) else 0f
            val wC = if (d.noteC.isNotEmpty()) measureChars(d.noteC, true, noteSize, 0f) else 0f
            val totalW = wA + (if (wA > 0f && wB > 0f) sep else 0f) + wB + (if (wB > 0f && wC > 0f) sep else 0f) + wC
            var ncx = x + w / 2f - totalW / 2f
            if (d.noteA.isNotEmpty()) {
                drawLeft(canvas, d.noteA, true, noteSize, cMain, 0f, ncx, baseNote, 1f, 0f)
                ncx += wA + sep
            }
            if (d.noteB.isNotEmpty()) {
                drawLeft(canvas, d.noteB, true, stSize, cMain, 0f, ncx, baseNote, 1f, 0f)
                ncx += wB + sep
            }
            if (d.noteC.isNotEmpty()) {
                drawLeft(canvas, d.noteC, true, noteSize, cMain, 0f, ncx, baseNote, 1f, 0f)
            }
        }
    }

    /* 経年の汚れ（巻き取りの上下・斑・ススの筋） */
    private fun drawFilmWear(canvas: Canvas, w: Float, h: Float, aging: Int, dark: Boolean) {
        if (aging == Aging.CLEAN) return
        val k = if (aging == Aging.AGED) 1f else 1.35f
        fill.reset()

        if (!dark) {
            /* 上下に溜まる汚れ */
            fill.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(((0.16f * k * 255).toInt() shl 24) or 0x008A8468, 0x00000000, 0x00000000, ((0.18f * k * 255).toInt() shl 24) or 0x008A8468),
                floatArrayOf(0f, 0.14f, 0.86f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null

            /* ススの斑 */
            fill.shader = RadialGradient(
                w * 0.78f, h * 0.78f, h * 0.55f,
                intArrayOf(((0.10f * k * 255).toInt() shl 24) or 0x00706A50, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null

            fill.shader = RadialGradient(
                w * 0.12f, h * 0.22f, h * 0.40f,
                intArrayOf(0x00000000, ((0.09f * k * 255).toInt() shl 24) or 0x00706A50),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null
        } else {
            fill.color = ((0.10f * k * 255).toInt() shl 24) or 0x00D8CFA8
            canvas.drawRect(0f, 0f, w, h, fill)
        }
    }

    /* ---------------- 文字描画の道具 ---------------- */

    private fun prepareFor(bold: Boolean, size: Float, color: Int, strokeEm: Float) {
        val m = if (bold) pBold else pMedium
        val f = if (bold) pFbBold else pFb
        for (p in arrayOf(m, f)) {
            p.textSize = size
            p.color = color
            p.alpha = 255
            if (strokeEm > 0f) {
                p.style = Paint.Style.FILL_AND_STROKE
                p.strokeWidth = size * strokeEm
                p.strokeJoin = Paint.Join.ROUND
            } else {
                p.style = Paint.Style.FILL
                p.strokeWidth = 0f
            }
        }
    }

    private fun paintFor(bold: Boolean, ch: Char): Paint {
        val main = if (bold) pBold else pMedium
        val ok = glyphCache.getOrPut(ch) { main.hasGlyph(ch.toString()) }
        return if (ok) main else if (bold) pFbBold else pFb
    }

    private fun measureChars(text: String, bold: Boolean, size: Float, letterEm: Float): Float {
        prepareFor(bold, size, 0xFF000000.toInt(), 0f)
        var total = 0f
        for (i in text.indices) {
            val p = paintFor(bold, text[i])
            total += p.measureText(text, i, i + 1)
            if (i < text.length - 1) total += letterEm * size
        }
        return total
    }

    private fun drawChars(canvas: Canvas, text: String, bold: Boolean, size: Float, color: Int,
                          letterEm: Float, startX: Float, baseline: Float, strokeEm: Float) {
        prepareFor(bold, size, color, strokeEm)
        var x = startX
        for (i in text.indices) {
            val p = paintFor(bold, text[i])
            canvas.drawText(text, i, i + 1, x, baseline, p)
            x += p.measureText(text, i, i + 1) + letterEm * size
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, bold: Boolean, size: Float, color: Int,
                             letterEm: Float, centerX: Float, baseline: Float, scaleX: Float, strokeEm: Float) {
        if (text.isEmpty()) return
        prepareFor(bold, size, color, strokeEm)
        val wd = measureChars(text, bold, size, letterEm)
        canvas.save()
        if (scaleX != 1f) canvas.scale(scaleX, 1f, centerX, baseline)
        drawChars(canvas, text, bold, size, color, letterEm, centerX - wd / 2f, baseline, strokeEm)
        canvas.restore()
    }

    private fun drawLeft(canvas: Canvas, text: String, bold: Boolean, size: Float, color: Int,
                         letterEm: Float, leftX: Float, baseline: Float, scaleX: Float, strokeEm: Float) {
        if (text.isEmpty()) return
        canvas.save()
        if (scaleX != 1f) canvas.scale(scaleX, 1f, leftX, baseline)
        drawChars(canvas, text, bold, size, color, letterEm, leftX, baseline, strokeEm)
        canvas.restore()
    }

    /* 均等割り（回送・試運転） */
    private fun drawSpread(canvas: Canvas, text: String, size: Float, color: Int,
                           centerX: Float, baseline: Float, boxW: Float) {
        if (text.isEmpty()) return
        prepareFor(true, size, color, 0f)
        if (text.length == 1) {
            drawChars(canvas, text, true, size, color, 0f, centerX - measureChars(text, true, size, 0f) / 2f, baseline, 0f)
            return
        }
        val widths = FloatArray(text.length)
        var sum = 0f
        for (i in text.indices) {
            prepareFor(true, size, color, 0f)
            widths[i] = paintFor(true, text[i]).measureText(text, i, i + 1)
            sum += widths[i]
        }
        val step = (boxW - sum) / (text.length - 1)
        var x = centerX - boxW / 2f
        for (i in text.indices) {
            prepareFor(true, size, color, 0f)
            canvas.drawText(text, i, i + 1, x, baseline, paintFor(true, text[i]))
            x += widths[i] + step
        }
    }
}
