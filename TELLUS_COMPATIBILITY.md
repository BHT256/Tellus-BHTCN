# Tellus Distant Horizons fork: 3.5.0-TellusCN

> Work in progress — rebuilt from upstream 3.5.0 (`8c36bead396f6db74c2cd055ec38ab2c6af8301f`)
> and core/API `2070b08a161aba452ce39daf983f8605b7e7095e`. This file is finalised once
> the Tellus patches are ported (W2) and verified (W4).

Based on upstream Distant Horizons 3.5.0 and core/API `2070b08a`. The fork implements
official API 7.4.0 plus the optional generation-availability extension. `ConfigEntry`
keeps the value-only `setApiValue` that 3.3.2 replaced, so older Tellus builds still
apply their runtime DH overrides.

Artifact name: `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar` (NeoForge 1.21.1
only for this TellusCN build).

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

Pending (W2/W4).
