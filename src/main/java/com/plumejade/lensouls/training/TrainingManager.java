package com.plumejade.lensouls.training;

import com.plumejade.lensouls.boss.BossCounterWindowDetector;
import com.plumejade.lensouls.boss.BossToughnessManager;
import com.plumejade.lensouls.combat.CounterRiposteTracker;
import com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiData;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiHandler;
import com.plumejade.lensouls.config.ArmorElementDefenseLoader;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.gui.ReinforceMenu;
import com.plumejade.lensouls.integration.ParagliderStamina;
import com.plumejade.lensouls.integration.PhotoSetEffects;
import com.plumejade.lensouls.integration.PhotoSetRegistry;
import com.plumejade.lensouls.item.EntityPhotographItem;
import com.plumejade.lensouls.item.ModItems;
import com.plumejade.lensouls.item.PhotoAlbumItem;
import com.plumejade.lensouls.training.TrainingDimension.TrainingModule;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.item.camera.Attachment;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 独立教学维度服务端总控：独立轨道传送、无损回归、全槽位临时演练物品回收、8 大训练关渐进实操判定。
 */
public final class TrainingManager {

    private static final ResourceLocation FILM_CAMERA_ID = ResourceLocation.fromNamespaceAndPath("exposure", "camera");

    private static final class Session {
        TrainingModule module;
        int stepIndex = 0;
        UUID dummyId = null;
        int tickCounter = 0;
        int holdFilmCamTicks = 0;
        long stepEnteredTick = 0L;
        int parryCycleTick = 0;
        int goldCycleTick = 0;
        float elemDmgPlain = -1f;
        float elemDmgCounter = -1f;
        float elemDmgSuppressed = -1f;
        float lastMetricA = 0f;
        float lastMetricB = 0f;
        float lastMetricC = 0f;

