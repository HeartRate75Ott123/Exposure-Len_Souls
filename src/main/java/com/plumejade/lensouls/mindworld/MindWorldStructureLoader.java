package com.plumejade.lensouls.mindworld;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 一切唯心结构分类数据包加载器。
 * <p>
 * 路径：{@code data/<namespace>/lensouls/mindworld_structures/*.json}。
 * 首版正式目录留空（待汇流精简收口后填入结构名单），默认仅以 {@code minecraft:} 作为无玩家覆盖时的放行基线。
 */
public class MindWorldStructureLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new Gson();
    private static final String FOLDER = "lensouls/mindworld_structures";

    public MindWorldStructureLoader() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        if (entries.isEmpty()) {
            MindWorldManager.setRegistry(StructureCategoryRegistry.EMPTY);
            LenSouls.LOGGER.info("[MindWorld] 结构分类表为空（总开关={}）", MindWorldFeatureGate.isEnabled());
            return;
        }
        Map<String, StructureCategoryEntry> map = new TreeMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : entries.entrySet()) {
            if (!e.getValue().isJsonObject()) {
                LenSouls.LOGGER.warn("[MindWorld] 跳过非对象文件: {}", e.getKey());
                continue;
            }
            JsonObject obj = e.getValue().getAsJsonObject();
            String structureId = obj.has("structure_id") ? obj.get("structure_id").getAsString() : e.getKey().toString();
            String categoryId = obj.has("category") ? obj.get("category").getAsString() : "";
            String requiredStage = obj.has("required_stage") ? obj.get("required_stage").getAsString() : "";
            boolean baselineAllow = obj.has("baseline_allow") && obj.get("baseline_allow").getAsBoolean();
            String structureSetId = obj.has("structure_set") ? obj.get("structure_set").getAsString() : "";
            map.put(structureId, new StructureCategoryEntry(structureId, categoryId, requiredStage, baselineAllow, structureSetId));
        }
        MindWorldManager.setRegistry(new StructureCategoryRegistry(map, Set.of("minecraft")));
        LenSouls.LOGGER.info("[MindWorld] 已加载 {} 条结构分类定义（总开关={}）", map.size(), MindWorldFeatureGate.isEnabled());
    }
}
