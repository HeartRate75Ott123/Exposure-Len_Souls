package com.plumejade.lensouls.jicanggui.arena;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Optional;

/**
 * 「终焉圣骸 · 五指悬庭」v6 空间布局常量与 39 切片索引表。
 * <p>
 * <ul>
 *   <li>原点 {@code (0, 0, 0)} 严格对应圆形斗技场广场正中心（{@code PLAZA_Y}）；</li>
 *   <li>战斗核心区：{@code R <= 40}（直径 80 格，完全平整、露空）；</li>
 *   <li>整体包围盒：X {@code [-85, 81]}，Y {@code [-44, 117]}，Z {@code [-79, 116]}；</li>
 *   <li>当前仅生成建筑本体，不投放季沧癸 Boss（预留广场中心坐标供后续触发演出使用）。</li>
 * </ul>
 */
public final class FiveFingerArenaLayout {

    public static final double ARENA_RADIUS = 40.0D;

    public static final int REL_MIN_X = -85;
    public static final int REL_MAX_X = 81;
    public static final int REL_MIN_Y = -48;
    public static final int REL_MAX_Y = 113;
    public static final int REL_MIN_Z = -79;
    public static final int REL_MAX_Z = 116;

    /** 暮色森林终焉高原地表之上抬升的悬浮高度（广场 Y >= 178，保证底部尖锥悬空、顶部光环不超 383）。 */
    public static final int TWILIGHT_MIN_PLAZA_Y = 178;
    public static final int TWILIGHT_ELEVATION_OFFSET = 60;

    /** 「朝之核」待交互态悬浮在广场中心上方的格数（广场地面 Y 为 plazaCenter.getY()，玩家站在 +1.0D）。 */
    public static final double DAWN_CORE_Y_OFFSET = 1.6D;

    public record TileSpec(String name, int rx, int ry, int rz, int sx, int sy, int sz) {
        public ResourceLocation templateId() {
            return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "five_finger_arena/" + name);
        }

