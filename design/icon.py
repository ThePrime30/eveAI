"""NymAsk app icon: a chat bubble asking a question, with the AI spark.

One geometry source (108x108 adaptive-icon canvas, safe zone = circle r33 around 54,54)
-> SVG (full icon, foreground, background, monochrome, maskable, rounded web icon)
-> Android vector drawables (ic_launcher_background / _foreground / _monochrome)
All shapes are plain paths, linear/radial gradients and strokes, so they map 1:1 to VectorDrawable.
"""

# ---------------------------------------------------------------- palette
BG0, BG1 = "#160F3A", "#4A2BC9"          # deep night indigo -> NymAsk violet (eveAI purple lineage)
GLOW = "#8B6CFF"                         # family violet glow (hub mark / NymLens)
BUB0, BUB1 = "#FFFFFF", "#DCD6FF"        # bubble: white -> lavender, like NymLens' card
INK = "#2A1F7A"                          # question mark ink
SPARK0, SPARK1 = "#FFE27A", "#FFB938"    # the AI spark, carried over from eveAI

# ---------------------------------------------------------------- geometry (108 canvas)
# Speech bubble: rounded body plus a tail at the lower left, one closed path.
BX0, BY0, BX1, BY1, BR = 28.0, 34.0, 74.0, 72.0, 15.0
import math
_a = math.radians(112)
TAIL = (48.5, BX0 + BR + BR * math.cos(_a), BY1 - BR + BR * math.sin(_a))  # tail root on bottom edge, re-entry point on the corner arc
BUBBLE = (
    f"M{BX0+BR},{BY0} H{BX1-BR} A{BR},{BR} 0 0 1 {BX1},{BY0+BR} V{BY1-BR} "
    f"A{BR},{BR} 0 0 1 {BX1-BR},{BY1} H{TAIL[0]} "
    f"C{TAIL[0]-1.6},{BY1+1.8} {TAIL[0]-5.0},{BY1+5.0} {TAIL[0]-9.6},{BY1+7.4} "
    f"C{TAIL[0]-10.9},{BY1+8.1} {TAIL[0]-12.0},{BY1+7.2} {TAIL[0]-11.4},{BY1+6.0} "
    f"C{TAIL[0]-10.4},{BY1+3.8} {TAIL[0]-10.2},{BY1+1.6} {TAIL[1]:.2f},{TAIL[2]:.2f} "
    f"A{BR},{BR} 0 0 1 {BX0},{BY1-BR} V{BY0+BR} A{BR},{BR} 0 0 1 {BX0+BR},{BY0} Z"
)
BUBBLE_SHADOW_DY = 2.2
FG_SCALE, FG_DX, FG_DY = 0.88, 0.6, 1.6   # composition fits the 66dp safe zone, optically centred
FG_G = f"translate({FG_DX},{FG_DY}) translate(54,54) scale({FG_SCALE}) translate(-54,-54)"
# Question mark: hook as a round-capped stroke, dot as a circle.
QX = 53.0
HOOK = "M43.6,47.6 C43.6,42.6 47.0,39.8 51.2,39.8 C55.6,39.8 58.8,42.6 58.8,46.6 C58.8,50.2 56.3,51.8 54.0,53.1 C52.1,54.2 51.2,55.4 51.2,57.8"
HOOK_W = 6.6
Q_S, Q_PIV = 0.9, (51.2, 53.0)   # question mark scaled inside the bubble
Q_G = f"translate({Q_PIV[0]},{Q_PIV[1]}) scale({Q_S}) translate({-Q_PIV[0]},{-Q_PIV[1]})"
DOT_C, DOT_R = (51.2, 65.0), 3.6
# Spark: four-point star on the bubble's top-right shoulder.
SC, SR, SK = (76.3, 31.7), 9.0, 0.22   # centre, radius, waist (fraction of radius)


def _f(v):
    return ("%.2f" % v).rstrip("0").rstrip(".")


def spark_path(c=SC, r=SR, k=SK):
    x, y = c; w = r * k
    F = _f
    return (f"M{F(x)},{F(y-r)} Q{F(x+w)},{F(y-w)} {F(x+r)},{F(y)} Q{F(x+w)},{F(y+w)} {F(x)},{F(y+r)} "
            f"Q{F(x-w)},{F(y+w)} {F(x-r)},{F(y)} Q{F(x-w)},{F(y-w)} {F(x)},{F(y-r)} Z")


def circle_path(c, r):
    x, y = c
    return f"M{_f(x-r)},{_f(y)} a{_f(r)},{_f(r)} 0 1 1 {_f(2*r)},0 a{_f(r)},{_f(r)} 0 1 1 {_f(-2*r)},0 Z"


