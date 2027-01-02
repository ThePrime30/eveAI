import io, sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import importlib, icon
importlib.reload(icon)
import cairosvg
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.dirname(os.path.abspath(__file__))
APPS = "/workspace/work/llc71/hub/assets/apps"


def render(svg, size):
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def font(sz, bold=False):
    for f in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]:
        if os.path.exists(f):
            return ImageFont.truetype(f, sz)
    return ImageFont.load_default()


def sib(name, size):
    im = Image.open(f"{APPS}/{name}.webp").convert("RGBA")
    return im.resize((size, size), Image.LANCZOS)


def panel(bg, fg, W, H):
    p = Image.new("RGBA", (W, H), bg)
    d = ImageDraw.Draw(p)
    x, y = 40, 60
    d.text((40, 16), "NymAsk: new icon", fill=fg, font=font(26, True))
    for m in ("circle", "squircle"):
        p.alpha_composite(render(icon.svg_full(m), 512), (x, y)); d.text((x, y + 522), f"512 · {m}", fill=fg, font=font(20)); x += 552
    # small sizes
    sx = x
    for m in ("circle", "squircle", "rounded"):
        p.alpha_composite(render(icon.svg_full(m), 48), (sx, y)); sx += 64
    d.text((x, y + 56), "48 px", fill=fg, font=font(18))
    sx = x
    for m in ("circle", "squircle", "rounded"):
        p.alpha_composite(render(icon.svg_full(m), 96), (sx, y + 90)); sx += 112
    d.text((x, y + 192), "96 px", fill=fg, font=font(18))
    # themed (monochrome) icons, Material You style tones
    tones = [("#D9E2FF", "#2B3A6B"), ("#1E2A4A", "#C7D3FF")] if bg[0] > 128 else [("#2B3A6B", "#D9E2FF"), ("#E5E0FF", "#3A2E7A")]
    sx = x
    for b, c in tones:
        p.alpha_composite(render(icon.svg_mono_doc(c, b, "circle"), 160), (sx, y + 236)); sx += 176
    sx = x
    for b, c in tones:
        p.alpha_composite(render(icon.svg_mono_doc(c, b, "circle"), 48), (sx, y + 412)); sx += 64
    d.text((x, y + 468), "themed (monochrome)", fill=fg, font=font(18))
    # family row
    fy = y + 560
    d.text((40, fy), "Family, 128 px and 48 px (left to right: NymAsk new, NymBrows, NymBoard, NymLens, NymRec, old eveAI)", fill=fg, font=font(20))
    fy += 36; fx = 40
    new128 = render(icon.svg_full("rounded"), 128)
    row = [new128] + [sib(n, 128) for n in ("nymbrows", "nymboard", "nymlens", "nymrec", "eveai")]
    for im in row:
        p.alpha_composite(im, (fx, fy)); fx += 150
    fx += 40
    row48 = [render(icon.svg_full("rounded"), 48)] + [sib(n, 48) for n in ("nymbrows", "nymboard", "nymlens", "nymrec", "eveai")]
    for im in row48:
        p.alpha_composite(im, (fx, fy + 40)); fx += 62
    return p


W, H = 1900, 800
light = panel((244, 244, 248, 255), (30, 30, 40, 255), W, H)
dark = panel((14, 16, 32, 255), (230, 230, 240, 255), W, H)
out = Image.new("RGBA", (W, 2 * H), (0, 0, 0, 255))
out.alpha_composite(light, (0, 0)); out.alpha_composite(dark, (0, H))
out.convert("RGB").save(f"{OUT}/preview.png", optimize=True)
print("ok")
