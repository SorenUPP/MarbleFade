package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.skills.Skills;
import com.example.marblefadegolem.skills.ability.Abilities;
import com.example.marblefadegolem.skills.ability.Ability;
import com.example.marblefadegolem.skills.ability.Techniques;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;

/**
 * The caster's side of the abilities: a key for each, the view drawn back to watch the sword's moves, the ability bar
 * beside the hotbar, and what every client draws of them: the arcs of the sword's cuts, the spin and flip, the slam's
 * shockwave and the shake of the ground.
 */
public final class AbilityClient {
    /** The key each ability is cast with, by its place among them; none for those that come out of another. */
    private static final KeyMapping[] KEYS = {
            key("sword_arts", InputConstants.KEY_Z),
            key("ground_slam", InputConstants.KEY_X),
            key("blade_bending", InputConstants.KEY_C),
            key("returning_blade", InputConstants.KEY_V),
            key("riposte", InputConstants.KEY_R),
            null,
            key("thousand_cuts", InputConstants.KEY_N),
    };
    private static final int SLOT = 22;
    /** How long a slam's shockwave rolls out, and how far its shake is felt. */
    private static final float WAVE = 10.0F;
    private static final double SHAKE_REACH = 14.0;
    /** Whether the player being drawn now was turned for the spin or the flip, to be turned back after. */
    private static boolean spun;

