package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.mindworld.MindWorldUnlockService;
import com.plumejade.lensouls.mindworld.StructureSpotKey;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.camera.frame.Frame;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * 胶卷相机专属第 5 能力「调查」（即时生效型，不洗片、不注入照片）。
 * 拍摄结构/线索时写入 {@link MindWorldUnlockService#markInvestigated}。
 */
public final class InvestigateHandler {

    private InvestigateHandler() {
    }

    public static void handle(ServerPlayer player, FrameAddedEvent event) {
        if (!HookPermission.enabled() || player == null || event == null) {
            return;
        }
        Frame frame = event.getFrame();
        List<ResourceLocation> structures = frame.extraData().get(Frame.STRUCTURES).orElse(List.of());
        ResourceLocation biome = frame.extraData().get(Frame.BIOME).orElse(null);
        java.util.ArrayList<ResourceLocation> entityIds = new java.util.ArrayList<>();
        for (var entity : event.getEntitiesInFrame()) {
            if (!entity.isAlive() || entity.level() != player.level() || !player.hasLineOfSight(entity)) continue;
            ResourceLocation eId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            if (eId != null && !entityIds.contains(eId)) entityIds.add(eId);
        }
        PhotoCaptureTrigger.triggerFrame(player, "investigate", entityIds, structures, biome);
        if (SiteInvestigation.capture(player, event)) return;
        String dim = player.level().dimension().location().toString();
        BlockPos pos = player.blockPosition();
        if (structures.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.investigate_empty")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        int marked = 0;
        for (ResourceLocation structId : structures) {
            StructureSpotKey spot = new StructureSpotKey(dim, pos.getX() >> 4, pos.getZ() >> 4, structId.toString());
            if (MindWorldUnlockService.markInvestigated(player, spot)) {
                marked++;
            }
        }
        if (marked > 0) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.investigate_marked",
                    structures.get(0).toString()).withStyle(ChatFormatting.AQUA));
        } else {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.investigate_seen",
                    structures.get(0).toString()).withStyle(ChatFormatting.GRAY));
        }
    }
}
