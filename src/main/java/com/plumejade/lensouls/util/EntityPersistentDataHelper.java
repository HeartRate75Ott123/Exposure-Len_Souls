package com.plumejade.lensouls.util;

import com.plumejade.lensouls.mixin.EntityPersistentDataAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;

/**
 * Non-allocating read access to {@link Entity#persistentData}.
 * Calling {@code Entity#getPersistentData()} allocates a {@code CompoundTag} on every clean entity;
 * read-only hot paths should use {@link #raw(Entity)} and bail out when {@code null} or empty.
 */
public final class EntityPersistentDataHelper {

    private EntityPersistentDataHelper() {
    }

    public static @Nullable CompoundTag raw(@Nullable Entity entity) {
        return entity == null ? null : ((EntityPersistentDataAccessor) entity).lensouls$rawPersistentData();
    }
}
