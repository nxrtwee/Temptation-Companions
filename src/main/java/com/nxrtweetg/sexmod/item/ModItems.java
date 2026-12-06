package com.nxrtweetg.sexmod.item;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
   private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SexmodMod.MOD_ID);
   private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SexmodMod.MOD_ID);
   public static final List<DeferredItem<? extends Item>> ALL_ITEMS = new ArrayList<>();

   public static final DeferredItem<AllieLampItem> ALLIES_LAMP = register("allies_lamp", AllieLampItem::new);
   public static final DeferredItem<GalathCoinItem> GALATH_COIN = register("galath_coin", GalathCoinItem::new);
   public static final DeferredItem<DragonStaffItem> DRAGON_STAFF = register("dragon_staff", DragonStaffItem::new);
   public static final DeferredItem<TribeEggItem> TRIBE_EGG = register("tribe_egg", TribeEggItem::new);
   public static final DeferredItem<LassoItem> LASSO = register("lasso", LassoItem::new);

   public static final DeferredItem<GirlSpawnEggItem> JENNY_SPAWN_EGG = register("jenny_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.JENNY, p));
   public static final DeferredItem<GirlSpawnEggItem> ELLIE_SPAWN_EGG = register("ellie_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.ELLIE, p));
   public static final DeferredItem<GirlSpawnEggItem> BIA_SPAWN_EGG = register("bia_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.BIA, p));
   public static final DeferredItem<GirlSpawnEggItem> LUNA_SPAWN_EGG = register("luna_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.LUNA, p));
   public static final DeferredItem<GirlSpawnEggItem> SLIME_SPAWN_EGG = register("slime_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.SLIME, p));
   public static final DeferredItem<GirlSpawnEggItem> ALLIE_SPAWN_EGG = register("allie_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.ALLIE, p));
   public static final DeferredItem<GirlSpawnEggItem> KOBOLD_SPAWN_EGG = register("kobold_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.KOBOLD, p));
   public static final DeferredItem<GirlSpawnEggItem> BEE_SPAWN_EGG = register("bee_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.BEE, p));
   public static final DeferredItem<GirlSpawnEggItem> GOBLIN_SPAWN_EGG = register("goblin_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.GOBLIN, p));
   public static final DeferredItem<GirlSpawnEggItem> GALATH_SPAWN_EGG = register("galath_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.GALATH, p));
   public static final DeferredItem<GirlSpawnEggItem> MANGLELIE_SPAWN_EGG = register("manglelie_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.MANGLELIE, p));
   public static final DeferredItem<GirlSpawnEggItem> HIKARI_SPAWN_EGG = register("hikari_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.HIKARI, p));
   public static final DeferredItem<GirlSpawnEggItem> SORA_SPAWN_EGG = register("sora_spawn_egg", p -> new GirlSpawnEggItem(ModEntities.SORA, p));

   public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
      .icon(() -> new ItemStack(ALLIES_LAMP.get()))
      .title(Component.translatable("itemGroup.sexmod.items"))
      .displayItems((displayContext, entries) -> {
         for (DeferredItem<? extends Item> item : ALL_ITEMS) {
            entries.accept(item.get());
         }
         entries.accept(PotionContents.createItemStack(Items.POTION, ModPotions.HORNY));
         entries.accept(PotionContents.createItemStack(Items.SPLASH_POTION, ModPotions.HORNY));
         entries.accept(PotionContents.createItemStack(Items.LINGERING_POTION, ModPotions.HORNY));
         entries.accept(PotionContents.createItemStack(Items.TIPPED_ARROW, ModPotions.HORNY));
      })
      .build());

   private ModItems() {
   }

   private static <T extends Item> DeferredItem<T> register(String id, Function<Item.Properties, T> factory) {
      DeferredItem<T> item = ITEMS.registerItem(id, factory);
      ALL_ITEMS.add(item);
      return item;
   }

   public static void register(IEventBus modEventBus) {
      ITEMS.register(modEventBus);
      TABS.register(modEventBus);
   }
}
