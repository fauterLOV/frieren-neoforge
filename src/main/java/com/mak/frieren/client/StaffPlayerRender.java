package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.util.StaffAimState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Item/anchor context is scoped to this player, not the last entity rendered. */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, value = Dist.CLIENT)
public final class StaffPlayerRender {
    private StaffPlayerRender() {}
    @SubscribeEvent public static void before(RenderPlayerEvent.Pre event) {
        StaffItemRenderer.pushHolder(false, StaffAimState.phase(event.getEntity()), event.getEntity().getId());
        StaffItemRenderer.thirdPersonPose(null);
    }
    @SubscribeEvent public static void after(RenderPlayerEvent.Post event) {
        StaffItemRenderer.popHolder();
    }
}
