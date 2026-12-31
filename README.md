# Tellus

Tellus is a multiloader mod for Fabric, Forge, and NeoForge that recreates real-world terrain in Minecraft by generating Earth-scale landscapes from geographic data. It focuses on realistic elevation, biome placement, and climate-driven time and weather, aiming to make the world feel like a playable map of our planet.

![Tellus header image](images/Header%20image.png)

Inspired by Gegy's Terrarium: https://modrinth.com/mod/terrarium

Survival note: Some survival features are still missing (including certain structures and biomes). While a survival world is possible, upcoming updates may break those worlds; for now Tellus is better suited for testing and exploration than long-term survival.

Internet & data note: Tellus requires an active internet connection and will not work offline. It downloads terrain, land cover, climate, and weather data on demand; expect ongoing data usage that varies with how much of the world you explore.

Server support note: Tellus must be installed on the server, but is not required on clients. Official server support is not available yet; for now you should create the world in singleplayer first, then move that world to the server (with Tellus installed) so new chunks generate with Tellus.

*Note: generative AI was used during the creation of this mod.*

## CN edition (BHT fork)

This repository is a China-optimized fork of [Tellus](https://github.com/Yucareux/Tellus), maintained by BHT and based on upstream `v0.8.4`. The mod id (`tellus`) and the mod name are kept unchanged so existing worlds and data packs keep working. Only the Minecraft 1.21.1 NeoForge target is built here. This build also ships a Simplified Chinese (`zh_cn`) localization covering every key in `en_us.json`, and documents the attribution and usage rules of the upstream data services in [Attribution and usage limits](#attribution-and-usage-limits). The GitHub release publishes the jar as `TellusCN-Neoforge-1.21.1-0.8.4.jar` under the tag `tellus-0.8.4-TellusCN`.

By default every data endpoint uses the original upstream Tellus data source. No private mirror or accelerator is built into the jar, so a public build never sends traffic to a private server. An optional personal mirror can be enabled in the config file (or with JVM arguments); it stays off unless explicitly enabled.

Endpoints are resolved in this order of precedence:

1. **JVM arguments**: pass `-Dtellus.<name>=<value>` in the launcher, for example `-Dtellus.elevation.endpoint=https://mirror.example/mh`.
2. **Config file**: edit `config/tellus-cn.properties` in the game directory. The file is created on first launch with every entry commented out and the upstream default shown next to it. Changes apply after a restart.
3. **Enabled mirror**: only when `tellus.mirror.enabled=true` and `tellus.mirror.baseUrl=<url>` are both set.
4. **Upstream default**: the original server.

Mirror controls (system property or config file):

| Key | Default | Effect |
| --- | --- | --- |
| `tellus.mirror.enabled` | `false` | `true` routes every endpoint without an explicit override through `tellus.mirror.baseUrl`; anything else keeps the upstream endpoints |
| `tellus.mirror.baseUrl` | empty | Base URL of your own mirror/worker exposing the routes below; without it the mirror stays off |
| `tellus.mirror.cooldownSec` | `120` | Seconds a failed mirror stays on its upstream fallback; `0` disables the cooldown |

To use your own mirror, add these two lines to `config/tellus-cn.properties` and restart:

```properties
tellus.mirror.enabled=true
tellus.mirror.baseUrl=https://your-mirror.example
```

Values are trimmed, trailing slashes are stripped and blank or non-HTTP(S) values are ignored, so a bad entry falls back instead of breaking the data source. The resolved values are cached for the whole session and all of them are printed once in the startup log (`TellusCN endpoints ...`), including which source each one came from and the fallback address when there is one.

| Config key / system property | Upstream default | Mirror route | Data source |
| --- | --- | --- | --- |
| `tellus.elevation.endpoint` | `https://tiles.mapterhorn.com` | `/mh` | Mapterhorn elevation tiles |
| `tellus.openwaters.endpoint` | `https://tiles.openwaters.io/seascape` | `/ow` | OpenWaters bathymetry tiles |
| `tellus.tiles.endpoint` | `https://tile.openstreetmap.org` | `/osm` | Map screen background tiles |
| `tellus.overture.endpoint` | `https://overturemaps-extras-us-west-2.s3.us-west-2.amazonaws.com` | `/ov` | Overture PMTiles bucket |
| `tellus.geocoding.endpoint` | `https://nominatim.openstreetmap.org` | `/geo` | Place search and reverse geocoding |
| `tellus.weather.endpoint` | `https://api.open-meteo.com` | `/meteo` | Weather forecasts |
| `tellus.worldcover.baseUrl` | `https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map` | `/wc/v200/2021/map` | ESA WorldCover COG tiles |
| `tellus.canopyHeight.serviceUrl` | `https://tiledimageservices.arcgis.com/P3ePLMYs2RVChkJx/arcgis/rest/services/10m_Tree_Canopy_Height/ImageServer` | `/arcgis` | Tree canopy height tiles |
| `tellus.oisst.baseUrl` | `https://psl.noaa.gov/thredds/dodsC/Datasets/noaa.oisst.v2.highres` | `/oisst/Datasets/noaa.oisst.v2.highres` | OISST ocean climate (OPeNDAP) |
| `tellus.landmask.baseUrl` | `https://github.com/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0/` | `/gh/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0/` | Land mask PMTiles release |
| `tellus.mapterhorn.coverage.endpoint` | `https://single-archive-tiles.mapterhorn.com/coverage` | `/mhc` | Mapterhorn source coverage tiles |
| `tellus.osm.overpass.endpoints` | `https://overpass-api.de/api/interpreter,https://overpass.kumi.systems/api/interpreter,https://overpass.openstreetmap.ru/api/interpreter` | `/overpass/api/interpreter` | OSM Overpass road queries (comma separated; `tellus.osm.overpass.endpoint` is still accepted as a single-endpoint fallback) |

**Automatic fallback.** Only when the mirror is enabled (or an explicit per-endpoint value equals the enabled mirror address for that endpoint) and a request fails - network error, timeout, non-2xx reply or malformed body - is it retried once against the upstream address. The endpoint then stays on the upstream for the cooldown (`tellus.mirror.cooldownSec`, default 120 seconds) so a broken mirror does not add its timeout to every subsequent tile or block; after the cooldown the next request probes the mirror again and switches back as soon as it answers. "Not found" replies that are part of normal operation (HTTP 404/204 for missing tiles or blocks) are not treated as mirror failures. Explicit overrides to any other address are used as given and do not fail over. With the mirror disabled (the default) there is no failover logic at all and every request goes straight to the upstream. Overpass uses its own list rotation (the mirror first, then the public servers when the mirror is enabled); OISST keeps its fail-fast cooldown below instead of an upstream retry, because its upstream OPeNDAP server is currently unreachable.

Optional overrides also accept the config file: `tellus.overture.release` (pin the Overture release id) and `tellus.overture.{roads,buildings,infrastructure,water,sand,landCover}.pmtiles` (full URL for one theme file).

OISST ocean climate fails fast when its OPeNDAP source is unreachable: HTTP 404 disables it for the rest of the session, while timeouts, connection errors, 5xx and malformed responses open a 300 second cooldown (`-Dtellus.oisst.failureCooldownSec=...`) instead of making every 15-degree ocean block wait on the same failure. Affected cells fall back to latitude-based climate defaults, and existing disk-cached blocks are still used.

**Data source terms.** Disabling the mirror uses the original upstream services directly, which are governed by their own licenses, attribution requirements and usage policies. Do not use a mirror or proxy to bypass those limits. See [Attribution and usage limits](#attribution-and-usage-limits) for the service-by-service summary.

The optional mirror used during testing is a Cloudflare Worker (`tellus-mirror`, not part of the published jar). The paths above are relative to `tellus.mirror.baseUrl`; each route strips its prefix and forwards the rest of the path to the upstream, so a full endpoint value is the mirror base plus the route and upstream path:

| Worker route | Example value | Config key |
| --- | --- | --- |
| `/wc` | `https://your-mirror.example/wc/v200/2021/map` | `tellus.worldcover.baseUrl` |
| `/arcgis` | `https://your-mirror.example/arcgis` | `tellus.canopyHeight.serviceUrl` |
| `/gh` | `https://your-mirror.example/gh/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0/` | `tellus.landmask.baseUrl` |
| `/oisst` | `https://your-mirror.example/oisst/Datasets/noaa.oisst.v2.highres` | `tellus.oisst.baseUrl` |
| `/mh` | `https://your-mirror.example/mh` | `tellus.elevation.endpoint` |
| `/ow` | `https://your-mirror.example/ow` | `tellus.openwaters.endpoint` |
| `/osm` | `https://your-mirror.example/osm` | `tellus.tiles.endpoint` |
| `/ov` | `https://your-mirror.example/ov` | `tellus.overture.endpoint` |
| `/mhc` | `https://your-mirror.example/mhc` | `tellus.mapterhorn.coverage.endpoint` |
| `/geo` | `https://your-mirror.example/geo` | `tellus.geocoding.endpoint` |
| `/meteo` | `https://your-mirror.example/meteo` | `tellus.weather.endpoint` |
| `/overpass` | `https://your-mirror.example/overpass/api/interpreter` | `tellus.osm.overpass.endpoints` |

Worker routes have per-route upstream timeouts (kept below the mod's read timeouts, e.g. 3 s for `/oisst`, 5 s for `/osm`/`/geo`/`/meteo`, 7 s for tiles, 9 s for `/overpass`) and retry transient failures once where the client does not retry itself. `/overpass` forwards POST queries without caching and fails over from `overpass-api.de` to `overpass.kumi.systems`; `/geo` normalizes cache keys (sorted parameters, lowercase compacted `q`, 5-decimal `lat`/`lon`) so equivalent searches share a cache entry.

Changes relative to upstream `v0.8.4`: all data endpoints are resolved through a single config/system-property/opt-in-mirror layer with upstream as the default and automatic fallback plus cooldown for an enabled mirror, a complete `zh_cn` localization is bundled, the attribution and usage-limit documentation is expanded, the mod metadata lists BHT as author and marks this build as the CN edition, and the GitHub Actions workflow builds and uploads only the 1.21.1 NeoForge jar. The code is licensed under LGPL-3.0-only as upstream; the full modified source is in this repository.

## Supported Minecraft versions

| Minecraft Java Edition | Loaders | Java runtime |
| --- | --- | --- |
| 1.20.1 | Fabric, Forge | 17 |
| 1.21.1 | Fabric, NeoForge | 21 |
| 1.21.11 | Fabric, NeoForge | 21 |
| 26.2 | Fabric, NeoForge | 25 |
| 26.3 | Fabric, NeoForge beta | 25 |

For 26.3, use Fabric Loader 0.19.5 or later with Fabric API 0.160.5+26.3 or later, or NeoForge 26.3.0.3-beta or later for Minecraft 26.3. Distant Horizons 3.3.1 is supported, including the Tellus fork for extended-height worlds and managed terrain downloads.

On 26.3, the Dappled Forest mixes through the forest of cool continental climates (Köppen Dfb, Dwb, and Dsb) in clumps of a few trees, about 60% of it, so autumn and green crowns blend like a real mixed forest. This covers New England, the Great Lakes, the Canadian aspen parkland, and the forest-steppe from Poland to Siberia. Forests that Tellus maps as taiga or conifer forest keep their taiga. Custom Trees grows red, orange, and yellow poplars there, Random Biomes can select the biome, and Abandoned Camps can place its Dappled Forest camp. Newly generated chunks use this mix, so biome edges may be visible at old chunk borders in existing 26.3 worlds.

Build all targets with `./gradlew build`, or only the new targets with `./gradlew -PtellusTargets=mc263,mc263-neoforge build`. See [26.3 compatibility notes](docs/minecraft-26.3.md) for the shared-source layout, validation, and possible follow-up features.

## Features

- Earth-scale terrain generated from geographic elevation data
- Highly customizable terrain generation (scale, height limits, and more)
- Built-in terrain preview screen for visualizing settings before world creation
- Biomes placed to match real-world climate regions
- OSM roads, buildings, and map features generated with Arnis-derived logic
- Real-time inspired weather and time systems (optional)
- Distant Horizons integration for long-distance terrain rendering
- In-game map teleport UI for choosing real-world locations

Houses use coordinated facades, framed windows, entrance canopies, and pitched roofs with enclosed attic space. High rises have a wider podium, aligned window bays, and upper setbacks that preserve usable floors. At 1:1 world scale, interiors use footprint-aware rooms, clear door approaches, furnished living and work areas, and continuous stairs with landings, guardrails, and floor openings. Very small multi-storey footprints use a ladder when a complete staircase cannot fit. These changes apply to newly generated chunks; existing buildings are not rebuilt automatically.

Entrances are selected on the rasterized footprint and must connect to the main interior. Doorways favor accessible street-facing walls, keep clear of neighboring buildings and enclosed courtyards, and reserve a passage through recessed or angled facades. Trim, furniture and stairs stay out of that passage. Small landings and steps connect the threshold to uneven outside ground. At 1:1 scale, all chunks of a building use the same foundation samples to keep floor heights aligned.

Street lighting uses steel poles, flat cantilever arms, and white light fixtures. Pedestrian streets get compact post lights; local streets use a regular row along one verge; collectors use alternating sides; wide boulevards use opposite pairs. Motorways and rural paths only receive mapped lights. Pole positions follow the complete road geometry, stay outside travel lanes and junction approaches, and remain consistent across chunk boundaries. Mapped lights take priority over generated ones. Whole fixtures are checked for ground support, water, buildings, and walking clearance before placement. Individual lamps are omitted above 1:8 scale; Distant Horizons uses the same layout at its finest detail levels. Existing generated chunks retain their previous lights.

## Third-Party Code

Tellus includes code derived from Arnis.

Copyright (c) 2022-2026 Louis Erbkamm (louis-e)

Licensed under the Apache License, Version 2.0.

Source: https://github.com/louis-e/arnis

## Distant Horizons Integration

Tellus integrates with Distant Horizons (DH) 3.3 or later. The CN fork is built against API 7.4.0 and pairs with the `3.5.0-TellusCN` Distant Horizons fork (`distant-horizons-3.5.0-TellusCN`, artifact `DistantHorizons-Neoforge-3.5.0-TellusCN-1.21.1.jar`); it still accepts older `3.3.1-tellus.1` / `3.3.4-tellus.1` builds for the runtime overrides. When DH is installed, Tellus registers a world-generation override for Tellus worlds, so distant terrain is built using Tellus data and settings instead of generic vanilla sampling.

- **Fast mode**: Tellus provides a custom LOD generator that samples its elevation, land-cover, climate, and water data directly to build distant terrain quickly and consistently with your world settings.
- **Detailed mode**: Tellus delegates to DH's chunk-based generator for far terrain, which is more accurate but significantly heavier on performance.

Because Tellus worlds are Earth-scale, DH is strongly recommended and is almost essential for comfortable exploration and long-distance views.

The `3.5.0-TellusCN` fork preserves extended-height LODs and Iris compatibility, adds download-aware generation scheduling, and is rebuilt on DH 3.5.0's rendering and storage changes for Minecraft 1.21.1 NeoForge. The earlier `3.3.1-tellus.1` fork notes remain in [the 3.3.1 integration notes](docs/distant-horizons-3.3.1.md); see [the 3.5.0 notes](docs/distant-horizons-3.5.0.md) for the current fork.

## Commands

- `/tellus map`: Opens the GeoTP map UI (requires gamemaster permissions).
- `/tellus weather`: Shows local Tellus weather and time information at your current position.
- `/tellus config weather enable_realtime_time <true|false>`: Overrides the real-time time setting on the server (requires gamemaster permissions).
- `/tellus config weather enable_realtime_weather <true|false>`: Overrides the real-time weather setting on the server (requires gamemaster permissions).
- `/tellus config teleport_progress <true|false>`: Overrides the Teleport Progress setting on the server until it restarts (requires gamemaster permissions).

More commands will be added over time.

<details>
  <summary>Settings</summary>

These options are available in the "Customize World Generation" screen when creating a Tellus world.

![Tellus config screen](images/Config%20screen.png)

### World Settings
- **World Scale**: Controls the real-world meters represented by one block at the equator. Mercator's latitude distortion is accounted for automatically. Lower values create more detailed, larger worlds; higher values compress distances and features. Current limits are 1:1m to 1:1km per block.
- **Automatic Height Scaling**: Enabled by default. Applies the local Mercator latitude correction so terrain keeps the same true scale vertically and horizontally; disable it to use the configured height multiplier uniformly.
- **Increase Height**: Enables the experimental range Y=-640..10447. With Automatic Height Scaling enabled, sea level stays at Y=0, Mercator height correction is exact through about 51.3° latitude at 1:1 scale, and deep oceans compress toward 384 blocks. With it disabled, Everest reaches Y=10240, sea level moves to Y=1392, and oceans can compress toward 1520 blocks while retaining up to 512 blocks of underground terrain. Earlier Increase Height worlds use an incompatible coordinate profile. Unavailable while Sable (Create Aeronautics) is installed, because Sable stores its sub-levels outside the coordinate range this option supports; existing Increase Height worlds will not load until Sable is removed.
- **Terrestrial Height Scale**: Additional multiplier for elevation above sea level, applied after the automatic Mercator latitude correction. Higher values produce taller mountains and landforms.
- **Oceanic Height Scale**: Additional multiplier for elevation below sea level, applied after the automatic Mercator latitude correction. Higher values deepen oceans and trenches.
- **Height Offset**: Shifts all terrain up or down by a fixed number of blocks. Use this to raise or lower the entire world.
- **Max Altitude**: Upper world limit in blocks. Set to Automatic to let Tellus compute a safe cap based on your scale settings.
- **Min Altitude**: Lower world limit in blocks. Set to Automatic to let Tellus compute a safe floor based on your scale settings.
- **Teleport Progress**: On by default, also in worlds created before the setting existed. When you teleport with the GeoTP map, a chat message says the destination is being prepared and a progress bar shows at the top of the screen until you arrive. The bar is an estimate, because Tellus cannot tell in advance how much terrain data a destination needs.
- **Water**: Uses Overture Maps `subtype=ocean` surface polygons as the sole ocean and coastline authority. Physical sea and ocean labels do not generate water. Rivers and lakes retain their own Overture feature kinds, and ocean floors use OpenWaters bathymetry with a corrective coastal safety ramp.

### Ecological Settings (work in progress)
These options are currently locked and not adjustable yet. They describe what will be configurable in a future update.
- **Tree Density**: Will control how many trees spawn in eligible biomes.
- **Aquatic Vegetation**: Will enable kelp and seagrass in water.

### Geological Settings
The cave and underground generation system is still work in progress, so expect changes here.
- **Cave Generation**: Projects modern Overworld cave density throughout the configured terrain shell, with supplemental tunnels and ravines.
- **Ore Distribution**: Generates mineable ores and raw ore blocks independently from decorative host-rock patches.
- **Geological Stone Patches**: Optionally generates buried granite, diorite, andesite, and tuff patches. This is disabled by default.
- **Lava Pools**: Enables underground lava pools.
- **Underground Depth**: Controls how far the terrain shell, caves, ores, cave biomes, and underground structures extend below the local surface.

Tellus reads the live `minecraft:overworld` noise settings, so compatible data packs and mods that replace the Overworld density router can influence its modern cave field. Mods that add biome-registered custom carvers are not currently supported by the Tellus surface-relative carver runner.

Worlds created with earlier 0.8.1 builds keep their already-generated chunks unchanged. Newly generated chunks use the corrected full-depth underground rules, so underground seams may be visible at old chunk borders.

### Structure Settings
This section lets you toggle vanilla structures and world features on or off, such as villages, temples, monuments, ruins, and underground features like Deep Dark and amethyst geodes. Some structures (notably Deep Dark and certain ocean structures) may not generate properly yet and are still work in progress. Explorer maps from chests and cartographers are left out, because finding their targets would load real-world terrain for tens of kilometres on the server thread and freeze the game; shipwreck and ocean ruin treasure maps are unchanged.

- **Add Abandoned Camps** (26.3 only, off by default): Generates the 26.3 abandoned camps in their vanilla biomes. Tellus terrain is not reshaped around structures, so a camp is only kept where every piece sits on dry ground within one block of its floor, away from mapped roads, buildings, and landmarks. Tellus trees are kept off the camp so its chests, barrels, and beds stay intact.

### Real-Time Settings
- **Real-Time Time**: Syncs the in-game day/night cycle to real-world time based on your in-game location, so sunrise and sunset match that location's local clock.
- **Real-Time Weather**: Pulls live weather conditions for your location and mirrors them in-game (rain, thunder, or snow) instead of Minecraft's default weather rolls.
- **Historical Snow Coverage** (work in progress): Tracks recent temperature and snowfall data to decide if snow should appear and persist on the ground, creating more realistic seasonal snow coverage.
- **Lake Freezing**: On by default, also in worlds created before the setting existed. Mapped lakes, ponds and reservoirs freeze from the shore inward when the real-world air temperature is at or below 0 °C and the last three days averaged at or below 0 °C. Their ice melts back to water when it is above 0 °C and the last three days averaged above 0 °C; in between, a lake keeps its ice or open water. Rivers, streams, canals and the sea never freeze. It uses the Open-Meteo temperature that Tellus reads even when Real-Time Weather is off. Turn it off and no water freezes in Tellus worlds; ice that has already formed stays until light melts it, as in vanilla.

### Compatibility Settings
- **Distant Horizons Render Mode**: Fast uses Tellus's LOD generator to build simplified distant terrain quickly with lower cost. Detailed asks Distant Horizons to use full chunk generation for far terrain, which is more accurate but significantly slower and heavier. For most setups, keeping Fast LOD generation is recommended.
- **Coming Soon**: Additional compatibility options are work in progress and currently unavailable.

### Cache
- **OSM data**: Cached map, road, and water tiles used by Tellus map and OSM features. Deleting will force re-downloads as needed.
- **ESA WorldCover land cover**: Official 10 m categorical COG pixels and internal overview levels, fetched and cached by compressed byte range for biome and vegetation lookups.
- **ETH canopy height**: On-demand 10 m canopy-height tiles used to keep procedural tree dimensions at a real-world 1:1 vertical scale.
- **Koppen climate**: Cached climate raster used for biome climate classification.
- **Mapterhorn terrain**: Cached elevation and source-coverage tiles used for terrain height sampling.
- **OpenWaters bathymetry**: Cached bathymetry tiles used for ocean and underwater terrain.
- **NOAA OISST v2.1**: Cached sea-surface temperature and sea-ice blocks used for ocean climate.
- **Preloaded terrain**: Terrain areas prepared with Preload Terrain. Deleting removes them; preload the area again to restore fast generation.
- **Total**: Combined size of all Tellus caches (read-only).
- **Delete cache / Delete all cache**: Removes cached data to free disk space; data will be re-downloaded or rebuilt as needed.
</details>

<details>
  <summary>Data Sources</summary>

### ESA WorldCover land cover
- ESA WorldCover 2021 v200 is sampled at its native approximately 10 m resolution for close terrain. Its built-in 20–640 m COG overviews are selected for larger world scales and LOD requests.
- Tellus requests only the compressed TIFF blocks needed for the explored area and stores them in a bounded local cache; it does not download complete 3° source files.
- The decoded memory cache defaults to 64 MiB and the compressed disk cache to 512 MiB. Override them with `tellus.worldcover.memoryCacheMb` and `tellus.worldcover.diskCacheMb`; mirrors can use `tellus.worldcover.baseUrl`.
- © ESA WorldCover project 2021 / Contains modified Copernicus Sentinel data (2021) processed by ESA WorldCover consortium.
- ESA WorldCover license: CC BY 4.0.
- Overture Maps base-theme land cover remains an availability and out-of-coverage fallback. © Overture Maps Foundation; base-theme license: ODbL.
- https://esa-worldcover.org/en/data-access
- https://docs.overturemaps.org/attribution/
- In-game processing: the primary COG is fetched with HTTP byte ranges and sampled directly; Overture fallback vectors use PMTiles byte ranges and a compact raster cache.

### ETH Global Canopy Height 2020
- All supported Minecraft and loader targets use the 10 m global canopy-top-height product by Lang et al. for procedural tree dimensions when Custom Trees is enabled.
- Only official ArcGIS Living Atlas LERC tiles intersecting explored terrain are requested. Native level 13 remains in use through common full-detail scales such as 1:30; coarser overview levels are selected for larger preview/LOD requests.
- Tree height remains one block per metre regardless of the horizontal world scale. ESA tree cover gates placement, while the ESA + Köppen + RESOLVE biome result selects the growth form and Minecraft log/leaf palette.
- Newly generated custom trees and bushes use vanilla leaf decay: leaves stay while supported by nearby logs, including branches, and decay after that support is removed. Foliage without a valid support path is omitted during generation.
- Existing chunks keep any persistent leaves generated by older builds. These are not automatically converted because they cannot be reliably distinguished from player-placed leaves; changing the Custom Trees setting does not repair existing foliage.
- RESOLVE biome, realm, ecoregion ID, and ecoregion name select regional growth forms without changing the global dataset. In addition to the calibrated coast-redwood mix, tropical pine-oak forests use open high pine crowns with broadleaf companions; Mediterranean regions use sclerophyll woodland forms; Australasian woodland uses sparse eucalypt crowns and multi-stemmed mallee where named by RESOLVE; and the Icelandic/Scandinavian birch ecoregions use low, wind-shaped birch instead of spruce.
- Distant Horizons reuses the full-detail nine-block tree anchors, regional profile, ETH-derived height, crown dimensions, and material palette. This keeps distant canopies stable when their full chunks load while retaining a cheaper column representation for LOD generation.
- Raw tile storage is bounded to 256 MiB by default and decoded memory storage to 64 tiles. Override them with `tellus.canopyHeight.diskCacheMiB` and `tellus.canopyHeight.memoryTiles`.
- The official service is the default; a compatible mirror can later be selected with `tellus.canopyHeight.serviceUrl` without changing tree-generation code.
- Dataset: Lang, N., Schindler, K., and Wegner, J. D. (2022), ETH_GlobalCanopyHeight_10m_2020_version1, ETH Zurich. License: CC BY 4.0.
- https://doi.org/10.3929/ethz-b-000609802
- https://www.arcgis.com/home/item.html?id=2a3dfb00c2c6425f85bd70da420d58eb

### Overture Maps water
- Overture Maps base-theme water features provide inland-water geometry and definitive `subtype=ocean` coastline polygons. Physical labels (`subtype=physical`, including named seas, oceans, and bays) are excluded because their polygons can cover islands; waterfall point markers remain available for terrain protection.
- Ocean classification does not use Mapterhorn elevation, land-mask state, or an elevation-at-or-below-zero heuristic.
- Complete empty vector tiles are valid dry coverage. Pending or failed coverage is kept non-cacheable so temporary source failures cannot become permanent dry seams.
- https://docs.overturemaps.org/attribution/

### Koppen-Geiger climate classification
- Source: Beck, H.E., Zimmermann, N.E., McVicar, T.R., et al. (2018).
- Present and future Koppen-Geiger climate classification maps at 1-km resolution (Scientific Data).
- License: CC BY 4.0
- https://creativecommons.org/licenses/by/4.0/
- Publication DOI:
- https://doi.org/10.1038/sdata.2018.214
- In-game processing: reprojected and resampled to match the world grid, cached for fast lookup.

### Mapterhorn terrain DEM
- Source: Mapterhorn global terrain tiles.
- Website: https://mapterhorn.com/
- In-game processing: sampled as Terrarium elevation tiles, with zoom selected from player scale and cached locally for reuse.

### OpenWaters Seascape bathymetry
- Source: OpenWaters Seascape bathymetry raster DEM tiles.
- Project: https://github.com/openwatersio/seascape
- Tiles: https://tiles.openwaters.io/seascape/
- License: CC BY 4.0 for the published tile compilation.
- In-game processing: Overture `subtype=ocean` surface polygons define ocean membership independently of either elevation source. OpenWaters Terrarium pixels are bilinearly sampled at a zoom selected for the requested world/LOD resolution. Negative elevations are scaled by the oceanic height scale; zero or positive samples remain ocean and are clamped to a one-block minimum depth. Deterministic fallback bathymetry is used only when OpenWaters is unavailable.
- Coastal safety: naturally shallow OpenWaters profiles are preserved. Abrupt, invalid, or missing profiles receive a smooth one-block-to-raw-depth ramp over 512 blocks by default. Configure it with `tellus.water.oceanFloorTransitionBlocks` (`0..2048`); DH inherits this unless `tellus.dhWaterOceanFloorTransitionBlocks` is supplied. The 512-block Overture coastline macro-tile cache defaults to 32 entries and can be set with `tellus.oceanCoastCacheTiles` (`4..256`).
- DH renders the raw profiled ocean floor by default so deep-water variation remains continuous. Legacy logarithmic depth compression is opt-in through `tellus.dhWaterOceanDepthCompressionEnabled=true` and no longer uses a fixed maximum-depth plateau.
- When raw bathymetry is deeper than the dimension permits, Tellus now fits it monotonically into the available vertical range instead of clamping every sample to the same bottom Y. Ocean floors reserve eight solid support blocks above the world minimum, configurable with `tellus.water.oceanFloorSupportBlocks` (`2..32`).
- Compatibility: the serialized `ocean_shoreline_blend` setting is retained but is a no-op for oceans. River/lake shoreline blending is unchanged.

### Open-Meteo (weather)
- Weather data provided by Open-Meteo.com.
- https://open-meteo.com/
- License: CC BY 4.0
- https://creativecommons.org/licenses/by/4.0/
- Credit: "Weather data by Open-Meteo.com".
- https://doi.org/10.5281/ZENODO.7970649
</details>

## Attribution and usage limits

Tellus requests third-party geodata on demand and keeps bounded local caches. Each upstream service below has its own license, attribution requirements and usage policy. If you run a mirror, proxy or public server with Tellus, you are responsible for keeping those requirements and limits, including for any endpoint configured through `tellus.mirror.baseUrl`. The CN fork does not operate a public mirror and keeps mirror routing disabled by default.

| Service | Used for | Attribution / license | Usage policy and behavior |
| --- | --- | --- | --- |
| OpenStreetMap tile servers (`tile.openstreetmap.org`) | Map screen background tiles | © OpenStreetMap contributors; ODbL 1.0 (https://www.openstreetmap.org/copyright) | [OSMF Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/): no bulk downloading or heavy prefetching. Tellus requests only the tiles needed for the visible map viewport, keeps an in-memory 1024-tile cache plus a local disk cache, and sends an identifying User-Agent. Public or high-traffic deployments should use their own tile provider or mirror instead of relying on `tile.openstreetmap.org`. |
| Nominatim (`nominatim.openstreetmap.org`) | Place search and reverse geocoding | © OpenStreetMap contributors; ODbL; data from Nominatim | [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/): at most 1 request per second and an identifying User-Agent. Tellus shares a 1-second request gate between map search and server weather lookups, sends `Tellus/2.0.0 (Minecraft Mod)`, limits response size and retries a timeout once. No heavy geocoding, autocomplete or bulk lookups. |
| Overpass API (`overpass-api.de`, `overpass.kumi.systems`, `overpass.openstreetmap.ru`) | OSM road and map-feature vectors | © OpenStreetMap contributors; ODbL | Public Overpass instances have their own fair-use limits ([Overpass API](https://wiki.openstreetmap.org/wiki/Overpass_API)). Tellus queries only the tile being generated, spaces requests (default 350 ms), retries with backoff and honors `Retry-After`, and rotates configured endpoints on failure. Do not point bulk workloads at the public instances. |
| Overture Maps | Water, land-cover fallback, buildings, roads, PMTiles | © Overture Maps Foundation and OpenStreetMap contributors; ODbL base theme; attribution list at https://docs.overturemaps.org/attribution/ | Download only the tiles needed; mirrors must preserve Overture attribution. |
| ESA WorldCover 2021 v200 | 10 m land cover | © ESA WorldCover project 2021 / Contains modified Copernicus Sentinel data (2021) processed by ESA WorldCover consortium; CC BY 4.0 | Fetches only the compressed COG blocks needed by the explored area with bounded memory and disk caches. |
| ETH Global Canopy Height 2020 | 10 m canopy height | Lang et al. (2022), ETH Zurich; CC BY 4.0 | Fetches LERC tiles from the official ArcGIS Living Atlas service on demand; bounded caches. |
| Köppen–Geiger classification | Climate and biome classes | Beck et al. (2018), Scientific Data; CC BY 4.0 | Reprojected and resampled to the world grid, cached locally. |
| Mapterhorn terrain | Elevation DEM | Follow the attribution metadata published by Mapterhorn (https://download.mapterhorn.com/attribution.json) and shown in the in-game Data Sources screen | Tiles fetched on demand and cached locally. |
| OpenWaters Seascape | Bathymetry | CC BY 4.0 for the published tile compilation; https://github.com/openwatersio/seascape | Tiles fetched on demand and cached; deterministic fallback only when unavailable. |
| Open-Meteo | Weather and temperature | Weather data by Open-Meteo.com; CC BY 4.0; https://open-meteo.com/ | Subject to Open-Meteo's terms and rate limits (https://open-meteo.com/en/terms). Tellus caches responses and fails fast on repeated errors; use a self-hosted or commercial Open-Meteo endpoint for heavy use. |
| NOAA PSL OISST v2.1 | Ocean climate | NOAA Physical Sciences Laboratory; credit NOAA PSL | OPeNDAP subset requests are cached and fail fast after repeated errors; public access limits apply. |
| Land mask release | Coast and land-mask PMTiles | Published in https://github.com/Yucareux/Tellus-Land-Polygons | PMTiles fetched on demand and cached locally. |

Attribution strings for ESA WorldCover, Köppen–Geiger, Mapterhorn/OpenWaters and Open-Meteo are also shown on the loading screen and in the in-game Data Sources screen. When redistributing TellusCN or operating a mirror, keep those notices and source links intact, and do not remove or bypass rate limits, caches or upstream usage policies.
