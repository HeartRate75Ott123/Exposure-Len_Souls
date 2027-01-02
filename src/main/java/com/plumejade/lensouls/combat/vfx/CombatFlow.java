package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Camera-relative curved strips. All materials share one quad buffer for the entire world pass. */
final class CombatFlow {
    static final int THREAD = 0, SILK = 1, EDGE = 2;
    private static final Vec3 UP = new Vec3(0,1,0);
    private final Vec3 eye;
    private final Matrix4f pose;
    private BufferBuilder buffer;

    CombatFlow(Vec3 eye, Matrix4f pose) {
        this.eye = eye;
        this.pose = pose;
    }

    void finish(float time) {
        if (buffer == null) return;
        var shader = XuYuShiShaders.flow();
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("FlowTime").set(time);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    void line(Vec3 a, Vec3 b, double width, int rgb, float alpha) {
        Vec3 across = b.subtract(a).cross(eye.subtract(a));
        if (across.lengthSqr() < 1e-8) across = new Vec3(1, 0, 0);
        strip(a, b, Vec3.ZERO, across.normalize().scale(width), THREAD, rgb, alpha, 2);
    }

    void segment(Vec3 a, Vec3 b, double width, float alpha, float phase, int rgb) {
        if (alpha < 0.005f || XuYuShiShaders.flow() == null) return;
        if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        float red = ((rgb >> 16) & 255) / 255f;
        float green = ((rgb >> 8) & 255) / 255f;
        float blue = (rgb & 255) / 255f;
        float u = 2.94f-phase*0.86f;
        vertex(a.x-eye.x,a.y-eye.y,a.z-eye.z,UP,-width,u,red,green,blue,alpha);
        vertex(a.x-eye.x,a.y-eye.y,a.z-eye.z,UP,width,u,red,green,blue,alpha);
        vertex(b.x-eye.x,b.y-eye.y,b.z-eye.z,UP,width,u-0.036f,red,green,blue,alpha);
        vertex(b.x-eye.x,b.y-eye.y,b.z-eye.z,UP,-width,u-0.036f,red,green,blue,alpha);
    }

    // bend is the displacement at the midpoint. Explicit ribbon axes keep arcs stable on camera turns.
    void strip(Vec3 a, Vec3 b, Vec3 bend, Vec3 across, int material, int rgb, float alpha, int segments) {
        if (alpha < 0.005f || XuYuShiShaders.flow() == null) return;
        if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        float red = ((rgb >> 16) & 255) / 255f;
        float green = ((rgb >> 8) & 255) / 255f;
        float blue = (rgb & 255) / 255f;
        float opacity = Math.min(alpha, 1f);
        double x0 = a.x-eye.x, y0 = a.y-eye.y, z0 = a.z-eye.z;
        double x = x0, y = y0, z = z0;
        double size = 0.06;
        float u = material * 2;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            float wave = 4*t*(1-t);
            double nx = x0+(b.x-a.x)*t+bend.x*wave;
            double ny = y0+(b.y-a.y)*t+bend.y*wave;
            double nz = z0+(b.z-a.z)*t+bend.z*wave;
            double next = 0.06 + 0.94*Math.sqrt(wave);
            float nu = material*2+t;
            vertex(x,y,z,across,-size,u,red,green,blue,opacity);
            vertex(x,y,z,across,size,u,red,green,blue,opacity);
            vertex(nx,ny,nz,across,next,nu,red,green,blue,opacity);
            vertex(nx,ny,nz,across,-next,nu,red,green,blue,opacity);
            x = nx;
            y = ny;
            z = nz;
            size = next;
            u = nu;
        }
    }

    private void vertex(double x, double y, double z, Vec3 axis, double scale, float u,
                        float red, float green, float blue, float alpha) {
        buffer.addVertex(pose, (float)(x+axis.x*scale), (float)(y+axis.y*scale), (float)(z+axis.z*scale))
                .setUv(u, scale < 0 ? -1 : 1).setColor(red, green, blue, alpha);
    }
}
