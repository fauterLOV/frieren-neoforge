package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.*;

/** Client-only adapter. The original ZIP is a separate, unmodified dependency. */
final class BriefcasePack extends AbstractPackResources {
    private static final Map<String,String> ASSETS = Map.of(
            "models/block/travel_case.json", "models/item/briefcase.json");
    private final PackResources zip;

    private BriefcasePack(PackLocationInfo info, PackResources zip) {
        super(info);
        this.zip = zip;
    }

    static void register(AddPackFindersEvent event) {
        if (event.getPackType()!=PackType.CLIENT_RESOURCES) return;
        var path = FMLPaths.CONFIGDIR.get().resolve("frieren/packs/Briefcase_Bundle_backport.zip");
        var title = Component.literal("Bundles To Briefcases · Schmonda (CC BY 4.0) · Frieren");
        var info = new PackLocationInfo("frieren:briefcase",title,PackSource.BUILT_IN,Optional.empty());
        event.addRepositorySource(output -> {
            if (!Files.isRegularFile(path)) return;
            var source = new FilePackResources.FileResourcesSupplier(path);
            try (var view = new BriefcasePack(info,source.openPrimary(info))) {
                for (var key : ASSETS.keySet()) {
                    if (view.getResource(PackType.CLIENT_RESOURCES,ResourceLocation.fromNamespaceAndPath("frieren",key))==null) {
                        FrierenMod.LOG.warn("Missing briefcase resource {}; using default suitcase",key);
                        return;
                    }
                }
            }
            output.accept(new Pack(info,new Pack.ResourcesSupplier() {
                @Override public PackResources openPrimary(PackLocationInfo loc) {
                    return new BriefcasePack(loc,source.openPrimary(loc));
                }
                @Override public PackResources openFull(PackLocationInfo loc, Pack.Metadata meta) { return openPrimary(loc); }
            },new Pack.Metadata(title,PackCompatibility.COMPATIBLE,FeatureFlagSet.of(),List.of(),true),
                    new PackSelectionConfig(true,Pack.Position.TOP,true)));
        });
    }
    @Override public Set<String> getNamespaces(PackType type) {
        return type==PackType.CLIENT_RESOURCES ? Set.of("frieren") : Set.of();
    }
    @Override public IoSupplier<InputStream> getRootResource(String... path) { return null; }
    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation key) {
        String orig = ASSETS.get(key.getPath());
        if (type!=PackType.CLIENT_RESOURCES || !key.getNamespace().equals("frieren") || orig==null) return null;
        return zip.getResource(type,ResourceLocation.withDefaultNamespace(orig));
    }
    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput out) {
        if (!getNamespaces(type).contains(namespace)) return;
        for (var path : ASSETS.keySet()) if (path.startsWith(prefix)) {
            var key = ResourceLocation.fromNamespaceAndPath(namespace,path);
            var stream = getResource(type,key);
            if (stream!=null) out.accept(key,stream);
        }
    }
    @Override public void close() { zip.close(); }
}
