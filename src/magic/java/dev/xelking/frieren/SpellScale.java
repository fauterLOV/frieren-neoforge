package dev.xelking.frieren;

/** Multiplier for artwork only. Never apply it to a target, field radius or flight path. */
public final class SpellScale {
   private SpellScale() {}

   // The wave is tied to the patch of ice. Only the central tower can grow with power.
   public static final double FROST_RADIUS = 3.4;

   /** At tier one, ordinary power and 15 mana the artist's original dimensions are unchanged. */
   public static double factor(Catalog.Entry s, int tier, double strength, int paidMana) {
      double cost = Math.sqrt(Math.clamp(paidMana, 0, 65) / 15.0) - 1;
      // Cast strength ranges from 1 to 5.04 with the existing school cap and a rank two staff.
      double power = Double.isFinite(strength) ? Math.log(Math.clamp(strength, 1, 5.04)) / Math.log(5.04) : 0;
      double level = Math.sqrt(Math.clamp(tier, 1, 9)) - 1;
      double response = switch (s.id()) {
         // Thin wires, cuts and subtle mental effects should stay delicate even on a strong staff.
         case "wire", "reelseiden", "suppress", "appraisal", "empathy", "mind", "read_memory",
              "erase_memory", "disregard", "quiet_prayer", "diagnose", "poison_test", "single_flower" -> .38;
         case "sanctuary", "seal", "freeze", "catastravia", "vollzanbel", "judradjim", "apex",
              "mana_wave", "diagoldze", "bose", "tod", "chaos_flower", "column", "ruin", "meadow" -> 1.12;
         default -> switch (s.chapter()) {
            case 'H', 'M' -> .42;
            case 'S', 'G', 'K' -> .64;
            case 'C', 'P' -> 1;
            default -> .80;
         };
      };
      return 1 + response * (.16 * cost + .22 * power + .08 * level);
   }

   /** Keep the player's view clear close to the staff. Restore full scale between two and five blocks. */
   public static double atDistance(double factor, double distance) {
      if (!Double.isFinite(factor) || !Double.isFinite(distance)) return 1;
      double u = Math.clamp((distance - 2) / 3, 0, 1);
      return 1 + (Math.clamp(factor, .82, 1.63) - 1) * (.24 + .76 * u * u * (3 - 2*u));
   }
}
