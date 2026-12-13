package com.nxrtweetg.sexmod.girls.ai.core;

/**
 * Contract for prioritized modular AI tasks managed by {@link GirlAiBrain}.
 */
public interface GirlAiTask {
   String id();

   int priority();

   boolean canStart();

   boolean canContinue();

   void start();

   void tick();

   void stop();
}
