#!/usr/bin/env python3
"""Generate phase-specific Death Star source images.

The source is the real Death Star asset at
``app/src/main/res/drawable/moon_death_star.png``. For every principal phase,
this script applies the same shading model used by the moon generator:

* full desaturation of the source to greyscale (the photograph's warm cast
  is removed, so no red/brown tint survives in the output);
* smooth terminator litness from the existing ``*_darkmask.png``;
* ``SHADOW + (1 - SHADOW) * litness`` brightness;
* faint earthshine on the shadowed side;
* opaque, non-black pixels inside the disc and pure-black space outside.

The output assets are source images only. The runtime still applies the
existing moon ``darkmask``/``litmask`` controls, dark-side transparency/color,
black cutoff, glow, and hemisphere rotation.

Usage:
    python3 tools/generate_death_star_images.py [OUT_DIR] [SOURCE]
"""

import os
import sys

import numpy as np
from PIL import Image

OUT_SIZE = 256
SHADOW = 0.16
EARTHSHINE = 0.02
LUMA_WEIGHTS = np.array([0.2126, 0.7152, 0.0722], dtype=np.float32)

PHASES = [
    ("new", "moon_new_darkmask"),
    ("waxing_crescent", "moon_waxing_crescent_darkmask"),
    ("first_quarter", "moon_first_quarter_darkmask"),
    ("waxing_gibbous", "moon_waxing_gibbous_darkmask"),
    ("full", "moon_full_darkmask"),
    ("waning_gibbous", "moon_waning_gibbous_darkmask"),
    ("last_quarter", "moon_last_quarter_darkmask"),
    ("waning_crescent", "moon_waning_crescent_darkmask"),
]

DEFAULT_OUT_DIR = "app/src/main/res/drawable"
DEFAULT_SOURCE = "app/src/main/res/drawable/moon_death_star.png"


def to_uint8(value):
    return np.rint(np.clip(value, 0.0, 1.0) * 255.0).astype(np.uint8)


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_OUT_DIR
    source_path = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_SOURCE
    os.makedirs(out_dir, exist_ok=True)

    source = np.asarray(Image.open(source_path).convert("RGBA"))
    if source.shape != (OUT_SIZE, OUT_SIZE, 4):
        raise SystemExit(
            "Death Star source must be a %dx%d RGBA image, got %s"
            % (OUT_SIZE, OUT_SIZE, source.shape)
        )

    inside = source[:, :, 3] > 0
    texture = source[:, :, :3].astype(np.float32) / 255.0
    # Collapse the texture to luminance so the Death Star is rendered in
    # greyscale, with the source's warm/red cast fully removed.
    luma = np.tensordot(texture, LUMA_WEIGHTS, axes=([2], [0]))
    texture = np.repeat(luma[:, :, None], 3, axis=2)

    for phase, mask_name in PHASES:
        mask_path = os.path.join(out_dir, mask_name + ".png")
        dark_mask = np.asarray(Image.open(mask_path).convert("RGBA"))
        if dark_mask.shape != source.shape:
            raise SystemExit("mask has unexpected dimensions: %s" % mask_path)

        # darkmask alpha is 1 - smooth litness, exactly as generated for the
        # moon phase assets; derive the same brightness/earthshine model here.
        litness = 1.0 - (dark_mask[:, :, 3].astype(np.float32) / 255.0)
        brightness = SHADOW + (1.0 - SHADOW) * litness
        rgb = texture * brightness[:, :, None]
        rgb += (EARTHSHINE * (1.0 - litness))[:, :, None]

        output = np.zeros((OUT_SIZE, OUT_SIZE, 4), dtype=np.uint8)
        output[:, :, 3] = 255  # opaque black space; runtime makes it transparent
        output[inside, :3] = np.maximum(1, to_uint8(rgb[inside]))

        path = os.path.join(out_dir, "death_star_%s.png" % phase)
        Image.fromarray(output, "RGBA").save(path)
        print("wrote", path)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
