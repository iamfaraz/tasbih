"""
Builds the widget picker previews for the phone app's home screen widgets.

    python3 tools/widget_previews/previews.py

Writes, under mobile/src/main/res:

- layout/widget_preview_*.xml, the android:previewLayout of each widget (Android 12+);
- drawable/widget_preview_*.xml, the backgrounds and pictures those layouts use;
- values*/widget_preview_colors.xml, the preview colours: Material You on Android 12+,
  as the widgets use by default, and the app's own colours before that, light and dark;
- drawable-nodpi/widget_preview_image_*.png, the android:previewImage of each widget, which
  Android 11 and earlier show, drawn here in the app's own colours (and in
  drawable-night-nodpi, dark).

The previews show a made-up moment: Tuesday 15 December 2026 (6 Rajab 1448) at 2:10 PM, in
the middle of Dhuhr with Asr next. Run it again after changing a widget's look. It needs
Pillow with libraqm, for the Arabic.
"""

from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from engine import COLOR_PREFIX, Bar, Drawables, F, Gap, H, I, Renderer, T, V, XmlWriter  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "mobile/src/main/res"
SHARED_RES = ROOT / "shared/src/main/res"

# --------------------------------------------------------------------------------------------
# Colours
# --------------------------------------------------------------------------------------------

# The app's own palette, as widgetAppScheme in Theme.kt maps it, with Material 3's baseline
# error colours, which the app's scheme keeps.
APP_LIGHT = {
    "surface": "#FFFDF8", "on_surface": "#12302E",
    "surface_variant": "#FBF2E3", "on_surface_variant": "#5E716D",
    "primary": "#17625E", "on_primary": "#FFFDF8",
    "primary_container": "#F0DCAE", "on_primary_container": "#12302E",
    "secondary_container": "#FBF2E3", "on_secondary_container": "#12302E",
    "tertiary": "#C28F3E", "outline": "#5E716D",
    "tertiary_container": "#F6E3BE", "on_tertiary_container": "#3A2A0A",
    "error": "#BA1A1A", "on_error": "#FFFFFF", "error_container": "#FFDAD6", "on_error_container": "#410002",
    # As widget_colors.xml has them: paper cards, sand pills, lines in the empty-bead sand.
    "card": "#FFFDF8", "card_high": "#FFFDF8", "pill": "#FBF2E3", "line": "#EBDDBF", "track": "#EBDDBF",
}
APP_DARK = {
    "surface": "#0F1C1B", "on_surface": "#F6EEDF",
    "surface_variant": "#182A28", "on_surface_variant": "#A7B5B0",
    "primary": "#7CC4BC", "on_primary": "#0F1C1B",
    "primary_container": "#2B4340", "on_primary_container": "#F6EEDF",
    "secondary_container": "#182A28", "on_secondary_container": "#F6EEDF",
    "tertiary": "#E3B765", "outline": "#A7B5B0",
    "tertiary_container": "#4A3A1C", "on_tertiary_container": "#F6E3BE",
    "error": "#FFB4AB", "on_error": "#690005", "error_container": "#93000A", "on_error_container": "#FFDAD6",
    "card": "#0F1C1B", "card_high": "#0F1C1B", "pill": "#182A28", "line": "#2B403C", "track": "#2B403C",
}
# Material You, from the wallpaper's tonal palettes, as Material 3's dynamic schemes map them.
DYNAMIC_LIGHT = {
    "surface": "@android:color/system_neutral1_10", "on_surface": "@android:color/system_neutral1_900",
    "surface_variant": "@android:color/system_neutral2_100", "on_surface_variant": "@android:color/system_neutral2_700",
    "primary": "@android:color/system_accent1_600", "on_primary": "@android:color/system_accent1_0",
    "primary_container": "@android:color/system_accent1_100", "on_primary_container": "@android:color/system_accent1_900",
    "secondary_container": "@android:color/system_accent2_100", "on_secondary_container": "@android:color/system_accent2_900",
    "tertiary": "@android:color/system_accent3_600", "outline": "@android:color/system_neutral2_500",
    "tertiary_container": "@android:color/system_accent3_100", "on_tertiary_container": "@android:color/system_accent3_900",
    # The roles the Figma designs use that Glance lacks, as widget_colors.xml has them.
    "card": "@android:color/system_neutral1_50", "card_high": "@android:color/system_neutral1_100",
    "pill": "@android:color/system_neutral1_50", "line": "@android:color/system_neutral2_200",
    "track": "@android:color/system_neutral2_100",
}
DYNAMIC_DARK = {
    "surface": "@android:color/system_neutral1_900", "on_surface": "@android:color/system_neutral1_100",
    "surface_variant": "@android:color/system_neutral2_700", "on_surface_variant": "@android:color/system_neutral2_200",
    "primary": "@android:color/system_accent1_200", "on_primary": "@android:color/system_accent1_800",
    "primary_container": "@android:color/system_accent1_700", "on_primary_container": "@android:color/system_accent1_100",
    "secondary_container": "@android:color/system_accent2_700", "on_secondary_container": "@android:color/system_accent2_100",
    "tertiary": "@android:color/system_accent3_200", "outline": "@android:color/system_neutral2_400",
    "tertiary_container": "@android:color/system_accent3_700", "on_tertiary_container": "@android:color/system_accent3_100",
    "card": "@android:color/system_neutral1_900", "card_high": "@android:color/system_neutral1_800",
    "pill": "@android:color/system_neutral1_800", "line": "@android:color/system_neutral2_700",
    "track": "@android:color/system_neutral2_700",
}


