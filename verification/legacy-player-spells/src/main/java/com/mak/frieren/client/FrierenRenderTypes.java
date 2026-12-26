package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/** The light beam emits light outside its silhouette; the dark beam and seal use straight alpha. */
public abstract class FrierenRenderTypes extends RenderType {
    private static final TransparencyStateShard LIGHT_BEAM =
            new TransparencyStateShard("frieren_light_beam",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                    },
                    () -> {
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.disableBlend();
                    });

    public static final RenderType ZOLTRAAK_BEAM = spell("zoltraak_beam", () -> FrierenShaders.ZOLTRAAK_BEAM, LIGHT_BEAM, NO_TEXTURE);
    public static final RenderType VOLLZANBEL = spell("vollzanbel", () -> FrierenShaders.VOLLZANBEL, LIGHT_BEAM, NO_TEXTURE);
    public static final RenderType JUDRADJIM = spell("judradjim", () -> FrierenShaders.JUDRADJIM, LIGHT_BEAM, NO_TEXTURE);
    public static final RenderType VOLLZANBEL_LIGHT = spell("vollzanbel_light", () -> FrierenShaders.VOLLZANBEL_LIGHT,
            LIGHTNING_TRANSPARENCY, NO_TEXTURE);
    public static final RenderType JUDRADJIM_LIGHT = spell("judradjim_light", () -> FrierenShaders.JUDRADJIM_LIGHT,
            LIGHTNING_TRANSPARENCY, NO_TEXTURE);
    public static final RenderType BLACK_ZOLTRAAK_BEAM = spell("black_zoltraak_beam", () -> FrierenShaders.BLACK_ZOLTRAAK_BEAM,
            TRANSLUCENT_TRANSPARENCY, NO_TEXTURE);
    public static final RenderType ZOLTRAAK_CIRCLE = spell("zoltraak_circle", () -> FrierenShaders.ZOLTRAAK_CIRCLE,
            TRANSLUCENT_TRANSPARENCY, new TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                    FrierenMod.MOD_ID, "textures/entity/zoltraak_circle.png"), true, false));
    public static final RenderType ZOLTRAAK_IMPACT = spell("zoltraak_impact", () -> FrierenShaders.ZOLTRAAK_IMPACT,
            TRANSLUCENT_TRANSPARENCY, new TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                    FrierenMod.MOD_ID, "textures/entity/zoltraak_impact.png"), true, false));

    private FrierenRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size,
                               boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }

    private static RenderType spell(String name, Supplier<ShaderInstance> shader,
                                    TransparencyStateShard transparency, EmptyTextureStateShard texture) {
        CompositeState state = CompositeState.builder()
                .setShaderState(new ShaderStateShard(shader))
                .setTextureState(texture)
                .setTransparencyState(transparency)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false);
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 8192, false, false, state);
    }
}
