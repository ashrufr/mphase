#!/usr/bin/env python3
"""Generate the eight moon-phase PNG images used by the widget.

REAL MOON IMAGERY
-----------------
Instead of a synthetic white disc, each phase is rendered from an actual
photograph of the Moon: a real lunar-surface texture map.

  * `tools/moon_texture.jpg` — NASA LROC lunar colour map
    ("Lroc color poles 1k", NASA CGI Moon Kit, public domain),
    equirectangular 1024x512 (u=0.5,v=0.5 = sub-Earth point, 0N 0E).

For every output pixel inside the lunar disc the 3D surface normal n is
computed, the real texture is sampled at the corresponding longitude/latitude,
and sphere geometry + a directional sun decides lit vs shadowed:

    sun direction s = (sin(lambda), 0, -cos(lambda))
    lambda = 0 New, pi/2 First Quarter, pi Full, 3pi/2 Last Quarter
    lit <=> n . s > 0

Lit pixels show the REAL moon texture, lifted by a soft camera-style exposure
curve (`1 - exp(-LIT_EXPOSURE·x)`) so the lit moon looks as bright as it does
in the night sky while highlights roll off instead of clipping. Shadowed
pixels keep darkened real texture + faint earthshine; empty space is pure black
(#000000); the app converts black to transparent at runtime
(`BlackTransparency`). Output is RGBA PNG (color type 6).

SLIGHT GLOW
-----------
The lighter (lit) region gets a *slight glow*: a soft outer halo of white
pixels with partial alpha bleeding just past its edge. Pixels that carry
partial alpha are not black, so they survive black->transparent and composite
over anything behind the widget. (`a = lit + glow*GLOW_STRENGTH*(1-lit)`,
`glow = blur(lit)`.)

Runtime dependencies: Pillow + numpy (only needed to REGENERATE images; the
Android app itself ships ready-made PNGs and needs nothing extra).

Usage:
    python3 tools/generate_moon_images.py [OUT_DIR] [TEXTURE]
"""

import math
import os
import sys

import numpy as np
from PIL import Image

OUT_SIZE = 256          # final PNG size in pixels
RADIUS_FRACTION = 0.46  # disc radius as fraction of output size

# --- terminator / gradient --------------------------------------------------
TERMINATOR_WIDTH = 0.18  # smooth transition width at the day/night boundary (n.s units)

# --- brightness / exposure --------------------------------------------------
# Real lunar texture maps are mid-grey; the Moon as seen at night is much
# brighter. A soft exposure curve lifts midtones and rolls highlights off
# toward white (no hard clipping, black stays black):
#     toned = 1 - exp(-LIT_EXPOSURE * tex)
LIT_EXPOSURE = 2.5  # higher = brighter lit moon

# --- shadowed moon ---------------------------------------------------------
SHADOW = 0.16       # shadowed side keeps real dark terrain at this brightness
EARTHSHINE = 0.02   # faint earthshine floor on the dark side (real moon effect)

# --- glow tuning -----------------------------------------------------------
GLOW_STRENGTH = 0.45    # peak extra alpha of the outer halo (slight glow)
GLOW_RADIUS = 8         # halo spread in output pixels
GLOW_PASSES = 2         # blur passes (softer halo)
EPSILON = 1e-3

DEFAULT_TEXTURE = os.path.join(os.path.dirname(__file__), "moon_texture.jpg")

# (file name, lambda in radians, human name)
PHASES = [
    ("moon_new", 0.0, "New Moon"),
    ("moon_waxing_crescent", math.pi / 4.0, "Waxing Crescent"),
    ("moon_first_quarter", math.pi / 2.0, "First Quarter"),
    ("moon_waxing_gibbous", 3.0 * math.pi / 4.0, "Waxing Gibbous"),
    ("moon_full", math.pi, "Full Moon"),
    ("moon_waning_gibbous", 5.0 * math.pi / 4.0, "Waning Gibbous"),
    ("moon_last_quarter", 3.0 * math.pi / 2.0, "Last Quarter"),
    ("moon_waning_crescent", 7.0 * math.pi / 4.0, "Waning Crescent"),
]


# ---------------------------------------------------------------------------
# texture sampling
# ---------------------------------------------------------------------------

def load_texture(path):
    """Load an equirectangular texture map as float32 RGB in [0,1]."""
    img = Image.open(path).convert("RGB")
    return np.asarray(img, dtype=np.float32) / 255.0


