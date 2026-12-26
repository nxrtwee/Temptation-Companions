package com.nxrtweetg.sexmod.girls.custom;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.anim.GirlAnimationSet;
import com.nxrtweetg.sexmod.girls.anim.GirlSoundSet;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig;
import com.nxrtweetg.sexmod.packs.CustomPackStorage;
import com.nxrtweetg.sexmod.packs.PackZipInspector;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Generic standalone companion entity backed by any user-imported resource pack saved in
 * {@link com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode#STANDALONE_ENTITY} mode.
 *
 * <p>Using a single registered {@code EntityType} lets players import an unlimited number of
 * standalone custom companions with ZERO Minecraft restarts and complete save safety (if a pack is
 * later deleted, the entity gracefully falls back to its {@code baseArchetype}).
 */
public final class CustomCompanionEntity extends SceneGirlEntity {
   private static final EntityDataAccessor<String> TRACKED_PACK_ID =
      SynchedEntityData.defineId(CustomCompanionEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<String> TRACKED_BASE_ARCHETYPE =
      SynchedEntityData.defineId(CustomCompanionEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<String> TRACKED_DISPLAY_NAME =
      SynchedEntityData.defineId(CustomCompanionEntity.class, EntityDataSerializers.STRING);

   public CustomCompanionEntity(EntityType<? extends CustomCompanionEntity> entityType, Level world) {
      super(entityType, world, "Custom");
   }

   @Override
   protected void defineSynchedData(SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(TRACKED_PACK_ID, "");
      builder.define(TRACKED_BASE_ARCHETYPE, "jenny");
      builder.define(TRACKED_DISPLAY_NAME, "Custom");
   }

   public void configureFromPack(ImportedPackConfig cfg) {
      if (cfg == null) {
         return;
      }
      String arch = normalizeArchetype(cfg.baseAnimArchetype != null && !cfg.baseAnimArchetype.isEmpty()
         ? cfg.baseAnimArchetype
         : cfg.targetCharacter);
      String name = cfg.displayName != null && !cfg.displayName.isEmpty() ? cfg.displayName : "Custom";
      this.getEntityData().set(TRACKED_PACK_ID, cfg.packId != null ? cfg.packId : "");
      this.getEntityData().set(TRACKED_BASE_ARCHETYPE, arch);
      this.getEntityData().set(TRACKED_DISPLAY_NAME, name);
      this.setCustomName(Component.literal(name));
   }

   @Override
   public String customPackId() {
      return this.getEntityData().get(TRACKED_PACK_ID);
   }

   public String baseArchetype() {
      return normalizeArchetype(this.getEntityData().get(TRACKED_BASE_ARCHETYPE));
   }

   public String trackedDisplayName() {
      String n = this.getEntityData().get(TRACKED_DISPLAY_NAME);
      return n == null || n.isEmpty() ? "Custom" : n;
   }

   @Override
   public String characterId() {
      return this.baseArchetype();
   }

   @Override
   public Component getName() {
      String n = this.trackedDisplayName();
      return n != null && !n.isEmpty() ? Component.literal(n) : super.getName();
   }

   @Override
   protected GirlAnimationSet animations() {
      return switch (this.baseArchetype()) {
         case "ellie" -> com.nxrtweetg.sexmod.girls.ellie.EllieEntity.ANIMATIONS;
         case "bia" -> com.nxrtweetg.sexmod.girls.bia.BiaEntity.ANIMATIONS;
         case "luna", "cat" -> com.nxrtweetg.sexmod.girls.luna.LunaEntity.ANIMATIONS;
         case "slime" -> com.nxrtweetg.sexmod.girls.slime.SlimeGirlEntity.ANIMATIONS;
         case "bee" -> com.nxrtweetg.sexmod.girls.bee.BeeEntity.ANIMATIONS;
         case "allie" -> com.nxrtweetg.sexmod.girls.allie.AllieEntity.ANIMATIONS;
         case "kobold" -> com.nxrtweetg.sexmod.girls.kobold.KoboldEntity.ANIMATIONS;
         case "goblin" -> com.nxrtweetg.sexmod.girls.goblin.GoblinEntity.ANIMATIONS;
         case "galath" -> com.nxrtweetg.sexmod.girls.galath.GalathEntity.ANIMATIONS;
         case "manglelie" -> com.nxrtweetg.sexmod.girls.manglelie.ManglelieEntity.ANIMATIONS;
         case "hikari" -> com.nxrtweetg.sexmod.girls.hikari.HikariEntity.ANIMATIONS;
         case "sora" -> com.nxrtweetg.sexmod.girls.sora.SoraEntity.ANIMATIONS;
         default -> GirlAnimationSet.JENNY;
      };
   }

   @Override
   protected GirlSoundSet sounds() {
      return switch (this.baseArchetype()) {
         case "ellie" -> com.nxrtweetg.sexmod.girls.ellie.EllieEntity.SOUNDS;
         case "bia" -> com.nxrtweetg.sexmod.girls.bia.BiaEntity.SOUNDS;
         case "luna", "cat" -> com.nxrtweetg.sexmod.girls.luna.LunaEntity.SOUNDS;
         case "slime" -> com.nxrtweetg.sexmod.girls.slime.SlimeGirlEntity.SOUNDS;
         case "bee" -> com.nxrtweetg.sexmod.girls.bee.BeeEntity.SOUNDS;
         case "allie" -> com.nxrtweetg.sexmod.girls.allie.AllieEntity.SOUNDS;
         case "kobold" -> com.nxrtweetg.sexmod.girls.kobold.KoboldEntity.SOUNDS;
         case "goblin" -> com.nxrtweetg.sexmod.girls.goblin.GoblinEntity.SOUNDS;
         case "galath" -> com.nxrtweetg.sexmod.girls.galath.GalathEntity.SOUNDS;
         case "manglelie" -> com.nxrtweetg.sexmod.girls.manglelie.ManglelieEntity.SOUNDS;
         case "hikari" -> com.nxrtweetg.sexmod.girls.hikari.HikariEntity.SOUNDS;
         case "sora" -> com.nxrtweetg.sexmod.girls.sora.SoraEntity.SOUNDS;
         default -> GirlSoundSet.JENNY;
      };
   }

   @Override
   protected Set<GirlSceneAction> sceneActions() {
      return switch (this.baseArchetype()) {
         case "ellie" -> EnumSet.of(GirlSceneAction.COWGIRL, GirlSceneAction.MISSIONARY, GirlSceneAction.STRIP);
         case "bia" -> EnumSet.of(GirlSceneAction.ANAL, GirlSceneAction.PRONE_DOGGY, GirlSceneAction.SITTING, GirlSceneAction.STRIP);
         case "luna", "cat" -> EnumSet.of(GirlSceneAction.SITTING, GirlSceneAction.TOUCH_BOOBS, GirlSceneAction.STRIP);
         case "allie" -> EnumSet.of(GirlSceneAction.DEEPTHROAT, GirlSceneAction.REVERSE_COWGIRL, GirlSceneAction.STRIP);
         default -> EnumSet.of(GirlSceneAction.BLOWJOB, GirlSceneAction.BOOBJOB, GirlSceneAction.DOGGY, GirlSceneAction.STRIP);
      };
   }

   @Override
   protected void addAdditionalSaveData(ValueOutput output) {
      super.addAdditionalSaveData(output);
      output.putString("CustomPackId", this.customPackId());
      output.putString("CustomBaseArchetype", this.baseArchetype());
      output.putString("CustomDisplayName", this.trackedDisplayName());
   }

   @Override
   protected void readAdditionalSaveData(ValueInput input) {
      super.readAdditionalSaveData(input);
      input.getString("CustomPackId").ifPresent(v -> this.getEntityData().set(TRACKED_PACK_ID, v));
      input.getString("CustomBaseArchetype").ifPresent(v -> this.getEntityData().set(TRACKED_BASE_ARCHETYPE, normalizeArchetype(v)));
      input.getString("CustomDisplayName").ifPresent(v -> {
         this.getEntityData().set(TRACKED_DISPLAY_NAME, v);
         if (!v.isEmpty()) {
            this.setCustomName(Component.literal(v));
         }
      });
      // Refresh name/archetype if config exists and was updated
      ImportedPackConfig cfg = CustomPackStorage.getPack(this.customPackId());
      if (cfg != null && cfg.displayName != null && !cfg.displayName.isEmpty()) {
         this.getEntityData().set(TRACKED_DISPLAY_NAME, cfg.displayName);
      }
   }

   private static String normalizeArchetype(String raw) {
      String s = PackZipInspector.canonicalCharId(raw);
      return s == null || s.isEmpty() ? "jenny" : s;
   }
}
