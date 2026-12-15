"""
A small layout language for the widget picker previews.

Each preview is written once, as a tree of the nodes below, and turned into two things:

- an Android layout for android:previewLayout (Android 12 and later), built only from views
  that RemoteViews allows (LinearLayout, FrameLayout, TextView, ImageView), with colours
  from @color/widget_preview_* so the launcher shows them in Material You or the app's own
  colours, light or dark;
- a PNG for android:previewImage (Android 11 and earlier), drawn here with Pillow in the
  app's own light colours, by a simplified LinearLayout/FrameLayout measure and layout.

Sizes are in dp. Colours are the names of the preview colour resources without their
widget_preview_ prefix, such as "surface" or "on_primary".
"""

from __future__ import annotations

import math
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ANDROID = "http://schemas.android.com/apk/res/android"
COLOR_PREFIX = "widget_preview_"

# --------------------------------------------------------------------------------------------
# Nodes
# --------------------------------------------------------------------------------------------


@dataclass
class Node:
    w: object = "match"  # "match", "wrap" or a size in dp
    h: object = "wrap"
    weight: float = 0
    bg: str | None = None
    radius: float = 0
    pad: tuple = (0, 0, 0, 0)
    margin: tuple = (0, 0, 0, 0)
    lgravity: str | None = None  # layout_gravity inside a FrameLayout: "center", "center_vertical", ...
    children: list = field(default_factory=list)


@dataclass
class Box(Node):
    """A LinearLayout ("v" or "h") or a FrameLayout ("f")."""

    kind: str = "v"
    gravity: str | None = None  # "center", "center_vertical", "center_horizontal", "end|center_vertical"


@dataclass
class Text(Node):
    text: str = ""
    color: str = "on_surface"
    size: float = 14
    weight_font: str = "normal"  # "normal", "medium" or "bold"
    font: str = "sans"  # "sans", "arabic" or "display" (big DM Sans digits, as BigNumber draws them)
    align: str = "start"  # "start" or "center"


@dataclass
class Icon(Node):
    drawable: str = ""  # a drawable name in mobile/src/main/res/drawable or shared/src/main/res/drawable
    tint: str | None = None


def _pad(p):
    if isinstance(p, (int, float)):
        return (p, p, p, p)
    if len(p) == 2:
        return (p[0], p[1], p[0], p[1])
    return tuple(p)


def V(*children, **kw):
    kw.setdefault("h", "match")
    return Box(kind="v", children=list(children), pad=_pad(kw.pop("pad", 0)), margin=_pad(kw.pop("margin", 0)), **kw)


def H(*children, **kw):
    return Box(kind="h", children=list(children), pad=_pad(kw.pop("pad", 0)), margin=_pad(kw.pop("margin", 0)), **kw)


def F(*children, **kw):
    return Box(kind="f", children=list(children), pad=_pad(kw.pop("pad", 0)), margin=_pad(kw.pop("margin", 0)), **kw)


def T(text, color="on_surface", size=14, bold=False, medium=False, **kw):
    weight_font = "bold" if bold else "medium" if medium else "normal"
    kw.setdefault("w", "wrap")
    return Text(text=text, color=color, size=size, weight_font=weight_font,
                pad=_pad(kw.pop("pad", 0)), margin=_pad(kw.pop("margin", 0)), **kw)


def I(drawable, tint=None, size=24, **kw):
    if isinstance(size, (int, float)):
        size = (size, size)
    kw.setdefault("w", size[0])
    kw.setdefault("h", size[1])
    return Icon(drawable=drawable, tint=tint,
                pad=_pad(kw.pop("pad", 0)), margin=_pad(kw.pop("margin", 0)), **kw)


def Gap(w=0, h=0, weight=0):
    """Empty space: a FrameLayout, since RemoteViews has no Space or plain View."""
    return Box(kind="f", w=w, h=h, weight=weight)


