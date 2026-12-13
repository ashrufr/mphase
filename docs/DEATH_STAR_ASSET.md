# Death Star image asset

`app/src/main/res/drawable/moon_death_star.png` is a derived image asset.

## Source

- Source: [Estrella de la muerte DSCF0139.JPG](https://commons.wikimedia.org/wiki/File:Estrella_de_la_muerte_DSCF0139.JPG)
- Description: Photograph of a Death Star model used during filming, from the Maite Minguez Ricart collection.
- Photographer / uploader: **Museo8bits**
- Source license: [Creative Commons Attribution-ShareAlike 3.0 Unported](https://creativecommons.org/licenses/by-sa/3.0/) (also offered by the source under the GNU Free Documentation License).

## Modifications

The source photograph was:

1. Cropped around the photographed model.
2. Scaled to a 256×256 canvas.
3. Aligned to the existing moon-phase disc geometry.
4. Given an antialiased circular alpha mask.
5. Saved as an RGBA PNG with transparent/black space outside the disc.
6. Fully desaturated to greyscale, removing the photograph's warm/red cast, so
   every derived Death Star asset is neutral grey.
7. Used as the source for eight phase-specific `death_star_*.png` assets.
   Those assets apply the same smooth terminator, `SHADOW`, and `EARTHSHINE`
   shading model as the moon images, using the existing moon dark masks.

The derived assets remain subject to the source attribution and share-alike terms. This file documents the attribution; it does not claim that the asset is original artwork or a NASA/public-domain image.

README previews are in `docs/images/death-star.png` and
`docs/images/death-star-phases.png`; the phase sheet is rendered by the app’s
Android renderer using the phase-specific assets and shared moon masks.
Regenerate the phase assets with:

```bash
python3 tools/generate_death_star_images.py
```
