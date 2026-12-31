# TellusCN fork of Distant Horizons 3.5.0

This directory keeps the fork changes reviewable and reproducible even though the
Distant Horizons source is not part of the Tellus repository. The two patches contain
the loader/rendering changes and the separate core/API changes, including tests. Their
code is covered by Distant Horizons' LGPL-3.0 license.

Pinned upstream sources:

- [Distant Horizons 3.5.0 loader](https://gitlab.com/distant-horizons-team/distant-horizons/-/tree/3.5.0), commit `8c36bead396f6db74c2cd055ec38ab2c6af8301f`.
- [Distant Horizons core](https://gitlab.com/distant-horizons-team/distant-horizons-core/-/commit/2070b08a161aba452ce39daf983f8605b7e7095e), commit `2070b08a161aba452ce39daf983f8605b7e7095e`.
- Release version `3.5.0-TellusCN`; official API `7.4.0` plus the optional Tellus generation-availability method.
- Fork branch `DH-Fork-Tellus` / tag `distant-horizons-3.5.0-TellusCN` on [BHT256/Tellus-BHTCN](https://github.com/BHT256/Tellus-BHTCN).
- Release artifact: `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar` (Minecraft 1.21.1 NeoForge).

Use a fresh upstream checkout at the pinned revisions, then apply
`patches/loader.patch` at the loader repository root and `patches/core.patch` inside
`coreSubProjects`. Use absolute patch paths when invoking `git apply` from those
directories. The existing fork already has these changes; do not apply them twice.

- `loader.patch` (5 files): `gradle.properties` (`3.5.0-TellusCN`, API `7.4.0`),
  `buildSrc/src/main/groovy/dh-loader.gradle` (TellusCN archive naming),
  `GlDhMetaRenderer` / `GlBlockTextureAtlas` (Iris atlas handling), and
  `TELLUS_COMPATIBILITY.md`.
- `core.patch` (24 files): 19 modified API/core files plus `WorldGenerationTaskSelector`
  and 4 tests. Covers the `getGenerationAvailability` extension and queue gating,
  14-bit extended-height packing (`V3_TELLUS_TALL_Y`), old-cache conversion,
  child-upsample metadata, LOD quad tree / zoom / threading fixes, legacy
  `setApiValue(Object)`, and disabled self-updater.
- `patches/multi-release.patch` is retained from the 3.3.4 fork for Forge 1.20.1
  packaging only; it is not needed by the 1.21.1 NeoForge target.

## Building

The CN fork is built on GitHub Actions by `.github/workflows/dh-build.yml` in the fork
repository (`dh-350` / `DH-Fork-Tellus` branches and `distant-horizons-*` tags):

```sh
./gradlew build -PmcVer=1.21.1 \
  -PinfoGitCommit="$GITHUB_SHA" -PinfoGitBranch="$GITHUB_REF_NAME" \
  -PinfoBuildSource="GitHub Actions ($GITHUB_RUN_ID)"
```

The build produces three jars under `out/` (NeoForge, Fabric, and the forgix merged
jar); only `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar` is attached to the
GitHub Release.

`build.py` and `verify_jars.py` in this directory are the historical 3.3.x multi-target
validation tooling; they are not used by the 3.5.0 TellusCN release.