def write_colors():
    sets = {
        "values": (APP_LIGHT, "The app's own colours, light, for widget previews before Android 12."),
        "values-night": (APP_DARK, "The app's own colours, dark, for widget previews before Android 12."),
        "values-v31": ({**APP_LIGHT, **DYNAMIC_LIGHT}, "Material You, light: the widgets' default colours on Android 12 and later."),
        "values-night-v31": ({**APP_DARK, **DYNAMIC_DARK}, "Material You, dark: the widgets' default colours on Android 12 and later."),
    }
    for folder, (colors, note) in sets.items():
        lines = [f'    <color name="{COLOR_PREFIX}{k}">{v}</color>' for k, v in colors.items()]
        path = RES / folder / "widget_preview_colors.xml"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- Generated by tools/widget_previews/previews.py. {note} -->\n"
            "<resources>\n" + "\n".join(lines) + "\n</resources>\n"
        )


def rgba(hex_color):
    h = hex_color[1:]
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# --------------------------------------------------------------------------------------------
# Generated pictures
# --------------------------------------------------------------------------------------------

VECTOR = """<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/widget_previews/previews.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{w}dp"
    android:height="{h}dp"
    android:viewportWidth="{w}"
    android:viewportHeight="{h}">
{paths}
</vector>
"""

ARCS = (20, 40, 60, 80, 100)


def arc_path(pct):
    """The counter ring's arc, from the top and clockwise, as ringArc draws it."""
    if pct >= 100:
        return "M50,5A45,45 0 1,1 50,95A45,45 0 1,1 50,5"
    t = math.radians(pct * 3.6)
    x, y = 50 + 45 * math.sin(t), 50 - 45 * math.cos(t)
    return f"M50,5A45,45 0 {1 if pct > 50 else 0},1 {x:.2f},{y:.2f}"


def moon_path(lit, waxing):
    """The lit part of the moon over widget_circle_filled (radius 11 of 24), as moonBitmap draws it."""
    w = 11 * abs(1 - 2 * lit)
    side = 1 if waxing else 0
    back = (0 if lit < 0.5 else 1) if waxing else (1 if lit < 0.5 else 0)
    return f"M12,1A11,11 0 0,{side} 12,23A{w:.2f},11 0 0,{back} 12,1Z"


# The sample day, in minutes after midnight.
FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA = 5 * 60 + 34, 6 * 60 + 59, 12 * 60 + 7, 15 * 60 + 36, 17 * 60 + 13, 18 * 60 + 39
NOW = 14 * 60 + 10
FORBIDDEN = [(SUNRISE, SUNRISE + 20), (MAGHRIB - 20, MAGHRIB)]
DUHA_START = SUNRISE + (MAGHRIB - SUNRISE) // 4
VOLUNTARY = [(SUNRISE + 20, DUHA_START), (DUHA_START, DHUHR - 10)]
TL_START, TL_END = FAJR - 30, ISHA + 30
TL_W, TL_H, TL_INSET = 288, 30, 6


