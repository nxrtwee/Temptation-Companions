package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Set;
import com.nxrtweetg.sexmod.girls.goblin.GoblinColors;
import com.nxrtweetg.sexmod.girls.inventory.GirlArmorMaterial;
import com.nxrtweetg.sexmod.girls.kobold.KoboldColors;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneBodyConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

@Environment(EnvType.CLIENT)
public final class GirlEntityRenderer extends GeoEntityRenderer<SceneGirlEntity> {
   private static final double FACEFUCK_STEVE_RENDER_OFFSET_Y = -0.15;
   private static final double FACEFUCK_NAMEPLATE_Y_OFFSET = 0.4;
   private static final float FACEFUCK_EYELASH_SCALE_Y = 1.1925F;
   private static final float FACEFUCK_BROW_L_ROT_Z = (float)Math.toRadians(-0.75);
   private static final float FACEFUCK_BROW_R_ROT_Z = (float)Math.toRadians(-2.0);
   /** Armour bone groups and the flesh they cover, from the original mod. */
   private static final String[] HELMET_BONES = {"armorHelmet"};
   private static final String[] HELMET_FLESH = {};
   private static final String[] CHESTPLATE_BONES = {
      "armorShoulderR", "armorShoulderL", "armorChest", "armorBoobs", "armorBoobL", "armorBoobR"
   };
   private static final String[] CHESTPLATE_FLESH = {"boobsFlesh", "upperBodyL", "upperBodyR"};
   private static final String[] LEGGINGS_BONES = {
      "armorBootyR", "armorBootyL", "armorPantsLowL", "armorPantsLowR", "armorPantsUpR", "armorPantsUpL", "armorHip",
      "armorKneeR", "armorKneeL",
      "armorCheekR", "armorCheekL", "armorLegL", "armorLegR", "armorShinL", "armorShinR", "armorTorso"
   };
   private static final String[] LEGGINGS_FLESH = {"vagina", "curvesL", "curvesR", "kneeL", "kneeR"};
   private static final String[] BOOTS_BONES = {
      "armorShoesL", "armorShoesR", "armorFootL", "armorFootR"
   };
   private static final String[] BOOTS_FLESH = {};
   /** Slime sits on a blob of herself, and only while the doggy scene is running. */
   private static final String[] SLIME_BLOB_BONES = {"bedSlime", "bedSlimeLayer"};

   private static final Set<String> KOBOLD_MAIN_BONES = Set.of(
      "colorSpots", "neck", "head", "snout", "midSectionR", "midSectionL", "innerCheekLR", "innerCheekRR",
      "gayL", "gayR", "legR", "legL", "shinL", "toesL", "kneeL", "curvesL", "shinR", "toesR", "kneeR",
      "curvesR", "sideL", "sideR", "hip", "torsoL", "torsoR", "armR", "lowerArmR", "ellbowR", "armL",
      "lowerArmL", "ellbowL", "hornUL", "hornUR", "tail", "tail2", "tail3", "tail4", "tail5", "hornDL2",
      "hornDR2", "hornDR3M", "hornDL3M", "frecklesAL1", "frecklesAL2", "frecklesAR1", "frecklesAR2",
      "frecklesHL1", "frecklesHL2", "frecklesHR1", "frecklesHR2"
   );
   private static final Set<String> KOBOLD_SECONDARY_BONES = Set.of(
      "boobR", "boobL", "frontNeck", "Rside", "Lside", "frontAndInside", "innerCheekLL", "innerCheekRL",
      "layer", "layer2", "down", "down2", "down3", "down4", "down5", "fuckhole", "hornDR3S", "hornDL3S",
      "assholeCoverUp", "assholeCoverUp2"
   );
   private static final Set<String> GOBLIN_SKIN_BONES = Set.of(
      "meatTorso", "meatCheekR", "meatCheekL", "meatFootR", "meatFootL", "meatShinR", "meatShinL",
      "meatLegL", "meatLegR", "nippleR", "nippleL", "preggy", "shoeL", "shoeR", "frontAndInside",
      "Lside", "Rside", "cheekR", "cheekL", "fuckhole", "head", "nose", "neck", "armL", "lowerArmL",
      "armR", "lowerArmR", "torso", "LegL", "LegR", "shinL", "shinR", "earL", "earR"
   );
   private static final Set<String> GOBLIN_HAIR_BONES = Set.of(
      "lashR", "lashL", "closedR", "closedL", "browL", "browR"
   );
   static final String[] ALEX_ARM_BONES = {
      "leftArmAlex", "leftLowerArmAlex", "rightArmAlex", "rightLowerArmAlex"
   };
   static final String[] STEVE_ARM_BONES = {
      "leftArmSteve", "leftLowerArmSteve", "rightArmSteve", "rightLowerArmSteve"
   };