def make_sampler(tex):
    """Return fn(u, v) -> RGB, bilinear, u wrapped, v clamped."""
    th, tw, _ = tex.shape

    def sample(u, v):
        u = u % 1.0
        v = 0.0 if v < 0.0 else (1.0 if v > 1.0 else v)
        x = u * (tw - 1)
        y = v * (th - 1)
        x0 = int(math.floor(x))
        y0 = int(math.floor(y))
        x1 = x0 + 1
        if x1 >= tw:
            x1 = tw - 1
        y1 = y0 + 1
        if y1 >= th:
            y1 = th - 1
        fx = x - x0
        fy = y - y0
        c00 = tex[y0, x0]
        c10 = tex[y0, x1]
        c01 = tex[y1, x0]
        c11 = tex[y1, x1]
        top = c00 * (1.0 - fx) + c10 * fx
        bot = c01 * (1.0 - fx) + c11 * fx
        return top * (1.0 - fy) + bot * fy

    return sample


# ---------------------------------------------------------------------------
# rendering
# ---------------------------------------------------------------------------

def _smoothstep(edge0, edge1, x):
    """Cubic smoothstep 0..1."""
    if edge1 == edge0:
        return 0.0 if x < edge0 else 1.0
    t = (x - edge0) / (edge1 - edge0)
    t = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
    return t * t * (3.0 - 2.0 * t)


def _expose(tex_px, exposure=LIT_EXPOSURE):
    """Camera-style exposure curve: brighter midtones, soft highlight rolloff.

    `1 - exp(-exposure*x)` is monotonic, maps 0 -> 0 (black stays black) and
    approaches 1 asymptotically, so bright lunar highlands brighten without
    hard clipping that would lose surface detail.
    """
    return 1.0 - np.exp(-exposure * tex_px)


def render_phase(tex, lam, size=OUT_SIZE, radius_fraction=RADIUS_FRACTION,
                 terminator_width=TERMINATOR_WIDTH, lit_exposure=LIT_EXPOSURE):
    """Return (rgb, lit, inside, shade).

    rgb    [size,size,3] real-moon color; the sampled texture is first lifted
           by the soft exposure curve `_expose(tex, lit_exposure)` so the lit
           moon is as bright as it appears at night. `shade` applies a **smooth
           terminator** gradient at the day/night boundary instead of a hard
           cut:
             w = smoothstep(-w, +w, n.s)            litness 0..1
             brightness = SHADOW + (1-SHADOW)*w      smooth lit<->dark
    lit    [size,size] 1 on the (geometrically) lit half (n.s > 0), for glow
    inside [size,size] 1 inside the lunar disc
    shade  [size,size] smooth litness `w` 0..1; `1-w` is dark-side intensity

    Only empty SPACE outside the disc is left pure black (later transparent).
    """
    sample = make_sampler(tex)
    rgb = np.zeros((size, size, 3), dtype=np.float32)
    lit = np.zeros((size, size), dtype=np.float32)
    inside = np.zeros((size, size), dtype=np.float32)
    shade = np.zeros((size, size), dtype=np.float32)
    radius = size * radius_fraction
    cx = size / 2.0
    cy = size / 2.0
    sx = math.sin(lam)
    sz = -math.cos(lam)  # sun direction z component for phase angle lambda
    w = max(1e-6, terminator_width)

    for py in range(size):
        y = (py + 0.5 - cy) / radius
        for px in range(size):
            x = (px + 0.5 - cx) / radius
            r2 = x * x + y * y
            if r2 <= 1.0:
                z = math.sqrt(1.0 - r2)
                nx = x
                ny = -y          # image y is down; 3D up = -y
                nz = z
                lon = math.atan2(nx, nz)                 # -pi..pi
                lat = math.asin(max(-1.0, min(1.0, ny)))
                u = (lon / math.pi + 1.0) / 2.0
                v = 0.5 - lat / math.pi
                tex_px = _expose(sample(u, v), lit_exposure)
                inside[py, px] = 1.0
                nxs = x * sx + z * sz                    # lighting cosine
                wgt = _smoothstep(-w, w, nxs)            # smooth litness 0..1
                shade[py, px] = wgt
                # smooth brightness gradient at the terminator; keeps real tex
                brightness = SHADOW + (1.0 - SHADOW) * wgt
                rgb[py, px] = tex_px * brightness + EARTHSHINE * (1.0 - wgt)
                if nxs > 0.0:
                    lit[py, px] = 1.0                    # geometric lit half
            # else: empty space -> pure black -> transparent at runtime
    return rgb, lit, inside, shade


