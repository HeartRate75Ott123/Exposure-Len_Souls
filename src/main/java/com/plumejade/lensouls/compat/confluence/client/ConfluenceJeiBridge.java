package com.plumejade.lensouls.compat.confluence.client;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Supplier;

/**
 * 汇流来世 JEI 精简桥接（纯反射、零 JEI/汇流编译期依赖）。
 * 仅保留恶魔祭坛 / 猩红祭坛配方分类，其余 16+ 个废弃汇流工作站分类全部屏蔽。
 */
public final class ConfluenceJeiBridge {

    private static final String ALTAR_CATEGORY = "org.confluence.mod.integration.jei.category.AltarCategory";
    private static final String MOD_RECIPES = "org.confluence.mod.common.init.ModRecipes";
    private static final String FUNCTIONAL_BLOCKS = "org.confluence.mod.common.init.block.FunctionalBlocks";
    private static final String JEI_HELPERS = "mezz.jei.api.helpers.IJeiHelpers";
    private static final String JEI_RECIPE_TYPE = "mezz.jei.api.recipe.RecipeType";
    private static final String JEI_CATEGORY = "mezz.jei.api.recipe.category.IRecipeCategory";
    private static final String JEI_REG_CAT = "mezz.jei.api.registration.IRecipeCategoryRegistration";
    private static final String JEI_REG_REC = "mezz.jei.api.registration.IRecipeRegistration";
    private static final String JEI_REG_CATALYST = "mezz.jei.api.registration.IRecipeCatalystRegistration";

    private ConfluenceJeiBridge() {
    }

    public static void registerOnlyAltarCategory(Object registration) {
        try {
            Class<?> regIf = Class.forName(JEI_REG_CAT);
            Class<?> helpersIf = Class.forName(JEI_HELPERS);
            Class<?> catIf = Class.forName(JEI_CATEGORY);
            Class<?> altarCls = Class.forName(ALTAR_CATEGORY);

            Object helpers = regIf.getMethod("getJeiHelpers").invoke(registration);
            Object altarCategory = altarCls.getConstructor(helpersIf).newInstance(helpers);
            Object arr = Array.newInstance(catIf, 1);
            Array.set(arr, 0, altarCategory);

            regIf.getMethod("addRecipeCategories", arr.getClass()).invoke(registration, arr);
            LenSouls.LOGGER.info("[ConfluenceSlim] JEI 分类精简完成：仅保留 AltarCategory");
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 注册精简 AltarCategory 失败，已安全跳过", t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerOnlyAltarRecipes(Object registration) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) {
                return;
            }
            RecipeManager rm = mc.level.getRecipeManager();

            Class<?> regIf = Class.forName(JEI_REG_REC);
            Class<?> jeiRecipeTypeCls = Class.forName(JEI_RECIPE_TYPE);
            Class<?> altarCls = Class.forName(ALTAR_CATEGORY);
            Class<?> modRecipesCls = Class.forName(MOD_RECIPES);

            Object altarJeiType = altarCls.getField("TYPE").get(null);
            Supplier<?> altarSupplier = (Supplier<?>) modRecipesCls.getField("ALTAR_TYPE").get(null);
            RecipeType mcAltarType = (RecipeType) altarSupplier.get();

            List<?> recipes = rm.getAllRecipesFor(mcAltarType);
            regIf.getMethod("addRecipes", jeiRecipeTypeCls, List.class)
                    .invoke(registration, altarJeiType, recipes);
            LenSouls.LOGGER.info("[ConfluenceSlim] JEI 配方精简完成：AltarCategory 已注册 {} 条", recipes.size());
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 注册精简 AltarCategory 配方失败，已安全跳过", t);
        }
    }

    public static void registerOnlyAltarCatalysts(Object registration) {
        try {
            Class<?> regIf = Class.forName(JEI_REG_CATALYST);
            Class<?> jeiRecipeTypeCls = Class.forName(JEI_RECIPE_TYPE);
            Class<?> altarCls = Class.forName(ALTAR_CATEGORY);
            Class<?> funcBlocksCls = Class.forName(FUNCTIONAL_BLOCKS);

            Object altarJeiType = altarCls.getField("TYPE").get(null);
            Object typeArr = Array.newInstance(jeiRecipeTypeCls, 1);
            Array.set(typeArr, 0, altarJeiType);

            Method addCatalyst = regIf.getMethod("addRecipeCatalyst", ItemLike.class, typeArr.getClass());
            Object demonAltar = funcBlocksCls.getField("DEMON_ALTAR").get(null);
            Object crimsonAltar = funcBlocksCls.getField("CRIMSON_ALTAR").get(null);
            addCatalyst.invoke(registration, resolveItemLike(demonAltar), typeArr);
            addCatalyst.invoke(registration, resolveItemLike(crimsonAltar), typeArr);
            LenSouls.LOGGER.info("[ConfluenceSlim] JEI 催化剂精简完成：仅保留恶魔/猩红祭坛");
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 注册精简祭坛催化剂失败，已安全跳过", t);
        }
    }

    private static ItemLike resolveItemLike(Object obj) {
        if (obj instanceof Supplier<?> supplier) {
            Object val = supplier.get();
            if (val instanceof ItemLike itemLike) {
                return itemLike;
            }
        }
        return (ItemLike) obj;
    }
}
