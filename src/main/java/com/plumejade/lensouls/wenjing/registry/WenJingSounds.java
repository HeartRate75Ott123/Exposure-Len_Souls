package com.plumejade.lensouls.wenjing.registry;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 文镜·机誓·秘法·a面的残响 — 分层音效注册表。
 * <p>
 * 音轨按「机誓重工 / 秘仪联邦 / 高危交互提示」三轨拆分；
 * 前期在 sounds.json 中全部绑定原版过渡占位音，后续直接替换为筛选好的 .ogg 即可生效，无需改 Java 代码。
 */
public final class WenJingSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, LenSouls.MODID);

    // ---- 机誓重工轨（枪械 / 钩锁 / 构筑 / 轨道炮 / 推进器）----
    public static final DeferredHolder<SoundEvent, SoundEvent> PISTOL_BURST = reg("wen_jing.pistol_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> PISTOL_SHOT = reg("wen_jing.pistol_shot");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHARGED_EXECUTION = reg("wen_jing.charged_execution");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAPPLE_FIRE = reg("wen_jing.grapple_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAPPLE_HIT = reg("wen_jing.grapple_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> THRUSTER_SONIC = reg("wen_jing.thruster_sonic");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLO_CONSTRUCT = reg("wen_jing.holo_construct");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_CHARGE = reg("wen_jing.railgun_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_FIRE = reg("wen_jing.railgun_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSTRUCT_ASSEMBLE = reg("wen_jing.construct_assemble");
    public static final DeferredHolder<SoundEvent, SoundEvent> MATRIX_CANNON_SWEEP = reg("wen_jing.matrix_cannon_sweep");
    public static final DeferredHolder<SoundEvent, SoundEvent> MATRIX_CANNON_LOOP = reg("wen_jing.matrix_cannon_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERLOAD_BREAK = reg("wen_jing.overload_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRISM_SNIPE_FIRE = reg("wen_jing.prism_snipe_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHIELD_BREAK = reg("wen_jing.shield_break");

    // ---- 秘仪联邦轨（典籍 / 几何弹幕 / 光矢 / 流光狼 / 法阵）----
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOK_FLIP = reg("wen_jing.book_flip");
    public static final DeferredHolder<SoundEvent, SoundEvent> PETAL_BARRAGE_CAST = reg("wen_jing.petal_barrage_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRAGE_PETAL_EMIT = reg("wen_jing.barrage_petal_emit");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRAGE_SPLIT_BLOOM = reg("wen_jing.barrage_split_bloom");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAZE_SPARK = reg("wen_jing.graze_spark");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFESTEAL_SIPHON = reg("wen_jing.lifesteal_siphon");
    public static final DeferredHolder<SoundEvent, SoundEvent> LANCE_CHARGE = reg("wen_jing.lance_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> LANCE_REDIRECT = reg("wen_jing.lance_redirect");
    public static final DeferredHolder<SoundEvent, SoundEvent> WOLF_SUMMON = reg("wen_jing.wolf_summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> WOLF_LUNGE = reg("wen_jing.wolf_lunge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_TELEGRAPH = reg("wen_jing.rune_telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_ERUPT = reg("wen_jing.rune_erupt");

    // ---- 高危交互提示与阶段转场 ----
    public static final DeferredHolder<SoundEvent, SoundEvent> DANGER_LOCK_DING = reg("wen_jing.danger_lock_ding");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLINK_STEP = reg("wen_jing.blink_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_DIVE = reg("wen_jing.meteor_dive");
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_IMPACT = reg("wen_jing.meteor_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> PHASE_SHIFT = reg("wen_jing.phase_shift");

    // ---- 战斗背景音乐（立体声 OGG，循环流式播放）----
    public static final DeferredHolder<SoundEvent, SoundEvent> BGM_BOSS = reg("wen_jing.bgm_boss");

    public static final DeferredHolder<SoundEvent, SoundEvent> MEMORY = reg("mirage.memory");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERTURE = reg("mirage.overture");
    public static final DeferredHolder<SoundEvent, SoundEvent> DUEL = reg("mirage.duel");
    public static final DeferredHolder<SoundEvent, SoundEvent> POEM = reg("mirage.poem");

    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_PACK_LOCK = reg("mirage.sfx_pack_lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_WARP_BLINK = reg("mirage.sfx_warp_blink");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_WHOOSH = reg("mirage.sfx_whoosh");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_MARTIAL_BLOCK = reg("mirage.sfx_martial_block");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_MARTIAL_HIT = reg("mirage.sfx_martial_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_PALM_BLAST = reg("mirage.sfx_palm_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_FLOOR_SKID = reg("mirage.sfx_floor_skid");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_BARRAGE_CAST = reg("mirage.sfx_barrage_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_GUN_DRAW = reg("mirage.sfx_gun_draw");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_TIME_FREEZE = reg("mirage.sfx_time_freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_GRAPPLE_SNAP = reg("mirage.sfx_grapple_snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_LEAP = reg("mirage.sfx_leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_PACK_LOCK = reg("mirage.reel_pack_lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_MARTIAL_SLAM = reg("mirage.reel_martial_slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_PALM_BLAST = reg("mirage.reel_palm_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_BOOK_CHIME = reg("mirage.reel_book_chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_GRAPPLE_VAULT = reg("mirage.reel_grapple_vault");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_REEL_RAPID_FINISHER = reg("mirage.reel_rapid_finisher");

    // 0-12s CQC precision-aligned hits, dodges & rapid punches
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HIT_PALM = reg("mirage.cqc_hit_palm");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HIT_PARRY = reg("mirage.cqc_hit_parry");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HIT_BLOCK = reg("mirage.cqc_hit_block");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HIT_HEAVY_BLOCK = reg("mirage.cqc_hit_heavy_block");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HIT_KNEE = reg("mirage.cqc_hit_knee");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_DODGE_LEAN = reg("mirage.cqc_dodge_lean");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_DODGE_DUCK = reg("mirage.cqc_dodge_duck");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_DODGE_LEAP = reg("mirage.cqc_dodge_leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_DODGE_SLIDE_R = reg("mirage.cqc_dodge_slide_r");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_DODGE_SLIDE_L = reg("mirage.cqc_dodge_slide_l");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_FAST_PUNCH_1 = reg("mirage.cqc_fast_punch_1");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_FAST_PUNCH_2 = reg("mirage.cqc_fast_punch_2");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_FAST_PUNCH_3 = reg("mirage.cqc_fast_punch_3");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_SHORT_JET = reg("mirage.cqc_short_jet");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_BARRAGE_VOLLEY = reg("mirage.cqc_barrage_volley");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_EM_BURST = reg("mirage.cqc_em_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_ROUNDHOUSE_KICK = reg("mirage.cqc_roundhouse_kick");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_CQC_PALM_BLAST = reg("mirage.cqc_palm_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_FAST_MARTIAL_1 = reg("mirage.cqc_fast_martial_1");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRAGE_HAND_KUNGFU = reg("mirage.cqc_hand_kungfu");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path)));
    }

    private WenJingSounds() {
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