def tl_x(minutes):
    return TL_INSET + (minutes - TL_START) / (TL_END - TL_START) * (TL_W - 2 * TL_INSET)


def timeline_paths():
    """The day timeline as TimelineWidget draws it, in the preview colours."""
    def rect(x0, y0, x1, y1, r, color):
        r = min(r, (x1 - x0) / 2, (y1 - y0) / 2)
        d = (f"M{x0 + r:.2f},{y0:.2f}H{x1 - r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x1:.2f},{y0 + r:.2f}"
             f"V{y1 - r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x1 - r:.2f},{y1:.2f}H{x0 + r:.2f}"
             f"A{r:.2f},{r:.2f} 0 0,1 {x0:.2f},{y1 - r:.2f}V{y0 + r:.2f}A{r:.2f},{r:.2f} 0 0,1 {x0 + r:.2f},{y0:.2f}Z")
        return f'    <path android:fillColor="@color/{COLOR_PREFIX}{color}" android:pathData="{d}" />'

    top, bottom = 2, 10
    paths = [rect(TL_INSET, top, TL_W - TL_INSET, bottom, 4, "track")]
    paths += [rect(tl_x(a), top, tl_x(b), bottom, 2, "tertiary") for a, b in VOLUNTARY]
    paths += [rect(tl_x(a), top, tl_x(b), bottom, 2, "error") for a, b in FORBIDDEN]
    for t in (FAJR, DHUHR, ASR, MAGHRIB, ISHA):
        x = tl_x(t)
        paths.append(rect(x - 0.75, bottom + 1, x + 0.75, bottom + 4, 0, "on_surface_variant"))
    nx = tl_x(NOW)
    paths.append(rect(nx - 1, 0, nx + 1, bottom + 3, 0, "primary"))
    paths.append(f'    <path android:fillColor="@color/{COLOR_PREFIX}primary" '
                 f'android:pathData="M{nx - 5:.2f},6A5,5 0 1,1 {nx + 5:.2f},6A5,5 0 1,1 {nx - 5:.2f},6Z" />')
    return "\n".join(paths)


MOON_DAY = 6  # 6 Rajab
MOON_LIT = (1 - math.cos(2 * math.pi * (MOON_DAY - 0.5) / 29.530589)) / 2


def write_pictures():
    d = RES / "drawable"
    for pct in ARCS:
        (d / f"widget_preview_arc_{pct}.xml").write_text(VECTOR.format(w=100, h=100, paths=(
            f'    <path android:pathData="{arc_path(pct)}" android:strokeColor="#FFFFFFFF" '
            'android:strokeWidth="10" android:strokeLineCap="round" />')))
    (d / "widget_preview_moon.xml").write_text(VECTOR.format(w=24, h=24, paths=(
        f'    <path android:fillColor="#FFFFFFFF" android:pathData="{moon_path(MOON_LIT, True)}" />')))
    (d / "widget_preview_timeline.xml").write_text(VECTOR.format(w=TL_W, h=TL_H, paths=timeline_paths()))


# --------------------------------------------------------------------------------------------
# Pieces shared by several previews
# --------------------------------------------------------------------------------------------

def arc(pct):
    return f"widget_preview_arc_{min(ARCS, key=lambda a: abs(a - pct))}"


def ring(size, pct, track, color, *centre):
    return F(
        I("widget_ring_track", track, size),
        I(arc(pct), color, size),
        *centre,
        w=size, h=size,
    )


def centred(*children, **kw):
    return V(*children, w="wrap", h="wrap", gravity="center_horizontal", lgravity="center", **kw)


def circle_icon(size, bg, drawable, tint, icon):
    return F(I(drawable, tint, icon, lgravity="center"), w=size, h=size, bg=bg, radius=size / 2)


def pill(text, bg, ink, size=12, radius=10, pad=(8, 2), icon=None, bold=False, icon_size=12):
    kids = []
    if icon:
        kids += [I(icon, ink, icon_size), Gap(w=4)]
    kids.append(T(text, ink, size, bold=bold))
    return H(*kids, w="wrap", bg=bg, radius=radius, pad=pad, gravity="center_vertical")


