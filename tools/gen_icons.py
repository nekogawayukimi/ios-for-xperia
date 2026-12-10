#!/usr/bin/env python3
"""Génère les icônes adaptatives originales des apps Libre Xperia (fond dégradé + pictogramme au trait)."""
import os

def circle(cx, cy, r):
    return f"M{cx-r},{cy}a{r},{r} 0 1,0 {2*r},0a{r},{r} 0 1,0 {-2*r},0z"

def rect(x, y, w, h, rx):
    return (f"M{x+rx},{y}h{w-2*rx}a{rx},{rx} 0 0,1 {rx},{rx}v{h-2*rx}a{rx},{rx} 0 0,1 {-rx},{rx}"
            f"h{-(w-2*rx)}a{rx},{rx} 0 0,1 {-rx},{-rx}v{-(h-2*rx)}a{rx},{rx} 0 0,1 {rx},{-rx}z")

APPS = {
    "launcher": ("#7C8CFF", "#5146D9", [rect(5,5,6,6,1.6), rect(13,5,6,6,1.6), rect(5,13,6,6,1.6), rect(13,13,6,6,1.6)]),
    "phone": ("#34C77B", "#1E9B5A", ["M6.6 3.5h2.6l1.4 4-2 1.3a12 12 0 0 0 6.6 6.6l1.3-2 4 1.4v2.6a2 2 0 0 1-2.2 2A17 17 0 0 1 4.6 5.7a2 2 0 0 1 2-2.2z"]),
    "contacts": ("#A3ABBB", "#5C6474", [rect(4.5,3.5,15,17,2.5), circle(12,10,2.8), "M7.8 17c.8-2.2 2.3-3.4 4.2-3.4s3.4 1.2 4.2 3.4"]),
    "messages": ("#3DD68C", "#16A35F", ["M12 4c4.6 0 8 3 8 6.8s-3.4 6.7-8 6.7c-1 0-2-.1-2.9-.4L5 19l1-3.4C4.8 14.4 4 12.7 4 10.8 4 7 7.4 4 12 4z"]),
    "weather": ("#4FB3FF", "#2C64D8", [circle(12,12,4), "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4"]),
    "calculator": ("#FF9F43", "#E67312", [rect(5,3.5,14,17,2.5), "M8 7.5h8M8.5 12h.01M12 12h.01M15.5 12h.01M8.5 16h.01M12 16h.01M15.5 16h.01"]),
    "clock": ("#2B2F38", "#111318", [circle(12,12,8.5), "M12 7.5V12l3 2"]),
    "calendar": ("#FF6B6B", "#E23D50", [rect(4,5.5,16,14.5,2), "M4 10h16M8.5 3.5v4M15.5 3.5v4"]),
    "settings": ("#9AA0AE", "#4E5462", [circle(12,12,3.2), "M12 3.5v3M12 17.5v3M3.5 12h3M17.5 12h3M6 6l2.1 2.1M15.9 15.9 18 18M6 18l2.1-2.1M15.9 8.1 18 6"]),
    "files": ("#5B9DFF", "#3657D9", ["M3.5 7A1.5 1.5 0 0 1 5 5.5h4.5l2 2H19A1.5 1.5 0 0 1 20.5 9v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z"]),
}

OUT = "core/design/src/main/res/drawable"
os.makedirs(OUT, exist_ok=True)
SCALE = 1.5
OFF = (108 - 24 * SCALE) / 2

for name, (top, bottom, paths) in APPS.items():
    bg = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear"
                android:startX="30" android:startY="0"
                android:endX="78" android:endY="108"
                android:startColor="{top}" android:endColor="{bottom}" />
        </aapt:attr>
    </path>
</vector>
'''
    strokes = "\n".join(
        f'''        <path android:pathData="{p}"
            android:strokeColor="#FFFFFF" android:strokeWidth="1.9"
            android:strokeLineCap="round" android:strokeLineJoin="round" />''' for p in paths)
    fg = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <group android:scaleX="{SCALE}" android:scaleY="{SCALE}"
        android:translateX="{OFF}" android:translateY="{OFF}">
{strokes}
    </group>
</vector>
'''
    open(f"{OUT}/ic_app_{name}_bg.xml", "w").write(bg)
    open(f"{OUT}/ic_app_{name}_fg.xml", "w").write(fg)
print("ok")
