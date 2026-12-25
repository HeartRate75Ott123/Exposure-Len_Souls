package com.plumejade.lensouls.wenjing.mirage.client;

import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.wenjing.client.renderer.WenJingEmissiveLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingAfterimageManager;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.mirage.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static java.lang.Math.*;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageClient.*;

/**
 * Renders WenJing's Hall NPC & Cutscene actor with 100% Blockbench animation fidelity:
 * - Zero crude procedural bone overrides during INTRO (all motion driven by real Blockbench animations!).
 * - Real dynamic world facing (`actorYaw(time)`) so gun barrel, book, grapple & strikes align dead-on.
 * - Real-time world locator capture (`loc_gun_muzzle`, `loc_book_center`, `loc_thruster_L/R`, `loc_grapple_hand`)
 *   synced directly into `WenJingWorldVfx.updateEntityLocators(...)` for pixel-accurate muzzle tracers & shell casings.
 */
final class MirageGuideRenderer extends GeoEntityRenderer<MirageGuide> {
    private static final String[] TRACKED_LOCATORS = {
            "backpack", "loc_gun_muzzle", "loc_book_center", "loc_thruster_L", "loc_thruster_R", "loc_grapple_hand"
    };
    private static final Set<String> TRACKED_SET = Set.of(TRACKED_LOCATORS);

    private final List<Float> capturedQuadFloats = new ArrayList<>();
    private final Map<String, Vec3> frameWorldLocators = new HashMap<>(8);
    private boolean capturingAfterimage;
    private boolean collectingLocators;
    private boolean inReRenderPass;
    private Vec3 captureOrigin = Vec3.ZERO;
    private double lastDashGhostTime = -10.0;
    private Vec3 lastDashGhostPos = null;
    private int pendingGhostLife = 10;