def Bar(progress, height, color, track, radius=None, **kw):
    """A progress bar: the track with a weighted filled part."""
    radius = height / 2 if radius is None else radius
    parts = []
    if progress > 0:
        parts.append(F(w=0, h="match", weight=progress, bg=color, radius=radius))
    if progress < 1:
        parts.append(F(w=0, h="match", weight=1 - progress))
    return H(*parts, h=height, bg=track, radius=radius, **kw)


# --------------------------------------------------------------------------------------------
# Android XML
# --------------------------------------------------------------------------------------------


class XmlWriter:
    def __init__(self, res: Path):
        self.res = res
        self.backgrounds: set[tuple[str, float]] = set()

    def size(self, s):
        if s == "match":
            return "match_parent"
        if s == "wrap":
            return "wrap_content"
        return f"{_num(s)}dp"

    def element(self, node: Node, root=False):
        if isinstance(node, Box):
            tag = {"v": "LinearLayout", "h": "LinearLayout", "f": "FrameLayout"}[node.kind]
        elif isinstance(node, Text):
            tag = "TextView"
        else:
            tag = "ImageView"
        a = {}
        if root:
            a["xmlns:android"] = ANDROID
            a["xmlns:tools"] = "http://schemas.android.com/tools"
            a["tools:ignore"] = "HardcodedText,ContentDescription,UselessParent,UseCompoundDrawables,Overdraw,UseAppTint,RtlHardcoded"
        a["android:layout_width"] = self.size(node.w)
        a["android:layout_height"] = self.size(node.h)
        if node.weight:
            a["android:layout_weight"] = _num(node.weight)
        if node.lgravity:
            a["android:layout_gravity"] = node.lgravity
        for name, value in zip(("Start", "Top", "End", "Bottom"), node.margin):
            if value:
                a[f"android:layout_margin{name}"] = f"{_num(value)}dp"
        for name, value in zip(("Start", "Top", "End", "Bottom"), node.pad):
            if value:
                a[f"android:padding{name}"] = f"{_num(value)}dp"
        if node.bg:
            if node.radius:
                self.backgrounds.add((node.bg, node.radius))
                a["android:background"] = f"@drawable/{bg_name(node.bg, node.radius)}"
            else:
                a["android:background"] = f"@color/{COLOR_PREFIX}{node.bg}"
        if isinstance(node, Box):
            if node.kind != "f":
                a["android:orientation"] = "vertical" if node.kind == "v" else "horizontal"
            if node.gravity:
                a["android:gravity"] = node.gravity
        elif isinstance(node, Text):
            a["android:text"] = node.text
            a["android:textColor"] = f"@color/{COLOR_PREFIX}{node.color}"
            a["android:textSize"] = f"{_num(node.size)}sp"
            a["android:maxLines"] = "1"
            a["android:ellipsize"] = "end"
            a["android:includeFontPadding"] = "false"
            if node.font == "display":
                a["android:fontFamily"] = "@font/dm_sans"
                a["android:textStyle"] = "bold"
                a["android:letterSpacing"] = _num(DISPLAY_SPACING)
            elif node.font == "arabic":
                a["android:fontFamily"] = "@font/amiri"
            elif node.weight_font == "bold":
                a["android:textStyle"] = "bold"
            elif node.weight_font == "medium":
                a["android:fontFamily"] = "sans-serif-medium"
            if node.align == "center":
                a["android:gravity"] = "center"
        else:
            a["android:src"] = f"@drawable/{node.drawable}"
            a["android:scaleType"] = "fitXY"
            if node.tint:
                a["android:tint"] = f"@color/{COLOR_PREFIX}{node.tint}"
        el = ET.Element(tag, a)
        for child in node.children:
            el.append(self.element(child))
        return el

    def write_layout(self, name: str, node: Node):
        el = self.element(node, root=True)
        ET.indent(el, space="    ")
        path = self.res / "layout" / f"{name}.xml"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('<?xml version="1.0" encoding="utf-8"?>\n' + _attrs_on_lines(ET.tostring(el, encoding="unicode")) + "\n")

    def write_backgrounds(self):
        for color, radius in sorted(self.backgrounds):
            path = self.res / "drawable" / f"{bg_name(color, radius)}.xml"
            path.write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/widget_previews/previews.py. -->
