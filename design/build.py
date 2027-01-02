"""Writes every NymAsk icon asset into the local repos (branch new-icon). Nothing is committed or pushed."""
import io, os, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import icon, vd2svg
import cairosvg
from PIL import Image, ImageDraw

L = "/workspace/work/llc71"
APP = f"{L}/eveAI"
RES = f"{APP}/app/src/main/res"
written = []


def render(svg, w, h=None):
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=w, output_height=h or w)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def save(im, path, **kw):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if path.endswith(".webp"):
        im.save(path, "WEBP", quality=92, method=6)
    elif kw.get("rgb"):
        im.convert("RGB").save(path, optimize=True)
    else:
        im.save(path, optimize=True)
    written.append(path)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w").write(text); written.append(path)


def crop_svg(x, y, w, rx=None, opaque=True):
    """Full icon cropped to a square window of the 108 canvas; rx (in canvas units) rounds the corners."""
    body = icon.svg_background() + icon.svg_foreground()
    if rx is None:
        return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {w}">{icon.svg_defs()}{body}</svg>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {w}">{icon.svg_defs()}'
            f'<clipPath id="m"><rect x="{x}" y="{y}" width="{w}" height="{w}" rx="{rx}"/></clipPath>'
            f'<g clip-path="url(#m)">{body}</g></svg>')


# Web "any" icon = the 72dp visible area with the family's rounded-square corner (36/192 of the width).
WEB_ROUNDED = crop_svg(18, 18, 72, rx=72 * 36 / 192)
WEB_SQUARE = crop_svg(18, 18, 72)                      # opaque, for apple-touch (iOS rounds it)
FAV = crop_svg(21, 21, 66, rx=66 * 0.2)                # a touch tighter so it reads at 16-32 px
MASKABLE = crop_svg(9, 9, 90)   # full bleed; art stays inside the 80% maskable safe circle

# ------------------------------------------------------------------ design sources
D = f"{APP}/design"
os.makedirs(D, exist_ok=True)
if os.path.realpath(HERE) != os.path.realpath(D):
    for f in ("icon.py", "preview.py", "vd2svg.py", "build.py", "preview.png"):
        shutil.copy(f"{HERE}/{f}", f"{D}/{f}"); written.append(f"{D}/{f}")
write(f"{D}/nymask-icon.svg", WEB_ROUNDED)
write(f"{D}/nymask-icon-fullbleed.svg", icon.svg_doc(icon.svg_background() + icon.svg_foreground()))
write(f"{D}/nymask-icon-foreground.svg", icon.svg_doc(icon.svg_foreground()))
write(f"{D}/nymask-icon-background.svg", icon.svg_doc(icon.svg_background()))
write(f"{D}/nymask-icon-monochrome.svg",
      f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">{icon.svg_mono("#000")}</svg>')
save(render(WEB_SQUARE, 512), f"{D}/play-store-icon-512.png", rgb=True)   # Play listing: square, Play rounds it

# ------------------------------------------------------------------ Android
write(f"{RES}/drawable/ic_launcher_background.xml", icon.vd_background())
write(f"{RES}/drawable/ic_launcher_foreground.xml", icon.vd_foreground())
write(f"{RES}/drawable/ic_launcher_monochrome.xml", icon.vd_monochrome())
ADAPTIVE = ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@drawable/ic_launcher_background" />\n'
            '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
            '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
            '</adaptive-icon>\n')
write(f"{RES}/mipmap-anydpi/ic_launcher.xml", ADAPTIVE)
write(f"{RES}/mipmap-anydpi/ic_launcher_round.xml", ADAPTIVE)
th = f"{RES}/values/themes.xml"
s = open(th).read()
if "ic_bg" in s:   # only the old adaptive icon used it
    s = s.replace('    <color name="ic_bg">#5B3FD9</color>\n', ""); write(th, s)
# Legacy mipmaps (the adaptive icon wins on every supported API level since minSdk is 26; kept for tools/launchers that read PNGs)
for dens, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
    save(render(WEB_ROUNDED, px), f"{RES}/mipmap-{dens}/ic_launcher.png")
    save(render(icon.svg_full("circle"), px), f"{RES}/mipmap-{dens}/ic_launcher_round.png")

