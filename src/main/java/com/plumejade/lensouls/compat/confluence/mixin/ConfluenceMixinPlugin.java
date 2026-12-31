package com.plumejade.lensouls.compat.confluence.mixin;

import com.plumejade.lensouls.LenSouls;
import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * 汇流来世（Confluence 1.2.15）可选兼容 Mixin 插件。
 * <ul>
 *   <li>仅当加载列表存在 {@code confluence} 模组时启用本配置内全部 Mixin；缺失时零侵入。</li>
 *   <li>在 {@link #postApply} 阶段以优先级 1500 对汇流已合入原版类的 5 个侵入方法及
 *       {@code GameEventSystem.tick()} 内的 {@code canStart()} 调用做精确字节码手术。</li>
 *   <li>全程无任何 {@code org.confluence.*} 编译期引用。</li>
 * </ul>
 */
public final class ConfluenceMixinPlugin implements IMixinConfigPlugin {

    private static final String MIXIN_MERGED_DESC = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";

    private static final String CONFLUENCE_MINECRAFT_MIXIN = "org.confluence.mod.mixin.client.MinecraftMixin";
    private static final String CONFLUENCE_WORLD_TAB_MIXIN =
            "org.confluence.mod.mixin.client.gui.screens.worldselection.CreateWorldScreenMixin$WorldTabMixin";
    private static final String CONFLUENCE_WORLD_ENTRY_MIXIN =
            "org.confluence.mod.mixin.client.gui.screens.worldselection.WorldSelectionList$WorldListEntryMixin";
    private static final String CONFLUENCE_INVENTORY_MIXIN =
            "org.confluence.mod.mixin.world.entity.player.InventoryMixin";

    private static final String CONFLUENCE_JEI_BRIDGE =
            "com/plumejade/lensouls/compat/confluence/client/ConfluenceJeiBridge";

    private boolean confluencePresent;
    private boolean jeiPresent;
    private boolean tfPresent;

    @Override
    public void onLoad(String mixinPackage) {
        this.confluencePresent = FMLLoader.getLoadingModList().getModFileById("confluence") != null;
        this.jeiPresent = FMLLoader.getLoadingModList().getModFileById("jei") != null;
        this.tfPresent = FMLLoader.getLoadingModList().getModFileById("terra_furniture") != null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!confluencePresent) {
            return false;
        }
        if (mixinClassName.endsWith(".ConfluenceModJeiPluginMixin")) {
            return jeiPresent;
        }
        if (mixinClassName.endsWith(".ConfluenceTFJeiPluginMixin")) {
            return tfPresent && jeiPresent;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!confluencePresent) {
            return;
        }
        if (mixinClassName.endsWith(".ConfluenceMinecraftCleanupMixin")) {
            patchMinecraft(targetClass);
        } else if (mixinClassName.endsWith(".ConfluenceCreateWorldTabCleanupMixin")) {
            patchCreateWorldTab(targetClass);
        } else if (mixinClassName.endsWith(".ConfluenceWorldListEntryCleanupMixin")) {
            patchWorldListEntry(targetClass);
        } else if (mixinClassName.endsWith(".ConfluenceInventoryCleanupMixin")) {
            patchInventory(targetClass);
        } else if (mixinClassName.endsWith(".ConfluenceGameEventMixin")) {
            patchGameEventSystem(targetClass);
        } else if (mixinClassName.endsWith(".ConfluenceModJeiPluginMixin")) {
            patchModJeiPlugin(targetClass);
        }
    }

    private static void patchModJeiPlugin(ClassNode target) {
        int patched = 0;
        for (MethodNode m : target.methods) {
            if (m.name.equals("registerCategories")
                    && m.desc.equals("(Lmezz/jei/api/registration/IRecipeCategoryRegistration;)V")) {
                replaceWithBridgeCall1(m, "registerOnlyAltarCategory");
                patched++;
            } else if (m.name.equals("registerRecipes")
                    && m.desc.equals("(Lmezz/jei/api/registration/IRecipeRegistration;)V")) {
                replaceWithBridgeCall1(m, "registerOnlyAltarRecipes");
                patched++;
            } else if (m.name.equals("registerRecipeCatalysts")
                    && m.desc.equals("(Lmezz/jei/api/registration/IRecipeCatalystRegistration;)V")) {
                replaceWithBridgeCall1(m, "registerOnlyAltarCatalysts");
                patched++;
            } else if (m.name.equals("registerGuiHandlers")
                    && m.desc.equals("(Lmezz/jei/api/registration/IGuiHandlerRegistration;)V")) {
                replaceWithVoidReturn(m);
                patched++;
            } else if (m.name.equals("registerRecipeTransferHandlers")
                    && m.desc.equals("(Lmezz/jei/api/registration/IRecipeTransferRegistration;)V")) {
                replaceWithVoidReturn(m);
                patched++;
            }
        }
        logPatchResult("ModJeiPlugin", "methods_patched=" + patched + "/5", patched == 5);
    }

    private static void replaceWithBridgeCall1(MethodNode method, String bridgeMethodName) {
        if (method.tryCatchBlocks != null) {
            method.tryCatchBlocks.clear();
        }
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        InsnList insns = new InsnList();
        insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
        insns.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                CONFLUENCE_JEI_BRIDGE,
                bridgeMethodName,
                "(Ljava/lang/Object;)V",
                false));
        insns.add(new InsnNode(Opcodes.RETURN));
        method.instructions = insns;
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private static void patchMinecraft(ClassNode target) {
        int titlePatched = 0;
        int soulPatched = 0;
        for (MethodNode m : target.methods) {
            if (isMergedFrom(m, CONFLUENCE_MINECRAFT_MIXIN, "customTitle")
                    && m.desc.endsWith("Ljava/lang/StringBuilder;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)Ljava/lang/String;")) {
                replaceWithWrapPassthrough(m, 1, "java/lang/String");
                titlePatched++;
            } else if (isMergedFrom(m, CONFLUENCE_MINECRAFT_MIXIN, "confluence$useQuickSoulArtifact")
                    && m.desc.endsWith(")V")) {
                replaceWithVoidReturn(m);
                soulPatched++;
            }
        }
        logPatchResult("Minecraft", "customTitle=" + titlePatched + ", useQuickSoulArtifact=" + soulPatched,
                titlePatched > 0 && soulPatched > 0);
    }

    private static void patchCreateWorldTab(ClassNode target) {
        int patched = 0;
        for (MethodNode m : target.methods) {
            if (isMergedFrom(m, CONFLUENCE_WORLD_TAB_MIXIN, "setSeedEditorWidthAndAddButton")
                    && m.desc.contains("Lnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/layouts/LayoutElement;Lnet/minecraft/network/chat/Component;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;")
                    && m.desc.endsWith(")Lnet/minecraft/client/gui/layouts/Layout;")) {
                replaceWithWrapPassthrough(m, 3, "net/minecraft/client/gui/layouts/Layout");
                patched++;
            }
        }
        logPatchResult("CreateWorldScreen$WorldTab", "setSeedEditorWidthAndAddButton=" + patched, patched > 0);
    }

    private static void patchWorldListEntry(ClassNode target) {
        int loadPatched = 0;
        int renderPatched = 0;
        for (MethodNode m : target.methods) {
            if (isMergedFrom(m, CONFLUENCE_WORLD_ENTRY_MIXIN, "loadSecretFlag") && m.desc.endsWith(")V")) {
                replaceWithVoidReturn(m);
                loadPatched++;
            } else if (isMergedFrom(m, CONFLUENCE_WORLD_ENTRY_MIXIN, "renderSecretFlagIcon") && m.desc.endsWith(")V")) {
                replaceWithVoidReturn(m);
                renderPatched++;
            }
        }
        logPatchResult("WorldSelectionList$WorldListEntry",
                "loadSecretFlag=" + loadPatched + ", renderSecretFlagIcon=" + renderPatched,
                loadPatched > 0 && renderPatched > 0);
    }

    private static void patchInventory(ClassNode target) {
        int patched = 0;
        for (MethodNode m : target.methods) {
            if (isMergedFrom(m, CONFLUENCE_INVENTORY_MIXIN, "add2Extra") && m.desc.endsWith(")V")) {
                replaceWithVoidReturn(m);
                patched++;
            }
        }
        logPatchResult("Inventory", "add2Extra=" + patched, patched > 0);
    }

    private static void patchGameEventSystem(ClassNode target) {
        int replaced = 0;
        for (MethodNode m : target.methods) {
            if (!m.name.equals("tick") || !m.desc.equals("()V")) {
                continue;
            }
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode minsn
                        && minsn.getOpcode() == Opcodes.INVOKEINTERFACE
                        && minsn.owner.equals("org/confluence/mod/common/gameevent/GameEvent")
                        && minsn.name.equals("canStart")
                        && minsn.desc.equals("()Z")) {
                    MethodInsnNode hook = new MethodInsnNode(
                            Opcodes.INVOKESTATIC,
                            "com/plumejade/lensouls/compat/confluence/ConfluenceReflectionBridge",
                            "allowGameEventStart",
                            "(Ljava/lang/Object;)Z",
                            false);
                    m.instructions.set(insn, hook);
                    insn = hook;
                    replaced++;
                }
            }
        }
        logPatchResult("GameEventSystem", "canStart_redirected=" + replaced, replaced > 0);
    }

    private static boolean isMergedFrom(MethodNode method, String expectedMixinClass, String methodSuffix) {
        if (!method.name.endsWith(methodSuffix) || method.visibleAnnotations == null) {
            return false;
        }
        for (AnnotationNode ann : method.visibleAnnotations) {
            if (!MIXIN_MERGED_DESC.equals(ann.desc) || ann.values == null) {
                continue;
            }
            for (int i = 0; i + 1 < ann.values.size(); i += 2) {
                if ("mixin".equals(ann.values.get(i)) && expectedMixinClass.equals(ann.values.get(i + 1))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void replaceWithVoidReturn(MethodNode method) {
        if (method.tryCatchBlocks != null) {
            method.tryCatchBlocks.clear();
        }
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        InsnList insns = new InsnList();
        insns.add(new InsnNode(Opcodes.RETURN));
        method.instructions = insns;
    }

    /**
     * 将 MixinExtras {@code @WrapOperation} 合并后的目标方法直接短路为 {@code return (Cast) original.call(args[0..argCount-1]);}。
     * 假设 {@code Operation} 参数位于 {@code args[argCount]}。
     */
    private static void replaceWithWrapPassthrough(MethodNode method, int argCount, String returnInternalName) {
        if (method.tryCatchBlocks != null) {
            method.tryCatchBlocks.clear();
        }
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
        Type[] args = Type.getArgumentTypes(method.desc);
        int opSlot = isStatic ? 0 : 1;
        int[] argSlots = new int[argCount];
        for (int i = 0; i < argCount; i++) {
            argSlots[i] = opSlot;
            opSlot += args[i].getSize();
        }

        InsnList insns = new InsnList();
        insns.add(new VarInsnNode(Opcodes.ALOAD, opSlot));
        insns.add(pushInt(argCount));
        insns.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        for (int i = 0; i < argCount; i++) {
            insns.add(new InsnNode(Opcodes.DUP));
            insns.add(pushInt(i));
            insns.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), argSlots[i]));
            insns.add(new InsnNode(Opcodes.AASTORE));
        }
        insns.add(new MethodInsnNode(
                Opcodes.INVOKEINTERFACE,
                "com/llamalad7/mixinextras/injector/wrapoperation/Operation",
                "call",
                "([Ljava/lang/Object;)Ljava/lang/Object;",
                true));
        insns.add(new TypeInsnNode(Opcodes.CHECKCAST, returnInternalName));
        insns.add(new InsnNode(Opcodes.ARETURN));
        method.instructions = insns;
        method.maxStack = Math.max(method.maxStack, 6);
    }

    private static AbstractInsnNode pushInt(int value) {
        return switch (value) {
            case 0 -> new InsnNode(Opcodes.ICONST_0);
            case 1 -> new InsnNode(Opcodes.ICONST_1);
            case 2 -> new InsnNode(Opcodes.ICONST_2);
            case 3 -> new InsnNode(Opcodes.ICONST_3);
            case 4 -> new InsnNode(Opcodes.ICONST_4);
            case 5 -> new InsnNode(Opcodes.ICONST_5);
            default -> new IntInsnNode(Opcodes.BIPUSH, value);
        };
    }

    private static void logPatchResult(String targetName, String detail, boolean ok) {
        if (ok) {
            LenSouls.LOGGER.info("[ConfluenceSlim] postApply {} 完成: {}", targetName, detail);
        } else {
            LenSouls.LOGGER.warn("[ConfluenceSlim] postApply {} 未全部命中 ({})，请核对汇流版本兼容性", targetName, detail);
        }
    }
}
