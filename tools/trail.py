#!/usr/bin/env python3
"""Trail watch face generator: a trekking / geography face (topographic background, big 24 h clock, heart rate
zones from the watch, compass to the nearest fort, storm risk, flora). Reads the companion's field layout from
tools/fields.json (written by terra.py) and writes watchface2's art, fonts and watchface.xml.
usage: trail.py <watchface2/src/main> <dir with Barlow ttf files>"""
import json, math, os, shutil, sys
from xml.sax.saxutils import quoteattr
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
OUT, FONTS = sys.argv[1], sys.argv[2]
RES = os.path.join(OUT, 'res')
W, SS = 450, 2
for d in ('drawable-nodpi', 'raw', 'font', 'xml', 'values'):
    os.makedirs(os.path.join(RES, d), exist_ok=True)
for f in os.listdir(os.path.join(RES, 'drawable-nodpi')):
    os.remove(os.path.join(RES, 'drawable-nodpi', f))
FONT_FILES = {'barlow_medium': 'Barlow-Medium.ttf', 'barlow_semibold': 'Barlow-SemiBold.ttf',
              'barlow_sc_semibold': 'BarlowSemiCondensed-SemiBold.ttf'}
for name, f in FONT_FILES.items():
    shutil.copy(os.path.join(FONTS, f), os.path.join(RES, 'font', name + '.ttf'))

FIELDS = {n: (w, o) for n, w, o in json.load(open(os.path.join(HERE, 'fields.json')))['fields']}


def pil(name, size):
    return ImageFont.truetype(os.path.join(FONTS, FONT_FILES[name]), int(size * SS))


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


# ---------------------------------------------------------------- art
def background():
    g = Image.new('RGB', (W * SS, W * SS))
    px = g.load()
    for y in range(W * SS):
        t = y / (W * SS - 1)
        c = tuple(int((20, 44, 60)[i] * (1 - t) + (12, 26, 30)[i] * t) for i in range(3))
        for x in range(W * SS):
            px[x, y] = c
    d = ImageDraw.Draw(g)
    cx, cy = 0.7 * W * SS, 0.8 * W * SS
    for k in range(1, 16):
        pts = []
        for a in range(0, 361, 4):
            m = 1 + 0.13 * math.sin(a * math.pi / 45 + k * 0.7) + 0.08 * math.sin(a * math.pi / 23 + k)
            pts.append((cx + k * 17 * SS * m * math.cos(math.radians(a)), cy + k * 17 * SS * 0.75 * m * math.sin(math.radians(a))))
        d.line(pts, fill=(28, 56, 60) if k % 4 else (38, 72, 76), width=SS)
    for (x0, y0, x1, y1) in ((88, 192, 362, 218), (88, 224, 362, 250)):
        d.rounded_rectangle((x0 * SS, y0 * SS, x1 * SS, y1 * SS), radius=11 * SS, fill=(10, 24, 30), outline=(40, 78, 84), width=SS)
    heart(d, 116, 205, 16, (235, 80, 95))
    d.polygon([(322 * SS, 300 * SS), (334 * SS, 278 * SS), (346 * SS, 300 * SS)], fill=(190, 200, 215))
    m = Image.new('L', g.size, 0)
    ImageDraw.Draw(m).ellipse((2 * SS, 2 * SS, W * SS - 2 * SS, W * SS - 2 * SS), fill=255)
    out = Image.new('RGB', g.size, (0, 0, 0))
    out.paste(g, (0, 0), m)
    return out.resize((W, W), Image.LANCZOS)


def heart(d, x, y, s, col):
    r = s / 4
    d.ellipse(((x - 2 * r) * SS, (y - r * 1.6) * SS, x * SS, (y + r * 0.4) * SS), fill=col)
    d.ellipse((x * SS, (y - r * 1.6) * SS, (x + 2 * r) * SS, (y + r * 0.4) * SS), fill=col)
    d.polygon([((x - 2 * r + 0.15) * SS, (y - 0.1 * r) * SS), ((x + 2 * r - 0.15) * SS, (y - 0.1 * r) * SS), (x * SS, (y + 2.4 * r) * SS)], fill=col)


