# Distant Horizons 3.5.0 TellusCN fork

Tellus 0.8.4 CN pairs with the `Distant Horizons 3.5.0-TellusCN` fork of
[Distant Horizons](https://gitlab.com/distant-horizons-team/distant-horizons),
rebuilt from upstream 3.5.0 (`8c36bead`) and core/API `2070b08a` for Minecraft 1.21.1
NeoForge.

- **Artifact**: `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar`
- **Tag / release**: [`distant-horizons-3.5.0-TellusCN`](https://github.com/BHT256/Tellus-BHTCN/releases/tag/distant-horizons-3.5.0-TellusCN)
- **Fork branch**: `DH-Fork-Tellus` in [BHT256/Tellus-BHTCN](https://github.com/BHT256/Tellus-BHTCN)
- **Mod id / display name**: unchanged (`distanthorizons` / Distant Horizons); version `3.5.0-TellusCN`
- **API**: 7.4.0 plus the optional Tellus `getGenerationAvailability` extension

## What the fork adds

- 14-bit vertical packing (`V3_TELLUS_TALL_Y`) for Tellus extended-height worlds and
  old-cache conversion.
- Generation-availability gating (`READY` / `SPLIT` / `WAIT`) in the world generation
  queue, via `IDhApiWorldGenerator.getGenerationAvailability`.
- Legacy `ConfigEntry.setApiValue(Object)` plus the display-name overload, so Tellus
  runtime DH overrides work with `grassSideRendering`, `limitIfServerUnhealthy`,
  `pauseIfMovingQuickly`, and `generatorPlan`.
- Disabled self-updater, Iris atlas handling re-validated against 3.5.0 render passes,
  and rendering/threading fixes for progressive Tellus LOD uploads (`LodRenderSection`,
  `LodQuadTree`, `QuadTreeTickNodeHolder`, `CameraZoom`, `PriorityTaskPicker`,
  `ThreadPoolUtil`).

## Compatibility

Tellus CN compiles against `DistantHorizonsApi 7.4.0` and checks for at least API 7.1
at runtime, accepting both the new `GRASS_TOP_BLOCK` and the older `FADE_TO_DIRT`
default for `grassSideRendering`. The previous `distant-horizons-3.3.4-tellus.1`
release and its tag remain on the fork for rollback.

## Building and verification

The fork is built by GitHub Actions (`.github/workflows/dh-build.yml`) on
`dh-350` / `DH-Fork-Tellus` pushes and `distant-horizons-*` tags; a tag push creates a
GitHub Release with the NeoForge jar. The reproducible patch set lives in
[`compat/distant-horizons`](../compat/distant-horizons/README.md) (`loader.patch`,
`core.patch`, `sources.json`).

Verified on 2026-12-31: CI build `52939258015` passed `:api/:core/:common/:fabric/:neoforge`
tests and `remapJar`; in-game test with Tellus 0.8.4 CN logged
`Detected Distant Horizons 3.5.0-TellusCN (API 7.4.0)`, registered the direct LOD
generator, applied all four runtime overrides, and produced no Tellus/DH warnings or
crash reports.
