package com.yucareux.tellus.world.data;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CN fork: per-endpoint failover state for the primary endpoint (an explicitly enabled mirror,
 * or an explicit override equal to the enabled mirror address).
 *
 * <p>When the primary endpoint fails, the endpoint is marked degraded for a cooldown period so
 * later requests go straight to the upstream fallback instead of paying the primary's timeout on
 * every tile or block. After the cooldown the next request probes the primary again and either
 * recovers or starts a new cooldown. The healthy path only reads one volatile field; a failure
 * logs one warning per cooldown window.</p>
 */
public final class EndpointFailover {
   public static final String COOLDOWN_PROPERTY = "tellus.mirror.cooldownSec";
   private static final long DEFAULT_COOLDOWN_SECONDS = 120L;
   private static final long MAX_COOLDOWN_SECONDS = 3600L;
   private static final Logger LOGGER = LoggerFactory.getLogger("tellus");
   private static final ConcurrentHashMap<EndpointConfig.Endpoint, State> STATES = new ConcurrentHashMap<>();

   private EndpointFailover() {
   }

   /** True while the endpoint's primary address is skipped in favour of its upstream fallback. */
   public static boolean isDegraded(EndpointConfig.Endpoint endpoint) {
      State state = STATES.get(endpoint);
      if (state == null) {
         return false;
      }
      long retryAt = state.retryAtNanos;
      return retryAt != 0L && System.nanoTime() - retryAt < 0L;
   }

   /** Records a successful request to the primary address; clears any previous degradation. */
   public static void recordPrimarySuccess(EndpointConfig.Endpoint endpoint) {
      State state = STATES.get(endpoint);
      if (state == null || state.retryAtNanos == 0L) {
         return;
      }
      synchronized (state) {
         if (state.retryAtNanos == 0L) {
            return;
         }
         state.retryAtNanos = 0L;
      }
      LOGGER.info("TellusCN endpoint {} is reachable again; using {}", endpoint.property(), EndpointConfig.resolve(endpoint));
   }

   /**
    * Records a failed request to the primary address. The endpoint falls back to its upstream
    * address for the cooldown period; endpoints without a fallback are ignored.
    */
   public static void recordPrimaryFailure(EndpointConfig.Endpoint endpoint, Throwable error) {
      String fallback = EndpointConfig.fallback(endpoint);
      if (fallback == null) {
         return;
      }
      long cooldownSeconds = cooldownSeconds();
      if (cooldownSeconds <= 0L) {
         return;
      }

      long now = System.nanoTime();
      long retryAt = now + TimeUnit.SECONDS.toNanos(cooldownSeconds);
      State state = STATES.computeIfAbsent(endpoint, ignored -> new State());
      boolean logWarning = false;
      synchronized (state) {
         long previous = state.retryAtNanos;
         if (previous == 0L || now - previous >= 0L) {
            state.retryAtNanos = retryAt;
            logWarning = true;
         }
      }
      if (logWarning) {
         LOGGER.warn(
            "TellusCN endpoint {} failed ({}); using {} for the next {}s",
            EndpointConfig.resolve(endpoint),
            describe(error),
            fallback,
            cooldownSeconds
         );
      }
   }

   /** Cooldown in seconds; {@code 0} disables degradation and makes every request try the primary first. */
   public static long cooldownSeconds() {
      String raw = EndpointConfig.configuredValue(COOLDOWN_PROPERTY);
      if (raw == null) {
         return DEFAULT_COOLDOWN_SECONDS;
      }
      try {
         long seconds = Long.parseLong(raw.trim());
         return Math.max(0L, Math.min(MAX_COOLDOWN_SECONDS, seconds));
      } catch (NumberFormatException error) {
         LOGGER.warn("Invalid TellusCN {}='{}', using {}s", COOLDOWN_PROPERTY, raw, DEFAULT_COOLDOWN_SECONDS);
         return DEFAULT_COOLDOWN_SECONDS;
      }
   }

   static void resetForTests() {
      STATES.clear();
   }

   /** Test hook: makes the current cooldown expire immediately. */
   static void expireForTests(EndpointConfig.Endpoint endpoint) {
      State state = STATES.get(endpoint);
      if (state != null) {
         state.retryAtNanos = System.nanoTime() - 1L;
      }
   }

   private static String describe(Throwable error) {
      if (error == null) {
         return "unknown error";
      }
      String message = error.getMessage();
      String text = message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
      return text.length() <= 140 ? text : text.substring(0, 137) + "...";
   }

   private static final class State {
      private volatile long retryAtNanos;
   }
}