def heart_png(col, alpha=255):
    im = Image.new('RGBA', (40 * SS, 40 * SS), (0, 0, 0, 0))
    heart(ImageDraw.Draw(im), 20, 14, 28, col + (alpha,))
    return im.resize((40, 40), Image.LANCZOS)


ART = os.path.join(RES, 'drawable-nodpi')
bg = background()
bg.save(os.path.join(ART, 'bg.png'))
heart_png((235, 80, 95)).save(os.path.join(ART, 'heart_amb.png'))

# ---------------------------------------------------------------- xml
SAMPLE = {}
PREVIEW = []


def q(s):
    return quoteattr(s)


def T(x, y, template, params=(), size=20, color='#FFFFFF', font='barlow_sc_semibold', align='CENTER', width=None,
      launch=None, sample=None):
    if not params:
        params, template = ['"%s"' % template], '%s'
    h = size * 1.4
    w = width or size * 6
    bx = x - w / 2 if align == 'CENTER' else (x if align == 'START' else x - w)
    if sample is not None:
        PREVIEW.append((x, y, template.replace('%s', '{}').format(*sample) if isinstance(sample, (list, tuple)) else template.replace('%s', sample), size, color, font, align))
    ps = ''.join('<Parameter expression=%s/>' % q(p) for p in params)
    return ('<PartText x="%d" y="%d" width="%d" height="%d">%s<Text align="%s"><Font family="%s" size="%.1f" '
            'color="%s"><Template><![CDATA[%s]]>%s</Template></Font></Text></PartText>') % (
        round(bx), round(y - h / 2), round(w), round(h), ('<Launch target="%s"/>' % launch) if launch else '', align, font, size, color, template, ps)


def F(name, x, y, size, color, align='CENTER', width=None, font='barlow_sc_semibold', template='%s', sample=''):
    w, o = FIELDS[name]
    expr = 'subText([COMPLICATION.TEXT], %d, %d)' % (o, o + w)
    return T(x, y, template, [expr], size=size, color=color, font=font, align=align, width=width or w * size * 0.6,
             sample=[sample])


def nest(src, values, start):
    if len(values) == 1:
        return '"%s"' % values[0]
    return '([%s] == %d ? "%s" : %s)' % (src, start, values[0], nest(src, values[1:], start + 1))


