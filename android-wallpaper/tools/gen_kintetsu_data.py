#!/usr/bin/env python3
"""近鉄方向幕アプリの幕データを Web 版から作り直す。

kintetsu-train/index.html の TYPES / DESTS と埋め込みフォント（woff2）を読み、
Android 用の KintetsuData.kt と assets/fonts/RSG-*.ttf を書き出す。

    python3 tools/gen_kintetsu_data.py

必要: fonttools（woff2 の展開に brotli）
"""
import base64
import json
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)                      # android-wallpaper/
REPO = os.path.dirname(ROOT)                      # リポジトリ直下
SRC = os.path.join(REPO, 'kintetsu-train', 'index.html')
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'norichan117', 'kintetsu', 'rollsign',
                   'KintetsuData.kt')
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'fonts')

# 路線ごとの幕の顔ぶれ（実物の幕に沿った組み合わせ）
POOLS = {
    'nara': [
        ('快速急行', '大阪難波'), ('快速急行', '神戸三宮'), ('快速急行', '奈良'),
        ('急行', '大阪難波'), ('急行', '奈良'), ('急行', '上本町'), ('急行', '橿原神宮前'),
        ('急行', '八木'), ('急行', '大和西大寺'), ('急行', '京都'),
        ('準急', '大阪難波'), ('準急', '大和西大寺'), ('準急', '学園前'),
        ('区間準急', '大阪難波'), ('区間準急', '大和西大寺'),
        ('普通', '大阪難波'), ('普通', '難波'), ('普通', '西大寺'), ('普通', '天理'),
        ('普通', '東花園'), ('普通', '新田辺'), ('普通', '生駒'), ('普通', '高の原'),
        ('特急', '奈良'), ('特急', '京都'),
        ('ワンマン', '王寺'), ('ワンマン', '西田原本'),
        ('なし', '学研奈良登美ヶ丘'), ('なし', 'コスモスクエア'), ('なし', '生駒'),
    ],
    'osaka': [
        ('快速急行', '名古屋'), ('区間快速', '名古屋'), ('急行', '名古屋'),
        ('急行', '名張'), ('急行', '青山町'), ('急行', '松阪'), ('急行', '宇治山田'),
        ('急行', '大阪上本町'), ('急行', '大和八木'), ('急行', '伊勢中川'),
        ('区間急行', '名張'), ('準急', '四日市'), ('準急', '名張'), ('準急', '大阪上本町'),
        ('普通', '津新町'), ('普通', '鳥羽'), ('普通', '高安'), ('普通', '布施'),
        ('特急', '賢島'), ('特急', '名古屋'),
        ('ワンマン', '平田町'), ('ワンマン', '湯の山温泉'),
    ],
    'minami': [
        ('快速急行', '大阪阿部野橋'), ('準急', '大阪阿部野橋'), ('準急', '河内長野'),
        ('準急', '橿原神宮前・富田林'), ('準急', '富田林（前部車両は橿原神宮前）'),
        ('急行', '吉野'), ('急行', '古市'), ('急行', '富田林'), ('急行', '藤井寺'),
        ('普通', '御所'), ('普通', '吉野口'), ('普通', '河内天美'), ('普通', '高田市'),
        ('普通', '下市口'), ('普通', '大和上市'),
    ],
}
SPECIALS = ['回送', '試運転']


def grab_array(source, name):
    i = source.index('var %s = [' % name)
    j = source.index('[', i)
    depth = 0
    instr = None
    for k in range(j, len(source)):
        c = source[k]
        if instr:
            if c == instr:
                instr = None
            continue
        if c in '\'"':
            instr = c
            continue
        if c == '[':
            depth += 1
        elif c == ']':
            depth -= 1
            if depth == 0:
                return source[j:k + 1]
    raise SystemExit('array %s not found' % name)


def to_obj(src):
    src = re.sub(r'/\*.*?\*/', '', src, flags=re.S)
    src = re.sub(r'//[^\n]*', '', src)
    src = re.sub(r'([{,\s])([A-Za-z_]\w*)\s*:', r'\1"\2":', src)
    src = src.replace("'", '"')
    src = re.sub(r',\s*}', '}', src)
    src = re.sub(r',\s*\]', ']', src)
    return json.loads(src)


def kcolor(hexs):
    return '0x%s.toInt()' % hexs.lstrip('#').upper()


def kstr(v):
    if v is None:
        return 'null'
    return '"' + v.replace('\\', '\\\\').replace('"', '\\"') + '"'


def split_dest(d):
    """Web 版と同じ冠称 / 大書き / 小書きの分割。併結準急は側面幕の表示（side）を使う。"""
    src = d.get('side') if isinstance(d.get('side'), dict) else d
    main = src.get('main') or d.get('main') or d['label']
    pre = src.get('pre') if 'pre' in src else (d.get('pre') or '')
    pre = pre or ''
    if not pre and main.startswith('大和') and len(main) > 2:
        pre, main = '大和', main[2:]
    head, tail = main, ''
    sp = src.get('sp') if 'sp' in src else d.get('sp')
    if sp and len(main) > len(sp) and main.endswith(sp):
        head, tail = main[:-len(sp)], sp
    return pre, head, tail


def dest_en(d):
    src = d.get('side') if isinstance(d.get('side'), dict) else d
    return src.get('en') or d.get('en') or ''


