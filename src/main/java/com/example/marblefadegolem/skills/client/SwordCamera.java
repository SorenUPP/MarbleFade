package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.skills.ability.Abilities;
import com.example.marblefadegolem.skills.ability.Ability;
import com.example.marblefadegolem.skills.ability.Techniques;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nullable;

/**
 * The sword abilities filmed: while its caster goes through one the view leaves their shoulder and moves round them shot
 * by shot, with black bars above and below and nothing else on the screen. Sword Arts is close on the stance, wide for
 * the dash, high over the spin, low under the leap; the Ground Slam low on the crouch, looking down on the foes from
 * over the leap, wide for the landing; Blade Bending over the shoulder at the foe, closing in as the blades do, and out
 * wide for the burst. Each ends back behind them. Their hands are off the controls till it is over, and they are turned
 * to face the foe it is aimed at. Every blow jolts the view.
 */
public final class SwordCamera {
    private static final ResourceLocation BARS = ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID, "sword_bars");
    /** How much of the screen's height each bar takes, fully in. */
    private static final float BAR = 0.11F;
    /** Ticks the view takes to leave the shoulder at the start. */
    private static final float SETTLE = 3.0F;
    /** Stands for the caster's own pitch in a shot, so the view comes back to where they were looking. */
    private static final float OWN = Float.NaN;

    /**
     * One shot: when, the view's turn from the caster's facing, its pitch, distance, height above the feet, how far to
     * the caster's right it is aimed, to look past them over their shoulder, and how far of the way to their focus, to
     * take in both.
     */
    private record Shot(float time, float yaw, float pitch, float distance, float height, float side, float reach) {
        Shot(float time, float yaw, float pitch, float distance, float height) {
            this(time, yaw, pitch, distance, height, 0.0F, 0.0F);
        }

        Shot(float time, float yaw, float pitch, float distance, float height, float side) {
            this(time, yaw, pitch, distance, height, side, 0.0F);
        }
    }

    private static final Shot[] ARTS = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            // Low and close on the stance, pushing in
            new Shot(5.0F, -70.0F, 5.0F, 2.6F, 0.9F),
            new Shot(7.5F, -82.0F, 3.0F, 2.1F, 0.8F),
            // Pulled out to the side, so the dash crosses the whole frame
            new Shot(9.0F, -95.0F, 10.0F, 5.0F, 1.1F),
            new Shot(14.0F, -105.0F, 14.0F, 5.0F, 1.1F),
            // Swung round behind them and up over the spin
            new Shot(19.0F, -60.0F, 22.0F, 5.2F, 1.1F),
            new Shot(25.0F, -10.0F, 45.0F, 6.0F, 1.0F),
            new Shot(28.0F, 30.0F, 15.0F, 5.4F, 0.8F),
            // Low on the other side, looking up at the flip
            new Shot(32.0F, 70.0F, -18.0F, 5.4F, 0.5F),
            new Shot(35.0F, 80.0F, -4.0F, 4.8F, 0.9F),
            // The cleave lands
            new Shot(37.5F, 75.0F, 18.0F, 4.2F, 0.8F),
            // Drifting round behind them, close, as they kneel and rise
            new Shot(44.0F, 40.0F, 8.0F, 3.0F, 0.7F),
            new Shot(50.0F, 15.0F, 10.0F, 3.0F, 1.2F),
            // Back behind them, to give the view back
            new Shot(56.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /** The Ground Slam, its landing at 20, the aftershock at 28. */
    private static final Shot[] SLAM = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            // Low on the crouch
            new Shot(5.0F, -60.0F, 0.0F, 3.0F, 0.6F),
            // Under the leap, looking up after them
            new Shot(9.0F, -80.0F, -25.0F, 5.0F, 0.3F),
            // Up over them, looking down on the foes drawn in below
            new Shot(15.0F, -110.0F, 55.0F, 6.5F, 1.0F),
            new Shot(18.5F, -120.0F, 65.0F, 7.5F, 1.0F),
            // Wide on the landing and the aftershock
            new Shot(20.5F, -100.0F, 20.0F, 7.0F, 0.8F),
            new Shot(29.0F, -75.0F, 14.0F, 6.0F, 0.8F),
            // In close as the blade is wrenched out and laid on the shoulder
            new Shot(38.0F, -40.0F, 8.0F, 3.4F, 1.2F),
            new Shot(46.0F, -20.0F, 10.0F, 3.0F, 1.3F),
            new Shot(50.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /**
     * Blade Bending, the palm striking at 3, the prison settling at 12 and bursting at 44: over the shoulder for the
     * blow, then out to the side to take in the caster and the prison both, drawing in on the prison as the blades
     * close, and wide for the burst.
     */
    private static final Shot[] BENDING = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            new Shot(3.0F, -12.0F, 5.0F, 2.4F, 1.85F, 0.9F),
            // Out to the side as the bars fall, the caster and the prison both in sight
            new Shot(10.0F, -62.0F, 16.0F, 6.5F, 1.5F, 0.0F, 0.5F),
            new Shot(22.0F, -48.0F, 12.0F, 5.0F, 1.3F, 0.0F, 0.68F),
            // Drawing in on the prison as the blades close
            new Shot(34.0F, -32.0F, 8.0F, 3.6F, 1.2F, 0.0F, 0.8F),
            new Shot(43.5F, -24.0F, 5.0F, 3.0F, 1.1F, 0.0F, 0.86F),
            // Wide on the burst and the blades flying out of it
            new Shot(45.5F, -60.0F, 20.0F, 7.5F, 1.4F, 0.0F, 0.6F),
            new Shot(48.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /**
     * Returning Blade, thrown at 6 and caught about 30: over the shoulder for the throw, back and up to follow it out,
     * wide as it grinds and flies home, and in close on the catch.
     */
    private static final Shot[] THROW = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            new Shot(4.0F, -14.0F, 6.0F, 2.6F, 1.8F, 0.85F),
            new Shot(9.0F, -22.0F, 16.0F, 5.5F, 1.9F, 0.5F, 0.4F),
            new Shot(18.0F, -68.0F, 14.0F, 7.0F, 1.4F, 0.0F, 0.5F),
            new Shot(27.0F, -45.0F, 10.0F, 4.2F, 1.3F, 0.0F, 0.2F),
            new Shot(31.0F, -30.0F, 6.0F, 2.8F, 1.3F),
            new Shot(36.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /** The Riposte's guard: round in front of them, low and close on the waiting stance. */
    private static final Shot[] GUARD = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            new Shot(4.0F, -135.0F, 4.0F, 3.0F, 1.1F),
            new Shot(23.0F, -145.0F, 6.0F, 2.7F, 1.15F),
            new Shot(26.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /**
     * The counter: close on the blow turned, then out wide on the attacker, held on it as the caster blinks behind it
     * and cuts, low under the leap, wide on the landing and close on the sheathing, now from the attacker's far side.
     */
    private static final Shot[] COUNTER = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            new Shot(1.5F, -30.0F, 5.0F, 2.6F, 1.5F, 0.0F, 0.3F),
            new Shot(5.0F, -88.0F, 12.0F, 6.0F, 1.3F, 0.0F, 0.9F),
            new Shot(16.0F, -112.0F, 16.0F, 5.4F, 1.3F, 0.0F, 0.9F),
            new Shot(22.0F, -150.0F, -18.0F, 5.4F, 0.4F, 0.0F, 0.6F),
            new Shot(27.0F, -168.0F, 6.0F, 5.0F, 1.0F, 0.0F, 0.5F),
            new Shot(31.0F, -200.0F, 18.0F, 5.4F, 0.9F, 0.0F, 0.3F),
            new Shot(38.0F, -195.0F, 8.0F, 3.0F, 1.2F),
            new Shot(44.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /**
     * Thousand Cuts, filmed about the spot it began on: close on the stance, then high over the stilled foes, circling
     * as the caster flashes among them, and down in front of them as they stand back where they began and sheathe.
     */
    private static final Shot[] CUTS = {
            new Shot(0.0F, 0.0F, OWN, 4.0F, 1.62F),
            new Shot(5.0F, -50.0F, 4.0F, 2.6F, 0.9F),
            new Shot(9.0F, -30.0F, 55.0F, 10.0F, 1.0F),
            new Shot(24.0F, 60.0F, 62.0F, 11.0F, 1.0F),
            new Shot(38.0F, 150.0F, 48.0F, 10.0F, 1.0F),
            new Shot(41.0F, 170.0F, 8.0F, 3.4F, 1.0F),
            new Shot(47.0F, 200.0F, 5.0F, 2.8F, 1.1F),
            new Shot(51.0F, 205.0F, 10.0F, 3.6F, 1.2F),
            new Shot(58.0F, 0.0F, OWN, 2.0F, 1.62F),
    };

    /** The moments each move jolts the view, a blow and how hard, beside the ground being struck. */
    private static final float[][] ARTS_JOLTS = {{9.0F, 2.2F}, {15.0F, 2.2F}, {24.0F, 2.2F}};
    private static final float[][] BENDING_JOLTS = {{Abilities.BENDING_BURST, 4.5F}};
    private static final float[][] THROW_JOLTS = {{Techniques.THROW_AT, 1.6F}};
    private static final float[][] COUNTER_JOLTS = {{0.0F, 3.0F}, {7.0F, 1.6F}, {11.0F, 1.6F}, {15.0F, 2.0F},
            {Techniques.COUNTER_DOWN, 3.0F}, {Techniques.COUNTER_SHEATHE, 2.0F}};
    private static final float[][] CUTS_JOLTS = cutsJolts();
    private static final float[][] NONE = new float[0][];

    private static float[][] cutsJolts() {
        float[][] jolts = new float[Techniques.CUTS + 1][];
        for (int n = 0; n < Techniques.CUTS; n++) {
            jolts[n] = new float[]{Techniques.CUTS_FROM + n * Techniques.CUTS_STEP, 1.1F};
        }
        jolts[Techniques.CUTS] = new float[]{Techniques.CUTS_SHEATHE, 4.0F};
        return jolts;
    }

    /** The cast the view and controls are held for, and the facing and pitch they are held at. */
    @Nullable
    private static Abilities.Cast held;
    private static float yaw;
    private static float pitch;
    /** Where the player looked at the start, from the way the form is filmed about. */
    private static float start;
    /** Where the player stood at the start, for the moves filmed about that spot. */
    private static Vec3 origin = Vec3.ZERO;

    private SwordCamera() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(BARS, SwordCamera::bars));
        NeoForge.EVENT_BUS.addListener(SwordCamera::hideGui);
        NeoForge.EVENT_BUS.addListener(SwordCamera::holdInput);
        NeoForge.EVENT_BUS.addListener(SwordCamera::holdTurn);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> face());
    }

    /** How far into the form the player in view is, in ticks, or below 0 when they are not going through it. */
    static float time(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return -1.0F;
        }
        Abilities.Cast cast = Abilities.SHOWN.get(player.getId());
        if (cast == null) {
            held = null;
            return -1.0F;
        }
        float t = player.level().getGameTime() - cast.start + partialTick;
        if (t < 0.0F || t >= cast.ability.duration()) {
            return -1.0F;
        }
        if (held != cast) {
            held = cast;
            pitch = player.getXRot();
            // Filmed about the way to the focus, if there is one, the view starting where the player looked
            Entity focus = cast.focus >= 0 ? player.level().getEntity(cast.focus) : null;
            yaw = focus == null ? player.getYRot() : facing(player, focus, player.getYRot());
            start = Mth.wrapDegrees(player.getYRot() - yaw);
            origin = player.position();
        }
        return t;
    }

    /**
     * The view of the move for this frame, as yaw, pitch, roll, distance, height above the feet and the offset across
     * the ground it is aimed at, or null when the given entity, the one the view follows, is not going through one.
     */
    @Nullable
    public static float[] shot(Entity entity, float partialTick) {
        if (entity != Minecraft.getInstance().player) {
            return null;
        }
        float real = time(partialTick);
        if (real < 0.0F || held == null) {
            return null;
        }
        LocalPlayer caster = Minecraft.getInstance().player;
        Shot[] shots = switch (held.ability) {
            case SWORD_ARTS -> ARTS;
            case GROUND_SLAM -> SLAM;
            case BLADE_BENDING -> BENDING;
            case RETURNING_BLADE -> THROW;
            case RIPOSTE -> GUARD;
            case COUNTER -> COUNTER;
            case THOUSAND_CUTS -> CUTS;
        };
        float t = held.ability == Ability.GROUND_SLAM ? SwordPose.slamTime(caster.getId(), held, real) : real;
        Shot from = shots[shots.length - 1];
        Shot to = from;
        for (int i = 1; i < shots.length; i++) {
            if (t < shots[i].time) {
                from = shots[i - 1];
                to = shots[i];
                break;
            }
        }
        float k = to == from ? 1.0F : ease((t - from.time) / (to.time - from.time));
        float fromYaw = from == shots[0] ? start : from.yaw;
        float toYaw = to == shots[0] ? start : to.yaw;
        if (to == shots[shots.length - 1]) {
            // Ending behind the player, whichever way the form has turned them, nearest round from the last shot
            LocalPlayer player = Minecraft.getInstance().player;
            float own = Mth.rotLerp(partialTick, player.yRotO, player.getYRot()) - yaw;
            toYaw = fromYaw + Mth.wrapDegrees(own - fromYaw);
        }
        float fromPitch = Float.isNaN(from.pitch) ? pitch : from.pitch;
        float toPitch = Float.isNaN(to.pitch) ? pitch : to.pitch;
        float shotYaw = yaw + Mth.lerp(k, fromYaw, toYaw);
        float shotPitch = Mth.lerp(k, fromPitch, toPitch);
        float distance = Mth.lerp(k, from.distance, to.distance);
        float height = Mth.lerp(k, from.height, to.height);
        // Aimed off to the right of the caster, about the way the move is filmed
        float side = Mth.lerp(k, from.side, to.side);
        float right = yaw * Mth.DEG_TO_RAD;
        float sideX = -Mth.cos(right) * side;
        float sideZ = -Mth.sin(right) * side;
        // Drawn part of the way toward the focus
        float reach = Mth.lerp(k, from.reach, to.reach);
        Entity focus = held.focus >= 0 ? caster.level().getEntity(held.focus) : null;
        if (reach > 0.0F && focus != null) {
            Vec3 toward = focus.getPosition(partialTick).subtract(caster.getPosition(partialTick)).scale(reach);
            sideX += (float) toward.x;
            sideZ += (float) toward.z;
            height += (float) toward.y;
        }
        if (held.ability == Ability.THOUSAND_CUTS) {
            // Held on the spot it began from, however the caster flashes about
            Vec3 back = origin.subtract(caster.getPosition(partialTick));
            sideX += (float) back.x;
            sideZ += (float) back.z;
            height += (float) back.y;
        }
        // Each blow jolts the view, and each time the ground is struck, the harder the further it rolls
        float roll = 0.0F;
        float[][] jolts = switch (held.ability) {
            case SWORD_ARTS -> ARTS_JOLTS;
            case BLADE_BENDING -> BENDING_JOLTS;
            case RETURNING_BLADE -> THROW_JOLTS;
            case COUNTER -> COUNTER_JOLTS;
            case THOUSAND_CUTS -> CUTS_JOLTS;
            default -> NONE;
        };
        for (float[] jolt : jolts) {
            roll += jolt(real - jolt[0], jolt[1]);
        }
        long now = caster.level().getGameTime();
        for (Abilities.Impact impact : Abilities.RINGS) {
            if (impact.entity() == caster.getId() && impact.time() >= held.start) {
                roll += jolt(now - impact.time() + partialTick, 2.0F + impact.reach() * 0.45F);
            }
        }
        shotPitch += roll * 0.4F;
        return new float[]{shotYaw, shotPitch, roll, distance, height, sideX, sideZ};
    }

    /** A jolt of the view the given ticks after a blow, dying away. */
    private static float jolt(float since, float strength) {
        if (since < 0.0F || since >= 10.0F) {
            return 0.0F;
        }
        return strength * (float) Math.exp(-since * 0.45F) * Mth.sin(since * 2.6F);
    }

    /** Turns the caster to their focus through the move, quickly but not in a snap. */
    private static void face() {
        LocalPlayer player = Minecraft.getInstance().player;
        float t = time(0.0F);
        if (player == null || t < 0.0F || held == null || held.focus < 0 || !Abilities.facesFocus(held.ability, (int) t)) {
            return;
        }
        Entity focus = player.level().getEntity(held.focus);
        if (focus == null) {
            return;
        }
        float turned = player.getYRot() + Mth.wrapDegrees(facing(player, focus, player.getYRot()) - player.getYRot()) * 0.55F;
        player.setYRot(turned);
        player.setYHeadRot(turned);
        player.yBodyRot = turned;
    }

    /** The yaw from one entity to another, or the given one when they stand on each other. */
    private static float facing(Entity from, Entity to, float otherwise) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        if (dx * dx + dz * dz < 0.09) {
            return otherwise;
        }
        return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** How far in the bars are: sliding in at the start, out at the end. */
    private static float bars(float t) {
        if (t < 0.0F) {
            return 0.0F;
        }
        float end = held == null ? Ability.SWORD_ARTS.duration() : held.ability.duration();
        return ease(Math.min(t / SETTLE, (end - t) / 4.0F));
    }

    private static void bars(GuiGraphics graphics, DeltaTracker delta) {
        float t = time(delta.getGameTimeDeltaPartialTick(false));
        float amount = bars(t);
        if (amount <= 0.0F) {
            return;
        }
        // The screen flashing on the move's great moments
        int flash = held == null ? 0 : SwordEffects.flash(Minecraft.getInstance().player, held, t);
        if (flash >>> 24 > 0) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), flash);
        }
        int bar = Mth.ceil(graphics.guiHeight() * BAR * amount);
        graphics.fill(0, 0, graphics.guiWidth(), bar, 0xFF000000);
        graphics.fill(0, graphics.guiHeight() - bar, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
    }

    /** Clears the screen of all but the bars and the chat while the form is filmed. */
    private static void hideGui(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(BARS) || event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }
        if (time(event.getPartialTick().getGameTimeDeltaPartialTick(false)) >= 0.0F) {
            event.setCanceled(true);
        }
    }

    private static void holdInput(MovementInputUpdateEvent event) {
        if (event.getEntity() == Minecraft.getInstance().player && time(0.0F) >= 0.0F) {
            var input = event.getInput();
            input.forwardImpulse = 0.0F;
            input.leftImpulse = 0.0F;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }

    /** Keeps the mouse from turning the caster, so the form goes the way they faced when they began it. */
    private static void holdTurn(CalculatePlayerTurnEvent event) {
        if (time(0.0F) >= 0.0F) {
            // The game turns by the cube of (sensitivity * 0.6 + 0.2): this makes it nothing
            event.setMouseSensitivity(-1.0 / 3.0);
            event.setCinematicCameraEnabled(false);
        }
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }
}
