# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "scipy", "pillow", "scikit-image"]
# ///
"""The Octo-Agents app icon for every built-in theme (openspec app-icon-in-theme D2, D4).

  uv run tools/octo-icon.py

Reads tools/octo-icon-colours.json, which OctoIconTest holds against PiThemeStudio, and writes the adaptive icons, their pictures and the
aliases in AndroidManifest.xml. The numbers of the drawing are those of PiOctoIcon.kt: a change there is a change here.
"""
import json, re
from pathlib import Path
import numpy as np
from PIL import Image
from scipy import ndimage
from skimage.draw import polygon2mask

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
KOTLIN = (ROOT / "app/src/main/kotlin/app/pi/ui/components/PiOctoIcon.kt").read_text()
OUTLINE = re.search(r'OCTO_OUTLINE\s*=\s*"([^"]+)"', KOTLIN).group(1)
UNITS, SIZE, FINE = 108, 432, 4
SCALE = SIZE * FINE / UNITS


# ---- Colours, mixed in Oklab as Compose does.
def linear(c): return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
def gamma(c): c = np.clip(c, 0, 1); return np.where(c <= .0031308, 12.92 * c, 1.055 * c ** (1 / 2.4) - .055)
M1 = np.array([[.4122214708, .5363325363, .0514459929], [.2119034982, .6806995451, .1073969566], [.0883024619, .2817188376, .6299787005]])
M2 = np.array([[.2104542553, .793617785, -.0040720468], [1.9779984951, -2.428592205, .4505937099], [.0259040371, .7827717662, -.808675766]])
def rgb(h): return np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)])
def lab(c): return M2 @ np.cbrt(M1 @ linear(c))
def mix(a, b, t): return gamma(np.linalg.inv(M1) @ (np.linalg.inv(M2) @ (lab(a) + (lab(b) - lab(a)) * t)) ** 3)
def hexa(c): return "#" + "".join(f"{round(float(x) * 255):02X}" for x in np.clip(c, 0, 1))
WHITE, BLACK = np.ones(3), np.zeros(3)


