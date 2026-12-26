package dev.xelking.frieren.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.Frieren;
import dev.xelking.frieren.Network;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre;
import net.spell_engine.internals.casting.SpellCast.Process;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class Effects {
   private static final List<Effects.Live> active = new ArrayList<>();
   private static final List<Effects.Pin> pins = new ArrayList<>();
   private static final Set<String> FIELDS = Set.of("dome", "vortex", "gold", "chaos", "tod", "mist");
   private static final Matrix4f projection = new Matrix4f();
   private static Vec3 eye = Vec3.ZERO;
   private static Level world;
   private static long clock;
   private static boolean projected;

   static float gilding(Entity e, float partialTick) {
      for (int i = active.size() - 1; i >= 0; i--) {
         Effects.Live live = active.get(i);
         if (live.fx.entity() == e.getId() && live.fx.kind().equals("aura:gold")) {
            float growth = Math.clamp(((float)clock + partialTick - (float)live.born) / 7.0F, 0.0F, 1.0F);
            float end = Math.clamp(((float)(live.until - clock) - partialTick) / 6.0F, 0.0F, 1.0F);
            return Math.min(growth * growth * (3.0F - 2.0F * growth), end);
         }
      }

      return 0.0F;
   }

   static void clear() {
      active.clear();
      pins.clear();
      Trails.shots.clear();
      world = null;
      clock = 0L;
      projected = false;
   }

   static boolean ready() {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != world) {
         clear();
         world = level;
      }

      return world != null;
   }

   static void tick() {
      if (ready()) {
         clock++;
         active.removeIf(s -> s.until <= clock);
         pins.removeIf(m -> m.end <= clock);
         Trails.shots.removeIf(Trails.Trail::update);
      }
   }

   static void accept(Network.Visual v) {
      if (ready()) {
         if (v.kind().equals("trace")) {
            // Multiple spells can share a recorded position, but need only one marker there.
            for (Live live : active) {
               if (live.fx.kind().equals("trace") && live.fx.from().distanceToSqr(v.from()) < .01) {
                  live.renew(v);
                  return;
               }
            }
         }
         if (v.kind().startsWith("aura:")) {
            if (v.ticks() > 0) {
               for (Effects.Live live : active) {
                  if (live.fx.entity() == v.entity() && live.fx.kind().equals(v.kind()) && v.width() <= live.fx.width()) {
                     live.renew(v);
                     return;
                  }
               }
            }

            active.removeIf(l -> v.entity() == l.fx.entity() && v.kind().equals(l.fx.kind()));
            if (v.ticks() <= 0) {
               return;
            }
         }

         if (v.ticks() <= 0) {
            if (FIELDS.contains(v.kind())) {
               active.removeIf(l -> v.kind().equals(l.fx.kind()) && v.from().distanceToSqr(l.fx.from()) < 0.001 && v.width() == l.fx.width());
            }
         } else {
            if (v.entity() >= 0) {
               active.removeIf(sx -> {
                  if (sx.fx.entity() == v.entity()) {
                     if (sx.fx.kind().equals(v.kind())) {
                        return true;
                     }

                     String var2x = v.kind();
                     switch (var2x) {
                        case "release":
                           if (Set.of("sleep", "prison", "cage").contains(sx.fx.kind())) {
                              return true;
                           }
                           break;
                        case "break":
                           if (sx.fx.kind().equals("shield") || sx.fx.kind().equals("cloak")) {
                              return true;
                           }
                           break;
                        case "unmask":
                           if (sx.fx.kind().equals("guise")) {
                              return true;
                           }
                           break;
                        case "ungild":
                           if (sx.fx.kind().equals("gild")) {
                              return true;
                           }
                     }
                  }

                  return false;
               });
            }

            if (FIELDS.contains(v.kind())) {
               for (Effects.Live s : active) {
                  if (s.fx.kind().equals(v.kind()) && s.fx.from().distanceToSqr(v.from()) < 0.001 && s.fx.width() == v.width()) {
                     s.renew(v);
                     return;
                  }
               }
            }

            if (active.size() >= 192) {
               active.removeFirst();
            }

            active.add(new Effects.Live(v));
         }
      }
   }

   static void mark(Network.Mark m) {
      if (ready()) {
         pins.removeIf(p -> m.entity() >= 0 ? p.mark.entity() == m.entity() : m.at().equals(p.mark.at()) && m.label().equals(p.mark.label()));
         if (pins.size() >= 32) {
            pins.removeFirst();
         }

         pins.add(new Effects.Pin(m, clock + (long)m.ticks()));
      }
   }

   static void guise(Pre ev) {
      Player player = ev.getEntity();
      if (!player.isInvisible()) {
         for (Effects.Live s : active) {
            if (s.fx.entity() == player.getId() && s.fx.kind().equals("aura:guise")) {
               if (s.trader == null) {
                  s.trader = (WanderingTrader)EntityType.WANDERING_TRADER.create(player.level());
               }

               WanderingTrader t = s.trader;
               if (t == null) {
                  return;
               }

               t.tickCount = player.tickCount;
               t.setPos(player.position());
               t.yBodyRot = player.yBodyRot;
               t.yBodyRotO = player.yBodyRotO;
               t.yHeadRot = player.yHeadRot;
               t.yHeadRotO = player.yHeadRotO;
               t.setXRot(player.getXRot());
               t.xRotO = player.xRotO;
               Minecraft.getInstance()
                  .getEntityRenderDispatcher()
                  .getRenderer(t)
                  .render(t, player.getYRot(), ev.getPartialTick(), ev.getPoseStack(), ev.getMultiBufferSource(), ev.getPackedLight());
               ev.setCanceled(true);
               return;
            }
         }
      }
   }

   static void render(RenderLevelStageEvent ev) {
      if (ev.getStage() == Stage.AFTER_PARTICLES && ready()) {
         eye = ev.getCamera().getPosition();
         if (!pins.isEmpty()) {
            projection.set(ev.getProjectionMatrix()).mul(ev.getModelViewMatrix());
            projected = true;
         }

         LocalPlayer user = Minecraft.getInstance().player;
         Process process = user instanceof net.spell_engine.internals.casting.SpellCaster.Entity mage
               && user.getMainHandItem().getItem() instanceof Frieren.Staff ? mage.getSpellCastProcess() : null;
         Catalog.Entry preparing = process == null ? null : process.spell().unwrapKey().map(k -> Catalog.get(k.location())).orElse(null);
         boolean flying = user != null && user.isAlive() && !user.isSpectator()
               && (Client.profile.mode() & 1) != 0 && user.getAbilities().flying;
         if (!active.isEmpty() || !Trails.shots.isEmpty() || preparing != null || flying) {
            float pt = ev.getPartialTick().getGameTimeDeltaPartialTick(false);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, Brush.TEXTURE);

            try {
               BufferBuilder buf = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
               Runes ink = new Runes(buf, ev.getPoseStack().last().pose(), eye);
               // The release packet may arrive before Spell Engine clears its charge process.
               if (preparing != null && process.length() > 0) {
                  int ticks = process.spellCastTicksSoFar(world.getGameTime());
                  // A previous shot must never suppress a fresh charge of the same spell.
                  String key = "cast:" + preparing.id();
                  boolean released = active.stream().anyMatch(s -> s.fx.entity() == user.getId()
                        && key.equals(s.fx.kind()) && clock - s.born < ticks);
                  if (!released) {
                     double elapsed = Math.max(0, ticks + (double)pt);
                     ink.gather(preparing, process.spell().value().tier, user, pt, elapsed, Math.min(1, elapsed / process.length()));
                  }
               }

               for (Trails.Trail trail : Trails.shots) {
                  if (trail.id != null && ink.remaining > 0) {
                     ink.missile(trail, pt);
                  }
               }

               if (flying) Updraft.hover(ink, user.getPosition(pt), user.getViewYRot(pt), clock + (double)pt);
               for (int i = active.size() - 1; i >= 0 && ink.remaining > 0; i--) {
                  Effects.Live s = active.get(i);
                  Network.Visual v = s.fx;
                  boolean fixed = v.kind().startsWith("cast:");
                  Entity e = v.entity() >= 0 ? world.getEntity(v.entity()) : null;
                  if (flying && e == user && v.kind().equals("lift")) continue;
                  if (fixed || v.entity() < 0 || e != null && e.isAlive()) {
                     ink.draw(s, e, pt, (clock - s.born) + (double)pt, (double)((float)(s.until - clock) - pt));
                  }
               }

               MeshData mesh = buf.build();
               if (mesh != null) {
                  BufferUploader.drawWithShader(mesh);
               }
            } finally {
               RenderSystem.enableCull();
               RenderSystem.depthMask(true);
               RenderSystem.disableBlend();
            }
         }
      }
   }

   static String label(String raw) {
      if (raw.startsWith("@")) {
         int slash = raw.indexOf(47);
         if (slash > 1) {
            Catalog.Entry s = Catalog.BY_ID.get(raw.substring(1, slash));
            if (s != null) {
               String secs = raw.substring(slash + 1);
               return s.name().getString() + (secs.equals("0") ? "" : " · " + Frieren.tr("duration", secs).getString());
            }
         }
      }

      return raw;
   }

   static void locations(GuiGraphics g, Minecraft mc) {
      if (projected && !pins.isEmpty() && mc.level == world) {
         int w = g.guiWidth();
         int h = g.guiHeight();
         List<int[]> occupied = new ArrayList<>();

         for (int n = pins.size() - 1; n >= 0 && occupied.size() < 12; n--) {
            Network.Mark pin = pins.get(n).mark;
            Entity entity = pin.entity() < 0 ? null : world.getEntity(pin.entity());
            if (pin.entity() < 0 || entity != null && entity.isAlive()) {
               Vec3 at = entity == null ? pin.at() : entity.position().add(0.0, (double)entity.getBbHeight() + 0.4, 0.0);
               Vec3 d = at.subtract(eye);
               Vector4f q = projection.transform(new Vector4f((float)d.x, (float)d.y, (float)d.z, 1.0F));
               float z = Math.max(0.01F, Math.abs(q.w));
               float dx = q.x / z;
               float dy = -q.y / z;
               if (q.w <= 0.0F) {
                  dx = Math.copySign(Math.max(1.25F, Math.abs(dx)), dx);
               }

               String title = mc.font.plainSubstrByWidth(label(pin.label()), 95);
               Component name = Client.body(Component.literal(title + " · " + Math.round(at.distanceTo(mc.player.position())) + " m"));
               int width = Math.min(mc.font.width(name) + 16, w - 12);
               float edge = Math.max(1.0F, Math.max(Math.abs(dx) / (1.0F - ((float)width + 5.0F) / (float)w), Math.abs(dy) / 0.68F));
               int x = Math.clamp((long)((int)((1.0F + dx / edge) * (float)w * 0.5F) - width / 2), 4, w - 4 - width);
               int y = Math.clamp((long)((int)((1.0F + dy / edge) * (float)h * 0.5F) - 12), 36, h - 60);

               for (int tries = 0; tries < 5; tries++) {
                  boolean overlap = false;

                  for (int[] rect : occupied) {
                     if (x < rect[1] + 2 && rect[0] < x + width + 2 && Math.abs(y - rect[2]) < 15) {
                        overlap = true;
                        break;
                     }
                  }

                  if (!overlap) {
                     break;
                  }

                  y += y < h / 2 ? 16 : -16;
                  if (tries == 4) {
                     y = -1;
                  }
               }

               if (y >= 0) {
                  occupied.add(new int[]{x, x + width, y});
                  Client.panel(g, x, y, width, 13, -652465850);
                  int tint = 0xFF000000 | pin.color();
                  boolean right = edge > 1.0F && dx > 0.0F;
                  int u = right ? x + width - 7 : x + 6;
                  if (edge > 1.0F) {
                     for (int k = -2; k <= 2; k++) {
                        int offset = (right ? 1 : -1) * (1 - Math.abs(k));
                        g.fill(u + offset, y + 6 + k, u + offset + 2, y + 7 + k, tint);
                     }
                  } else {
                     g.fill(u - 2, y + 5, u + 3, y + 8, tint);
                     g.fill(u - 1, y + 4, u + 2, y + 9, tint);
                  }

                  g.drawString(mc.font, name, x + (right ? 5 : 12), y + 2, -778, false);
               }
            }
         }
      }
   }

   static Live release(Entity owner, String id) {
      if (owner == null) return null;
      String kind = "cast:" + id;
      for (Live effect : active) {
         if (effect.fx.entity() == owner.getId() && effect.fx.kind().equals(kind)) return effect;
      }
      return null;
   }

   private Effects() {
   }

   static final class Live {
      Network.Visual fx;
      Vec3 launch;
      final long born = Effects.clock;
      long until;
      WanderingTrader trader;
      List<Effects.Panel> tiles;
      Vec3[] terrain;
      long rescan;

      Live(Network.Visual v) {
         this.renew(v);
      }

      Vec3 castOrigin(Entity caster, float partialTick, Vec3 eye) {
         if (launch == null) {
            Vec3 normal = fx.to().subtract(fx.from()).normalize();
            launch = caster == null ? fx.from() : Sigils.anchor(caster, partialTick, normal, eye);
            if (launch.distanceToSqr(fx.from()) > 9) launch = fx.from();
         }
         return launch;
      }

      void renew(Network.Visual v) {
         this.fx = v;
         this.until = Effects.clock + (long)v.ticks();
      }
   }

   static record Panel(Vec3 at, Vec3 normal, double distance) {
   }

   static record Pin(Network.Mark mark, long end) {
   }
}
