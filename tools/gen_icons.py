#!/usr/bin/env python3
"""
Génère les icônes originales des apps Libre Xperia (esprit iOS : squircle, dégradés,
pictogrammes pleins, reflets de verre), sans reprendre aucune icône Apple.

Pour chaque app, dans :core:design :
  drawable/ic_app_<id>_bg.xml       fond clair (dégradé coloré + reflet)
  drawable/ic_app_<id>_fg.xml       pictogramme clair (blanc + accents)
  drawable/ic_app_<id>_bg_dark.xml  fond sombre
  drawable/ic_app_<id>_fg_dark.xml  pictogramme sombre (couleur de l'app)
  drawable/ic_app_<id>_mono.xml     calque monochrome (icônes à thème Android 13+)
  mipmap-anydpi/ic_libre_<id>.xml   icône adaptative prête à l'emploi (manifest)

Et tools/icons/planche.html : la planche de présentation (clair, sombre, teinté).

Repère : grille adaptative 108 × 108, zone sûre = cercle de 66 de diamètre au centre.
Les pictogrammes tiennent dans 30..78.

Lancer depuis la racine du dépôt : python3 tools/gen_icons.py
"""
import math
import os

W = 108
C = 54


# ---------------------------------------------------------------- formes

def circle(cx, cy, r):
    # Sens horaire (sweep 1) partout, pour que les unions en « nonZero » s'additionnent.
    return f"M{cx - r:g},{cy:g}a{r:g},{r:g} 0 1,1 {2 * r:g},0a{r:g},{r:g} 0 1,1 {-2 * r:g},0z"


def rrect(x, y, w, h, r):
    return (f"M{x + r:g},{y:g}h{w - 2 * r:g}a{r:g},{r:g} 0 0,1 {r:g},{r:g}v{h - 2 * r:g}"
            f"a{r:g},{r:g} 0 0,1 {-r:g},{r:g}h{-(w - 2 * r):g}a{r:g},{r:g} 0 0,1 {-r:g},{-r:g}"
            f"v{-(h - 2 * r):g}a{r:g},{r:g} 0 0,1 {r:g},{-r:g}z")


def line(x1, y1, x2, y2):
    return f"M{x1:g},{y1:g}L{x2:g},{y2:g}"


def polar(cx, cy, r, deg):
    a = math.radians(deg - 90)
    return cx + r * math.cos(a), cy + r * math.sin(a)


def arc(cx, cy, r, a0, a1):
    x0, y0 = polar(cx, cy, r, a0)
    x1, y1 = polar(cx, cy, r, a1)
    large = 1 if (a1 - a0) % 360 > 180 else 0
    return f"M{x0:.2f},{y0:.2f}A{r:g},{r:g} 0 {large},1 {x1:.2f},{y1:.2f}"


import re

_TOK = re.compile(r"[A-Za-z]|-?(?:\d+\.?\d*|\.\d+)(?:e-?\d+)?")
_ARGS = {"m": 2, "l": 2, "h": 1, "v": 1, "c": 6, "s": 4, "q": 4, "t": 2, "a": 7, "z": 0}


def scale_path(d, k, cx=C, cy=C):
    """Agrandit un tracé de k autour de (cx, cy) (commandes absolues et relatives)."""
    if k == 1:
        return d
    toks = _TOK.findall(d)
    out, i, cmd = [], 0, None
    while i < len(toks):
        t = toks[i]
        if t.isalpha():
            cmd = t
            out.append(t)
            i += 1
            if t in "zZ":
                continue
            continue
        n = _ARGS[cmd.lower()]
        vals = [float(x) for x in toks[i:i + n]]
        i += n
        absolute = cmd.isupper()
        lc = cmd.lower()
        res = []
        for j, v in enumerate(vals):
            if lc == "a" and j in (2, 3, 4):
                res.append(v)
            elif lc == "a" and j in (0, 1):
                res.append(v * k)
            elif not absolute:
                res.append(v * k)
            elif lc == "h":
                res.append((v - cx) * k + cx)
            elif lc == "v":
                res.append((v - cy) * k + cy)
            else:
                idx = j - 5 if lc == "a" else j
                res.append((v - (cx if idx % 2 == 0 else cy)) * k + (cx if idx % 2 == 0 else cy))
        out.append(",".join(f"{v:.2f}".rstrip("0").rstrip(".") for v in res))
        if cmd == "m":
            cmd = "l"
        elif cmd == "M":
            cmd = "L"
    return re.sub(r"(?<=[\d.]) (?=[A-Za-z])", "", " ".join(out)).replace(" ", "")