    static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(GUIDE.get(), MirageGuideRenderer::new);
    }

    MirageGuideRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 0;
        addRenderLayer(new GuideGlow(this));
    }

    @Override
    public boolean shouldRender(MirageGuide e, Frustum f, double cx, double cy, double cz) {
        return shootingScene(e) || super.shouldRender(e, f, cx, cy, cz);
    }

    private static boolean shootingScene(MirageGuide e) {
        return stage() == INTRO && state != null && state.actor() == e.getId();
    }

    @Override
    public RenderType getRenderType(MirageGuide e, ResourceLocation tex, MultiBufferSource source, float partial) {
        return RenderType.entityTranslucent(tex);
    }

    @Override
    public Color getRenderColor(MirageGuide e, float partial, int light) {
        return Color.ofRGBA(1f, 1f, 1f, guideOpacity());
    }

    private static float guideOpacity() {
        if (stage() == FOLD && mc().player != null) {
            return (float) smooth(202.0, 226.0, mc().player.getZ());
        }
        return stage() == HALL ? (float) smooth(0, 0.85, MirageArt.guideTime()) : 1f;
    }

    private static final class GuideGlow extends GeoRenderLayer<MirageGuide> {
        GuideGlow(MirageGuideRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MirageGuide guide, BakedGeoModel model, RenderType type,
                           MultiBufferSource source, VertexConsumer buffer, float partial, int light, int overlay) {
            float pulse = WenJingEmissiveLayer.breathingAlpha(guide.tickCount + partial, false, 0F);
            int alpha = WenJingEmissiveLayer.alphaByte(pulse * guideOpacity());
            if (alpha == 0) return;
            RenderType glow = RenderType.entityTranslucentEmissive(WenJingEmissiveLayer.EMISSIVE_TEX);
            getRenderer().reRender(model, pose, source, guide, glow, source.getBuffer(glow), partial,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, (alpha << 24) | 0xFFFFFF);
        }
    }

    @Override
    public void render(MirageGuide e, float yaw, float partial, PoseStack pose, MultiBufferSource source, int light) {
        if (state == null || state.actor() != e.getId() || stage() > INTRO || IrisCompat.isRenderingShadowPass()) return;
        pose.pushPose();
        float svBody = e.yBodyRot, svBodyO = e.yBodyRotO;
        float svRot = e.getYRot(), svRotO = e.yRotO;
        float svHead = e.yHeadRot, svHeadO = e.yHeadRotO;
        boolean film = shootingScene(e);
        try {
            Vec3 entityPos = e.getPosition(partial);
            Vec3 actorPos = entityPos;
            if (film) {
                actorPos = MirageCamera.actor(time);
                Vec3 delta = actorPos.subtract(entityPos);
                pose.translate(delta.x, delta.y, delta.z);

                // Dynamic facing straight toward target!
                float aYaw = MirageCamera.actorYaw(time);
                e.yBodyRot = e.yBodyRotO = aYaw;
                e.setYRot(aYaw); e.yRotO = aYaw;
                e.yHeadRot = e.yHeadRotO = aYaw;
                yaw = aYaw;

                frameWorldLocators.clear();
                collectingLocators = true;
                for (String name : TRACKED_LOCATORS) {
                    getGeoModel().getBone(name).ifPresent(b -> b.setTrackingMatrices(true));
                }

                // Bake genuine WenJingAfterimageManager Fresnel ghosts with BOTH time + spatial distance gating (crisp & airy, zero blurry overlap!):
                boolean inPursuit = (time >= 1.44 && time <= 2.04);
                boolean inCqcDash = (time >= 4.20 && time <= 4.38)
                        || (time >= 5.12 && time <= 5.30)
                        || (time >= 7.50 && time <= 7.66);
                boolean inVault = (time >= 18.96 && time <= 19.56);
                boolean inWarp = false;
                for (double wt : MirageCamera.WARPS) {
                    if (time >= wt - 0.03 && time <= wt + 0.02) { inWarp = true; break; }
                }
                boolean inGhost = inPursuit || inCqcDash || inVault || inWarp;
                double ghostStep = inPursuit ? 0.085 : (inCqcDash ? 0.105 : (inVault ? 0.115 : 0.25));
                double minDist   = inPursuit ? 2.40  : (inCqcDash ? 0.45  : (inVault ? 1.40  : 1.20));
                int ghostLife    = inCqcDash ? 10 : 13;
                if (!inGhost) {
                    if (time < 0.4) { lastDashGhostTime = -10.0; lastDashGhostPos = null; }
                } else if (time - lastDashGhostTime >= ghostStep
                        && (lastDashGhostPos == null || lastDashGhostPos.distanceToSqr(actorPos) >= minDist * minDist)) {
                    lastDashGhostTime = time;
                    lastDashGhostPos = actorPos;
                    pendingGhostLife = ghostLife;
                    capturingAfterimage = true;
                    captureOrigin = actorPos;
                    capturedQuadFloats.clear();
                }
            }

            super.render(e, yaw, partial, pose, source, light);

            if (capturingAfterimage) {
                capturingAfterimage = false;
                int quadCount = capturedQuadFloats.size() / WenJingAfterimageManager.STRIDE;
                if (quadCount > 0) {
                    float[] arr = new float[capturedQuadFloats.size()];
                    for (int i = 0; i < arr.length; i++) arr[i] = capturedQuadFloats.get(i);
                    WenJingAfterimageManager.submitBakedSnapshot(arr, quadCount, 0x38EEFF, pendingGhostLife, 1.42F);
                }
                capturedQuadFloats.clear();
            }

            if (film) {
                double rad = toRadians(MirageCamera.actorYaw(time));
                Vec3 fwd = new Vec3(-sin(rad), 0, cos(rad));
                Vec3 rgt = new Vec3(-cos(rad), 0, -sin(rad));

                // Precise geometric anchors rotated by live actorYaw (fallback whenever GeckoLib matrix is uninitialized or clipped)
                Vec3 fbPack = actorPos.add(fwd.scale(-0.24)).add(0, 1.24, 0);
                Vec3 fbThL  = actorPos.add(fwd.scale(-0.34)).add(rgt.scale(-0.23)).add(0, 0.94, 0);
                Vec3 fbThR  = actorPos.add(fwd.scale(-0.34)).add(rgt.scale( 0.23)).add(0, 0.94, 0);
                Vec3 fbGun  = actorPos.add(fwd.scale( 0.92)).add(rgt.scale( 0.34)).add(0, 1.44, 0);
                Vec3 fbBook = actorPos.add(fwd.scale( 0.65)).add(rgt.scale(-0.32)).add(0, 1.38, 0);
                Vec3 fbGrap = actorPos.add(fwd.scale( 0.78)).add(rgt.scale(-0.34)).add(0, 1.36, 0);

                MirageArt.backpackPos = sanityAnchor(actorPos, "backpack", fbPack, 1.8);
                MirageArt.thrusterL   = sanityAnchor(actorPos, "loc_thruster_L", fbThL, 1.8);
                MirageArt.thrusterR   = sanityAnchor(actorPos, "loc_thruster_R", fbThR, 1.8);
                MirageArt.muzzle      = sanityAnchor(actorPos, "loc_gun_muzzle", fbGun, 2.2);
                MirageArt.book        = sanityAnchor(actorPos, "loc_book_center", fbBook, 2.4);
                MirageArt.grappleHand = sanityAnchor(actorPos, "loc_grapple_hand", fbGrap, 2.2);

                Map<String, Vec3> locOffsets = new HashMap<>(8);
                locOffsets.put("loc_gun_muzzle", MirageArt.muzzle.subtract(entityPos));
                locOffsets.put("loc_book_center", MirageArt.book.subtract(entityPos));
                locOffsets.put("loc_thruster_L", MirageArt.thrusterL.subtract(entityPos));
                locOffsets.put("loc_thruster_R", MirageArt.thrusterR.subtract(entityPos));
                locOffsets.put("loc_grapple_hand", MirageArt.grappleHand.subtract(entityPos));
                WenJingWorldVfx.updateEntityLocators(e.getId(), locOffsets);
            }
        } finally {
            if (film) {
                e.yBodyRot = svBody; e.yBodyRotO = svBodyO;
                e.setYRot(svRot); e.yRotO = svRotO;
                e.yHeadRot = svHead; e.yHeadRotO = svHeadO;
            }
            pose.popPose();
            capturingAfterimage = false;
            collectingLocators = false;
        }
    }

    /** Uses exact GeckoLib getLocalPosition ONLY if sane (< maxDist from actorPos); never allows double-pivot drift! */
    private Vec3 sanityAnchor(Vec3 actorPos, String name, Vec3 fallback, double maxDist) {
        Vec3 world = frameWorldLocators.get(name);
        if (world != null && world.distanceToSqr(actorPos.add(0, 1.2, 0)) <= maxDist * maxDist) {
            return world;
        }
        return fallback;
    }

    @Override
    public void renderRecursively(PoseStack pose, MirageGuide animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                                  float partialTick, int packedLight, int packedOverlay, int colour) {
        boolean prevReRender = inReRenderPass;
        inReRenderPass = isReRender;
        try {
            super.renderRecursively(pose, animatable, bone, renderType, bufferSource, buffer, isReRender,
                    partialTick, packedLight, packedOverlay, colour);
        } finally {
            inReRenderPass = prevReRender;
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack pose, GeoBone bone, VertexConsumer buffer, int light, int overlay, int color) {
        super.renderCubesOfBone(pose, bone, buffer, light, overlay, color);
        String bName = bone.getName();
        if (!inReRenderPass && collectingLocators && !bone.isHidden() && TRACKED_SET.contains(bName)) {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Matrix4f worldMat = new Matrix4f().translate((float) cam.x, (float) cam.y, (float) cam.z).mul(pose.last().pose());
            Vector3f wp = worldMat.transformPosition(new Vector3f(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F));
            if (Float.isFinite(wp.x) && Float.isFinite(wp.y) && Float.isFinite(wp.z)) {
                frameWorldLocators.put(bName, new Vec3(wp.x, wp.y, wp.z));
            }
        }
        if (inReRenderPass || !capturingAfterimage || bone.isHidden() || bone.getCubes().isEmpty()) return;
        Matrix4f poseMat = pose.last().pose();
        Vector3f scaleCheck = poseMat.getScale(new Vector3f());
        if (Math.abs(scaleCheck.x) < 0.05F || Math.abs(scaleCheck.y) < 0.05F) return;
        if ("holo_console".equals(bName)) return;

        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f worldMat = new Matrix4f().translate((float) cam.x, (float) cam.y, (float) cam.z).mul(poseMat);
        boolean coreOnly = "Head".equals(bName) || "Body".equals(bName)
                || "Right Arm".equals(bName) || "Left Arm".equals(bName)
                || "Right Leg".equals(bName) || "Left Leg".equals(bName);
        var cubes = bone.getCubes();
        int limit = coreOnly ? Math.min(1, cubes.size()) : cubes.size();
        for (int cIdx = 0; cIdx < limit; cIdx++) {
            GeoCube cube = cubes.get(cIdx);
            for (GeoQuad quad : cube.quads()) {
                if (quad == null || quad.vertices().length < 4) continue;
                var vs = quad.vertices();
                WenJingAfterimageManager.appendQuad(capturedQuadFloats, worldMat, (float) captureOrigin.y,
                        new Vector3f(vs[0].position()),
                        new Vector3f(vs[1].position()),
                        new Vector3f(vs[2].position()),
                        new Vector3f(vs[3].position()));
            }
        }
    }

    /** Separate baked model so guide's equipment visibility never leaks to the combat WenJingEntity. */
    private static final class Model extends GeoModel<MirageGuide> {
        private static final ResourceLocation GEO = Mirage.id("geo/entity/wen_jing_guide.geo.json");
        private static final ResourceLocation ANIM = Mirage.id("animations/entity/wen_jing.animation.json");
        private static final ResourceLocation TEX = Mirage.id("textures/entity/wen_jing.png");

        @Override public ResourceLocation getModelResource(MirageGuide e) { return GEO; }
        @Override public ResourceLocation getTextureResource(MirageGuide e) { return TEX; }
        @Override public ResourceLocation getAnimationResource(MirageGuide e) { return ANIM; }

        GeoBone bone(String key) { return getAnimationProcessor().getBone(key); }

        void equipment(String key, double u) {
            GeoBone b = bone(key);
            if (b == null) return;
            boolean hide = u < .001;
            b.setHidden(hide);
            b.setChildrenHidden(hide);
            float s = (float) max(.001, u);
            b.setScaleX(s);
            b.setScaleY(s);
            b.setScaleZ(s);
        }

        @Override
        public void setCustomAnimations(MirageGuide e, long id, AnimationState<MirageGuide> animation) {
            super.setCustomAnimations(e, id, animation);
            boolean film = shootingScene(e);
            double t = film ? time : -1;

            // ALWAYS hide P3 six-wing construct in Hall/Intro!
            equipment("construct_root", 0);

            if (!film) {
                equipment("backpack", 0);
                equipment("pistol_r", 0);
                equipment("book_grimoire", 0);
                equipment("grapple_gauntlet", 0);
                GeoBone headBone = bone("Head");
                if (headBone != null) {
                    double glance = stage() == TALK && state != null && state.page() == END_PAGE ? window(age, 0, 2, .64) : 0;
                    double headYaw = Mth.wrapDegrees(e.getYHeadRot() - e.yBodyRot);
                    headBone.setRotY((float) (headBone.getRotY() + toRadians(headYaw) + glance * .32));
                    headBone.setRotX((float) (headBone.getRotX() - .12 * glance));
                }
                return;
            }

            // Equipment reveal windows cleanly synchronized to the 23.85s action choreography:
            // - Backpack entrance is driven 100% by Blockbench `mirage_backpack_equip` (0.48..1.28s)
            // - Pistol draws for Gun Duel (10.65..13.00), stows cleanly during "吾名文镜" + Barrage, returns for Grapple & Combat (18.02+)!
            // - Grimoire glides slowly & majestically into center chest right during "吾名文镜" (13.20..14.35s) -> flows into Barrage!
            // - Grapple gauntlet manifests specifically during Line 8 `grapple_vault` (18.08..20.72s)
            double equip = t < 0.46 ? 0.0 : 1.0;
            double pistol = (t < 13.50) ? window(t, 10.65, 13.38, 0.22) : smooth(17.80, 18.00, t);
            double book = smooth(13.20, 14.35, t);
            double grapple = window(t, 18.08, 20.72, 0.14);

            equipment("backpack", equip);
            equipment("pistol_r", pistol);
            equipment("book_grimoire", book);
            equipment("grapple_gauntlet", grapple);

            // Slow, graceful levitation glide bringing the grimoire from side-low -> dead center during "吾名文镜"!
            if (book > 0.001 && book < 0.999) {
                GeoBone bk = bone("book_grimoire");
                if (bk != null) {
                    double easeOut = 1.0 - Math.pow(1.0 - book, 2.4);
                    bk.setPosX(bk.getPosX() - (float) (4.2 * (1.0 - easeOut)));
                    bk.setPosY(bk.getPosY() - (float) (3.4 * (1.0 - easeOut)));
                    bk.setPosZ(bk.getPosZ() + (float) (2.8 * (1.0 - easeOut)));
                    bk.setRotX(bk.getRotX() - (float) (0.42 * (1.0 - easeOut)));
                    bk.setRotY(bk.getRotY() + (float) (0.55 * (1.0 - easeOut)));
                }
            }
        }
    }
}
