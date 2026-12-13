package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * How a character turns her synced model variant into one of her geo slots.
 *
 * <p>The original keeps an ordered array per character - slot 0 is the base or nude body, slot 1 the
 * armored one and slot 2, where it exists, the dressed one - and indexes it with the synced outfit
 * int. Seven of its eleven models ship two slots and take that index straight ({@link #DIRECT}), and
 * the four that ship three override the lookup:
 *
 * <ul>
 *   <li>the slime and Allie ({@code cr}/{@code c2}) read variant 1 as the last slot, so their armored
 *       middle slot is reachable only by their morph, which indexes directly. Our port registers them
 *       with two slots instead: their everyday body is the armored rig, because that is the one that
 *       carries the armour, hand and prop bones the rest of our render path needs.</li>
 *   <li>Galath and Manglelie ({@code cb}/{@code ce}) force the shared third slot
 *       {@code galath_con_mang} from her scene state rather than from the variant. That is what this
 *       hook takes a render state for, and it lands with parity item 18.</li>
 * </ul>
 */
@FunctionalInterface
@OnlyIn(Dist.CLIENT)
public interface GirlModelSlotPolicy {
   /**
    * {@code cv.a(em)}: the variant <i>is</i> the slot. The original prints a complaint and falls back
    * to slot 0 when the index is past the end - and crashes on the exact last index, because it tests
    * {@code >} rather than {@code >=}. Ours clamps both ends instead.
    */
   GirlModelSlotPolicy DIRECT = (entity, variant, slotCount) -> variant >= 0 && variant < slotCount ? variant : 0;

   /**
    * Selects slot 1 (armored) only when armor is equipped and variant != 0.
    * When unarmored or stripped, falls back to slot 0 (base nude/unarmored body).
    */
   GirlModelSlotPolicy ARMORED_WHEN_EQUIPPED = (entity, variant, slotCount) -> {
      if (variant == 0 || slotCount < 2) {
         return 0;
      }
      boolean hasArmor = entity instanceof GirlEntity girl && (
         !girl.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
            || !girl.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            || !girl.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
            || !girl.getItemBySlot(EquipmentSlot.FEET).isEmpty()
      );
      return hasArmor ? 1 : 0;
   };

   GirlModelSlotPolicy MANGLELIE_POLICY = (entity, variant, slotCount) -> 0;

   /**
    * @param entity    the entity the model is being drawn for
    * @param variant   the synced model variant, the original's {@code em.D}
    * @param slotCount how many geo slots this character registered
    * @return the slot to draw; out-of-range answers are clamped by the caller
    */
   int resolve(SceneGirlEntity entity, int variant, int slotCount);
}
