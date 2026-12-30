# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "scipy", "pillow", "scikit-image"]
# ///
"""The groove of the brand's pi in the page of an empty chat (openspec carved-pi D1).

  uv run tools/carved-pi.py

The groove is deepest on the outline itself. Of its two walls, one looks at the light, which comes from above and a little from the left, and
one lies in shadow. Each gets a picture that holds only how much; PiCarvedMark.kt gives them the colours of the theme.
"""
import re
from pathlib import Path
import numpy as np
from PIL import Image
from scipy import ndimage
from skimage.draw import polygon2mask

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
SIZE, FINE = 600, 4
MARGIN = 2.6        # Room around the letter, in units of the icon.
HALF = .469         # Half the width of the groove, in the same units.
LIGHT = np.array([-.52, -.854])


def outline():
    d = re.search(r'pathData="([^"]+)"', (RES / "drawable/studio_porcelain.xml").read_text()).group(1); points = []
    for cmd, args in re.findall(r"([MLCZ])([^MLCZ]*)", d):
        n = [float(x) for x in re.findall(r"-?[\d.]+", args)]
        if cmd in "ML": points.append(np.array(n[:2]))
        elif cmd == "C":
            p = [points[-1]] + [np.array(n[k:k + 2]) for k in (0, 2, 4)]
            points += [(1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t * t * p[2] + t ** 3 * p[3] for t in np.linspace(0, 1, 60)[1:]]
    return np.array(points)


def main():
    p = outline(); low, high = p.min(0), p.max(0); side = (high - low).max() + 2 * MARGIN; k = SIZE * FINE / side
    inside = polygon2mask((SIZE * FINE,) * 2, ((p - (low + high) / 2) * k + SIZE * FINE / 2)[:, ::-1])
    away = ndimage.gaussian_filter(np.where(inside, -ndimage.distance_transform_edt(inside), ndimage.distance_transform_edt(~inside)), 1.6 * SIZE * FINE / 2048)
    down, across = np.gradient(away); steep = np.hypot(across, down) + 1e-6; w = HALF * k
    wall = np.clip((w - np.abs(away)) / (w * 3 / 19), 0, 1) * (.55 + .45 * np.clip(1 - np.abs(away) / w, 0, 1))
    faces = (across * LIGHT[0] + down * LIGHT[1]) / steep * np.where(away > 0, -1, 1)
    for name, much in (("light", faces), ("shade", -faces)):
        a = (np.clip(much, 0, 1) * wall).reshape(SIZE, FINE, SIZE, FINE).mean((1, 3))
        grey = Image.new("L", (SIZE, SIZE), 255); file = RES / f"drawable-nodpi/pi_groove_{name}.webp"
        Image.merge("RGBA", (grey, grey, grey, Image.fromarray((a * 255).round().astype("uint8")))).save(file, lossless=True, method=6); print(file.name, file.stat().st_size // 1024, "KB")
    print("top and foot of the letter at", *(round(float(((y - (low[1] + high[1]) / 2) * k / FINE + SIZE / 2) / SIZE), 4) for y in (low[1], high[1])), "of the picture")


if __name__ == "__main__":
    main()
