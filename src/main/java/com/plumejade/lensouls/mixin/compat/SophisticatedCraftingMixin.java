package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 精妙核心（sophisticatedcore 1.4.80.2194）合成升级容器权限拦截（可选兼容 Mixin）。
 * <p>
 * 同时覆盖精妙背包（sophisticatedbackpacks）与精妙存储（sophisticatedstorage）的合成升级，
 * 仅引用原版与 JDK 类型，无编译期第三方依赖。
 * <p>
 * 配合 {@link SophisticatedCraftingResultSlotMixin} 覆盖：
 * <ul>
 *   <li>{@code lastRecipe} 缓存命中快路径</li>
 *   <li>预览槽与多配方候选列表（{@code matchedCraftingRecipes}/{@code matchedCraftingResults}）</li>
 *   <li>{@code selectCraftingResult} 网络包切换结果</li>
 *   <li>{@code setRecipeUsed} 配方书 / JEI / REI / EMI 配方转移</li>
 *   <li>{@code getSlotStackToTransfer} 与 {@code getRepeatedQuickMoveLimit} Shift 连取与自动补料循环</li>
 * </ul>
 * 已登记在 {@code lensouls.compat.mixins.json} 的 {@code "mixins"} 数组，由 {@code CompatMixinPlugin}
 * 按 {@code sophisticatedcore} 是否存在决定是否加载。
 */
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer", remap = false)
public abstract class SophisticatedCraftingMixin {

    @Shadow
    @Final
    private ResultContainer craftResult;

    @Shadow
    @Final
    private ResultSlot craftingResultSlot;

    @Shadow
    @Nullable
    private RecipeHolder<CraftingRecipe> lastRecipe;

    @Shadow
    private List<RecipeHolder<CraftingRecipe>> matchedCraftingRecipes;

    @Shadow
    @Final
    private List<ItemStack> matchedCraftingResults;

    @Shadow
    private int selectedCraftingResultIndex;

    @Unique
    private static volatile Method lensouls$getPlayerMethod;

    /**
     * 拦截 updateCraftingResult 的 lastRecipe 缓存快路径（字节码 34–85）：
     * 若缓存配方的产物当前被拒绝，则清空 lastRecipe，迫使走完整匹配分支并重新过滤。
     */
    @Inject(method = "updateCraftingResult", at = @At("HEAD"), require = 0)
    private void lensouls$invalidateDisallowedCache(
            Level level,
            Player player,
            CraftingContainer craftMatrix,
            ResultContainer resultContainer,
            ResultSlot resultSlot,
            CallbackInfo ci) {
        if (!HookPermission.enabled() || level.isClientSide || this.lastRecipe == null) return;
        CraftingInput input = craftMatrix.asCraftInput();
        if (input.isEmpty()) return;
        if (this.lastRecipe.value().matches(input, level)) {
            ItemStack preview = this.lastRecipe.value().assemble(input, level.registryAccess());
            if (!preview.isEmpty() && !HookPermission.allows(player, preview)) {
                this.lastRecipe = null;
            }
        }
    }

    /**
     * 在 updateCraftingResult 末尾同步过滤 matchedCraftingRecipes/Results，
     * 并在当前槽位产物被拒时尝试切换至首个合法备选配方或清空结果槽。
     */
    @Inject(method = "updateCraftingResult", at = @At("TAIL"), require = 0)
    private void lensouls$filterMatchedResults(
            Level level,
            Player player,
            CraftingContainer craftMatrix,
            ResultContainer resultContainer,
            ResultSlot resultSlot,
            CallbackInfo ci) {
        if (!HookPermission.enabled() || level.isClientSide) return;

        int pairCount = Math.min(this.matchedCraftingRecipes.size(), this.matchedCraftingResults.size());
        if (pairCount > 0) {
            List<RecipeHolder<CraftingRecipe>> allowedRecipes = new ArrayList<>(pairCount);
            List<ItemStack> allowedResults = new ArrayList<>(pairCount);
            for (int i = 0; i < pairCount; i++) {
                ItemStack candidate = this.matchedCraftingResults.get(i);
                if (candidate.isEmpty() || HookPermission.allows(player, candidate)) {
                    allowedRecipes.add(this.matchedCraftingRecipes.get(i));
                    allowedResults.add(candidate);
                }
            }
            if (allowedRecipes.size() != this.matchedCraftingRecipes.size()
                    || allowedResults.size() != this.matchedCraftingResults.size()) {
                this.matchedCraftingRecipes = allowedRecipes;
                this.matchedCraftingResults.clear();
                this.matchedCraftingResults.addAll(allowedResults);
            }
        }

        ItemStack current = this.craftingResultSlot.getItem();
        if (!current.isEmpty() && !HookPermission.allows(player, current)) {
            if (!this.matchedCraftingRecipes.isEmpty() && player instanceof ServerPlayer sp) {
                RecipeHolder<CraftingRecipe> fallback = this.matchedCraftingRecipes.get(0);
                if (this.craftResult.setRecipeUsed(level, sp, fallback)) {
                    this.lastRecipe = fallback;
                    this.selectedCraftingResultIndex = 0;
                    this.craftingResultSlot.set(this.matchedCraftingResults.get(0).copy());
                    return;
                }
            }
            lensouls$clearResultSlot();
        } else if (this.lastRecipe != null) {
            int synced = this.matchedCraftingRecipes.indexOf(this.lastRecipe);
            this.selectedCraftingResultIndex = Math.max(0, synced);
        }
    }