   /** Bone whose world position feeds {@code GirlSceneCameraState} during {@code useBoyCam} scenes. */
   private String cameraAnchorBone;

   public GirlEntityRenderer(Context context, GirlGeoModel model) {
      super(context, model);
      this.shadowRadius = 0.45F;
      model.setRigListener(this);
      this.addRenderLayer(new GirlPaymentGeoLayer(context, this));
      this.addRenderLayer(new GirlWeaponGeoLayer(context, this));
      this.addRenderLayer(new GirlSteveGeoLayer(this));
   }

   @Override
   public boolean shouldRender(SceneGirlEntity entity, Frustum frustum, double camX, double camY, double camZ) {
      if (entity.shouldRenderPlayerTracked()) {
         return true;
      }
      return super.shouldRender(entity, frustum, camX, camY, camZ);
   }

   @Override
   public boolean shouldShowName(SceneGirlEntity entity, double distanceToCameraSq) {
      if (!entity.shouldShowName()) {
         return false;
      }

      if (entity.trackedScenePhase() != GirlScenePhase.IDLE || !entity.customActionId().isEmpty()) {
         return false;
      }

      AbstractClientPlayer player = Minecraft.getInstance().player;
      return player == null || !entity.isInvisibleTo(player);
   }

   @Override
   public void extractRenderState(SceneGirlEntity entity, EntityRenderState renderState, float partialTick) {
      super.extractRenderState(entity, renderState, partialTick);
      boolean facefuck = entity.trackedActiveAction().filter(action -> action == GirlSceneAction.FACEFUCK).isPresent();
      double offset = entity.nameplateYOffset() + (facefuck ? FACEFUCK_NAMEPLATE_Y_OFFSET : 0.0);
      if (offset != 0.0 && renderState.nameTagAttachment != null) {
         renderState.nameTagAttachment = renderState.nameTagAttachment.add(0.0, offset, 0.0);
      }
   }

