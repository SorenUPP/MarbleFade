package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.skills.ability.Abilities;
import com.example.marblefadegolem.skills.ability.Techniques;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The finer show of the sword abilities, on every client: afterimages left behind the caster when they move fast; the
 * cuts of Sword Arts glowing on the foes they struck till the blade is sheathed, flaring then; the ground cracked where
 * a blow struck it, the cracks glowing hot and fading; and lumps of it thrown up, tumbling and falling back.
 */
public final class SwordEffects {
    /** How many afterimages trail a fast moving caster, and how far they must have moved to leave one. */
    private static final int GHOSTS = 4;
    private static final double GHOST_GAP = 0.45;
    /** How long cracks stay in the ground, and how long their glow lasts. */
    private static final int CRACKS = 70;
    private static final int GLOWING = 24;
    /** The colours of a cut's edge and heart, and of the heat in the cracks. */
    private static final int EDGE = 0xA8C8FF;
    private static final int HEART = 0xFFFFFF;
    private static final int HEAT = 0xFF7A2E;

    /** A lump of the ground thrown up by a blow. */
    private static final class Chunk {
        final BlockState state;
        final Vector3f axis;
        final float size;
        final float spin;
        final double floor;
        double x;
        double y;
        double z;
        double lastX;
        double lastY;
        double lastZ;
        double vx;
        double vy;
        double vz;
        int age;
        int bounces;
        int still = -1;

        Chunk(BlockState state, double x, double y, double z, double vx, double vy, double vz, float size, Vector3f axis,
              float spin) {
            this.state = state;
            this.x = this.lastX = x;
            this.y = this.lastY = y;
            this.z = this.lastZ = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.axis = axis;
            this.spin = spin;
            this.floor = y;
        }
    }

    private static final List<Chunk> CHUNKS = new ArrayList<>();
    /** The blows to the ground already broken up, and the cracks they left. */
    private static final Set<Abilities.Impact> BROKEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Abilities.Impact> CRACKED = new ArrayList<>();
    /** Where each caster in sight has been, tick by tick, newest first. */
    private static final Map<Integer, Deque<Vec3>> TRAILS = new HashMap<>();

