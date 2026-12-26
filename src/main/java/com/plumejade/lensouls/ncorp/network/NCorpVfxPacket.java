package com.plumejade.lensouls.ncorp.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.fx.CameraShake;
import com.plumejade.lensouls.client.fx.Level2StaffFx;
import com.plumejade.lensouls.client.fx.PhotoShotScreenFx;
import com.plumejade.lensouls.client.fx.ScreenFxManager;
import com.plumejade.lensouls.ncorp.client.NCorpAudioChain;
import com.plumejade.lensouls.ncorp.client.fx.LabyrinthGlitchScreenFx;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpAfterimageManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 重制版 N公司2级员工统一视觉/音频同步包（S2C）。
 */
public record NCorpVfxPacket(int kind, double x, double y, double z,
                             double ex, double ey, double ez,
                             float scale, int extraId) implements CustomPacketPayload {

    public static final int KIND_AFTERIMAGE = 1;       // 触发一次红色骨骼残影
    public static final int KIND_SLASH_ARC = 2;        // 公文包金橙挥击弧光 + 火星
    public static final int KIND_VIEWFINDER_3D = 3;    // 3D 悬浮白色取景框 [ ]（定位点 / 震颤引爆）
    public static final int KIND_SHUTTER_CONE = 4;     // 定格拍摄对象白金强光锥
    public static final int KIND_CAMERA_CHAIN = 5;     // 战斗蓄焦 -> 快门释放音效串联
    public static final int KIND_CAMERA_CANCEL = 6;    // 中止蓄焦链路（破刹/打断）
    public static final int KIND_SLIME_TENDRIL = 7;    // 二阶段猩红黏液拉丝（真身 -> 假身）
    public static final int KIND_PLASMA_BURST = 8;     // 假身专属：诡异黏稠血浆粒子爆裂
    public static final int KIND_SWAP_GLITCH = 9;      // 经验错位换位 Glitch 闪烁
    public static final int KIND_PHOTO_SCREEN = 10;    // 被快门正中时的屏幕取景框闪白
    public static final int KIND_SHAKE = 11;           // 镜头微震（scale > 0.5 重震）
    public static final int KIND_TELEPORT_RING = 12;   // 瞬移绯红裂环

    public static final Type<NCorpVfxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ncorp_vfx"));

    public static final StreamCodec<FriendlyByteBuf, NCorpVfxPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public NCorpVfxPacket decode(FriendlyByteBuf b) {
            return new NCorpVfxPacket(
                    b.readVarInt(),
                    b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readInt());
        }

        @Override
        public void encode(FriendlyByteBuf b, NCorpVfxPacket p) {
            b.writeVarInt(p.kind);
            b.writeDouble(p.x).writeDouble(p.y).writeDouble(p.z);
            b.writeDouble(p.ex).writeDouble(p.ey).writeDouble(p.ez);
            b.writeFloat(p.scale).writeInt(p.extraId);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NCorpVfxPacket p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Vec3 a = new Vec3(p.x, p.y, p.z);
            Vec3 b = new Vec3(p.ex, p.ey, p.ez);
            switch (p.kind) {
                case KIND_AFTERIMAGE -> NCorpAfterimageManager.queueCapture(p.extraId, Math.max(0.26F, p.scale));
                case KIND_SLASH_ARC -> Level2StaffFx.slashArc(a, b, p.scale, p.extraId);
                case KIND_VIEWFINDER_3D -> Level2StaffFx.viewfinder3D(a, p.scale, p.extraId != 0);
                case KIND_SHUTTER_CONE -> Level2StaffFx.shutterConeFromEntity(p.extraId, a, b, p.scale);
                case KIND_CAMERA_CHAIN -> {
                    Entity e = mc.level.getEntity(p.extraId);
                    if (e != null) {
                        NCorpAudioChain.playCombatCameraChain(e, p.scale > 0.01F ? p.scale : 1.35F, 1.0F);
                        Level2StaffFx.focusCharge(p.extraId, 1.20F);
                    }
                }
                case KIND_CAMERA_CANCEL -> {
                    NCorpAudioChain.cancelForEntity(p.extraId);
                    Level2StaffFx.cancelFocusCharge(p.extraId);
                }
                case KIND_SLIME_TENDRIL -> Level2StaffFx.slimeTendril(mc.level, a, b, p.scale);
                case KIND_PLASMA_BURST -> Level2StaffFx.plasmaBurst(mc.level, a, p.scale);
                case KIND_SWAP_GLITCH -> {
                    ScreenFxManager.push(new LabyrinthGlitchScreenFx(0.24F, 0.78F));
                    Level2StaffFx.slimeTendril(mc.level, a, b, 1.0F);
                }
                case KIND_PHOTO_SCREEN -> {
                    com.plumejade.lensouls.client.fx.StaffShutter.hit();
                    ScreenFxManager.push(new PhotoShotScreenFx());
                }
                case KIND_SHAKE -> CameraShake.trigger(p.scale > 0.5F);
                case KIND_TELEPORT_RING -> Level2StaffFx.teleportRing(a, p.scale);
                default -> {}
            }
        });
    }
}
