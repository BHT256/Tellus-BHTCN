package com.yucareux.tellus.world.data.ocean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class OisstCircuitTest {
   private static final long COOLDOWN = TimeUnit.SECONDS.toNanos(300);

   @Test
   void startsClosed() {
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, new TestClock()::nanos);
      assertFalse(circuit.isOpen());
   }

   @Test
   void tripOpensForTheCooldownWindow() {
      TestClock clock = new TestClock();
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, clock::nanos);

      assertTrue(circuit.trip());
      assertTrue(circuit.isOpen());

      clock.advance(COOLDOWN - 1);
      assertTrue(circuit.isOpen());

      clock.advance(1);
      assertFalse(circuit.isOpen());
   }

   @Test
   void tripWhileOpenReportsNoStateChangeAndDoesNotExtendTheWindow() {
      TestClock clock = new TestClock();
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, clock::nanos);

      assertTrue(circuit.trip());
      clock.advance(TimeUnit.SECONDS.toNanos(100));
      assertFalse(circuit.trip());

      clock.advance(TimeUnit.SECONDS.toNanos(200));
      assertFalse(circuit.isOpen());
   }

   @Test
   void tripAfterCooldownReopensWithANewWindow() {
      TestClock clock = new TestClock();
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, clock::nanos);

      assertTrue(circuit.trip());
      clock.advance(COOLDOWN + 1);
      assertTrue(circuit.trip());

      clock.advance(COOLDOWN - 1);
      assertTrue(circuit.isOpen());
      clock.advance(1);
      assertFalse(circuit.isOpen());
   }

   @Test
   void successClosesTheGateEarly() {
      TestClock clock = new TestClock();
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, clock::nanos);

      assertTrue(circuit.trip());
      assertTrue(circuit.isOpen());
      circuit.succeed();
      assertFalse(circuit.isOpen());
   }

   @Test
   void succeedWhenAlreadyClosedIsHarmless() {
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, new TestClock()::nanos);
      circuit.succeed();
      assertFalse(circuit.isOpen());
   }

   @Test
   void disableIsPermanentAndReportedOnce() {
      TestClock clock = new TestClock();
      OisstCircuit circuit = new OisstCircuit(COOLDOWN, clock::nanos);

      assertTrue(circuit.disable());
      assertFalse(circuit.disable());
      assertTrue(circuit.isOpen());

      circuit.succeed();
      clock.advance(COOLDOWN * 10);
      assertTrue(circuit.isOpen());
      assertFalse(circuit.trip());
   }

   @Test
   void zeroCooldownNeverKeepsTheGateOpen() {
      OisstCircuit circuit = new OisstCircuit(0L, new TestClock()::nanos);
      assertTrue(circuit.trip());
      assertFalse(circuit.isOpen());
   }

   private static final class TestClock {
      private final AtomicLong nanos = new AtomicLong(1_000_000L);

      long nanos() {
         return this.nanos.get();
      }

      void advance(long delta) {
         this.nanos.addAndGet(delta);
      }
   }
}
