package dev.xelking.frieren;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.container.SpellContainer.ContentType;
import net.spell_engine.internals.container.SpellContainerSource;

public final class Catalog {
   public static final List<String> START = List.of("zoltraak", "barrier", "flight", "heal", "meadow", "sense");
   public static final String CHAPTERS = "BCKPGHSXM";
   public static final List<Catalog.Entry> ALL;
   public static final Map<String, Catalog.Entry> BY_ID;

   public static Catalog.Entry get(ResourceLocation key) {
      return "frieren_magic".equals(key.getNamespace()) ? BY_ID.get(key.getPath()) : null;
   }

   public static List<String> read(ItemStack stack) {
      SpellContainer c = SpellContainerHelper.containerFromItemStack(stack);
      if (c != null && c.spell_ids().size() == START.size()) {
         List<String> ids = new ArrayList<>();

         for (String raw : c.spell_ids()) {
            ResourceLocation key = ResourceLocation.tryParse(raw);
            if (key == null || get(key) == null || ids.contains(key.getPath())) {
               return START;
            }

            ids.add(key.getPath());
         }

         return List.copyOf(ids);
      } else {
         return START;
      }
   }

   public static ItemStack bind(ItemStack stack, List<String> loadout) {
      if (loadout.size() == 6 && new HashSet<>(loadout).size() == 6 && BY_ID.keySet().containsAll(loadout)) {
         ItemStack result = stack.copy();
         result.set(
            SpellDataComponents.SPELL_CONTAINER,
            new SpellContainer(ContentType.CONTAINED, "", "", 6, loadout.stream().map(id -> Frieren.id(id).toString()).toList())
         );
         return result;
      } else {
         throw new IllegalArgumentException("Expected six different spells");
      }
   }

   static void refresh(ServerPlayer player) {
      SpellContainerSource.setDirty(player, SpellContainerSource.MAIN_HAND);
      SpellContainerSource.update(player);
   }

   private Catalog() {
   }

   static {
      Map<String, Catalog.Entry> map = new LinkedHashMap<>();

      String line;
      try (BufferedReader in = new BufferedReader(
            new InputStreamReader(Objects.requireNonNull(Catalog.class.getResourceAsStream("/frieren_magic_catalog.tsv")), StandardCharsets.UTF_8)
         )) {
         while ((line = in.readLine()) != null) {
            String[] f = line.split("\t");
            Catalog.Entry e = new Catalog.Entry(
               map.size(),
               f[0],
               f[1],
               Integer.parseInt(f[2]),
               Float.parseFloat(f[3]),
               Float.parseFloat(f[4]),
               Integer.parseInt(f[5]),
               f[6],
               Integer.parseInt(f[7]),
               f[8]
            );
            if (map.put(e.id(), e) != null) {
               throw new IOException("Duplicate: " + e.id());
            }
         }
      } catch (IOException var7) {
         throw new ExceptionInInitializerError(var7);
      }

      ALL = List.copyOf(map.values());
      BY_ID = Map.copyOf(map);
   }

   public static record Entry(int index, String code, String id, int mana, float cast, float cooldown, int reach, String motif, int price, String school) {
      public char chapter() {
         return this.code.charAt(0);
      }

      public ResourceLocation key() {
         return Frieren.id(this.id);
      }

      public Component name() {
         return Component.translatable("spell.frieren_magic." + this.id + ".name");
      }

      public Component detail() {
         return Component.translatable("spell.frieren_magic." + this.id + ".description");
      }

      public ResourceLocation icon() {
         return Frieren.id("textures/spell/" + this.id + ".png");
      }
   }
}
