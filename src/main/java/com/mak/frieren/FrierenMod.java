package com.mak.frieren;

import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.entity.FrierenEntities;
import com.mak.frieren.item.FrierenItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Frieren: The Last Journey.
 *
 * A companion mod: an elf mage who travels with you, remembers what you did,
 * fights beside you, and guides the souls of the fallen to their final rest.
 */
@Mod(FrierenMod.MOD_ID)
public class FrierenMod {
    public static final String MOD_ID = "frieren";
    public static final Logger LOG = LoggerFactory.getLogger("Frieren");

    public FrierenMod(IEventBus modBus, ModContainer container) {
        FrierenEntities.ENTITY_TYPES.register(modBus);
        com.mak.frieren.luggage.Suitcase.register(modBus);
        FrierenItems.ITEMS.register(modBus);
        FrierenItems.TABS.register(modBus);
        com.mak.frieren.item.FrierenComponents.COMPONENTS.register(modBus);
        com.mak.frieren.effect.FrierenEffects.EFFECTS.register(modBus);
        com.mak.frieren.compat.Compat.registerIronHooks();
        modBus.addListener(com.mak.frieren.network.StaffShotPayload::register);
        modBus.addListener(com.mak.frieren.network.StaffTeleportPayload::register);
        modBus.addListener(com.mak.frieren.network.SorganeilSyncPayload::register);
        modBus.addListener(com.mak.frieren.network.ReelseidenFxPayload::register);
        modBus.addListener(com.mak.frieren.network.ReelseidenSlicePayload::register);
        modBus.addListener(com.mak.frieren.network.JudradjimFxPayload::register);
        modBus.addListener(com.mak.frieren.network.VollzanbelFxPayload::register);
        modBus.addListener(com.mak.frieren.network.DetoxFxPayload::register);
        modBus.addListener(com.mak.frieren.network.DiagnosisFxPayload::register);
        modBus.addListener(com.mak.frieren.network.SharpWireFxPayload::register);
        modBus.addListener(com.mak.frieren.network.IdentifyPoisonFxPayload::register);
        modBus.addListener(com.mak.frieren.network.ThreeSpearsFxPayload::register);
        modBus.addListener(com.mak.frieren.network.NephtyrFxPayload::register);
        modBus.addListener(com.mak.frieren.network.CatastraviaFxPayload::register);
        modBus.addListener(com.mak.frieren.network.ManaSyncPayload::register);
        modBus.addListener(com.mak.frieren.network.LearnedSpellsPayload::register);
        modBus.addListener(com.mak.frieren.network.DefenseFxPayload::register);
        modBus.addListener(com.mak.frieren.network.ZoltraakFxPayload::register);
        modBus.addListener(com.mak.frieren.network.FlowerFieldFxPayload::register);
        modBus.addListener(com.mak.frieren.network.MikheitFxPayload::register);

        container.registerConfig(ModConfig.Type.COMMON, FrierenConfig.SPEC);

        LOG.info("Frieren is setting out on the road again.");
    }
}