        Session(TrainingModule module, long now) {
            this.module = module;
            this.stepEnteredTick = now;
            if (module == TrainingModule.ELEMENT_SYSTEM) {
                this.lastMetricA = -1f;
                this.lastMetricB = -1f;
                this.lastMetricC = -1f;
            }
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private TrainingManager() {}

    public static void initHooks() {
        RoninSwordArtsHandler.trainingHook = (player, isPerfect) -> {
            Session s = SESSIONS.get(player.getUUID());
            if (s == null || s.module != TrainingModule.RONIN_ARTS || !TrainingDimension.in(player.level())) return;
            if (s.stepIndex == 0 && isPerfect) {
                advanceStep(player, s);
            } else if (s.stepIndex == 1 && !isPerfect) {
                advanceStep(player, s);
            }
        };
        XuYuShiHandler.trainingHook = (player, isParry) -> {
            Session s = SESSIONS.get(player.getUUID());
            if (s == null || s.module != TrainingModule.XUYUSHI_PARRY || !TrainingDimension.in(player.level())) return;
            if (s.stepIndex == 0 && !isParry) {
                advanceStep(player, s);
            } else if (s.stepIndex == 1 && isParry) {
                advanceStep(player, s);
            }
        };
        ReinforceMenu.trainingFusionHook = player -> {
            Session s = SESSIONS.get(player.getUUID());
            if (s == null || s.module != TrainingModule.ELEMENT_FUSION || !TrainingDimension.in(player.level())) return;
            if (s.stepIndex < s.module.totalSteps) {
                s.stepIndex = s.module.totalSteps - 1;
                advanceStep(player, s);
            }
        };
    }

    public static void openCatalog(ServerPlayer player) {
        TrainingAttachments.Data data = player.getData(TrainingAttachments.TRAINING_DATA.get());
        Session s = SESSIONS.get(player.getUUID());
        int modIdx = (TrainingDimension.in(player.level()) && s != null) ? s.module.index : -1;
        int step = s != null ? s.stepIndex : 0;
        int total = s != null ? s.module.totalSteps : 0;
        String hint = s != null ? hintKey(s.module, step) : "";
        int flags = data.suppressBriefing() ? TrainingStatePacket.FLAG_SUPPRESS_BRIEFING : 0;
        float mA = s != null ? s.lastMetricA : 0f;
        float mB = s != null ? s.lastMetricB : 0f;
        float mC = s != null ? s.lastMetricC : 0f;
        PacketDistributor.sendToPlayer(player, new TrainingStatePacket(
                data.completedMask(), modIdx, step, total, hint, true, flags, mA, mB, mC));
    }

    public static void setSuppressBriefing(ServerPlayer player, boolean suppress) {
        TrainingAttachments.Data cur = player.getData(TrainingAttachments.TRAINING_DATA.get());
        player.setData(TrainingAttachments.TRAINING_DATA.get(), cur.withSuppressBriefing(suppress));
    }

    public static void markBriefingSeen(ServerPlayer player, int moduleIndex) {
        if (moduleIndex < 0 || moduleIndex >= TrainingModule.values().length) return;
        TrainingAttachments.Data cur = player.getData(TrainingAttachments.TRAINING_DATA.get());
        if (!cur.hasSeenBriefing(moduleIndex)) {
            player.setData(TrainingAttachments.TRAINING_DATA.get(), cur.withSeenBriefing(moduleIndex));
        }
    }

    public static void nextModule(ServerPlayer player, int currentModuleIndex) {
        int nextIdx = currentModuleIndex + 1;
        if (nextIdx >= 0 && nextIdx < TrainingModule.values().length) {
            enterModule(player, TrainingModule.byIndex(nextIdx));
        } else {
            returnToOrigin(player);
        }
    }

    public static void replayModule(ServerPlayer player, int moduleIndex) {
        enterModule(player, TrainingModule.byIndex(moduleIndex));
    }

    public static void enterModule(ServerPlayer player, TrainingModule module) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel targetLevel = server.getLevel(TrainingDimension.KEY);
        if (targetLevel == null) {
            player.sendSystemMessage(Component.translatable("message.lensouls.training.dim_missing")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        // 记录进入前的精确回归坐标（仅从非教学维度进入时记录）
        if (!TrainingDimension.in(player.level())) {
            TrainingAttachments.Data cur = player.getData(TrainingAttachments.TRAINING_DATA.get());
            String dimStr = player.level().dimension().location().toString();
            player.setData(TrainingAttachments.TRAINING_DATA.get(),
                    cur.withReturnPoint(dimStr, player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        }

        cleanupTempItems(player);
        cleanupLaneEntities(targetLevel, player.getUUID());
        RoninSwordArtsHandler.setTempTrainingGrant(player.getUUID(), module == TrainingModule.RONIN_ARTS);

        double cx = TrainingDimension.laneCenterX(player.getUUID());
        player.teleportTo(targetLevel, cx, TrainingDimension.FLOOR_Y + 0.1, 7.5, 180f, 0f);
        player.setHealth(player.getMaxHealth());

        Session session = new Session(module, targetLevel.getGameTime());
        SESSIONS.put(player.getUUID(), session);
        setupModule(player, targetLevel, cx, session);

        TrainingAttachments.Data data = player.getData(TrainingAttachments.TRAINING_DATA.get());
        boolean showBriefing = !data.suppressBriefing() && !data.hasSeenBriefing(module.index);
        if (showBriefing) {
            data = data.withSeenBriefing(module.index);
            player.setData(TrainingAttachments.TRAINING_DATA.get(), data);
        }
        int flags = TrainingStatePacket.FLAG_TRANSITION_PULSE
                | (showBriefing ? TrainingStatePacket.FLAG_SHOW_BRIEFING : 0)
                | (data.suppressBriefing() ? TrainingStatePacket.FLAG_SUPPRESS_BRIEFING : 0);
        syncSession(player, session, false, flags);
    }

    public static void resetDummy(ServerPlayer player) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || !(player.level() instanceof ServerLevel sl) || !TrainingDimension.in(sl)) return;
        double cx = TrainingDimension.laneCenterX(player.getUUID());
        cleanupLaneEntities(sl, player.getUUID());
        spawnDummy(player, sl, cx, s.module);
        player.displayClientMessage(Component.translatable("message.lensouls.training.dummy_reset"), true);
    }

    public static void returnToOrigin(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        if (TrainingDimension.in(player.level()) && player.level() instanceof ServerLevel sl) {
            cleanupLaneEntities(sl, player.getUUID());
        }
        cleanupTempItems(player);
        RoninSwordArtsHandler.setTempTrainingGrant(player.getUUID(), false);
        SESSIONS.remove(player.getUUID());

        TrainingAttachments.Data data = player.getData(TrainingAttachments.TRAINING_DATA.get());
        ServerLevel dest = server.overworld();
        double x = dest.getSharedSpawnPos().getX() + 0.5;
        double y = dest.getSharedSpawnPos().getY() + 1.0;
        double z = dest.getSharedSpawnPos().getZ() + 0.5;
        float yaw = 0f, pitch = 0f;

        if (data.hasReturnPoint()) {
            ResourceLocation dimId = ResourceLocation.tryParse(data.returnDim());
            if (dimId != null) {
                ServerLevel saved = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
                if (saved != null) {
                    dest = saved;
                    x = data.returnX();
                    y = data.returnY();
                    z = data.returnZ();
                    yaw = data.returnYaw();
                    pitch = data.returnPitch();
                }
            }
            player.setData(TrainingAttachments.TRAINING_DATA.get(), data.withoutReturnPoint());
        }
        player.teleportTo(dest, x, y, z, yaw, pitch);
        int flags = TrainingStatePacket.FLAG_TRANSITION_PULSE
                | (data.suppressBriefing() ? TrainingStatePacket.FLAG_SUPPRESS_BRIEFING : 0);
        PacketDistributor.sendToPlayer(player, new TrainingStatePacket(
                data.completedMask(), -1, 0, 0, "", false, flags, 0f, 0f, 0f));
    }

    private static ItemStack optionalItem(String id, int count) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getOptional(rl)
                .map(item -> new ItemStack(item, count))
                .orElse(ItemStack.EMPTY);
    }

    private static void preloadFilm(ItemStack camera, ItemStack filmOrSlide) {
        if (camera.isEmpty() || filmOrSlide.isEmpty()) return;
        try {
            if (camera.getItem() instanceof CameraItem ci) {
                ci.getFilmAttachment().set(camera, filmOrSlide);
            }
        } catch (Throwable ignored) {}
    }

    private static void preloadLens(ItemStack camera, ItemStack lens) {
        if (camera.isEmpty() || lens.isEmpty()) return;
        try {
            Attachment.LENS.set(camera, lens);
        } catch (Throwable ignored) {}
    }

    private static void setupModule(ServerPlayer player, ServerLevel level, double cx, Session session) {
        spawnDummy(player, level, cx, session.module);
        switch (session.module) {
            case CAMERA_BASICS -> {
                ItemStack instant = optionalItem("exposure_polaroid:instant_camera", 1);
                if (instant.isEmpty()) instant = optionalItem("exposure:camera", 1);
                if (!instant.isEmpty()) {
                    ItemStack preloadedSlides = optionalItem("exposure_polaroid:instant_color_slide", 4);
                    if (preloadedSlides.isEmpty()) preloadedSlides = optionalItem("exposure:color_film", 1);
                    preloadFilm(instant, markTemp(preloadedSlides));
                    instant.set(DataComponents.CUSTOM_NAME, Component.literal("演练拍立得相机").withStyle(ChatFormatting.AQUA));
                    giveIfMissing(player, markTemp(instant));
                }
                ItemStack slides = optionalItem("exposure_polaroid:instant_color_slide", 4);
                if (!slides.isEmpty()) giveIfMissing(player, markTemp(slides));

                ItemStack filmCam = optionalItem("exposure:camera", 1);
                if (!filmCam.isEmpty()) {
                    ItemStack film = optionalItem("exposure:color_film", 1);
                    preloadFilm(filmCam, markTemp(film));
                    filmCam.set(DataComponents.CUSTOM_NAME, Component.literal("演练胶卷相机").withStyle(ChatFormatting.GOLD));
                    giveIfMissing(player, markTemp(filmCam));
                }
            }
            case TOUGHNESS_GOLD -> {
                ItemStack lens = markTemp(new ItemStack(ModItems.LENS_TIER_4.get()));
                ItemStack cam = optionalItem("exposure:camera", 1);
                if (!cam.isEmpty()) {
                    preloadFilm(cam, markTemp(optionalItem("exposure:color_film", 1)));
                    preloadLens(cam, lens.copy());
                    cam.set(DataComponents.CUSTOM_NAME, Component.literal("演练相机（已装4级透镜）").withStyle(ChatFormatting.AQUA));
                    giveIfMissing(player, markTemp(cam));
                } else {
                    giveIfMissing(player, lens);
                }
                ItemStack sword = markTemp(new ItemStack(Items.IRON_SWORD));
                sword.set(DataComponents.CUSTOM_NAME, Component.literal("演练补刀铁剑").withStyle(ChatFormatting.YELLOW));
                giveIfMissing(player, sword);
            }
            case ELEMENT_SYSTEM -> {
                ItemStack plain = markTemp(new ItemStack(Items.IRON_SWORD));
                plain.set(DataComponents.CUSTOM_NAME, Component.literal("演练对照剑（无元素）").withStyle(ChatFormatting.GRAY));
                giveIfMissing(player, plain);

                ItemStack armor = markTemp(new ItemStack(Items.GOLDEN_CHESTPLATE));
                CompoundTag tag = armor.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                CompoundTag def = new CompoundTag();
                def.putInt("fire", 3);
                tag.put(ArmorElementDefenseLoader.NBT_ARMOR_DEFENSE, def);
                armor.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                armor.set(DataComponents.CUSTOM_NAME, Component.literal("演练火抗胸甲（火抗+3）").withStyle(ChatFormatting.AQUA));
                giveIfMissing(player, armor);

                ItemStack sword = markTemp(new ItemStack(Items.DIAMOND_SWORD));
                CompoundTag stag = sword.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                CompoundTag act = new CompoundTag();
                act.putInt("water", 3);
                stag.put(ItemElementActivityLoader.NBT_FUSED_ELEMENTS, act);
                sword.set(DataComponents.CUSTOM_DATA, CustomData.of(stag));
                sword.set(DataComponents.CUSTOM_NAME, Component.literal("演练水元素剑（水+3）").withStyle(ChatFormatting.GREEN));
                giveIfMissing(player, sword);
            }
            case RONIN_ARTS -> {
                ItemStack blade = markTemp(new ItemStack(Items.IRON_SWORD));
                blade.set(DataComponents.CUSTOM_NAME, Component.literal("演练浪人太刀").withStyle(ChatFormatting.GOLD));
                giveIfMissing(player, blade);
            }
            case XUYUSHI_PARRY -> {
                ItemStack xys = markTemp(new ItemStack(ModItems.XU_YU_SHI.get()));
                CompoundTag root = XuYuShiData.readOrInitRoot(xys);
                ItemStack red = markTemp(new ItemStack(Items.NETHERITE_SWORD));
                red.set(DataComponents.CUSTOM_NAME, Component.literal("红槽演练锋").withStyle(ChatFormatting.RED));
                ItemStack blue = markTemp(new ItemStack(Items.DIAMOND_SWORD));
                blue.set(DataComponents.CUSTOM_NAME, Component.literal("蓝槽演练御").withStyle(ChatFormatting.AQUA));
                XuYuShiData.saveSlot(root, XuYuShiData.KEY_RED, red, player.registryAccess());
                XuYuShiData.saveSlot(root, XuYuShiData.KEY_BLUE, blue, player.registryAccess());
                XuYuShiData.writeRoot(xys, root);
                giveIfMissing(player, xys);
            }
            case BARRAGE_STAMINA -> {
                CounterRiposteTracker.grant(player, 200);
                if (ParagliderStamina.available()) {
                    double max = ParagliderStamina.max(player);
                    if (Double.isFinite(max) && max > 0.0) {
                        ParagliderStamina.restore(player, max, 0.0);
                    }
                }
                ItemStack barragePhoto = markTemp(EntityPhotographItem.create("cataclysm:ender_guardian"));
                giveIfMissing(player, barragePhoto);
                ItemStack sword = markTemp(new ItemStack(Items.DIAMOND_SWORD));
                sword.set(DataComponents.CUSTOM_NAME, Component.literal("演练长剑").withStyle(ChatFormatting.LIGHT_PURPLE));
                giveIfMissing(player, sword);
            }
            case ELEMENT_FUSION -> {
                ItemStack hammer = markTemp(new ItemStack(ModItems.DIMENSIONAL_HAMMER.get()));
                hammer.set(DataComponents.CUSTOM_NAME, Component.literal("演练次元锤").withStyle(ChatFormatting.AQUA));
                giveIfMissing(player, hammer);

                ItemStack base = markTemp(new ItemStack(Items.IRON_SWORD));
                CompoundTag bt = base.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                CompoundTag bf = new CompoundTag();
                bf.putInt("fire", 1);
                bt.put(ItemElementActivityLoader.NBT_FUSED_ELEMENTS, bf);
                base.set(DataComponents.CUSTOM_DATA, CustomData.of(bt));
                base.set(DataComponents.CUSTOM_NAME, Component.literal("演练底胚剑（火+1）").withStyle(ChatFormatting.GOLD));
                giveIfMissing(player, base);

                ItemStack donor = markTemp(new ItemStack(Items.IRON_SWORD));
                CompoundTag dt = donor.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                CompoundTag df = new CompoundTag();
                df.putInt("fire", 3);
                df.putInt("water", 2);
                dt.put(ItemElementActivityLoader.NBT_FUSED_ELEMENTS, df);
                donor.set(DataComponents.CUSTOM_DATA, CustomData.of(dt));
                donor.set(DataComponents.CUSTOM_NAME, Component.literal("演练副剑（火+3 / 水+2）").withStyle(ChatFormatting.GREEN));
                giveIfMissing(player, donor);
            }
            case LOADOUT_ALBUM -> {
                ItemStack album = markTemp(new ItemStack(ModItems.PHOTO_ALBUM.get()));
                album.set(DataComponents.CUSTOM_NAME, Component.literal("演练相册").withStyle(ChatFormatting.AQUA));
                giveIfMissing(player, album);
                giveIfMissing(player, markTemp(EntityPhotographItem.create("dwarfs_tyranny:dwarf_blacksmith")));
                giveIfMissing(player, markTemp(EntityPhotographItem.create("dwarfs_tyranny:dwarf_villager")));
            }
        }
    }

    private static void spawnDummy(ServerPlayer player, ServerLevel level, double cx, TrainingModule module) {
        LivingEntity dummy;
        if (module == TrainingModule.TOUGHNESS_GOLD || module == TrainingModule.XUYUSHI_PARRY) {
            IronGolem g = EntityType.IRON_GOLEM.create(level);
            if (g == null) return;
            g.setPlayerCreated(false);
            dummy = g;
        } else {
            Zombie z = EntityType.ZOMBIE.create(level);
            if (z == null) return;
            z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            z.setDropChance(EquipmentSlot.HEAD, 0.0f);
            dummy = z;
        }
        dummy.moveTo(cx, TrainingDimension.FLOOR_Y + 0.1, 0.5, 0f, 0f);
        if (dummy instanceof Mob mob) {
            mob.goalSelector.removeAllGoals(g -> true);
            mob.targetSelector.removeAllGoals(g -> true);
            mob.setPersistenceRequired();
        }
        var hp = dummy.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(5000.0);
        var kb = dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.setBaseValue(1.0);
        dummy.setHealth(5000.0f);
        dummy.getPersistentData().putBoolean(TrainingDimension.NBT_TRAINING_DUMMY, true);
        dummy.setCustomName(Component.translatable("entity.lensouls.training_dummy").withStyle(ChatFormatting.YELLOW));
        dummy.setCustomNameVisible(true);
        // 第 3 关初期不先挂水抑制，等玩家穿甲换水剑打中第 2 步再挂上，以便对照破稀释增伤
        level.addFreshEntity(dummy);
        if (module == TrainingModule.TOUGHNESS_GOLD) {
            BossToughnessManager.getInstance().registerTrainingDummy(dummy, 2);
        }
        Session s = SESSIONS.get(player.getUUID());
        if (s != null) s.dummyId = dummy.getUUID();
    }

    private static ItemStack markTemp(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putBoolean(TrainingDimension.NBT_TRAINING_TEMP, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static void giveIfMissing(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 全槽位回收：主背包 + 护甲槽 + 副手 + 鼠标抓取物 + Curios 普通/装饰槽 + 私人相册内夹带的临时照。 */
    private static void cleanupTempItems(ServerPlayer player) {
        var inv = player.getInventory();
        boolean invChanged = false;
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack s = inv.items.get(i);
            if (isTemp(s)) {
                inv.items.set(i, ItemStack.EMPTY);
                invChanged = true;
            } else if (cleanAlbumTempPhotos(s)) {
                invChanged = true;
            }
        }
        for (int i = 0; i < inv.armor.size(); i++) {
            ItemStack s = inv.armor.get(i);
            if (isTemp(s)) {
                inv.armor.set(i, ItemStack.EMPTY);
                invChanged = true;
            } else if (cleanAlbumTempPhotos(s)) {
                invChanged = true;
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            ItemStack s = inv.offhand.get(i);
            if (isTemp(s)) {
                inv.offhand.set(i, ItemStack.EMPTY);
                invChanged = true;
            } else if (cleanAlbumTempPhotos(s)) {
                invChanged = true;
            }
        }
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (isTemp(s)) {
                inv.setItem(i, ItemStack.EMPTY);
                invChanged = true;
            } else if (cleanAlbumTempPhotos(s)) {
                invChanged = true;
            }
        }
        if (invChanged) inv.setChanged();

        ItemStack carried = player.containerMenu.getCarried();
        if (isTemp(carried)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        } else {
            cleanAlbumTempPhotos(carried);
        }

        boolean[] curioChanged = {false};
        try {
            CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
                for (var sh : handler.getCurios().values()) {
                    if (cleanCurioHandler(sh.getStacks())) curioChanged[0] = true;
                    if (cleanCurioHandler(sh.getCosmeticStacks())) curioChanged[0] = true;
                }
            });
        } catch (Throwable ignored) {}
        if (curioChanged[0]) {
            PhotoSetEffects.invalidateGear(player.getUUID());
        }
    }

    private static boolean cleanCurioHandler(IDynamicStackHandler stacks) {
        boolean changed = false;
        if (stacks == null) return false;
        for (int i = 0; i < stacks.getSlots(); i++) {
            ItemStack s = stacks.getStackInSlot(i);
            if (s.isEmpty()) continue;
            if (isTemp(s)) {
                stacks.setStackInSlot(i, ItemStack.EMPTY);
                changed = true;
            } else if (cleanAlbumTempPhotos(s)) {
                stacks.setStackInSlot(i, s);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean cleanAlbumTempPhotos(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof PhotoAlbumItem) || isTemp(stack)) {
            return false;
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null) return false;
        List<ItemStack> kept = new ArrayList<>();
        boolean removed = false;
        for (ItemStack photo : contents.nonEmptyItems()) {
            if (isTemp(photo)) {
                removed = true;
            } else {
                kept.add(photo.copy());
            }
        }
        if (removed) {
            stack.set(DataComponents.CONTAINER,
                    kept.isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(kept));
        }
        return removed;
    }

    private static boolean isTemp(ItemStack s) {
        if (s == null || s.isEmpty()) return false;
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.contains(TrainingDimension.NBT_TRAINING_TEMP)
                && cd.getUnsafe().getBoolean(TrainingDimension.NBT_TRAINING_TEMP);
    }

    private static void cleanupLaneEntities(ServerLevel level, UUID playerId) {
        double cx = TrainingDimension.laneCenterX(playerId);
        AABB box = new AABB(cx - 48, 0, -48, cx + 48, 256, 48);
        for (Entity e : level.getEntitiesOfClass(LivingEntity.class, box,
                en -> !(en instanceof ServerPlayer) && en.getPersistentData().getBoolean(TrainingDimension.NBT_TRAINING_DUMMY))) {
            e.discard();
        }
    }

    private static void advanceStep(ServerPlayer player, Session s) {
        s.stepIndex++;
        s.stepEnteredTick = player.level().getGameTime();
        s.parryCycleTick = 0;
        s.goldCycleTick = 0;
        if (s.module != TrainingModule.ELEMENT_SYSTEM) {
            s.lastMetricA = 0f;
            s.lastMetricB = 0f;
            s.lastMetricC = 0f;
        }
        int extraFlags = 0;
        if (s.stepIndex >= s.module.totalSteps) {
            TrainingAttachments.Data data = player.getData(TrainingAttachments.TRAINING_DATA.get()).withCompleted(s.module.index);
            player.setData(TrainingAttachments.TRAINING_DATA.get(), data);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    SoundSource.PLAYERS, 0.8f, 1.15f);
            player.displayClientMessage(Component.translatable("message.lensouls.training.module_complete",
                    Component.translatable(s.module.titleKey())).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            s.stepIndex = s.module.totalSteps;
            extraFlags |= TrainingStatePacket.FLAG_JUST_COMPLETED;
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.75f, 1.4f);
        }
        syncSession(player, s, false, extraFlags);
    }

    private static void syncSession(ServerPlayer player, Session s, boolean openCatalog, int extraFlags) {
        TrainingAttachments.Data data = player.getData(TrainingAttachments.TRAINING_DATA.get());
        int flags = extraFlags | (data.suppressBriefing() ? TrainingStatePacket.FLAG_SUPPRESS_BRIEFING : 0);
        PacketDistributor.sendToPlayer(player, new TrainingStatePacket(
                data.completedMask(), s.module.index, s.stepIndex, s.module.totalSteps,
                hintKey(s.module, s.stepIndex), openCatalog, flags,
                s.lastMetricA, s.lastMetricB, s.lastMetricC));
    }

    private static void syncMetrics(ServerPlayer player, Session s, float a, float b, float c) {
        if (Math.abs(a - s.lastMetricA) < 0.01f
                && Math.abs(b - s.lastMetricB) < 0.01f
                && Math.abs(c - s.lastMetricC) < 0.01f) {
            return;
        }
        s.lastMetricA = a;
        s.lastMetricB = b;
        s.lastMetricC = c;
        syncSession(player, s, false, 0);
    }

    private static String hintKey(TrainingModule m, int step) {
        if (step >= m.totalSteps) return "training.lensouls.hint.done";
        return "training.lensouls.hint." + m.key + "." + step;
    }

    @SubscribeEvent
    public static void onFrameAdded(FrameAddedEvent event) {
        if (!(event.getCameraHolderEntity() instanceof ServerPlayer player)) return;
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || !TrainingDimension.in(player.level())) return;
        if (s.module == TrainingModule.CAMERA_BASICS && (s.stepIndex == 0 || s.stepIndex == 1)) {
            advanceStep(player, s);
        } else if (s.module == TrainingModule.TOUGHNESS_GOLD && s.stepIndex == 0) {
            advanceStep(player, s);
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide()) return;
        LivingEntity target = event.getEntity();
        if (!target.getPersistentData().getBoolean(TrainingDimension.NBT_TRAINING_DUMMY)) return;
        if (target.getHealth() < 1500f) target.setHealth(target.getMaxHealth());

        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || !TrainingDimension.in(player.level())) return;
        long now = player.level().getGameTime();