   @Override
   protected void applyRotations(
      SceneGirlEntity animatable, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick, float nativeScale
   ) {
      if (animatable.hasActiveScene()) {
         GirlScenePhase yawPhase = animatable.trackedScenePhase();
         boolean settled = yawPhase != GirlScenePhase.APPROACH
            && yawPhase != GirlScenePhase.WALKING
            && yawPhase != GirlScenePhase.POSITIONING;
         if (settled) {
            rotationYaw = animatable.trackedSceneYaw();
         }
      }
      super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick, nativeScale);
   }

   @Override
   public void createVerticesOfQuad(
      GeoQuad quad, Matrix4f poseMatrix, Vector3f normal, VertexConsumer buffer,
      int packedLight, int packedOverlay, int color
   ) {
      String flatLitCharacter = this.animatable != null ? this.animatable.characterId() : "jenny";
      boolean procedurallyTinted = "kobold".equals(flatLitCharacter) || "goblin".equals(flatLitCharacter);
      if (!ShaderCompat.isShadersActive() && SexmodConfig.isFlatLitRenderingEnabled() && !procedurallyTinted) {
         normal = new Vector3f(0.0F, 1.0F, 0.0F);
      }
      super.createVerticesOfQuad(quad, poseMatrix, normal, buffer, packedLight, packedOverlay, color);
   }

   public void applyRigPass(SceneGirlEntity animatable, BakedGeoModel model, AnimationState<SceneGirlEntity> animationState) {
      GirlSceneAction action = animatable.trackedActiveAction().orElse(null);
      GirlScenePhase phase = animatable.trackedScenePhase();
      String character = animatable.characterId();

      applyPlayerBoneVisibility(model);
      applyPaymentBoneVisibility(model, animatable);
      applyArmorBoneVisibility(model, animatable);
      applySceneBodyScale(model, character, action);
      applyGirlScale(model, character);
      if (animatable instanceof com.nxrtweetg.sexmod.girls.allie.AllieEntity allie) {
         float allieScale = allie.getDismissScale(animationState.getPartialTick());
         if (allieScale < 1.0F) {
            bodyRoot(model).ifPresent(bone -> {
               bone.setScaleX(bone.getScaleX() * allieScale);
               bone.setScaleY(bone.getScaleY() * allieScale);
               bone.setScaleZ(bone.getScaleZ() * allieScale);
            });
         }
      }

      if (action == GirlSceneAction.FACEFUCK && phase == GirlScenePhase.ACTIVE) {
         applyFacefuckFacePose(model);
      }

      boolean blushActions = action == GirlSceneAction.KOBOLD_BLOWJOB || action == GirlSceneAction.MATING_PRESS;
      boolean blushActive = blushActions && (phase == GirlScenePhase.ACTIVE || phase == GirlScenePhase.CLIMAX);
      bone(model, "blush").ifPresent(b -> b.setPosZ(blushActive ? -1.0F : 0.0F));

      boolean actionUsesHeart = action == GirlSceneAction.BLOWJOB || action == GirlSceneAction.SITTING
         || action == GirlSceneAction.SITTING_ALT || action == GirlSceneAction.COWGIRL;
      if (!actionUsesHeart) {
         setBoneHidden(model, "heart", true);
         setBoneHidden(model, "heart2", true);
         setBoneHidden(model, "blush2", true);
      }

      applyBodySceneTune(model, animatable, action);
      applyHeadRotation(model, animatable, character, phase, animationState.getPartialTick());
      applySlimeRig(model, character, action);
      applyBeeRig(model, animatable, character);
      applyGoblinRig(model, animatable, character);
      applyGalathRig(model, animatable, character);
      applyManglelieRig(model, animatable, character);

      Minecraft mc = Minecraft.getInstance();
      boolean isLocalPartner = mc.player != null
         && animatable.trackedActivePlayer().map(uuid -> uuid.equals(mc.player.getUUID())).orElse(false);

      this.cameraAnchorBone = null;
      if (isLocalPartner && GirlSceneCameraController.usesBoyCam(animatable)) {
         if (bone(model, "boyCam").isPresent()) {
            this.cameraAnchorBone = "boyCam";
         } else if (bone(model, "Head2").isPresent()) {
            this.cameraAnchorBone = "Head2";
         }
      }
   }

   private static void applyPlayerBoneVisibility(BakedGeoModel model) {
      bone(model, "steve").ifPresent(b -> {
         b.setHidden(true);
         b.setChildrenHidden(true);
      });
   }

   private static void setBoneHidden(BakedGeoModel model, String name, boolean hidden) {
      bone(model, name).ifPresent(b -> {
         b.setHidden(hidden);
         b.setChildrenHidden(hidden);
      });
   }

   static void applyPartnerArmModel(BakedGeoModel model, boolean isSlim) {
      String hideLeft       = isSlim ? "leftArmSteve"      : "leftArmAlex";
      String hideLowerLeft  = isSlim ? "leftLowerArmSteve" : "leftLowerArmAlex";
      String hideRight      = isSlim ? "rightArmSteve"     : "rightArmAlex";
      String hideLowerRight = isSlim ? "rightLowerArmSteve": "rightLowerArmAlex";
      for (String name : new String[] {hideLeft, hideLowerLeft, hideRight, hideLowerRight}) {
         bone(model, name).ifPresent(b -> {
            b.setHidden(true);
            b.setChildrenHidden(true);
         });
      }
   }

   private static void applyHeadRotation(
      BakedGeoModel model, SceneGirlEntity animatable, String character, GirlScenePhase phase, float partialTick
   ) {
      if (phase == GirlScenePhase.IDLE || phase == GirlScenePhase.WALKING) {
         float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
         float bodyYaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot);
         float headYawTotal = Mth.rotLerp(partialTick, animatable.yHeadRotO, animatable.yHeadRot);
         float netHeadYaw = Mth.wrapDegrees(headYawTotal - bodyYaw);
         float headPitch = (float)Math.toRadians(Mth.clamp(-pitch, -85.0F, 85.0F));
         float headYaw = (float)Math.toRadians(Mth.clamp(-netHeadYaw, -85.0F, 85.0F));
         bone(model, "head").ifPresent(bone -> {
            bone.setRotX(bone.getRotX() + headPitch);
            bone.setRotY(bone.getRotY() + headYaw);
         });
         if ("hikari".equals(character) || "sora".equals(character)) {
            float hairCounterPitch = headPitch > 0.0F ? headPitch : headPitch * 0.5F;
            bone(model, "backHair").ifPresent(bone -> bone.setRotX(bone.getRotX() - hairCounterPitch));
         }
         bone(model, "Head2").ifPresent(bone -> {
            bone.setRotX(bone.getRotX() + headPitch);
            bone.setRotY(bone.getRotY() + headYaw);
         });
      }
   }

   private static void applySlimeRig(BakedGeoModel model, String character, GirlSceneAction action) {
      if (!"slime".equals(character)) {
         return;
      }

      boolean showBlob = action == GirlSceneAction.DOGGY;
      for (String name : SLIME_BLOB_BONES) {
         bone(model, name).ifPresent(bone -> {
            bone.setHidden(!showBlob);
            bone.setChildrenHidden(!showBlob);
         });
      }

      Optional<GeoBone> head = bone(model, "head");
      head.ifPresent(h -> bone(model, "hat").ifPresent(hat -> {
         hat.updateRotation(h.getRotX(), h.getRotY(), h.getRotZ());
         hat.setPosX(h.getPosX());
         hat.setPosY(h.getPosY());
         hat.setPosZ(h.getPosZ());
      }));
   }

   private static void applyBeeRig(BakedGeoModel model, SceneGirlEntity animatable, String character) {
      if (!"bee".equals(character) || !(animatable instanceof com.nxrtweetg.sexmod.girls.bee.BeeEntity bee)) {
         return;
      }

      boolean hasChest = bee.hasChest();
      bone(model, "chest").ifPresent(bone -> {
         bone.setHidden(!hasChest);
         bone.setChildrenHidden(!hasChest);
      });
   }

   private static void applyGoblinRig(BakedGeoModel model, SceneGirlEntity animatable, String character) {
      if (!"goblin".equals(character) || !(animatable instanceof com.nxrtweetg.sexmod.girls.goblin.GoblinEntity goblin)) {
         return;
      }
      int crown = goblin.crown();
      bone(model, "crown").ifPresent(bone -> {
         bone.setHidden(crown == 0);
         bone.setChildrenHidden(crown == 0);
      });

      int hairStyle = Math.floorMod(goblin.hairStyle(), 6);
      for (int i = 0; i < 6; i++) {
         boolean hide = i != hairStyle;
         bone(model, "hair" + i).ifPresent(bone -> {
            bone.setHidden(hide);
            bone.setChildrenHidden(hide);
         });
      }
   }

   private static void applyGalathRig(BakedGeoModel model, SceneGirlEntity animatable, String character) {
      if (!"galath".equals(character)) {
         return;
      }
      for (String name : new String[] {"coin", "pentagram", "futa", "futaCock", "futaBallLL", "futaBallLR"}) {
         bone(model, name).ifPresent(bone -> {
            bone.setHidden(true);
            bone.setChildrenHidden(true);
         });
      }

      int variant = modelVariantOf(animatable);
      boolean stripped = (variant == 0);
      setBoneHidden(model, "braBoobL", stripped);
      setBoneHidden(model, "braBoobR", stripped);
      setBoneHidden(model, "slip", stripped);
      setBoneHidden(model, "nippleL", !stripped);
      setBoneHidden(model, "nippleR", !stripped);
   }

   private static void applyManglelieRig(BakedGeoModel model, SceneGirlEntity animatable, String character) {
      if (!"manglelie".equals(character)) {
         return;
      }
      int variant = modelVariantOf(animatable);
      boolean hasSkirt = (variant != 0);

      for (String name : new String[] {"skirt", "sideLSkirt", "sideRSkirt", "cheekSkirtL", "cheekSkirtR"}) {
         setBoneHidden(model, name, !hasSkirt);
      }
      for (String name : new String[] {"sideLNoSkirt", "sideRNoSkirt", "cheekLBelowSkirt", "cheekRBelowSkirt"}) {
         setBoneHidden(model, name, hasSkirt);
      }
   }

   private static int modelVariantOf(SceneGirlEntity animatable) {
      int variant = animatable.trackedModelVariant();
      return variant != 0 && variant != 1 ? animatable.coreState().currentModel() : variant;
   }

   static void prepMatrixToBone(PoseStack poseStack, GeoBone targetBone) {
      Deque<GeoBone> chain = new ArrayDeque<>();
      for (GeoBone current = targetBone; current != null; current = current.getParent()) {
         chain.addFirst(current);
      }
      for (GeoBone bone : chain) {
         RenderUtil.prepMatrixForBone(poseStack, bone);
      }
   }

   /**
    * GeckoLib 4's {@code GeoEntityRenderer.actuallyRender} pushes its own pose around
    * {@code applyRotations}, living-entity scale and {@code translate(0, 0.01f, 0)} and pops them
    * before {@code GeoRenderer.defaultRender} calls {@code applyRenderLayers}. Restore
    * {@code this.modelRenderTranslations} (and its normal matrix) so partner, held items and payment
    * layers stay aligned with the rotated girl model.
    */
   @Override
   public void applyRenderLayers(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay, int renderColor
   ) {
      poseStack.pushPose();
      poseStack.last().pose().set(this.modelRenderTranslations);
      this.modelRenderTranslations.normal(poseStack.last().normal());
      try {
         super.applyRenderLayers(poseStack, animatable, model, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay, renderColor);
      } finally {
         poseStack.popPose();
      }
   }

   @Override
   public void renderRecursively(
      PoseStack poseStack, SceneGirlEntity animatable, GeoBone bone,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor
   ) {
      // Unwrap any parent bone's BoneColorVertexConsumer so its tint does not bleed into
      // untinted child bones (e.g. eye sclera/iris/details under head).
      VertexConsumer baseBuffer = checkAndRefreshBuffer(isReRender, BoneColorVertexConsumer.unwrap(buffer), bufferSource, renderType);
      VertexConsumer boneBuffer = baseBuffer;
      String character = animatable.characterId();
      if ("kobold".equals(character) || "goblin".equals(character)) {
         int boneColor = resolveCustomBoneColor(character, bone.getName(), animatable, renderColor);
         if (boneColor != renderColor) {
            boneBuffer = new BoneColorVertexConsumer(baseBuffer, boneColor);
         }
      }

      if (this.cameraAnchorBone != null && this.cameraAnchorBone.equals(bone.getName())) {
         poseStack.pushPose();
         RenderUtil.prepMatrixForBone(poseStack, bone);
         captureCameraAnchor(animatable, poseStack, bone);
         poseStack.popPose();
      }

      super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, boneBuffer, isReRender, partialTick, packedLight, packedOverlay, renderColor);
   }

   void captureCameraAnchor(SceneGirlEntity animatable, PoseStack poseStack, GeoBone bone) {
      if (this.cameraAnchorBone == null || !this.cameraAnchorBone.equals(bone.getName())) {
         return;
      }

      Matrix4f pose = poseStack.last().pose();
      Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
      Vector4f localPivot = new Vector4f(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F, 1.0F);
      Vector4f worldPivot = pose.transform(localPivot, new Vector4f());
      Vec3 worldPos = new Vec3(
         camPos.x + worldPivot.x(), camPos.y + worldPivot.y(), camPos.z + worldPivot.z()
      );
      GirlSceneCameraState.updateBoyCamPos(animatable.getId(), worldPos);
   }

   private static int resolveCustomBoneColor(String character, String boneName, SceneGirlEntity animatable, int defaultColor) {
      if ("kobold".equals(character) && animatable instanceof com.nxrtweetg.sexmod.girls.kobold.KoboldEntity kobold) {
         return resolveKoboldBoneColor(boneName, kobold, defaultColor);
      }
      if ("goblin".equals(character) && animatable instanceof com.nxrtweetg.sexmod.girls.goblin.GoblinEntity goblin) {
         return resolveGoblinBoneColor(boneName, goblin, defaultColor);
      }
      return defaultColor;
   }

   private static int resolveKoboldBoneColor(String boneName, com.nxrtweetg.sexmod.girls.kobold.KoboldEntity kobold, int defaultColor) {
      int tribeIdx = kobold.tribeColorIndex();
      KoboldColors.TribeColor tribe = KoboldColors.TribeColor.byId(tribeIdx);

      if (KOBOLD_MAIN_BONES.contains(boneName)) {
         return tribe.mainArgb();
      }
      if (KOBOLD_SECONDARY_BONES.contains(boneName)) {
         return tribe.secondaryArgb();
      }
      if ("irisR".equals(boneName) || "irisL".equals(boneName)) {
         return kobold.eyeColorArgb();
      }
      return 0xFFFFFFFF;
   }

   private static int resolveGoblinBoneColor(String boneName, com.nxrtweetg.sexmod.girls.goblin.GoblinEntity goblin, int defaultColor) {
      if (boneName.contains("band")) {
         return 0xFFFFFFFF;
      }
      if (boneName.contains("eyeColor") || boneName.contains("eyeColor2")) {
         return GoblinColors.EyeColor.byId(goblin.eyeColorIndex()).argb();
      }
      if (boneName.contains("hair") || GOBLIN_HAIR_BONES.contains(boneName)) {
         return GoblinColors.HairColor.byId(goblin.hairColorIndex()).argb();
      }
      if (boneName.contains("variant") || boneName.contains("boob") || GOBLIN_SKIN_BONES.contains(boneName)) {
         return GoblinColors.SkinColor.byId(goblin.skinColorIndex()).argb();
      }
      return defaultColor;
   }

   private static void applyPaymentBoneVisibility(BakedGeoModel model, SceneGirlEntity animatable) {
      int amount = animatable.trackedPaymentAmount();
      GirlScenePhase phase = animatable.trackedScenePhase();
      boolean visible = amount > 0 && phase == GirlScenePhase.PAYMENT;
      bone(model, "items").ifPresent(bone -> {
         bone.setHidden(!visible);
         bone.setChildrenHidden(!visible);
      });

      for (var paymentItem : com.nxrtweetg.sexmod.girls.state.GirlPaymentItem.values()) {
         String prefix = paymentItem.name().toLowerCase();

         for (int i = 1; i <= 3; i++) {
            setBoneHidden(model, prefix + i, true);
         }
      }
   }

   private static void applyArmorBoneVisibility(BakedGeoModel model, SceneGirlEntity animatable) {
      applyArmorSlot(model, GirlArmorMaterial.indexFor(animatable.getItemBySlot(EquipmentSlot.HEAD)), HELMET_BONES, HELMET_FLESH);
      applyArmorSlot(model, GirlArmorMaterial.indexFor(animatable.getItemBySlot(EquipmentSlot.CHEST)), CHESTPLATE_BONES, CHESTPLATE_FLESH);
      applyArmorSlot(model, GirlArmorMaterial.indexFor(animatable.getItemBySlot(EquipmentSlot.LEGS)), LEGGINGS_BONES, LEGGINGS_FLESH);
      applyArmorSlot(model, GirlArmorMaterial.indexFor(animatable.getItemBySlot(EquipmentSlot.FEET)), BOOTS_BONES, BOOTS_FLESH);
   }

   private static void applyArmorSlot(
      BakedGeoModel model, int materialIndex, String[] armorBones, String[] fleshBones
   ) {
      GirlArmorMaterial[] materials = GirlArmorMaterial.values();
      boolean armorDrawn = false;

      for (String boneName : armorBones) {
         for (int i = 0; i < materials.length; i++) {
            boolean hidden = i != materialIndex;
            String variant = boneName + "_" + materials[i].suffix();
            if (!hidden && bone(model, variant).isPresent()) {
               armorDrawn = true;
            }

            setBoneHidden(model, variant, hidden);
         }

         boolean slotEmpty = materialIndex < 0;
         setBoneHidden(model, boneName, slotEmpty);
      }

      for (String boneName : fleshBones) {
         boolean covered = armorDrawn;
         bone(model, boneName).ifPresent(bone -> bone.setHidden(covered));
      }
   }

   private static void applyFacefuckFacePose(BakedGeoModel model) {
      bone(model, "closedL").ifPresent(b -> b.setPosZ(-1.0F));
      bone(model, "openL").ifPresent(b -> b.setPosZ(1.0F));
      bone(model, "closedR").ifPresent(b -> b.setPosZ(-1.0F));
      bone(model, "openR").ifPresent(b -> b.setPosZ(1.0F));
      bone(model, "eyeLashL").ifPresent(b -> {
         b.setPosX(0.1F);
         b.setPosY(-0.125F);
         b.setPosZ(0.0F);
         b.setScaleY(FACEFUCK_EYELASH_SCALE_Y);
      });
      bone(model, "eyeLashR").ifPresent(b -> {
         b.setPosX(0.0F);
         b.setPosY(-0.32F);
         b.setPosZ(0.0F);
         b.setScaleY(FACEFUCK_EYELASH_SCALE_Y);
      });
      bone(model, "browL").ifPresent(b -> {
         b.setRotZ(FACEFUCK_BROW_L_ROT_Z);
         b.setPosX(0.1F);
         b.setPosY(-0.125F);
      });
      bone(model, "browR").ifPresent(b -> {
         b.setRotZ(FACEFUCK_BROW_R_ROT_Z);
         b.setPosX(-0.025F);
         b.setPosY(-0.05F);
      });
   }

   private static void applySceneBodyScale(BakedGeoModel model, String character, GirlSceneAction action) {
      float breastScale = (float)GirlSceneBodyConfig.breastScale(character, action);
      float bootyScale = (float)GirlSceneBodyConfig.bootyScale(character, action);

      bone(model, "boobs").ifPresent(b -> scaleBone(b, breastScale));
      bone(model, "booty").ifPresent(b -> scaleBone(b, bootyScale));
   }

   private static void applyGirlScale(BakedGeoModel model, String character) {
      float scale = SexmodConfig.getGirlScale(character);
      if (scale != 1.0F) {
         bodyRoot(model).ifPresent(bone -> {
            bone.setScaleX(bone.getScaleX() * scale);
            bone.setScaleY(bone.getScaleY() * scale);
            bone.setScaleZ(bone.getScaleZ() * scale);
         });
         bone(model, "items").ifPresent(bone -> {
            bone.setPosX(bone.getPosX() * scale);
            bone.setPosY(bone.getPosY() * scale);
            bone.setPosZ(bone.getPosZ() * scale);
         });
      }
   }

   private static Optional<GeoBone> bodyRoot(BakedGeoModel model) {
      Optional<GeoBone> body = bone(model, "body");
      return body.isPresent() ? body : bone(model, "dd");
   }

   private static Optional<GeoBone> bone(BakedGeoModel model, String name) {
      return model.getBone(name);
   }

   private static void scaleBone(GeoBone bone, float scale) {
      bone.setScaleX(scale);
      bone.setScaleY(scale);
      bone.setScaleZ(scale);
   }

   private static void applyBodySceneTune(BakedGeoModel model, SceneGirlEntity animatable, GirlSceneAction action) {
      if (action != null) {
         double side = animatable.trackedSceneTuneSide();
         if (action == GirlSceneAction.KOBOLD_BLOWJOB) {
            side += animatable.koboldBlowjobVisualSideOffset();
         }

         double vertical = animatable.trackedSceneTuneVertical();
         double forward = animatable.trackedSceneTuneForward();
         float sideOffset = (float)side;
         bodyRoot(model).ifPresent(bone -> {
            bone.setPosX(bone.getPosX() + sideOffset);
            bone.setPosY(bone.getPosY() + (float)vertical);
            bone.setPosZ(bone.getPosZ() + (float)forward);
         });
      }
   }

   static net.minecraft.world.item.ItemStack mainHandFor(SceneGirlEntity girl) {
      if (girl.resolvedActivity() == com.nxrtweetg.sexmod.girls.state.GirlActivity.WORKING) {
         net.minecraft.world.item.ItemStack work = girl.trackedWorkItem();
         if (!work.isEmpty()) {
            return work;
         }
      }
      if (girl.resolvedActivity() == com.nxrtweetg.sexmod.girls.state.GirlActivity.COMBAT_BOW) {
         return net.minecraft.world.item.ItemStack.EMPTY;
      }
      return girl.getItemBySlot(EquipmentSlot.MAINHAND);
   }
}
