package com.plumejade.lensouls.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * 核心战斗数值公式与倍率单一数据源加载器（支持 {@code /reload} 热重载）。
 * <p>
 * 路径：{@code data/lensouls/combat_formulas/*.json}。
 * 未加载或字段缺失时自动回退到不可变默认快照 {@link Snapshot#DEFAULT}，
 * 避免修改任何 Config 默认值或导致热路径空指针。
 */
public class CombatFormulasLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String FOLDER = "combat_formulas";

    public record Snapshot(
            float[] elementActivityCurve,
            float elementActivityHighStep,
            float armorElemDefPerLevel,
            float armorElemDefCap,
            float armorElemDefMatchMult,
            float suppressElemBonusPerLevel,
            double suppressToughPenPerLevel,
            double suppressToughPenCap,
            float weaknessMismatchCap,
            double penetrationHardCap,
            float tierDealtGap1,
            float tierDealtGap2Plus,
            float tierTakenGap1,
            float tierTakenGap2Plus,
            double[] rangedBarrageAtkCapByStage,
            long mistWindowTicks,
            float mistSurgeHpFraction,
            int mistBaseAmp,
            float mistExcessGain,
            int[] phantomPenDamage,
            double phantomSynergyDecay,
            float phantomMinionMult,
            boolean phantomApplyArmor,
            double phantomArmorBypassRatio,
            float soulDotDamageFraction,
            int soulDotTickInterval,
            int soulDotMinTickInterval,
            int soulDotTotalJumps,
            double roninPowerStrikeMult,
            double roninBaseStaminaPerTick,
            int xysBaseCooldownTicks,
            int xysParryWindowTicks,
            double xysRedGunSkillMult,
            double xysRedBowSkillMult,
            double xysRedMeleePerHitMult,
            double xysRedGunElemPerLevel,
            double xysRedGunReinfWeight,
            double[] xysRedGunStageFloor,
            double meleeMilestonePerCount,
            double meleeMilestoneCap,
            double ironGunDamagePerPoint,
            double ironMilestonePerCount,
            double ironMilestoneCap,
            double[] taczStageDamageMult,
            double taczReinforceDamagePerPoint,
            double taczReinforceCap,
            double taczReinforceArmorPenPerPoint,
            double taczReinforceArmorPenCap,
            Map<ResourceLocation, Double> taczGunOverrides
    ) {
        public static final Snapshot DEFAULT = new Snapshot(
                new float[]{0.0f, 0.8f, 1.4f, 2.2f, 3.2f, 4.5f},
                1.5f,
                0.22f,
                0.85f,
                0.05f,
                0.15f,
                0.10,
                0.85,
                0.10f,
                0.85,
                0.35f,
                0.08f,
                1.65f,
                2.50f,
                new double[]{30.0, 60.0, 120.0, 240.0, 480.0, 800.0},
                60L,
                0.18f,
                1,
                0.65f,
                new int[]{20, 36, 42, 70, 74},
                0.80,
                0.35f,
                true,
                0.30,
                0.10f,
                5,
                2,
                4,
                2.6,
                12.0,
                100,
                14,
                1.70,
                1.65,
                0.55,
                4.0,
                0.85,
                new double[]{10.0, 18.0, 32.0, 55.0, 85.0, 120.0},
                0.075,
                2.50,
                0.055,
                0.12,
                4.00,
                new double[]{0.35, 0.55, 0.80, 1.00, 1.15, 1.30},
                0.055,
                6.50,
                0.0025,
                0.30,
                Map.of()
        );
    }

    private static volatile Snapshot current = Snapshot.DEFAULT;

    public CombatFormulasLoader() {
        super(GSON, FOLDER);
    }

    public static Snapshot get() {
        return current;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Snapshot d = Snapshot.DEFAULT;
        float[] elemCurve = d.elementActivityCurve().clone();
        float elemHighStep = d.elementActivityHighStep();
        float armorElemPerLvl = d.armorElemDefPerLevel();
        float armorElemCap = d.armorElemDefCap();
        float armorElemMatch = d.armorElemDefMatchMult();
        float supElemBonus = d.suppressElemBonusPerLevel();
        double supToughPen = d.suppressToughPenPerLevel();
        double supToughCap = d.suppressToughPenCap();
        float weakMismatch = d.weaknessMismatchCap();
        double penCap = d.penetrationHardCap();
        float dealt1 = d.tierDealtGap1();
        float dealt2 = d.tierDealtGap2Plus();
        float taken1 = d.tierTakenGap1();
        float taken2 = d.tierTakenGap2Plus();
        double[] rangedCap = d.rangedBarrageAtkCapByStage().clone();
        long mistWin = d.mistWindowTicks();
        float mistSurge = d.mistSurgeHpFraction();
        int mistBase = d.mistBaseAmp();
        float mistGain = d.mistExcessGain();
        int[] phPen = d.phantomPenDamage().clone();
        double phSyn = d.phantomSynergyDecay();
        float phMinion = d.phantomMinionMult();
        boolean phApplyArmor = d.phantomApplyArmor();
        double phBypass = d.phantomArmorBypassRatio();
        float dotFrac = d.soulDotDamageFraction();
        int dotInt = d.soulDotTickInterval();
        int dotMinInt = d.soulDotMinTickInterval();
        int dotJumps = d.soulDotTotalJumps();
        double roninMult = d.roninPowerStrikeMult();
        double roninStam = d.roninBaseStaminaPerTick();
        int xysCd = d.xysBaseCooldownTicks();
        int xysParry = d.xysParryWindowTicks();
        double xysGunMult = d.xysRedGunSkillMult();
        double xysBowMult = d.xysRedBowSkillMult();
        double xysMeleeMult = d.xysRedMeleePerHitMult();
        double xysGunElem = d.xysRedGunElemPerLevel();
        double xysGunReinf = d.xysRedGunReinfWeight();
        double[] xysGunFloor = d.xysRedGunStageFloor().clone();
        double meleeMs = d.meleeMilestonePerCount();
        double meleeMsCap = d.meleeMilestoneCap();
        double ironDmgPerPt = d.ironGunDamagePerPoint();
        double ironMs = d.ironMilestonePerCount();
        double ironMsCap = d.ironMilestoneCap();
        double[] taczStageMult = d.taczStageDamageMult().clone();
        double taczReinfDmg = d.taczReinforceDamagePerPoint();
        double taczReinfCap = d.taczReinforceCap();
        double taczReinfPen = d.taczReinforceArmorPenPerPoint();
        double taczReinfPenCap = d.taczReinforceArmorPenCap();
        Map<ResourceLocation, Double> gunOv = new HashMap<>();

        int loadedFiles = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject root = entry.getValue().getAsJsonObject();
            loadedFiles++;

            if (root.has("element_activity_curve") && root.get("element_activity_curve").isJsonArray()) {
                JsonArray arr = root.getAsJsonArray("element_activity_curve");
                if (arr.size() >= 6) {
                    for (int i = 0; i < 6; i++) {
                        elemCurve[i] = Math.max(0f, arr.get(i).getAsFloat());
                    }
                }
            }
            elemHighStep = getFloat(root, "element_activity_high_step", elemHighStep);

            if (root.has("armor_elem_defense") && root.get("armor_elem_defense").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("armor_elem_defense");
                armorElemPerLvl = getFloat(o, "per_level", armorElemPerLvl);
                armorElemCap = Mth.clamp(getFloat(o, "cap", armorElemCap), 0f, 0.99f);
                armorElemMatch = Mth.clamp(getFloat(o, "match_mult", armorElemMatch), 0f, 1f);
            }
            if (root.has("suppress") && root.get("suppress").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("suppress");
                supElemBonus = getFloat(o, "elem_bonus_per_level", supElemBonus);
                supToughPen = getDouble(o, "tough_pen_per_level", supToughPen);
                supToughCap = Mth.clamp(getDouble(o, "tough_pen_cap", supToughCap), 0.0, 0.95);
            }
            weakMismatch = Mth.clamp(getFloat(root, "weakness_mismatch_cap", weakMismatch), 0.01f, 1.0f);
            penCap = Mth.clamp(getDouble(root, "penetration_hard_cap", penCap), 0.0, 0.95);

            if (root.has("tier_suppression") && root.get("tier_suppression").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("tier_suppression");
                dealt1 = getFloat(o, "dealt_gap1", dealt1);
                dealt2 = getFloat(o, "dealt_gap2_plus", dealt2);
                taken1 = getFloat(o, "taken_gap1", taken1);
                taken2 = getFloat(o, "taken_gap2_plus", taken2);
            }
            readStageArray(root, "ranged_barrage_atk_cap_by_stage", rangedCap);

            if (root.has("mist_soft_dps_lock") && root.get("mist_soft_dps_lock").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("mist_soft_dps_lock");
                mistWin = Math.max(20L, getLong(o, "window_ticks", mistWin));
                mistSurge = Mth.clamp(getFloat(o, "surge_hp_fraction", mistSurge), 0.01f, 1.0f);
                mistBase = Mth.clamp(getInt(o, "base_amp", mistBase), 0, 100);
                mistGain = Math.max(0f, getFloat(o, "excess_gain", mistGain));
            }
            if (root.has("phantom") && root.get("phantom").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("phantom");
                if (o.has("pen_damage") && o.get("pen_damage").isJsonArray()) {
                    JsonArray arr = o.getAsJsonArray("pen_damage");
                    if (arr.size() >= 5) {
                        for (int i = 0; i < 5; i++) {
                            phPen[i] = Math.max(1, arr.get(i).getAsInt());
                        }
                    }
                }
                phSyn = Mth.clamp(getDouble(o, "synergy_decay", phSyn), 0.1, 1.5);
                phMinion = Math.max(0.01f, getFloat(o, "minion_mult", phMinion));
                if (o.has("apply_dual_defense_armor")) {
                    phApplyArmor = o.get("apply_dual_defense_armor").getAsBoolean();
                }
                phBypass = Mth.clamp(getDouble(o, "armor_bypass_ratio", phBypass), 0.0, 0.95);
            }
            if (root.has("soul_dot") && root.get("soul_dot").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("soul_dot");
                dotFrac = Math.max(0.01f, getFloat(o, "damage_fraction", dotFrac));
                dotInt = Math.max(2, getInt(o, "tick_interval", dotInt));
                dotMinInt = Math.max(1, getInt(o, "min_tick_interval", dotMinInt));
                dotJumps = Math.max(1, getInt(o, "total_jumps", dotJumps));
            }
            if (root.has("ronin") && root.get("ronin").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("ronin");
                roninMult = Math.max(0.5, getDouble(o, "power_strike_mult", roninMult));
                roninStam = Math.max(0.0, getDouble(o, "base_stamina_per_tick", roninStam));
            }
            if (root.has("xuyushi") && root.get("xuyushi").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("xuyushi");
                xysCd = Math.max(20, getInt(o, "base_cooldown_ticks", xysCd));
                xysParry = Math.max(4, getInt(o, "parry_window_ticks", xysParry));
                xysGunMult = Math.max(0.1, getDouble(o, "red_gun_skill_mult", xysGunMult));
                xysBowMult = Math.max(0.1, getDouble(o, "red_bow_skill_mult", xysBowMult));
                xysMeleeMult = Math.max(0.1, getDouble(o, "red_melee_per_hit_mult", xysMeleeMult));
                xysGunElem = Math.max(0.0, getDouble(o, "red_gun_elem_per_level", xysGunElem));
                xysGunReinf = Math.max(0.0, getDouble(o, "red_gun_reinf_weight", xysGunReinf));
                readStageArray(o, "red_gun_stage_floor", xysGunFloor);
            }
            if (root.has("reinforce_scaling") && root.get("reinforce_scaling").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("reinforce_scaling");
                meleeMs = Math.max(0.0, getDouble(o, "melee_milestone_per_count", meleeMs));
                meleeMsCap = Math.max(0.0, getDouble(o, "melee_milestone_cap", meleeMsCap));
                ironDmgPerPt = Math.max(0.0, getDouble(o, "iron_gun_damage_per_point", ironDmgPerPt));
                ironMs = Math.max(0.0, getDouble(o, "iron_gun_milestone_per_count", ironMs));
                ironMsCap = Math.max(0.0, getDouble(o, "iron_gun_milestone_cap", ironMsCap));
            }
            if (root.has("tacz_balance") && root.get("tacz_balance").isJsonObject()) {
                JsonObject o = root.getAsJsonObject("tacz_balance");
                readStageArray(o, "stage_damage_mult", taczStageMult);
                taczReinfDmg = Math.max(0.0, getDouble(o, "reinforce_damage_per_point", taczReinfDmg));
                taczReinfCap = Math.max(0.0, getDouble(o, "reinforce_damage_cap", taczReinfCap));
                taczReinfPen = Math.max(0.0, getDouble(o, "reinforce_armor_pen_per_point", taczReinfPen));
                taczReinfPenCap = Math.max(0.0, getDouble(o, "reinforce_armor_pen_cap", taczReinfPenCap));
                if (o.has("gun_overrides") && o.get("gun_overrides").isJsonObject()) {
                    JsonObject ov = o.getAsJsonObject("gun_overrides");
                    for (String k : ov.keySet()) {
                        ResourceLocation rl = ResourceLocation.tryParse(k);
                        if (rl != null && ov.get(k).isJsonPrimitive()) {
                            gunOv.put(rl, Math.max(0.05, ov.get(k).getAsDouble()));
                        }
                    }
                }
            }
        }

        current = new Snapshot(
                elemCurve, elemHighStep,
                armorElemPerLvl, armorElemCap, armorElemMatch,
                supElemBonus, supToughPen, supToughCap,
                weakMismatch, penCap,
                dealt1, dealt2, taken1, taken2,
                rangedCap,
                mistWin, mistSurge, mistBase, mistGain,
                phPen, phSyn, phMinion, phApplyArmor, phBypass,
                dotFrac, dotInt, dotMinInt, dotJumps,
                roninMult, roninStam,
                xysCd, xysParry, xysGunMult, xysBowMult, xysMeleeMult, xysGunElem, xysGunReinf, xysGunFloor,
                meleeMs, meleeMsCap, ironDmgPerPt, ironMs, ironMsCap,
                taczStageMult, taczReinfDmg, taczReinfCap, taczReinfPen, taczReinfPenCap,
                Map.copyOf(gunOv)
        );
        LenSouls.LOGGER.info("[CombatFormulas] 加载 {} 份公式配置 (gunOverrides={})", loadedFiles, gunOv.size());
    }

    // ==================== 静态便捷读取 ====================

    public static float elementActivity(int level) {
        if (level <= 0) return 0f;
        Snapshot s = current;
        if (level < s.elementActivityCurve().length) {
            return s.elementActivityCurve()[level];
        }
        int lastIdx = s.elementActivityCurve().length - 1;
        return s.elementActivityCurve()[lastIdx] + (level - lastIdx) * s.elementActivityHighStep();
    }

    public static float armorElemDefPerLevel() { return current.armorElemDefPerLevel(); }
    public static float armorElemDefCap() { return current.armorElemDefCap(); }
    public static float armorElemDefMatchMult() { return current.armorElemDefMatchMult(); }
    public static float suppressElemBonusPerLevel() { return current.suppressElemBonusPerLevel(); }
    public static double suppressToughPenPerLevel() { return current.suppressToughPenPerLevel(); }
    public static double suppressToughPenCap() { return current.suppressToughPenCap(); }
    public static float weaknessMismatchCap() { return current.weaknessMismatchCap(); }
    public static double penetrationHardCap() { return current.penetrationHardCap(); }
    public static float tierDealtGap1() { return current.tierDealtGap1(); }
    public static float tierDealtGap2Plus() { return current.tierDealtGap2Plus(); }
    public static float tierTakenGap1() { return current.tierTakenGap1(); }
    public static float tierTakenGap2Plus() { return current.tierTakenGap2Plus(); }

    public static double rangedBarrageAtkCap(int stage) {
        double[] arr = current.rangedBarrageAtkCapByStage();
        return arr[Mth.clamp(stage, 0, arr.length - 1)];
    }

    public static long mistWindowTicks() { return current.mistWindowTicks(); }
    public static float mistSurgeHpFraction() { return current.mistSurgeHpFraction(); }
    public static int mistBaseAmp() { return current.mistBaseAmp(); }
    public static float mistExcessGain() { return current.mistExcessGain(); }

    public static int phantomPenDamage(int level) {
        int[] arr = current.phantomPenDamage();
        return arr[Mth.clamp(level - 1, 0, arr.length - 1)];
    }

    public static double phantomSynergyDecay() { return current.phantomSynergyDecay(); }
    public static float phantomMinionMult() { return current.phantomMinionMult(); }
    public static boolean phantomApplyArmor() { return current.phantomApplyArmor(); }
    public static double phantomArmorBypassRatio() { return current.phantomArmorBypassRatio(); }

    public static float soulDotDamageFraction() { return current.soulDotDamageFraction(); }
    public static int soulDotTickInterval() { return current.soulDotTickInterval(); }
    public static int soulDotMinTickInterval() { return current.soulDotMinTickInterval(); }
    public static int soulDotTotalJumps() { return current.soulDotTotalJumps(); }

    public static double roninPowerStrikeMult() { return current.roninPowerStrikeMult(); }
    public static double roninBaseStaminaPerTick() { return current.roninBaseStaminaPerTick(); }

    public static int xysBaseCooldownTicks() { return current.xysBaseCooldownTicks(); }
    public static int xysParryWindowTicks() { return current.xysParryWindowTicks(); }
    public static double xysRedGunSkillMult() { return current.xysRedGunSkillMult(); }
    public static double xysRedBowSkillMult() { return current.xysRedBowSkillMult(); }
    public static double xysRedMeleePerHitMult() { return current.xysRedMeleePerHitMult(); }
    public static double xysRedGunElemPerLevel() { return current.xysRedGunElemPerLevel(); }
    public static double xysRedGunReinfWeight() { return current.xysRedGunReinfWeight(); }

    public static double xysRedGunStageFloor(int stage) {
        double[] arr = current.xysRedGunStageFloor();
        return arr[Mth.clamp(stage, 0, arr.length - 1)];
    }

    public static double meleeMilestonePerCount() { return current.meleeMilestonePerCount(); }
    public static double meleeMilestoneCap() { return current.meleeMilestoneCap(); }
    public static double ironGunDamagePerPoint() { return current.ironGunDamagePerPoint(); }
    public static double ironMilestonePerCount() { return current.ironMilestonePerCount(); }
    public static double ironMilestoneCap() { return current.ironMilestoneCap(); }

    public static double taczStageDamageMult(int stage) {
        double[] arr = current.taczStageDamageMult();
        return arr[Mth.clamp(stage, 0, arr.length - 1)];
    }

    public static double taczReinforceDamagePerPoint() { return current.taczReinforceDamagePerPoint(); }
    public static double taczReinforceCap() { return current.taczReinforceCap(); }
    public static double taczReinforceArmorPenPerPoint() { return current.taczReinforceArmorPenPerPoint(); }
    public static double taczReinforceArmorPenCap() { return current.taczReinforceArmorPenCap(); }

    public static double taczGunOverride(@Nullable ResourceLocation gunId) {
        if (gunId == null) return 1.0;
        return current.taczGunOverrides().getOrDefault(gunId, 1.0);
    }

    private static void readStageArray(JsonObject parent, String key, double[] dst) {
        if (!parent.has(key) || !parent.get(key).isJsonObject()) return;
        JsonObject o = parent.getAsJsonObject(key);
        for (int i = 0; i < dst.length; i++) {
            String sk = String.valueOf(i);
            if (o.has(sk) && o.get(sk).isJsonPrimitive()) {
                dst[i] = Math.max(0.0, o.get(sk).getAsDouble());
            }
        }
    }

    private static float getFloat(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : def;
    }

    private static double getDouble(JsonObject o, String k, double def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsDouble() : def;
    }

    private static int getInt(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static long getLong(JsonObject o, String k, long def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : def;
    }
}