        if (s.module == TrainingModule.TOUGHNESS_GOLD && s.stepIndex == 1 && event.getNewDamage() >= 4f) {
            advanceStep(player, s);
        } else if (s.module == TrainingModule.ELEMENT_SYSTEM) {
            int waterLvl = ItemElementActivityLoader.getLevel(player.getMainHandItem(), ElementDamage.WATER);
            float dealt = event.getNewDamage();
            if (s.stepIndex == 0 && waterLvl <= 0) {
                s.elemDmgPlain = dealt;
                s.lastMetricA = dealt;
                s.lastMetricB = s.elemDmgCounter;
                s.lastMetricC = s.elemDmgSuppressed;
                advanceStep(player, s);
            } else if (s.stepIndex == 1 && waterLvl > 0 && !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
                s.elemDmgCounter = dealt;
                s.lastMetricA = s.elemDmgPlain;
                s.lastMetricB = dealt;
                s.lastMetricC = s.elemDmgSuppressed;
                target.addEffect(new MobEffectInstance(ModEffects.SUPPRESS_WATER, 20 * 300, 1, false, true, true));
                advanceStep(player, s);
            } else if (s.stepIndex == 2) {
                s.elemDmgSuppressed = dealt;
                s.lastMetricA = s.elemDmgPlain;
                s.lastMetricB = s.elemDmgCounter;
                s.lastMetricC = dealt;
                advanceStep(player, s);
            }
        } else if (s.module == TrainingModule.BARRAGE_STAMINA) {
            if (s.stepIndex == 0) {
                if (ParagliderStamina.available()) {
                    double max = ParagliderStamina.max(player);
                    if (Double.isFinite(max) && max > 0.0) {
                        ParagliderStamina.consume(player, max * 0.92);
                    }
                }
                advanceStep(player, s);
            } else if (s.stepIndex == 1 && now - s.stepEnteredTick >= 15L) {
                if (ParagliderStamina.available()) {
                    double max = ParagliderStamina.max(player);
                    if (Double.isFinite(max) && max > 0.0) {
                        ParagliderStamina.restore(player, max, 0.0);
                    }
                }
                advanceStep(player, s);
            }
        } else if (s.module == TrainingModule.LOADOUT_ALBUM && s.stepIndex == 1) {
            advanceStep(player, s);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!TrainingDimension.in(player.level()) || !(player.level() instanceof ServerLevel sl)) continue;

