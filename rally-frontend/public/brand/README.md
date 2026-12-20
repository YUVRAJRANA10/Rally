# Rally Brand Assets

All 8 standalone SVG assets are extracted directly from `stitch_rally_brand_kitt/rally_standalone_svg_assets_preview.html` with transparent backgrounds preserved.

- `rally-mark-120.png`: Exact `120×120` transparent PNG export of `rally-mark-color.svg` for external integrations (such as OAuth consent screens) that require raster images instead of SVG.

## Wordmark Dimensions & Webfont Rendering

- **Supplied SVG dimensions (`128×34`):** The handoff documentation mentions `132×32`, while the exported SVG markup in the asset preview explicitly declares `width="128" height="34" viewBox="0 0 128 34"`. We preserved `128×34` on `rally-wordmark-*.svg` so the `Alegreya` glyph descenders (such as the `y` in "Rally" at `font-size="30"`, `y="26"`) remain unclipped and proportions match the preview identically.
- **UI rendering:** Because the wordmark SVGs use `<text>` elements that depend on system fonts when loaded inside an `<img>` tag, the React UI renders the standalone mark SVG (`rally-mark-*.svg`) paired with accessible HTML text styled in our loaded `Alegreya` webfont (`font-weight: 800`).

## Tokens

Design tokens matching the Craft-Slate palette and typography system live in `tokens.json` and are mirrored as CSS custom properties in `src/styles/tokens.css`.