def day_header():
    return H(
        T("Tuesday", "on_surface", 17, bold=True),
        Gap(w=8),
        T("6 Rajab 1448", "on_surface_variant", 14, weight=1, w=0),
        pill("Lahore", "secondary_container", "on_secondary_container", size=13, radius=14, pad=(10, 4), icon="ic_pin", icon_size=14),
        pad=(4, 0), gravity="center_vertical",
    )


def prayed_circle(prayed, color):
    if prayed:
        return F(I("widget_circle_filled", color, 24, lgravity="center"),
                 I("widget_check", "on_primary", 24, lgravity="center"), w=32, h=32)
    return F(I("widget_circle_outline", color, 24, lgravity="center"), w=32, h=32)


# --------------------------------------------------------------------------------------------
# The previews: (name, widget size in dp for the PNG, layout)
# --------------------------------------------------------------------------------------------

def counter():
    # As in M1: a thick ring, the count in big digits, the phrase in Arabic as the app names it.
    return V(
        ring(96, 70, "track", "primary", centred(
            T("23", "on_primary_container", 29, font="display"),
            T("of 33", "on_primary_container", 13),
        )),
        Gap(h=2),
        T("سُبْحَانَ اللّٰهِ", "on_primary_container", 18, font="arabic", pad=(8, 0)),
        bg="primary_container", radius=28, pad=12, gravity="center",
    )


def strip():
    return H(
        circle_icon(48, "primary", "widget_plus", "on_primary", 24),
        V(
            H(T("Subhan Allah", "on_surface", 16, medium=True),
              T("  23/33", "on_surface_variant", 14),
              T(" · round 2", "on_surface_variant", 12)),
            Gap(h=6),
            Bar(0.7, 6, "primary", "track"),
            w=0, h="wrap", weight=1, margin=(12, 0),
        ),
        circle_icon(40, "secondary_container", "widget_reset", "on_secondary_container", 20),
        h="match", bg="pill", radius=36, pad=(10, 8), gravity="center_vertical",
    )


def sequence():
    def phrase(name, count, target, current):
        return V(
            H(T(name, "on_surface", 13, bold=current, w=0, weight=1), T(f"{count}/{target}", "on_surface_variant", 12)),
            Gap(h=3),
            Bar(count / target, 4, "primary", "surface_variant"),
            h="wrap", margin=(0, 0, 0, 6),
        )

    return H(
        ring(88, 60, "surface_variant", "primary", centred(
            T("53", "on_surface", 24, medium=True),
            T("of 100", "on_surface_variant", 11),
        )),
        V(
            phrase("Subhan Allah", 33, 33, False),
            phrase("Alhamdulillah", 20, 33, True),
            phrase("Allahu Akbar", 0, 34, False),
            Gap(h=0, weight=1),
            H(pill("Today 153", "secondary_container", "on_secondary_container", radius=12, pad=(10, 4)),
              Gap(weight=1),
              F(T("+1", "on_primary", 14, bold=True, lgravity="center"), w=56, h=32, bg="primary", radius=16),
              gravity="center_vertical"),
            w=0, weight=1, margin=(14, 0, 0, 0),
        ),
        h="match", bg="card", radius=28, pad=14, gravity="center_vertical",
    )


SLOTS = [("Fajr", "5:34", True), ("Dhuhr", "12:07", True), ("Asr", "3:36", False), ("Maghrib", "5:13", False), ("Isha", "6:39", False)]


def today():
    def column(name, time, prayed):
        highlighted = name == "Asr"
        ink = "on_primary_container" if highlighted else "on_surface"
        color = "primary" if prayed else ("on_primary_container" if highlighted else "outline")
        return F(
            V(T(name, ink, 12), T(time, ink, 16, bold=True), Gap(h=4), prayed_circle(prayed, color),
              w="wrap", h="wrap", gravity="center_horizontal", pad=(4, 6), lgravity="center",
              bg="primary_container" if highlighted else None, radius=16 if highlighted else 0),
            w=0, h="match", weight=1,
        )

    return V(
        day_header(),
        Gap(h=8),
        H(*[column(*s) for s in SLOTS], h=0, weight=1, gravity="center_vertical"),
        bg="card", radius=28, pad=(12, 10),
    )


