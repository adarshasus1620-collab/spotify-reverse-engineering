# PrivateMusic preview artwork

Phase B.1.2 uses original local JPEGs in `app/src/main/res/drawable-nodpi/`.
Each is a 1254 × 1254 square. The design references remain outside the app.
The built-in imagegen tool generated each cover from text alone.
The originals were encoded at JPEG quality 93 without resizing.

## Generation prompts

Each prompt starts with the following text.

> Use case: stylized-concept. Original full-bleed square music cover artwork, 1024 x 1024. No lettering, borders, symbols, logos, people, watermark or mockup. Strong central focal point legible as a tiny thumbnail and in portrait crops.

Append the corresponding description.

### `preview-1` · `cover_quiet_current.jpg`

Emerald water at dawn. A low, curling wave seen inches above the water dominates the middle, cutting a luminous arc of jade against a dark hazy shore. Warm glints, atmospheric mist and a pale apricot sun reflected in silky ripples, deep petrol shadows. Dreamlike analog seascape.

### `preview-2` · `cover_paper_satellites.jpg`

Violet orbital paper sculpture. A large luminous lilac folded paper planet ringed with sweeping strips of purple and orchid paper, a few small ivory paper moons in orbit, dramatic diagonal graphic silhouette. Tangible cut edges, deep plum cast shadows, tactile handmade paper grain, studio side light.

### `preview-3` · `cover_after_the_rain.jpg`

A cinematic burgundy floral composition. One generous open crimson peony, lit on its delicate layered edges in pale coral, scattered rain droplets and wet leaves against a deep wine shadow garden. Closely cropped, rich velvety petals, late afternoon sidelight, intimate botanical film photograph.

### `preview-4` · `cover_slow_orbit.jpg`

Midnight-blue astronomical imagery. An immense deep blue crescent planet fills the center, a diagonal razor fine white-blue luminous ring edge cutting across its dark face. Tiny pearly satellite. Inky navy star field, icy electric cobalt rim glow, fine silver dust. Poetic 1970s airbrush space art.

### `preview-5` · `cover_golden_hourglass.jpg`

Amber glass with flowing sand. Extreme macro editorial photograph of the narrow waist of a tilted hourglass, blown glass extending past frame, a fine thread of falling golden grains lit by backlight, shimmering golden dunes inside, dark brown shadows, warm burnt orange refractions and dramatic specular details.

## Rendering contract

- Keep `PreviewArtwork` keyed by track ID. The palette belongs to the UI and uses hand-picked colors. The playlist file continues to store IDs.
- Use `CoverArtwork` with bounded dimensions. It center-crops and selects a JPEG sample from the longer measured side in physical pixels. A captioned cover is decorative by default. Supply a description if it conveys unique information.
- Keep the common source dimension in `COVER_EDGE` synchronized with any replacement assets. The target resolution in the prompt is a request. Verify the actual files.
- The lightweight path caps the decoded edge at 627 pixels. The standard path permits full size. A square ARGB buffer at these sizes uses about 1.5 MiB and 6 MiB respectively.
- The theme owns a byte-counted LRU cache shared across screens. Its budget is one sixteenth of the heap limit, capped at 12 MiB. Live images and decoder scratch space can consume additional memory.
- Cache misses decode serially on an I/O dispatcher. Memory pressure evicts cache entries. Images still displayed by Compose remain valid.
- `ArtworkGradientBackground` transitions between predefined palette stops. Use white foreground content on these dark gradients. Glass surfaces use a translucent fill and a fine rim. They never sample the screen.
- Leave the slider callback absent for preview-only content. The range then has disabled semantics and no seek action.

## Verification

`PreviewArtworkTest` covers the mapping, palette contrast, vector parsing, sample levels and memory budget.
`MusicComponentTest` and `ArtworkCacheTest` require Android instrumentation to check interactions, semantics, actual resource decoding and eviction.
Validate small thumbnails, rapid track changes, larger fonts and resizing on device. Compare memory and frame timing on the Galaxy A03 Core before raising the resolution or cache limits.
