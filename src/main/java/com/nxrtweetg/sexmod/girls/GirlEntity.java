package com.nxrtweetg.sexmod.girls;

import com.nxrtweetg.sexmod.girls.ai.combat.ThreatAssessor;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiBrain;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiBrainGoal;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlBodyRotationControl;
import com.nxrtweetg.sexmod.girls.ai.look.GirlHumanLookControl;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlJumpControl;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentMenuProvider;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentSlot;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import com.nxrtweetg.sexmod.girls.state.GirlAnimationParameter;
import com.nxrtweetg.sexmod.girls.state.GirlCoreState;
import com.nxrtweetg.sexmod.girls.state.GirlFollowUpAction;
import com.nxrtweetg.sexmod.girls.state.GirlPaymentItem;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public abstract class GirlEntity extends PathfinderMob implements ContainerUser {
   private static final double DEFAULT_WALK_SPEED = 0.35;
   private static final net.minecraft.resources.Identifier CRIT_MODIFIER_ID = net.minecraft.resources.Identifier.fromNamespaceAndPath("sexmod", "jump_crit_bonus");
   private static final net.minecraft.world.entity.ai.attributes.AttributeModifier CRIT_MODIFIER =
      new net.minecraft.world.entity.ai.attributes.AttributeModifier(
         CRIT_MODIFIER_ID, 0.5, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
      );
   private static final EntityDataAccessor<String> TRACKED_ACTIVITY = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Integer> TRACKED_ATTACK_VARIANT = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.INT);
   /** The menu hides "follow me" or "stop follow me" depending on this, so the client needs it too. */
   private static final EntityDataAccessor<Boolean> TRACKED_HAS_MASTER = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.BOOLEAN);
   /**
    * Who that master is. The flag above only answers "does she have one", which was enough while the
    * menu was the only consumer; a kobold prices her scenes free for her own master and writes his
    * tribe on her name plate, and both of those are drawn client-side.
    */
   private static final EntityDataAccessor<Optional<UUID>> TRACKED_MASTER = SynchedEntityData.defineId(
      GirlEntity.class, ModDataSerializers.OPTIONAL_UUID
   );
   private static final EntityDataAccessor<Optional<UUID>> TRACKED_OWNER = SynchedEntityData.defineId(
      GirlEntity.class, ModDataSerializers.OPTIONAL_UUID
   );
   private static final EntityDataAccessor<String> TRACKED_OWNER_NAME = SynchedEntityData.defineId(
      GirlEntity.class, EntityDataSerializers.STRING
   );
   private static final EntityDataAccessor<Boolean> TRACKED_TAMED_BY_LASSO = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> TRACKED_STAYING_AT_HOME = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> TRACKED_ASSIGNED_HOME = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<ItemStack> TRACKED_WORK_ITEM = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.ITEM_STACK);
   private static final EntityDataAccessor<Float> TRACKED_HUNGER = SynchedEntityData.defineId(GirlEntity.class, EntityDataSerializers.FLOAT);

   private final GirlCoreState coreState = new GirlCoreState();
   private final SimpleContainer equipment = new SimpleContainer(GirlEquipmentSlot.Kind.COUNT);
   private final GirlAiBrain aiBrain;
   private GirlActivity activity = GirlActivity.NONE;
   private boolean tamedByLasso;
   private boolean stayingAtHome;
   private String assignedHomeName = "";
   private boolean returningToLasso;
   private int critHitCount;
   private int lastSwingTick = -100;

   protected GirlEntity(EntityType<? extends PathfinderMob> entityType, Level world) {
      super(entityType, world);
      this.coreState.setWalkSpeed(0.35);
      this.aiBrain = new GirlAiBrain(this);
      this.lookControl = new GirlHumanLookControl(this);
      this.moveControl = new GirlMoveControl(this);
      this.jumpControl = new GirlJumpControl(this);
   }

   @Override
   protected BodyRotationControl createBodyControl() {
      return new GirlBodyRotationControl(this);
   }

   @Override
   protected void defineSynchedData(Builder builder) {
      super.defineSynchedData(builder);
      builder.define(TRACKED_ACTIVITY, GirlActivity.NONE.id());
      builder.define(TRACKED_ATTACK_VARIANT, 0);
      builder.define(TRACKED_HAS_MASTER, false);
      builder.define(TRACKED_MASTER, Optional.empty());
      builder.define(TRACKED_OWNER, Optional.empty());
      builder.define(TRACKED_OWNER_NAME, "");
      builder.define(TRACKED_TAMED_BY_LASSO, false);
      builder.define(TRACKED_STAYING_AT_HOME, false);
      builder.define(TRACKED_ASSIGNED_HOME, "");
      builder.define(TRACKED_WORK_ITEM, ItemStack.EMPTY);
      builder.define(TRACKED_HUNGER, com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext.MAX_HUNGER);
   }

   public float trackedHunger() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_HUNGER) : this.aiBrain.context().hunger();
   }

   /** True while she holds a food item visibly in her hand during an eat task. */
   public boolean isVisualEating() {
      return this.aiBrain.context().isVisualEating();
   }

   /**
    * Companions are not shoved around by water currents. Flowing water used to push them out of
    * water columns and off waterfall climbs; their own swim steering is authoritative instead.
    */
   @Override
   public boolean isPushedByFluid() {
      return false;
   }

   public SimpleContainer equipmentContainer() {
      return this.equipment;
   }

   public SimpleContainer backpackContainer() {
      return this.aiBrain.inventory().backpack();
   }

   public GirlAiBrain aiBrain() {
      return this.aiBrain;
   }

   /**
    * Executes an immediate ground jump bypassing vanilla's 10-tick mob {@code noJumpDelay},
    * allowing reliable player-like parkour takeoffs at pit and lava edges.
    */
   public boolean performImmediateJump() {
      if (!this.onGround()) {
         return false;
      }
      this.jumpFromGround();
      return true;
   }

   @Override
   public boolean swing(net.minecraft.world.InteractionHand hand, net.minecraft.world.item.component.SwingAnimation swingAnimation, boolean sendToClients) {
      boolean swung = super.swing(hand, swingAnimation, sendToClients);
      if (swung) {
         this.lastSwingTick = this.tickCount;
      }
      return swung;
   }

   public int lastSwingTick() {
      return this.lastSwingTick;
   }

   public int ticksSinceLastSwing() {
      return this.tickCount - this.lastSwingTick;
   }

   public ItemStack trackedWorkItem() {
      return this.entityData.get(TRACKED_WORK_ITEM);
   }

   public void setWorkItem(ItemStack stack) {
      this.entityData.set(TRACKED_WORK_ITEM, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
   }

   @Override
   public boolean hasContainerOpen(ContainerOpenersCounter counter, BlockPos pos) {
      return this.aiBrain != null
         && pos.equals(this.aiBrain.context().activeWorldTarget())
         && this.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 16.0;
   }

   @Override
   public double getContainerInteractionRange() {
      return 4.5;
   }

   /**
    * Projects the six typed equipment slots onto the vanilla ones. This one override is what makes
    * the equipment actually mean something: vanilla then handles armour value, enchantments,
    * {@code doHurtTarget} damage and the equipment sync packet on its own.
    */
   @Override
   public ItemStack getItemBySlot(EquipmentSlot slot) {
      GirlEquipmentSlot.Kind kind = kindForVanillaSlot(slot);
      return kind == null ? ItemStack.EMPTY : this.equipment.getItem(kind.ordinal());
   }

   @Override
   public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
      GirlEquipmentSlot.Kind kind = kindForVanillaSlot(slot);
      if (kind == null) {
         super.setItemSlot(slot, stack);
      } else {
         this.equipment.setItem(kind.ordinal(), stack);
      }
   }

   private static GirlEquipmentSlot.Kind kindForVanillaSlot(EquipmentSlot slot) {
      return switch (slot) {
         case MAINHAND -> GirlEquipmentSlot.Kind.WEAPON;
         case OFFHAND -> GirlEquipmentSlot.Kind.BOW;
         case HEAD -> GirlEquipmentSlot.Kind.HELMET;
         case CHEST -> GirlEquipmentSlot.Kind.CHESTPLATE;
         case LEGS -> GirlEquipmentSlot.Kind.LEGGINGS;
         case FEET -> GirlEquipmentSlot.Kind.BOOTS;
         default -> null;
      };
   }

   /**
    * Her gear is the player's, kept in the container and dropped whole on death. Vanilla's per-slot
    * drop roll would otherwise duplicate it, since it reads through the projection above.
    */
   @Override
   protected void dropCustomDeathLoot(ServerLevel world, DamageSource source, boolean hitByPlayer) {
      for (int slot = 0; slot < this.equipment.getContainerSize(); slot++) {
         ItemStack stack = this.equipment.removeItemNoUpdate(slot);
         if (!stack.isEmpty()) {
            this.spawnAtLocation(world, stack);
         }
      }
      SimpleContainer backpack = this.backpackContainer();
      for (int slot = 0; slot < backpack.getContainerSize(); slot++) {
         ItemStack stack = backpack.removeItemNoUpdate(slot);
         if (!stack.isEmpty()) {
            this.spawnAtLocation(world, stack);
         }
      }
   }

   /** Nothing may shove items into the typed slots past the screen's filters. */
   @Override
   protected boolean canDispenserEquipIntoSlot(EquipmentSlot slot) {
      return false;
   }

   @Override
   public boolean canHoldItem(ItemStack stack) {
      return false;
   }

   public GirlActivity activity() {
      return this.activity;
   }

   /** Client-side readers get the synced value; the server keeps the field authoritative. */
   public GirlActivity resolvedActivity() {
      return this.level().isClientSide() ? GirlActivity.fromId(this.entityData.get(TRACKED_ACTIVITY)) : this.activity;
   }

   /** Scenes always win: nothing may drive her into a combat or pearl state mid-scene. */
   public void setActivity(GirlActivity next) {
      if (next != GirlActivity.NONE && this.hasActiveScene()) {
         return;
      }

      this.activity = next;
      this.entityData.set(TRACKED_ACTIVITY, next.id());
   }

   public int attackVariant() {
      return this.entityData.get(TRACKED_ATTACK_VARIANT);
   }

   public void cycleAttackVariant() {
      this.entityData.set(TRACKED_ATTACK_VARIANT, (this.attackVariant() + 1) % 3);
   }

   /** Leaving the downed state must never be blocked, or she stays invulnerable forever. */
   public void reviveFromDowned() {
      this.activity = GirlActivity.NONE;
      this.entityData.set(TRACKED_ACTIVITY, GirlActivity.NONE.id());
   }

   public boolean isDowned() {
      return this.activity == GirlActivity.DOWNED;
   }

   /**
    * Whether a scene owns the entity. Overridden by SceneGirlEntity, which additionally tracks a phase
    * and an action of its own; the base class only knows about the interaction owner.
    */
   public boolean hasActiveScene() {
      return this.hasActiveInteraction();
   }

   /** Opens the equipment screen; strictly owner-only when bound. */
   public void openEquipmentScreen(ServerPlayer player) {
      if (this.hasOwner() && !this.isOwner(player)) {
         com.nxrtweetg.sexmod.network.CompanionNotify.toastKey(
            player, this, "toast.sexmod.not_owner", this.ownerName(),
            com.nxrtweetg.sexmod.network.CompanionToastPayload.KIND_WARN
         );
         return;
      }
      player.openMenu(new GirlEquipmentMenuProvider(this));
   }

   /**
    * The translation key a companion command answers with. Jenny's lines are the shared default because
    * the original hardcoded them in its GUI; a character who has her own voice - the bee only reacts, she
    * does not speak - overrides this and keeps the same five suffixes.
    */
   public String commandDialogueKey(String suffix) {
      return "jenny.dialogue." + suffix;
   }

   public static AttributeSupplier.Builder createGirlAttributes() {
      return LivingEntity.createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 15.0)
         .add(Attributes.FOLLOW_RANGE, 30.0)
         .add(Attributes.MOVEMENT_SPEED, 0.5)
         .add(Attributes.ATTACK_DAMAGE, 1.0)
         .add(Attributes.ATTACK_SPEED, 4.0);
   }

   /**
    * The bee's own stat line ({@code fz.func_110147_ax}): frailer, slower on foot, quick in the air and
    * with half the notice range. Built from scratch rather than layered over
    * {@link #createGirlAttributes()}, because the builder collects into an immutable map and a repeated
    * attribute would blow up at build time instead of overriding.
    */
   public static AttributeSupplier.Builder createBeeAttributes() {
      return LivingEntity.createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 12.0)
         .add(Attributes.FOLLOW_RANGE, 16.0)
         .add(Attributes.MOVEMENT_SPEED, 0.2)
         .add(Attributes.FLYING_SPEED, 0.4)
         .add(Attributes.ATTACK_DAMAGE, 1.0)
         .add(Attributes.ATTACK_SPEED, 4.0);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this) {
         @Override
         public boolean canUse() {
            return !GirlEntity.this.aiBrain.routeExecutor().isWaterNavControlled() && super.canUse();
         }
      });
      this.goalSelector.addGoal(1, new GirlGoHomeGoal(this));
      this.goalSelector.addGoal(2, new GirlAiBrainGoal(this));

      this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
      this.targetSelector.addGoal(2, new GirlMasterHurtTargetGoal(this));
      this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false, this::isValidCombatTarget));
   }

   @Override
   protected void customServerAiStep(ServerLevel level) {
      super.customServerAiStep(level);
      this.aiBrain.tickGazeServer();
   }

   /**
    * The original also required the target to be near the master, so a bodyguard does not wander off
    * after something she merely noticed (g_class338: within 20 of herself, within 15 of the master).
    * Also consults {@link ThreatAssessor} so companions do not blindly aggro crowds or fight at low HP.
    */
   private boolean isValidCombatTarget(LivingEntity candidate, ServerLevel world) {
      if (candidate instanceof GirlEntity || this.hasActiveScene() || this.isDowned()) {
         return false;
      }
      if (candidate instanceof Creeper creeper && this.distanceToSqr(creeper) > 10.0 * 10.0 && creeper.getTarget() == null) {
         return false;
      }

      if (this.distanceToSqr(candidate) > 20.0 * 20.0) {
         return false;
      }

      Player master = this.master();
      if (master != null && candidate.distanceToSqr(master) >= 15.0 * 15.0) {
         return false;
      }

      return ThreatAssessor.isSafeToAcquireTarget(this, candidate);
   }

   public Player master() {
      return this.coreState.hasMaster() ? this.level().getPlayerByUUID(this.coreState.masterId()) : null;
   }

   /** The follow/home commands from the girl menu; permanently keeps {@code ownerId} intact. */
   public void startFollowing(Player player) {
      if (player == null) {
         return;
      }
      if (!this.coreState.hasOwner()) {
         this.bindOwner(player.getUUID(), player.getName().getString());
      }
      this.coreState.setMasterId(player.getUUID());
      this.coreState.setGoingHome(false);
      this.syncHasMaster();
   }

   /** Stops following WITHOUT unbinding permanent ownership. */
   public void stopFollowing() {
      this.coreState.setMasterId(null);
      this.syncHasMaster();
   }

   public void sendHome() {
      this.coreState.setMasterId(null);
      this.coreState.setGoingHome(this.coreState.homePos() != null);
      this.syncHasMaster();
   }

   public void bindOwner(UUID ownerId, String ownerName) {
      this.coreState.setOwnerId(ownerId);
      this.coreState.setOwnerName(ownerName != null ? ownerName : "");
      this.syncOwner();
   }

   public boolean hasOwner() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_OWNER).isPresent() : this.coreState.hasOwner();
   }

   public UUID ownerId() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_OWNER).orElse(null) : this.coreState.ownerId();
   }

   public String ownerName() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_OWNER_NAME) : this.coreState.ownerName();
   }

   public Optional<UUID> trackedOwnerId() {
      return this.entityData.get(TRACKED_OWNER);
   }

   public String trackedOwnerName() {
      return this.entityData.get(TRACKED_OWNER_NAME);
   }

   public boolean isOwner(Player player) {
      if (player == null) {
         return false;
      }
      UUID oid = this.ownerId();
      return oid != null && player.getUUID().equals(oid);
   }

   public void setHomeHere() {
      this.coreState.setHomePos(this.blockPosition());
      this.coreState.setGoingHome(false);
   }

   private void syncHasMaster() {
      this.entityData.set(TRACKED_HAS_MASTER, this.coreState.hasMaster());
      this.entityData.set(TRACKED_MASTER, Optional.ofNullable(this.coreState.masterId()));
   }

   private void syncOwner() {
      this.entityData.set(TRACKED_OWNER, Optional.ofNullable(this.coreState.ownerId()));
      this.entityData.set(TRACKED_OWNER_NAME, this.coreState.ownerName());
   }

   public boolean trackedHasMaster() {
      return this.entityData.get(TRACKED_HAS_MASTER);
   }

   /** Her master's id as the client sees it; empty when she has none. */
   public Optional<UUID> trackedMasterId() {
      return this.entityData.get(TRACKED_MASTER);
   }

   /** Answerable on either side, which the price table, menu toggle, and name plate all need. */
   public boolean isMasterOf(Player player) {
      if (player == null) {
         return false;
      }
      if (this.level().isClientSide()) {
         return this.trackedMasterId().filter(player.getUUID()::equals).isPresent();
      }
      return this.coreState.hasMaster() && player.getUUID().equals(this.coreState.masterId());
   }

   /**
    * Whether this girl features companion command buttons (follow, home, inventory) in her GUI
    * (corresponding to donor m_class414.k). Companions return true, wild/boss girls return false.
    */
   public boolean hasCompanionCommands() {
      return true;
   }

   public boolean isTamedByLasso() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_TAMED_BY_LASSO) : this.tamedByLasso;
   }

   public void setTamedByLasso(boolean tamed) {
      this.tamedByLasso = tamed;
      this.entityData.set(TRACKED_TAMED_BY_LASSO, tamed);
   }

   public boolean isStayingAtHome() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_STAYING_AT_HOME) : this.stayingAtHome;
   }

   public void setStayingAtHome(boolean staying) {
      this.stayingAtHome = staying;
      this.entityData.set(TRACKED_STAYING_AT_HOME, staying);
   }

   public String assignedHomeName() {
      return this.level().isClientSide() ? this.entityData.get(TRACKED_ASSIGNED_HOME) : this.assignedHomeName;
   }

   public void setAssignedHomeName(String name) {
      this.assignedHomeName = name != null ? name : "";
      this.entityData.set(TRACKED_ASSIGNED_HOME, this.assignedHomeName);
   }


   @Override
   protected void addAdditionalSaveData(ValueOutput output) {
      super.addAdditionalSaveData(output);
      output.putInt("CurrentModel", this.coreState.currentModel());
      output.putString("GirlName", this.coreState.girlName());
      output.putBoolean("ShouldBeAtTarget", this.coreState.shouldBeAtTarget());
      output.putBoolean("ShouldBeAtTargetYaw", this.coreState.shouldBeAtTargetYaw());
      output.putBoolean("ShouldGetDamage", this.coreState.shouldGetDamage());
      output.putBoolean("PlayerIsInPosition", this.coreState.playerIsInPosition());
      output.putBoolean("PlayerIsThrusting", this.coreState.playerIsThrusting());
      output.putBoolean("PlayerIsCumming", this.coreState.playerIsCumming());
      output.putBoolean("IsForPreloading", this.coreState.isForPreloading());
      output.putDouble("WalkSpeed", this.coreState.walkSpeed());
      output.putFloat("TargetYaw", this.coreState.targetYaw());
      output.putFloat("PlayerYaw", this.coreState.playerYaw());
      output.putInt("PaymentItemsAmount", this.coreState.paymentItemsAmount());
      output.putString("PaymentItem", this.coreState.paymentItem().name());
      output.putString("FollowUpAction", this.coreState.followUpAction().name());
      output.storeNullable("ActivePlayerId", UUIDUtil.CODEC, this.coreState.activePlayerId());
      output.storeNullable("MasterId", UUIDUtil.CODEC, this.coreState.masterId());
      output.storeNullable("OwnerId", UUIDUtil.CODEC, this.coreState.ownerId());
      output.putString("OwnerName", this.coreState.ownerName());
      output.storeNullable("HomePos", BlockPos.CODEC, this.coreState.homePos());
      output.putBoolean("GoingHome", this.coreState.isGoingHome());
      output.putBoolean("TamedByLasso", this.tamedByLasso);
      output.putBoolean("StayingAtHome", this.stayingAtHome);
      output.putString("AssignedHomeName", this.assignedHomeName);
      output.putString("Activity", this.activity.id());

      ValueOutput equipmentOutput = output.child("Equipment");

      for (int slot = 0; slot < this.equipment.getContainerSize(); slot++) {
         ItemStack stack = this.equipment.getItem(slot);
         if (!stack.isEmpty()) {
            // stored per slot index: the slots are typed, so their order must survive a reload
            equipmentOutput.store(String.valueOf(slot), ItemStack.CODEC, stack);
         }
      }

      ValueOutput backpackOutput = output.child("Backpack");
      SimpleContainer backpack = this.backpackContainer();
      for (int slot = 0; slot < backpack.getContainerSize(); slot++) {
         ItemStack stack = backpack.getItem(slot);
         if (!stack.isEmpty()) {
            backpackOutput.store(String.valueOf(slot), ItemStack.CODEC, stack);
         }
      }

      this.aiBrain.context().save(output);

      ValueOutput animationOutput = output.child("AnimationState");

      for (Entry<GirlAnimationParameter, Boolean> entry : this.coreState.animationState().snapshot().entrySet()) {
         animationOutput.putBoolean(entry.getKey().name(), entry.getValue());
      }
   }

   @Override
   protected void readAdditionalSaveData(ValueInput input) {
      super.readAdditionalSaveData(input);
      this.coreState.setCurrentModel(input.getIntOr("CurrentModel", this.coreState.currentModel()));
      input.getString("GirlName").ifPresent(this.coreState::setGirlName);
      this.coreState.setShouldBeAtTarget(input.getBooleanOr("ShouldBeAtTarget", false));
      this.coreState.setShouldBeAtTargetYaw(input.getBooleanOr("ShouldBeAtTargetYaw", false));
      this.coreState.setShouldGetDamage(input.getBooleanOr("ShouldGetDamage", true));
      this.coreState.setPlayerIsInPosition(input.getBooleanOr("PlayerIsInPosition", false));
      this.coreState.setPlayerIsThrusting(input.getBooleanOr("PlayerIsThrusting", false));
      this.coreState.setPlayerIsCumming(input.getBooleanOr("PlayerIsCumming", false));
      this.coreState.setForPreloading(input.getBooleanOr("IsForPreloading", false));
      this.coreState.setWalkSpeed(input.getDoubleOr("WalkSpeed", DEFAULT_WALK_SPEED));
      this.coreState.setTargetYaw(input.getFloatOr("TargetYaw", 0.0F));
      this.coreState.setPlayerYaw(input.getFloatOr("PlayerYaw", 0.0F));
      this.coreState.setPaymentItemsAmount(input.getIntOr("PaymentItemsAmount", 0));
      input.getString("PaymentItem").ifPresent(name -> this.coreState.setPaymentItem(GirlPaymentItem.valueOf(name)));
      input.getString("FollowUpAction").ifPresent(name -> this.coreState.setFollowUpAction(GirlFollowUpAction.valueOf(name)));
      this.coreState.setActivePlayerId(input.read("ActivePlayerId", UUIDUtil.CODEC).orElse(null));
      this.coreState.setMasterId(input.read("MasterId", UUIDUtil.CODEC).orElse(null));
      UUID loadedOwner = input.read("OwnerId", UUIDUtil.CODEC).orElse(null);
      if (loadedOwner == null && this.coreState.masterId() != null) {
         // Migrate legacy saves where only MasterId existed
         loadedOwner = this.coreState.masterId();
      }
      this.coreState.setOwnerId(loadedOwner);
      this.coreState.setOwnerName(input.getStringOr("OwnerName", ""));
      this.syncHasMaster();
      this.syncOwner();
      this.coreState.setHomePos(input.read("HomePos", BlockPos.CODEC).orElse(null));
      this.coreState.setGoingHome(input.getBooleanOr("GoingHome", false));
      this.setTamedByLasso(input.getBooleanOr("TamedByLasso", false));
      this.setStayingAtHome(input.getBooleanOr("StayingAtHome", false));
      this.setAssignedHomeName(input.getStringOr("AssignedHomeName", ""));
      // A pearl throw cannot be resumed across a reload, so it never survives one. Assigned directly:
      // setActivity refuses anything but NONE while a scene is loaded, which would drop a saved
      // DOWNED state and leave her standing at 1 HP.
      GirlActivity loadedActivity = GirlActivity.fromId(input.getStringOr("Activity", GirlActivity.NONE.id()));
      this.activity = loadedActivity == GirlActivity.PEARL ? GirlActivity.NONE : loadedActivity;
      this.entityData.set(TRACKED_ACTIVITY, this.activity.id());
      this.equipment.clearContent();
      ValueInput equipmentInput = input.childOrEmpty("Equipment");

      for (int slot = 0; slot < this.equipment.getContainerSize(); slot++) {
         int index = slot;
         equipmentInput.read(String.valueOf(slot), ItemStack.CODEC).ifPresent(stack -> this.equipment.setItem(index, stack));
      }

      SimpleContainer backpack = this.backpackContainer();
      backpack.clearContent();
      ValueInput backpackInput = input.childOrEmpty("Backpack");
      for (int slot = 0; slot < GirlInventoryManager.BACKPACK_SIZE; slot++) {
         int index = slot;
         backpackInput.read(String.valueOf(slot), ItemStack.CODEC).ifPresent(stack -> backpack.setItem(index, stack));
      }

      this.aiBrain.context().load(input);

      ValueInput animationInput = input.childOrEmpty("AnimationState");

      for (GirlAnimationParameter girlanimationparameter : GirlAnimationParameter.values()) {
         this.coreState
            .animationState()
            .set(
               girlanimationparameter,
               animationInput.getBooleanOr(girlanimationparameter.name(), this.coreState.animationState().get(girlanimationparameter))
            );
      }
   }

   public boolean removeWhenFarAway(double distanceSquared) {
      return false;
   }

   public boolean isPersistenceRequired() {
      return true;
   }

   public GirlCoreState coreState() {
      return this.coreState;
   }

   public void setActivePlayer(UUID playerId) {
      this.coreState.setActivePlayerId(playerId);
   }

   public void setFollowUpAction(GirlFollowUpAction action) {
      this.coreState.setFollowUpAction(action);
   }

   public void resetScene() {
      this.coreState.clearInteraction();
   }

   /**
    * A girl with a master goes down instead of dying, as in the original (g_class338's hurt handler
    * clamped the killing blow and set the downed flag). Damage that bypasses invulnerability still
    * gets through, so /kill and the void are not defeated by it.
    */
   public boolean hurtServer(ServerLevel world, DamageSource source, float amount) {
      if (this.hasActiveInteraction() || !this.coreState.shouldGetDamage()) {
         return false;
      }

      if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         // Rescue bound companions from void instead of permanently losing them
         if (this.coreState.hasOwner() && source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) {
            Player owner = world.getPlayerByUUID(this.coreState.ownerId());
            if (owner != null) {
               this.teleportTo(owner.getX(), owner.getY() + 1.0, owner.getZ());
            } else if (this.coreState.homePos() != null) {
               BlockPos hp = this.coreState.homePos();
               this.teleportTo(hp.getX() + 0.5, hp.getY() + 1.0, hp.getZ() + 0.5);
            }
            this.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            this.fallDistance = 0.0;
            this.enterDownedState(world);
            return false;
         }
         return super.hurtServer(world, source, amount);
      }

      // Shield mitigation if holding a shield
      if (!source.is(DamageTypeTags.BYPASSES_ARMOR) && !source.is(DamageTypeTags.BYPASSES_SHIELD)) {
         EquipmentSlot shieldSlot = this.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD)
            ? EquipmentSlot.OFFHAND
            : (this.getMainHandItem().is(net.minecraft.world.item.Items.SHIELD) ? EquipmentSlot.MAINHAND : null);
         if (shieldSlot != null) {
            boolean facingSource = true;
            if (source.getSourcePosition() != null) {
               double dx = source.getSourcePosition().x - this.getX();
               double dz = source.getSourcePosition().z - this.getZ();
               float sourceYaw = (float)(net.minecraft.util.Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
               facingSource = Math.abs(net.minecraft.util.Mth.wrapDegrees(sourceYaw - this.yHeadRot)) <= 85.0F;
            }
            float blockChance = facingSource ? 0.75F : 0.20F;
            if (this.random.nextFloat() < blockChance) {
               ItemStack shield = this.getItemBySlot(shieldSlot);
               shield.hurtAndBreak(1, this, shieldSlot);
               world.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.SHIELD_BLOCK.value(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.9F, 1.0F);
               amount *= 0.25F;
            }
         }
      }

      // Totem of Undying saves from lethal hit
      if (amount >= this.getHealth()) {
         EquipmentSlot totemSlot = this.getOffhandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)
            ? EquipmentSlot.OFFHAND
            : (this.getMainHandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING) ? EquipmentSlot.MAINHAND : null);
         if (totemSlot != null) {
            this.getItemBySlot(totemSlot).shrink(1);
            this.setHealth(4.0F);
            this.removeAllEffects();
            this.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 900, 1));
            this.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION, 100, 1));
            this.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 800, 0));
            world.broadcastEntityEvent(this, (byte)35);
            world.playSound(null, this.blockPosition(), net.minecraft.sounds.SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
            return true;
         }
      }

      if (this.isDowned()) {
         return false;
      }

      // All bound companions (ownerId / masterId / lasso) are immortal: lethal damage enters wounded (DOWNED) state!
      if (amount >= this.getHealth() && (this.coreState.hasOwner() || this.coreState.hasMaster() || this.isTamedByLasso())) {
         this.enterDownedState(world);
         return true;
      }

      return super.hurtServer(world, source, amount);
   }

   private void enterDownedState(ServerLevel world) {
      this.setActivity(GirlActivity.DOWNED);
      this.setHealth(1.0F);
      this.setTarget(null);
      this.getNavigation().stop();
      if (this.coreState.hasOwner() && world.getPlayerByUUID(this.coreState.ownerId()) instanceof ServerPlayer sp) {
         com.nxrtweetg.sexmod.network.CompanionNotify.toastKey(
            sp, this, "toast.sexmod.wounded", this.getName().getString(),
            com.nxrtweetg.sexmod.network.CompanionToastPayload.KIND_WARN
         );
      }
   }

   private java.util.UUID interactingPlayerId = null;
   private int menuInteractionTimeout = 0;

   public void setInteractingPlayer(Player player) {
      this.interactingPlayerId = player != null ? player.getUUID() : null;
      this.menuInteractionTimeout = 60;
      if (player != null) {
         this.getNavigation().stop();
         this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
      }
   }

   public void clearInteractingPlayer(Player player) {
      if (player == null || (this.interactingPlayerId != null && this.interactingPlayerId.equals(player.getUUID()))) {
         this.interactingPlayerId = null;
         this.menuInteractionTimeout = 0;
      }
   }

   public boolean isInteractingWithMenu() {
      return this.interactingPlayerId != null;
   }

   public Player interactingPlayer() {
      return this.interactingPlayerId != null ? this.level().getPlayerByUUID(this.interactingPlayerId) : null;
   }

   public boolean hasActiveInteraction() {
      return this.coreState.activePlayerId() != null;
   }

   public void tick() {
      super.tick();
      if (this.level() instanceof ServerLevel serverlevel) {
         if (this.coreState.isForPreloading() && this.tickCount > 20) {
            this.discard();
            this.onPreloadFinished(serverlevel);
            return;
         }

         if (this.interactingPlayerId != null) {
            Player interactor = this.interactingPlayer();
            if (interactor == null || !interactor.isAlive() || this.distanceToSqr(interactor) > 64.0 || --this.menuInteractionTimeout <= 0) {
               this.interactingPlayerId = null;
            } else {
               this.getNavigation().stop();
               this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
               // Turn shoulders smoothly toward the interacting player on the authoritative server tick
               float wantYaw = (float)(net.minecraft.util.Mth.atan2(interactor.getZ() - this.getZ(), interactor.getX() - this.getX()) * (180.0 / Math.PI)) - 90.0F;
               float bodyDiff = net.minecraft.util.Mth.wrapDegrees(wantYaw - this.yBodyRot);
               float step = Math.clamp(bodyDiff * 0.30F, -16.0F, 16.0F);
               this.yBodyRot = net.minecraft.util.Mth.wrapDegrees(this.yBodyRot + step);
               this.setYRot(this.yBodyRot);
            }
         }

         if (this.isTamedByLasso() && this.getTarget() != null) {
            LivingEntity target = this.getTarget();
            Player master = this.master();
            if (master != null) {
               if (!target.isAlive() || target.distanceToSqr(master) > 25.0 * 25.0 || this.distanceToSqr(master) > 30.0 * 30.0) {
                  this.setTarget(null);
                  this.getNavigation().stop();
               }
            }
         }

         if (!this.returningToLasso && this.isTamedByLasso() && !this.isStayingAtHome() && !this.coreState.hasOwner()) {
            Player master = this.master();
            if (master instanceof ServerPlayer serverPlayer && serverPlayer.level() != this.level()) {
               this.returningToLasso = true;
               com.nxrtweetg.sexmod.item.LassoItem.returnGirlToPlayerLasso(this, serverPlayer);
               return;
            }
         }

         this.aiBrain.tickAlwaysServer(serverlevel);
         this.tickRegeneration(serverlevel);
         // Keep master follow-state and permanent owner synched data strictly aligned with authoritative coreState
         boolean hasMasterNow = this.coreState.hasMaster();
         if (this.entityData.get(TRACKED_HAS_MASTER) != hasMasterNow
            || !java.util.Objects.equals(this.entityData.get(TRACKED_MASTER).orElse(null), this.coreState.masterId())) {
            this.syncHasMaster();
         }
         if (!java.util.Objects.equals(this.entityData.get(TRACKED_OWNER).orElse(null), this.coreState.ownerId())
            || !this.entityData.get(TRACKED_OWNER_NAME).equals(this.coreState.ownerName())) {
            this.syncOwner();
         }
         if (this.coreState.hasOwner() && this.tickCount % 40 == 0) {
            com.nxrtweetg.sexmod.data.CompanionOwnershipData.get(serverlevel).updateCompanionLocation(this.coreState.ownerId(), this);
         }
         float hungerNow = this.aiBrain.context().hunger();
         if (Math.abs(this.entityData.get(TRACKED_HUNGER) - hungerNow) >= 0.05F) {
            this.entityData.set(TRACKED_HUNGER, hungerNow);
         }
      }
   }

   @Override
   public void updateSwimming() {
      if (!this.level().isClientSide() && this.isEffectiveAi()) {
         var route = this.aiBrain.routeExecutor();
         // Climbing a waterfall/water column is a standing-pose action so she reaches the top.
         if (route.isClimbingWaterfall()) {
            this.setSwimming(false);
            return;
         }
         // Player-like: any submerged/sprinting/surface swim uses the 1.13+ SWIMMING pose, even when
         // no path step currently drives her (combat, idle bobbing, or a failed repath in open water).
         if (this.isInWater() && (route.isActivelySwimmingHorizontally() || this.isSprinting() || this.isUnderWater())) {
            this.setSwimming(true);
            return;
         }
         if (!this.isInWater()) {
            this.setSwimming(false);
            return;
         }
      }
      super.updateSwimming();
   }

   @Override
   public void remove(RemovalReason reason) {
      super.remove(reason);
      if (!this.returningToLasso && this.isTamedByLasso() && !this.isStayingAtHome() && !this.coreState.hasOwner()) {
         if (reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER) {
            Player master = this.master();
            if (master instanceof ServerPlayer serverPlayer) {
               this.returningToLasso = true;
               com.nxrtweetg.sexmod.item.LassoItem.returnGirlToPlayerLasso(this, serverPlayer);
            }
         }
      }
   }

   /**
    * Matches the original: heals every 80 ticks and only then shows heart particles. A downed girl
    * recovers faster while nothing hostile is nearby, and stands back up at full health. Lives here
    * rather than on SceneGirlEntity so no subclass can be left downed and invulnerable forever.
    */
   private void tickRegeneration(ServerLevel world) {
      // Unbound entities should not stay downed forever
      if (this.isDowned() && !this.coreState.hasOwner() && !this.coreState.hasMaster()) {
         this.reviveFromDowned();
      }

      // Normal (non-downed) health regeneration is owned by the player-like hunger simulation in
      // GirlAiContext.tickFood; this method only handles the downed recovery loop.
      if (!this.isDowned()) {
         return;
      }
      if (this.tickCount % 60 != 0 || this.getHealth() >= this.getMaxHealth()) {
         return;
      }

      boolean threatened = !world.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(7.0, 1.0, 7.0)).isEmpty();
      Player owner = this.coreState.hasOwner() ? world.getPlayerByUUID(this.coreState.ownerId()) : null;
      boolean ownerClose = owner != null && this.distanceToSqr(owner) <= 36.0;
      float healed = (threatened ? 1.5F : 3.5F) + (ownerClose ? 2.0F : 0.0F);

      this.heal(healed);
      world.sendParticles(
         ParticleTypes.HEART, this.getX(), this.getY() + 1.0 + this.random.nextDouble(), this.getZ(), 1, 1.0, 1.0, 1.0, this.random.nextGaussian()
      );

      if (this.isDowned() && this.getHealth() >= this.getMaxHealth()) {
         this.reviveFromDowned();
      }
   }

   @Override
   public boolean doHurtTarget(ServerLevel world, net.minecraft.world.entity.Entity target) {
      boolean isCrit = !this.onGround()
         && (this.getDeltaMovement().y < -0.01 || this.fallDistance > 0.0F)
         && !this.isInWater()
         && !this.onClimbable()
         && !this.isSprinting();
      var attackAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
      if (isCrit && attackAttr != null) {
         attackAttr.addTransientModifier(CRIT_MODIFIER);
      }
      try {
         boolean hit = super.doHurtTarget(world, target);
         if (hit) {
            this.aiBrain.context().addExhaustion(0.1F);
         }
         if (hit && isCrit) {
            this.critHitCount++;
            world.sendParticles(
               ParticleTypes.CRIT,
               target.getX(),
               target.getY(0.5),
               target.getZ(),
               12,
               0.25,
               0.35,
               0.25,
               0.15
            );
            world.playSound(
               null,
               this.blockPosition(),
               net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT,
               net.minecraft.sounds.SoundSource.NEUTRAL,
               0.9F,
               1.0F
            );
         }
         return hit;
      } finally {
         if (attackAttr != null) {
            attackAttr.removeModifier(CRIT_MODIFIER_ID);
         }
      }
   }

   public int critHitCount() {
      return this.critHitCount;
   }

   protected void onPreloadFinished(ServerLevel serverWorld) {
   }

   public boolean canSpawnForPortScaffold(ServerLevel world, EntitySpawnReason reason) {
      return true;
   }
}
