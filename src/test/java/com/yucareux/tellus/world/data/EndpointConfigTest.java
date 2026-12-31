package com.yucareux.tellus.world.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EndpointConfigTest {
   private static final List<String> TOUCHED_PROPERTIES = new ArrayList<>();

   @TempDir
   Path configDir;

   @BeforeEach
   void setUp() {
      TOUCHED_PROPERTIES.clear();
      EndpointConfig.resetForTests();
      setProperty("tellus.configDir", this.configDir.toString());
   }

   @AfterEach
   void tearDown() {
      for (String key : TOUCHED_PROPERTIES) {
         System.clearProperty(key);
      }
      System.clearProperty("tellus.configDir");
      EndpointConfig.resetForTests();
   }

   private static void setProperty(String key, String value) {
      TOUCHED_PROPERTIES.add(key);
      System.setProperty(key, value);
   }

   private Path configFile() {
      return this.configDir.resolve(EndpointConfig.CONFIG_FILE_NAME);
   }

   @Test
   void createsCommentedTemplateAndUsesUpstreamByDefault() throws IOException {
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertTrue(Files.isRegularFile(configFile()));

      String template = Files.readString(configFile(), StandardCharsets.UTF_8);
      assertTrue(template.contains("# tellus.elevation.endpoint=https://tiles.mapterhorn.com"));
      assertTrue(template.contains("# tellus.osm.overpass.endpoints=https://overpass-api.de/api/interpreter,"));
      assertTrue(template.contains("# tellus.mirror.enabled=true"));
      assertTrue(template.contains("# tellus.mirror.baseUrl=https://mirror.example.com"));
      assertFalse(template.lines().anyMatch(line -> line.startsWith("tellus.")));
   }

   @Test
   void existingConfigFileIsNotOverwrittenByTemplate() throws IOException {
      String content = "tellus.elevation.endpoint=https://file.example/mh\n";
      Files.writeString(configFile(), content, StandardCharsets.UTF_8);

      assertEquals("https://file.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals(content.trim(), Files.readString(configFile(), StandardCharsets.UTF_8).trim());
   }

   @Test
   void systemPropertyWinsAndTrailingSlashesAreStripped() {
      setProperty("tellus.elevation.endpoint", "  https://custom.example/mh///  ");
      assertEquals("https://custom.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void blankAndMalformedSystemPropertiesFallBackToUpstreamDefaults() {
      setProperty("tellus.elevation.endpoint", "   ");
      setProperty("tellus.openwaters.endpoint", "not a url");
      setProperty("tellus.tiles.endpoint", "////");
      setProperty("tellus.weather.endpoint", "ftp://mirror.example/meteo");

      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://tiles.openwaters.io/seascape", EndpointConfig.resolve(EndpointConfig.Endpoint.OPENWATERS));
      assertEquals("https://tile.openstreetmap.org", EndpointConfig.resolve(EndpointConfig.Endpoint.OSM_TILES));
      assertEquals("https://api.open-meteo.com", EndpointConfig.resolve(EndpointConfig.Endpoint.WEATHER));
   }

   @Test
   void configFileIsUsedWhenNoSystemPropertyIsSet() throws IOException {
      Files.writeString(
         configFile(),
         "tellus.elevation.endpoint=https://file-mirror.example/mh/\n"
            + "tellus.geocoding.endpoint = https://file-mirror.example/geo \n"
            + "tellus.overture.roads.pmtiles=https://file-mirror.example/ov/tiles/roads.pmtiles\n",
         StandardCharsets.UTF_8
      );

      assertEquals("https://file-mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://file-mirror.example/geo", EndpointConfig.resolve(EndpointConfig.Endpoint.GEOCODING));
      assertEquals("https://api.open-meteo.com", EndpointConfig.resolve(EndpointConfig.Endpoint.WEATHER));
      assertEquals(
         "https://file-mirror.example/ov/tiles/roads.pmtiles",
         EndpointConfig.configuredValue("tellus.overture.roads.pmtiles")
      );
   }

   @Test
   void systemPropertyOverridesConfigFile() throws IOException {
      Files.writeString(configFile(), "tellus.elevation.endpoint=https://file.example/mh\n", StandardCharsets.UTF_8);
      setProperty("tellus.elevation.endpoint", "https://prop.example/mh");

      assertEquals("https://prop.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void invalidSystemPropertyFallsThroughToConfigFile() throws IOException {
      Files.writeString(configFile(), "tellus.elevation.endpoint=https://file.example/mh\n", StandardCharsets.UTF_8);
      setProperty("tellus.elevation.endpoint", "javascript:alert(1)");

      assertEquals("https://file.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void listEndpointsAreSplitNormalizedAndDeduplicated() {
      setProperty(
         "tellus.osm.overpass.endpoints",
         " https://a.example/api/interpreter/ , https://b.example/api/interpreter ,, https://a.example/api/interpreter , not a url "
      );

      assertEquals(
         List.of("https://a.example/api/interpreter", "https://b.example/api/interpreter"),
         EndpointConfig.resolveList(EndpointConfig.Endpoint.OVERPASS)
      );
   }

   @Test
   void overpassWithoutConfigurationUsesUpstreamEndpoints() {
      List<String> endpoints = EndpointConfig.resolveList(EndpointConfig.Endpoint.OVERPASS);
      assertEquals(3, endpoints.size());
      assertEquals("https://overpass-api.de/api/interpreter", endpoints.get(0));
      assertEquals("https://overpass.kumi.systems/api/interpreter", endpoints.get(1));
      assertEquals("https://overpass.openstreetmap.ru/api/interpreter", endpoints.get(2));
   }

   @Test
   void upstreamIsTheDefaultForEveryKnownEndpoint() {
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://tiles.openwaters.io/seascape", EndpointConfig.resolve(EndpointConfig.Endpoint.OPENWATERS));
      assertEquals("https://tile.openstreetmap.org", EndpointConfig.resolve(EndpointConfig.Endpoint.OSM_TILES));
      assertEquals(
         "https://overturemaps-extras-us-west-2.s3.us-west-2.amazonaws.com",
         EndpointConfig.resolve(EndpointConfig.Endpoint.OVERTURE_BUCKET)
      );
      assertEquals("https://nominatim.openstreetmap.org", EndpointConfig.resolve(EndpointConfig.Endpoint.GEOCODING));
      assertEquals("https://api.open-meteo.com", EndpointConfig.resolve(EndpointConfig.Endpoint.WEATHER));
      assertEquals(
         "https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map",
         EndpointConfig.resolve(EndpointConfig.Endpoint.WORLDCOVER)
      );
      assertEquals(
         "https://tiledimageservices.arcgis.com/P3ePLMYs2RVChkJx/arcgis/rest/services/10m_Tree_Canopy_Height/ImageServer",
         EndpointConfig.resolve(EndpointConfig.Endpoint.CANOPY_HEIGHT)
      );
      assertEquals(
         "https://psl.noaa.gov/thredds/dodsC/Datasets/noaa.oisst.v2.highres",
         EndpointConfig.resolve(EndpointConfig.Endpoint.OISST)
      );
      assertEquals(
         "https://github.com/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0",
         EndpointConfig.resolve(EndpointConfig.Endpoint.LANDMASK)
      );
      assertEquals(
         "https://single-archive-tiles.mapterhorn.com/coverage",
         EndpointConfig.resolve(EndpointConfig.Endpoint.MAPTERHORN_COVERAGE)
      );
      for (EndpointConfig.Endpoint endpoint : EndpointConfig.Endpoint.values()) {
         assertNull(EndpointConfig.fallback(endpoint), "default endpoint must not have a fallback: " + endpoint);
      }
   }

   @Test
   void mirrorBaseAloneDoesNotEnableTheMirror() {
      setProperty("tellus.mirror.baseUrl", "https://mirror.example");

      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://api.open-meteo.com", EndpointConfig.resolve(EndpointConfig.Endpoint.WEATHER));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void enabledMirrorRoutesEveryEndpointAndKeepsUpstreamFallback() {
      setProperty("tellus.mirror.enabled", "true");
      setProperty("tellus.mirror.baseUrl", " https://mirror.example/ ");

      assertEquals("https://mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://mirror.example/ow", EndpointConfig.resolve(EndpointConfig.Endpoint.OPENWATERS));
      assertEquals("https://mirror.example/osm", EndpointConfig.resolve(EndpointConfig.Endpoint.OSM_TILES));
      assertEquals("https://mirror.example/ov", EndpointConfig.resolve(EndpointConfig.Endpoint.OVERTURE_BUCKET));
      assertEquals("https://mirror.example/geo", EndpointConfig.resolve(EndpointConfig.Endpoint.GEOCODING));
      assertEquals("https://mirror.example/meteo", EndpointConfig.resolve(EndpointConfig.Endpoint.WEATHER));
      assertEquals("https://mirror.example/wc/v200/2021/map", EndpointConfig.resolve(EndpointConfig.Endpoint.WORLDCOVER));
      assertEquals("https://mirror.example/arcgis", EndpointConfig.resolve(EndpointConfig.Endpoint.CANOPY_HEIGHT));
      assertEquals(
         "https://mirror.example/oisst/Datasets/noaa.oisst.v2.highres",
         EndpointConfig.resolve(EndpointConfig.Endpoint.OISST)
      );
      assertEquals(
         "https://mirror.example/gh/Yucareux/Tellus-Land-Polygons/releases/download/v1.0.0",
         EndpointConfig.resolve(EndpointConfig.Endpoint.LANDMASK)
      );
      assertEquals("https://mirror.example/mhc", EndpointConfig.resolve(EndpointConfig.Endpoint.MAPTERHORN_COVERAGE));

      List<String> overpass = EndpointConfig.resolveList(EndpointConfig.Endpoint.OVERPASS);
      assertEquals(4, overpass.size());
      assertEquals("https://mirror.example/overpass/api/interpreter", overpass.get(0));
      assertEquals("https://overpass-api.de/api/interpreter", overpass.get(1));
      assertEquals("https://overpass.kumi.systems/api/interpreter", overpass.get(2));
      assertEquals("https://overpass.openstreetmap.ru/api/interpreter", overpass.get(3));

      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
      assertEquals(
         "https://esa-worldcover.s3.eu-central-1.amazonaws.com/v200/2021/map",
         EndpointConfig.fallback(EndpointConfig.Endpoint.WORLDCOVER)
      );
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.OVERPASS));
   }

   @Test
   void invalidMirrorBaseWithEnabledUsesUpstream() {
      setProperty("tellus.mirror.enabled", "true");
      setProperty("tellus.mirror.baseUrl", "ftp://mirror.example");

      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void enabledWithoutBaseUrlUsesUpstreamDefaults() {
      setProperty("tellus.mirror.enabled", "true");

      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void mirrorSettingsCanComeFromConfigFileAndSystemPropertyWins() throws IOException {
      Files.writeString(
         configFile(),
         "tellus.mirror.enabled=true\ntellus.mirror.baseUrl=https://file-mirror.example\n",
         StandardCharsets.UTF_8
      );
      assertEquals("https://file-mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));

      setProperty("tellus.mirror.baseUrl", "https://prop-mirror.example");
      EndpointConfig.resetForTests();
      assertEquals("https://prop-mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));

      setProperty("tellus.mirror.enabled", "false");
      EndpointConfig.resetForTests();
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void fallbackExistsOnlyForEnabledMirrorAddress() {
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));

      setProperty("tellus.mirror.enabled", "true");
      setProperty("tellus.mirror.baseUrl", "https://mirror.example");
      EndpointConfig.resetForTests();
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));

      // An explicit value equal to the enabled mirror keeps the upstream fallback.
      setProperty("tellus.elevation.endpoint", "https://mirror.example/mh/");
      EndpointConfig.resetForTests();
      assertEquals("https://mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertEquals("https://tiles.mapterhorn.com", EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));

      // Any other explicit override is used as given, without a hidden upstream retry.
      setProperty("tellus.elevation.endpoint", "https://custom.example/mh");
      EndpointConfig.resetForTests();
      assertEquals("https://custom.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));

      // Disabling the mirror removes the fallback even for a URL that looks like the mirror.
      setProperty("tellus.elevation.endpoint", "https://mirror.example/mh");
      setProperty("tellus.mirror.enabled", "false");
      EndpointConfig.resetForTests();
      assertEquals("https://mirror.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
      assertNull(EndpointConfig.fallback(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void configuredValueAndListReadSystemPropertyThenFile() throws IOException {
      Files.writeString(
         configFile(),
         "tellus.overture.release=2026-06-17.0\n"
            + "tellus.osm.overpass.endpoint=https://single.example/api/interpreter/\n",
         StandardCharsets.UTF_8
      );

      assertEquals("2026-06-17.0", EndpointConfig.configuredValue("tellus.overture.release"));
      assertNull(EndpointConfig.configuredValue("tellus.overture.water.pmtiles"));
      assertEquals(
         List.of("https://single.example/api/interpreter"),
         EndpointConfig.configuredList("tellus.osm.overpass.endpoint")
      );

      setProperty("tellus.overture.release", "2027-01-15.0");
      assertEquals("2027-01-15.0", EndpointConfig.configuredValue("tellus.overture.release"));
   }

   @Test
   void resolutionIsCachedUntilReset() {
      setProperty("tellus.elevation.endpoint", "https://first.example/mh");
      assertEquals("https://first.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));

      System.setProperty("tellus.elevation.endpoint", "https://second.example/mh");
      assertEquals("https://first.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));

      EndpointConfig.resetForTests();
      assertEquals("https://second.example/mh", EndpointConfig.resolve(EndpointConfig.Endpoint.ELEVATION));
   }

   @Test
   void startupReportWorksWithAndWithoutOverrides() {
      assertDoesNotThrow(EndpointConfig::logActiveEndpoints);

      setProperty("tellus.elevation.endpoint", "https://custom.example/mh");
      setProperty("tellus.overture.release", "2026-06-17.0");
      EndpointConfig.resetForTests();
      assertDoesNotThrow(EndpointConfig::logActiveEndpoints);

      setProperty("tellus.mirror.enabled", "true");
      setProperty("tellus.mirror.baseUrl", "https://mirror.example");
      EndpointConfig.resetForTests();
      assertDoesNotThrow(EndpointConfig::logActiveEndpoints);
   }
}