            double cx = TrainingDimension.laneCenterX(player.getUUID());
            if (player.isAlive() && !player.isSpectator()) {
                applySeamlessBounds(player, cx);
            }

            Session s = SESSIONS.get(player.getUUID());
            if (s == null) continue;
            s.tickCounter++;
            LivingEntity dummy = resolveSessionDummy(sl, s);
            if (dummy != null) {
                // 定桩：锁在轨道中心并平滑面向玩家，清除着火与水平漂移
                dummy.setPos(cx, TrainingDimension.FLOOR_Y + 0.1, 0.5);
                var vel = dummy.getDeltaMovement();
                dummy.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
                if (dummy.getRemainingFireTicks() > 0) dummy.setRemainingFireTicks(0);
                double dx = player.getX() - dummy.getX();
                double dz = player.getZ() - dummy.getZ();
                float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
                dummy.setYRot(targetYaw);
                dummy.setYBodyRot(targetYaw);
                dummy.setYHeadRot(targetYaw);
            }

            // 第 1 关第 2 步：切出胶卷相机观察满 1 秒也可推进（避免胶卷未装导致卡关）
            if (s.module == TrainingModule.CAMERA_BASICS && s.stepIndex == 1) {
                ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem());
                if (FILM_CAMERA_ID.equals(heldId)) {
                    s.holdFilmCamTicks++;
                    if (s.holdFilmCamTicks >= 20) {
                        advanceStep(player, s);
                    }
                } else {
                    s.holdFilmCamTicks = 0;
                }
            }