        public BoundingBox worldBox(int plazaX, int plazaY, int plazaZ) {
            int x0 = plazaX + rx;
            int y0 = plazaY + ry;
            int z0 = plazaZ + rz;
            return new BoundingBox(x0, y0, z0, x0 + sx - 1, y0 + sy - 1, z0 + sz - 1);
        }
    }

    public static final List<TileSpec> TILES = List.of(
            new TileSpec("tile_115_0_111", 11, -48, 17, 48, 48, 48),
            new TileSpec("tile_115_0_15", 11, -48, -79, 48, 48, 48),
            new TileSpec("tile_115_0_63", 11, -48, -31, 48, 48, 48),
            new TileSpec("tile_115_144_15", 11, 96, -79, 48, 18, 48),
            new TileSpec("tile_115_144_63", 11, 96, -31, 48, 18, 48),
            new TileSpec("tile_115_48_111", 11, 0, 17, 48, 48, 48),
            new TileSpec("tile_115_48_15", 11, 0, -79, 48, 48, 48),
            new TileSpec("tile_115_48_63", 11, 0, -31, 48, 48, 48),
            new TileSpec("tile_115_96_111", 11, 48, 17, 48, 48, 48),
            new TileSpec("tile_115_96_15", 11, 48, -79, 48, 48, 48),
            new TileSpec("tile_163_0_111", 59, -48, 17, 23, 48, 48),
            new TileSpec("tile_163_0_63", 59, -48, -31, 23, 48, 48),
            new TileSpec("tile_163_144_15", 59, 96, -79, 23, 18, 48),
            new TileSpec("tile_163_48_111", 59, 0, 17, 23, 48, 48),
            new TileSpec("tile_163_48_15", 59, 0, -79, 23, 48, 48),
            new TileSpec("tile_163_48_63", 59, 0, -31, 23, 48, 48),
            new TileSpec("tile_163_96_111", 59, 48, 17, 23, 48, 48),
            new TileSpec("tile_163_96_15", 59, 48, -79, 23, 48, 48),
            new TileSpec("tile_163_96_63", 59, 48, -31, 23, 48, 48),
            new TileSpec("tile_19_0_111", -85, -48, 17, 48, 48, 48),
            new TileSpec("tile_19_0_15", -85, -48, -79, 48, 48, 48),
            new TileSpec("tile_19_0_63", -85, -48, -31, 48, 48, 48),
            new TileSpec("tile_19_48_111", -85, 0, 17, 48, 48, 48),
            new TileSpec("tile_19_48_15", -85, 0, -79, 48, 48, 48),
            new TileSpec("tile_19_48_63", -85, 0, -31, 48, 48, 48),
            new TileSpec("tile_19_96_15", -85, 48, -79, 48, 48, 48),
            new TileSpec("tile_19_96_63", -85, 48, -31, 48, 48, 48),
            new TileSpec("tile_67_0_111", -37, -48, 17, 48, 48, 48),
            new TileSpec("tile_67_0_15", -37, -48, -79, 48, 48, 48),
            new TileSpec("tile_67_0_159", -37, -48, 65, 48, 48, 48),
            new TileSpec("tile_67_0_207", -37, -48, 113, 48, 48, 4),
            new TileSpec("tile_67_0_63", -37, -48, -31, 48, 48, 48),
            new TileSpec("tile_67_144_15", -37, 96, -79, 48, 18, 48),
            new TileSpec("tile_67_144_63", -37, 96, -31, 48, 18, 48),
            new TileSpec("tile_67_48_111", -37, 0, 17, 48, 48, 48),
            new TileSpec("tile_67_48_15", -37, 0, -79, 48, 48, 48),
            new TileSpec("tile_67_48_159", -37, 0, 65, 48, 48, 48),
            new TileSpec("tile_67_48_207", -37, 0, 113, 48, 48, 4),
            new TileSpec("tile_67_48_63", -37, 0, -31, 48, 48, 48)
    );

    private FiveFingerArenaLayout() {
    }

    /** 根据维度高度范围计算安全的悬浮广场高度（保证底锥不埋地、顶环不越界）。 */
    public static int resolveTwilightPlazaY(int surfaceY, int minBuildY, int maxBuildY) {
        int desired = Math.max(surfaceY + TWILIGHT_ELEVATION_OFFSET, TWILIGHT_MIN_PLAZA_Y);
        int maxSafe = maxBuildY - REL_MAX_Y - 4;
        int minSafe = minBuildY - REL_MIN_Y + 4;
        if (maxSafe < minSafe) {
            return desired;
        }
        return Math.max(minSafe, Math.min(desired, maxSafe));
    }

    /**
     * 在广场中心上方 {@code plazaCenter.getY() + DAWN_CORE_Y_OFFSET} 处生成 {@code IDLE_CENTER} 态的「朝之核」。
     * 若中心 6 格范围内已存在 {@link DawnCoreEntity}，则直接复用已有实体；复用时若其仍处于待交互态，
     * 会把位置归位到当前目标高度（老存档里的既有朝之核执行一次 {@code /lensouls arena reset} 即可同步新高度）。
     */
    public static DawnCoreEntity spawnCenterDawnCore(ServerLevel level, BlockPos plazaCenter) {
        double x = plazaCenter.getX() + 0.5D;
        double y = plazaCenter.getY() + DAWN_CORE_Y_OFFSET;
        double z = plazaCenter.getZ() + 0.5D;
        AABB searchBox = new AABB(
                x - 6.0D, y - 6.0D, z - 6.0D,
                x + 6.0D, y + 6.0D, z + 6.0D
        );
        List<DawnCoreEntity> existing = level.getEntitiesOfClass(DawnCoreEntity.class, searchBox);
        if (!existing.isEmpty()) {
            DawnCoreEntity reused = existing.get(0);
            // 待交互态才归位；演出中（被举起 / 升空 / 战后浮现）的位置由演出逻辑负责，不在这里干预。
            if (reused.getMode() == DawnCoreEntity.MODE_IDLE_CENTER
                    && (Math.abs(reused.getX() - x) > 1.0E-3D
                    || Math.abs(reused.getY() - y) > 1.0E-3D
                    || Math.abs(reused.getZ() - z) > 1.0E-3D)) {
                reused.moveTo(x, y, z, reused.getYRot(), reused.getXRot());
                reused.setArenaCenter(plazaCenter);
            }
            return reused;
        }

        DawnCoreEntity core = JicangguiEntities.DAWN_CORE.get().create(level);
        if (core == null) {
            return null;
        }
        core.moveTo(x, y, z, 0.0F, 0.0F);
        core.setMode(DawnCoreEntity.MODE_IDLE_CENTER);
        core.setArenaCenter(plazaCenter);
        core.setPulse(1.0F);
        level.addFreshEntity(core);
        return core;
    }

    /**
     * 在指定世界的 {@code plazaCenter} 处即时放置整座 39 切片五指悬庭（供超平坦测试命令使用），
     * 并在广场中央自动生成「朝之核」。
     *
     * @return 成功放置的切片数
     */
    public static int placeInWorld(ServerLevel level, BlockPos plazaCenter) {
        StructureTemplateManager mgr = level.getStructureManager();
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        RandomSource random = level.getRandom();
        int placed = 0;
        for (TileSpec tile : TILES) {
            Optional<StructureTemplate> opt = mgr.get(tile.templateId());
            if (opt.isEmpty()) {
                LenSouls.LOGGER.warn("[FiveFingerArena] Missing structure template: {}", tile.templateId());
                continue;
            }
            BlockPos origin = plazaCenter.offset(tile.rx(), tile.ry(), tile.rz());
            opt.get().placeInWorld(level, origin, origin, settings, random, Block.UPDATE_CLIENTS);
            placed++;
        }
        if (placed > 0) {
            spawnCenterDawnCore(level, plazaCenter);
        }
        return placed;
    }
}
