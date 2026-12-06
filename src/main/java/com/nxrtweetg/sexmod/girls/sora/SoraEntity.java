package com.nxrtweetg.sexmod.girls.sora;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.anim.GirlAnimationSet;
import com.nxrtweetg.sexmod.girls.anim.GirlSoundSet;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import java.util.EnumSet;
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

   private static final GirlAnimationSet ANIMATIONS = new GirlAnimationSet("sora", OWN_ANIMATIONS);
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
      return GirlSoundSet.JENNY;
   }

   @Override
   public Set<GirlSceneAction> sceneActions() {
      return SCENE_ACTIONS;
   }
}