def scale_paint(p, k):
    if isinstance(p, str) or p is None or k == 1:
        return p
    f = lambda v, c=C: (v - c) * k + c
    if p[0] == "lin":
        return ("lin", f(p[1]), f(p[2]), f(p[3]), f(p[4]), p[5])
    return ("rad", f(p[1]), f(p[2]), p[3] * k, p[4])


# ---------------------------------------------------------------- peintures
# Une peinture : "#RRGGBB" ou ("lin", x1, y1, x2, y2, [(pos, "#RRGGBB", alpha)...])
# ou ("rad", cx, cy, r, [...]).

def lin(c1, c2, x1=C, y1=30, x2=C, y2=78):
    return ("lin", x1, y1, x2, y2, [(0, c1, 1), (1, c2, 1)])


WHITE = "#FFFFFF"


class El:
    """Un tracé du pictogramme. role : main (plein), soft (voile), accent (couleur propre)."""

    def __init__(self, d, role="main", evenodd=False, stroke=None, width=0, cap="round",
                 light=None, dark=None, mono=None, alpha=1.0, mono_alpha=None, shadow=True):
        self.d, self.role, self.evenodd = d, role, evenodd
        self.stroke, self.width, self.cap = stroke, width, cap
        self.paints = {"light": light, "dark": dark, "mono": mono}
        self.alpha, self.mono_alpha, self.shadow = alpha, mono_alpha, shadow


SOFT_ALPHA = 0.5


def resolve(el, mode, icon):
    """Renvoie (peinture, alpha) d'un tracé selon le mode."""
    if el.paints.get(mode) is not None:
        p = el.paints[mode]
        return p, el.alpha
    if mode == "mono":
        a = el.mono_alpha if el.mono_alpha is not None else (SOFT_ALPHA if el.role == "soft" else 1.0)
        return WHITE, a
    if el.role == "accent":
        return el.paints.get("light") or WHITE, el.alpha
    glyph = WHITE if mode == "light" else icon["glyph_dark"]
    return glyph, (SOFT_ALPHA if el.role == "soft" else el.alpha)


# ---------------------------------------------------------------- les icônes

def bg_paint(c1, c2):
    return ("lin", 30, 6, 78, 102, [(0, c1, 1), (1, c2, 1)])


DARK_BG = bg_paint("#2C2C33", "#111114")


def icon_launcher():
    s, g = 19, 5
    x0 = C - s - g / 2
    x1 = C + g / 2
    return [
        El(rrect(x0, x0, s, s, 6)),
        El(rrect(x1, x0, s, s, 6), "soft"),
        El(rrect(x0, x1, s, s, 6), "soft"),
        El(circle(x1 + s / 2, x1 + s / 2, s / 2), "accent",
           light=lin("#7FFBEA", "#2FD3C8", y1=x1, y2=x1 + s),
           dark=lin("#7FFBEA", "#2FD3C8", y1=x1, y2=x1 + s)),
    ]


def icon_settings():
    els = []
    for y, k in ((38, 62), (54, 41), (70, 56)):
        els.append(El(line(33, y, 75, y), "soft", stroke=True, width=5))
        els.append(El(line(33, y, k, y), stroke=True, width=5))
        els.append(El(circle(k, y, 6.5), light=WHITE))
    return els


