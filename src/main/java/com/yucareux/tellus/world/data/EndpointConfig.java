package com.yucareux.tellus.world.data;

import com.yucareux.tellus.platform.TellusPlatform;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CN fork: resolves configurable data endpoints for Tellus.
 *
 * <p>By default every endpoint uses the original upstream Tellus data source. No private
 * mirror is built into the jar. Endpoint values are resolved in this order of precedence:</p>
 * <ol>
 *   <li>a JVM system property, e.g. {@code -Dtellus.elevation.endpoint=https://mirror.example/mh}</li>
 *   <li>{@code config/tellus-cn.properties} in the game config directory</li>
 *   <li>an explicitly enabled mirror ({@code tellus.mirror.enabled=true} plus
 *       {@code tellus.mirror.baseUrl=<url>}); mirrors stay off unless both are set</li>
 *   <li>the upstream default listed in {@link Endpoint}</li>
 * </ol>
 *
 * <p>Values are trimmed, trailing slashes are stripped and non-HTTP(S) values are ignored, so
 * callers can safely append {@code /path} segments. The properties file is read once per launch
 * and every result is cached, so callers should still keep the resolved string in a
 * {@code static final} or instance field instead of resolving it per request. Editing the file
 * takes effect after a restart.</p>
 *
 * <p>When an endpoint resolves to the enabled mirror, {@link #fallback} returns the upstream
 * address. Data sources retry that address once when the mirror fails and consult
 * {@link EndpointFailover} so a failed mirror is skipped for a cooldown instead of costing a
 * timeout on every request. Explicit per-endpoint overrides to other addresses are used as given
 * and do not fail over.</p>
 */
public final class EndpointConfig {
   public static final String CONFIG_FILE_NAME = "tellus-cn.properties";
   public static final String MIRROR_ENABLED_PROPERTY = "tellus.mirror.enabled";
   public static final String MIRROR_BASE_PROPERTY = "tellus.mirror.baseUrl";
   private static final String CONFIG_DIR_PROPERTY = "tellus.configDir";
   private static final Logger LOGGER = LoggerFactory.getLogger("tellus");

   /** Properties that are not endpoints but still useful to show in the startup report. */
   private static final Map<String, String> OPTIONAL_PROPERTIES = optionalProperties();

   private static final Map<String, Resolved> RESOLVED = new ConcurrentHashMap<>();
   private static final Object CONFIG_LOCK = new Object();
   private static final Object MIRROR_LOCK = new Object();
   private static volatile ConfigFile configFile;
   private static volatile boolean configLoaded;
   private static volatile Mirror mirrorState;

   private EndpointConfig() {
   }

   /** Known endpoint properties; the enum is the single list used for the startup report and config template. */
   public enum Endpoint {
      ELEVATION(
         "tellus.elevation.endpoint",
         "https://tiles.mapterhorn.com",
         "/mh",
         "Mapterhorn elevation tiles",
         false
      ),
      OPENWATERS(
         "tellus.openwaters.endpoint",
         "https://tiles.openwaters.io/seascape",
         "/ow",
         "OpenWaters bathymetry tiles",
         false
      ),
      OSM_TILES(
         "tellus.tiles.endpoint",
         "https://tile.openstreetmap.org",
         "/osm",
         "OpenStreetMap map background tiles",
         false
      ),
      OVERTURE_BUCKET(
         "tellus.overture.endpoint",
         "https://overturemaps-extras-us-west-2.s3.us-west-2.amazonaws.com",
         "/ov",
         "Overture PMTiles bucket",
         false
      ),
      GEOCODING(
         "tellus.geocoding.endpoint",
         "https://nominatim.openstreetmap.org",
         "/geo",
         "Nominatim place search and reverse geocoding",
         false
      ),
      WEATHER(
         "tellus.weather.endpoint",
         "https://api.open-meteo.com",
         "/meteo",
         "Open-Meteo weather forecast",
         false
      ),
      WORLDCOVER(
         "tellus.worldcover.baseUrl",
         "https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map",
         "/wc/v200/2021/map",
         "ESA WorldCover land cover COG tiles",
         false
      ),
      CANOPY_HEIGHT(
         "tellus.canopyHeight.serviceUrl",
         "https://tiledimageservices.arcgis.com/P3ePLMYs2RVChkJx/arcgis/rest/services/10m_Tree_Canopy_Height/ImageServer",
         "/arcgis",
         "ArcGIS tree canopy height tiles",
         false
      ),
      OISST(
         "tellus.oisst.baseUrl",
         "https://psl.noaa.gov/thredds/dodsC/Datasets/noaa.oisst.v2.highres",
         "/oisst/Datasets/noaa.oisst.v2.highres",
         "NOAA PSL OISST ocean climate (OPeNDAP)",
         false
      ),
      LANDMASK(
         "tellus.landmask.baseUrl",
         "https://github.com/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0/",
         "/gh/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0/",
         "Land mask PMTiles release",
         false
      ),
      MAPTERHORN_COVERAGE(
         "tellus.mapterhorn.coverage.endpoint",
         "https://single-archive-tiles.mapterhorn.com/coverage",
         "/mhc",
         "Mapterhorn source coverage tiles",
         false
      ),
      OVERPASS(
         "tellus.osm.overpass.endpoints",
         "https://overpass-api.de/api/interpreter,https://overpass.kumi.systems/api/interpreter,https://overpass.openstreetmap.ru/api/interpreter",
         "/overpass/api/interpreter",
         "OSM Overpass API endpoints (comma separated)",
         true
      );

      private final String property;
      private final String defaultValue;
      private final String mirrorPath;
      private final String description;
      private final boolean list;

      Endpoint(String property, String defaultValue, String mirrorPath, String description, boolean list) {
         this.property = property;
         this.defaultValue = defaultValue;
         this.mirrorPath = mirrorPath;
         this.description = description;
         this.list = list;
      }

      public String property() {
         return this.property;
      }

      public String defaultValue() {
         return this.defaultValue;
      }

      public String mirrorPath() {
         return this.mirrorPath;
      }
   }

   private enum Source {
      SYSTEM_PROPERTY("system property"),
      CONFIG_FILE("config file"),
      MIRROR("mirror"),
      DEFAULT("default");

      private final String label;

      Source(String label) {
         this.label = label;
      }
   }

   private static final class Resolved {
      private final String value;
      private final List<String> items;
      private final Source source;
      private final String fallback;

      private Resolved(String value, List<String> items, Source source, String fallback) {
         this.value = value;
         this.items = items;
         this.source = source;
         this.fallback = fallback;
      }
   }

   private static final class ConfigFile {
      private final Path path;
      private final Map<String, String> values;
      private final boolean created;

      private ConfigFile(Path path, Map<String, String> values, boolean created) {
         this.path = path;
         this.values = values;
         this.created = created;
      }
   }

   /** Resolved optional mirror: {@code baseUrl} is {@code null} unless enabled and valid. */
   private static final class Mirror {
      private final String baseUrl;
      private final String status;

      private Mirror(String baseUrl, String status) {
         this.baseUrl = baseUrl;
         this.status = status;
      }
   }

   /** Resolves a known endpoint to its normalized base URL (upstream by default, or the enabled mirror). */
   public static String resolve(Endpoint endpoint) {
      return resolved(endpoint).value;
   }

   /**
    * Returns the upstream address to try when the resolved endpoint fails, or {@code null} when the
    * endpoint is already the upstream default or is a list endpoint (lists try their own entries).
    */
   public static String fallback(Endpoint endpoint) {
      return resolved(endpoint).fallback;
   }

   /** Resolves a known list endpoint (such as Overpass) to its normalized entries. */
   public static List<String> resolveList(Endpoint endpoint) {
      if (!endpoint.list) {
         return List.of(resolve(endpoint));
      }
      return resolved(endpoint).items;
   }

   /**
    * Resolves an arbitrary endpoint property. Kept for callers outside the known endpoint list;
    * prefer {@link #resolve(Endpoint)} so the key stays in the startup report.
    */
   public static String resolve(String key, String defaultEndpoint) {
      return resolved(key, defaultEndpoint, false).value;
   }

   /**
    * Returns the configured (system property or config file) value of a non-endpoint property,
    * already trimmed, or {@code null} when it is unset. No caching is applied: callers resolve
    * these once while constructing their source.
    */
   public static String configuredValue(String key) {
      Resolved resolved = configuredEntry(key);
      return resolved == null ? null : resolved.value;
   }

   /** Returns a comma-separated configured property split into normalized HTTP(S) entries. */
   public static List<String> configuredList(String key) {
      Resolved resolved = configuredEntry(key);
      if (resolved == null) {
         return List.of();
      }
      return parseList(key, resolved.value);
   }

   /**
    * Logs every endpoint and its effective value once at startup. Also creates the commented
    * config template on first launch so players can discover the file.
    */
   public static void logActiveEndpoints() {
      ConfigFile file = config();
      Mirror mirror = mirror();
      StringBuilder report = new StringBuilder(1024);
      report.append("TellusCN endpoints (priority: -D system property > config file > enabled mirror > upstream default)");
      report.append("\n  mirror: ").append(mirror.status);
      if (file == null) {
         report.append("\n  config file: unavailable");
      } else {
         report.append("\n  config file: ").append(file.path);
         if (file.created) {
            report.append(" (created template)");
         }
         report.append(file.values.isEmpty() ? " [no overrides]" : " [" + file.values.size() + " entries]");
      }

      int overridden = 0;
      for (Endpoint endpoint : Endpoint.values()) {
         Resolved resolved = resolved(endpoint);
         if (resolved.source == Source.SYSTEM_PROPERTY || resolved.source == Source.CONFIG_FILE) {
            overridden++;
         }
         report.append("\n  [")
            .append(resolved.source.label)
            .append("] ")
            .append(endpoint.property)
            .append(" = ")
            .append(resolved.value);
         if (resolved.fallback != null) {
            report.append("  (fallback: ").append(resolved.fallback).append(")");
         }
      }

      for (Map.Entry<String, String> entry : OPTIONAL_PROPERTIES.entrySet()) {
         Resolved resolved = configuredEntry(entry.getKey());
         if (resolved != null) {
            report.append("\n  [")
               .append(resolved.source.label)
               .append("] ")
               .append(entry.getKey())
               .append(" = ")
               .append(resolved.value)
               .append("  (")
               .append(entry.getValue())
               .append(")");
         }
      }

      report.append("\n  ").append(overridden).append(" of ").append(Endpoint.values().length).append(" endpoints overridden");
      LOGGER.info(report.toString());
   }

   /** Clears cached resolutions and the parsed config file; only meant for unit tests. */
   static void resetForTests() {
      RESOLVED.clear();
      synchronized (CONFIG_LOCK) {
         configFile = null;
         configLoaded = false;
      }
      synchronized (MIRROR_LOCK) {
         mirrorState = null;
      }
      EndpointFailover.resetForTests();
   }

   private static Resolved resolved(Endpoint endpoint) {
      Resolved cached = RESOLVED.get(endpoint.property);
      if (cached != null) {
         return cached;
      }

      Resolved computed = computeEndpoint(endpoint);
      Resolved existing = RESOLVED.putIfAbsent(endpoint.property, computed);
      return existing != null ? existing : computed;
   }

   private static Resolved computeEndpoint(Endpoint endpoint) {
      Resolved explicit = fromCandidate(endpoint.property, System.getProperty(endpoint.property), endpoint.list, Source.SYSTEM_PROPERTY);
      if (explicit == null) {
         ConfigFile file = config();
         if (file != null) {
            explicit = fromCandidate(endpoint.property, file.values.get(endpoint.property), endpoint.list, Source.CONFIG_FILE);
         }
      }
      if (explicit != null) {
         return withFallback(endpoint, explicit);
      }

      String mirrorUrl = mirrorUrlFor(endpoint);
      if (mirrorUrl != null) {
         if (endpoint.list) {
            Resolved mirrored = fromCandidate(endpoint.property, mirrorUrl + "," + endpoint.defaultValue, true, Source.MIRROR);
            if (mirrored != null) {
               return mirrored;
            }
         } else {
            Resolved mirrored = fromCandidate(endpoint.property, mirrorUrl, false, Source.MIRROR);
            if (mirrored != null) {
               return withFallback(endpoint, mirrored);
            }
         }
      }

      Resolved upstream = fromCandidate(endpoint.property, endpoint.defaultValue, endpoint.list, Source.DEFAULT);
      return upstream != null ? upstream : new Resolved("", List.of(), Source.DEFAULT, null);
   }

   private static Resolved withFallback(Endpoint endpoint, Resolved resolved) {
      if (endpoint.list) {
         return resolved;
      }
      String upstream = normalizeEndpoint(endpoint.defaultValue);
      if (upstream == null || upstream.equals(resolved.value)) {
         return resolved;
      }
      // Fallback is a mirror feature: explicit overrides to any other address are used as given.
      String mirror = mirrorUrlFor(endpoint);
      if (mirror == null || !mirror.equals(resolved.value)) {
         return resolved;
      }
      return new Resolved(resolved.value, resolved.items, resolved.source, upstream);
   }

   private static Resolved resolved(String key, String defaultValue, boolean list) {
      Resolved cached = RESOLVED.get(key);
      if (cached != null) {
         return cached;
      }

      Resolved computed = compute(key, defaultValue, list);
      Resolved existing = RESOLVED.putIfAbsent(key, computed);
      return existing != null ? existing : computed;
   }

   private static Resolved compute(String key, String defaultValue, boolean list) {
      Resolved resolved = fromCandidate(key, System.getProperty(key), list, Source.SYSTEM_PROPERTY);
      if (resolved != null) {
         return resolved;
      }

      ConfigFile file = config();
      if (file != null) {
         resolved = fromCandidate(key, file.values.get(key), list, Source.CONFIG_FILE);
         if (resolved != null) {
            return resolved;
         }
      }

      resolved = fromCandidate(key, defaultValue, list, Source.DEFAULT);
      if (resolved != null) {
         return resolved;
      }

      String fallback = defaultValue == null ? "" : defaultValue.trim();
      List<String> items = list ? List.of() : List.of(fallback);
      return new Resolved(list ? "" : fallback, items, Source.DEFAULT, null);
   }

   private static Resolved fromCandidate(String key, String raw, boolean list, Source source) {
      if (raw == null || raw.isBlank()) {
         return null;
      }

      List<String> items;
      if (list) {
         items = parseList(key, raw);
      } else {
         String normalized = normalizeEndpoint(raw);
         if (normalized == null) {
            warnInvalid(key, raw);
            return null;
         }
         items = List.of(normalized);
      }

      if (items.isEmpty()) {
         return null;
      }
      return new Resolved(String.join(",", items), items, source, null);
   }

   private static List<String> parseList(String key, String raw) {
      Set<String> items = new LinkedHashSet<>();
      for (String part : raw.split(",")) {
         if (part.isBlank()) {
            continue;
         }
         String normalized = normalizeEndpoint(part);
         if (normalized == null) {
            warnInvalid(key, part);
         } else {
            items.add(normalized);
         }
      }
      return List.copyOf(items);
   }

   private static String normalizeEndpoint(String raw) {
      if (raw == null) {
         return null;
      }
      String value = raw.trim();
      while (value.endsWith("/")) {
         value = value.substring(0, value.length() - 1);
      }
      if (value.isEmpty() || !isHttpUrl(value)) {
         return null;
      }
      return value;
   }

   private static boolean isHttpUrl(String value) {
      return (value.regionMatches(true, 0, "http://", 0, 7) && value.length() > 7)
         || (value.regionMatches(true, 0, "https://", 0, 8) && value.length() > 8);
   }

   private static void warnInvalid(String key, String raw) {
      LOGGER.warn("Ignoring invalid TellusCN endpoint value {}='{}' (expected an http:// or https:// URL)", key, raw.trim());
   }

   /** Resolves the optional mirror once: off unless {@code tellus.mirror.enabled=true} and a valid base URL is set. */
   private static Mirror mirror() {
      Mirror state = mirrorState;
      if (state != null) {
         return state;
      }
      synchronized (MIRROR_LOCK) {
         if (mirrorState == null) {
            mirrorState = resolveMirror();
         }
         return mirrorState;
      }
   }

   private static Mirror resolveMirror() {
      String enabled = rawConfigured(MIRROR_ENABLED_PROPERTY);
      String rawBase = rawConfigured(MIRROR_BASE_PROPERTY);
      if (!isTrueValue(enabled)) {
         if (rawBase != null) {
            return new Mirror(
               null,
               "disabled (" + MIRROR_BASE_PROPERTY + " is set but " + MIRROR_ENABLED_PROPERTY + "=true is missing; using upstream)"
            );
         }
         return new Mirror(
            null,
            "disabled (using upstream; set " + MIRROR_ENABLED_PROPERTY + "=true and " + MIRROR_BASE_PROPERTY + "=<url> to enable)"
         );
      }
      if (rawBase == null) {
         LOGGER.warn("TellusCN mirror is enabled but {} is empty; using the upstream endpoints", MIRROR_BASE_PROPERTY);
         return new Mirror(
            null,
            "disabled (" + MIRROR_ENABLED_PROPERTY + " is true but " + MIRROR_BASE_PROPERTY + " is empty; using upstream)"
         );
      }
      String base = normalizeEndpoint(rawBase);
      if (base == null) {
         warnInvalid(MIRROR_BASE_PROPERTY, rawBase);
         return new Mirror(null, "disabled (invalid " + MIRROR_BASE_PROPERTY + "; using upstream)");
      }
      return new Mirror(base, base);
   }

   private static String mirrorUrlFor(Endpoint endpoint) {
      String path = endpoint.mirrorPath;
      if (path == null || path.isEmpty()) {
         return null;
      }
      String base = mirror().baseUrl;
      return base == null ? null : base + path;
   }

   private static String rawConfigured(String key) {
      String property = System.getProperty(key);
      if (property != null && !property.isBlank()) {
         return property.trim();
      }
      ConfigFile file = config();
      if (file != null) {
         String value = file.values.get(key);
         if (value != null && !value.isBlank()) {
            return value.trim();
         }
      }
      return null;
   }

   private static boolean isTrueValue(String value) {
      if (value == null) {
         return false;
      }
      String normalized = value.trim();
      return "true".equalsIgnoreCase(normalized)
         || "1".equals(normalized)
         || "yes".equalsIgnoreCase(normalized)
         || "on".equalsIgnoreCase(normalized);
   }

   private static Resolved configuredEntry(String key) {
      String property = System.getProperty(key);
      if (property != null && !property.isBlank()) {
         String value = property.trim();
         return new Resolved(value, List.of(value), Source.SYSTEM_PROPERTY, null);
      }

      ConfigFile file = config();
      if (file != null) {
         String value = file.values.get(key);
         if (value != null && !value.isBlank()) {
            return new Resolved(value, List.of(value), Source.CONFIG_FILE, null);
         }
      }
      return null;
   }

   private static ConfigFile config() {
      if (!configLoaded) {
         synchronized (CONFIG_LOCK) {
            if (!configLoaded) {
               configFile = loadConfig();
               configLoaded = true;
            }
         }
      }
      return configFile;
   }

   private static ConfigFile loadConfig() {
      Path path = configFilePath();
      if (path == null) {
         return null;
      }

      boolean created = false;
      try {
         if (Files.notExists(path)) {
            created = createTemplate(path);
         }
      } catch (RuntimeException error) {
         LOGGER.debug("Unable to inspect TellusCN endpoint config {}", path, error);
      }

      Map<String, String> values = new LinkedHashMap<>();
      try {
         if (Files.isRegularFile(path)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
               properties.load(reader);
            }
            for (String name : properties.stringPropertyNames()) {
               String value = properties.getProperty(name);
               if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                  values.put(name.trim(), value.trim());
               }
            }
         }
      } catch (IOException | IllegalArgumentException error) {
         LOGGER.warn("Failed to read TellusCN endpoint config {}; using system properties and defaults", path, error);
      }

      return new ConfigFile(path, Collections.unmodifiableMap(values), created);
   }

   private static Path configFilePath() {
      String override = System.getProperty(CONFIG_DIR_PROPERTY);
      if (override != null && !override.isBlank()) {
         try {
            return Path.of(override.trim()).toAbsolutePath().normalize().resolve(CONFIG_FILE_NAME);
         } catch (RuntimeException error) {
            LOGGER.debug("Invalid {} value '{}', skipping {}", CONFIG_DIR_PROPERTY, override, CONFIG_FILE_NAME);
            return null;
         }
      }

      try {
         return TellusPlatform.configDir().resolve(CONFIG_FILE_NAME);
      } catch (Throwable error) {
         // No platform service (for example in unit tests or before loader bootstrap): no config file.
         LOGGER.debug("TellusCN endpoint config directory is unavailable, skipping {}", CONFIG_FILE_NAME);
         return null;
      }
   }

   private static boolean createTemplate(Path path) {
      try {
         Path parent = path.getParent();
         if (parent != null) {
            Files.createDirectories(parent);
         }
         Files.writeString(
            path,
            template(),
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE
         );
         return true;
      } catch (FileAlreadyExistsException ignored) {
         return false;
      } catch (IOException | RuntimeException error) {
         LOGGER.debug("Unable to create TellusCN endpoint config template at {}", path, error);
         return false;
      }
   }

   private static String template() {
      StringBuilder out = new StringBuilder(3072);
      out.append("# TellusCN endpoint overrides\n")
         .append("#\n")
         .append("# By default every endpoint uses the original upstream Tellus data source;\n")
         .append("# no private mirror is built into this jar.\n")
         .append("#\n")
         .append("# Optional personal mirror: point the CN routes (described in the fork README)\n")
         .append("# at your own worker and enable it. While the mirror is enabled, endpoints without\n")
         .append("# an explicit override use it, and a failing mirror is retried once against its\n")
         .append("# upstream address and then skipped for a cooldown (tellus.mirror.cooldownSec).\n")
         .append("#\n")
         .append("# tellus.mirror.enabled=true\n")
         .append("# tellus.mirror.baseUrl=https://mirror.example.com\n")
         .append("#\n")
         .append("# Uncomment an entry, set your value and restart Minecraft to apply it.\n")
         .append("# A JVM system property (-Dtellus....) with the same name wins over this file.\n")
         .append("# Blank values, non-HTTP(S) values and trailing slashes are ignored.\n")
         .append("#\n")
         .append("# Upstream defaults are listed next to each commented entry.\n\n");

      for (Endpoint endpoint : Endpoint.values()) {
         out.append("# ").append(endpoint.property).append('=').append(endpoint.defaultValue).append('\n')
            .append("#   ").append(endpoint.description).append('\n');
      }

      out.append("\n# Optional overrides (unset by default):\n");
      for (Map.Entry<String, String> entry : OPTIONAL_PROPERTIES.entrySet()) {
         out.append("# ").append(entry.getKey()).append("=   # ").append(entry.getValue()).append('\n');
      }
      return out.toString();
   }

   private static Map<String, String> optionalProperties() {
      Map<String, String> optional = new LinkedHashMap<>();
      optional.put(
         MIRROR_ENABLED_PROPERTY,
         "set to true to route endpoints without an explicit override through " + MIRROR_BASE_PROPERTY + " (disabled by default)"
      );
      optional.put(
         MIRROR_BASE_PROPERTY,
         "base URL of your own mirror exposing the CN routes (requires " + MIRROR_ENABLED_PROPERTY + "=true)"
      );
      optional.put(
         EndpointFailover.COOLDOWN_PROPERTY,
         "seconds a failed mirror stays on its upstream fallback before retrying (default 120, 0 disables)"
      );
      optional.put("tellus.osm.overpass.endpoint", "legacy single Overpass endpoint; ignored when tellus.osm.overpass.endpoints is set");
      optional.put("tellus.overture.release", "pin the Overture PMTiles release id instead of auto-discovering the latest");
      optional.put("tellus.overture.roads.pmtiles", "full URL override for the Overture roads PMTiles file");
      optional.put("tellus.overture.buildings.pmtiles", "full URL override for the Overture buildings PMTiles file");
      optional.put("tellus.overture.infrastructure.pmtiles", "full URL override for the Overture infrastructure PMTiles file");
      optional.put("tellus.overture.water.pmtiles", "full URL override for the Overture water PMTiles file");
      optional.put("tellus.overture.sand.pmtiles", "full URL override for the Overture sand PMTiles file");
      optional.put("tellus.overture.landCover.pmtiles", "full URL override for the Overture land cover PMTiles file");
      return Collections.unmodifiableMap(optional);
   }
}