# ------------------------------------------------------------------ site (docs/)
A = f"{APP}/docs/assets"
r192 = render(WEB_ROUNDED, 192)
save(r192, f"{A}/logo-192.png"); save(r192, f"{A}/logo-192.webp")
save(render(WEB_ROUNDED, 512), f"{A}/logo-512.png")
save(render(WEB_SQUARE, 180), f"{A}/apple-touch-icon.png", rgb=True)
save(render(FAV, 32), f"{A}/favicon-32.png")
write(f"{A}/favicon.svg", FAV)
save(render(WEB_ROUNDED, 96), f"{A}/apps/eveai.webp")  # old name, kept so old links work
save(render(WEB_ROUNDED, 96), f"{A}/apps/nymask.webp")

# og image: same layout, old icon tile (90..450 x 135..495) repainted. Background is a pure horizontal gradient.
og = Image.open(f"{A}/og-image.png").convert("RGBA")
top = [og.getpixel((x, 6)) for x in range(og.width)]
d = ImageDraw.Draw(og)
for x in range(80, 462):
    d.line([(x, 125), (x, 505)], fill=top[x])
og.alpha_composite(render(crop_svg(18, 18, 72, rx=72 * 80 / 360), 360), (90, 135))
save(og, f"{A}/og-image.png", rgb=True)

# web app (docs/app)
I = f"{APP}/docs/app/icons"
save(render(WEB_ROUNDED, 192), f"{I}/icon-192.png")
save(render(WEB_ROUNDED, 512), f"{I}/icon-512.png")
save(render(MASKABLE, 512), f"{I}/maskable-512.png", rgb=True)
save(render(WEB_SQUARE, 180), f"{I}/apple-touch-icon.png", rgb=True)
save(render(FAV, 32), f"{I}/favicon-32.png")
write(f"{I}/favicon.svg", FAV)

# ------------------------------------------------------------------ hub + sibling sites' NymAsk card
save(render(WEB_ROUNDED, 192), f"{L}/hub/assets/apps/eveai.webp")
save(render(WEB_ROUNDED, 192), f"{L}/hub/assets/apps/nymask.webp")
for sib in ("NymBoard", "NymBrows", "NymLens", "NymRec"):
    save(render(WEB_ROUNDED, 96), f"{L}/{sib}/docs/assets/apps/eveai.webp")
    save(render(WEB_ROUNDED, 96), f"{L}/{sib}/docs/assets/apps/nymask.webp")

# hub og image: NymAsk tile in the app row (outer box 79..164 x 475..560, 1px #25242A border, radius ~20)
hp = f"{L}/hub/assets/og-image.png"
ho = Image.open(hp).convert("RGBA")
S = 4
tile = Image.new("RGBA", (90 * S, 90 * S), (7, 6, 13, 255))
td = ImageDraw.Draw(tile)
td.rounded_rectangle([2 * S, 2 * S, 88 * S - 1, 88 * S - 1], radius=20 * S, fill=(37, 36, 42, 255))
tile = tile.resize((90, 90), Image.LANCZOS)
tile.alpha_composite(render(crop_svg(18, 18, 72, rx=72 * 19 / 84), 84), (3, 3))
ho.paste(tile, (77, 473))
save(ho, hp, rgb=True)

# ------------------------------------------------------------------ verify the vector drawables render like the SVG
bg = render(vd2svg.conv(f"{RES}/drawable/ic_launcher_background.xml"), 432)
fg = render(vd2svg.conv(f"{RES}/drawable/ic_launcher_foreground.xml"), 432)
bg.alpha_composite(fg)
ref = render(icon.svg_doc(icon.svg_background() + icon.svg_foreground()), 432)
import numpy as np
diff = np.abs(np.asarray(bg, float) - np.asarray(ref, float)).mean()
mono = render(vd2svg.conv(f"{RES}/drawable/ic_launcher_monochrome.xml", tint="#1B1B1F"), 432)
chk = Image.new("RGBA", (432 * 3 + 40, 432), (255, 255, 255, 255))
chk.alpha_composite(bg, (0, 0)); chk.alpha_composite(ref, (452, 0))
m = Image.new("RGBA", (432, 432), (230, 230, 240, 255)); m.alpha_composite(mono); chk.alpha_composite(m, (904, 0))
os.makedirs(f"{HERE}/ref", exist_ok=True); chk.convert("RGB").save(f"{HERE}/ref/vd_check.png")
print("VD vs SVG mean abs diff:", round(diff, 3))
print("\n".join(sorted(set(written))))