    /** 拦截客户端 selectResult 网络包触发的结果切换。 */
    @Inject(method = "selectCraftingResult", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardSelectResult(int index, CallbackInfo ci) {
        if (!HookPermission.enabled()) return;
        Player player = lensouls$getPlayer();
        if (player == null || player.level().isClientSide) return;
        if (index < 0 || index >= this.matchedCraftingResults.size()) return;
        ItemStack target = this.matchedCraftingResults.get(index);
        if (!target.isEmpty() && !HookPermission.allows(player, target)) {
            lensouls$clearResultSlot();
            ci.cancel();
        }
    }

    /** 拦截 JEI/REI/EMI 服务端配方转移直接写入 lastRecipe 的路径。 */
    @Inject(method = "setRecipeUsed", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardSetRecipeUsed(ResourceLocation recipeId, CallbackInfo ci) {
        if (!HookPermission.enabled() || recipeId == null) return;
        Player player = lensouls$getPlayer();
        if (player == null || player.level().isClientSide) return;
        Optional<RecipeHolder<?>> holderOpt = player.level().getRecipeManager().byKey(recipeId);
        if (holderOpt.isPresent() && holderOpt.get().value() instanceof CraftingRecipe craftingRecipe) {
            ItemStack result = craftingRecipe.getResultItem(player.level().registryAccess());
            if (!result.isEmpty() && !HookPermission.allows(player, result)) {
                ci.cancel();
            }
        }
    }

    /** 拦截 Shift-click 取件前调用的 getSlotStackToTransfer（避免触发 onCraftedBy 与物品移入）。 */
    @Inject(method = "getSlotStackToTransfer", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardQuickTransfer(Slot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (!HookPermission.enabled() || slot != this.craftingResultSlot) return;
        Player player = lensouls$getPlayer();
        if (player == null || player.level().isClientSide) return;
        ItemStack current = slot.getItem();
        if (!current.isEmpty() && !HookPermission.allows(player, current)) {
            lensouls$clearResultSlot();
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    /** 拦截 StorageContainerMenuBase.doClick 的重复 Shift 取件与自动补料循环。 */
    @Inject(method = "getRepeatedQuickMoveLimit", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardRepeatedQuickMove(Slot slot, ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (!HookPermission.enabled() || slot != this.craftingResultSlot) return;
        Player player = lensouls$getPlayer();
        if (player == null || player.level().isClientSide) return;
        if (!stack.isEmpty() && !HookPermission.allows(player, stack)) {
            cir.setReturnValue(0);
        }
    }

    @Unique
    private void lensouls$clearResultSlot() {
        this.lastRecipe = null;
        this.selectedCraftingResultIndex = 0;
        this.craftResult.setRecipeUsed(null);
        this.craftingResultSlot.set(ItemStack.EMPTY);
    }

    @Unique
    @Nullable
    private Player lensouls$getPlayer() {
        try {
            Method method = lensouls$getPlayerMethod;
            if (method == null) {
                method = this.getClass().getMethod("getPlayer");
                lensouls$getPlayerMethod = method;
            }
            Object value = method.invoke(this);
            return value instanceof Player p ? p : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
