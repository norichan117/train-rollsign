package com.norichan117.kintetsu.rollsign

/**
 * ライブ壁紙の設定値。設定画面（SettingsActivity）と壁紙（KintetsuWallpaperService）で共有する。
 */
object WallpaperPrefs {
    const val NAME = "kintetsu_wallpaper"

    const val KEY_INTERVAL = "interval_ms"
    const val KEY_MODE = "mode"
    const val KEY_LANE = "lane"
    const val KEY_AGING = "aging"

    const val DEFAULT_INTERVAL = 5000L
    const val DEFAULT_MODE = 0
    const val DEFAULT_LANE = 0
    const val DEFAULT_AGING = 0

    /* 切替間隔 */
    val INTERVALS = longArrayOf(3000L, 5000L, 10000L, 30000L, 60000L)
    val INTERVAL_LABELS = arrayOf("3秒", "5秒", "10秒", "30秒", "1分")

    /* 切替モード */
    const val MODE_SEQUENCE = 0
    const val MODE_RANDOM = 1
    const val MODE_TIME = 2
    val MODE_LABELS = arrayOf("順番", "ランダム", "時間帯連動")
    val MODE_HINTS = arrayOf(
        "幕が実物の方向幕と同じ順番で、くるくると回りながら次々に切り替わります。",
        "毎回ちがう幕が、くるくると回って出てきます。",
        "朝は快速急行、昼は普通、終電後は回送など、時間帯に合わせた幕が出ます。"
    )

    /* 路線 */
    const val LANE_ALL = 0
    const val LANE_NARA = 1
    const val LANE_OSAKA = 2
    const val LANE_MINAMI = 3
    val LANE_LABELS = arrayOf("全路線", "奈良・京都・橿原線", "大阪・名古屋線", "南大阪線")

    /* 幕の状態 */
    val AGING_LABELS = arrayOf("きれい", "経年", "年代物")
    val AGING_HINTS = arrayOf(
        "新品の幕。白い布地に鮮やかな種別色。",
        "長年使われて少し黒ずんだ幕。",
        "さらに色あせて、年代物の風合い。"
    )
}
