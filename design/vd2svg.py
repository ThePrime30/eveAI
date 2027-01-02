"""Tiny VectorDrawable -> SVG converter, only to check the generated Android drawables render like the SVG master."""
import xml.etree.ElementTree as ET
A = "{http://schemas.android.com/apk/res/android}"
_n = [0]


def col(c):
    c = c.lstrip("#")
    if len(c) == 8:
        a = int(c[:2], 16) / 255; rgb = c[2:]
    else:
        a = 1; rgb = c[-6:]
    return "#" + rgb, a


def conv(path, tint=None):
    root = ET.parse(path).getroot()
    defs = []

    def grad(g):
        _n[0] += 1; gid = f"g{_n[0]}"
        stops = "".join('<stop offset="%s" stop-color="%s" stop-opacity="%.3f"/>' % ((it.get(A + "offset"),) + col(it.get(A + "color"))) for it in g)
        if g.get(A + "type") == "radial":
            defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{g.get(A+"centerX")}" cy="{g.get(A+"centerY")}" r="{g.get(A+"gradientRadius")}">{stops}</radialGradient>')
        else:
            defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{g.get(A+"startX")}" y1="{g.get(A+"startY")}" x2="{g.get(A+"endX")}" y2="{g.get(A+"endY")}">{stops}</linearGradient>')
        return f"url(#{gid})"

    def walk(e):
        out = ""
        for ch in e:
            tag = ch.tag
            if tag == "group":
                px, py = float(ch.get(A + "pivotX", 0)), float(ch.get(A + "pivotY", 0))
                sx, sy = ch.get(A + "scaleX", "1"), ch.get(A + "scaleY", "1")
                tx, ty = ch.get(A + "translateX", "0"), ch.get(A + "translateY", "0")
                out += f'<g transform="translate({tx},{ty}) translate({px},{py}) scale({sx},{sy}) translate({-px},{-py})">' + walk(ch) + "</g>"
            elif tag == "path":
                fill, fo = "none", 1
                if ch.get(A + "fillColor"):
                    fill, fo = col(ch.get(A + "fillColor"))
                for at in ch:
                    if at.get("name") == "android:fillColor":
                        fill = grad(at[0]); fo = 1
                if tint and fill != "none" and fo > 0:
                    fill = tint
                s = ""
                if ch.get(A + "strokeColor"):
                    sc, so = col(ch.get(A + "strokeColor"))
                    if tint: sc = tint
                    s = (f' stroke="{sc}" stroke-opacity="{so}" stroke-width="{ch.get(A+"strokeWidth","0")}"'
                         f' stroke-linecap="{ch.get(A+"strokeLineCap","butt")}" stroke-linejoin="{ch.get(A+"strokeLineJoin","miter")}"')
                out += f'<path d="{ch.get(A+"pathData")}" fill="{fill}" fill-opacity="{fo}"{s}/>'
        return out

    body = walk(root)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs>{"".join(defs)}</defs>{body}</svg>'