DOW = nest('DAY_OF_WEEK', ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'], 1)
MON = nest('MONTH', ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'], 1)
# heart rate zones for age 27: max 220 - 27 = 193; zone edges at 60 / 70 / 80 / 90 %
HR = '[HEART_RATE] > 0 ? [HEART_RATE] : "--"'
ZONE = ('[HEART_RATE] <= 0 ? "" : ([HEART_RATE] < 116 ? "ZONE 1" : ([HEART_RATE] < 135 ? "ZONE 2" : '
        '([HEART_RATE] < 154 ? "ZONE 3" : ([HEART_RATE] < 174 ? "ZONE 4" : "ZONE 5"))))')
WXA = '[WEATHER.IS_AVAILABLE]'
TEMP = '%s ? round([WEATHER.TEMPERATURE]) : "--"' % WXA
RAIN = '%s ? round([WEATHER.CHANCE_OF_PRECIPITATION]) : "--"' % WXA
UV = '%s ? round([WEATHER.UV_INDEX]) : "--"' % WXA

ICE, GREEN, SOFT = '#96CDEB', '#78DC82', '#8C96A5'
active = [
    T(225, 46, '%s%s', ['[BATTERY_PERCENT]', '"%"'], size=11, color=GREEN, font='barlow_medium', width=60, launch='BATTERY_STATUS', sample=['98', '%']),
    T(225, 62, '%s  %s %s', [DOW, '[DAY]', MON], size=20, color=ICE, font='barlow_semibold', width=220, launch='CALENDAR', sample=['SUN', '29', 'NOV']),
    ('<DigitalClock x="115" y="85" width="220" height="87"><TimeText x="0" y="0" width="220" height="87" format="hh:mm" '
     'hourFormat="24" align="CENTER"><Font family="barlow_semibold" size="72" color="#FFFFFF"/></TimeText></DigitalClock>'),
    T(128, 204, '%s', [HR], size=18, color='#FFFFFF', font='barlow_semibold', align='START', width=40, sample=['96']),
    T(152, 205, '%s', [ZONE], size=11, color='#FFA0AA', font='barlow_medium', align='START', width=60, sample=['ZONE 2']),
    T(208, 204, 'UV %s', [UV], size=15, color='#FF8888', font='barlow_semibold', align='START', width=60, sample=['6']),
    T(290, 204, '%s steps', ['[STEP_COUNT]'], size=15, color='#FFFFFF', font='barlow_semibold', align='START', width=100, sample=['8420']),
    T(56, 278, '%s°', [TEMP], size=38, color='#FFFFFF', font='barlow_semibold', align='START', width=90, sample=['29']),
    T(60, 320, 'RAIN %s%%', [RAIN], size=12, color='#78BEFF', font='barlow_medium', align='START', width=100, sample=['0']),
]
data = [
    F('cdn', 225, 176, 14, '#FFB86B', width=220, font='barlow_medium', sample='SUNSET IN 5h 49m'),
    F('srise', 48, 236, 13, '#FFBE78', sample='06:49', width=44),
    F('sset', 402, 236, 13, '#FF966E', sample='17:56', width=44),
    F('theat', 350, 237, 13, '#FFC85A', align='END', width=110, sample='HEAT: CAUTION'),
    F('dew', 60, 303, 12, SOFT, align='START', width=100, font='barlow_medium', template='%s', sample='DEW 19°'),
    F('thead', 225, 286, 13, '#FFFFFF', font='barlow_semibold', width=40, sample='40°'),
    F('thlab', 225, 328, 12, '#BED7E1', width=160, sample='FACING NE · 12:08'),
    F('alt', 352, 289, 19, '#FFFFFF', align='START', width=80, font='barlow_semibold', template='%s m', sample='740'),
    F('tsun', 316, 312, 12, '#FFD666', align='START', width=100, font='barlow_medium', sample='SUN 187° S'),
    F('tmoon', 316, 328, 12, '#C8BEFF', align='START', width=120, font='barlow_medium', sample='MOON 98° E · 73%'),
    F('tpres', 316, 344, 12, '#C8D2E1', align='START', width=100, font='barlow_medium', sample='1017 hPa'),
    F('tl1', 225, 364, 14, '#FFFFFF', width=300, font='barlow_semibold', sample='SINHAGAD FORT 9 km NW · 1,312 m'),
    F('tl2', 225, 381, 13, '#78E68C', width=280, font='barlow_medium', sample='STORM LOW · RAIN 24h 0 mm'),
    F('tl3', 225, 397, 12, '#AAE196', width=260, font='barlow_medium', sample='Teak · Karvy · Jamun · Lantana'),
    F('tl4', 225, 412, 11, '#8C96A5', width=200, font='barlow_medium', sample='Kp 2 · AQI 126'),
]


def slot(slot_id, name, provider, ptype, supported, bound, body):
    return ('<ComplicationSlot x="0" y="0" width="450" height="450" slotId="%d" displayName="%s" supportedTypes="%s" '
            'isCustomizable="TRUE"><DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" '
            'primaryProvider="com.dmk.astrocompanion/com.dmk.astrocompanion.%s" primaryProviderType="%s"/>'
            '<BoundingBox x="%d" y="%d" width="%d" height="%d"/>%s<Variant mode="AMBIENT" target="alpha" value="0"/>'
            '</ComplicationSlot>') % (slot_id, name, supported, provider, ptype, bound[0], bound[1], bound[2], bound[3], body)


img = '<PartImage x="0" y="0" width="450" height="450"><Image resource="[COMPLICATION.%s]"/></PartImage>'
overlay = slot(1, 'Daylight and compass', 'CompassService', 'SMALL_IMAGE', 'SMALL_IMAGE PHOTO_IMAGE EMPTY', (0, 0, 450, 450),
                '<Complication type="SMALL_IMAGE">%s</Complication><Complication type="PHOTO_IMAGE">%s</Complication>'
                % (img % 'SMALL_IMAGE', img % 'PHOTO_IMAGE'))
datas = slot(0, 'Trail data', 'DataService', 'LONG_TEXT', 'LONG_TEXT EMPTY', (0, 0, 450, 450),
              '<Complication type="LONG_TEXT">%s</Complication><Complication type="EMPTY"></Complication>' % ''.join(data))

ambient = [
    T(225, 70, '%s  %s %s', [DOW, '[DAY]', MON], size=22, color='#7D8799', font='barlow_semibold', width=220),
    ('<DigitalClock x="115" y="110" width="220" height="110"><TimeText x="0" y="0" width="220" height="110" format="hh:mm" '
     'hourFormat="24" align="CENTER"><Font family="barlow_semibold" size="92" color="#C8CED8"/></TimeText></DigitalClock>'),
    '<PartImage x="165" y="258" width="40" height="40"><Image resource="heart_amb"/></PartImage>',
    T(208, 276, '%s', [HR], size=30, color='#C8CDD7', font='barlow_semibold', align='START', width=80),
    T(225, 330, '%s steps', ['[STEP_COUNT]'], size=20, color='#7D8799', font='barlow_medium', width=200),
]

xml = ('<?xml version="1.0" encoding="UTF-8"?>\n<WatchFace width="450" height="450">\n'
       '<Metadata key="CLOCK_TYPE" value="DIGITAL"/>\n<Metadata key="PREVIEW_TIME" value="10:08:32"/>\n'
       '<Scene backgroundColor="#FF000000">\n'
       '<Group name="back" x="0" y="0" width="450" height="450"><Variant mode="AMBIENT" target="alpha" value="0"/>'
       '<PartImage x="0" y="0" width="450" height="450"><Image resource="bg"/></PartImage></Group>\n'
       + overlay + '\n'
       '<Group name="active" x="0" y="0" width="450" height="450"><Variant mode="AMBIENT" target="alpha" value="0"/>\n'
       + '\n'.join(active) + '\n</Group>\n' + datas + '\n'
       '<Group name="ambient" x="0" y="0" width="450" height="450" alpha="0"><Variant mode="AMBIENT" target="alpha" value="255"/>\n'
       + '\n'.join(ambient) + '\n</Group>\n</Scene>\n</WatchFace>\n')
with open(os.path.join(RES, 'raw', 'watchface.xml'), 'w') as f:
    f.write(xml)

# ---------------------------------------------------------------- misc resources + preview
with open(os.path.join(RES, 'xml', 'watch_face_info.xml'), 'w') as f:
    f.write('<?xml version="1.0" encoding="utf-8"?>\n<WatchFaceInfo>\n    <Preview value="@drawable/preview" />\n'
            '    <MultipleInstancesAllowed value="false" />\n    <Editable value="true" />\n</WatchFaceInfo>\n')
with open(os.path.join(RES, 'values', 'strings.xml'), 'w') as f:
    f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="watch_face_name">Trail</string>\n</resources>\n')

prev = bg.resize((W * SS, W * SS), Image.LANCZOS)
pd = ImageDraw.Draw(prev)
for x, y, txt, size, color, font, align in PREVIEW:
    anchor = {'CENTER': 'mm', 'START': 'lm', 'END': 'rm'}[align]
    pd.text((x * SS, y * SS), txt, font=pil(font, size), fill=rgb(color), anchor=anchor)
pd.text((225 * SS, 128 * SS), '12:08', font=pil('barlow_semibold', 72), fill=(255, 255, 255), anchor='mm')
box = (30 * SS, 30 * SS, 420 * SS, 420 * SS)
pd.arc(box, 180, 360, fill=(60, 90, 100), width=3 * SS)
pd.arc(box, 180, 247, fill=(255, 200, 100), width=3 * SS)
prev = prev.resize((W, W), Image.LANCZOS)
prev.save(os.path.join(ART, 'preview.png'))
print('ok')