# Combiné : dessiné à la main dans la grille 108 (aucun emprunt).
HANDSET = ("M41.5,31.5c2.2-1.4,5-0.8,6.3,1.4l4.4,7.4c1.2,2,0.8,4.6-1,6.1l-3.3,2.8"
           "c1.9,4.6,5.5,8.6,10.2,11.1l2.9-3.1c1.6-1.7,4.2-2,6.1-0.7l7.1,4.8"
           "c2.1,1.4,2.6,4.3,1.1,6.4l-2.6,3.6c-2.1,2.9-5.9,4.1-9.3,2.8"
           "C51.4,73.8,38.4,61,33.5,46.2c-1.1-3.4,0.1-7.2,3-9.3z")


def icon_phone():
    return [El(HANDSET)]


def icon_contacts():
    return [
        El(circle(54, 43, 10.5)),
        El("M33.5,75.5c1.8-10.3,10.2-17,20.5-17s18.7,6.7,20.5,17c0.2,1.1-0.7,2.1-1.8,2.1h-37.4"
           "c-1.1,0-2-1-1.8-2.1z"),
    ]


def icon_messages():
    bubble = ("M54,31C67.3,31,78,39.9,78,51C78,62.1,67.3,71,54,71C51.3,71,48.7,70.6,46.3,69.9"
              "C43.2,72.6,38.9,74.6,33.8,75C33,75.1,32.5,74.2,33,73.6C35.2,71.1,36.5,68.4,36.9,65.6"
              "C32.6,62,30,56.8,30,51C30,39.9,40.7,31,54,31z")
    return [El(bubble)]


def icon_weather():
    cloud = (circle(58, 57, 12.5) + circle(71, 61.5, 9) + circle(44.5, 63, 8.5)
             + rrect(36, 60, 44, 16.5, 8.25))
    sun = ("rad", 45, 40, 16, [(0, "#FFF3A8", 1), (0.7, "#FFD23F", 1), (1, "#FFB21E", 1)])
    return [
        El(circle(46, 44, 13), "accent", light=sun, dark=sun, mono_alpha=0.55),
        El(cloud),
    ]


def icon_calculator():
    a, b, r = 41, 67, 7.5
    return [
        El(line(a - r, a, a + r, a) + line(a, a - r, a, a + r), stroke=True, width=6),
        El(line(b - r, a, b + r, a), stroke=True, width=6),
        El(line(a - 5.5, b - 5.5, a + 5.5, b + 5.5) + line(a + 5.5, b - 5.5, a - 5.5, b + 5.5), stroke=True, width=6),
        El(line(b - r, b - 4, b + r, b - 4) + line(b - r, b + 4, b + r, b + 4), stroke=True, width=6),
    ]


def icon_clock():
    ticks = "".join(line(*polar(C, C, 21, a), *polar(C, C, 17.5, a)) for a in range(0, 360, 90))
    face_l = ("rad", 50, 46, 30, [(0, "#FFFFFF", 1), (1, "#E3E8F4", 1)])
    face_d = ("rad", 50, 46, 30, [(0, "#2B3047", 1), (1, "#1A1D2B", 1)])
    ink_l, ink_d = "#1B2033", "#EEF1FA"
    return [
        El(circle(C, C, 25), light=face_l, dark=face_d),
        El(ticks, stroke=True, width=3, light=ink_l, dark=ink_d, mono=WHITE, mono_alpha=0, shadow=False),
        El(line(C, C, *polar(C, C, 11, 305)), stroke=True, width=3.6, light=ink_l, dark=ink_d,
           mono=WHITE, mono_alpha=0, shadow=False),
        El(line(C, C, *polar(C, C, 16.5, 60)), stroke=True, width=3, light=ink_l, dark=ink_d,
           mono=WHITE, mono_alpha=0, shadow=False),
        El(line(*polar(C, C, 5, 200), *polar(C, C, 19, 20)), "accent", stroke=True, width=1.6,
           light="#FF6A3D", dark="#FF7A50", mono_alpha=0, shadow=False),
        El(circle(C, C, 2.6), "accent", light="#FF6A3D", dark="#FF7A50", mono_alpha=0, shadow=False),
    ]


