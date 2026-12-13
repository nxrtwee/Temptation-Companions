package com.nxrtweetg.sexmod.girls.sora;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.anim.GirlAnimationSet;
import com.nxrtweetg.sexmod.girls.anim.GirlSoundSet;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class SoraEntity extends SceneGirlEntity {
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

   private static final Map<String, Integer> OWN_SOUNDS = Map.ofEntries(
      Map.entry("aftersessionmoan", 2),
      Map.entry("ahh", 3),
      Map.entry("bjmoan", 3),
      Map.entry("giggle", 3),
      Map.entry("happyoh", 2),
      Map.entry("heavybreathing", 1),
      Map.entry("hmph", 2),
      Map.entry("huh", 3),
      Map.entry("lightbreathing", 2),
      Map.entry("lipsound", 4),
      Map.entry("mmm", 3),
      Map.entry("moan", 3)
   );

   private static final Map<String, String> SOUND_SUBSTITUTES = Map.of(
      "breath", "lightbreathing",
      "sadoh", "huh",
      "sigh", "lightbreathing"
   );

   private static final GirlAnimationSet ANIMATIONS = new GirlAnimationSet("sora", OWN_ANIMATIONS);
   private static final GirlSoundSet SOUNDS = new GirlSoundSet("sora", OWN_SOUNDS, SOUND_SUBSTITUTES, false);
   private static final EnumSet<GirlSceneAction> SCENE_ACTIONS = EnumSet.of(GirlSceneAction.STRIP);

   public SoraEntity(EntityType<? extends SoraEntity> entityType, Level world) {
      super(entityType, world, "Sora");
   }

   @Override
   public String characterId() {
      return "sora";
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
