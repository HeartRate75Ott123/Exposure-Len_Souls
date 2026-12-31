package com.plumejade.lensouls.mindworld;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * 一切唯心玩家权限附件注册。
 * <p>
 * 默认关闭状态下不主动调用 {@code getData} 或修改状态，避免产生额外存档写入。
 */
public final class MindWorldAttachments {

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LenSouls.MODID);

    public static final Supplier<AttachmentType<PlayerMindWorldData>> MIND_WORLD =
            TYPES.register("mind_world",
                    () -> AttachmentType.serializable(PlayerMindWorldData::new).copyOnDeath().build());

    private MindWorldAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        TYPES.register(modEventBus);
    }

    public static PlayerMindWorldData getIfPresentOrEmpty(Player player) {
        if (player == null || !player.hasData(MIND_WORLD)) {
            return new PlayerMindWorldData();
        }
        return player.getData(MIND_WORLD);
    }

    public static PlayerMindWorldData getOrCreateForWrite(Player player) {
        return player.getData(MIND_WORLD);
    }
}