def icon_clock_mono():
    # En monochrome, le cadran devient un anneau avec aiguilles évidées.
    ring = circle(C, C, 25) + circle(C, C, 20.5)
    return [
        El(ring, evenodd=True),
        El(line(C, C, *polar(C, C, 11, 305)) + line(C, C, *polar(C, C, 16.5, 60)), stroke=True, width=3.6),
        El(circle(C, C, 3.2)),
    ]


def icon_calendar():
    head = "M40,32h28a10,10 0 0,1 10,10v3h-48v-3a10,10 0 0,1 10,-10z"
    body = "M30,48.5h48v18.5a10,10 0 0,1 -10,10h-28a10,10 0 0,1 -10,-10z"
    return [
        El(head + rrect(39.5, 26, 6, 12, 3) + rrect(62.5, 26, 6, 12, 3)),
        El(body),
        El(circle(54, 62.5, 7.5), "accent", light="#FF3B5C", dark="#FF5A6E", mono_alpha=0, shadow=False),
    ]


def icon_files():
    back = ("M36,30h9.5c1.7,0,3.2,0.8,4.2,2.1l2.6,3.4h20.7c3.3,0,6,2.7,6,6v26.5c0,3.3-2.7,6-6,6h-36"
            "c-3.3,0-6-2.7-6-6V36c0-3.3,2.7-6,6-6z")
    front = rrect(30, 43, 48, 32, 6)
    return [El(back, "soft"), El(front)]


def icon_privacy():
    shield = ("M54,28.5c0.6,0,1.2,0.1,1.8,0.3l16.5,5.8c1.6,0.6,2.7,2.1,2.7,3.8v12.8"
              "c0,13.2-8.3,22.4-19.6,27.3c-0.9,0.4-1.9,0.4-2.8,0"
              "c-11.3-4.9-19.6-14.1-19.6-27.3v-12.8c0-1.7,1.1-3.2,2.7-3.8l16.5-5.8c0.6-0.2,1.2-0.3,1.8-0.3z")
    keyhole = "M51,55.2a6,6 0 1,1 6,0l1.5,8.3a1.5,1.5 0 0,1 -1.5,1.7h-6a1.5,1.5 0 0,1 -1.5,-1.7z"
    half = ("M54,28.5c-0.6,0-1.2,0.1-1.8,0.3l-16.5,5.8c-1.6,0.6-2.7,2.1-2.7,3.8v12.8"
            "c0,13.2,8.3,22.4,19.6,27.3c0.45,0.2,0.9,0.3,1.4,0.3z")
    return [El(shield + keyhole, evenodd=True),
            El(half + keyhole, "accent", evenodd=True, light="#000000", dark="#000000", alpha=0.08, mono_alpha=0, shadow=False)]


ICONS = {
    # id: (titre, couleur haut, couleur bas, dégradé du pictogramme sombre, fonction)
    "launcher": ("Libre Xperia", "#6B6BFF", "#A13FE0", ("#B7B4FF", "#8E7BFF"), icon_launcher),
    "settings": ("Réglages", "#7D8BA3", "#3E4859", ("#E6EAF2", "#A9B3C4"), icon_settings),
    "phone": ("Téléphone", "#3EE08F", "#0E9B6C", ("#7BF0B4", "#2CCB83"), icon_phone),
    "contacts": ("Contacts", "#FFA24A", "#F0573C", ("#FFC48A", "#FF8352"), icon_contacts),
    "messages": ("Messages", "#53B4FF", "#2F5BF0", ("#9CD3FF", "#5D8BFF"), icon_messages),
    "weather": ("Météo", "#3BA7FF", "#1F48C9", ("#F4F8FF", "#C9DAFF"), icon_weather),
    "calculator": ("Calculatrice", "#FFB938", "#F2701E", ("#FFD27A", "#FF9A3C"), icon_calculator),
    "clock": ("Horloge", "#2E3655", "#0E1222", ("#FFFFFF", "#DCE2F2"), icon_clock),
    "calendar": ("Agenda", "#FF6680", "#D81E5B", ("#FFA0B0", "#FF5A7A"), icon_calendar),
    "privacy": ("Confidentialité", "#5C6CFF", "#1F2A86", ("#B3BCFF", "#7484FF"), icon_privacy),
    "files": ("Fichiers", "#2EDBC8", "#0C86AE", ("#8FF0E2", "#2CC4C9"), icon_files),
}

