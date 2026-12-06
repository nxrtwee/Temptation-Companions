package com.nxrtweetg.sexmod.girls.hikari;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.anim.GirlAnimationSet;
import com.nxrtweetg.sexmod.girls.anim.GirlSoundSet;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class HikariEntity extends SceneGirlEntity {
   private static final Set<String> OWN_ANIMATIONS = Set.of(
      "null",
      "idle",
      "walk",
      "fhappy",
      "attack0",
      "attack1",
      "attack2",
      "bowcharge",
      "throwpearl",
      "downed",
      "strip"
   );

   private static final Map<String, Integer> OWN_SOUNDS = Map.of(
      "ahh", 3,
      "bjmoan", 3,
      "breath", 3,
      "giggle", 3,
      "happyoh", 2,
      "hmph", 2,
      "huh", 2,
      "lipsound", 6,
      "mmm", 3
   );

   private static final Map<String, String> SOUND_SUBSTITUTES = Map.of(
      "moan", "ahh",
      "heavybreathing", "breath",
      "lightbreathing", "breath",
      "aftersessionmoan", "breath",
      "sadoh", "huh",
      "sigh", "breath"
   );

   private static final GirlAnimationSet ANIMATIONS = new GirlAnimationSet("hikari", OWN_ANIMATIONS);
   private static final GirlSoundSet SOUNDS = new GirlSoundSet("hikari", OWN_SOUNDS, SOUND_SUBSTITUTES, false);
   private static final EnumSet<GirlSceneAction> SCENE_ACTIONS = EnumSet.of(GirlSceneAction.STRIP);

   public HikariEntity(EntityType<? extends HikariEntity> entityType, Level world) {
      super(entityType, world, "Hikari");
   }

   @Override
   public String characterId() {
      return "hikari";
   }

   @Override
   public GirlAnimationSet animations() {
      return ANIMATIONS;
   }

   @Override
   public GirlSoundSet sounds() {
      return SOUNDS;
   }

   @Override
   public Set<GirlSceneAction> sceneActions() {
      return SCENE_ACTIONS;
   }
}
