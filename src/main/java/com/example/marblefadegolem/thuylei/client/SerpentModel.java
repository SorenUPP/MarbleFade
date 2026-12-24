package com.example.marblefadegolem.thuylei.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.example.marblefadegolem.thuylei.entity.ThuyLeiWyrm;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/**
 * The serpent's body: its segments strung along the line it has flown, each turned to follow it, with a ripple running
 * down the body, swimming through the air on slow waves. Drawn at any size, for the great dragon and for those who
 * take its shape. Must match tools/thuylei/make_thuy_lei_wyrm.py.
 */
public class SerpentModel {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
            "textures/entity/thuylei/thuy_lei_wyrm.png");
    private static final int SEGMENTS = 54;
    /** Pixels along the spine from one segment to the next, and from the head to the middle of the first. */
    private static final double STEP = 10.0 / 16.0;
    private static final double NECK = 5.0 / 16.0;
    /** The great dragon's scale, and how far ahead of the middle of its body its head is, in blocks. */
    public static final float SIZE = 2.6F;
    private static final double HEAD = ThuyLeiWyrm.HEAD;
    /** The segments that carry the ribbons, the fore legs and the hind legs. */
    private static final int SHOULDER = 6;
    private static final int FORE = 7;
    private static final int HIND = 17;
    /** How many links the ribbons and the whiskers are cut into: must match the model's tool. */
    private static final int RIBBON_LINKS = 7;
    private static final int WHISKER_LINKS = 6;

    private static SerpentModel shared;

    private final QuadPart head;
    private final QuadPart eyes;
    private final QuadPart jaw;
    private final QuadPart[] segments = new QuadPart[SEGMENTS];
    /** What glows on the head and on each segment, drawn again full bright; null where nothing does. */
    private final QuadPart headGlow;
    private final QuadPart[] segmentGlow = new QuadPart[SEGMENTS];
    /** Each side's two streamers, upper and lower, each a chain of links. */
    private final QuadPart[][] rightRibbon = new QuadPart[2][RIBBON_LINKS];
    private final QuadPart[][] leftRibbon = new QuadPart[2][RIBBON_LINKS];
    private final QuadPart[] rightWhisker = new QuadPart[WHISKER_LINKS];
    private final QuadPart[] leftWhisker = new QuadPart[WHISKER_LINKS];
    private final QuadPart rightArm;
    private final QuadPart leftArm;
    private final QuadPart rightLeg;
    private final QuadPart leftLeg;

    /** For the body being drawn: its scale against the great dragon's, and how it moves just now. */
    private double scale;
    private float heave;
    private float cycle;
    private float grounded;
    private float seated;
    private float ruin;

    private SerpentModel(ResourceManager resources) {
        JsonObject json;
        try (Reader reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                MarbleFadeGolem.MODID, "mesh/thuylei/thuy_lei_wyrm.json"))) {
            json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing Thuy Lei wyrm geometry", e);
        }
        this.head = part(json, "head");
        this.eyes = part(json, "eyes");
        this.jaw = part(json, "jaw");
        this.headGlow = glow(json, "head");
        for (int i = 0; i < SEGMENTS; i++) {
            this.segments[i] = part(json, "seg" + i);
            this.segmentGlow[i] = glow(json, "seg" + i);
        }
        for (int lane = 0; lane < 2; lane++) {
            for (int j = 0; j < RIBBON_LINKS; j++) {
                this.rightRibbon[lane][j] = part(json, "right_ribbon" + lane + "_" + j);
                this.leftRibbon[lane][j] = part(json, "left_ribbon" + lane + "_" + j);
            }
        }
        for (int j = 0; j < WHISKER_LINKS; j++) {
            this.rightWhisker[j] = part(json, "right_whisker" + j);
            this.leftWhisker[j] = part(json, "left_whisker" + j);
        }
        this.rightArm = part(json, "right_arm");
        this.leftArm = part(json, "left_arm");
        this.rightLeg = part(json, "right_leg");
        this.leftLeg = part(json, "left_leg");
    }

    /** Reads the body afresh, as the resources are loaded again. */
    public static SerpentModel load(ResourceManager resources) {
        shared = new SerpentModel(resources);
        return shared;
    }

    public static SerpentModel get() {
        if (shared == null) {
            load(Minecraft.getInstance().getResourceManager());
        }
        return shared;
    }

    private static QuadPart part(JsonObject json, String name) {
        return QuadPart.read(json.getAsJsonObject(name));
    }

    private static QuadPart glow(JsonObject json, String name) {
        return json.has(name + "_glow") ? part(json, name + "_glow") : null;
    }

    /** How far the head is ahead of the middle of a body drawn at the given size, in blocks. */
    public static double head(float size) {
        return HEAD * size / SIZE;
    }

    /** About how long a body drawn at the given size is, in blocks. */
    public static double length(float size) {
        return (NECK + SEGMENTS * STEP) * size;
    }

    /**
     * How bright it glows, from 0 to 1, at a point along its body: a slow pulse with a ripple of light running down
     * from the head, flaring with what it does.
     */
    private static float glowAt(SerpentBody body, float age, float partialTick, float along) {
        float glow = 0.62F + 0.14F * Mth.sin(age * 0.11F) + 0.18F * Mth.sin(age * 0.25F - along * 0.4F);
        glow += (1.0F - glow) * body.glow(partialTick);
        return Mth.clamp(glow, 0.0F, 1.0F);
    }

    private static int glowColour(float glow) {
        int v = (int) (glow * 255.0F);
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    /** Draws the body, the pose stack standing at {@link SerpentBody#origin}. */
    public void render(SerpentBody body, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light) {
        this.render(body, partialTick, poseStack, buffer, light, 0);
    }

    /**
     * Draws the body from the given segment back: from the first, with the head, or from further back, headless, for
     * one who sees out of its eyes and should see only the rest of themselves behind them.
     */
    public void render(SerpentBody body, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light,
                       int first) {
        float age = body.age(partialTick);
        Vec3 origin = body.origin(partialTick);
        float size = body.size();
        this.scale = size / SIZE;
        VertexConsumer solid = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = OverlayTexture.NO_OVERLAY;

        // Its own way of flying, wingless: it swims through the air, slow heavy waves running down the serpent,
        // the front of it heaving with each and its ribbons trailing behind
        float cycle = body.cycle(partialTick);
        float climb = body.climb();
        float glide = body.glide();
        this.grounded = body.grounded();
        this.seated = body.seated();
        this.ruin = body.ruin(partialTick);
        float flare = body.flare();
        float dive = Math.max(body.dive(), this.grounded);
        // Harder waves climbing; all but still, just rippling, gliding or diving
        float reach = (0.62F + 0.3F * climb) * (1.0F - 0.8F * glide) * (1.0F - 0.9F * dive);
        float stroke = Mth.sin(cycle - 0.7F * Mth.sin(cycle));
        float lift = Mth.cos(cycle - 0.7F * Mth.sin(cycle));
        this.heave = stroke * 0.45F * (0.4F + 0.6F * reach / 0.62F) * (1.0F - 0.9F * this.grounded)
                // Sat up, its chest rises and falls as it breathes
                + Mth.sin(age * 0.12F) * 0.15F * this.seated;
        this.cycle = cycle;
        this.wave(age, cycle, stroke, reach);
        this.jaw.xRot = 0.1F + (Mth.sin(age * 0.09F) + 1.0F) * 0.06F + Math.max(0.0F, -stroke) * 0.1F;
        float gape = body.gape(partialTick);
        this.jaw.xRot += (0.8F - this.jaw.xRot) * gape;
        // Legs tucked on the lift, thrown out on the stroke
        float paddle = 0.35F + stroke * 0.3F;
        // Thrown out ahead to meet the ground as it lands, planted under it as it sits
        float brace = Math.max(flare, this.grounded);
        paddle += (0.75F - paddle) * brace;
        this.rightArm.xRot = paddle;
        this.leftArm.xRot = paddle;
        this.rightLeg.xRot = -0.25F - lift * 0.15F;
        this.rightLeg.xRot += (-0.55F - this.rightLeg.xRot) * brace;
        this.leftLeg.xRot = this.rightLeg.xRot;

        if (first <= 0) {
            this.place(body, -HEAD, partialTick, origin, this.head, poseStack);
            this.turnHead(body, age, partialTick, poseStack);
            if (this.shatter(-1, this.head, poseStack)) {
                this.head.render(poseStack, solid, light, overlay, -1);
                this.jaw.render(poseStack, solid, light, overlay, -1);
                chain(this.rightWhisker, poseStack, solid, light, overlay);
                chain(this.leftWhisker, poseStack, solid, light, overlay);
                this.eyes.render(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)),
                        LightTexture.FULL_BRIGHT, overlay, -1);
                if (this.headGlow != null) {
                    this.headGlow.render(poseStack, buffer.getBuffer(RenderType.eyes(TEXTURE)),
                            LightTexture.FULL_BRIGHT, overlay, glowColour(glowAt(body, age, partialTick, 0.0F)));
                }
            }
            poseStack.popPose();
            solid = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        }

        for (int i = Math.max(0, first); i < SEGMENTS; i++) {
            this.place(body, -HEAD + (NECK + i * STEP) * SIZE, partialTick, origin, this.segments[i], poseStack);
            if (!this.shatter(i, this.segments[i], poseStack)) {
                poseStack.popPose();
                continue;
            }
            this.segments[i].render(poseStack, solid, light, overlay, -1);
            if (i == SHOULDER) {
                for (int lane = 0; lane < 2; lane++) {
                    chain(this.rightRibbon[lane], poseStack, solid, light, overlay);
                    chain(this.leftRibbon[lane], poseStack, solid, light, overlay);
                }
            }
            if (i == FORE) {
                this.rightArm.render(poseStack, solid, light, overlay, -1);
                this.leftArm.render(poseStack, solid, light, overlay, -1);
            }
            if (i == HIND) {
                this.rightLeg.render(poseStack, solid, light, overlay, -1);
                this.leftLeg.render(poseStack, solid, light, overlay, -1);
            }
            poseStack.popPose();
        }
        // Then all that glows on the body, in one pass of its own
        VertexConsumer lit = buffer.getBuffer(RenderType.eyes(TEXTURE));
        for (int i = Math.max(0, first); i < SEGMENTS; i++) {
            if (this.segmentGlow[i] == null) {
                continue;
            }
            this.place(body, -HEAD + (NECK + i * STEP) * SIZE, partialTick, origin, this.segments[i], poseStack);
            if (!this.shatter(i, this.segments[i], poseStack)) {
                poseStack.popPose();
                continue;
            }
            this.segmentGlow[i].render(poseStack, lit, LightTexture.FULL_BRIGHT, overlay,
                    glowColour(glowAt(body, age, partialTick, i)));
            poseStack.popPose();
        }
    }

    /**
     * As it dies it bursts apart from the tail up, the head last: a piece that has burst is thrown out and up,
     * tumbling and shrinking away to nothing. Moves the pose for the given segment, or -1 for the head, the way its
     * piece is thrown, or says it is gone and should not be drawn.
     */
    private boolean shatter(int index, QuadPart part, PoseStack poseStack) {
        if (this.ruin < 0.0F) {
            return true;
        }
        float age = this.ruin - ThuyLeiWyrm.burstAt(index);
        if (age < 0.0F) {
            return true;
        }
        if (age >= ThuyLeiWyrm.PIECE) {
            return false;
        }
        // Each piece its own way, the same every frame
        float seed = index * 12.9898F + 4.1F;
        float x = Mth.sin(seed * 1.7F);
        float y = -0.6F - 0.4F * Mth.abs(Mth.sin(seed * 2.3F));
        float z = Mth.sin(seed * 3.1F);
        // Thrown far by the blast
        float fly = age * (0.22F + 0.06F * Mth.abs(Mth.sin(seed)));
        float shrink = 1.0F - (age / ThuyLeiWyrm.PIECE) * (age / ThuyLeiWyrm.PIECE);
        Vector3f pivot = part.pivot;
        poseStack.translate(pivot.x + x * fly, pivot.y + y * fly, pivot.z + z * fly);
        poseStack.mulPose(Axis.of(new Vector3f(x, 0.7F, z).normalize()).rotation(age * 0.22F));
        poseStack.scale(shrink, shrink, shrink);
        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
        return true;
    }

    /**
     * Sets the ribbons and whiskers moving: waves start at the root and roll out to the tip, each link a little
     * behind the one before it, so the turns add up along the chain and the ends whip and curl. They stream harder
     * as it swims hard, and never fall quite still even when it sits.
     */
    private void wave(float age, float cycle, float stroke, float reach) {
        float pull = 0.75F + 0.45F * Mth.clamp(reach / 0.62F, 0.0F, 1.2F) * (1.0F - 0.5F * this.grounded);
        for (int lane = 0; lane < 2; lane++) {
            for (int j = 0; j < RIBBON_LINKS; j++) {
                float grow = (0.45F + 0.55F * j / (RIBBON_LINKS - 1.0F)) * pull;
                // Each streamer a little out of step with the others, so they never move as one
                this.ribbon(this.rightRibbon[lane][j], age, cycle, j * 0.8F + lane * 1.3F, grow, 1.0F);
                this.ribbon(this.leftRibbon[lane][j], age, cycle, j * 0.8F + lane * 1.3F + 2.1F, grow, -1.0F);
            }
            // The roots swing out and lift with the body's stroke, as before
            this.rightRibbon[lane][0].xRot += 0.15F - stroke * 0.12F;
            this.leftRibbon[lane][0].xRot += 0.15F - stroke * 0.12F;
        }
        for (int j = 0; j < WHISKER_LINKS; j++) {
            float lag = j * 0.9F;
            float grow = (0.4F + 0.6F * j / (WHISKER_LINKS - 1.0F)) * pull;
            this.whisker(this.rightWhisker[j], age, stroke, lag, grow, 1.0F);
            this.whisker(this.leftWhisker[j], age, stroke, lag + 1.2F, grow, -1.0F);
        }
    }

    /** One link of a streamer: a slow flutter side to side, a rise and fall with the stroke and a quick shiver. */
    private void ribbon(QuadPart link, float age, float cycle, float lag, float grow, float side) {
        link.yRot = side * (Mth.sin(age * 0.16F - lag) * 0.055F + Mth.sin(age * 0.43F - lag * 1.7F) * 0.018F) * grow;
        link.xRot = (Mth.sin(cycle * 1.5F - lag) * 0.04F + Mth.sin(age * 0.23F - lag * 1.3F) * 0.02F) * grow;
        link.zRot = side * Mth.sin(age * 0.19F - lag) * 0.05F * grow;
    }

    /** One link of a whisker: curling in and out and lifting, a little quicker than the streamers. */
    private void whisker(QuadPart link, float age, float stroke, float lag, float grow, float side) {
        link.yRot = side * (Mth.sin(age * 0.2F - lag) * 0.08F + Mth.sin(age * 0.53F - lag * 1.5F) * 0.025F) * grow;
        link.xRot = (Mth.sin(age * 0.17F - lag + 1.4F) * 0.065F + stroke * 0.03F) * grow;
    }


    /** Draws a chain of links, each carried along by every turn of the links before it. */
    private static void chain(QuadPart[] links, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        poseStack.pushPose();
        for (QuadPart link : links) {
            link.render(poseStack, consumer, light, overlay, -1);
            link.follow(poseStack);
        }
        poseStack.popPose();
    }

    /**
     * The head on its neck: it turns to keep its eyes on what it looks at, sways as it flies, drops its snout on the
     * downstroke and lifts it on the rise, and is thrown back for its roar and its storm.
     */
    private void turnHead(SerpentBody body, float age, float partialTick, PoseStack poseStack) {
        float look = 0.0F;
        float lookUp = 0.0F;
        double k = this.scale;
        Vec3 target = body.lookAt(partialTick);
        Vec3 at = body.along(-HEAD * k, partialTick).add(0.0, this.sitLift(-HEAD) * k, 0.0);
        Vec3 ahead = body.along((-HEAD - 0.5) * k, partialTick).subtract(body.along((-HEAD + 0.5) * k, partialTick));
        if (target != null && ahead.lengthSqr() > 1.0E-9) {
            Vec3 to = target.subtract(at);
            double facing = Math.atan2(ahead.x, ahead.z);
            double wanted = Math.atan2(to.x, to.z);
            look = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(wanted - facing)) * Mth.DEG_TO_RAD, -0.8F, 0.8F);
            double level = Math.atan2(ahead.y, ahead.horizontalDistance());
            lookUp = Mth.clamp((float) (Math.atan2(to.y, to.horizontalDistance()) - level), -0.5F, 0.5F);
            // Only toward what is near enough to matter
            double reach = body.lookReach();
            float near = (float) Mth.clamp(1.0 - (to.length() - reach) / (reach * 2.0), 0.0, 1.0);
            look *= near;
            lookUp *= near;
        }
        float rear = body.rear(partialTick);
        float hold = 1.0F - Mth.clamp(rear / 0.45F, 0.0F, 1.0F);
        float yaw = look * hold + Mth.sin(age * 0.045F) * 0.22F;
        float pitch = lookUp * hold + rear + Mth.sin(this.cycle) * 0.12F + Mth.sin(age * 0.07F + 1.3F) * 0.06F;
        Vector3f pivot = this.head.pivot;
        poseStack.translate(pivot.x, pivot.y, pivot.z);
        // The model is drawn mirrored and upside down, so both turns run the other way round here
        poseStack.mulPose(Axis.YP.rotation(-yaw));
        poseStack.mulPose(Axis.XP.rotation(-pitch));
        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    /**
     * How far a point of the body is lifted as it sits up, in the great dragon's blocks: all of it at the head, none
     * from the middle back.
     */
    private double sitLift(double arc) {
        if (this.seated <= 0.0F) {
            return 0.0;
        }
        double behind = Math.max(0.0, arc + HEAD);
        double rest = Mth.clamp(1.0 - behind / 16.0, 0.0, 1.0);
        return this.seated * ThuyLeiWyrm.SIT_RISE * rest * rest * (3.0 - 2.0 * rest);
    }

    /**
     * Pushes a pose that puts a part's own point of the spine on the line, heading the way the line goes. The arc is
     * in the great dragon's blocks, and all of it is scaled down for a smaller body.
     */
    private void place(SerpentBody body, double arc, float partialTick, Vec3 origin, QuadPart part,
                       PoseStack poseStack) {
        double k = this.scale;
        // Sat up, its chest and head lift off the ground, curving up out of its coils
        Vec3 at = body.along(arc * k, partialTick).add(0.0, this.sitLift(arc) * k, 0.0);
        Vec3 ahead = body.along((arc - 0.5) * k, partialTick).add(0.0, this.sitLift(arc - 0.5) * k, 0.0)
                .subtract(body.along((arc + 0.5) * k, partialTick).add(0.0, this.sitLift(arc + 0.5) * k, 0.0));
        ahead = ahead.lengthSqr() > 1.0E-9 ? ahead.normalize() : body.heading(partialTick);
        // The ripple: nothing at the head, widest toward the tail, all but still when it sits
        double behind = Math.max(0.0, arc + HEAD);
        double wide = 0.75 * Math.min(1.0, behind / 5.0) * (1.0 - 0.85 * this.seated);
        Vec3 side = new Vec3(-ahead.z, 0.0, ahead.x);
        side = side.lengthSqr() > 1.0E-6 ? side.normalize() : new Vec3(1.0, 0.0, 0.0);
        // Waves run down the length of it in time with its swimming, and the front of it rides up on every stroke
        double front = Math.max(0.0, 1.0 - behind / 14.0);
        at = at.add(side.scale(Math.sin(behind * 0.45 - this.cycle * 1.3) * wide * 1.4 * k))
                .add(0.0, (Math.cos(behind * 0.3 - this.cycle * 2.0) * wide * 1.6 * (1.0 - 0.8 * this.grounded)
                        + this.heave * (0.4 + front * 0.9)) * k, 0.0);

        float size = (float) (SIZE * k);
        poseStack.pushPose();
        poseStack.translate(at.x - origin.x, at.y - origin.y, at.z - origin.z);
        poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(-ahead.x, -ahead.z)));
        poseStack.mulPose(Axis.XP.rotation((float) Math.asin(Mth.clamp(ahead.y, -1.0, 1.0))));
        // The exported mesh is mirrored and upside down
        poseStack.scale(-size, -size, size);
        poseStack.translate(-part.pivot.x, -part.pivot.y, -part.pivot.z);
    }
}
