package dev.xelking.frieren;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Resonance {
   static void register(IEventBus bus) {
      DeferredRegister<SoundEvent> sounds = DeferredRegister.create(Registries.SOUND_EVENT, "frieren_magic");

      try (BufferedReader in = new BufferedReader(
            new InputStreamReader(Objects.requireNonNull(Resonance.class.getResourceAsStream("/frieren_magic_sounds.txt")), StandardCharsets.UTF_8)
         )) {
         in.lines().filter(s -> !s.isBlank()).forEach(key -> sounds.register(key, () -> SoundEvent.createVariableRangeEvent(Frieren.id(key))));
      } catch (IOException var7) {
         throw new ExceptionInInitializerError(var7);
      }

      sounds.register(bus);
   }

   static SoundEvent get(String name) {
      return (SoundEvent)BuiltInRegistries.SOUND_EVENT.get(Frieren.id(name));
   }

   private Resonance() {
   }
}
