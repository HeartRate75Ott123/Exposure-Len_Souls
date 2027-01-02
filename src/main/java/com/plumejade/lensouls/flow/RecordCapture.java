package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.ability.CameraAbilityStore;
import com.plumejade.lensouls.ability.CameraStacks;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.camera.frame.Frame;
import io.github.mortuusars.exposure.world.item.PhotographItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-only shutter snapshots for Wishes 1–3 and repeatable commissions. */
public final class RecordCapture {
    private static final TagKey<EntityType<?>> SURFACE = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.parse("lensouls:flow/wish1_surface"));
    private static final TagKey<Structure> WISH2_STRUCTS = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.parse("lensouls:flow/wish2_structures"));
    private static final TagKey<Structure> WISH3_STRUCTS = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.parse("lensouls:flow/wish3_structures"));
    private static final TagKey<Biome> WISH3_BIOMES = TagKey.create(Registries.BIOME,
            ResourceLocation.parse("lensouls:flow/wish3_biomes"));
    private static final String DATA = "lensouls:record";
    private static final Map<UUID, Map<String, Shot>> PENDING = new HashMap<>();

    private record Shot(int tick, ItemStack camera, boolean offhand, CompoundTag evidence) {}

    private RecordCapture() {}

    private static boolean wish1Target(EntityType<?> type) {
        return (type == EntityType.CHICKEN || type == EntityType.SHEEP) && type.is(SURFACE);
    }

    private static void include(ListTag values, String id) {
        StringTag entry = StringTag.valueOf(id);
        if (!values.contains(entry)) values.add(entry);
    }

    public static void capture(ServerPlayer player, FrameAddedEvent event) {
        Frame frame = event.getFrame();
        ItemStack camera = event.getCamera();
        if (!HookPermission.enabled() || camera != CameraStacks.getWieldedCamera(player)
                || !player.getUUID().equals(frame.photographer().uuid())
                || CameraAbilityStore.getSelected(camera, player) != AbilityType.RECORD) return;

        // 通用拍摄进度触发（record）：只要是服务端校验通过的有效记录快门即可触发，不依赖老国王委托回合
        ResourceLocation frameBiome = frame.extraData().get(Frame.BIOME).orElse(null);
        List<ResourceLocation> frameStructures = frame.extraData().get(Frame.STRUCTURES).orElse(List.of());
        java.util.ArrayList<ResourceLocation> frameEntityIds = new java.util.ArrayList<>();
        for (var entity : event.getEntitiesInFrame()) {
            if (!entity.isAlive() || entity.level() != player.level() || !player.hasLineOfSight(entity)) continue;
            ResourceLocation eId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            if (eId != null && !frameEntityIds.contains(eId)) frameEntityIds.add(eId);
        }
        PhotoCaptureTrigger.triggerFrame(player, "record", frameEntityIds, frameStructures, frameBiome);

        if (!KingCommission.authorized(player, camera)) return;

        CompoundTag proof = new CompoundTag();
        proof.putInt("version", 1);
        proof.putUUID("author", player.getUUID());
        proof.putString("exposure", frame.identifier().toString());
        proof.putString("dimension", player.level().dimension().location().toString());
        frame.extraData().get(Frame.BIOME).ifPresent(id -> proof.putString("biome", id.toString()));

        ListTag structures = new ListTag();
        for (ResourceLocation id : frame.extraData().get(Frame.STRUCTURES).orElse(List.of())) {
            include(structures, id.toString());
        }
        proof.put("structures", structures);

        ListTag entities = new ListTag();
        ListTag eligibleSurface = new ListTag();
        for (var entity : event.getEntitiesInFrame()) {
            if (!entity.isAlive() || entity.level() != player.level() || !player.hasLineOfSight(entity)) continue;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
            include(entities, id);
            if (entity.level().dimension() == Level.OVERWORLD && wish1Target(entity.getType())
                    && entity.level().canSeeSky(entity.blockPosition().above())) {
                include(eligibleSurface, id);
            }
        }
        proof.put("entities", entities);
        proof.put("surface", eligibleSurface);

        if (FlowProgress.active(player)) {
            int stage = FlowProgress.currentWishStage(player);
            proof.putUUID("round", FlowProgress.read(player).getUUID("round"));
            proof.putInt("wish_stage", stage);
        }

        var shots = PENDING.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>());
        if (shots.size() >= 16) {
            KingCommission.tell(player, "busy");
            return;
        }
        shots.put(frame.identifier().toString(), new Shot(player.tickCount, camera,
                camera == player.getOffhandItem(), proof));
    }

    public static boolean print(ServerPlayer player, ItemStack camera, Frame frame, ItemStack photo) {
        if (frame == null || frame.identifier() == null) return false;
        var shots = PENDING.get(player.getUUID());
        Shot shot = shots == null ? null : shots.remove(frame.identifier().toString());
        if (shot == null) return com.plumejade.lensouls.ability.CameraAbilityRules.isLoan(camera);
        if (!HookPermission.enabled() || player.tickCount - shot.tick() > 1200
                || camera != shot.camera() || camera != CameraStacks.getWieldedCamera(player)
                || shot.offhand() != (camera == player.getOffhandItem())
                || !KingCommission.authorized(player, camera)
                || photo == null || !(photo.getItem() instanceof PhotographItem item)
                || !frame.equals(item.getFrame(photo)) || !player.getUUID().equals(frame.photographer().uuid())) {
            KingCommission.tell(player, "retry");
            return true;
        }

        CompoundTag proof = shot.evidence();
        if (proof.hasUUID("round")) {
            int stage = FlowProgress.currentWishStage(player);
            if (!matchesStage(player, proof, stage)) {
                if (stage == 1) KingCommission.tell(player, "outdoors");
                else KingCommission.sendWrongReason(player, stage);
            } else if (FlowProgress.issue(player, proof)) {
                KingCommission.tell(player, "ready");
            }
        }
        CompoundTag tag = photo.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putString("lensouls:ability_type", "record");
        tag.putBoolean("lensouls:injected", true);
        tag.put(DATA, proof);
        photo.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        photo.set(DataComponents.CUSTOM_NAME, Component.translatable("item.lensouls.record_photo"));
        return true;
    }

    static boolean matchesStage(ServerPlayer player, CompoundTag proof, int stage) {
        if (!Level.OVERWORLD.location().toString().equals(proof.getString("dimension"))) {
            return false;
        }
        if (stage == 1) {
            for (Tag entry : proof.getList("surface", Tag.TAG_STRING)) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
                if (id != null && BuiltInRegistries.ENTITY_TYPE.getOptional(id).filter(RecordCapture::wish1Target).isPresent()
                        && proof.getList("entities", Tag.TAG_STRING).contains(entry)) {
                    return true;
                }
            }
            return false;
        }
        if (stage == 2) {
            var structReg = player.serverLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
            for (Tag entry : proof.getList("structures", Tag.TAG_STRING)) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
                if (id != null && structReg.getHolder(id).map(h -> h.is(WISH2_STRUCTS)).orElse(false)) {
                    return true;
                }
            }
            for (Tag entry : proof.getList("entities", Tag.TAG_STRING)) {
                if ("minecraft:villager".equals(entry.getAsString())) {
                    return true;
                }
            }
            return false;
        }
        if (stage == 3) {
            var structReg = player.serverLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
            for (Tag entry : proof.getList("structures", Tag.TAG_STRING)) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
                if (id != null && structReg.getHolder(id).map(h -> h.is(WISH3_STRUCTS)).orElse(false)) {
                    return true;
                }
            }
            ResourceLocation biomeId = ResourceLocation.tryParse(proof.getString("biome"));
            if (biomeId != null) {
                var biomeReg = player.serverLevel().registryAccess().registryOrThrow(Registries.BIOME);
                if (biomeReg.getHolder(biomeId).map(h -> h.is(WISH3_BIOMES)).orElse(false)) {
                    return true;
                }
            }
            return false;
        }
        // Stage 4: repeatable commission — check target entity ID
        String target = FlowProgress.read(player).getString("repeat_target");
        if (target.isEmpty()) return false;
        return proof.getList("entities", Tag.TAG_STRING).contains(StringTag.valueOf(target));
    }

    static CompoundTag verifiedProof(ServerPlayer player, ItemStack photo, int stage) {
        if (!(photo.getItem() instanceof PhotographItem item)) return null;
        CompoundTag tag = photo.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag proof = tag.getCompound(DATA);
        if (!"record".equals(tag.getString("lensouls:ability_type")) || !tag.getBoolean("lensouls:injected")
                || proof.getInt("version") != 1 || !proof.hasUUID("author")
                || !player.getUUID().equals(proof.getUUID("author"))
                || !Level.OVERWORLD.location().toString().equals(proof.getString("dimension"))) return null;
        Frame frame = item.getFrame(photo);
        if (frame == null || frame.identifier() == null || !player.getUUID().equals(frame.photographer().uuid())
                || !frame.identifier().toString().equals(proof.getString("exposure"))) return null;
        return matchesStage(player, proof, stage) ? proof : null;
    }

    public static boolean protectedItem(ItemStack stack) {
        if (com.plumejade.lensouls.ability.CameraAbilityRules.isLoan(stack)) return true;
        if (stack.getItem() instanceof io.github.mortuusars.exposure.world.item.StackedPhotographsItem pile) {
            var photos = pile.getPhotographs(stack);
            for (int i = 0; i < photos.size(); i++) {
                if (registered(photos.getItemUnsafe(i))) return true;
            }
        }
        return registered(stack);
    }

    private static boolean registered(ItemStack stack) {
        return stack.getItem() instanceof PhotographItem &&
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                        .getCompound(DATA).hasUUID("ticket");
    }

    static void tooltip(ItemTooltipEvent event) {
        ItemStack photo = event.getItemStack();
        if (!(photo.getItem() instanceof PhotographItem)) return;
        CompoundTag proof = photo.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(DATA);
        if (proof.getInt("version") != 1) return;
        var lines = event.getToolTip();
        lines.add(Component.literal(proof.getString("dimension") + "  " + proof.getString("biome")));
        for (String key : List.of("entities", "structures")) {
            var list = proof.getList(key, Tag.TAG_STRING);
            if (!list.isEmpty()) lines.add(Component.literal(String.join(", ",
                    list.stream().map(Tag::getAsString).limit(5).toList())));
        }
        if (proof.hasUUID("ticket")) {
            int ws = proof.getInt("wish_stage");
            String stampKey = switch (ws) {
                case 2 -> "message.lensouls.wish.stamp_2";
                case 3 -> "message.lensouls.wish.stamp_3";
                case 4 -> "message.lensouls.wish.stamp_repeat";
                default -> "message.lensouls.wish1.stamp";
            };
            lines.add(Component.translatable(stampKey));
        }
    }

    static void expire(ServerPlayer player) {
        var shots = PENDING.get(player.getUUID());
        if (shots == null) return;
        shots.values().removeIf(shot -> player.tickCount - shot.tick() > 1200
                || shot.offhand() != (shot.camera() == player.getOffhandItem())
                || shot.camera() != CameraStacks.getWieldedCamera(player));
        if (shots.isEmpty()) clear(player);
    }

    static void clear(Player player) {
        PENDING.remove(player.getUUID());
    }

    static void clearAll() {
        PENDING.clear();
    }
}
