package dev.xelking.frieren.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.Frieren;
import dev.xelking.frieren.Network;
import dev.xelking.frieren.State;
import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

public final class Grimoire extends Screen {
   private static final ResourceLocation SHEET = Frieren.id("textures/gui/page.png");
   static final int W = 544;
   static final int H = 330;
   static final int ROWS = 7;
   static final String CHAPTERS = "*BCKPGHSXM";
   private final List<Catalog.Entry> rows = new ArrayList<>();
   private final Map<String, String> names = new HashMap<>();
   private float scale;
   private float ox;
   private float oy;
   private int chapter;
   private int first;
   private int age;
   private boolean learnedOnly;
   private boolean drag;
   private EditBox search;
   private Catalog.Entry chosen = Catalog.BY_ID.get("zoltraak");
   private Component tooltip;
   private int mx;
   private int my;

   public Grimoire() {
      super(Frieren.tr("title"));
   }

   protected void init() {
      this.scale = Math.min(((float)this.width - 16.0F) / 544.0F, ((float)this.height - 12.0F) / 330.0F) * 0.941F;
      this.ox = ((float)this.width - 544.0F * this.scale) / 2.0F;
      this.oy = ((float)this.height - 330.0F * this.scale) / 2.0F;
      String prior = this.search == null ? "" : this.search.getValue();
      this.search = new EditBox(this.font, 149, 60, 143, 12, Frieren.tr("search"));
      this.search.setTextColor(-14931642);
      this.search.setTextShadow(false);
      this.search.setBordered(false);
      this.search.setMaxLength(42);
      this.search.setValue(prior);
      this.search.setResponder(v -> {
         this.first = 0;
         this.filter();
      });

      for (Catalog.Entry s : Catalog.ALL) {
         this.names
            .put(
               s.id(),
               normalize(s.name().getString() + " " + s.code() + " " + s.id() + " " + Language.getInstance().getOrDefault("frieren_magic.alias." + s.id(), ""))
            );
      }

      this.filter();
      this.reveal(this.chosen);
   }

