package com.yucareux.tellus.world.data.ocean;

import java.util.function.LongSupplier;

/**
 * Fail-fast gate for the NOAA OISST climatology source.
 *
 * <p>A retired dataset answers HTTP 404, which disables the source for the rest of the session.
 * Timeouts, connection failures, HTTP 5xx and malformed responses open the gate for a cooldown,
 * so the next 15 x 15 degree ocean block does not wait on the same failure again. The first
 * probe after the cooldown either restores the source or re-opens the gate; a successful
 * response closes it immediately.</p>
 *
 * <p>{@link #isOpen()} is a lock-free read because it is called for every sampled cell. Only
 * failures and the first success after a failure take the lock.</p>
 */
final class OisstCircuit {
   private final long cooldownNanos;
   private final LongSupplier clockNanos;
   private volatile boolean disabled;
   private volatile long retryAfterNanos;

   OisstCircuit(long cooldownNanos, LongSupplier clockNanos) {
      this.cooldownNanos = Math.max(0L, cooldownNanos);
      this.clockNanos = clockNanos;
   }

   boolean isOpen() {
      if (this.disabled) {
         return true;
      }
      long retryAfter = this.retryAfterNanos;
      return retryAfter != 0L && this.clockNanos.getAsLong() - retryAfter < 0L;
   }

   /** Disables the source for the session; returns true only for the call that changed the state. */
   synchronized boolean disable() {
      if (this.disabled) {
         return false;
      }
      this.disabled = true;
      return true;
   }

   /** Opens the gate for the cooldown window; returns true only when the gate was closed. */
   synchronized boolean trip() {
      if (this.disabled) {
         return false;
      }
      long now = this.clockNanos.getAsLong();
      if (this.retryAfterNanos != 0L && now - this.retryAfterNanos < 0L) {
         return false;
      }
      this.retryAfterNanos = now + this.cooldownNanos;
      return true;
   }

   /** Closes the gate after a successful response, unless the source was permanently disabled. */
   void succeed() {
      if (!this.disabled && this.retryAfterNanos != 0L) {
         synchronized (this) {
            if (!this.disabled) {
               this.retryAfterNanos = 0L;
            }
         }
      }
   }
}
