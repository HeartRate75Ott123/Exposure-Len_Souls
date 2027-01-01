package com.plumejade.lensouls.mixin.compat;

import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 兼容 Mixin 加载守卫：仅当对应可选模组存在时才应用对应定身兼容 Mixin。
 */
public final class CompatMixinPlugin implements IMixinConfigPlugin {

    private static final Map<String, String> REQUIRED_MODS = Map.ofEntries(
            Map.entry("RadiationBossStunMixin", "radiation_zone_reborn"),
            Map.entry("AzazelStunMixin", "netherman"),
            Map.entry("PaimonStunMixin", "wrathofpaimon"),
            Map.entry("ConfluenceBossStunMixin", "confluence"),
            Map.entry("HarshEncountersStunMixin", "harsh_encounters"),
            Map.entry("TheDecayBossStunMixin", "thedecay"),
            Map.entry("DevourerOfGodsStunMixin", "dog"),
            Map.entry("GytrinketShieldMixin", "gytrinket"),
            Map.entry("ChesedHpBridgeMixin", "fdbosses"),
            Map.entry("MalkuthHpBridgeMixin", "fdbosses"),
            Map.entry("GeburahHpBridgeMixin", "fdbosses"),
            Map.entry("SophisticatedCraftingMixin", "sophisticatedcore"),
            Map.entry("SophisticatedCraftingResultSlotMixin", "sophisticatedcore")
    );

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() { return null; }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        int dot = mixinClassName.lastIndexOf('.');
        String simple = dot >= 0 ? mixinClassName.substring(dot + 1) : mixinClassName;
        int dollar = simple.indexOf('$');
        if (dollar >= 0) simple = simple.substring(0, dollar);
        String modId = REQUIRED_MODS.get(simple);
        if (modId != null) {
            return FMLLoader.getLoadingModList().getModFileById(modId) != null;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() { return null; }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
