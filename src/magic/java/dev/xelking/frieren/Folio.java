package dev.xelking.frieren;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

final class Folio extends Item {
   Folio() {
      super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
   }

   static Catalog.Entry entry(ItemStack page) {
      CustomData tag = (CustomData)page.get(DataComponents.CUSTOM_DATA);
      return tag == null ? null : Catalog.BY_ID.get(tag.copyTag().getString("frieren_magic_spell"));
   }

   static ItemStack of(Catalog.Entry e) {
      ItemStack page = Frieren.FOLIO.toStack();
      CustomData.update(DataComponents.CUSTOM_DATA, page, n -> n.putString("frieren_magic_spell", e.id()));
      page.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1 + "BCKPGHSXM".indexOf(e.chapter())));
      return page;
   }

   public Component getName(ItemStack stack) {
      Catalog.Entry s = entry(stack);
      return s == null ? super.getName(stack) : Frieren.tr("folio_name", s.name());
   }

   public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
      Catalog.Entry s = entry(stack);
      if (s == null) {
         lines.add(Frieren.tr("folio_faded"));
      } else {
         lines.add(Component.literal(s.code() + " · ").append(Frieren.tr("chapter." + s.chapter())).withColor(15449463));
         lines.add(Frieren.tr("folio_use").copy().withColor(11853812));
         lines.add(Frieren.tr("folio_share").copy().withColor(15840453));
      }
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player owner, InteractionHand hand) {
      ItemStack stack = owner.getItemInHand(hand);
      if (owner instanceof ServerPlayer p) {
         Catalog.Entry s = entry(stack);
         if (!p.isAlive() || p.isSpectator()) {
            return InteractionResultHolder.fail(stack);
         }

         if (s == null || s.price() == 0) {
            State.tell(p, "folio_faded");
            return InteractionResultHolder.fail(stack);
         }

         if (State.knows(p, s)) {
            State.tell(p, "folio_known", s.name());
            return InteractionResultHolder.fail(stack);
         }

         if (!State.hasBook(p)) {
            State.tell(p, "need_book");
            return InteractionResultHolder.fail(stack);
         }

         State.learn(p, s);
         stack.shrink(1);
      }

      return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
   }
}