def dest_note(d):
    src = d.get('side') if isinstance(d.get('side'), dict) else d
    note = src.get('note') or d.get('note') or ['', '', '']
    return note + [''] * (3 - len(note))


def extract_fonts(source):
    pat = re.compile(
        r"font-family:'([^']+)';font-style:[^;]+;font-weight:(\d+);font-display:block;"
        r"src:url\(data:font/woff2;base64,([A-Za-z0-9+/=]+)\)")
    fonts = {}
    for m in pat.finditer(source):
        fam, weight, b64 = m.groups()
        fonts[(fam, weight)] = base64.b64decode(b64)
    return fonts


def main():
    source = open(SRC, encoding='utf-8').read()
    types = to_obj(grab_array(source, 'TYPES'))
    dests = to_obj(grab_array(source, 'DESTS'))
    labels = {d['label'] for d in dests}
    type_names = {t['jp'] for t in types}

    for lane, items in POOLS.items():
        for tjp, dl in items:
            if tjp not in type_names:
                raise SystemExit('unknown type: %s' % tjp)
            if dl is not None and dl not in labels:
                raise SystemExit('unknown destination: %s' % dl)

    type_lines = []
    for t in types:
        opts = []
        if t.get('plain'):
            opts.append('plain = true')
        if t.get('invbox'):
            opts.append('invbox = %s' % kstr(t['invbox']))
        if t.get('wanman'):
            opts.append('wanman = true')
        if t.get('none'):
            opts.append('none = true')
        opts_s = (', ' + ', '.join(opts)) if opts else ''
        type_lines.append('        ServiceType(%s, %s, %s%s),' % (
            kstr(t['jp']), kstr(t.get('en') or ''), kcolor(t['c']) if t.get('c') else '0', opts_s))

    dest_lines = []
    for d in dests:
        pre, head, tail = split_dest(d)
        nt = dest_note(d)
        dest_lines.append('        Destination(%s, %s, %s, %s, %s, %s, %s, %s, %s),' % (
            kstr(d['label']), kstr(pre), kstr(head), kstr(dest_en(d)), kstr(d['grp']), kstr(tail),
            kstr(nt[0]), kstr(nt[1]), kstr(nt[2])))

    def spec_block(lane):
        return '\n'.join('            FrameSpec(%s, %s),' % (kstr(t), kstr(d) if d else 'null')
                         for t, d in POOLS[lane])

    specials = '\n'.join('        FrameSpec(%s, null),' % kstr(x) for x in SPECIALS)

    body = '''package com.norichan117.kintetsu.rollsign

/*
 * 近鉄 方向幕ライブ壁紙 — 幕データ
 * train-rollsign/kintetsu-train/index.html の TYPES / DESTS（実物準拠）から自動生成。
 * 生成: android-wallpaper/tools/gen_kintetsu_data.py
 */
object KintetsuData {

    data class ServiceType(
        val jp: String,
        val en: String,
        val color: Int,
        val plain: Boolean = false,
        val invbox: String? = null,
        val wanman: Boolean = false,
        val none: Boolean = false
    )

    data class Destination(
        val label: String,
        val pre: String,
        val head: String,
        val en: String,
        val grp: String,
        val tail: String = "",
        val noteA: String = "",
        val noteB: String = "",
        val noteC: String = ""
    )

    data class FrameSpec(val type: String, val dest: String?)

    val types: List<ServiceType> = listOf(
%s
    )

    val dests: List<Destination> = listOf(
%s
    )

    private val destByLabel: Map<String, Destination> = dests.associateBy { it.label }
    private val typeByName: Map<String, ServiceType> = types.associateBy { it.jp }

    fun type(name: String): ServiceType? = typeByName[name]
    fun dest(label: String): Destination? = destByLabel[label]

    /* ---- 路線ごとの幕の顔ぶれ ---- */
    val laneNara: List<FrameSpec> = mutableListOf<FrameSpec>().apply {
        // nara
        addAll(listOf(
%s
        ))
    }

    val laneOsaka: List<FrameSpec> = mutableListOf<FrameSpec>().apply {
        // osaka
        addAll(listOf(
%s
        ))
    }

    val laneMinami: List<FrameSpec> = mutableListOf<FrameSpec>().apply {
        // minami
        addAll(listOf(
%s
        ))
    }

    val specials: List<FrameSpec> = listOf(
%s
    )
}
''' % ('\n'.join(type_lines), '\n'.join(dest_lines),
       spec_block('nara'), spec_block('osaka'), spec_block('minami'), specials)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, 'w', encoding='utf-8').write(body)
    print('wrote', OUT)

    # フォント（woff2 → TTF）
    from fontTools.ttLib import TTFont
    import io

    fonts = extract_fonts(source)
    os.makedirs(ASSETS, exist_ok=True)
    for weight, name in (('500', 'RSG-Medium.ttf'), ('600', 'RSG-SemiBold.ttf')):
        data = fonts.get(('RSG', weight))
        if data is None:
            raise SystemExit('font RSG %s not found' % weight)
        f = TTFont(io.BytesIO(data))
        f.flavor = None
        path = os.path.join(ASSETS, name)
        f.save(path)
        print('wrote', path)


if __name__ == '__main__':
    main()
