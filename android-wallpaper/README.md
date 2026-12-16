# 近鉄 方向幕ライブ壁紙（Android）

`kintetsu-train/index.html` の近鉄方向幕（実物準拠の種別色・行先・RSG フォント）を、
Android のライブ壁紙として動かすアプリ。

待ち受けを見ている間だけ、設定した間隔で幕がモーターの回転のように切り替わる。

## 仕様

- 幕窓（金属枠・ガスケット・ガラス反射・蛍光灯のほんのりした灯り）を縦長画面の中央やや下に配置
- 画面表示中のみ動作（`onVisibilityChanged`）。消灯・非表示時はタイマーを止める
- 回転は実物の方向幕と同じモーターの加減速（`mechEase`、430ms）＋着地の小さな跳ね（160ms）
- 設定（壁紙選択画面の「設定」、またはアプリ一覧から）
  - 切替間隔：3秒 / 5秒 / 10秒 / 30秒 / 1分
  - 切替モード：順番 / ランダム / 時間帯連動
  - 路線：全路線 / 奈良・京都・橿原線 / 大阪・名古屋線 / 南大阪線
  - 幕の状態：きれい / 経年 / 年代物

## 構成

| ファイル | 役割 |
| --- | --- |
| `app/src/main/java/.../KintetsuWallpaperService.kt` | `WallpaperService`。可視状態・タイマー・回転アニメーション |
| `app/src/main/java/.../BoardRenderer.kt` | 幕の描画（種別枠・行先・経年・ガラス・蛍光灯） |
| `app/src/main/java/.../SettingsActivity.kt` | 設定画面（プレビュー付き） |
| `app/src/main/java/.../KintetsuData.kt` | 種別・行先データ（自動生成） |
| `app/src/main/assets/fonts/RSG-*.ttf` | 方向幕フォント（Web 版の woff2 を TTF 変換） |
| `tools/gen_kintetsu_data.py` | `kintetsu-train/index.html` から `KintetsuData.kt` を作り直すスクリプト |

## ビルド

GitHub Actions（`.github/workflows/build-kintetsu-wallpaper.yml`）が
`main` への push で `app-debug.apk` を作って artifact に上げる。

ローカルでビルドする場合：

```sh
cd android-wallpaper
gradle :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

## データの作り直し

Web 版の幕データを変えたとき：

```sh
python3 tools/gen_kintetsu_data.py     # KintetsuData.kt と assets/fonts を更新
```

## インストール（Galaxy）

1. `app-debug.apk` をスマホに転送
2. ファイルをタップして「提供元不明のアプリ」を許可してインストール
3. 「設定」→「壁紙とスタイル」→「壁紙を変更」→「ライブ壁紙」→「近鉄 方向幕ライブ壁紙」
4. プレビュー画面の「設定」から間隔・モード・路線・幕の状態を選ぶ
