package com.mak.frieren.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/** Shader registrations for the shared Frieren Spells style beam language. */
@EventBusSubscriber(modid = "frieren", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FrierenShaders {
    public static ShaderInstance ZOLTRAAK_BEAM;
    public static ShaderInstance BLACK_ZOLTRAAK_BEAM;
    public static ShaderInstance ZOLTRAAK_CIRCLE;
    public static ShaderInstance ZOLTRAAK_IMPACT;
    public static ShaderInstance VOLLZANBEL;
    public static ShaderInstance JUDRADJIM;
    public static ShaderInstance VOLLZANBEL_LIGHT;
    public static ShaderInstance JUDRADJIM_LIGHT;

    private FrierenShaders() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        register(event, "zoltraak_beam", shader -> ZOLTRAAK_BEAM = shader);
        register(event, "black_zoltraak_beam", shader -> BLACK_ZOLTRAAK_BEAM = shader);
        register(event, "zoltraak_circle", shader -> ZOLTRAAK_CIRCLE = shader);
        register(event, "zoltraak_impact", shader -> ZOLTRAAK_IMPACT = shader);
        register(event, "vollzanbel", shader -> VOLLZANBEL = shader);
        register(event, "judradjim", shader -> JUDRADJIM = shader);
        register(event, "vollzanbel_light", shader -> VOLLZANBEL_LIGHT = shader);
        register(event, "judradjim_light", shader -> JUDRADJIM_LIGHT = shader);
    }

    private static void register(RegisterShadersEvent event, String name,
                                 java.util.function.Consumer<ShaderInstance> onLoaded) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath("frieren", name),
                    DefaultVertexFormat.POSITION_TEX_COLOR), onLoaded);
        } catch (IOException e) {
            throw new RuntimeException("Unable to load Frieren shader " + name, e);
        }
    }
}