# ---- The outline: M, C, Z and the circles of the face.
def shapes(d):
    out, at, points = [], None, []
    for cmd, args in re.findall(r"([MCaZ])([^MCaZ]*)", d):
        n = [float(x) for x in re.findall(r"-?\d*\.?\d+", args)]
        if cmd == "M": at = np.array(n[:2]); points = [at]
        elif cmd == "C":
            for i in range(0, len(n), 6):
                p = [at] + [np.array(n[i + k:i + k + 2]) for k in (0, 2, 4)]
                points += [(1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t * t * p[2] + t ** 3 * p[3] for t in np.linspace(0, 1, 60)[1:]]
                at = p[3]
        elif cmd == "a":  # Two halves of a circle: the first one says everything.
            r, dx = n[0], n[5]
            if dx > 0: points = [at + np.array([r - r * np.cos(a), r * np.sin(a)]) for a in np.linspace(0, 2 * np.pi, 240, endpoint=False)]
        else: out.append(np.array(points))
    return out


def mask():
    m = np.zeros((SIZE * FINE,) * 2, bool)
    for s in shapes(OUTLINE): m ^= polygon2mask(m.shape, s[:, ::-1] * SCALE - .5)
    return m


BODY = mask()
Y = (np.arange(SIZE * FINE) + .5) / SCALE
EDGE = ndimage.distance_transform_edt(np.pad(BODY, 1))[1:-1, 1:-1]


def down(stops, y0=28, y1=78):
    """Colour and strength from [y0] to [y1], for every line of the picture."""
    t, at = np.clip((Y - y0) / (y1 - y0), 0, 1), [s[0] for s in stops]
    return np.stack([np.interp(t, at, [s[1][k] for s in stops]) for k in range(3)], 1), np.interp(t, at, [s[2] for s in stops])


def over(base, colour, alpha):
    c, a = base; alpha = np.clip(alpha, 0, 1)[..., None]; colour = np.broadcast_to(colour, c.shape)
    return colour * alpha + c * (1 - alpha), alpha + a * (1 - alpha)


def octopus(shadows, fill, rim):
    pic = (np.zeros((SIZE * FINE, SIZE * FINE, 3)), np.zeros((SIZE * FINE, SIZE * FINE, 1)))
    for colour, strength, blur, drop in shadows:
        soft = ndimage.gaussian_filter(np.roll(BODY.astype(np.float32), round(drop * SCALE), 0), blur * SCALE)
        pic = over(pic, colour, soft * strength)
    c, a = down(fill); pic = over(pic, c[:, None, :], BODY * a[:, None])
    c, a = down(rim); pic = over(pic, c[:, None, :], (BODY & (EDGE <= RIM / 2 * SCALE)) * a[:, None])
    small = lambda x: x.reshape(SIZE, FINE, SIZE, FINE, -1).mean((1, 3))
    c, a = small(pic[0]), small(pic[1])
    return Image.fromarray((np.concatenate([np.where(a > 0, c / np.maximum(a, 1e-6), 0), a], 2).clip(0, 1) * 255).round().astype("uint8"), "RGBA")


RIM = 1.3
def accent_fill(c): return [(0, mix(c, WHITE, .18), 1), (.48, c, 1), (1, mix(c, BLACK, .16), 1)]
def accent_rim(c): return [(0, mix(c, WHITE, .42), .78), (.55, c, .25), (1, mix(c, BLACK, .34), .65)]


def draw(t):
    a, page, text, card = (rgb(t[k]) for k in ("accent", "page", "text", "card"))
    if t["dark"]:
        high = mix(card, text, .09)
        return [(0, mix(high, text, .07), 1), (1, high, 1)], octopus([(a, .44, 4.6, 2.6), (BLACK, .42, 1.1, 1.3)], accent_fill(a), accent_rim(a))
    paper = mix(WHITE, page, .30)
    return accent_fill(a), octopus([(mix(a, BLACK, .5), .36, 2.6, 3.2), (mix(a, BLACK, .6), .42, .7, .9)], [(0, mix(paper, WHITE, .4), 1), (1, paper, 1)], [(0, WHITE, .9), (1, mix(a, BLACK, .34), .16)])


def name(t): return f"{t['id'].replace('-', '_')}_{'night' if t['dark'] else 'day'}"
def component(t): return "".join(p.capitalize() for p in name(t).split("_"))


def main():
    themes = json.loads((ROOT / "tools/octo-icon-colours.json").read_text())
    for old in [*RES.glob("mipmap-*/ic_octo_*"), *RES.glob("drawable/ic_octo_*")]: old.unlink()
    made = "<!-- Written by tools/octo-icon.py. -->"
    (RES / "drawable/ic_octo_monochrome.xml").write_text(f'<?xml version="1.0" encoding="utf-8"?>\n{made}\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n    <path android:fillColor="#FFFFFF" android:fillType="evenOdd" android:pathData="{OUTLINE}" />\n</vector>\n')
    total = 0
    for t in themes:
        ground, picture = draw(t); n = name(t)
        file = RES / f"mipmap-xxxhdpi/ic_octo_{n}_fg.webp"; picture.save(file, quality=92, alpha_quality=100, method=6); total += file.stat().st_size
        items = "".join(f'\n                <item android:offset="{o}" android:color="{hexa(c)}" />' for o, c, _ in ground)
        (RES / f"mipmap-anydpi-v26/ic_octo_{n}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
{made}
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">
    <background><aapt:attr name="android:drawable"><vector android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
        <path android:pathData="M0,0H108V108H0Z"><aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="18" android:endX="54" android:endY="90">{items}
            </gradient>
        </aapt:attr></path>
    </vector></aapt:attr></background>
    <foreground android:drawable="@mipmap/ic_octo_{n}_fg" />
    <monochrome android:drawable="@drawable/ic_octo_monochrome" />
</adaptive-icon>
''')
    manifest = ROOT / "app/src/main/AndroidManifest.xml"; text = manifest.read_text()
    alias = lambda c, i, on: f'''        <activity-alias android:name=".icon.{c}" android:targetActivity=".MainActivity" android:icon="@mipmap/{i}" android:enabled="{on}" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent-filter>
        </activity-alias>
'''
    begin, end = "        <!-- icons: begin", "        <!-- icons: end -->"
    body = begin + ". Written by tools/octo-icon.py: the place on the home screen, one for each icon. Exactly one is on (AppIcons.kt). -->\n" + alias("Pi", "ic_launcher", "true") + "".join(alias(component(t), f"ic_octo_{name(t)}", "false") for t in themes)
    manifest.write_text(text[:text.index(begin)] + body + text[text.index(end):])
    print(len(themes), "icons,", total // 1024, "KB of pictures")


if __name__ == "__main__":
    main()
