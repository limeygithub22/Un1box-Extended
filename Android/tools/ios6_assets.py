#!/usr/bin/env python3
"""Draw the iOS 6 Setup Assistant assets into app/src/main/res/drawable-nodpi.

The colours come from 2012 screenshots of the assistant, sampled and median-filtered:
the dark slate page (#4E525C and its weave), the near-black navigation bar with its
gloss, the dark Back chip, the blue Next chip, the silver secondary button and the
lock-screen slider. Every picture is drawn at 3x so it stays sharp on a modern phone.

Run: python3 tools/ios6_assets.py
"""
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
S = 3  # 3x: one dp is three pixels


def hexc(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def grad(stops, width, height):
    """Vertical gradient. stops: [(position 0..1, '#RRGGBB' or (r,g,b)), ...]."""
    ys = np.linspace(0.0, 1.0, height)
    stops = sorted((p, hexc(c) if isinstance(c, str) else c) for p, c in stops)
    img = np.zeros((height, width, 3), dtype=np.float64)
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        m = (ys >= p0) & (ys <= p1)
        if not m.any():
            continue
        t = ((ys[m] - p0) / max(p1 - p0, 1e-6))[:, None, None]
        img[m] = np.array(c0, dtype=np.float64)[None, None, :] * (1 - t) + \
            np.array(c1, dtype=np.float64)[None, None, :] * t
    return img


def rows(img, y, colour, alpha=1.0):
    c = np.array(hexc(colour) if isinstance(colour, str) else colour, dtype=np.float64)
    img[y, :, :] = img[y, :, :] * (1 - alpha) + c[None, :] * alpha
    return img


def save(img, name):
    a = np.clip(img, 0, 255).astype(np.uint8)
    Image.fromarray(a).save(OUT / name, optimize=True)
    print("wrote", name, a.shape[1], "x", a.shape[0])


def linen():
    """The page: fine vertical weave and a soft diagonal ripple, seamless at the edges."""
    n = 192
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    rng = np.random.default_rng(20120919)

    # Periodic noise: sums of sinusoids at whole-number frequencies, so it tiles exactly.
    weave = np.zeros((n, n))
    for fx, fy, amp in [(48, 0, 4.2), (96, 0, 2.0), (0, 24, 1.6), (12, 36, 0.9), (30, 6, 0.6)]:
        phase = rng.uniform(0, 2 * np.pi)
        weave += amp * np.sin(2 * np.pi * (fx * x + fy * y) / n + phase)
    # The fabric has a slight horizontal band every 8 px, and a grain on top of it.
    weave += 0.5 * np.sin(2 * np.pi * 24 * y / n)
    grain = rng.normal(0, 2.2, (n, n))
    # Make the grain tile as well by mirroring one quadrant.
    for axis in (0, 1):
        grain = (grain + np.roll(grain, n // 2, axis=axis)) / 2

    base = np.array(hexc("#4E525A"), dtype=np.float64)
    img = np.empty((n, n, 3), dtype=np.float64)
    for channel, tint in enumerate((1.0, 1.02, 1.07)):  # the page leans blue
        img[:, :, channel] = base[channel] * tint + weave + grain
    save(img, "ios6_linen.png")


def navbar():
    h = 44 * S
    img = grad([(0.00, "#565A5E"), (0.04, "#484C50"), (0.14, "#3B3F43"),
                (0.34, "#2A2C2E"), (0.46, "#1C1D1F"), (0.52, "#141416"),
                (0.60, "#0E0E10"), (1.00, "#08080A")], 16, h)
    rows(img, 0, "#8A8E92", 0.45)
    rows(img, 1, "#5E6266", 0.35)
    rows(img, int(h * 0.44), "#FFFFFF", 0.05)
    rows(img, h - 1, "#000000", 0.85)
    save(img, "ios6_navbar.png")


def chip(name, stops, edge):
    """A 29 pt bar chip: gradient, one-pixel border, gloss across the top third."""
    h, w = 29 * S, 24
    img = grad(stops, w, h)
    img[-1, :, :] = np.array(hexc(edge))
    rows(img, 1, "#FFFFFF", 0.30)
    rows(img, 2, "#FFFFFF", 0.14)
    rows(img, int(h * 0.45), "#FFFFFF", 0.05)
    save(img, name)


def silver_button():
    h, w = 44 * S, 24
    img = grad([(0.00, "#FFFFFF"), (0.06, "#FBFBFC"), (0.48, "#EFEFF2"),
                (0.53, "#E2E2E6"), (1.00, "#C4C4CA")], w, h)
    img[-1, :, :] = np.array(hexc("#8A8A90"))
    save(img, "ios6_silver_button.png")


def slider_track():
    h, w = 54 * S, 12
    img = grad([(0.00, "#141416"), (0.10, "#2E2E32"), (0.55, "#3C3C42"),
                (1.00, "#232327")], w, h)
    img[0, :, :] = np.array(hexc("#050506"))
    img[1, :, :] = np.array(hexc("#1A1A1D"))
    img[-1, :, :] = np.array(hexc("#4A4A50"))
    save(img, "ios6_slider_track.png")


def slider_knob():
    """The chrome knob: a rounded silver tile with a gloss and a dark rim, like iOS 6's
    lock-screen slider knob. Drawn as a rounded rect, not a circle."""
    n = 52 * S
    w = h = n
    radius = 12 * S  # corner radius
    img = np.zeros((h, w, 4), dtype=np.float64)
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float64)
    # Rounded-rect mask.
    def inside_mask(x, y):
        cx = np.clip(x, radius, w - 1 - radius)
        cy = np.clip(y, radius, h - 1 - radius)
        return np.hypot(x - cx, y - cy) <= radius
    inside = inside_mask(xx, yy)
    # Vertical silver gradient, light at the top.
    t = np.clip(yy / (h - 1), 0, 1)
    top = np.array(hexc("#FBFBFD"), dtype=np.float64)
    mid = np.array(hexc("#DEDEE4"), dtype=np.float64)
    bottom = np.array(hexc("#B4B4BC"), dtype=np.float64)
    for channel in range(3):
        img[:, :, channel] = np.where(t < 0.55,
                                      top[channel] + (mid[channel] - top[channel]) * (t / 0.55),
                                      mid[channel] + (bottom[channel] - mid[channel]) * ((t - 0.55) / 0.45))
    # Gloss: a bright wash in the upper half.
    gloss = np.clip(1 - np.abs(t - 0.28) / 0.36, 0, 1) * 0.45
    for channel in range(3):
        img[:, :, channel] = img[:, :, channel] * (1 - gloss) + 255 * gloss
    img[:, :, 3] = np.where(inside, 255, 0)
    # Rim and edge shading.
    rim = inside & ((np.abs(xx - radius) < 1) | (np.abs(xx - (w - 1 - radius)) < 1) | (np.abs(yy - radius) < 1) | (np.abs(yy - (h - 1 - radius)) < 1))
    # simpler rim: pixels near the rounded-rect boundary
    edge_dist = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    rim = inside & (edge_dist < 3.0)
    for channel in range(3):
        img[:, :, channel] = np.where(rim, img[:, :, channel] * 0.5, img[:, :, channel])
    save(img, "ios6_slider_knob.png")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    linen()
    navbar()
    chip("ios6_bar_back.png", [(0.00, "#5A5A5F"), (0.45, "#3A3A3E"), (0.55, "#2C2C2F"),
                               (1.00, "#1A1A1C")], "#08080A")
    chip("ios6_bar_next.png", [(0.00, "#93BFEF"), (0.45, "#4F8BD6"), (0.55, "#3A76C4"),
                               (1.00, "#2664B0")], "#123A6B")
    chip("ios6_bar_next_off.png", [(0.00, "#3E3E43"), (0.45, "#2C2C30"), (0.55, "#242427"),
                                   (1.00, "#191919")], "#0A0A0C")
    silver_button()
    slider_track()
    slider_knob()


if __name__ == "__main__":
    main()
