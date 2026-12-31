# Tellus Distant Horizons fork: 3.5.0-TellusCN

Rebuilt from upstream 3.5.0 (`8c36bead396f6db74c2cd055ec38ab2c6af8301f`) and core/API
`2070b08a161aba452ce39daf983f8605b7e7095e`.

Based on upstream Distant Horizons 3.5.0 and core/API `2070b08a`. The fork implements
official API 7.4.0 plus the optional generation-availability extension. `ConfigEntry`
keeps the value-only `setApiValue` that 3.3.2 replaced, so older Tellus builds still
apply their runtime DH overrides.

Artifact name: `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar` (NeoForge 1.21.1
only for this TellusCN build), version `3.5.0-TellusCN`, tag
`distant-horizons-3.5.0-TellusCN`.

## Tellus extensions (ported from 3.3.4-tellus.1)

- `IDhApiWorldGenerator.getGenerationAvailability(int, int, int, byte)` returning
  `GENERATION_READY` / `GENERATION_SPLIT` / `GENERATION_WAIT`.
- Generation queue calls `getGenerationAvailability` before starting work.
  READY begins generation, SPLIT subdivides useful partially cached regions, and
  WAIT leaves unavailable regions queued without consuming workers.
- 14-bit vertical packing (`V3_TELLUS_TALL_Y`), old-cache conversion, child-upsample
  metadata, LOD quad tree checks, zoom-boost hold, generation position pruning.
- Disabled self-updater; legacy `setApiValue(Object)` kept.
- Iris atlas patches (re-validated against 3.5.0 render passes).

## Verification

- GitHub Actions `DH build` (run 52939258015, 2026-12-31): `:api`, `:core`, `:common`,
  `:fabric`, `:neoforge` tests and `remapJar` passed for Minecraft 1.21.1.
- Runtime test with Tellus 0.8.4 CN build (2026-12-31, NeoForge 21.1.269): Tellus
  logs `Detected Distant Horizons 3.5.0-TellusCN (API 7.4.0)`, registers the direct
  LOD generator, and applies all four runtime DH overrides. No Tellus or Distant
  Horizons warnings/errors during the session and no crash report.