MONO_OVERRIDE = {"clock": icon_clock_mono}

# Agrandissement des pictogrammes autour du centre (formes simples, bien lisibles).
SCALE = {"phone": 1.0, "launcher": 1.05, "files": 1.06, "settings": 1.04, "privacy": 1.06}

# Fond de l'horloge en mode sombre : bleu nuit plus profond, le cadran porte la couleur.
DARK_BG_OVERRIDE = {"clock": bg_paint("#1D2133", "#090B12")}


def glass_sheen(dark):
    """Reflet de verre en haut à gauche et léger assombrissement en bas."""
    hi = 0.20 if dark else 0.34
    return [
        (("rad", 30, 22, 70, [(0, "#FFFFFF", hi), (1, "#FFFFFF", 0)]), 1),
        (("lin", C, 60, C, 108, [(0, "#000000", 0), (1, "#000000", 0.16 if not dark else 0.25)]), 1),
    ]


# ---------------------------------------------------------------- sorties

def hex_a(color, alpha):
    a = max(0, min(255, round(alpha * 255)))
    return f"#{a:02X}{color[1:].upper()}"


def rgba(color, alpha):
    r, g, b = (int(color[i:i + 2], 16) for i in (1, 3, 5))
    return f"rgba({r},{g},{b},{alpha:g})"


def resolve_els(icon_id, mode):
    title, c1, c2, gd, fn = ICONS[icon_id]
    icon = {"glyph_dark": lin(*gd)}
    if mode == "mono" and icon_id in MONO_OVERRIDE:
        els = MONO_OVERRIDE[icon_id]()
    else:
        els = fn()
    k = SCALE.get(icon_id, 1)
    out = []
    for el in els:
        if k != 1 and not getattr(el, "_scaled", False):
            el.d = scale_path(el.d, k)
            el.width *= k
            el.paints = {m: scale_paint(v, k) for m, v in el.paints.items()}
            el._scaled = True
        paint, alpha = resolve(el, mode, icon)
        if alpha <= 0:
            continue
        out.append((el, paint, alpha))
    return out


def bg_layers(icon_id, dark):
    _, c1, c2, _, _ = ICONS[icon_id]
    base = DARK_BG_OVERRIDE.get(icon_id, DARK_BG) if dark else bg_paint(c1, c2)
    return [(base, 1)] + glass_sheen(dark)


# --- Android vector drawable

def avd_paint_attr(attr, paint, alpha):
    """Attributs ou bloc aapt pour une peinture."""
    if isinstance(paint, str):
        return f' android:{attr}="{hex_a(paint, alpha)}"', ""
    kind = paint[0]
    stops = paint[-1]
    items = "\n".join(
        f'                <item android:offset="{o:g}" android:color="{hex_a(c, a * alpha)}" />' for o, c, a in stops)
    if kind == "lin":
        _, x1, y1, x2, y2, _ = paint
        geo = (f'android:type="linear" android:startX="{x1:g}" android:startY="{y1:g}" '
               f'android:endX="{x2:g}" android:endY="{y2:g}"')
    else:
        _, cx, cy, r, _ = paint
        geo = (f'android:type="radial" android:centerX="{cx:g}" android:centerY="{cy:g}" '
               f'android:gradientRadius="{r:g}"')
    block = (f'\n        <aapt:attr name="android:{attr}">\n            <gradient {geo}>\n{items}\n'
             f'            </gradient>\n        </aapt:attr>\n    ')
    return "", block