def box_blur(src, radius, passes=GLOW_PASSES):
    """Separable box blur, edge-clamped, on a 2D float array."""
    if radius <= 0 or passes <= 0:
        return src.copy()
    h, w = src.shape
    cur = src.astype(np.float32).copy()
    for _ in range(passes):
        tmp = np.zeros_like(cur)
        for x in range(w):
            lo = max(0, x - radius)
            hi = min(w - 1, x + radius)
            tmp[:, x] = cur[:, lo:hi + 1].mean(axis=1)
        nxt = np.zeros_like(cur)
        for y in range(h):
            lo = max(0, y - radius)
            hi = min(h - 1, y + radius)
            nxt[y, :] = tmp[lo:hi + 1, :].mean(axis=0)
        cur = nxt
    return cur


def render_rgba(tex, lam, size=OUT_SIZE):
    """Render one phase to an RGBA uint8 array (size,size,4). NO baked glow.

    Real Moon inside the disc: lit = real texture (opaque); shadowed = darkened
    real texture + earthshine (opaque). Only empty space outside the disc is
    pure black (later transparent). **Slight glow is NOT baked**; it is applied
    at runtime (`MoonImageProcessor.applyGlow`, user-adjustable on the light
    side) using `<name>_litmask.png`. Dark part flagged in `<name>_darkmask`.
    """
    rgb, _lit, inside, _shade = render_phase(tex, lam, size)

    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[:, :, 3] = 255  # opaque by default; only empty space stays black

    for py in range(size):
        for px in range(size):
            if inside[py, px] > EPSILON:
                r, g, b = rgb[py, px]
                out[py, px, 0] = max(1, _to8(r))  # never pure black inside moon
                out[py, px, 1] = max(1, _to8(g))
                out[py, px, 2] = max(1, _to8(b))
                out[py, px, 3] = 255
            else:
                out[py, px, 0] = 0
                out[py, px, 1] = 0
                out[py, px, 2] = 0
                out[py, px, 3] = 255  # pure black space -> transparent
    return out


def render_lit_mask(tex, lam, size=OUT_SIZE):
    """RGBA uint8 mask (size,size,4): opaque WHITE on the lit half, transparent else.

    `litmask` = geometric lit half (n.s > 0) inside the disc. Used at runtime
    to add an adjustable slight glow around the light side.
    """
    _rgb, lit, inside, _shade = render_phase(tex, lam, size)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    for py in range(size):
        for px in range(size):
            if inside[py, px] > EPSILON and lit[py, px] > EPSILON:
                out[py, px, 0] = 255
                out[py, px, 1] = 255
                out[py, px, 2] = 255
                out[py, px, 3] = 255
    return out


def render_dark_mask(tex, lam, size=OUT_SIZE, terminator_width=TERMINATOR_WIDTH):
    """RGBA uint8 gradient dark-side mask (size,size,4).

    Opaque WHITE on the shadowed moon; transparent on lit moon + empty space;
    **alpha = dark-side intensity `1 - shade`** with a smooth gradient across
    the terminator (not a hard cut). `BlackTransparency` blends toward the
    user-chosen dark-side color + transparency proportionally to this alpha.
    """
    _rgb, _lit, inside, shade = render_phase(tex, lam, size, terminator_width=terminator_width)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    for py in range(size):
        for px in range(size):
            if inside[py, px] > EPSILON:
                dark = 1.0 - shade[py, px]              # shadowed intensity 0..1
                if dark > EPSILON:
                    out[py, px, 0] = 255
                    out[py, px, 1] = 255
                    out[py, px, 2] = 255
                    out[py, px, 3] = max(1, _to8(dark))
    return out


def _to8(v):
    v = 0 if v < 0.0 else (1.0 if v > 1.0 else v)
    return int(round(v * 255.0))


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/res/drawable"
    texture_path = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_TEXTURE
    os.makedirs(out_dir, exist_ok=True)

    tex = load_texture(texture_path)
    print("texture:", texture_path, tex.shape)

    for name, lam, human in PHASES:
        rgba = render_rgba(tex, lam)
        path = os.path.join(out_dir, name + ".png")
        Image.fromarray(rgba, "RGBA").save(path)
        mask = render_dark_mask(tex, lam)
        mask_path = os.path.join(out_dir, name + "_darkmask.png")
        Image.fromarray(mask, "RGBA").save(mask_path)
        litmask = render_lit_mask(tex, lam)
        litmask_path = os.path.join(out_dir, name + "_litmask.png")
        Image.fromarray(litmask, "RGBA").save(litmask_path)
        print("wrote", path, "+", os.path.basename(mask_path), "+", os.path.basename(litmask_path), "(%s)" % human)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
