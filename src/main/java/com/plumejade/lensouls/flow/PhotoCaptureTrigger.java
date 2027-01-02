package com.plumejade.lensouls.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 通用服务端拍摄进度触发器（ID: {@code lensouls:photo_capture}）。
 * <p>
 * 条件字段：
 * <ul>
 *   <li>{@code ability}: {@code "record"} | {@code "ability_steal"} | {@code "investigate"}</li>
 *   <li>{@code target_type}: {@code "entity"} | {@code "structure"} | {@code "biome"} | {@code "any"}</li>
 *   <li>{@code match}: 精确注册 ID（如 {@code confluence:king_slime}）或标签（如 {@code #lensouls:flow/steal_expand}）</li>
 * </ul>
 * 仅在服务端确认有效快门/能力窃取/调查后调用 {@code trigger*}，绝不信任客户端提交。
 */
public class PhotoCaptureTrigger extends SimpleCriterionTrigger<PhotoCaptureTrigger.TriggerInstance> {

    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, LenSouls.MODID);

    public static final DeferredHolder<CriterionTrigger<?>, PhotoCaptureTrigger> INSTANCE =
            TRIGGERS.register("photo_capture", PhotoCaptureTrigger::new);

    public static void register(IEventBus modEventBus) {
        TRIGGERS.register(modEventBus);
    }

    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    /** 服务端单实体拍摄触发（如能力窃取命中目标）。 */
    public static void triggerEntity(ServerPlayer player, String ability, Entity target) {
        if (player == null || target == null || ability == null) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (id == null) return;
        INSTANCE.get().trigger(player, inst -> inst.matches(player, ability, List.of(id), List.of(), null));
    }

    /** 服务端整帧拍摄触发（同时匹配帧内实体、结构与群系）。 */
    public static void triggerFrame(
            ServerPlayer player,
            String ability,
            Collection<ResourceLocation> entities,
            Collection<ResourceLocation> structures,
            @Nullable ResourceLocation biome
    ) {
        if (player == null || ability == null) return;
        Collection<ResourceLocation> safeEntities = entities == null ? List.of() : entities;
        Collection<ResourceLocation> safeStructures = structures == null ? List.of() : structures;
        INSTANCE.get().trigger(player, inst -> inst.matches(player, ability, safeEntities, safeStructures, biome));
    }

    public record TriggerInstance(
            Optional<ContextAwarePredicate> player,
            Optional<String> ability,
            Optional<String> targetType,
            Optional<String> match
    ) implements SimpleCriterionTrigger.SimpleInstance {

        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player),
                        Codec.STRING.optionalFieldOf("ability").forGetter(TriggerInstance::ability),
                        Codec.STRING.optionalFieldOf("target_type").forGetter(TriggerInstance::targetType),
                        Codec.STRING.optionalFieldOf("match").forGetter(TriggerInstance::match)
                ).apply(instance, TriggerInstance::new)
        );

        public boolean matches(
                ServerPlayer serverPlayer,
                String actualAbility,
                Collection<ResourceLocation> entities,
                Collection<ResourceLocation> structures,
                @Nullable ResourceLocation biome
        ) {
            if (ability.isPresent() && !ability.get().equalsIgnoreCase(actualAbility)) {
                return false;
            }
            String tType = targetType.orElse("any").toLowerCase(Locale.ROOT);
            if (match.isEmpty()) {
                return switch (tType) {
                    case "entity" -> !entities.isEmpty();
                    case "structure" -> !structures.isEmpty();
                    case "biome" -> biome != null;
                    default -> true;
                };
            }
            String pattern = match.get();
            return switch (tType) {
                case "entity" -> matchesAnyEntity(serverPlayer, pattern, entities);
                case "structure" -> matchesAnyStructure(serverPlayer, pattern, structures);
                case "biome" -> biome != null && matchesBiome(serverPlayer, pattern, biome);
                case "any" -> matchesAnyEntity(serverPlayer, pattern, entities)
                        || matchesAnyStructure(serverPlayer, pattern, structures)
                        || (biome != null && matchesBiome(serverPlayer, pattern, biome));
                default -> false;
            };
        }

        private static boolean matchesAnyEntity(ServerPlayer player, String pattern, Collection<ResourceLocation> ids) {
            if (ids.isEmpty()) return false;
            if (pattern.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(pattern.substring(1));
                if (tagId == null) return false;
                TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, tagId);
                for (ResourceLocation id : ids) {
                    if (BuiltInRegistries.ENTITY_TYPE.getHolder(id).map(h -> h.is(tag)).orElse(false)) {
                        return true;
                    }
                }
                return false;
            }
            ResourceLocation exact = ResourceLocation.tryParse(pattern);
            return exact != null && ids.contains(exact);
        }

        private static boolean matchesAnyStructure(ServerPlayer player, String pattern, Collection<ResourceLocation> ids) {
            if (ids.isEmpty()) return false;
            if (pattern.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(pattern.substring(1));
                if (tagId == null) return false;
                TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, tagId);
                Registry<Structure> reg = player.serverLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
                for (ResourceLocation id : ids) {
                    if (reg.getHolder(ResourceKey.create(Registries.STRUCTURE, id)).map(h -> h.is(tag)).orElse(false)) {
                        return true;
                    }
                }
                return false;
            }
            ResourceLocation exact = ResourceLocation.tryParse(pattern);
            return exact != null && ids.contains(exact);
        }

        private static boolean matchesBiome(ServerPlayer player, String pattern, ResourceLocation biomeId) {
            if (pattern.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(pattern.substring(1));
                if (tagId == null) return false;
                TagKey<Biome> tag = TagKey.create(Registries.BIOME, tagId);
                Registry<Biome> reg = player.serverLevel().registryAccess().registryOrThrow(Registries.BIOME);
                return reg.getHolder(ResourceKey.create(Registries.BIOME, biomeId)).map(h -> h.is(tag)).orElse(false);
            }
            ResourceLocation exact = ResourceLocation.tryParse(pattern);
            return exact != null && exact.equals(biomeId);
        }
    }
}
