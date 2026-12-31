package com.yucareux.tellus.world.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EndpointFailoverTest {
   private static final List<String> TOUCHED_PROPERTIES = new ArrayList<>();
   private static final EndpointConfig.Endpoint ELEVATION = EndpointConfig.Endpoint.ELEVATION;

   @TempDir
   java.nio.file.Path configDir;

   @BeforeEach
   void setUp() {
      TOUCHED_PROPERTIES.clear();
      EndpointConfig.resetForTests();
      setProperty("tellus.configDir", this.configDir.toString());
      setProperty("tellus.mirror.enabled", "true");
      setProperty("tellus.mirror.baseUrl", "https://mirror.example");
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

   @Test
   void failureDegradesTheEndpointUntilPrimarySucceedsAgain() {
      assertFalse(EndpointFailover.isDegraded(ELEVATION));

      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("upstream timeout"));
      assertTrue(EndpointFailover.isDegraded(ELEVATION));

      EndpointFailover.recordPrimarySuccess(ELEVATION);
      assertFalse(EndpointFailover.isDegraded(ELEVATION));
   }

   @Test
   void failureWithoutFallbackDoesNotDegrade() {
      setProperty("tellus.mirror.enabled", "false");
      EndpointConfig.resetForTests();

      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("upstream down"));
      assertFalse(EndpointFailover.isDegraded(ELEVATION));
   }

   @Test
   void zeroCooldownDisablesDegradation() {
      setProperty("tellus.mirror.cooldownSec", "0");
      EndpointConfig.resetForTests();

      assertEquals(0L, EndpointFailover.cooldownSeconds());
      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("timeout"));
      assertFalse(EndpointFailover.isDegraded(ELEVATION));
   }

   @Test
   void expiredCooldownProbesPrimaryAgainAndRearmsOnFailure() {
      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("timeout"));
      assertTrue(EndpointFailover.isDegraded(ELEVATION));

      EndpointFailover.expireForTests(ELEVATION);
      assertFalse(EndpointFailover.isDegraded(ELEVATION));

      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("still down"));
      assertTrue(EndpointFailover.isDegraded(ELEVATION));

      EndpointFailover.recordPrimarySuccess(ELEVATION);
      assertFalse(EndpointFailover.isDegraded(ELEVATION));
   }

   @Test
   void cooldownSecondsAreParsedAndBounded() {
      assertEquals(120L, EndpointFailover.cooldownSeconds());

      setProperty("tellus.mirror.cooldownSec", " 45 ");
      EndpointConfig.resetForTests();
      assertEquals(45L, EndpointFailover.cooldownSeconds());

      setProperty("tellus.mirror.cooldownSec", "-5");
      EndpointConfig.resetForTests();
      assertEquals(0L, EndpointFailover.cooldownSeconds());

      setProperty("tellus.mirror.cooldownSec", "99999");
      EndpointConfig.resetForTests();
      assertEquals(3600L, EndpointFailover.cooldownSeconds());

      setProperty("tellus.mirror.cooldownSec", "not-a-number");
      EndpointConfig.resetForTests();
      assertEquals(120L, EndpointFailover.cooldownSeconds());
   }

   @Test
   void resetClearsFailoverState() {
      EndpointFailover.recordPrimaryFailure(ELEVATION, new IOException("timeout"));
      assertTrue(EndpointFailover.isDegraded(ELEVATION));

      EndpointConfig.resetForTests();
      assertFalse(EndpointFailover.isDegraded(ELEVATION));
   }
}
