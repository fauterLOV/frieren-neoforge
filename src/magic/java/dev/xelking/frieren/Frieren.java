package dev.xelking.frieren;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties.Builder;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

@Mod("frieren_magic")
public final class Frieren {
   public static final String ID = "frieren_magic";
   private static final Items ITEMS = DeferredRegister.createItems("frieren_magic");
   private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "frieren_magic");
   public static final DeferredItem<Item> MIMIC_EGG = ITEMS.register(
      "mimic_spawn_egg", () -> new DeferredSpawnEggItem(Mimic.TYPE, 7882026, 14986310, new Properties())
   );
   public static final DeferredItem<Item> BOOK = ITEMS.register("grimoire", () -> new Item(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON)) {
         public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp) {
               Network.sync(sp, true);
            }

            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
         }

         public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            lines.add(Frieren.tr("book_hint").copy().withColor(15707581));
         }
      });
   public static final DeferredItem<Item> GRAPES = food("sour_grapes", 2, 0.4F);
   public static final DeferredItem<Item> TEA = food("tea", 2, 0.5F);
   public static final DeferredItem<Item> ICE = food("shaved_ice", 1, 0.25F);
   public static final DeferredItem<Item> APPLE = food("green_apple", 4, 0.46F);
   public static final DeferredItem<Item> EGG = ITEMS.registerSimpleItem("cracked_egg", new Properties().stacksTo(16));
   public static final DeferredItem<Item> CREPE = food("crepe", 6, 0.58F);
   static final DeferredItem<Folio> FOLIO = ITEMS.register("folio", Folio::new);

   public static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath("frieren_magic", path);
   }

   public static Component tr(String key, Object... args) {
      return Component.translatable("frieren_magic." + key, args);
   }

   private static DeferredItem<Item> food(String name, int nutrition, float saturation) {
      return ITEMS.register(
         name, () -> new Item(new Properties().stacksTo(16).food(new Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build())) {
               public UseAnim getUseAnimation(ItemStack stack) {
                  return name.equals("tea") ? UseAnim.DRINK : UseAnim.EAT;
               }

               public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
                  ItemStack result = super.finishUsingItem(stack, level, eater);
                  if (!level.isClientSide) {
                     String var5 = name;
                     switch (var5) {
                        case "tea":
                           eater.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0));
                           State.set(eater, "warm", 600);
                           if (eater instanceof ServerPlayer p && !p.isCreative()) {
                              if (result.isEmpty()) {
                                 return new ItemStack(net.minecraft.world.item.Items.BOWL);
                              }

                              State.give(p, new ItemStack(net.minecraft.world.item.Items.BOWL));
                           }
                           break;
                        case "sour_grapes":
                           eater.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 0));
                           break;
                        case "green_apple":
                           eater.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 300, 0));
                           break;
                        case "shaved_ice":
                           eater.clearFire();
                     }
                  }

                  return result;
               }
            }
      );
   }

   public Frieren(IEventBus modBus) {
      ITEMS.register(modBus);
      Resonance.register(modBus);
      Familiar.register(modBus);
      Mimic.register(modBus);
      TABS.register("northern_library", () -> CreativeModeTab.builder().title(tr("title")).icon(BOOK::toStack).displayItems((params, out) -> {
            ITEMS.getEntries().forEach(item -> {
               if (item.get() != FOLIO.get()) {
                  out.accept((ItemLike)item.get());
               }
            });

            for (char chapter : "BCKPGHSXM".toCharArray()) {
               Catalog.ALL.stream().filter(s -> s.chapter() == chapter && s.price() > 0).findFirst().ifPresent(s -> out.accept(Folio.of(s)));
            }
         }).build());
      TABS.register(modBus);
      modBus.addListener(Network::register);
      Casting.register();
      Systems.register(NeoForge.EVENT_BUS);
      if (Boolean.getBoolean("frieren_magic.gametest")) Verification.register(modBus);
   }

   public abstract static class Staff extends Item {
      public final int rank;

      public Staff(int rank, int uses) {
         super(new Properties().durability(uses).rarity(new Rarity[]{Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC}[rank]));
         this.rank = rank;
      }

      public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
         lines.add(Frieren.tr("staff_hint", Component.keybind("key.frieren_magic.grimoire")).copy().withColor(11131371));
         if (this.rank > 0) {
            lines.add(Frieren.tr("rank", this.rank * 30, this.rank * 10).copy().withColor(15255180));
         }
      }
   }
}