   static String normalize(String text) {
      return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('ё', 'е'), Form.NFD).replaceAll("[\\p{M}]", "").replace("_", " ");
   }

   void filter() {
      String key = normalize(this.search.getValue().trim());
      this.rows.clear();

      for (Catalog.Entry entry : Catalog.ALL) {
         if ((this.chapter == 0 || entry.chapter() == "*BCKPGHSXM".charAt(this.chapter))
            && (!this.learnedOnly || Client.knows(entry))
            && this.names.get(entry.id()).contains(key)) {
            this.rows.add(entry);
         }
      }

      if (!this.rows.contains(this.chosen)) {
         this.chosen = this.rows.isEmpty() ? null : this.rows.getFirst();
      }

      this.scroll(0);
   }

   void scroll(int d) {
      this.first = Math.clamp((long)(this.first + d), 0, Math.max(0, this.rows.size() - 7));
   }

   void reveal(Catalog.Entry e) {
      int at = this.rows.indexOf(e);
      if (at >= 0) {
         if (at < this.first) {
            this.first = at;
         } else if (at >= this.first + 7) {
            this.first = at - 7 + 1;
         }
      }
   }

   boolean inside(int x, int y, int w, int h) {
      return this.mx >= x && this.my >= y && this.mx < x + w && this.my < y + h;
   }

   void mouse(double x, double y) {
      this.mx = (int)Math.floor((x - (double)this.ox) / (double)this.scale);
      this.my = (int)Math.floor((y - (double)this.oy) / (double)this.scale);
   }

   void print(GuiGraphics g, Component s, int x, int y, int color) {
      g.drawString(this.font, Client.body(s), x, y, color, false);
   }

   void print(GuiGraphics g, String text, int x, int y, int color) {
      this.print(g, Component.literal(text), x, y, color);
   }

   void fit(GuiGraphics g, Component text, int x, int y, int w, int color, boolean centered, float size, boolean header) {
      Component value = Client.style(text, header ? Client.HEADING : Client.BODY);
      float factor = Math.min(size, (float)w / (float)Math.max(1, this.font.width(value)));
      PoseStack pose = g.pose();
      pose.pushPose();
      pose.translate((float)x + (centered ? ((float)w - (float)this.font.width(value) * factor) / 2.0F : 0.0F), (float)y + (size - factor) * 4.0F, 0.0F);
      pose.scale(factor, factor, 1.0F);
      g.drawString(this.font, value, 0, 0, color, false);
      pose.popPose();
   }

   void icon(GuiGraphics g, Catalog.Entry e, int x, int y, int size) {
      g.blit(e.icon(), x, y, size, size, 0.0F, 0.0F, 32, 32, 32, 32);
   }

   void button(GuiGraphics g, Component name, int x, int y, int w, int h, boolean hot, boolean enabled) {
      Client.panel(g, x, y, w, h, enabled ? (hot ? -13284495 : -14931642) : -1382942);
      this.fit(g, name, x + 4, y + (h - 8) / 2, w - 8, enabled ? -778 : -11377024, true, 1.0F, false);
   }

   public void tick() {
      this.age++;
      if (this.minecraft.player == null || !this.minecraft.player.isAlive()) {
         this.onClose();
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void render(GuiGraphics g, int x, int y, float partial) {
      if (this.minecraft.player != null) {
         this.mouse((double)x, (double)y);
         this.tooltip = null;
         g.fillGradient(0, 0, this.width, this.height, -1894638286, -1223419090);
         PoseStack pose = g.pose();
         pose.pushPose();
         pose.translate(this.ox, this.oy, 0.0F);
         pose.scale(this.scale, this.scale, 1.0F);
         RenderSystem.enableBlend();
         g.blit(SHEET, 0, 0, 544, 330, 0.0F, 0.0F, 1088, 660, 1088, 660);

         for (int i = 0; i < 14; i++) {
            double phase = (double)((float)this.age + partial + (float)(i * 930));
            int u = (int)(272.0 + Math.sin(phase * 0.013 + (double)i) * 544.0 * 0.47);
            int v = (int)((phase * 0.2 + (double)(i * 17)) % 330.0);
            g.fill(u, v, u + 3, v + 2, 2046273209);
            g.fill(u + 2, v - 1, u + 4, v + 1, -2131119161);
         }

         g.blit(Frieren.id("textures/item/grimoire.png"), 17, 13, 28, 28, 0.0F, 0.0F, 32, 32, 32, 32);
         this.fit(g, Frieren.tr("title"), 51, 14, 196, -14931642, false, 1.76F, true);
         this.print(g, Frieren.tr("subtitle"), 52, 34, -4961947);
         int known = (int)Catalog.ALL.stream().filter(Client::knows).count();
         Client.panel(g, 299, 20, 102, 18, -1342177281);
         this.fit(g, Frieren.tr("studied", known, Catalog.ALL.size()), 302, 25, 96, -13219998, true, 0.92F, false);
         Client.panel(g, 407, 20, 91, 18, -1140850689);
         this.fit(g, Frieren.tr("mana").copy().append("  " + Client.profile.mana() + " / " + Client.profile.max()), 412, 25, 81, -14931642, true, 0.95F, false);
         boolean close = this.inside(510, 19, 18, 18);
         Client.panel(g, 510, 19, 18, 18, close ? -533791 : -939524097);

         for (int i = 0; i < 7; i++) {
            g.fill(516 + i, 25 + i, 517 + i, 26 + i, -14931642);
            g.fill(516 + i, 31 - i, 517 + i, 32 - i, -14931642);
         }

         if (close) {
            this.tooltip = Frieren.tr("hint_menu");
         }

         this.chapters(g);
         this.list(g, partial);
         this.detail(g);
         this.slots(g);
         pose.popPose();
         if (this.tooltip != null) {
            g.renderTooltip(this.font, this.tooltip, x, y);
         }
      }
   }

   void chapters(GuiGraphics g) {
      this.fit(g, Frieren.tr("chapters"), 22, 56, 54, -14931642, false, 1.12F, true);
      boolean hover = this.inside(76, 55, 38, 14);
      Client.panel(g, 75, 55, 39, 14, this.learnedOnly ? -13415319 : (hover ? -795681 : -1445902));
      this.fit(g, Frieren.tr(this.learnedOnly ? "hint_known" : "hint_all"), 78, 58, 33, this.learnedOnly ? -778 : -13219998, true, 0.87F, false);
      if (hover) {
         this.tooltip = Frieren.tr(this.learnedOnly ? "hint_all" : "hint_known");
      }

      int[] dots = new int[]{-6912071, -10314299, -3767724, -6786877, -3628977, -11228775, -2527344, -10125380, -4422553, -4230227};

      for (int i = 0; i < "*BCKPGHSXM".length(); i++) {
         int y = 75 + 19 * i;
         char key = "*BCKPGHSXM".charAt(i);
         boolean active = i == this.chapter;
         boolean hot = this.inside(18, y, 97, 18);
         if (active || hot) {
            Client.panel(g, 18, y, 97, 17, active ? -14931642 : -662554);
         }

         g.fill(25, y + 6, 28, y + 11, dots[i]);
         g.fill(24, y + 7, 29, y + 10, dots[i]);
         this.fit(g, Frieren.tr("chapter." + key), 34, y + 4, 67, active ? -778 : -13219998, false, 0.98F, false);
         int count = 0;

         for (Catalog.Entry s : Catalog.ALL) {
            if ((i == 0 || key == s.chapter()) && (!this.learnedOnly || Client.knows(s))) {
               count++;
            }
         }

         this.fit(g, Component.literal(count + ""), 102, y + 5, 10, active ? -1779265 : -11377024, true, 0.8F, false);
      }
   }

   void list(GuiGraphics g, float partial) {
      Client.panel(g, 134, 55, 178, 17, this.search.isFocused() ? -1904136 : -986381);
      g.renderOutline(139, 60, 5, 5, -11377024);
      g.fill(144, 65, 146, 67, -11377024);
      this.search.render(g, this.mx, this.my, partial);
      if (this.search.getValue().isEmpty() && !this.search.isFocused()) {
         this.print(g, Frieren.tr("search"), 149, 59, -11377024);
      }

      if (!this.search.getValue().isEmpty()) {
         this.print(g, "×", 300, 59, -4961947);
      }

      if (this.rows.isEmpty()) {
         this.fit(g, Frieren.tr("nothing"), 136, 158, 169, -11377024, true, 1.0F, false);
      } else {
         for (int i = 0; i < 7 && i + this.first < this.rows.size(); i++) {
            Catalog.Entry e = this.rows.get(i + this.first);
            int y = 80 + i * 26;
            boolean known = Client.knows(e);
            boolean hot = this.inside(132, y, 178, 25);
            if (e == this.chosen || hot) {
               Client.panel(g, 132, y, 177, 25, e == this.chosen ? -1970955 : -464666);
            }

            if (e == this.chosen) {
               g.fill(132, y + 4, 134, y + 21, -9397573);
            }

            this.icon(g, e, 137, y + 2, 21);
            this.fit(g, e.name(), 163, y + 4, 142, -14931642, false, 1.01F, false);
            this.fit(g, Component.literal(e.code() + "  ·  ").append(Frieren.tr("mana_n", e.mana())), 163, y + 15, 80, -11377024, false, 0.81F, false);
            this.fit(g, known ? Frieren.tr("ready") : Frieren.tr("level", e.price()), 257, y + 15, 46, known ? -12552095 : -5607119, true, 0.81F, false);
         }

         if (this.rows.size() > 7) {
            Client.panel(g, 311, 81, 3, 180, -1840917);
            int h = Math.max(11, 1260 / this.rows.size());
            Client.panel(g, 311, 81 + (180 - h) * this.first / (this.rows.size() - 7), 3, h, this.drag ? -14931642 : -7824205);
         }
      }
   }

   static String number(float n) {
      return n == (float)((int)n) ? Integer.toString((int)n) : Float.toString(n);
   }

   boolean book() {
      return State.hasBook(this.minecraft.player);
   }

   boolean affordable() {
      return this.chosen != null && this.book() && this.minecraft.player.experienceLevel >= this.chosen.price();
   }

   void detail(GuiGraphics g) {
      if (this.chosen == null) {
         this.fit(g, Frieren.tr("pick"), 336, 173, 185, -11377024, true, 1.0F, false);
      } else {
         Catalog.Entry e = this.chosen;
         this.fit(g, Component.literal(e.code()), 337, 60, 35, -5607119, false, 0.93F, false);
         Component school = Frieren.tr("school." + e.school());
         this.fit(g, school, 479, 60, 44, -11377024, true, 0.89F, false);
         this.icon(g, e, 409, 70, 40);
         this.fit(g, e.name(), 335, 127, 187, -14931642, true, 1.21F, true);
         this.fit(
            g,
            Frieren.tr("chapter." + e.chapter()).copy().append("   ·   ").append(Frieren.tr("mana_n", e.mana())),
            335,
            145,
            187,
            -4961947,
            true,
            0.95F,
            false
         );
         float f = 1.0F;
         Component desc = Client.body(e.detail());

         while (this.font.split(desc, (int)(173.0F / f)).size() > 4 && f > 0.79F) {
            f -= 0.035F;
         }

         g.pose().pushPose();
         g.pose().translate(339.0F, 167.0F, 0.0F);
         g.pose().scale(f, f, 1.0F);
         int row = 0;

         for (FormattedCharSequence line : this.font.split(desc, (int)(173.0F / f))) {
            g.drawString(this.font, line, 0, row, -13219998, false);
            row += 11;
         }

         g.pose().popPose();

         for (int i = 0; i < 3; i++) {
            int x = 336 + 62 * i;
            Client.panel(g, x, 214, 60, 26, i == 0 ? -1314055 : (i == 1 ? -398866 : -463398));
            this.fit(g, Frieren.tr(new String[]{"cast", "recast", "reach"}[i]), x + 2, 217, 56, -11377024, true, 0.82F, false);
            Component n = i == 2
               ? (e.reach() == 0 ? Frieren.tr("near") : Frieren.tr("blocks", e.reach()))
               : Frieren.tr("duration", number(i == 0 ? e.cast() : e.cooldown()));
            this.fit(g, n, x + 2, 228, 56, -14931642, true, 0.98F, false);
         }

         boolean active = Client.knows(e);
         int slot = Client.staff() ? Catalog.read(this.minecraft.player.getMainHandItem()).indexOf(e.id()) : -1;
         boolean hot = this.inside(336, 245, 184, 20);
         Component label = active
            ? (!Client.staff() ? Frieren.tr("slots_empty") : (slot < 0 ? Frieren.tr("choose_slot") : Frieren.tr("equipped", slot + 1)))
            : Frieren.tr("learn", e.price());
         this.button(g, label, 336, 245, 184, 20, hot, !active && this.affordable());
         if (hot) {
            this.tooltip = active
               ? Frieren.tr(Client.staff() ? "hint_slot" : "need_staff")
               : (!this.book() ? Frieren.tr("need_book") : (!this.affordable() ? Frieren.tr("need_levels", e.price()) : Frieren.tr("hint_learn")));
         }
      }
   }

   void slots(GuiGraphics g) {
      this.fit(g, Frieren.tr("staff_slots"), 22, 288, 79, -14931642, false, 1.12F, true);
      this.fit(g, Frieren.tr("number_keys"), 22, 303, 79, -11377024, false, 0.84F, false);
      if (!Client.staff()) {
         this.fit(g, Frieren.tr("slots_empty"), 120, 295, 395, -11377024, true, 1.04F, false);
      } else {
         List<String> loadout = Catalog.read(this.minecraft.player.getMainHandItem());

         for (int i = 0; i < 6; i++) {
            Catalog.Entry e = Catalog.BY_ID.get(loadout.get(i));
            int x = 111 + i * 69;
            boolean hot = this.inside(x, 284, 67, 28);
            boolean selected = e == this.chosen;
            Client.panel(g, x, 284, 66, 28, selected ? -14404523 : (hot ? -1123098 : -1445901));
            this.icon(g, e, x + 4, 287, 22);
            this.fit(g, Component.literal(i + 1 + ""), x + 30, 288, 28, selected ? -778 : -14931642, true, 1.0F, false);
            this.fit(g, Frieren.tr("mana_n", e.mana()), x + 28, 300, 35, selected ? -1908773 : -11377024, true, 0.8F, false);
            if (hot) {
               this.tooltip = e.name().copy().append("  ·  ").append(Frieren.tr("hint_slot"));
            }
         }
      }
   }

   void equip(int i) {
      if (this.chosen != null && Client.staff() && Client.knows(this.chosen)) {
         PacketDistributor.sendToServer(new Network.Action(this.chosen.index(), i), new CustomPacketPayload[0]);
      }
   }

   void learn() {
      if (this.chosen != null && !Client.knows(this.chosen) && this.affordable()) {
         PacketDistributor.sendToServer(new Network.Action(this.chosen.index(), -1), new CustomPacketPayload[0]);
      }
   }

   public boolean mouseClicked(double x, double y, int b) {
      this.mouse(x, y);
      if (b != 0 && b != 1) {
         return false;
      } else {
         boolean input = this.inside(134, 55, 177, 17);
         this.search.setFocused(input);
         if (!input) {
            if (this.inside(510, 19, 18, 18)) {
               this.onClose();
               return true;
            } else if (this.inside(75, 55, 39, 14)) {
               this.learnedOnly = !this.learnedOnly;
               this.first = 0;
               this.filter();
               return true;
            } else if (this.inside(18, 75, 97, 190)) {
               this.chapter = (this.my - 75) / 19;
               this.first = 0;
               this.search.setValue("");
               this.filter();
               this.reveal(this.chosen);
               return true;
            } else if (this.inside(310, 80, 7, 182)) {
               this.drag = true;
               this.dragTo();
               return true;
            } else if (this.inside(132, 80, 178, 182)) {
               int k = this.first + (this.my - 80) / 26;
               if (k < this.rows.size()) {
                  this.chosen = this.rows.get(k);
               }

               return true;
            } else if (this.inside(336, 245, 184, 20)) {
               this.learn();
               return true;
            } else if (this.inside(111, 284, 414, 28) && Client.staff()) {
               int i = (this.mx - 111) / 69;
               if (b == 1) {
                  this.chapter = 0;
                  this.learnedOnly = false;
                  this.search.setValue("");
                  this.filter();
                  this.chosen = Catalog.BY_ID.get(Catalog.read(this.minecraft.player.getMainHandItem()).get(i));
                  this.reveal(this.chosen);
               } else {
                  this.equip(i);
               }

               return true;
            } else {
               return super.mouseClicked(x, y, b);
            }
         } else {
            if (this.mx < 297 && b != 1) {
               this.search.mouseClicked((double)this.mx, (double)Math.clamp((long)this.my, 60, 69), b);
            } else {
               this.search.setValue("");
            }

            return true;
         }
      }
   }

   void dragTo() {
      this.first = Math.clamp((long)Math.round((float)(this.my - 81) / 180.0F * (float)(this.rows.size() - 7)), 0, Math.max(0, this.rows.size() - 7));
   }

   public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
      if (this.drag) {
         this.mouse(x, y);
         this.dragTo();
         return true;
      } else {
         return super.mouseDragged(x, y, b, dx, dy);
      }
   }

   public boolean mouseReleased(double x, double y, int b) {
      this.drag = false;
      return super.mouseReleased(x, y, b);
   }

   public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
      this.scroll(-((int)Math.signum(vertical)) * 2);
      return true;
   }

   public boolean charTyped(char c, int mods) {
      return this.search.isFocused() && this.search.charTyped(c, mods);
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (this.search.isFocused()) {
         if (key != 256 && key != 257) {
            return this.search.keyPressed(key, scan, mods);
         } else {
            this.search.setFocused(false);
            return true;
         }
      } else if (Client.OPEN.matches(key, scan)) {
         this.onClose();
         return true;
      } else if (key >= 49 && key <= 54) {
         this.equip(key - 49);
         return true;
      } else if (key == 257) {
         this.learn();
         return true;
      } else if (key == 70 && hasControlDown()) {
         this.search.setFocused(true);
         return true;
      } else if ((key == 265 || key == 264) && !this.rows.isEmpty()) {
         this.chosen = this.rows.get(Math.clamp((long)(this.rows.indexOf(this.chosen) + (key == 265 ? -1 : 1)), 0, this.rows.size() - 1));
         this.reveal(this.chosen);
         return true;
      } else {
         return super.keyPressed(key, scan, mods);
      }
   }
}
