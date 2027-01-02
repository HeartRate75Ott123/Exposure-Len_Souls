package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Camera-relative curved strips. Batch consecutive strips and crystals between blade draws. */
final class CombatFlow {
    static final int THREAD = 0, SILK = 1, EDGE = 2, CRYSTAL = 3;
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
        buffer = null;
    }

    private void begin() {
        if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    void line(Vec3 a, Vec3 b, double width, int rgb, float alpha) {
        Vec3 across = b.subtract(a).cross(eye.subtract(a));
        if (across.lengthSqr() < 1e-8) across = new Vec3(1, 0, 0);
        strip(a, b, Vec3.ZERO, across.normalize().scale(width), THREAD, rgb, alpha, 2);
    }

    void segment(Vec3 a, Vec3 b, double width, float alpha, float phase, int rgb) {
        if (alpha < 0.005f || XuYuShiShaders.flow() == null) return;
        begin();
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
        begin();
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

    /** A twisted ribbon with its width carried by the local radial axis. */
    void helix(Vec3 start, Vec3 end, Vec3 right, Vec3 up, double phase, double turns,
               double radius, double width, int rgb, float alpha, int steps) {
        if (alpha < 0.005f || XuYuShiShaders.flow() == null) return;
        begin();
        float red = (rgb >> 16 & 255) / 255f, green = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        Vec3 origin = start.subtract(eye);
        Vec3 delta = end.subtract(start);
        for (int i = 0; i <= steps; i++) {
            float t = (float)i / steps;
            double angle = phase + turns * Math.PI * 2 * t;
            Vec3 axis = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            double taper = Math.sin(Math.PI * t);
            Vec3 point = origin.add(delta.scale(t)).add(axis.scale(radius * (0.32 + 0.68 * taper)));
            double w = width * (0.05 + 0.95 * taper);
            float u = 2 * SILK + t;
            for (int edge = 0; edge < 2; edge++) {
                if ((edge == 0 && i == 0) || (edge == 1 && i == steps)) continue;
                double size = edge == 0 ? w : -w;
                vertex(point.x,point.y,point.z,axis,size,u,red,green,blue,alpha);
                vertex(point.x,point.y,point.z,axis,-size,u,red,green,blue,alpha);
            }
        }
    }

    /** Four kite faces, each catching a different amount of light as the shard tumbles. */
    void crystal(Vec3 center, Vec3 tip, Vec3 wide, Vec3 deep, int rgb, float alpha) {
        if (alpha < 0.005f || XuYuShiShaders.flow() == null) return;
        begin();
        Vec3 top = center.add(tip), bottom = center.subtract(tip.scale(0.56));
        Vec3 a = center.add(wide), b = center.add(deep);
        Vec3 c = center.subtract(wide), d = center.subtract(deep);
        face(top, a, bottom, b, rgb, alpha);
        face(top, b, bottom, c, rgb, alpha);
        face(top, c, bottom, d, rgb, alpha);
        face(top, d, bottom, a, rgb, alpha);
    }

    private void face(Vec3 top, Vec3 a, Vec3 bottom, Vec3 b, int rgb, float alpha) {
        Vec3 normal = a.subtract(top).cross(b.subtract(top)).normalize();
        float light = (float)Math.abs(normal.dot(eye.subtract(top).normalize()));
        float u = 2 * CRYSTAL + light * 0.98f;
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        facetVertex(top, u, 1, r, g, blue, alpha);
        facetVertex(a, u, 0, r, g, blue, alpha);
        facetVertex(bottom, u, -1, r, g, blue, alpha);
        facetVertex(b, u, 0, r, g, blue, alpha);
    }

    private void facetVertex(Vec3 p, float u, float v, float r, float g, float b, float a) {
        buffer.addVertex(pose, (float)(p.x-eye.x), (float)(p.y-eye.y), (float)(p.z-eye.z))
                .setUv(u,v).setColor(r,g,b,a);
    }

    private void vertex(double x, double y, double z, Vec3 axis, double scale, float u,
                        float red, float green, float blue, float alpha) {
        buffer.addVertex(pose, (float)(x+axis.x*scale), (float)(y+axis.y*scale), (float)(z+axis.z*scale))
                .setUv(u, scale < 0 ? -1 : 1).setColor(red, green, blue, alpha);
    }
}