<shape xmlns:android="{ANDROID}" android:shape="rectangle">
    <solid android:color="@color/{COLOR_PREFIX}{color}" />
    <corners android:radius="{_num(radius)}dp" />
</shape>
""")


def bg_name(color, radius):
    return f"widget_preview_bg_{color}_{_num(radius).replace('.', '_')}"


def _num(x):
    x = float(x)
    return str(int(x)) if x == int(x) else f"{x:g}"


def _attrs_on_lines(xml: str) -> str:
    """Puts each attribute on its own line, as Android Studio formats layouts."""
    out = []
    for line in xml.splitlines():
        m = re.match(r"^(\s*)<(\w+) (.*?)(/?>)$", line)
        if not m:
            out.append(line)
            continue
        indent, tag, attrs, end = m.groups()
        parts = re.findall(r'[\w:]+="[^"]*"', attrs)
        out.append(f"{indent}<{tag}")
        for i, p in enumerate(parts):
            out.append(f"{indent}    {p}" + (end if i == len(parts) - 1 else ""))
    return "\n".join(out)


# --------------------------------------------------------------------------------------------
# Vector drawables, for the PNGs
# --------------------------------------------------------------------------------------------


def _tokens(d):
    return re.findall(r"[A-Za-z]|-?(?:\d+\.\d*|\.\d+|\d+)(?:[eE][-+]?\d+)?", d)


def _arc(x1, y1, rx, ry, phi, large, sweep, x2, y2):
    """Points along an SVG elliptical arc, by the endpoint-to-centre conversion."""
    if rx == 0 or ry == 0:
        return [(x2, y2)]
    phi = math.radians(phi)
    c, s = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    x1p, y1p = c * dx + s * dy, -s * dx + c * dy
    rx, ry = abs(rx), abs(ry)
    lam = (x1p ** 2) / (rx ** 2) + (y1p ** 2) / (ry ** 2)
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx ** 2 * ry ** 2 - rx ** 2 * y1p ** 2 - ry ** 2 * x1p ** 2
    den = rx ** 2 * y1p ** 2 + ry ** 2 * x1p ** 2
    coef = math.sqrt(max(0, num / den)) if den else 0
    if large == sweep:
        coef = -coef
    cxp, cyp = coef * rx * y1p / ry, -coef * ry * x1p / rx
    cx = c * cxp - s * cyp + (x1 + x2) / 2
    cy = s * cxp + c * cyp + (y1 + y2) / 2

    def angle(ux, uy, vx, vy):
        a = math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)
        return a

    t1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dt = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    elif sweep and dt < 0:
        dt += 2 * math.pi
    n = max(4, int(abs(dt) / (math.pi / 32)))
    pts = []
    for i in range(1, n + 1):
        t = t1 + dt * i / n
        x, y = rx * math.cos(t), ry * math.sin(t)
        pts.append((c * x - s * y + cx, s * x + c * y + cy))
    return pts


def parse_path(d):
    """The subpaths of an SVG/Android path as lists of points, with whether each is closed."""
    toks = _tokens(d)
    i = 0
    subpaths = []
    cur = []
    x = y = sx = sy = 0.0
    cmd = None
    last_ctrl = None

    def num():
        nonlocal i
        v = float(toks[i])
        i += 1
        return v

    while i < len(toks):
        if re.match(r"[A-Za-z]", toks[i]):
            cmd = toks[i]
            i += 1
            if cmd in "Zz":
                if cur:
                    subpaths.append((cur, True))
                cur = []
                x, y = sx, sy
                last_ctrl = None
                continue
        rel = cmd.islower()
        c = cmd.upper()
        ox, oy = (x, y) if rel else (0, 0)
        if c == "M":
            if cur:
                subpaths.append((cur, False))
            x, y = num() + ox, num() + oy
            sx, sy = x, y
            cur = [(x, y)]
            cmd = "l" if rel else "L"
            last_ctrl = None
        elif c == "L":
            x, y = num() + ox, num() + oy
            cur.append((x, y))
            last_ctrl = None
        elif c == "H":
            x = num() + ox
            cur.append((x, y))
            last_ctrl = None
        elif c == "V":
            y = num() + oy
            cur.append((x, y))
            last_ctrl = None
        elif c in "CS":
            if c == "C":
                x1, y1 = num() + ox, num() + oy
            else:
                x1, y1 = (2 * x - last_ctrl[0], 2 * y - last_ctrl[1]) if last_ctrl else (x, y)
            x2, y2 = num() + ox, num() + oy
            ex, ey = num() + ox, num() + oy
            for k in range(1, 17):
                t = k / 16
                mt = 1 - t
                cur.append((mt ** 3 * x + 3 * mt * mt * t * x1 + 3 * mt * t * t * x2 + t ** 3 * ex,
                            mt ** 3 * y + 3 * mt * mt * t * y1 + 3 * mt * t * t * y2 + t ** 3 * ey))
            last_ctrl = (x2, y2)
            x, y = ex, ey
        elif c in "QT":
            if c == "Q":
                x1, y1 = num() + ox, num() + oy
            else:
                x1, y1 = (2 * x - last_ctrl[0], 2 * y - last_ctrl[1]) if last_ctrl else (x, y)
            ex, ey = num() + ox, num() + oy
            for k in range(1, 13):
                t = k / 12
                mt = 1 - t
                cur.append((mt * mt * x + 2 * mt * t * x1 + t * t * ex, mt * mt * y + 2 * mt * t * y1 + t * t * ey))
            last_ctrl = (x1, y1)
            x, y = ex, ey
        elif c == "A":
            rx, ry, phi = num(), num(), num()
            large, sweep = int(num()), int(num())
            ex, ey = num() + ox, num() + oy
            cur.extend(_arc(x, y, rx, ry, phi, large, sweep, ex, ey))
            x, y = ex, ey
            last_ctrl = None
        else:
            raise ValueError(f"path command {cmd}")
    if cur:
        subpaths.append((cur, False))
    return subpaths


class Drawables:
    def __init__(self, dirs, palette):
        self.dirs = dirs
        self.palette = palette

    def find(self, name):
        for d in self.dirs:
            p = d / f"{name}.xml"
            if p.exists():
                return p
        raise FileNotFoundError(name)

    def color(self, value):
        if value is None:
            return None
        if value.startswith("@color/" + COLOR_PREFIX):
            return self.palette[value[len("@color/" + COLOR_PREFIX):]]
        if value.startswith("#"):
            h = value[1:]
            if len(h) == 8:
                return (int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16), int(h[0:2], 16))
            return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)
        raise ValueError(value)

    def render(self, name, w, h, tint):
        """The drawable at w by h pixels; tinted drawables keep only their shape."""
        root = ET.parse(self.find(name)).getroot()
        q = "{%s}" % ANDROID
        vw, vh = float(root.get(q + "viewportWidth")), float(root.get(q + "viewportHeight"))
        ss = 4
        W, Hh = w * ss, h * ss
        sx, sy = W / vw, Hh / vh
        out = Image.new("RGBA", (W, Hh), (0, 0, 0, 0))
        for p in root.iter("path"):
            d = p.get(q + "pathData")
            subs = parse_path(d)
            fill = self.color(p.get(q + "fillColor"))
            stroke = self.color(p.get(q + "strokeColor"))
            if tint is not None:
                fill = tint if fill else None
                stroke = tint if stroke else None
            mask = Image.new("L", (W, Hh), 0)
            if fill:
                for pts, _ in subs:
                    if len(pts) < 3:
                        continue
                    sub = Image.new("L", (W, Hh), 0)
                    ImageDraw.Draw(sub).polygon([(px * sx, py * sy) for px, py in pts], fill=255)
                    mask = _xor(mask, sub)
                layer = Image.new("RGBA", (W, Hh), fill[:3] + (0,))
                layer.putalpha(mask.point(lambda v: v * fill[3] // 255))
                out = Image.alpha_composite(out, layer)
            if stroke:
                width = float(p.get(q + "strokeWidth", "1")) * sx
                smask = Image.new("L", (W, Hh), 0)
                dr = ImageDraw.Draw(smask)
                round_cap = p.get(q + "strokeLineCap") == "round"
                for pts, closed in subs:
                    pts = [(px * sx, py * sy) for px, py in pts]
                    if closed:
                        pts = pts + [pts[0]]
                    if len(pts) >= 2:
                        dr.line(pts, fill=255, width=max(1, int(round(width))), joint="curve")
                        if round_cap or closed:
                            r = width / 2
                            for (px, py) in (pts[0], pts[-1]):
                                dr.ellipse((px - r, py - r, px + r, py + r), fill=255)
                layer = Image.new("RGBA", (W, Hh), stroke[:3] + (0,))
                layer.putalpha(smask.point(lambda v: v * stroke[3] // 255))
                out = Image.alpha_composite(out, layer)
        return out.resize((w, h), Image.LANCZOS)


def _xor(a, b):
    from PIL import ImageChops
    return ImageChops.logical_xor(a.convert("1"), b.convert("1")).convert("L")


# --------------------------------------------------------------------------------------------
# PNG renderer
# --------------------------------------------------------------------------------------------


# Matches BIG_NUMBER_SPACING in WidgetCommon.kt.
DISPLAY_SPACING = -0.04


class Renderer:
    def __init__(self, palette, drawables: Drawables, fonts, density):
        self.palette = palette
        self.drawables = drawables
        self.fonts = fonts  # {"sans": path, "arabic": path}
        self.d = density
        self._font_cache = {}

    def font(self, node: Text):
        key = (node.font, node.size, node.weight_font)
        if key not in self._font_cache:
            path = self.fonts["sans" if node.font == "display" else node.font]
            f = ImageFont.truetype(str(path), int(round(node.size * self.d)),
                                   layout_engine=ImageFont.Layout.RAQM)
            if node.font == "display":
                f.set_variation_by_axes([40, 700])
            elif node.font == "sans":
                try:
                    f.set_variation_by_axes([min(max(node.size, 9), 40), {"normal": 400, "medium": 500, "bold": 700}[node.weight_font]])
                except OSError:
                    pass
            self._font_cache[key] = f
        return self._font_cache[key]

    def px(self, dp):
        return dp * self.d

    def tracked(self, node: Text, text):
        """Character advances for display text, which carries negative letter spacing."""
        f = self.font(node)
        extra = DISPLAY_SPACING * node.size * self.d
        return [f.getlength(c) + extra for c in text]

    def text_size(self, node: Text):
        f = self.font(node)
        if node.font == "display":
            ascent, descent = f.getmetrics()
            return sum(self.tracked(node, node.text)), ascent + descent
        direction = "rtl" if node.font == "arabic" else None
        l, t, r, b = f.getbbox(node.text, direction=direction)
        ascent, descent = f.getmetrics()
        return r, ascent + descent

    # Measure: returns the wrapped size in px given the space available.
    def measure(self, node: Node, avail_w, avail_h):
        pl, pt, pr, pb = (self.px(v) for v in node.pad)
        if isinstance(node, Text):
            tw, th = self.text_size(node)
            cw, ch = tw, th
        elif isinstance(node, Icon):
            cw, ch = 0, 0
        else:
            inner_w = max(0, avail_w - pl - pr)
            inner_h = max(0, avail_h - pt - pb)
            cw = ch = 0
            for c in node.children:
                ml, mt, mr, mb = (self.px(v) for v in c.margin)
                w, h = self.child_size(c, inner_w - ml - mr, inner_h - mt - mb)
                if node.kind == "h":
                    cw += w + ml + mr
                    ch = max(ch, h + mt + mb)
                elif node.kind == "v":
                    ch += h + mt + mb
                    cw = max(cw, w + ml + mr)
                else:
                    cw = max(cw, w + ml + mr)
                    ch = max(ch, h + mt + mb)
        return cw + pl + pr, ch + pt + pb

    def child_size(self, c, avail_w, avail_h):
        mw, mh = None, None
        if c.w == "wrap" or c.h == "wrap":
            mw, mh = self.measure(c, avail_w, avail_h)
        w = avail_w if c.w == "match" else (mw if c.w == "wrap" else self.px(c.w))
        h = avail_h if c.h == "match" else (mh if c.h == "wrap" else self.px(c.h))
        return min(w, avail_w) if c.w != "match" else w, min(h, avail_h) if c.h != "match" else h

    def layout(self, node: Node, x, y, w, h, img: Image.Image):
        draw = ImageDraw.Draw(img)
        if node.bg:
            r = min(self.px(node.radius), w / 2, h / 2)
            self.rounded(img, (x, y, x + w, y + h), r, self.palette[node.bg])
        pl, pt, pr, pb = (self.px(v) for v in node.pad)
        ix, iy, iw, ih = x + pl, y + pt, max(0, w - pl - pr), max(0, h - pt - pb)
        if isinstance(node, Text):
            self.draw_text(img, node, ix, iy, iw, ih)
            return
        if isinstance(node, Icon):
            if iw >= 1 and ih >= 1:
                tint = self.palette[node.tint] if node.tint else None
                im = self.drawables.render(node.drawable, int(round(iw)), int(round(ih)), tint)
                img.alpha_composite(im, (int(round(ix)), int(round(iy))))
            return
        kids = node.children
        if node.kind == "f":
            for c in kids:
                ml, mt, mr, mb = (self.px(v) for v in c.margin)
                cw, ch = self.child_size(c, iw - ml - mr, ih - mt - mb)
                cx, cy = ix + ml, iy + mt
                g = c.lgravity or ""
                if "center" in g and "center_vertical" not in g or "center_horizontal" in g:
                    cx = ix + (iw - cw) / 2
                if "center" in g and "center_horizontal" not in g or "center_vertical" in g:
                    cy = iy + (ih - ch) / 2
                if "end" in g:
                    cx = ix + iw - cw - mr
                if "bottom" in g:
                    cy = iy + ih - ch - mb
                self.layout(c, cx, cy, cw, ch, img)
            return
        horizontal = node.kind == "h"
        main_avail = iw if horizontal else ih
        sizes = []
        used = 0
        total_weight = 0
        for c in kids:
            ml, mt, mr, mb = (self.px(v) for v in c.margin)
            if c.weight:
                total_weight += c.weight
                cross = self.child_size(c, iw - ml - mr, ih - mt - mb)
                sizes.append([0, cross[1] if horizontal else cross[0]])
                used += (ml + mr) if horizontal else (mt + mb)
            else:
                if horizontal:
                    cw, ch = self.child_size(c, max(0, iw - used - ml - mr), ih - mt - mb)
                    sizes.append([cw, ch])
                    used += cw + ml + mr
                else:
                    cw, ch = self.child_size(c, iw - ml - mr, max(0, ih - used - mt - mb))
                    sizes.append([ch, cw])
                    used += ch + mt + mb
        free = max(0, main_avail - used)
        for c, s in zip(kids, sizes):
            if c.weight:
                s[0] = free * c.weight / total_weight
        total_main = sum(s[0] for s in sizes) + sum(
            ((self.px(c.margin[0]) + self.px(c.margin[2])) if horizontal else (self.px(c.margin[1]) + self.px(c.margin[3])))
            for c in kids)
        g = node.gravity or ""
        if horizontal:
            pos = ix + ((iw - total_main) / 2 if ("center" in g and "center_vertical" not in g) or "center_horizontal" in g else 0)
            if g.startswith("end"):
                pos = ix + iw - total_main
        else:
            pos = iy + ((ih - total_main) / 2 if ("center" in g and "center_horizontal" not in g) or "center_vertical" in g else 0)
        for c, (main, cross) in zip(kids, sizes):
            ml, mt, mr, mb = (self.px(v) for v in c.margin)
            # A list longer than its card is cut off, as the launcher clips the layout.
            if not horizontal and pos + mt + main > iy + ih + 0.5:
                break
            if horizontal:
                ch = cross
                if c.h == "match":
                    ch = ih - mt - mb
                cy = iy + mt
                if "center_vertical" in g or g == "center":
                    cy = iy + (ih - ch) / 2
                self.layout(c, pos + ml, cy, main, ch, img)
                pos += main + ml + mr
            else:
                cw = cross
                if c.w == "match":
                    cw = iw - ml - mr
                cx = ix + ml
                if "center_horizontal" in g or g == "center":
                    cx = ix + (iw - cw) / 2
                self.layout(c, cx, pos + mt, cw, main, img)
                pos += main + mt + mb

    def rounded(self, img, box, r, color):
        ss = 4
        x0, y0, x1, y1 = box
        w, h = int(math.ceil(x1 - x0)) + 2, int(math.ceil(y1 - y0)) + 2
        if w <= 2 or h <= 2:
            return
        mask = Image.new("L", (w * ss, h * ss), 0)
        ox, oy = (x0 - math.floor(x0)), (y0 - math.floor(y0))
        ImageDraw.Draw(mask).rounded_rectangle(
            (ox * ss, oy * ss, (ox + x1 - x0) * ss - 1, (oy + y1 - y0) * ss - 1), radius=r * ss, fill=255)
        mask = mask.resize((w, h), Image.LANCZOS)
        layer = Image.new("RGBA", (w, h), color[:3] + (255,))
        layer.putalpha(mask)
        img.alpha_composite(layer, (int(math.floor(x0)), int(math.floor(y0))))

    def draw_text(self, img, node: Text, x, y, w, h):
        f = self.font(node)
        text = node.text
        direction = "rtl" if node.font == "arabic" else None
        tw, th = self.text_size(node)
        if node.font == "display":
            tx = x + (w - tw) / 2 if node.align == "center" else x
            ty = y + (h - th) / 2
            draw = ImageDraw.Draw(img)
            for c, adv in zip(text, self.tracked(node, text)):
                draw.text((tx, ty), c, font=f, fill=self.palette[node.color][:3] + (255,))
                tx += adv
            return
        while tw > w + 0.5 and len(text) > 1:
            text = text[:-2] + "…"
            tw = f.getbbox(text, direction=direction)[2]
        tx = x + (w - tw) / 2 if node.align == "center" or node.w == "match" and node.align == "center" else x
        ty = y + (h - th) / 2
        ImageDraw.Draw(img).text((tx, ty), text, font=f, fill=self.palette[node.color][:3] + (255,), direction=direction)

    def render(self, node: Node, w_dp, h_dp):
        W, Hh = int(round(self.px(w_dp))), int(round(self.px(h_dp)))
        img = Image.new("RGBA", (W, Hh), (0, 0, 0, 0))
        self.layout(node, 0, 0, W, Hh, img)
        return img
