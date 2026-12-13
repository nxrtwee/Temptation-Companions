package com.nxrtweetg.sexmod.girls.state;

/**
 * What the girl is doing outside of a scene: combat, working (mining/placing),
 * the go-home pearl throw, or being downed.
 */
public enum GirlActivity {
   NONE("none"),
   COMBAT_MELEE("combat_melee"),
   COMBAT_BOW("combat_bow"),
   WORKING("working"),
   PEARL("pearl"),
   DOWNED("downed");

   private final String id;

   GirlActivity(String id) {
      this.id = id;
   }

   public String id() {
      return this.id;
   }

   public static GirlActivity fromId(String value) {
      for (GirlActivity activity : values()) {
         if (activity.id.equals(value)) {
            return activity;
         }
      }

      return NONE;
   }
}