def countdown():
    # At the preview's 170dp the widget uses its closer spacing and leaves out the Arabic date
    # (CountdownFit.countdown).
    return V(
        V(
            pill("Next · Asr", "primary_container", "on_primary_container", size=13, radius=12, pad=(8, 3), icon="ic_sun", icon_size=14),
            Gap(h=6),
            T("1:26", "on_surface", 44, font="display"),
            Gap(h=4),
            T("until 3:36 PM", "on_surface_variant", 14),
            Gap(h=6),
            F(h=1, bg="line"),
            H(I("ic_crescent", "primary", 18), Gap(w=8), T("6 Rajab 1448", "on_surface", 15, medium=True),
              pad=(0, 6, 0, 0), gravity="center_vertical"),
            h="wrap", lgravity="center_vertical",
        ),
        bg="card_high", radius=28, pad=(16, 12), gravity="center_vertical",
    )


def next_prayer():
    return H(
        circle_icon(44, "primary_container", "ic_sun", "on_primary_container", 24),
        Gap(w=12),
        V(T("Asr", "on_surface", 17, medium=True), T("in 1h 26m", "primary", 14), w=0, h="wrap", weight=1),
        h="match", bg="pill", radius=36, pad=(10, 8), gravity="center_vertical",
    )


def day_row(name, time, ink="on_surface", bg=None, icon=None, tag=None, tag_colors=("secondary_container", "on_secondary_container"),
            note=None, bold=False, end=None):
    kids = []
    if icon:
        kids += [I(icon, ink, 14), Gap(w=8)]
    kids.append(T(name, ink, 14, bold=bold))
    if tag:
        kids += [Gap(w=6), pill(tag, tag_colors[0], tag_colors[1], size=10, radius=8, pad=(6, 1))]
    if note:
        kids += [Gap(w=6), T(note, ink, 11)]
    kids += [Gap(weight=1), T(time, ink, 14, bold=bold)]
    if end:
        kids += [Gap(w=4), end]
    return H(*kids, h=32, bg=bg, radius=16 if bg else 0, pad=(10, 0), margin=(0, 1), gravity="center_vertical")


def whole_day():
    voluntary = ("tertiary_container", "on_tertiary_container")
    return V(
        day_header(),
        Gap(h=6),
        day_row("Fajr", "5:34 AM", end=prayed_circle(True, "primary")),
        day_row("Sunrise", "6:59 AM", ink="on_surface_variant", icon="ic_sun"),
        day_row("Forbidden time", "6:59 – 7:19", ink="on_error_container", bg="error_container", icon="widget_warning"),
        day_row("Ishraq", "7:19 – 9:32", ink="on_surface_variant", tag="voluntary", tag_colors=voluntary),
        day_row("Duha", "9:32 – 11:57", ink="on_surface_variant", tag="voluntary", tag_colors=voluntary),
        day_row("Dhuhr", "12:07 PM", end=prayed_circle(True, "primary")),
        day_row("Asr", "3:36 PM", ink="primary", bg="primary_container", note="in 1h 26m", bold=True,
                end=prayed_circle(False, "primary")),
        day_row("Forbidden time", "4:53 – 5:13", ink="on_error_container", bg="error_container", icon="widget_warning"),
        day_row("Maghrib", "5:13 PM", end=prayed_circle(False, "primary")),
        bg="card", radius=28, pad=(12, 10),
    )


def forbidden():
    return H(
        circle_icon(48, "error", "widget_warning", "on_error", 24),
        Gap(w=12),
        V(T("Forbidden time", "on_error_container", 17, medium=True),
          T("Before Maghrib, until 5:13 PM", "on_error_container", 13), w=0, h="wrap", weight=1),
        ring(44, 60, "card", "error", T("12m", "on_error_container", 12, medium=True, lgravity="center")),
        h="match", bg="error_container", radius=36, pad=(10, 8), gravity="center_vertical",
    )


