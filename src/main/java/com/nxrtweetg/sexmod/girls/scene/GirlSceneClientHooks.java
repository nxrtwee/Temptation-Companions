package com.nxrtweetg.sexmod.girls.scene;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Predicate;

/**
 * Common-safe client callback bridge so dedicated servers never load client-only classes
 * ({@code Minecraft}, {@code LocalPlayer}, {@code I18n}, {@code ClientPlayNetworking}, etc.)
 * when verifying entity classes.
 */
public final class GirlSceneClientHooks {
   private static volatile BiConsumer<Integer, String> sendSceneInput = (id, msg) -> {};
   private static volatile Consumer<Boolean> showHornyMeter = show -> {};
   private static volatile Runnable resetHornyMeter = () -> {};
   private static volatile DoubleConsumer addHornyMeter = amount -> {};
   private static volatile Predicate<UUID> isLocalPlayer = uuid -> false;
   private static volatile BiConsumer<SceneGirlEntity, String> sayDialogue = (girl, key) -> {};
   private static volatile BiConsumer<SceneGirlEntity, String> sayClientLine = (girl, line) -> {};
   private static volatile BiConsumer<SceneGirlEntity, String> sayPlayerLine = (girl, key) -> {};
   private static volatile Runnable queueAllieAutoOpen = () -> {};
   private static volatile Runnable triggerBlackScreen = () -> {};

   private GirlSceneClientHooks() {
   }

   public static void registerClientHandlers(
      BiConsumer<Integer, String> sendSceneInputFn,
      Consumer<Boolean> showHornyMeterFn,
      Runnable resetHornyMeterFn,
      DoubleConsumer addHornyMeterFn,
      Predicate<UUID> isLocalPlayerFn,
      BiConsumer<SceneGirlEntity, String> sayDialogueFn,
      BiConsumer<SceneGirlEntity, String> sayClientLineFn,
      BiConsumer<SceneGirlEntity, String> sayPlayerLineFn,
      Runnable queueAllieAutoOpenFn
   ) {
      sendSceneInput = sendSceneInputFn;
      showHornyMeter = showHornyMeterFn;
      resetHornyMeter = resetHornyMeterFn;
      addHornyMeter = addHornyMeterFn;
      isLocalPlayer = isLocalPlayerFn;
      sayDialogue = sayDialogueFn;
      sayClientLine = sayClientLineFn;
      sayPlayerLine = sayPlayerLineFn;
      queueAllieAutoOpen = queueAllieAutoOpenFn;
   }

   public static void sendSceneInput(int entityId, String input) {
      sendSceneInput.accept(entityId, input);
   }

   public static void showHornyMeter(boolean visible) {
      showHornyMeter.accept(visible);
   }

   public static void resetHornyMeter() {
      resetHornyMeter.run();
   }

   public static void addHornyMeter(double amount) {
      addHornyMeter.accept(amount);
   }

   public static boolean isLocalPlayer(UUID playerId) {
      return playerId != null && isLocalPlayer.test(playerId);
   }

   public static void sayDialogue(SceneGirlEntity girl, String key) {
      sayDialogue.accept(girl, key);
   }

   public static void sayClientLine(SceneGirlEntity girl, String line) {
      sayClientLine.accept(girl, line);
   }

   public static void sayPlayerLine(SceneGirlEntity girl, String key) {
      sayPlayerLine.accept(girl, key);
   }

   public static void registerBlackScreenHandler(Runnable fn) {
      triggerBlackScreen = fn;
   }

   public static void triggerBlackScreen() {
      triggerBlackScreen.run();
   }

   public static void queueAllieAutoOpen() {
      queueAllieAutoOpen.run();
   }
}
