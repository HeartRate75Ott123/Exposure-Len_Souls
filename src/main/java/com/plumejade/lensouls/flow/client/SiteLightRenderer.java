package com.plumejade.lensouls.flow.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.client.fx.FxRenderScope;
import com.plumejade.lensouls.flow.*;
import com.plumejade.lensouls.integration.IrisCompat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import java.io.IOException;

public final class SiteLightRenderer {
    private static final KeyMapping SHADE=new KeyMapping("key.lensouls.shade",GLFW.GLFW_KEY_V,"key.category.lensouls");
    private static ShaderInstance shader;
    private static SideWire.View view;
    private static final long[] captured=new long[3];
    private static final float[] focus=new float[3];
    private static long last;
    private static long clearAfter;
    private SiteLightRenderer() {}

    public static void init(IEventBus bus) {
        bus.addListener(SiteLightRenderer::shaders);
        bus.addListener(SiteLightRenderer::keys);
        NeoForge.EVENT_BUS.register(SiteLightRenderer.class);
        SideWire.receiver=SiteLightRenderer::receive;
    }

    private static void keys(RegisterKeyMappingsEvent e) { e.register(SHADE); }
    private static void shaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),ResourceLocation.parse("lensouls:site_light"),
                    DefaultVertexFormat.POSITION_TEX_COLOR),s->shader=s);
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }

    private static void receive(SideWire.View next) {
        long now=System.nanoTime();
        if (next.site()==null && view!=null && view.mask()==7 && now<clearAfter) return;
        boolean same=view!=null && view.index()==next.index() && view.origin().equals(next.origin());
        for (int i=0;i<3;i++) {
            if (!same) { captured[i]=0; focus[i]=0; }
            else if (((next.mask()&~view.mask())&(1<<i))!=0) {
                captured[i]=now;
                clearAfter=now+650_000_000L;
            }
        }
        view=next;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if (Minecraft.getInstance().level==null) { view=null; return; }
        while (SHADE.consumeClick()) if (Minecraft.getInstance().screen==null)
            PacketDistributor.sendToServer(new SideWire.Toggle());
    }

    @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) view=null;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || shader==null || view==null
                || view.site()==null || IrisCompat.isRenderingShadowPass()) return;
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null) return;
        long now=System.nanoTime();
        if (view.mask()==7 && view.site()!=SideSite.TEMPLE && now>clearAfter) { view=null; return; }
        double elapsed=Math.min(.1,(now-last)*1e-9);
        last=now;
        Vec3 eye=e.getCamera().getPosition();
        Vec3 right=new Vec3(e.getCamera().getLeftVector()).scale(-1);
        Vec3 up=new Vec3(e.getCamera().getUpVector());
        Vec3 look=new Vec3(e.getCamera().getLookVector());
        SideSite site=view.site();
        try (FxRenderScope ignored=new FxRenderScope()) {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(()->shader);
            shader.safeGetUniform("SiteVP").set(new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()));
            shader.safeGetUniform("SiteTime").set((float)((now%1_000_000_000_000L)*1e-9));
            BufferBuilder b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            if (site==SideSite.SHOP && view.shade()==2) {
                panel(b,eye,6.5,1.88,10.75,1.48,1.42,view.opened()?5:4,false);
                panel(b,eye,10.88,2.66,7.5,2.85,2.35,6,true);
            }
            if (site==SideSite.SHELTER) panel(b,eye,6.5,2.85,8.92,3.14,1.65,7,false);
            if (site==SideSite.TEMPLE) {
                if (view.shade()==2) panel(b,eye,7.5,7.05,6.5,1.5,2.1,8,false);
                if (view.mask()==7 || view.shade()==2) panel(b,eye,7.5,5.5,11.42,3,3,view.mask()==7?10:9,false);
            }
            for (int i=0;i<3;i++) {
                Vec3 world=view.point(i),delta=world.subtract(eye);
                double distance=delta.length();
                boolean mirror=site.mirror(i),done=(view.mask()&(1<<i))!=0;
                if (distance>14 || distance<.18 || !SiteInvestigation.visible(mc.player,eye,world)) continue;
                if (!mirror && view.shade()==2 && !done) continue;
                boolean latent=mirror && view.shade()!=2;
                double aim=look.dot(delta.normalize());
                boolean target=aim>=.994521895 && distance<=10 && distance>=.5 && !latent;
                focus[i]+=(float)(((target?1:0)-focus[i])*(1-Math.exp(-elapsed*10)));
                int kind=done?2:latent?3:1;
                int tint=mirror?2:site.ordinal()<3?0:1;
                double size=Math.clamp(distance*.061,.21,.74);
                if (latent) { size*=.64; delta=delta.add(right.scale(.07)); }
                int age=(int)Math.clamp((now-captured[i])/2_200_000L,0,255);
                quad(b,delta.subtract(delta.normalize().scale(.055)),right.scale(size),up.scale(size),
                        kind,tint,(int)(focus[i]*255),age);
            }
            MeshData mesh=b.build();
            if (mesh!=null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void panel(BufferBuilder b,Vec3 eye,double x,double y,double z,double w,double h,int kind,boolean side) {
        Vec3 local=new Vec3(x,y,z),center=view.world(local);
        Vec3 right=view.world(local.add(side?0:w/2,0,side?w/2:0)).subtract(center);
        quad(b,center.subtract(eye),right,new Vec3(0,h/2,0),kind,0,0,0);
    }

    private static void quad(BufferBuilder b,Vec3 center,Vec3 right,Vec3 up,int kind,int tint,int aim,int age) {
        for (int i=0;i<4;i++) {
            int u=i==1 || i==2?1:-1,v=i<2?-1:1;
            Vec3 p=center.add(right.scale(u)).add(up.scale(v));
            b.addVertex((float)p.x,(float)p.y,(float)p.z).setUv(u,v).setColor(kind,tint,aim,age);
        }
    }
}