def avd_path(d, paint, alpha, stroke=False, width=0, cap="round", evenodd=False, indent="    "):
    attr = "strokeColor" if stroke else "fillColor"
    inline, block = avd_paint_attr(attr, paint, alpha)
    extra = ""
    if stroke:
        extra += f' android:strokeWidth="{width:g}" android:strokeLineCap="{cap}" android:strokeLineJoin="round"'
    if evenodd:
        extra += ' android:fillType="evenOdd"'
    head = f'{indent}<path android:pathData="{d}"{inline}{extra}'
    if block:
        return head + ">" + block.replace("\n    ", "\n" + indent).rstrip() + f"\n{indent}</path>"
    return head + " />"


def avd(body):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Généré par tools/gen_icons.py : ne pas modifier à la main. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    xmlns:aapt="http://schemas.android.com/aapt"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n'
            f'{body}\n</vector>\n')


def avd_bg(icon_id, dark):
    return avd("\n".join(avd_path("M0,0h108v108h-108z", p, a) for p, a in bg_layers(icon_id, dark)))


def avd_fg(icon_id, mode):
    rows = []
    els = resolve_els(icon_id, mode)
    if mode == "light":
        shadow = [e for e, _, _ in els if e.shadow and e.role != "soft"]
        if shadow:
            rows.append('    <group android:translateY="1.4">')
            for e in shadow:
                rows.append(avd_path(e.d, "#000000", 0.14, e.stroke, e.width, e.cap, e.evenodd, "        "))
            rows.append("    </group>")
    for e, p, a in els:
        rows.append(avd_path(e.d, p, a, e.stroke, e.width, e.cap, e.evenodd))
    return avd("\n".join(rows))


def adaptive(icon_id):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Généré par tools/gen_icons.py. -->\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            f'    <background android:drawable="@drawable/ic_app_{icon_id}_bg" />\n'
            f'    <foreground android:drawable="@drawable/ic_app_{icon_id}_fg" />\n'
            f'    <monochrome android:drawable="@drawable/ic_app_{icon_id}_mono" />\n'
            '</adaptive-icon>\n')


# --- SVG (planche)

_gid = [0]


def svg_paint(paint, alpha, defs):
    if isinstance(paint, str):
        return paint, alpha
    _gid[0] += 1
    gid = f"g{_gid[0]}"
    stops = "".join(f'<stop offset="{o:g}" stop-color="{rgba(c, a)}"/>' for o, c, a in paint[-1])
    if paint[0] == "lin":
        _, x1, y1, x2, y2, _ = paint
        defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{x1:g}" y1="{y1:g}" '
                    f'x2="{x2:g}" y2="{y2:g}">{stops}</linearGradient>')
    else:
        _, cx, cy, r, _ = paint
        defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{cx:g}" cy="{cy:g}" '
                    f'r="{r:g}">{stops}</radialGradient>')
    return f"url(#{gid})", alpha


def svg_path(d, paint, alpha, defs, stroke=False, width=0, cap="round", evenodd=False):
    p, a = svg_paint(paint, alpha, defs)
    if stroke:
        return (f'<path d="{d}" fill="none" stroke="{p}" stroke-opacity="{a:g}" stroke-width="{width:g}" '
                f'stroke-linecap="{cap}" stroke-linejoin="round"/>')
    rule = ' fill-rule="evenodd"' if evenodd else ""
    return f'<path d="{d}" fill="{p}" fill-opacity="{a:g}"{rule}/>'