            // 第 2 关：定时开启黄金破绽窗口并同步强度；若已破韧直接推进到补刀
            if (s.module == TrainingModule.TOUGHNESS_GOLD && s.stepIndex == 0 && dummy != null) {
                var td = BossToughnessManager.getInstance().get(dummy);
                if (td != null && td.isBroken()) {
                    advanceStep(player, s);
                } else {
                    s.goldCycleTick++;
                    if (s.goldCycleTick >= 85) {
                        s.goldCycleTick = 0;
                        BossCounterWindowDetector.forceOpenWindow(dummy);
                        dummy.swing(InteractionHand.MAIN_HAND);
                        sl.broadcastEntityEvent(dummy, (byte) 4);
                        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                                SoundSource.PLAYERS, 0.45f, 1.6f);
                    }
                    if (s.tickCounter % 2 == 0) {
                        float wf = BossCounterWindowDetector.getWindowFactor(dummy);
                        syncMetrics(player, s, wf, 0f, 0f);
                    }
                }
            }

            // 第 5 关：90 tick 可读前摇周期（抬手 + 提示音 + 猩红时机条），精准对应 Q 切蓝弹反窗口
            if (s.module == TrainingModule.XUYUSHI_PARRY && s.stepIndex == 1) {
                if (player.distanceToSqr(cx, TrainingDimension.FLOOR_Y, 0.5) < 144.0) {
                    s.parryCycleTick++;
                    if (s.parryCycleTick == 40) {
                        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(),
                                SoundSource.PLAYERS, 0.7f, 1.5f);
                    } else if (s.parryCycleTick == 58) {
                        if (dummy != null) {
                            dummy.swing(InteractionHand.MAIN_HAND);
                            sl.broadcastEntityEvent(dummy, (byte) 4);
                        }
                        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(),
                                SoundSource.PLAYERS, 0.85f, 1.9f);
                        syncMetrics(player, s, (58 - 40) / 30.0f, 1.0f, 0f);
                    } else if (s.parryCycleTick >= 70) {
                        var src = dummy != null ? dummy.damageSources().mobAttack(dummy) : player.damageSources().generic();
                        player.hurt(src, 4.0f);
                        s.parryCycleTick = 0;
                        syncMetrics(player, s, 0f, 0f, 0f);
                    } else if (s.parryCycleTick > 40 && s.tickCounter % 2 == 0) {
                        float prog = (s.parryCycleTick - 40) / 30.0f;
                        float urgent = s.parryCycleTick >= 58 ? 1.0f : 0f;
                        syncMetrics(player, s, prog, urgent, 0f);
                    }
                } else if (s.parryCycleTick != 0) {
                    s.parryCycleTick = 0;
                    syncMetrics(player, s, 0f, 0f, 0f);
                }
            }

            // 第 6 关：同步实时精力比例（供 HUD 显示 <10% 拦截线）
            if (s.module == TrainingModule.BARRAGE_STAMINA && s.tickCounter % 4 == 0) {
                float ratio;
                if (ParagliderStamina.available()) {
                    double r = ParagliderStamina.ratio(player);
                    ratio = Double.isFinite(r) ? (float) r : (s.stepIndex == 1 ? 0.08f : 1.0f);
                } else {
                    ratio = s.stepIndex == 1 ? 0.08f : 1.0f;
                }
                syncMetrics(player, s, ratio, 0f, 0f);
            }

            // 第 7 关第 1 步：打开次元强化/融合界面
            if (s.module == TrainingModule.ELEMENT_FUSION && s.stepIndex == 0
                    && player.containerMenu instanceof ReinforceMenu) {
                advanceStep(player, s);
            }

            // 第 8 关第 1 步：将演练照装入相册或照片栏位并激活套装
            if (s.module == TrainingModule.LOADOUT_ALBUM && s.stepIndex == 0 && s.tickCounter % 10 == 0) {
                var gear = PhotoSetEffects.getGear(player);
                if (!PhotoSetRegistry.getActiveSets(player, gear, 0).isEmpty()) {
                    advanceStep(player, s);
                }
            }

            // 保持玩家满血安全
            if (player.getHealth() < player.getMaxHealth() * 0.4f) {
                player.setHealth(player.getMaxHealth());
            }
        }
    }

    /** 正常贴边由客户端本地移动预测完成。仅对越过容差的异常位置发传送包兜底。 */
    private static void applySeamlessBounds(ServerPlayer player, double cx) {
        Vec3 pos = player.position();
        Vec3 target = TrainingBounds.limit(pos, cx);
        Vec3 velocity = player.getDeltaMovement();
        Vec3 slide = TrainingBounds.slide(target, velocity, cx);
        if (pos.y < TrainingBounds.FLOOR_Y && slide.y < 0.0D) {
            slide = new Vec3(slide.x, 0.0D, slide.z);
        }
        if (slide != velocity) player.setDeltaMovement(slide);

        boolean horizontal = Math.hypot(target.x - pos.x, target.z - pos.z) > 0.04D;
        boolean vertical = Math.abs(target.y - pos.y) > 0.05D;
        if (!horizontal && !vertical) return;

        var flags = EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT);
        if (!vertical) flags.add(RelativeMovement.Y);
        if (!horizontal) {
            flags.add(RelativeMovement.X);
            flags.add(RelativeMovement.Z);
        }
        player.connection.teleport(target.x, target.y, target.z, player.getYRot(), player.getXRot(), flags);
        if (horizontal) player.hurtMarked = true;
    }

    private static LivingEntity resolveSessionDummy(ServerLevel sl, Session s) {
        if (s.dummyId == null) return null;
        Entity e = sl.getEntity(s.dummyId);
        return (e instanceof LivingEntity le && le.isAlive()) ? le : null;
    }

    /** 教学维度内死亡零惩罚：原地满血恢复。 */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && TrainingDimension.in(player.level())) {
            event.setCanceled(true);
            player.setHealth(player.getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (TrainingDimension.in(player.level()) && player.level() instanceof ServerLevel sl) {
                cleanupLaneEntities(sl, player.getUUID());
            }
            cleanupTempItems(player);
            RoninSwordArtsHandler.setTempTrainingGrant(player.getUUID(), false);
            SESSIONS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !TrainingDimension.in(player.level())) {
            cleanupTempItems(player);
        }
    }

    public static void clearAll() {
        SESSIONS.clear();
    }
}
