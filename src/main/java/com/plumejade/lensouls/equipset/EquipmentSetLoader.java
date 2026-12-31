package com.plumejade.lensouls.equipset;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;
import java.util.TreeMap;

/**
 * 装备套装数据包加载器（S1）。
 * <p>
 * 扫描路径：{@code data/<namespace>/lensouls/equipment_sets/*.json}。
 * 首版正式规则目录留空；解析失败时指明文件与字段，并保留上一版有效表（当全部条目失败时）。
 */
public class EquipmentSetLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new Gson();
    private static final String FOLDER = "lensouls/equipment_sets";

    public EquipmentSetLoader() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, JsonElement> normalized = new TreeMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            normalized.put(entry.getKey().toString(), entry.getValue());
        }
        EquipmentSetRegistrySnapshot previous = EquipmentSetManager.engine().registry();
        EquipmentSetRegistrySnapshot next = EquipmentSetRegistrySnapshot.buildFromEntries(normalized, previous);
        for (String err : next.lastErrors()) {
            LenSouls.LOGGER.warn("[EquipSet] 规则加载错误: {}", err);
        }
        if (next.isEmpty()) {
            LenSouls.LOGGER.info("[EquipSet] 当前装备套装规则表为空（静默模式，无扫描开销）");
        } else {
            LenSouls.LOGGER.info("[EquipSet] 加载 {} 条装备套装规则（错误 {} 条）", next.size(), next.lastErrors().size());
        }
        EquipmentSetManager.onDefinitionsReloaded(next);
    }
}
