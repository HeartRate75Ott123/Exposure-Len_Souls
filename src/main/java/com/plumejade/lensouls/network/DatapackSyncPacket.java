package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.ArmorElementDefenseLoader;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.BossEntityLoader;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.config.PhotoSetDefs;
import com.plumejade.lensouls.config.PhotoSetLoader;
import com.plumejade.lensouls.config.StaffItemLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * S2C：数据包解析结果统一同步包。
 * <p>
 * 弱点倍率 / 攻击者活性 / 物品活性 / 照片套装成员 / 照片套装定义 / 首领清单（bosslist）
 * 这些 {@code SimpleJsonResourceReloadListener} 只在服务端 {@code AddReloadListenerEvent} 触发，
 * 多人客机进程从不执行，导致 Jade 面板、照片套装 tooltip 为空，以及首领套无法识别。
 * <p>
 * 服务端在 {@code OnDatapackSyncEvent}（玩家加入 + /reload）发送本包，
 * 客户端 handler 填充各加载器的静态缓存，实现多人下客户端数据一致。
 */
public class DatapackSyncPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<DatapackSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "datapack_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DatapackSyncPacket> STREAM_CODEC =
            StreamCodec.ofMember(DatapackSyncPacket::encode, DatapackSyncPacket::new);

    private final Map<ResourceLocation, Map<ElementDamage, Float>> weaknesses;
    private final Map<ResourceLocation, Map<ElementDamage, Integer>> attackerElement;
    private final Map<ResourceLocation, Map<ElementDamage, Integer>> itemElementActivity;
    private final Map<ResourceLocation, Map<ElementDamage, Integer>> gunElementActivity;
    private final Map<ResourceLocation, Map<ElementDamage, Integer>> armorElementDefense;
    private final Map<ResourceLocation, List<String>> photoSetMembership;
    private final Map<String, PhotoSetDefs.SetDef> photoSetDefs;
    private final List<ResourceLocation> staffItems;
    private final List<ResourceLocation> bosses;
    private final List<com.plumejade.lensouls.reinforce.ReinforceMaterial> reinforceMaterials;
    private final java.util.Set<ResourceLocation> reinforceBlacklist;
    /** 羽毛槽「可放入物品」列表（选择界面给不可放入的物品盖红蒙版） */
    private final List<ResourceLocation> featherItems;
    /** Boss 阶层与韧性配置 */
    private final Map<String, com.plumejade.lensouls.boss.BossToughnessLoader.Entry> bossToughness;
    /** 数据驱动照片单卡显示信息（描述行 / 弱扩容 / 命中率 / 属性修饰） */
    private final Map<String, com.plumejade.lensouls.config.PhotoDefLoader.PhotoDef> photoDefs;
    /** 战斗阶位模组默认阶段（同步给客户端图鉴筛选用） */
    private final Map<String, Integer> combatModStages;
    /** 战斗阶位实体阶段覆写（同步给客户端图鉴筛选用） */
    private final Map<String, Integer> combatEntityStages;

    public DatapackSyncPacket(
            Map<ResourceLocation, Map<ElementDamage, Float>> weaknesses,
            Map<ResourceLocation, Map<ElementDamage, Integer>> attackerElement,
            Map<ResourceLocation, Map<ElementDamage, Integer>> itemElementActivity,
            Map<ResourceLocation, Map<ElementDamage, Integer>> gunElementActivity,
            Map<ResourceLocation, Map<ElementDamage, Integer>> armorElementDefense,
            Map<ResourceLocation, List<String>> photoSetMembership,
            Map<String, PhotoSetDefs.SetDef> photoSetDefs,
            List<ResourceLocation> staffItems,
            List<ResourceLocation> bosses,
            List<com.plumejade.lensouls.reinforce.ReinforceMaterial> reinforceMaterials,
            java.util.Set<ResourceLocation> reinforceBlacklist,
            List<ResourceLocation> featherItems,
            Map<String, com.plumejade.lensouls.boss.BossToughnessLoader.Entry> bossToughness,
            Map<String, com.plumejade.lensouls.config.PhotoDefLoader.PhotoDef> photoDefs,
            Map<String, Integer> combatModStages,
            Map<String, Integer> combatEntityStages) {
        this.weaknesses = weaknesses;
        this.attackerElement = attackerElement;
        this.itemElementActivity = itemElementActivity;
        this.gunElementActivity = gunElementActivity;
        this.armorElementDefense = armorElementDefense;
        this.photoSetMembership = photoSetMembership;
        this.photoSetDefs = photoSetDefs;
        this.staffItems = staffItems;
        this.bosses = bosses;
        this.reinforceMaterials = reinforceMaterials;
        this.reinforceBlacklist = reinforceBlacklist;
        this.featherItems = featherItems;
        this.bossToughness = bossToughness;
        this.photoDefs = photoDefs;
        this.combatModStages = combatModStages;
        this.combatEntityStages = combatEntityStages;
    }

    /**
     * 构造当前服务端解析结果的同步包。
     * <p>
     * 供 OnDatapackSyncEvent（/reload 广播 + 常规加入）、玩家登录显式推送、
     * 以及客户端 C2S 拉取应答三处共用，保证发往客户端的是同一份全量快照。
     */
    public static DatapackSyncPacket build() {
        return new DatapackSyncPacket(
                DataPackLoader.allWeaknesses(),
                AttackerElementLoader.allMappings(),
                ItemElementActivityLoader.allMappings(),
                ItemElementActivityLoader.allGunMappings(),
                ArmorElementDefenseLoader.allMappings(),
                PhotoSetLoader.getAll(),
                PhotoSetDefs.allMap(),
                StaffItemLoader.allStaffs(),
                BossEntityLoader.allBosses(),
                com.plumejade.lensouls.reinforce.ReinforceDataLoader.allMaterials(),
                com.plumejade.lensouls.reinforce.ReinforceDataLoader.allBlacklist(),
                com.plumejade.lensouls.feather.FeatherSlotLoader.supportedIds(),
                com.plumejade.lensouls.boss.BossToughnessLoader.allEntries(),
                com.plumejade.lensouls.config.PhotoDefLoader.allMap(),
                com.plumejade.lensouls.combat.CombatTierLoader.allModStages(),
                com.plumejade.lensouls.combat.CombatTierLoader.allEntityStageOverrides());
    }

    private DatapackSyncPacket(RegistryFriendlyByteBuf buf) {
        this.weaknesses = decodeWeakness(buf);
        this.attackerElement = decodeElementInt(buf);
        this.itemElementActivity = decodeElementInt(buf);
        this.gunElementActivity = decodeElementInt(buf);
        this.armorElementDefense = decodeElementInt(buf);
        this.photoSetMembership = decodeStringList(buf);
        this.photoSetDefs = decodeSetDefs(buf);
        int staffSize = buf.readVarInt();
        List<ResourceLocation> staffs = new ArrayList<>(staffSize);
        for (int i = 0; i < staffSize; i++) staffs.add(buf.readResourceLocation());
        this.staffItems = List.copyOf(staffs);
        int bossSize = buf.readVarInt();
        List<ResourceLocation> bossList = new ArrayList<>(bossSize);
        for (int i = 0; i < bossSize; i++) bossList.add(buf.readResourceLocation());
        this.bosses = List.copyOf(bossList);
        this.reinforceMaterials = com.plumejade.lensouls.reinforce.ReinforceMaterial.decodeAll(buf);
        int blacklistSize = buf.readVarInt();
        java.util.Set<ResourceLocation> blacklist = new java.util.LinkedHashSet<>();
        for (int i = 0; i < blacklistSize; i++) blacklist.add(buf.readResourceLocation());
        this.reinforceBlacklist = java.util.Set.copyOf(blacklist);
        int featherSize = buf.readVarInt();
        List<ResourceLocation> featherList = new ArrayList<>(featherSize);
        for (int i = 0; i < featherSize; i++) featherList.add(buf.readResourceLocation());
        this.featherItems = List.copyOf(featherList);
        int btSize = buf.readVarInt();
        Map<String, com.plumejade.lensouls.boss.BossToughnessLoader.Entry> btMap = new HashMap<>(btSize);
        for (int i = 0; i < btSize; i++) {
            String k = buf.readUtf();
            btMap.put(k, new com.plumejade.lensouls.boss.BossToughnessLoader.Entry(
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        }
        this.bossToughness = Map.copyOf(btMap);
        int pdSize = buf.readVarInt();
        Map<String, com.plumejade.lensouls.config.PhotoDefLoader.PhotoDef> pdMap = new HashMap<>(pdSize);
        for (int i = 0; i < pdSize; i++) {
            String eid = buf.readUtf();
            int lc = buf.readVarInt();
            List<String> lines = new ArrayList<>(lc);
            for (int j = 0; j < lc; j++) lines.add(buf.readUtf());
            double hit = buf.readDouble();
            int slot = buf.readVarInt();
            int ac = buf.readVarInt();
            List<com.plumejade.lensouls.config.PhotoDefLoader.AttrDef> attrs = new ArrayList<>(ac);
            for (int j = 0; j < ac; j++) {
                attrs.add(new com.plumejade.lensouls.config.PhotoDefLoader.AttrDef(
                        buf.readUtf(), buf.readDouble(), buf.readUtf()));
            }
            pdMap.put(eid, new com.plumejade.lensouls.config.PhotoDefLoader.PhotoDef(
                    eid, List.copyOf(lines), hit, slot, List.of(), List.copyOf(attrs),
                    java.util.Set.of(), List.of(), 1f, 1f, 1f,
                    buf.readBoolean()
                            ? new com.plumejade.lensouls.config.PhotoDefLoader.BarrageDef(
                                    "SYNCED", 0f, 0f, 0, 1f, 1, 0f, 0f, "", null, 0, 0, 0, null)
                            : null));
        }
        this.photoDefs = Map.copyOf(pdMap);
        int modStageSize = buf.readVarInt();
        Map<String, Integer> msMap = new HashMap<>(modStageSize);
        for (int i = 0; i < modStageSize; i++) {
            msMap.put(buf.readUtf(), buf.readVarInt());
        }
        this.combatModStages = Map.copyOf(msMap);
        int entStageSize = buf.readVarInt();
        Map<String, Integer> esMap = new HashMap<>(entStageSize);
        for (int i = 0; i < entStageSize; i++) {
            esMap.put(buf.readUtf(), buf.readVarInt());
        }
        this.combatEntityStages = Map.copyOf(esMap);
    }

    // ========== 编码 ==========

    private void encode(RegistryFriendlyByteBuf buf) {
        encodeWeakness(buf, weaknesses);
        encodeElementInt(buf, attackerElement);
        encodeElementInt(buf, itemElementActivity);
        encodeElementInt(buf, gunElementActivity);
        encodeElementInt(buf, armorElementDefense);
        encodeStringList(buf, photoSetMembership);
        encodeSetDefs(buf, photoSetDefs);
        buf.writeVarInt(staffItems.size());
        for (ResourceLocation id : staffItems) buf.writeResourceLocation(id);
        buf.writeVarInt(bosses.size());
        for (ResourceLocation id : bosses) buf.writeResourceLocation(id);
        com.plumejade.lensouls.reinforce.ReinforceMaterial.encodeAll(buf, reinforceMaterials);
        buf.writeVarInt(reinforceBlacklist.size());
        for (ResourceLocation id : reinforceBlacklist) buf.writeResourceLocation(id);
        buf.writeVarInt(featherItems.size());
        for (ResourceLocation id : featherItems) buf.writeResourceLocation(id);
        buf.writeVarInt(bossToughness.size());
        for (var e : bossToughness.entrySet()) {
            buf.writeUtf(e.getKey());
            var v = e.getValue();
            buf.writeVarInt(v.tier());
            buf.writeVarInt(v.requiredHits());
            buf.writeVarInt(v.stunTicks());
            buf.writeVarInt(v.invincibleTicks());
        }
        buf.writeVarInt(photoDefs.size());
        for (var e : photoDefs.entrySet()) {
            var pd = e.getValue();
            buf.writeUtf(e.getKey());
            buf.writeVarInt(pd.lines().size());
            for (String l : pd.lines()) buf.writeUtf(l);
            buf.writeDouble(pd.hitChance());
            buf.writeVarInt(pd.weakSlotBonus());
            buf.writeVarInt(pd.attributes().size());
            for (var a : pd.attributes()) {
                buf.writeUtf(a.attrId());
                buf.writeDouble(a.amount());
                buf.writeUtf(a.op());
            }
            buf.writeBoolean(pd.barrage() != null);
        }
        buf.writeVarInt(combatModStages.size());
        for (var e : combatModStages.entrySet()) {
            buf.writeUtf(e.getKey());
            buf.writeVarInt(e.getValue());
        }
        buf.writeVarInt(combatEntityStages.size());
        for (var e : combatEntityStages.entrySet()) {
            buf.writeUtf(e.getKey());
            buf.writeVarInt(e.getValue());
        }
    }

    private static void encodeWeakness(RegistryFriendlyByteBuf buf,
                                       Map<ResourceLocation, Map<ElementDamage, Float>> map) {
        buf.writeVarInt(map.size());
        for (Map.Entry<ResourceLocation, Map<ElementDamage, Float>> e : map.entrySet()) {
            buf.writeResourceLocation(e.getKey());
            Map<ElementDamage, Float> inner = e.getValue();
            buf.writeVarInt(inner.size());
            for (Map.Entry<ElementDamage, Float> ie : inner.entrySet()) {
                buf.writeVarInt(ie.getKey().ordinal());
                buf.writeFloat(ie.getValue());
            }
        }
    }

    private static Map<ResourceLocation, Map<ElementDamage, Float>> decodeWeakness(RegistryFriendlyByteBuf buf) {
        int outer = buf.readVarInt();
        Map<ResourceLocation, Map<ElementDamage, Float>> map = new HashMap<>(outer);
        for (int i = 0; i < outer; i++) {
            ResourceLocation key = buf.readResourceLocation();
            int inner = buf.readVarInt();
            // 内层必须保序：弱点优先级 = 数据包书写顺序（WeaknessLensPhoto.weaknessElementOf），
            // HashMap/Map.copyOf 都会打散顺序，客户端重算时会退化成「平手取 fire」。
            Map<ElementDamage, Float> m = new java.util.LinkedHashMap<>(inner);
            for (int j = 0; j < inner; j++) {
                ElementDamage el = elementOf(buf.readVarInt());
                if (el == null) { buf.readFloat(); continue; }
                m.put(el, buf.readFloat());
            }
            map.put(key, java.util.Collections.unmodifiableMap(m));
        }
        return Map.copyOf(map);
    }

    private static void encodeElementInt(RegistryFriendlyByteBuf buf,
                                         Map<ResourceLocation, Map<ElementDamage, Integer>> map) {
        buf.writeVarInt(map.size());
        for (Map.Entry<ResourceLocation, Map<ElementDamage, Integer>> e : map.entrySet()) {
            buf.writeResourceLocation(e.getKey());
            Map<ElementDamage, Integer> inner = e.getValue();
            buf.writeVarInt(inner.size());
            for (Map.Entry<ElementDamage, Integer> ie : inner.entrySet()) {
                buf.writeVarInt(ie.getKey().ordinal());
                buf.writeVarInt(ie.getValue());
            }
        }
    }

    private static Map<ResourceLocation, Map<ElementDamage, Integer>> decodeElementInt(RegistryFriendlyByteBuf buf) {
        int outer = buf.readVarInt();
        Map<ResourceLocation, Map<ElementDamage, Integer>> map = new HashMap<>(outer);
        for (int i = 0; i < outer; i++) {
            ResourceLocation key = buf.readResourceLocation();
            int inner = buf.readVarInt();
            Map<ElementDamage, Integer> m = new HashMap<>(inner);
            for (int j = 0; j < inner; j++) {
                ElementDamage el = elementOf(buf.readVarInt());
                int v = buf.readVarInt();
                if (el != null) m.put(el, v);
            }
            map.put(key, Map.copyOf(m));
        }
        return Map.copyOf(map);
    }

    private static void encodeStringList(RegistryFriendlyByteBuf buf,
                                         Map<ResourceLocation, List<String>> map) {
        buf.writeVarInt(map.size());
        for (Map.Entry<ResourceLocation, List<String>> e : map.entrySet()) {
            buf.writeResourceLocation(e.getKey());
            List<String> inner = e.getValue();
            buf.writeVarInt(inner.size());
            for (String s : inner) buf.writeUtf(s);
        }
    }

    private static Map<ResourceLocation, List<String>> decodeStringList(RegistryFriendlyByteBuf buf) {
        int outer = buf.readVarInt();
        Map<ResourceLocation, List<String>> map = new HashMap<>(outer);
        for (int i = 0; i < outer; i++) {
            ResourceLocation key = buf.readResourceLocation();
            int inner = buf.readVarInt();
            List<String> list = new ArrayList<>(inner);
            for (int j = 0; j < inner; j++) list.add(buf.readUtf());
            map.put(key, List.copyOf(list));
        }
        return Map.copyOf(map);
    }

    private static void encodeSetDefs(RegistryFriendlyByteBuf buf, Map<String, PhotoSetDefs.SetDef> map) {
        buf.writeVarInt(map.size());
        for (Map.Entry<String, PhotoSetDefs.SetDef> e : map.entrySet()) {
            buf.writeUtf(e.getKey());
            PhotoSetDefs.SetDef def = e.getValue();
            buf.writeUtf(def.name());
            buf.writeUtf(def.desc());
            List<PhotoSetDefs.Tier> tiers = def.tiers();
            buf.writeVarInt(tiers.size());
            for (PhotoSetDefs.Tier t : tiers) {
                buf.writeVarInt(t.count());
                List<String> effects = t.effects();
                buf.writeVarInt(effects.size());
                for (String eff : effects) buf.writeUtf(eff);
                buf.writeBoolean(t.when() != null);
                if (t.when() != null) buf.writeUtf(t.when());
            }
        }
    }

    private static Map<String, PhotoSetDefs.SetDef> decodeSetDefs(RegistryFriendlyByteBuf buf) {
        int outer = buf.readVarInt();
        Map<String, PhotoSetDefs.SetDef> map = new HashMap<>(outer);
        for (int i = 0; i < outer; i++) {
            String id = buf.readUtf();
            String name = buf.readUtf();
            String desc = buf.readUtf();
            int tierCount = buf.readVarInt();
            List<PhotoSetDefs.Tier> tiers = new ArrayList<>(tierCount);
            for (int j = 0; j < tierCount; j++) {
                int count = buf.readVarInt();
                int effCount = buf.readVarInt();
                List<String> effects = new ArrayList<>(effCount);
                for (int k = 0; k < effCount; k++) effects.add(buf.readUtf());
                String when = buf.readBoolean() ? buf.readUtf() : null;
                tiers.add(new PhotoSetDefs.Tier(count, List.copyOf(effects), when));
            }
            map.put(id, new PhotoSetDefs.SetDef(id, name, desc, List.copyOf(tiers)));
        }
        return Map.copyOf(map);
    }

    private static ElementDamage elementOf(int ordinal) {
        if (ordinal < 0 || ordinal >= ElementDamage.ALL.size()) return null;
        return ElementDamage.ALL.get(ordinal);
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<DatapackSyncPacket> type() {
        return TYPE;
    }

    public static void handle(DatapackSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            DataPackLoader.setClientCache(packet.weaknesses);
            AttackerElementLoader.setClientCache(packet.attackerElement);
            ItemElementActivityLoader.setClientCache(packet.itemElementActivity);
            ItemElementActivityLoader.setClientGunCache(packet.gunElementActivity);
            ArmorElementDefenseLoader.setClientCache(packet.armorElementDefense);
            PhotoSetLoader.setClientCache(packet.photoSetMembership);
            PhotoSetDefs.setClientCache(packet.photoSetDefs);
            StaffItemLoader.setClientCache(packet.staffItems);
            BossEntityLoader.setClientCache(packet.bosses);
            com.plumejade.lensouls.reinforce.ReinforceDataLoader.setClientCache(
                    packet.reinforceMaterials, packet.reinforceBlacklist);
            com.plumejade.lensouls.feather.FeatherSlotLoader.setClientCache(packet.featherItems);
            com.plumejade.lensouls.boss.BossToughnessLoader.setClientCache(packet.bossToughness);
            com.plumejade.lensouls.config.PhotoDefLoader.setClientCache(packet.photoDefs);
            com.plumejade.lensouls.combat.CombatTierLoader.setClientStageCache(
                    packet.combatModStages, packet.combatEntityStages);
        });
    }
}
