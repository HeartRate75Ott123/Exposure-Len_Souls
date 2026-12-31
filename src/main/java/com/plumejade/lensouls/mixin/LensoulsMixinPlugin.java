package com.plumejade.lensouls.mixin;

import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * 可选模组 Mixin 守卫：仅当对应第三方模组已加载时应用其兼容 Mixin，避免缺少可选模组时启动失败。
 */
public final class LensoulsMixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("FinalCastleStructureMixin")
                || mixinClassName.endsWith("TFSkyRendererMixin")) {
            return FMLLoader.getLoadingModList().getModFileById("twilightforest") != null;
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
        if (mixinClassName.equals("com.plumejade.lensouls.mixin.client.GameRendererMixin")) {
            scopePaimonMenuBlur(targetClass);
        }
    }

    // 镜魂 GameRendererMixin 优先级 900，此时派蒙 0.0.4 的回调已经合入。
    // 仅限制该回调，不接管原版 processBlurEffect 或其他模组的取消逻辑。
    private static void scopePaimonMenuBlur(ClassNode renderer) {
        String realm = "com.github.wal_bos.wrathofpaimon.paimon.realm";
        for (var method : renderer.methods) {
            if (!method.name.endsWith("wop$disableMenuBlur")
                    || !method.desc.equals("(FLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")
                    || method.visibleAnnotations == null
                    || method.visibleAnnotations.stream().noneMatch(a ->
                        a.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;")
                        && a.values.contains(realm + ".mixin.RealmRenderHookMixin"))) {
                continue;
            }
            // replaceLoading 同时覆盖领域内和进出领域的过场。普通菜单直接退出派蒙回调。
            LabelNode inRealm = new LabelNode();
            InsnList guard = new InsnList();
            guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC,
                    realm.replace('.', '/') + "/client/RealmClient", "replaceLoading", "()Z", false));
            guard.add(new JumpInsnNode(Opcodes.IFNE, inRealm));
            guard.add(new InsnNode(Opcodes.RETURN));
            guard.add(inRealm);
            guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(guard);
            return;
        }
    }
}