# ---------------------------------------------------------------- SVG
def svg_defs(p=""):
    return f"""<defs>
<linearGradient id="{p}bg" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="108" y2="108"><stop offset="0" stop-color="{BG0}"/><stop offset="1" stop-color="{BG1}"/></linearGradient>
<radialGradient id="{p}glow" gradientUnits="userSpaceOnUse" cx="48" cy="44" r="52"><stop offset="0" stop-color="{GLOW}" stop-opacity=".55"/><stop offset=".6" stop-color="{GLOW}" stop-opacity=".12"/><stop offset="1" stop-color="{GLOW}" stop-opacity="0"/></radialGradient>
<linearGradient id="{p}bub" gradientUnits="userSpaceOnUse" x1="{BX0}" y1="{BY0}" x2="{BX1}" y2="{BY1+8}"><stop offset="0" stop-color="{BUB0}"/><stop offset="1" stop-color="{BUB1}"/></linearGradient>
<linearGradient id="{p}spk" gradientUnits="userSpaceOnUse" x1="{SC[0]}" y1="{SC[1]-SR}" x2="{SC[0]}" y2="{SC[1]+SR}"><stop offset="0" stop-color="{SPARK0}"/><stop offset="1" stop-color="{SPARK1}"/></linearGradient>
</defs>"""


def svg_background(p=""):
    return (f'<path d="M0,0h108v108h-108z" fill="url(#{p}bg)"/>'
            f'<path d="M0,0h108v108h-108z" fill="url(#{p}glow)"/>')


def svg_foreground(p=""):
    sx, sy = SC
    return (
        f'<g transform="{FG_G}">'
        f'<path d="{BUBBLE}" transform="translate(0,{BUBBLE_SHADOW_DY})" fill="#0A0628" fill-opacity=".28"/>'
        f'<path d="{BUBBLE}" fill="url(#{p}bub)"/>'
        f'<g transform="{Q_G}"><path d="{HOOK}" fill="none" stroke="{INK}" stroke-width="{HOOK_W}" stroke-linecap="round" stroke-linejoin="round"/>'
        f'<path d="{circle_path(DOT_C, DOT_R)}" fill="{INK}"/></g>'
        f'<path d="{spark_path()}" fill="url(#{p}spk)"/></g>'
    )


MONO_W = 4.6
def svg_mono(color="#000"):
    return (
        f'<g transform="{FG_G}">'
        f'<path d="{BUBBLE}" fill="none" stroke="{color}" stroke-width="{MONO_W}" stroke-linejoin="round"/>'
        f'<g transform="{Q_G}"><path d="{HOOK}" fill="none" stroke="{color}" stroke-width="{HOOK_W-0.6}" stroke-linecap="round" stroke-linejoin="round"/>'
        f'<path d="{circle_path(DOT_C, DOT_R-0.3)}" fill="{color}"/></g>'
        f'<path d="{spark_path()}" fill="{color}"/></g>'
    )




def svg_doc(inner, view="0 0 108 108", size=None, p=""):
    sz = f' width="{size}" height="{size}"' if size else ""
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}"{sz}>{svg_defs(p)}{inner}</svg>'


def svg_full(mask=None, size=None):
    """Full icon. mask: None (full bleed 108), 'circle', 'squircle', 'rounded' (cropped to the 72dp visible area)."""
    body = svg_background() + svg_foreground()
    if mask is None:
        return svg_doc(body, size=size)
    if mask == "circle":
        clip = '<circle cx="54" cy="54" r="36"/>'
    elif mask == "rounded":
        clip = '<rect x="18" y="18" width="72" height="72" rx="13.5"/>'
    else:  # superellipse-ish squircle
        clip = f'<path d="{squircle_path()}"/>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"'
            + (f' width="{size}" height="{size}"' if size else "") + ">"
            + svg_defs() + f'<clipPath id="m">{clip}</clipPath><g clip-path="url(#m)">{body}</g></svg>')


def squircle_path(cx=54, cy=54, r=36, n=5.0, steps=160):
    import math
    pts = []
    for i in range(steps):
        t = 2 * math.pi * i / steps
        c, s = math.cos(t), math.sin(t)
        x = cx + r * (abs(c) ** (2 / n)) * (1 if c >= 0 else -1)
        y = cy + r * (abs(s) ** (2 / n)) * (1 if s >= 0 else -1)
        pts.append(f"{x:.2f},{y:.2f}")
    return "M" + " L".join(pts) + " Z"


def svg_mono_doc(color="#000", bg=None, mask="circle", size=None):
    bgel = ""
    if bg:
        bgel = f'<path d="M0,0h108v108h-108z" fill="{bg}"/>'
    m = svg_mono(color)
    clip = '<circle cx="54" cy="54" r="36"/>' if mask == "circle" else f'<path d="{squircle_path()}"/>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"'
            + (f' width="{size}" height="{size}"' if size else "") + ">"
            + f'<clipPath id="m">{clip}</clipPath><g clip-path="url(#m)">{bgel}{m}</g></svg>')


