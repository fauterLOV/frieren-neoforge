package com.mak.frieren.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Applies the addon mixin only when the addon is installed.
 *
 * The check used to happen in onLoad, which runs while mixin configs are still
 * being prepared — early enough that ModList may not answer yet. A false there
 * failed silently: the beam simply kept the addon's own direction, and the only
 * symptom was a shot that visibly missed while the damage still landed. It is
 * resolved on first use now, and logged either way, so the log can prove which
 * path was taken.
 */
public class FrierenMixinPlugin implements IMixinConfigPlugin {

    private static Boolean addonPresent;

    @Override
    public void onLoad(String mixinPackage) {
        // Deliberately empty: see shouldApplyMixin.
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // Only the beam mixin depends on the addon. The player's arm pose is ours
        // alone, so gating everything on the addon would have silently disabled it
        // on any install without frierenvoid.
        if (!mixinClassName.endsWith("ZoltraakBeamMixin")) return true;

        if (addonPresent == null) {
            // ModList is not populated yet when this runs, so asking it always
            // answered "false" and the mixin was skipped without a word — the
            // beam then kept the addon's own direction and visibly missed. A
            // classpath lookup needs no mod state, and asking for the resource
            // does not load the class (Class.forName would, which is what the
            // old comment here was rightly afraid of).
            ClassLoader loader = FrierenMixinPlugin.class.getClassLoader();
            boolean byResource = loader.getResource("com/frierenvoid/ZoltraakEntity.class") != null;

            boolean byModList = false;
            try {
                byModList = net.neoforged.fml.ModList.get().isLoaded("frierenvoid");
            } catch (Throwable ignored) {
                // Not ready yet; the resource check is the one that counts.
            }

            addonPresent = byResource || byModList;

            org.slf4j.LoggerFactory.getLogger("Frieren/mixin").info(
                    "Zoltraak beam mixin: applying = {} (classpath={}, modlist={})",
                    addonPresent, byResource, byModList);
        }
        return addonPresent;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