def squircle_d(x, y, s, frac=0.27):
    a = min(s * frac * 1.3, s / 2)
    b = a * 0.68
    return (f"M{x + a:g},{y:g}L{x + s - a:g},{y:g}C{x + s - a + b:g},{y:g} {x + s:g},{y + a - b:g} {x + s:g},{y + a:g}"
            f"L{x + s:g},{y + s - a:g}C{x + s:g},{y + s - a + b:g} {x + s - a + b:g},{y + s:g} {x + s - a:g},{y + s:g}"
            f"L{x + a:g},{y + s:g}C{x + a - b:g},{y + s:g} {x:g},{y + s - a + b:g} {x:g},{y + s - a:g}"
            f"L{x:g},{y + a:g}C{x:g},{y + a - b:g} {x + a - b:g},{y:g} {x + a:g},{y:g}Z")


def svg_icon(icon_id, mode, tint="#8FB4FF"):
    """mode : light, dark, tinted."""
    defs, body = [], []
    _gid[0] += 1
    clip = f"c{_gid[0]}"
    defs.append(f'<clipPath id="{clip}"><path d="{squircle_d(18, 18, 72)}"/></clipPath>')
    if mode == "tinted":
        body.append(f'<rect width="108" height="108" fill="#15161A"/>')
        body.append(svg_path("M0,0h108v108h-108z", ("rad", 30, 22, 70, [(0, "#FFFFFF", .10), (1, "#FFFFFF", 0)]), 1, defs))
        for e, p, a in resolve_els(icon_id, "mono"):
            body.append(svg_path(e.d, tint, a, defs, e.stroke, e.width, e.cap, e.evenodd))
    else:
        dark = mode == "dark"
        for p, a in bg_layers(icon_id, dark):
            body.append(svg_path("M0,0h108v108h-108z", p, a, defs))
        els = resolve_els(icon_id, mode)
        if not dark:
            sh = [e for e, _, _ in els if e.shadow and e.role != "soft"]
            if sh:
                body.append('<g transform="translate(0,1.4)">' + "".join(
                    svg_path(e.d, "#000000", 0.14, defs, e.stroke, e.width, e.cap, e.evenodd) for e in sh) + "</g>")
        for e, p, a in els:
            body.append(svg_path(e.d, p, a, defs, e.stroke, e.width, e.cap, e.evenodd))
    # Liseré de verre (planche uniquement ; sur Android le launcher le dessine).
    rim = f'<path d="{squircle_d(18.4, 18.4, 71.2)}" fill="none" stroke="rgba(255,255,255,{0.22 if mode != "light" else 0.28})" stroke-width="0.8"/>'
    return (f'<svg viewBox="18 18 72 72" xmlns="http://www.w3.org/2000/svg"><defs>{"".join(defs)}</defs>'
            f'<g clip-path="url(#{clip})">{"".join(body)}</g>{rim}</svg>')


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    res = os.path.join(root, "core/design/src/main/res")
    dr = os.path.join(res, "drawable")
    mip = os.path.join(res, "mipmap-anydpi")
    os.makedirs(dr, exist_ok=True)
    os.makedirs(mip, exist_ok=True)
    for i in ICONS:
        files = {
            f"ic_app_{i}_bg.xml": avd_bg(i, False),
            f"ic_app_{i}_bg_dark.xml": avd_bg(i, True),
            f"ic_app_{i}_fg.xml": avd_fg(i, "light"),
            f"ic_app_{i}_fg_dark.xml": avd_fg(i, "dark"),
            f"ic_app_{i}_mono.xml": avd_fg(i, "mono"),
        }
        for name, text in files.items():
            with open(os.path.join(dr, name), "w") as f:
                f.write(text)
        with open(os.path.join(mip, f"ic_libre_{i}.xml"), "w") as f:
            f.write(adaptive(i))
    # Fragments SVG pour la planche.
    out = os.path.join(root, "tools/icons")
    os.makedirs(out, exist_ok=True)
    import json
    data = {i: {"title": ICONS[i][0], "light": svg_icon(i, "light"), "dark": svg_icon(i, "dark"),
                "tinted": svg_icon(i, "tinted")} for i in ICONS}
    with open(os.path.join(out, "icons.json"), "w") as f:
        json.dump(data, f, ensure_ascii=False)
    print(f"{len(ICONS)} icônes générées")


if __name__ == "__main__":
    main()
