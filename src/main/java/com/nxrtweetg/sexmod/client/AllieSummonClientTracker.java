package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.allie.AllieEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;

@OnlyIn(Dist.CLIENT)
public final class AllieSummonClientTracker {
   private static int pendingTicks;

   private AllieSummonClientTracker() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
         Minecraft client = Minecraft.getInstance();
         if (pendingTicks <= 0 || client.player == null || client.level == null) {
            return;
         }

         pendingTicks--;
         AllieEntity nearest = null;
         double best = 16.0;

         for (AllieEntity candidate : client.level.getEntitiesOfClass(AllieEntity.class, client.player.getBoundingBox().inflate(4.0))) {
            double distance = candidate.distanceToSqr(client.player);
            if (distance < best) {
               best = distance;
               nearest = candidate;
            }
         }

         if (nearest != null) {
            Minecraft.getInstance().setScreen(new GirlInteractionScreen(nearest));
            pendingTicks = 0;
         }
      });
   }

   public static void queueOpen() {
      pendingTicks = 30;
   }
}