    private AbilityClient() {
    }

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.marblefadegolem." + name, InputConstants.Type.KEYSYM, key,
                "key.categories.marblefadegolem");
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            for (KeyMapping key : KEYS) {
                if (key != null) {
                    event.register(key);
                }
            }
        });
        modEventBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(Abilities.BLADE_STORM.get(), BladeStormRenderer::new);
            event.registerEntityRenderer(Abilities.THROWN_BLADE.get(), ThrownBladeRenderer::new);
        });
        modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(VanillaGuiLayers.HOTBAR,
                ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "abilities"), AbilityClient::bar));
        SwordCamera.register(modEventBus);
        SwordEffects.register();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(AbilityClient::world);
        NeoForge.EVENT_BUS.addListener(AbilityClient::shake);
        NeoForge.EVENT_BUS.addListener(AbilityClient::spinStart);
        NeoForge.EVENT_BUS.addListener(AbilityClient::spinEnd);
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        for (int i = 0; i < KEYS.length; i++) {
            while (KEYS[i] != null && KEYS[i].consumeClick()) {
                Ability ability = Ability.values()[i];
                if (minecraft.screen != null || !Skills.has(player, ability.skill())) {
                    continue;
                }
                if (Abilities.held(player)) {
                    continue;
                }
                if (!Abilities.armed(player)) {
                    player.displayClientMessage(Component.literal("Hold a sword to use " + ability.skill().name()), true);
                    continue;
                }
                Abilities.request(ability);
            }
        }
        // The sword's own moves are watched from behind
        Abilities.Cast cast = Abilities.SHOWN.get(player.getId());
        long since = cast == null ? -1 : player.level().getGameTime() - cast.start;
        boolean watching = cast != null && since >= 0 && since < cast.ability.duration();
        com.example.marblefadegolem.shared.client.ThirdPerson.hold("sword", watching, false);
        // Forget what is long over
        long now = player.level().getGameTime();
        Abilities.SHOWN.entrySet().removeIf(entry -> now - entry.getValue().start > entry.getValue().ability.duration() + 20);
        Abilities.IMPACTS.entrySet().removeIf(entry -> now - entry.getValue().time() > 60);
        Abilities.RINGS.removeIf(impact -> now - impact.time() > 20);
    }

    // The ability bar

    private static void bar(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator() || !Abilities.armed(player)) {
            return;
        }
        long now = player.level().getGameTime();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int x = graphics.guiWidth() / 2 + 91 + 6;
        int y = graphics.guiHeight() - SLOT - 1;
        int first = x;
        for (Ability ability : Ability.values()) {
            if (!ability.keyed() || !Skills.has(player, ability.skill())) {
                continue;
            }
            float left = Abilities.READY_AT[ability.ordinal()] - now - partial;
            float share = Mth.clamp(left / ability.cooldown(), 0.0F, 1.0F);
            graphics.fill(x, y, x + SLOT, y + SLOT, share > 0.0F ? 0xFF3A3A44 : 0xFFE8E8F0);
            graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xFF15141B);
            graphics.renderItem(new ItemStack(ability.skill().icon()), x + 3, y + 3);
            if (share > 0.0F) {
                int cover = Mth.ceil((SLOT - 2) * share);
                graphics.pose().pushPose();
                graphics.pose().translate(0.0F, 0.0F, 200.0F);
                graphics.fill(x + 1, y + 1 + (SLOT - 2 - cover), x + SLOT - 1, y + SLOT - 1, 0xB0000000);
                String seconds = String.valueOf(Mth.ceil(left / 20.0F));
                graphics.drawString(minecraft.font, seconds, x + (SLOT - minecraft.font.width(seconds)) / 2, y + 7,
                        0xFFFFFFFF, true);
                graphics.pose().popPose();
            }
            String key = keyName(ability.ordinal());
            key = key.length() > 2 ? key.substring(0, 2) : key;
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 210.0F);
            graphics.drawString(minecraft.font, key, x + SLOT - minecraft.font.width(key) - 1, y + SLOT - 8,
                    0xFFFFD24A, true);
            graphics.pose().popPose();
            x += SLOT + 2;
        }
        flow(graphics, minecraft, first, y - 12, now, partial);
    }

    /** Blade Flow: the Flow over the ability bar, and how long is left to carry it on. */
    private static void flow(GuiGraphics graphics, Minecraft minecraft, int x, int y, long now, float partial) {
        int count = Abilities.flowShown;
        float left = Abilities.flowUntil - now - partial;
        if (count < 2 || left <= 0.0F) {
            return;
        }
        boolean full = count >= Abilities.FLOW_MAX;
        float pulse = 0.5F + 0.5F * Mth.sin((now + partial) * (full ? 0.6F : 0.3F));
        int colour = full ? 0xFF000000 | (int) Mth.lerp(pulse, 0xC0, 0xFF) << 16 | 0x6A << 8 | 0x2A
                : 0xFFFFD24A;
        Component text = Component.literal(full ? "FLOW MAX" : "FLOW x" + count);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 220.0F);
        graphics.drawString(minecraft.font, text, x, y - 2, colour, true);
        // The time left, running out
        float share = Mth.clamp(left / (Abilities.FLOW_WINDOW + 20.0F), 0.0F, 1.0F);
        int width = 60;
        graphics.fill(x, y + 8, x + width, y + 10, 0xA0000000);
        graphics.fill(x, y + 8, x + Math.max(1, (int) (width * share)), y + 10, colour);
        // A pip for each step of the Flow
        for (int i = 0; i < Abilities.FLOW_MAX; i++) {
            int px = x + minecraft.font.width(text) + 4 + i * 5;
            graphics.fill(px, y, px + 3, y + 3 + 2, i < count ? colour : 0x60FFFFFF);
        }
        graphics.pose().popPose();
    }

    // The whole body turned in Sword Arts: round once in the spin, heels over head in the leap

    private static void spinStart(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        Abilities.Cast cast = Abilities.SHOWN.get(player.getId());
        spun = false;
        if (cast == null || (cast.ability != Ability.SWORD_ARTS && cast.ability != Ability.COUNTER)) {
            return;
        }
        float partialTick = event.getPartialTick();
        float t = player.level().getGameTime() - cast.start + partialTick;
        float spin;
        float flip;
        if (cast.ability == Ability.SWORD_ARTS) {
            spin = turned(t, Abilities.ARTS_BLOWS[2] - 3.5F, 6.0F);
            flip = turned(t, Abilities.ARTS_LEAP + 1.0F, Abilities.ARTS_DROP - Abilities.ARTS_LEAP);
        } else {
            // The counter: spun round with the blink, and over in the leap
            spin = turned(t, Techniques.BLINK - 0.5F, 3.0F);
            flip = turned(t, Techniques.COUNTER_LEAP + 1.0F, Techniques.COUNTER_DOWN - Techniques.COUNTER_LEAP - 1.0F);
        }
        if (spin == 0.0F && flip == 0.0F) {
            return;
        }
        spun = true;
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        if (spin != 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-spin));
        }
        if (flip != 0.0F) {
            // Forward, about the middle of the body, the head going over first
            float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            float middle = player.getBbHeight() * 0.5F;
            poseStack.translate(0.0F, middle, 0.0F);
            poseStack.mulPose(Axis.of(new Vector3f(Mth.cos(yaw), 0.0F, Mth.sin(yaw))).rotationDegrees(flip));
            poseStack.translate(0.0F, -middle, 0.0F);
        }
    }

    /** A turn of 360 degrees over the given ticks from the given time, eased, or 0 outside them. */
    private static float turned(float t, float from, float ticks) {
        float k = (t - from) / ticks;
        return k <= 0.0F || k >= 1.0F ? 0.0F : 360.0F * k * k * (3.0F - 2.0F * k);
    }

    private static void spinEnd(RenderPlayerEvent.Post event) {
        if (spun) {
            event.getPoseStack().popPose();
            spun = false;
        }
    }

    // What is drawn in the world: the arcs of the cuts and the slams' shockwaves

    private static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || (Abilities.SHOWN.isEmpty() && Abilities.RINGS.isEmpty())) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
        long now = minecraft.level.getGameTime();
        for (Map.Entry<Integer, Abilities.Cast> entry : Abilities.SHOWN.entrySet()) {
            Abilities.Cast cast = entry.getValue();
            if (cast.ability != Ability.SWORD_ARTS || !(minecraft.level.getEntity(entry.getKey()) instanceof Player player)) {
                continue;
            }
            float t = now - cast.start + partialTick;
            Vec3 at = player.getPosition(partialTick).subtract(camera);
            float yaw = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            poseStack.pushPose();
            poseStack.translate(at.x, at.y, at.z);
            Matrix4f matrix = poseStack.last().pose();
            for (int blow = 0; blow < Abilities.ARTS_BLOWS.length; blow++) {
                cut(consumer, matrix, blow, t - Abilities.ARTS_BLOWS[blow], yaw);
            }
            poseStack.popPose();
        }
        for (Abilities.Impact impact : Abilities.RINGS) {
            float u = (now - impact.time() + partialTick) / WAVE;
            if (u < 0.0F || u >= 1.0F) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(impact.x() - camera.x, impact.y() + 0.15 - camera.y, impact.z() - camera.z);
            float eased = 1.0F - (1.0F - u) * (1.0F - u);
            ring(consumer, poseStack.last().pose(), 0.6F + impact.reach() * eased, 0.9F * (1.0F - u) + 0.15F,
                    (1.0F - u) * (impact.main() ? 0.9F : 0.6F));
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.lightning());
    }

    /**
     * The arc one blow of Sword Arts cuts through the air, sweeping from where it starts to where it ends and fading
     * behind its leading edge; the given time is from the moment it lands.
     */
    private static void cut(VertexConsumer consumer, Matrix4f matrix, int blow, float since, float yaw) {
        float u = (since + 2.0F) / 8.0F;
        if (u <= 0.0F || u >= 1.0F) {
            return;
        }
        float sweep = Math.min(1.0F, u * 2.6F);
        float fade = 1.0F - Math.max(0.0F, (u - 0.35F) / 0.65F);
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw));
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        Vec3 centre;
        Vec3 a;
        Vec3 b;
        float from;
        float to;
        float inner = 1.5F;
        float outer = 3.0F;
        switch (blow) {
            case 0 -> {
                // The drawing cut: flat and wide, from the left hip out to the right
                centre = new Vec3(0.0, 0.95, 0.0);
                a = forward;
                b = right.scale(Math.cos(0.1)).add(up.scale(Math.sin(0.1)));
                from = -1.9F;
                to = 1.9F;
                outer = 3.8F;
            }
            case 1 -> {
                // Rising from low on the right to high on the left
                centre = new Vec3(0.0, 1.2, 0.0);
                a = forward;
                b = right.scale(Math.cos(0.75)).add(up.scale(-Math.sin(0.75)));
                from = 1.6F;
                to = -1.6F;
            }
            case 2 -> {
                // All the way round
                centre = new Vec3(0.0, 1.0, 0.0);
                a = forward;
                b = right;
                from = 0.0F;
                to = Mth.TWO_PI + 0.6F;
                outer = 3.4F;
            }
            default -> {
                // From high overhead down to the ground in front
                centre = forward.scale(0.4).add(0.0, 1.0, 0.0);
                a = up;
                b = forward;
                from = -0.6F;
                to = 2.0F;
                outer = 4.0F;
            }
        }
        int steps = 28;
        float reach = Mth.lerp(sweep, from, to);
        for (int i = 0; i < steps; i++) {
            float k0 = i / (float) steps;
            float k1 = (i + 1) / (float) steps;
            float a0 = Mth.lerp(k0, from, reach);
            float a1 = Mth.lerp(k1, from, reach);
            // Brightest at the leading edge
            int alpha0 = (int) (255 * fade * k0 * k0 * 0.85F);
            int alpha1 = (int) (255 * fade * k1 * k1 * 0.85F);
            Vec3 d0 = a.scale(Mth.cos(a0)).add(b.scale(Mth.sin(a0)));
            Vec3 d1 = a.scale(Mth.cos(a1)).add(b.scale(Mth.sin(a1)));
            float mid = (inner + outer) * 0.5F;
            // The bright edge along the middle of the band, fading toward either side
            quad(consumer, matrix, centre.add(d0.scale(inner)), centre.add(d1.scale(inner)), centre.add(d1.scale(mid)),
                    centre.add(d0.scale(mid)), 0xC8E0FF, 0, 0, 0xFFFFFF, alpha0, alpha1);
            quad(consumer, matrix, centre.add(d0.scale(mid)), centre.add(d1.scale(mid)), centre.add(d1.scale(outer)),
                    centre.add(d0.scale(outer)), 0xFFFFFF, alpha0, alpha1, 0xC8E0FF, 0, 0);
        }
    }

    /** The ring of a slam's shockwave, flat on the ground, bright along its middle. */
    private static void ring(VertexConsumer consumer, Matrix4f matrix, float radius, float width, float strength) {
        int sides = 48;
        int alpha = (int) (Mth.clamp(strength, 0.0F, 1.0F) * 255.0F);
        for (int i = 0; i < sides; i++) {
            float a0 = Mth.TWO_PI * i / sides;
            float a1 = Mth.TWO_PI * (i + 1) / sides;
            Vec3 d0 = new Vec3(Mth.cos(a0), 0.0, Mth.sin(a0));
            Vec3 d1 = new Vec3(Mth.cos(a1), 0.0, Mth.sin(a1));
            float in = Math.max(0.0F, radius - width);
            float out = radius + width;
            quad(consumer, matrix, d0.scale(in), d1.scale(in), d1.scale(radius), d0.scale(radius), 0xE8DCC8, 0, 0,
                    0xFFFFFF, alpha, alpha);
            quad(consumer, matrix, d0.scale(radius), d1.scale(radius), d1.scale(out), d0.scale(out), 0xFFFFFF, alpha,
                    alpha, 0xE8DCC8, 0, 0);
        }
    }

    /**
     * A band between two edges: the first edge (p0 to p1) in one colour at the given alphas, the second (p2 back to p3)
     * in another, drawn from both sides.
     */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int first,
                             int alpha0, int alpha1, int second, int alpha2, int alpha3) {
        vertex(consumer, matrix, p0, first, alpha0);
        vertex(consumer, matrix, p1, first, alpha1);
        vertex(consumer, matrix, p2, second, alpha2);
        vertex(consumer, matrix, p3, second, alpha3);
        vertex(consumer, matrix, p3, second, alpha3);
        vertex(consumer, matrix, p2, second, alpha2);
        vertex(consumer, matrix, p1, first, alpha1);
        vertex(consumer, matrix, p0, first, alpha0);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 p, int rgb, int alpha) {
        consumer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z).setColor(Mth.clamp(alpha, 0, 255) << 24 | rgb);
    }

    // The ground shaking under a slam

    private static void shake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || Abilities.RINGS.isEmpty() || minecraft.options.screenEffectScale().get() <= 0.0) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = (float) event.getPartialTick();
        long now = minecraft.level.getGameTime();
        float strength = 0.0F;
        for (Abilities.Impact impact : Abilities.RINGS) {
            float since = now - impact.time() + partialTick;
            double distance = camera.distanceTo(new Vec3(impact.x(), impact.y(), impact.z()));
            if (since < 0.0F || since > 8.0F || distance > SHAKE_REACH) {
                continue;
            }
            strength = Math.max(strength, (1.0F - since / 8.0F) * (float) (1.0 - distance / SHAKE_REACH));
        }
        if (strength > 0.0F) {
            strength *= 3.0F * minecraft.options.screenEffectScale().get().floatValue();
            float time = now + partialTick;
            event.setRoll(event.getRoll() + Mth.sin(time * 2.9F) * strength);
            event.setPitch(event.getPitch() + Mth.cos(time * 3.7F) * strength * 0.6F);
        }
    }

    /** The name of the key an ability is cast with, as the player has it bound. */
    public static String keyName(int ability) {
        return ability >= 0 && ability < KEYS.length && KEYS[ability] != null
                ? KEYS[ability].getTranslatedKeyMessage().getString() : "";
    }
}