    private SwordEffects() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(SwordEffects::render);
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused()) {
            if (level == null) {
                CHUNKS.clear();
                CRACKED.clear();
                BROKEN.clear();
                TRAILS.clear();
                Abilities.MARKS.clear();
            }
            return;
        }
        long now = level.getGameTime();
        for (Abilities.Impact impact : Abilities.RINGS) {
            if (BROKEN.add(impact)) {
                breakUp(level, impact);
                if (impact.main()) {
                    CRACKED.add(impact);
                }
            }
        }
        BROKEN.removeIf(impact -> now - impact.time() > 40);
        CRACKED.removeIf(impact -> now - impact.time() > CRACKS);
        Abilities.MARKS.removeIf(mark -> now > mark.sheathe() + 6 || now - mark.time() > 100);
        for (Iterator<Chunk> it = CHUNKS.iterator(); it.hasNext(); ) {
            Chunk chunk = it.next();
            if (fly(chunk)) {
                it.remove();
            }
        }
        // The trails of those casting
        TRAILS.keySet().removeIf(id -> !Abilities.SHOWN.containsKey(id));
        for (Map.Entry<Integer, Abilities.Cast> entry : Abilities.SHOWN.entrySet()) {
            Entity entity = level.getEntity(entry.getKey());
            if (entity == null) {
                continue;
            }
            Deque<Vec3> trail = TRAILS.computeIfAbsent(entry.getKey(), id -> new ArrayDeque<>());
            trail.addFirst(entity.position());
            while (trail.size() > GHOSTS + 1) {
                trail.removeLast();
            }
        }
    }

    /** Throws up lumps of the ground about where a blow struck it. */
    private static void breakUp(ClientLevel level, Abilities.Impact impact) {
        RandomSource random = level.random;
        boolean after = !impact.main();
        int count = after ? 34 : impact.reach() > 5.0F ? 28 : 10;
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Mth.TWO_PI;
            double r = after ? (i % 2 == 0 ? 4.5 : impact.reach() - 1.0) + random.nextGaussian() * 0.3
                    : random.nextDouble() * impact.reach() * 0.55;
            double x = impact.x() + Math.cos(a) * r;
            double z = impact.z() + Math.sin(a) * r;
            BlockState state = level.getBlockState(BlockPos.containing(x, impact.y() - 0.2, z));
            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            double out = 0.05 + random.nextDouble() * 0.18;
            double up = (after ? 0.45 : 0.35) + random.nextDouble() * 0.4;
            Vector3f axis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F,
                    random.nextFloat() - 0.5F);
            if (axis.lengthSquared() < 1.0E-4F) {
                axis.set(0.0F, 1.0F, 0.0F);
            }
            axis.normalize();
            CHUNKS.add(new Chunk(state, x, impact.y() + 0.1, z, Math.cos(a) * out, up, Math.sin(a) * out,
                    0.16F + random.nextFloat() * 0.24F, axis, 8.0F + random.nextFloat() * 25.0F));
        }
    }

    /** Moves a lump of ground on a tick; whether it is done with. */
    private static boolean fly(Chunk chunk) {
        chunk.age++;
        chunk.lastX = chunk.x;
        chunk.lastY = chunk.y;
        chunk.lastZ = chunk.z;
        if (chunk.still >= 0) {
            return ++chunk.still > 14;
        }
        chunk.vy -= 0.06;
        chunk.vx *= 0.98;
        chunk.vz *= 0.98;
        chunk.x += chunk.vx;
        chunk.y += chunk.vy;
        chunk.z += chunk.vz;
        if (chunk.y <= chunk.floor && chunk.vy < 0.0) {
            chunk.y = chunk.floor;
            if (chunk.bounces++ == 0) {
                chunk.vy = -chunk.vy * 0.3;
                chunk.vx *= 0.5;
                chunk.vz *= 0.5;
            } else {
                chunk.still = 0;
            }
        }
        return chunk.age > 80;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        long now = level.getGameTime();
        float time = now + partialTick;
        ghosts(minecraft, level, camera, partialTick, poseStack, buffers);
        chunks(minecraft, level, camera, partialTick, poseStack, buffers);
        buffers.endBatch();
        if (!CRACKED.isEmpty()) {
            VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
            for (Abilities.Impact impact : CRACKED) {
                cracks(dark, poseStack, camera, impact, time, false);
            }
            buffers.endBatch(RenderType.debugQuads());
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            for (Abilities.Impact impact : CRACKED) {
                cracks(glow, poseStack, camera, impact, time, true);
            }
            buffers.endBatch(RenderType.lightning());
        }
        if (!Abilities.MARKS.isEmpty()) {
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            for (Abilities.Mark mark : Abilities.MARKS) {
                mark(glow, poseStack, camera, level, mark, time, partialTick);
            }
            buffers.endBatch(RenderType.lightning());
        }
    }

    // Afterimages

    /** Afterimages of each caster moving fast, where they were the last few ticks, fading with age. */
    private static void ghosts(Minecraft minecraft, ClientLevel level, Vec3 camera, float partialTick,
                               PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        for (Map.Entry<Integer, Deque<Vec3>> entry : TRAILS.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof Player player)
                    || (player == minecraft.player && !minecraft.gameRenderer.getMainCamera().isDetached())) {
                continue;
            }
            Vec3 now = player.getPosition(partialTick);
            int n = 0;
            for (Vec3 was : entry.getValue()) {
                if (n++ == 0) {
                    continue;
                }
                if (was.distanceTo(now) < GHOST_GAP * n) {
                    continue;
                }
                float alpha = 0.42F * (1.0F - (n - 1) / (float) GHOSTS);
                Vec3 at = was.subtract(camera);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(was.x, was.y + 1.0, was.z));
                dispatcher.render(player, at.x, at.y, at.z, player.getViewYRot(partialTick), partialTick, poseStack,
                        type -> new Ghost(buffers.getBuffer(type), alpha), light);
            }
        }
    }

    /** Draws through to another buffer, faded and tinted pale blue, for an afterimage. */
    private record Ghost(VertexConsumer to, float alpha) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            this.to.setColor((int) (red * 0.7F), (int) (green * 0.85F), blue, (int) (alpha * this.alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            this.to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.to.setNormal(x, y, z);
            return this;
        }
    }

    // Lumps of ground

    private static void chunks(Minecraft minecraft, ClientLevel level, Vec3 camera, float partialTick,
                               PoseStack poseStack, MultiBufferSource buffers) {
        for (Chunk chunk : CHUNKS) {
            double x = Mth.lerp(partialTick, chunk.lastX, chunk.x);
            double y = Mth.lerp(partialTick, chunk.lastY, chunk.y);
            double z = Mth.lerp(partialTick, chunk.lastZ, chunk.z);
            float shrink = chunk.still < 0 ? 1.0F : 1.0F - Mth.clamp((chunk.still + partialTick) / 14.0F, 0.0F, 1.0F);
            float size = chunk.size * shrink;
            if (size <= 0.01F) {
                continue;
            }
            float turn = chunk.still < 0 ? (chunk.age + partialTick) * chunk.spin : chunk.age * chunk.spin;
            poseStack.pushPose();
            poseStack.translate(x - camera.x, y - camera.y + size * 0.5, z - camera.z);
            poseStack.mulPose(Axis.of(chunk.axis).rotationDegrees(turn));
            poseStack.scale(size, size, size);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.5, z));
            minecraft.getBlockRenderer().renderSingleBlock(chunk.state, poseStack, buffers, light,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
    }

    // Cracks in the ground

    /**
     * The cracks a blow left in the ground, running out from it: dark, or the heat glowing in them, which fades
     * sooner. They run out over the first few ticks, and fade at the end.
     */
    private static void cracks(VertexConsumer consumer, PoseStack poseStack, Vec3 camera, Abilities.Impact impact,
                               float time, boolean glow) {
        float since = time - impact.time();
        float grow = Mth.clamp(since / 4.0F, 0.0F, 1.0F);
        float fade = glow ? 1.0F - Mth.clamp(since / GLOWING, 0.0F, 1.0F)
                : 1.0F - Mth.clamp((since - (CRACKS - 15)) / 15.0F, 0.0F, 1.0F);
        if (fade <= 0.0F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(impact.x() - camera.x, impact.y() + (glow ? 0.03 : 0.02) - camera.y, impact.z() - camera.z);
        Matrix4f matrix = poseStack.last().pose();
        RandomSource random = RandomSource.create(impact.time() * 31L + impact.entity());
        int rays = impact.reach() > 5.0F ? 11 : 5;
        float length = impact.reach() * 0.95F;
        for (int ray = 0; ray < rays; ray++) {
            float a = Mth.TWO_PI * ray / rays + (random.nextFloat() - 0.5F) * 0.5F;
            float x = 0.0F;
            float z = 0.0F;
            float reach = length * (0.6F + random.nextFloat() * 0.4F) * grow;
            int steps = 7;
            for (int step = 0; step < steps; step++) {
                // Each step wanders off its way a little
                float turn = a + (random.nextFloat() - 0.5F) * 0.9F;
                float run = reach / steps;
                float nx = x + Mth.cos(turn) * run;
                float nz = z + Mth.sin(turn) * run;
                float width = (glow ? 0.05F : 0.11F) * (1.0F - step / (float) steps) + 0.02F;
                int alpha = (int) ((glow ? 230 : 170) * fade);
                strip(consumer, matrix, x, z, nx, nz, width, glow ? HEAT : 0x000000, alpha, glow);
                x = nx;
                z = nz;
            }
        }
        poseStack.popPose();
    }

    /** A flat strip along the ground; glowing ones bright along the middle, dark ones even. */
    private static void strip(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1,
                              float width, int rgb, int alpha, boolean glow) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float length = Mth.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4F) {
            return;
        }
        float nx = -dz / length * width;
        float nz = dx / length * width;
        int middle = alpha << 24 | rgb;
        int edge = (glow ? 0 : alpha) << 24 | rgb;
        flat(consumer, matrix, x0 - nx, z0 - nz, x1 - nx, z1 - nz, x1, z1, x0, z0, edge, middle);
        flat(consumer, matrix, x0, z0, x1, z1, x1 + nx, z1 + nz, x0 + nx, z0 + nz, middle, edge);
    }

    private static void flat(VertexConsumer consumer, Matrix4f matrix, float x0, float z0, float x1, float z1, float x2,
                             float z2, float x3, float z3, int first, int second) {
        consumer.addVertex(matrix, x0, 0.0F, z0).setColor(first);
        consumer.addVertex(matrix, x1, 0.0F, z1).setColor(first);
        consumer.addVertex(matrix, x2, 0.0F, z2).setColor(second);
        consumer.addVertex(matrix, x3, 0.0F, z3).setColor(second);
        consumer.addVertex(matrix, x3, 0.0F, z3).setColor(second);
        consumer.addVertex(matrix, x2, 0.0F, z2).setColor(second);
        consumer.addVertex(matrix, x1, 0.0F, z1).setColor(first);
        consumer.addVertex(matrix, x0, 0.0F, z0).setColor(first);
    }

    // The cuts of Sword Arts

    /**
     * A cut on a foe, the way its blow went across them: bright as it is struck, then dimmer, till the caster's blade
     * is sheathed, when it flares wide and is gone.
     */
    private static void mark(VertexConsumer consumer, PoseStack poseStack, Vec3 camera, ClientLevel level,
                             Abilities.Mark mark, float time, float partialTick) {
        Entity target = level.getEntity(mark.target());
        Entity caster = level.getEntity(mark.caster());
        if (target == null || !target.isAlive()) {
            return;
        }
        float since = time - mark.time();
        float sheathed = time - mark.sheathe();
        if (since < 0.0F || sheathed > 5.0F) {
            return;
        }
        float strength;
        float spread = 1.0F;
        if (sheathed >= 0.0F) {
            strength = 1.3F * (1.0F - sheathed / 5.0F);
            spread = 1.0F + sheathed * 0.5F;
        } else {
            strength = Mth.lerp(Mth.clamp(since / 6.0F, 0.0F, 1.0F), 1.0F, 0.38F)
                    + 0.08F * Mth.sin(time * 0.8F + mark.target());
        }
        Vec3 middle = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.55, 0.0);
        Vec3 from = caster != null ? caster.getPosition(partialTick) : middle.add(0.0, 0.0, -1.0);
        Vec3 way = new Vec3(middle.x - from.x, 0.0, middle.z - from.z);
        way = way.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : way.normalize();
        Vec3 across = new Vec3(-way.z, 0.0, way.x);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        // Seeded by the foe, so each cut on it lies a little differently
        float wobble = ((mark.target() * 37 + mark.blow() * 11) % 20 - 10) * 0.02F;
        Vec3 along = switch (mark.blow()) {
            case 0 -> across.add(up.scale(0.18 + wobble));
            case 1 -> across.scale(0.65).add(up.scale(0.75 + wobble));
            case 2 -> across.add(up.scale(-0.25 + wobble));
            default -> up.add(across.scale(0.2 + wobble));
        };
        along = along.normalize();
        float length = (target.getBbWidth() + 1.3F) * 0.5F * spread;
        Vec3 a = middle.subtract(along.scale(length)).subtract(camera);
        Vec3 b = middle.add(along.scale(length)).subtract(camera);
        Vec3 view = middle.subtract(camera);
        Vec3 side = along.cross(view);
        if (side.lengthSqr() < 1.0E-6) {
            return;
        }
        float width = 0.07F * (sheathed >= 0.0F ? 1.0F + sheathed * 0.4F : 1.0F);
        side = side.normalize().scale(width);
        int alpha = (int) (255 * Mth.clamp(strength, 0.0F, 1.0F));
        Matrix4f matrix = poseStack.last().pose();
        // Bright down its middle, widest at it, tapering to points at its ends
        Vec3 mid = a.lerp(b, 0.5);
        int heart = alpha << 24 | HEART;
        for (Vec3 end : new Vec3[]{a, b}) {
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 edge = mid.add(side.scale(sign));
                vertex(consumer, matrix, end, heart);
                vertex(consumer, matrix, mid, heart);
                vertex(consumer, matrix, edge, EDGE);
                vertex(consumer, matrix, end, heart);
                vertex(consumer, matrix, end, heart);
                vertex(consumer, matrix, edge, EDGE);
                vertex(consumer, matrix, mid, heart);
                vertex(consumer, matrix, end, heart);
            }
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 p, int argb) {
        consumer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z).setColor(argb);
    }

    /**
     * How strongly the screen of the player in view flashes now, for their own move's great moments, and its colour:
     * white for the blows, violet for the blades' burst.
     */
    static int flash(Player player, Abilities.Cast cast, float t) {
        float strength = 0.0F;
        int colour = 0xFFFFFF;
        switch (cast.ability) {
            case SWORD_ARTS -> {
                strength += pulse(t - Abilities.ARTS_BLOWS[0], 0.28F);
                strength += pulse(t - Abilities.ARTS_SHEATHE, 0.2F);
            }
            case BLADE_BENDING -> {
                strength += pulse(t - Abilities.BENDING_PUSH, 0.12F);
                strength += pulse(t - Abilities.BENDING_BURST, 0.45F);
                colour = 0xE2C8FF;
            }
            case COUNTER -> {
                strength += pulse(t, 0.4F);
                strength += pulse(t - Techniques.BLINK, 0.15F);
                strength += pulse(t - Techniques.COUNTER_SHEATHE, 0.2F);
            }
            case THOUSAND_CUTS -> {
                strength += pulse(t - Techniques.CUTS_SHEATHE, 0.55F);
                for (int n = 0; n < Techniques.CUTS; n++) {
                    strength += pulse(t - Techniques.CUTS_FROM - n * Techniques.CUTS_STEP, 0.12F);
                }
                if (t > 2.0F && t < Techniques.CUTS_SHEATHE && strength < 0.1F) {
                    // Time stilled: the world gone cold and dim
                    float still = Mth.clamp(Math.min((t - 2.0F) / 4.0F, (Techniques.CUTS_SHEATHE - t) / 2.0F), 0.0F,
                            1.0F);
                    return (int) (255 * 0.22F * still) << 24 | 0x14203A;
                }
            }
            default -> {
            }
        }
        long now = player.level().getGameTime();
        float partial = t - (now - cast.start);
        for (Abilities.Impact impact : Abilities.RINGS) {
            if (impact.entity() == player.getId() && impact.time() >= cast.start) {
                strength += pulse(now - impact.time() + partial, impact.main() ? 0.32F : 0.2F);
            }
        }
        int alpha = (int) (255 * Mth.clamp(strength, 0.0F, 0.6F));
        return alpha << 24 | colour;
    }

    /** A flash the given ticks after its moment, dying away over four. */
    private static float pulse(float since, float strength) {
        return since < 0.0F || since >= 4.0F ? 0.0F : strength * (1.0F - since / 4.0F);
    }
}
