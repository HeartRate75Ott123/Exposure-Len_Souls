package com.plumejade.lensouls.gacha;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 玩家抽卡保底进度持久化附件（按池子独立记录史诗/传说未出计数与总抽数）。
 */
public final class GachaPityAttachments {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LenSouls.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> GACHA_PITY =
            ATTACHMENTS.register("gacha_pity", () ->
                    AttachmentType.builder(() -> new CompoundTag())
                            .serialize(CompoundTag.CODEC)
                            .copyOnDeath()
                            .build());

    private static final String KEY_EPIC = "epic";
    private static final String KEY_LEGENDARY = "legendary";
    private static final String KEY_TOTAL = "total";

    public record PityState(int epic, int legendary, int total) {}

    private GachaPityAttachments() {}

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }

    public static PityState get(ServerPlayer player, String poolId) {
        CompoundTag root = player.getData(GACHA_PITY.get());
        if (!root.contains(poolId)) return new PityState(0, 0, 0);
        CompoundTag sub = root.getCompound(poolId);
        return new PityState(
                Math.max(0, sub.getInt(KEY_EPIC)),
                Math.max(0, sub.getInt(KEY_LEGENDARY)),
                Math.max(0, sub.getInt(KEY_TOTAL))
        );
    }

    public static void set(ServerPlayer player, String poolId, PityState state) {
        CompoundTag root = player.getData(GACHA_PITY.get()).copy();
        CompoundTag sub = new CompoundTag();
        sub.putInt(KEY_EPIC, Math.max(0, state.epic()));
        sub.putInt(KEY_LEGENDARY, Math.max(0, state.legendary()));
        sub.putInt(KEY_TOTAL, Math.max(0, state.total()));
        root.put(poolId, sub);
        player.setData(GACHA_PITY.get(), root);
    }

    public static void resetAll(ServerPlayer player) {
        player.setData(GACHA_PITY.get(), new CompoundTag());
    }
}