def month():
    def arrow(drawable):
        return circle_icon(32, "secondary_container", drawable, "on_secondary_container", 18)

    def cell(day, marked):
        if day is None:
            return F(w=0, h="match", weight=1)
        is_today, future = day == 15, day > 15
        ink = "on_primary" if is_today else "outline" if future else "on_surface"
        dots = F(I("widget_dots_5", "primary_container" if is_today else "track", (28, 4)),
                 *([I(f"widget_dots_{marked}", "on_primary" if is_today else "primary", (28, 4))] if marked else []), w=28, h=4)
        box = V(T(str(day), ink, 14, bold=is_today, medium=not is_today), Gap(h=2), dots,
                w="wrap", h="wrap", gravity="center_horizontal", lgravity="center", pad=(4, 3),
                bg="primary" if is_today else None, radius=10 if is_today else 0)
        return F(box, w=0, h="match", weight=1)

    # December 2026 starts on a Tuesday; weeks start on Monday.
    days = [None] + list(range(1, 32))
    days += [None] * (35 - len(days))
    marks = {d: (5 if d < 15 and d % 4 else 3 if d < 15 else 2 if d == 15 else 0) for d in range(1, 32)}
    rows = [H(*[cell(d, marks.get(d, 0)) for d in days[i:i + 7]], h=0, weight=1) for i in range(0, 35, 7)]
    return V(
        H(arrow("widget_chevron_left"),
          V(T("December 2026", "on_surface", 15, bold=True), T("Jumada al-Akhirah – Rajab 1448", "on_surface_variant", 11),
            w=0, h="wrap", weight=1, gravity="center_horizontal"),
          arrow("widget_chevron_right"), gravity="center_vertical"),
        Gap(h=4),
        H(*[T(d, "on_surface_variant", 12, w=0, weight=1, align="center") for d in "MTWTFSS"]),
        *rows,
        bg="card", radius=28, pad=10,
    )


def week():
    days = [("W", 9, 100), ("T", 10, 100), ("F", 11, 80), ("S", 12, 100), ("S", 13, 60), ("M", 14, 100), ("T", 15, 40)]

    def column(name, day, pct):
        is_today = day == 15
        return F(
            V(T(name, "on_primary_container" if is_today else "on_surface_variant", 12), Gap(h=4),
              ring(28, pct, "track", "primary",
                   T(str(day), "on_primary_container" if is_today else "on_surface", 12, bold=is_today, medium=not is_today,
                     lgravity="center")),
              w="wrap", h="wrap", gravity="center_horizontal", pad=4, lgravity="center",
              bg="primary_container" if is_today else None, radius=16 if is_today else 0),
            w=0, h="match", weight=1,
        )

    return H(*[column(*d) for d in days], h="match", bg="pill", radius=36, pad=(10, 6), gravity="center_vertical")


def hijri():
    return H(
        circle_icon(40, "primary", "ic_crescent", "on_primary", 22),
        Gap(w=10),
        V(T("6 Rajab", "on_surface_variant", 17, bold=True), T("1448 AH · Tuesday", "on_surface_variant", 12),
          w=0, h="wrap", weight=1),
        h="match", bg="pill", radius=36, pad=(10, 8), gravity="center_vertical",
    )


def time_left():
    return V(
        pill("Dhuhr", "primary_container", "on_primary_container", size=13, radius=12, pad=(8, 3), icon="ic_sun", icon_size=14),
        Gap(h=10),
        T("1:26", "on_surface", 44, font="display"),
        Gap(h=8),
        T("left · ends 3:36 PM", "on_surface_variant", 14),
        Gap(h=10),
        Bar(1 - (NOW - DHUHR) / (ASR - DHUHR), 6, "primary", "track"),
        bg="card_high", radius=28, pad=(16, 14), gravity="center_vertical",
    )


def voluntary():
    # At 10:15 AM, so the preview shows Duha as the one to pray now.
    def row(name, times, night=False, tag=None, running=False):
        ink = "on_primary_container" if running else "on_surface"
        kids = [I("ic_crescent" if night else "ic_sun", ink if running else "primary", 14), Gap(w=8),
                T(name, ink, 14, bold=running)]
        if tag:
            kids += [Gap(w=6), pill(tag, "primary" if running else "secondary_container",
                                    "on_primary" if running else "on_secondary_container", size=10, radius=8, pad=(6, 1))]
        kids += [Gap(weight=1), T(times, ink if running else "on_surface_variant", 13)]
        return H(*kids, h=0, weight=1, bg="primary_container" if running else None, radius=10 if running else 0,
                 pad=(8, 0), margin=(0, 1), gravity="center_vertical")

    return V(
        T("Voluntary prayers", "on_surface", 15, bold=True, pad=(4, 0)),
        Gap(h=4),
        row("Duha", "9:32 – 11:57", tag="now", running=True),
        row("Awwabin", "5:13 – 6:39", night=True, tag="in 6h 58m"),
        row("Tahajjud", "1:55 – 5:34", night=True),
        row("Ishraq", "7:20 – 9:33", tag="tomorrow"),
        bg="card", radius=28, pad=(12, 10),
    )


