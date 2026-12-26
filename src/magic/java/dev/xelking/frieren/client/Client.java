package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.Familiar;
import dev.xelking.frieren.Frieren;
import dev.xelking.frieren.Mimic;
import dev.xelking.frieren.Network;
import dev.xelking.frieren.State;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(
   modid = "frieren_magic",
   value = {Dist.CLIENT}
)
public final class Client {
   static final KeyMapping OPEN = new KeyMapping("key.frieren_magic.grimoire", 71, "key.categories.frieren_magic");
   static final ResourceLocation BODY = Frieren.id("body");
   static final ResourceLocation HEADING = Frieren.id("heading");
   static final int INK = -14931642;
   static final int TEXT = -13219998;
   static final int SOFT = -11377024;
   static final int ROSE = -4961947;
   static final int GOLD = -5607119;
   static final int WHITE = -778;
   static Network.Profile profile = blank();

   static Network.Profile blank() {
      return new Network.Profile(120, 120, 0, 0, -1, new long[0], false);
   }

   static boolean knows(Catalog.Entry s) {
      LocalPlayer player = Minecraft.getInstance().player;
      return s.price() == 0 || player != null && player.isCreative() || profile.knows(s.index());
   }

   static boolean staff() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && player.getMainHandItem().getItem() instanceof Frieren.Staff;
   }

   @SubscribeEvent
   public static void keys(RegisterKeyMappingsEvent e) {
      e.register(OPEN);
   }

   @SubscribeEvent
   public static void layers(RegisterGuiLayersEvent ev) {
      ev.registerAboveAll(Frieren.id("mana"), Client::hud);
   }

   @SubscribeEvent
   public static void renderers(RegisterRenderers e) {
      e.registerEntityRenderer(Familiar.TYPE.get(), FamiliarRenderer::new);
      e.registerEntityRenderer(Mimic.TYPE.get(), MimicRenderer::new);
   }

   @SubscribeEvent
   public static void coatings(AddLayers e) {
      Gilding.register(e);
   }

   @SubscribeEvent
   public static void init(FMLClientSetupEvent e) {
      e.enqueueWork(() -> {
         Network.receiveProfile = m -> {
            profile = m;
            if (m.open()) {
               open();
            }
         };
         Network.receiveVisual = Effects::accept;
         Network.receiveMark = Effects::mark;
         NeoForge.EVENT_BUS.addListener(Client::tick);
         NeoForge.EVENT_BUS.addListener(Effects::render);
         NeoForge.EVENT_BUS.addListener(Trails::add);
         NeoForge.EVENT_BUS.addListener(Effects::guise);
         NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut ev) -> {
            profile = blank();
            Effects.clear();
         });
      });
   }

   static void open() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !(mc.screen instanceof Grimoire)) {
         mc.setScreen(new Grimoire());
      }
   }

   static void tick(Post ev) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         if (!mc.isPaused()) {
            Effects.tick();
         }

         while (OPEN.consumeClick()) {
            if (mc.screen == null && mc.player != null && (staff() || State.hasBook(mc.player))) {
               open();
            }
         }
      }
   }

   static Component style(Component value, ResourceLocation font) {
      return value.copy().withStyle(s -> s.withFont(font));
   }

   static Component body(Component value) {
      return style(value, BODY);
   }

   static void panel(GuiGraphics g, int x, int y, int w, int h, int color) {
      if (w >= 5 && h >= 5) {
         g.fill(x + 2, y, x + w - 2, y + h, color);
         g.fill(x + 1, y + 1, x + 2, y + h - 1, color);
         g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
         g.fill(x, y + 2, x + 1, y + h - 2, color);
         g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
      } else {
         g.fill(x, y, x + w, y + h, color);
      }
   }

   static void hud(GuiGraphics g, DeltaTracker time) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      if (p != null && !mc.options.hideGui && !p.isSpectator() && mc.screen == null) {
         Effects.locations(g, mc);
         if (staff() || (profile.mode() & 3) != 0) {
            Font font = mc.font;
            int x = 7;
            int y = 8;
            panel(g, x + 1, y + 2, 100, 25, 1344285765);
            panel(g, x, y, 100, 25, -551868353);
            Component label = body(Frieren.tr("mana"));
            g.drawString(font, label, x + 7, y + 4, -4529929, false);
            Component n = body(Component.literal(profile.mana() + " / " + profile.max()));
            g.drawString(font, n, x + 93 - font.width(n), y + 4, -778, false);
            panel(g, x + 6, y + 16, 88, 4, -12365202);
            int length = Math.clamp((long)Math.round(88.0F * (float)profile.mana() / (float)Math.max(1, profile.max())), 0, 88);
            if (length > 0) {
               panel(g, x + 6, y + 16, length, 4, profile.mana() < 15 ? -21052 : -6496789);
            }

            for (int i = 0; i < profile.charges(); i++) {
               panel(g, x + 105 + 8 * i, y + 9, 6, 7, -3935748);
            }

            String[] hints = new String[]{
               "fly", "reflect", "hidden", "mute", "gold", "sleep", "cloak", "vision", "hidden", "diction", "sight", "aura", "hair", "ward"
            };
            int left = x;
            int top = y + 28;

            for (int i = 0; i < hints.length; i++) {
               if ((profile.mode() & 1 << i) != 0) {
                  Component hint = body(Frieren.tr("hud." + hints[i]));
                  int size = font.width(hint) + 10;
                  if (left + size > 145) {
                     top += 15;
                     left = x;
                  }

                  panel(g, left, top, size, 13, -719509441);
                  g.drawString(font, hint, left + 5, top + 2, i != 3 && i != 4 ? -9070 : -21052, false);
                  left += size + 3;
               }
            }
         }
      }
   }

   private Client() {
   }
}
