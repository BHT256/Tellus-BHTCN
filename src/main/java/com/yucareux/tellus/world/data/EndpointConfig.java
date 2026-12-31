package com.yucareux.tellus.world.data;

/**
 * CN fork: resolves a configurable data endpoint from a Java system property.
 *
 * <p>Endpoints can be redirected to a mirror (for example a Cloudflare Worker)
 * with {@code -Dtellus.<name>.endpoint=https://mirror.example/path}. Unset, blank
 * or slash-only values fall back to the upstream default, and trailing slashes
 * are stripped so callers can safely append {@code /path} segments.</p>
 */
public final class EndpointConfig {
   private EndpointConfig() {
   }

   public static String resolve(String key, String defaultEndpoint) {
      String configured = System.getProperty(key);
      if (configured == null || configured.isBlank()) {
         return defaultEndpoint;
      }

      String endpoint = configured.trim();
      while (endpoint.endsWith("/")) {
         endpoint = endpoint.substring(0, endpoint.length() - 1);
      }

      return endpoint.isEmpty() ? defaultEndpoint : endpoint;
   }
}