# ---------------------------------------------------------------- Android VectorDrawable
def _hex8(c, a=1.0):
    return "#%02X%s" % (round(a * 255), c[1:].upper())


VD_HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n<!-- NymAsk launcher icon. Generated by design/icon.py, edit there. -->\n'
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
           '    xmlns:aapt="http://schemas.android.com/aapt"\n'
           '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n')


def _lin(x1, y1, x2, y2, stops):
    items = "".join(f'                <item android:offset="{o}" android:color="{c}" />\n' for o, c in stops)
    return ('        <aapt:attr name="android:fillColor">\n'
            f'            <gradient android:type="linear" android:startX="{x1}" android:startY="{y1}" android:endX="{x2}" android:endY="{y2}">\n'
            f'{items}            </gradient>\n        </aapt:attr>\n')


def _rad(cx, cy, r, stops):
    items = "".join(f'                <item android:offset="{o}" android:color="{c}" />\n' for o, c in stops)
    return ('        <aapt:attr name="android:fillColor">\n'
            f'            <gradient android:type="radial" android:centerX="{cx}" android:centerY="{cy}" android:gradientRadius="{r}">\n'
            f'{items}            </gradient>\n        </aapt:attr>\n')


def vd_background():
    return (VD_HEAD
            + '    <path android:pathData="M0,0h108v108h-108z">\n' + _lin(0, 0, 108, 108, [(0, _hex8(BG0)), (1, _hex8(BG1))]) + '    </path>\n'
            + '    <path android:pathData="M0,0h108v108h-108z">\n'
            + _rad(48, 44, 52, [(0, _hex8(GLOW, .55)), (0.6, _hex8(GLOW, .12)), (1, _hex8(GLOW, 0))]) + '    </path>\n'
            + '</vector>\n')


def _fg_group_open():
    return (f'    <group android:pivotX="54" android:pivotY="54" android:scaleX="{FG_SCALE}" android:scaleY="{FG_SCALE}" '
            f'android:translateX="{FG_DX}" android:translateY="{FG_DY}">\n')


def _q_group_open():
    return (f'        <group android:pivotX="{Q_PIV[0]}" android:pivotY="{Q_PIV[1]}" android:scaleX="{Q_S}" android:scaleY="{Q_S}">\n')


def vd_foreground():
    return (VD_HEAD + _fg_group_open()
            + f'        <group android:translateY="{BUBBLE_SHADOW_DY}">\n'
            + f'            <path android:pathData="{BUBBLE}" android:fillColor="{_hex8("#0A0628", .28)}" />\n        </group>\n'
            + f'        <path android:pathData="{BUBBLE}">\n' + _lin(BX0, BY0, BX1, BY1 + 8, [(0, _hex8(BUB0)), (1, _hex8(BUB1))]).replace('\n        ', '\n            ').replace('        <aapt', '            <aapt', 1) + '        </path>\n'
            + _q_group_open()
            + f'            <path android:pathData="{HOOK}" android:fillColor="#00000000" android:strokeColor="{_hex8(INK)}" '
              f'android:strokeWidth="{HOOK_W}" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
            + f'            <path android:pathData="{circle_path(DOT_C, DOT_R)}" android:fillColor="{_hex8(INK)}" />\n'
            + '        </group>\n'
            + f'        <path android:pathData="{spark_path()}">\n'
            + _lin(SC[0], SC[1] - SR, SC[0], SC[1] + SR, [(0, _hex8(SPARK0)), (1, _hex8(SPARK1))]).replace('\n        ', '\n            ').replace('        <aapt', '            <aapt', 1) + '        </path>\n'
            + '    </group>\n</vector>\n')


def vd_monochrome():
    # The monochrome layer is tinted as one colour; the spark sits clear of the outline so nothing needs a knockout.
    return (VD_HEAD.replace('    xmlns:aapt="http://schemas.android.com/aapt"\n', '') + _fg_group_open()
            + f'        <path android:pathData="{BUBBLE}" android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" '
              f'android:strokeWidth="{MONO_W}" android:strokeLineJoin="round" />\n'
            + _q_group_open()
            + f'            <path android:pathData="{HOOK}" android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" '
              f'android:strokeWidth="{HOOK_W-0.6}" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
            + f'            <path android:pathData="{circle_path(DOT_C, DOT_R-0.3)}" android:fillColor="#FFFFFFFF" />\n'
            + '        </group>\n'
            + f'        <path android:pathData="{spark_path()}" android:fillColor="#FFFFFFFF" />\n'
            + '    </group>\n</vector>\n')
