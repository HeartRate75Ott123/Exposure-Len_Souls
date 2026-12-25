package com.plumejade.lensouls.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import javax.annotation.Nullable;

/**
 * Non-allocating read access to {@link Entity#persistentData}.
 * Calling {@code Entity#getPersistentData()} allocates a {@code CompoundTag} on every clean entity;
 * read-only hot paths should use {@link #raw(Entity)} and bail out when {@code null} or empty.
 */
@Mixin(Entity.class)
public interface EntityPersistentDataAccessor {

    @Accessor("persistentData")
    @Nullable
    CompoundTag lensouls$rawPersistentData();

    static @Nullable CompoundTag raw(@Nullable Entity entity) {
        return entity == null ? null : ((EntityPersistentDataAccessor) entity).lensouls$rawPersistentData();
    }
}