def moon():
    return V(
        H(F(I("widget_circle_filled", "surface_variant", 44), I("widget_preview_moon", "tertiary", 44), w=44, h=44),
          Gap(w=10),
          V(T(str(MOON_DAY), "on_surface", 28, bold=True), T("Rajab", "on_surface_variant", 12), w=0, h="wrap", weight=1),
          gravity="center_vertical"),
        Gap(h=0, weight=1),
        T("Waxing crescent", "on_surface", 13, medium=True),
        T("٦ رجب ١٤٤٨ هـ", "on_surface_variant", 13, font="arabic"),
        Gap(h=6),
        pill("White days in 7 days", "secondary_container", "on_secondary_container", size=11),
        Gap(h=6),
        Bar(MOON_DAY / 30, 4, "tertiary", "surface_variant"),
        bg="card", radius=28, pad=14,
    )


def timeline():
    # Each letter is 12dp wide and centred on its tick, spaced out by weights in the
    # timeline's own units so the letters line up with the picture at most widths.
    letters = [("F", FAJR), ("D", DHUHR), ("A", ASR), ("M", MAGHRIB), ("I", ISHA)]
    kids, edge = [], 0.0
    for letter, minutes in letters:
        left = tl_x(minutes) - 6
        kids.append(Gap(weight=max(0.01, left - edge)))
        kids.append(T(letter, "on_surface_variant", 10, bold=True, w=12, align="center"))
        edge = left + 12
    kids.append(Gap(weight=max(0.01, TL_W - edge)))
    return V(
        H(I("ic_sun", "primary", 16), Gap(w=6), T("Asr", "on_surface", 13, medium=True, w=0, weight=1),
          T("in 1h 26m", "on_surface_variant", 13), gravity="center_vertical"),
        Gap(h=0, weight=1),
        F(I("widget_preview_timeline", None, (TL_W, TL_H), w="match"),
          H(*kids, h="wrap", lgravity="bottom"),
          h=TL_H),
        bg="pill", radius=36, pad=(16, 10),
    )


# name: (provider file key, PNG size in dp, builder)
PREVIEWS = {
    "counter": ((170, 170), counter),
    "strip": ((330, 76), strip),
    "sequence": ((330, 170), sequence),
    "today": ((330, 170), today),
    "countdown": ((170, 170), countdown),
    "next": ((170, 76), next_prayer),
    "day": ((330, 360), whole_day),
    "forbidden": ((330, 76), forbidden),
    "month": ((330, 330), month),
    "week": ((330, 76), week),
    "hijri": ((170, 76), hijri),
    "timeleft": ((170, 170), time_left),
    "voluntary": ((330, 170), voluntary),
    "moon": ((170, 170), moon),
    "timeline": ((330, 76), timeline),
}

PNG_DENSITY = 2.0


def main():
    write_colors()
    write_pictures()
    xml = XmlWriter(RES)
    fonts = {"sans": SHARED_RES / "font/dm_sans.ttf", "arabic": SHARED_RES / "font/amiri.ttf"}
    renderers = {}
    for folder, colors in (("drawable-nodpi", APP_LIGHT), ("drawable-night-nodpi", APP_DARK)):
        palette = {k: rgba(v) for k, v in colors.items()}
        drawables = Drawables([RES / "drawable", SHARED_RES / "drawable"], palette)
        renderers[folder] = Renderer(palette, drawables, fonts, PNG_DENSITY)
        (RES / folder).mkdir(exist_ok=True)
    for key, ((w, h), build) in PREVIEWS.items():
        node = build()
        xml.write_layout(f"widget_preview_{key}", node)
        for folder, renderer in renderers.items():
            renderer.render(node, w, h).save(RES / folder / f"widget_preview_image_{key}.png", optimize=True)
    xml.write_backgrounds()
    print(f"Wrote {len(PREVIEWS)} previews")


if __name__ == "__main__":
    main()
