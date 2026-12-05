#!/usr/bin/env python3
"""Trail watch face generator: a trekking / geography face (topographic background, big 24 h clock, steps ring,
rotating place facts, terrain and sky backdrop drawn by the companion). Reads the companion's field layout from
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
    d.polygon([(322 * SS, 300 * SS), (334 * SS, 278 * SS), (346 * SS, 300 * SS)], fill=(190, 200, 215))
    m = Image.new('L', g.size, 0)
    ImageDraw.Draw(m).ellipse((2 * SS, 2 * SS, W * SS - 2 * SS, W * SS - 2 * SS), fill=255)
    out = Image.new('RGB', g.size, (0, 0, 0))
    out.paste(g, (0, 0), m)
    return out.resize((W, W), Image.LANCZOS)


ART = os.path.join(RES, 'drawable-nodpi')
bg = background()
bg.save(os.path.join(ART, 'bg.png'))

# ---------------------------------------------------------------- xml
SAMPLE = {}
PREVIEW = []
LAYOUT = []   # text items for the phone's live copy of the face


def q(s):
    return quoteattr(s)


def T(x, y, template, params=(), size=20, color='#FFFFFF', font='barlow_sc_semibold', align='CENTER', width=None,
      launch=None, sample=None, pre=''):
    if not params:
        params, template = ['"%s"' % template], '%s'
    bumped = size <= 12
    size = 13 if bumped else size
    h = size * 1.4
    w = (width or size * 6) * (1.15 if bumped else 1)
    bx = x - w / 2 if align == 'CENTER' else (x if align == 'START' else x - w)
    if sample is not None:
        PREVIEW.append((x, y, template.replace('%%', '%').replace('%s', '{}').format(*sample) if isinstance(sample, (list, tuple)) else template.replace('%%', '%').replace('%s', sample), size, color, font, align))
    ps = ''.join('<Parameter expression=%s/>' % q(p) for p in params)
    return ('<PartText x="%d" y="%d" width="%d" height="%d">%s%s<Text align="%s"><Font family="%s" size="%.1f" '
            'color="%s"><Template><![CDATA[%s]]>%s</Template></Font></Text></PartText>') % (
        round(bx), round(y - h / 2), round(w), round(h), pre, ('<Launch target="%s"/>' % launch) if launch else '', align, font, size, color, template, ps)


def F(name, x, y, size, color, align='CENTER', width=None, font='barlow_sc_semibold', template='%s', sample=''):
    w, o = FIELDS[name]
    LAYOUT.append(dict(off=o, w=w, x=x, y=y, size=13 if size <= 12 else size, color=color, align=align, font=font,
                       tpl=template, slot=-1))
    expr = 'subText([COMPLICATION.TEXT], %d, %d)' % (o, o + w)
    return T(x, y, template, [expr], size=size, color=color, font=font, align=align, width=width or w * size * 0.6,
             sample=[sample])


def nest(src, values, start):
    if len(values) == 1:
        return '"%s"' % values[0]
    return '([%s] == %d ? "%s" : %s)' % (src, start, values[0], nest(src, values[1:], start + 1))


DOW = nest('DAY_OF_WEEK', ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'], 1)
MON = nest('MONTH', ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'], 1)
WXA = '[WEATHER.IS_AVAILABLE]'
TEMP = '%s ? round([WEATHER.TEMPERATURE]) : "--"' % WXA
RAIN = '%s ? round([WEATHER.CHANCE_OF_PRECIPITATION]) : "--"' % WXA
UV = '%s ? round([WEATHER.UV_INDEX]) : "--"' % WXA


def _line(x1, y1, x2, y2, w, col):
    return '<Line startX="%.1f" startY="%.1f" endX="%.1f" endY="%.1f"><Stroke thickness="%.1f" color="%s" cap="ROUND"/></Line>' % (x1, y1, x2, y2, w, col)

def _hand(expr, length, w, col, tail=0):
    # 100x100 box centred on the dial centre; the hand points up and the box is rotated about its middle
    body = _line(50, 50 + tail, 50, 50 - length, w + 2.4, '#E6061024') + _line(50, 50 + tail, 50, 50 - length, w, col)
    return ('<PartDraw x="%d" y="%d" width="100" height="100" pivotX="0.5" pivotY="0.5" angle="0">'
            '<Transform target="angle" value=%s/>%s</PartDraw>') % (CX - 50, CY - 50, q(expr), body)

CX, CY, RAD = 225, 122, 44
_ticks = ''
for _k in range(12):
    _a = math.radians(_k * 30)
    _l = 8 if _k % 3 == 0 else 4
    _ticks += _line(50 + (RAD - _l) * math.sin(_a), 50 - (RAD - _l) * math.cos(_a),
                    50 + RAD * math.sin(_a), 50 - RAD * math.cos(_a), 2.2 if _k % 3 == 0 else 1.4, '#FFFFFF')
_ticks_out = _ticks
ANALOG = ('<PartDraw x="%d" y="%d" width="100" height="100">%s</PartDraw>' % (CX - 50, CY - 50, _ticks)
          + _hand('[HOUR_0_11] * 30 + [MINUTE] * 0.5', 25, 3.4, '#FFFFFF')
          + _hand('[MINUTE] * 6 + [SECOND] * 0.1', 37, 2.6, '#FFFFFF')
          + _hand('[SECOND] * 6', 40, 1.2, '#FFCD78', 8)
          + '<PartDraw x="%d" y="%d" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Fill color="#FFCD78"/></Ellipse></PartDraw>' % (CX - 5, CY - 5))

def _digital():
    """Big digital time that sits on the map: a soft dark shadow under bright digits, small seconds beside it, and a hairline
    under it that fills as the seconds pass (it empties again every minute)."""
    def clk(dx, dy, col, fmt, size, w, h, x0, y0, align='CENTER'):
        return ('<DigitalClock x="%d" y="%d" width="%d" height="%d"><TimeText x="0" y="0" width="%d" height="%d" format="%s" '
                'hourFormat="24" align="%s"><Font family="barlow_semibold" size="%d" color="%s"/></TimeText></DigitalClock>'
                % (x0 + dx, y0 + dy, w, h, w, h, fmt, align, size, col))
    x0, y0 = CX - 88, CY - 40
    out = ''
    for dx, dy in ((2, 2), (-1, 2), (2, -1)):
        out += clk(dx, dy, '#B3081426', 'hh:mm', 58, 176, 76, x0, y0)
    out += clk(0, 0, '#F4F8FC', 'hh:mm', 58, 176, 76, x0, y0)
    out += clk(1, 1, '#B3081426', 'ss', 17, 34, 24, CX + 62, CY - 26, 'START')
    out += clk(0, 0, '#B4D7F0', 'ss', 17, 34, 24, CX + 62, CY - 26, 'START')
    xa, xb, yl = CX - 70, CX + 58, CY + 36
    out += ('<PartDraw x="0" y="0" width="450" height="450">'
            + _line(xa, yl, xb, yl, 1.6, '#4DFFFFFF')
            + '<Line startX="%d" startY="%d" endX="%d" endY="%d"><Transform target="endX" value=%s/><Stroke thickness="2.6" color="#EBFFFFFF" cap="ROUND"/></Line>'
            % (xa, yl, xa + 1, yl, q('%d + %d * [SECOND] / 60' % (xa, xb - xa)))
            + '</PartDraw>')
    return out


DIGITAL = _digital()

ICE, GREEN, SOFT = '#96CDEB', '#78DC82', '#8C96A5'
STEPS_PCT = '([STEP_COUNT] >= 10000 ? 100 : round([STEP_COUNT] / 100))'
STEPS_END = '([STEP_COUNT] >= 10000 ? 360 : 360 * [STEP_COUNT] / 10000)'


def ring(end, color, thick, expr=None):
    tr = '<Transform target="endAngle" value=%s/>' % q(expr) if expr else ''
    return ('<PartDraw x="0" y="0" width="450" height="450"><Arc centerX="225" centerY="225" width="438" height="438" '
            'startAngle="0" endAngle="%d"><Stroke color="%s" thickness="%d" cap="ROUND"/>%s</Arc></PartDraw>') % (end, color, thick, tr)


ICE, GREEN, SOFT = '#96CDEB', '#78DC82', '#8C96A5'


def battery_ring():
    """Battery as a ring at the very edge: starts at the top, runs clockwise, length = percent. Blue above 50%,
    yellow 21-50%, orange-red 20% and below (a faint full circle behind it)."""
    def arc(color, cond=None, expr=None):
        tr = '<Transform target="alpha" value=%s/>' % q('%s ? 255 : 0' % cond) if cond else ''
        te = '<Transform target="endAngle" value=%s/>' % q(expr) if expr else ''
        return ('<PartDraw x="0" y="0" width="450" height="450">%s<Arc centerX="225" centerY="225" width="441" height="441" '
                'startAngle="0" endAngle="%d"><Stroke color="%s" thickness="4.5" cap="ROUND"/>%s</Arc></PartDraw>'
                % (tr, 360 if not expr else 1, color, te))
    e = '360 * [BATTERY_PERCENT] / 100'
    return (arc('#33FFFFFF')
            + arc('#3C9BFF', '[BATTERY_PERCENT] > 50', e)
            + arc('#FFD23C', '[BATTERY_PERCENT] > 20 && [BATTERY_PERCENT] <= 50', e)
            + arc('#FF5A32', '[BATTERY_PERCENT] <= 20', e))


active = [
    battery_ring(),
    T(225, 63, '%s  %s %s', [DOW, '[DAY]', MON], size=20, color=ICE, font='barlow_semibold', width=220, launch='CALENDAR', sample=['SUN', '29', 'NOV']),
    DIGITAL,
    T(226, 206, '%s steps   \u00b7   %s%%   \u00b7', ['[STEP_COUNT]', STEPS_PCT], size=15, color='#FFFFFF', align='END',
      font='barlow_semibold', width=150, sample=['8420', '84']),
    T(56, 278, '%s\u00b0', [TEMP], size=38, color='#FFFFFF', font='barlow_semibold', align='START', width=90, sample=['29']),
    T(60, 316, 'RAIN %s%%', [RAIN], size=12, color='#78BEFF', font='barlow_medium', align='START', width=100, sample=['0']),
]
GOLD, VIOLET, BLUE, MINT, WHITE = '#EBB450', '#BEA0F0', '#78B4FF', '#96C8A0', '#F0F0F0'


SLOTS = ['(S < 8 || (S >= 24 && S < 32) || (S >= 48 && S < 56))',
         '((S >= 8 && S < 16) || (S >= 32 && S < 40) || S >= 56)',
         '((S >= 16 && S < 24) || (S >= 40 && S < 48))']


def R(name, x, y, size, color, align, width, slotw, sample):
    """Three items packed side by side in a field: three texts on top of each other, one visible at a time
    (a new one every 8 seconds)."""
    w, o = FIELDS[name]
    out = []
    for i in range(3):
        LAYOUT.append(dict(off=o + slotw * i, w=slotw, x=x, y=y, size=13 if size <= 12 else size, color=color, align=align,
                           font='barlow_medium', tpl='%s', slot=i))
        cond = SLOTS[i].replace('S', '[SECOND]')
        pre = '<Transform target="alpha" value=%s/>' % q('%s ? 255 : 0' % cond)
        expr = 'subText([COMPLICATION.TEXT], %d, %d)' % (o + slotw * i, o + slotw * (i + 1))
        out.append(T(x, y, '%s', [expr], size=size, color=color, font='barlow_medium', align=align, width=width,
                     sample=[sample] if i == 0 else None, pre=pre))
    return ''.join(out)


data = [
    F('tloc', 225, 35, 11, '#C8D7E1', width=190, font='barlow_medium', sample='RAVET'),
    F('trl', 225, 49, 11, ICE, width=200, font='barlow_medium', sample='AKURDI 3 km NE \u00b7 NH48 2 km W'),
    F('tdl1', 78, 108, 12, GOLD, align='START', width=70, font='barlow_medium', sample='DAY 11h07'),
    F('tdl2', 78, 122, 12, MINT, align='START', width=70, font='barlow_medium', sample='+1m12s/day'),
    F('thum', 78, 136, 12, BLUE, align='START', width=70, font='barlow_medium', sample='HUM 61%'),
    F('tasc', 372, 108, 12, '#7FE0A0', align='END', width=80, font='barlow_medium', sample='ASC +120 m'),
    F('tdsc', 372, 122, 12, '#FFAA6E', align='END', width=80, font='barlow_medium', sample='DESC -85 m'),
    F('tvis', 372, 136, 12, WHITE, align='END', width=70, font='barlow_medium', sample='VIS 9 km'),
    F('tl4', 380, 171, 11, MINT, align='END', width=110, font='barlow_medium', sample='Kp 2 \u00b7 AQI 126'),
    F('te1', 160, 170, 12, '#78E68C', align='END', width=90, font='barlow_medium', sample='N W GHATS'),
    F('te2', 160, 183, 12, '#78E68C', align='END', width=90, font='barlow_medium', sample='FOREST'),
    F('cdn', 225, 176, 14, '#FFB86B', width=220, font='barlow_medium', sample='SUNSET IN 5h 49m'),
    F('srise', 48, 236, 13, '#FFBE78', sample='06:49', width=44),
    F('sset', 402, 236, 13, '#FF966E', sample='17:56', width=44),
    F('tgeo', 225, 238, 12, GOLD, width=262, font='barlow_medium', sample='BASALT \u00b7 SLOPE 6\u00b0 \u00b7 SOIL WET 38% \u00b7 LANDSLIDE LOW'),
    F('twind', 114, 262, 12, WHITE, align='START', width=64, font='barlow_medium', sample='WIND 12 NW'),
    F('tgust', 114, 277, 12, WHITE, align='START', width=64, font='barlow_medium', sample='GUST 24'),
    F('tcloud', 114, 292, 12, WHITE, align='START', width=64, font='barlow_medium', sample='CLOUD 18%'),
    F('tdist', 186, 262, 12, WHITE, align='START', width=56, font='barlow_medium', sample='PUNE \u00b7 MH'),
    R('rb', 392, 262, 12, VIOLET, 'END', 80, 14, 'NOON 12:25'),
    R('ra', 225, 306, 12, BLUE, 'CENTER', 110, 16, 'DURGA TEKDI 692m'),
    F('dew', 60, 303, 12, SOFT, align='START', width=100, font='barlow_medium', template='%s', sample='DEW 19\u00b0'),
    F('tseis', 232, 279, 12, '#FFAA6E', width=120, font='barlow_medium', sample='SEISMIC ZONE III'),
    T(232, 294, 'UV %s \u00b7 BURN %s min', ['round([WEATHER.UV_INDEX])', '([WEATHER.UV_INDEX] < 1.12 ? 60 : round(67 / [WEATHER.UV_INDEX]))'], size=12, color='#FFE678', font='barlow_medium', width=130,
      pre='<Transform target="alpha" value=%s/>' % q('(%s && [WEATHER.UV_INDEX] >= 1) ? 255 : 0' % WXA), sample=['6', '22']),
    T(232, 294, 'NO UV', size=12, color='#FFE678', font='barlow_medium', width=120,
      pre='<Transform target="alpha" value=%s/>' % q('(%s && [WEATHER.UV_INDEX] < 1) ? 255 : 0' % WXA)),
    F('tlc', 380, 186, 11, '#96D7FF', align='END', width=130, font='barlow_medium', sample='PLATEAU \u00b7 SAVANNA Aw'),
    F('tdy', 232, 206, 15, '#FFFFFF', align='START', font='barlow_semibold', width=100, sample='TODAY 42 km'),
    F('tfog', 211, 320, 11, '#BED7E1', font='barlow_medium', width=110, sample='BASE 625m \u00b7 FOG LOW'),
    F('alt', 352, 289, 19, '#FFFFFF', align='START', width=80, font='barlow_semibold', template='%s m', sample='740'),
    F('thr1', 392, 305, 12, '#FFC878', align='END', width=110, font='barlow_medium', sample='HEAT RISK LOW'),
    F('thr2', 392, 319, 12, '#BED7E1', align='END', width=110, font='barlow_medium', sample='FEELS 28\u00b0 \u00b7 WBGT 24'),
    F('tpres', 304, 333, 12, '#C8D2E1', align='START', width=100, font='barlow_medium', sample='1017 hPa'),
    R('rc', 386, 347, 10, '#82DC8C', 'END', 110, 16, 'W GHATS FOREST'),
    F('tl1', 225, 361, 14, '#FFFFFF', width=300, font='barlow_semibold', sample='SINHAGAD FORT 9 km NW \u00b7 1,312 m'),
    F('tl2', 225, 375, 13, '#78E68C', width=280, font='barlow_medium', sample='STORM LOW \u00b7 RAIN 24h 0 mm'),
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
    T(225, 290, '%s steps', ['[STEP_COUNT]'], size=24, color='#7D8799', font='barlow_medium', width=200),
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
box = (3 * SS, 3 * SS, 447 * SS, 447 * SS)
pd.arc(box, 0, 360, fill=(40, 60, 66), width=6 * SS)
pd.arc(box, -90, -90 + 360 * 0.842, fill=(120, 220, 130), width=6 * SS)
prev = prev.resize((W, W), Image.LANCZOS)
prev.save(os.path.join(ART, 'preview.png'))
print('ok')

# ---------------------------------------------------------------- layout for the phone app's live preview
ASSETS = os.path.join(HERE, '..', 'phone', 'src', 'main', 'assets')
os.makedirs(ASSETS, exist_ok=True)
with open(os.path.join(ASSETS, 'trail_layout.json'), 'w') as f:
    json.dump(LAYOUT, f, separators=(',', ':'))
