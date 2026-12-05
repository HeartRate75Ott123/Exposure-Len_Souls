package com.plumejade.lensouls.jicanggui.entity;

import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 轻量无损地表假方块实体（采样落点真实 {@link BlockState}，抛物线旋转坠落后缩放消失，绝对不破坏任何真实方块）。
 */
public class FakeDebrisEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_BLOCK_ID =
            SynchedEntityData.defineId(FakeDebrisEntity.class, EntityDataSerializers.INT);

    public float spinPitch;
    public float spinYaw;
    public float spinRoll;
    public float rotPitch;
    public float rotYaw;
    public float rotRoll;
    public int maxLife = 28;
    public int age;

    public FakeDebrisEntity(EntityType<? extends FakeDebrisEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static FakeDebrisEntity createClient(Level level, Vec3 pos, Vec3 vel, BlockState state, int maxLife) {
        FakeDebrisEntity e = new FakeDebrisEntity(JicangguiEntities.FAKE_DEBRIS.get(), level);
        e.setPos(pos);
        e.setDeltaMovement(vel);
        e.maxLife = maxLife;
        BlockState safe = state.isAir() ? Blocks.STONE.defaultBlockState() : state;
        e.entityData.set(DATA_BLOCK_ID, Block.getId(safe));
        var r = level.random;
        e.spinPitch = (r.nextFloat() - 0.5F) * 26.0F;
        e.spinYaw = (r.nextFloat() - 0.5F) * 26.0F;
        e.spinRoll = (r.nextFloat() - 0.5F) * 26.0F;
        return e;
    }

    public BlockState getBlockState() {
        BlockState s = Block.stateById(entityData.get(DATA_BLOCK_ID));
        return s.isAir() ? Blocks.STONE.defaultBlockState() : s;
    }

    public float getScale(float partialTick) {
        float t = (age + partialTick) / Math.max(1.0F, maxLife);
        if (t < 0.72F) return 0.58F;
        return Math.max(0.0F, 0.58F * (1.0F - (t - 0.72F) / 0.28F));
    }

    public static BlockState sampleGround(Level level, Vec3 pos) {
        BlockPos bp = BlockPos.containing(pos.x, pos.y - 0.5D, pos.z);
        for (int dy = 0; dy < 3; dy++) {
            BlockState s = level.getBlockState(bp.below(dy));
            if (!s.isAir() && s.isSolidRender(level, bp.below(dy))) return s;
        }
        return Blocks.DEEPSLATE.defaultBlockState();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK_ID, Block.getId(Blocks.STONE.defaultBlockState()));
    }

    @Override
    public void tick() {
        age++;
        if (age >= maxLife) {
            discard();
            return;
        }
        Vec3 v = getDeltaMovement().add(0.0D, -0.055D, 0.0D);
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        setDeltaMovement(v.scale(0.97D));
        rotPitch += spinPitch;
        rotYaw += spinYaw;
        rotRoll += spinRoll;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
