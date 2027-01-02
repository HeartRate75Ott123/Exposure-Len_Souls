package com.plumejade.lensouls.combat.xuyushi;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * 「虚与实」配置界面动态面板着色器 + 「虚与实 / 浪人剑技」3D 挥斩刀光着色器注册器。
 */
public final class XuYuShiShaders {

    public static final ResourceLocation PANEL_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "xuyushi_panel");
    public static final ResourceLocation SLASH_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_slash");
    public static final ResourceLocation RONIN_BAR_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ronin_charge_bar");

    private static ShaderInstance panelShader;
    private static ShaderInstance slashShader;
    private static ShaderInstance roninBarShader;
    private static ShaderInstance flow;
    private static ShaderInstance crest;
    private static ShaderInstance volume;
    private static ShaderInstance sigil;
    private static ShaderInstance edge;
    private static ShaderInstance parryWave;
    private static boolean registered;

    public static ShaderInstance flow() { return flow; }
    public static ShaderInstance crest() { return crest; }
    public static ShaderInstance volume() { return volume; }
    public static ShaderInstance sigil() { return sigil; }
    public static ShaderInstance edge() { return edge; }
    public static ShaderInstance parryWave() { return parryWave; }

    private XuYuShiShaders() {}

    public static ShaderInstance panel() {
        return panelShader;
    }

    public static ShaderInstance slash() {
        return slashShader;
    }

    public static ShaderInstance roninBar() {
        return roninBarShader;
    }

    public static void register(IEventBus modEventBus) {
        if (registered) return;
        registered = true;
        modEventBus.addListener(XuYuShiShaders::onRegisterShaders);
    }

    private static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_flow"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> flow = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_crest"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> crest = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_volume"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), loaded -> volume = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_sigil"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> sigil = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "xuyushi_edge"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> edge = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "xuyushi_parry_wave"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> parryWave = loaded);
        } catch (IOException e) {
            LenSouls.LOGGER.error("[CombatArts] Failed to register combat world shaders", e);
        }
        try {
            ShaderInstance panel = new ShaderInstance(
                    event.getResourceProvider(), PANEL_ID, DefaultVertexFormat.POSITION_TEX);
            event.registerShader(panel, loaded -> {
                panelShader = loaded;
                LenSouls.LOGGER.info("[XuYuShi] 动态面板着色器加载完成：{}", PANEL_ID);
            });
        } catch (IOException e) {
            LenSouls.LOGGER.error("[XuYuShi] 动态面板着色器加载失败：{}", PANEL_ID, e);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[XuYuShi] 注册动态面板着色器异常", t);
        }

        try {
            ShaderInstance slash = new ShaderInstance(
                    event.getResourceProvider(), SLASH_ID, DefaultVertexFormat.POSITION_TEX_COLOR);
            event.registerShader(slash, loaded -> {
                slashShader = loaded;
                LenSouls.LOGGER.info("[CombatArts] 3D 刀光着色器加载完成：{}", SLASH_ID);
            });
        } catch (IOException e) {
            LenSouls.LOGGER.error("[CombatArts] 3D 刀光着色器加载失败：{}", SLASH_ID, e);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[CombatArts] 注册 3D 刀光着色器异常", t);
        }

        try {
            ShaderInstance bar = new ShaderInstance(
                    event.getResourceProvider(), RONIN_BAR_ID, DefaultVertexFormat.POSITION_TEX_COLOR);
            event.registerShader(bar, loaded -> {
                roninBarShader = loaded;
                LenSouls.LOGGER.info("[Ronin] 剑技蓄力条着色器加载完成：{}", RONIN_BAR_ID);
            });
        } catch (IOException e) {
            LenSouls.LOGGER.error("[Ronin] 剑技蓄力条着色器加载失败：{}", RONIN_BAR_ID, e);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Ronin] 注册剑技蓄力条着色器异常", t);
        }
    }
}
