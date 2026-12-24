package com.example.marblefadegolem.skills.client;

import com.example.marblefadegolem.skills.ability.Abilities;
import com.example.marblefadegolem.skills.ability.Techniques;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Lays the sword abilities' poses over a player's ordinary one, the whole body moment by moment: through the Sword Arts
 * form; the Ground Slam's crouch, leap, dive and the kneel over the planted blade; and the seals, the summoning hand and
 * the closing fist of Blade Bending.
 */
public final class SwordPose {
    /** Ticks it takes to ease into a pose, and out of it at the end. */
    private static final float EASE_IN = 2.0F;
    private static final float EASE_OUT = 5.0F;

    private SwordPose() {
    }

    /** How far into the cast of a player it is, in ticks, or below 0 when they cast nothing. */
    static float time(LivingEntity player, float partialTick, Abilities.Cast cast) {
        return player.level().getGameTime() - cast.start + partialTick;
    }

    public static void apply(PlayerModel<?> model, LivingEntity player, float ageInTicks) {
        Abilities.Cast cast = Abilities.SHOWN.get(player.getId());
        if (cast == null) {
            return;
        }
        float partial = ageInTicks - player.tickCount;
        float t = time(player, partial, cast);
        float end = cast.ability.duration();
        if (t < 0.0F || t > end + EASE_OUT) {
            return;
        }
        float weight = Math.min(1.0F, t / EASE_IN) * Mth.clamp((end + EASE_OUT - t) / EASE_OUT, 0.0F, 1.0F);
        switch (cast.ability) {
            case SWORD_ARTS -> rig(model, form(ARTS, t), weight);
            case GROUND_SLAM -> rig(model, form(SLAM, slamTime(player.getId(), cast, t)), weight);
            case BLADE_BENDING -> {
                rig(model, form(BENDING, t), weight);
                // The fist straining as it closes
                float strain = Mth.clamp((t - 34.0F) / 10.0F, 0.0F, 1.0F) * (t < Abilities.BENDING_BURST ? 1.0F : 0.0F);
                model.leftArm.xRot += Mth.sin(t * 5.3F) * 0.05F * strain * weight;
                model.leftArm.zRot += Mth.cos(t * 4.1F) * 0.04F * strain * weight;
            }
            case RETURNING_BLADE -> rig(model, form(THROW, t), weight);
            case RIPOSTE -> {
                rig(model, form(GUARD, t), weight);
                // Breathing in the stance, the blade trembling a little, waiting
                float held = Mth.clamp((t - 2.0F) / 3.0F, 0.0F, 1.0F) * weight;
                model.rightArm.xRot += Mth.sin(t * 0.35F) * 0.03F * held;
                model.leftArm.xRot += Mth.sin(t * 0.35F + 0.4F) * 0.03F * held;
            }
            case COUNTER -> rig(model, form(COUNTER, t), weight);
            case THOUSAND_CUTS -> rig(model, form(CUTS, t), weight);
        }
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /**
     * One moment of a move, the whole body: how far the hips sink, the torso's lean forward and twist
     * rightward, each arm's turn (x forward and up, y rightward, z out to its side) and each leg's (x forward, z out).
     */
    private record Frame(float time, float drop, float lean, float twist, float rx, float ry, float rz, float lx,
                         float ly, float lz, float rLeg, float rLegOut, float lLeg, float lLegOut) {
        Frame lerp(Frame next, float k) {
            return new Frame(Mth.lerp(k, time, next.time), Mth.lerp(k, drop, next.drop), Mth.lerp(k, lean, next.lean),
                    Mth.lerp(k, twist, next.twist), Mth.lerp(k, rx, next.rx), Mth.lerp(k, ry, next.ry),
                    Mth.lerp(k, rz, next.rz), Mth.lerp(k, lx, next.lx), Mth.lerp(k, ly, next.ly),
                    Mth.lerp(k, lz, next.lz), Mth.lerp(k, rLeg, next.rLeg), Mth.lerp(k, rLegOut, next.rLegOut),
                    Mth.lerp(k, lLeg, next.lLeg), Mth.lerp(k, lLegOut, next.lLegOut));
        }
    }

    /** Sword Arts, moment by moment, with the blows of {@link Abilities#ARTS_BLOWS} landing at 9, 15, 24 and 37. */
    private static final Frame[] ARTS = {
            //        time  drop  lean   twist   right arm            left arm             right leg     left leg
            new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
            // The stance: sunk low, turned away, the hand across to the hilt at the left hip
            new Frame(4.0F, 1.9F, 0.35F, -0.6F, -0.75F, -0.95F, 0.0F, -0.25F, 0.15F, -0.1F, -0.55F, 0.1F, 0.5F, -0.1F),
            new Frame(7.0F, 2.5F, 0.45F, -0.85F, -0.55F, -1.15F, 0.0F, -0.2F, 0.2F, -0.1F, -0.65F, 0.12F, 0.6F, -0.1F),
            // The drawing cut, flung out to the right in a deep lunge, the other arm thrown back
            new Frame(9.0F, 4.3F, 0.3F, 0.8F, -1.55F, 1.35F, 0.0F, 0.65F, 0.0F, -0.55F, -0.92F, 0.05F, 0.78F, -0.05F),
            new Frame(11.5F, 4.1F, 0.3F, 0.85F, -1.5F, 1.45F, 0.0F, 0.6F, 0.0F, -0.6F, -0.9F, 0.05F, 0.75F, -0.05F),
            // Drawn down low to the right, the free hand up on guard
            new Frame(13.5F, 2.1F, 0.4F, 0.5F, -0.4F, 0.6F, 0.35F, -0.7F, 0.45F, 0.0F, -0.6F, 0.05F, 0.5F, -0.05F),
            // The rising cut, up high to the left, chest lifted
            new Frame(15.0F, 0.6F, -0.1F, -0.5F, -2.75F, -0.6F, 0.0F, 0.4F, 0.0F, -0.65F, -0.3F, 0.05F, 0.35F, -0.05F),
            new Frame(17.0F, 0.7F, -0.05F, -0.5F, -2.6F, -0.55F, 0.0F, 0.35F, 0.0F, -0.6F, -0.3F, 0.05F, 0.35F, -0.05F),
            // Arms out wide for the spin, one knee drawn up in the hop
            new Frame(20.0F, 0.6F, 0.15F, 0.3F, -0.2F, 0.0F, 1.45F, -0.2F, 0.0F, -1.2F, -0.3F, 0.05F, 0.3F, -0.05F),
            new Frame(24.0F, 0.0F, 0.25F, 0.0F, -0.1F, 0.0F, 1.5F, -0.1F, 0.0F, -1.3F, -0.85F, 0.05F, 0.2F, -0.05F),
            // Landed wide and low
            new Frame(27.0F, 1.4F, 0.3F, 0.1F, -0.4F, 0.2F, 1.2F, -0.3F, 0.0F, -0.9F, -0.1F, 0.35F, 0.1F, -0.35F),
            // The leap: both hands on the hilt, high over the head, knees tucked
            new Frame(29.5F, 0.0F, -0.25F, 0.0F, -2.9F, 0.3F, 0.0F, -2.9F, -0.3F, 0.0F, -1.1F, 0.05F, -0.6F, -0.05F),
            new Frame(34.0F, 0.0F, -0.4F, 0.0F, -3.1F, 0.3F, 0.0F, -3.1F, -0.3F, 0.0F, -1.2F, 0.05F, -0.7F, -0.05F),
            // Brought down
            new Frame(36.0F, 0.0F, 0.6F, 0.0F, -0.9F, 0.3F, 0.0F, -0.9F, -0.3F, 0.0F, -0.9F, 0.05F, 0.4F, -0.05F),
            // Down on one knee, the point low before them
            new Frame(38.0F, 7.2F, 0.55F, 0.0F, -0.55F, 0.28F, 0.0F, -0.55F, -0.28F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            new Frame(44.0F, 7.0F, 0.42F, 0.0F, -0.72F, 0.28F, 0.0F, -0.72F, -0.28F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            // Half risen, the blade flicked clean out to the side
            new Frame(47.0F, 3.4F, 0.2F, 0.35F, -0.9F, 1.1F, 0.6F, -0.2F, 0.0F, -0.1F, -0.8F, 0.05F, 0.6F, -0.05F),
            new Frame(49.0F, 3.0F, 0.2F, 0.35F, -0.85F, 1.15F, 0.6F, -0.2F, 0.0F, -0.1F, -0.75F, 0.05F, 0.55F, -0.05F),
            // Sheathed at the hip
            new Frame(52.0F, 1.2F, 0.15F, -0.4F, -0.6F, -1.0F, 0.0F, -0.3F, 0.3F, -0.1F, -0.35F, 0.05F, 0.3F, -0.05F),
            new Frame(56.0F, 0.3F, 0.05F, -0.1F, -0.3F, -0.2F, 0.0F, -0.05F, 0.05F, 0.0F, -0.1F, 0.0F, 0.1F, 0.0F),
    };

    /**
     * The Ground Slam, moment by moment, both hands on the hilt throughout: the leap at 6, the dive at 17, landing at
     * 20, the aftershock at 28 and the blade wrenched out at 34.
     */
    private static final Frame[] SLAM = {
            //        time   drop  lean   twist   right arm             left arm             right leg     left leg
            new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
            // Sunk deep, turned away, the blade dragged back along the ground on the right
            new Frame(4.0F, 3.2F, 0.5F, 0.75F, 0.55F, 0.3F, 0.25F, 0.25F, 0.85F, 0.35F, -0.6F, 0.15F, 0.6F, -0.15F),
            new Frame(5.5F, 3.6F, 0.55F, 0.8F, 0.6F, 0.3F, 0.25F, 0.3F, 0.9F, 0.35F, -0.65F, 0.15F, 0.65F, -0.15F),
            // Up: the blade swung forward and up with the spring of the legs
            new Frame(7.0F, 0.0F, -0.2F, 0.2F, -2.0F, -0.35F, 0.0F, -2.0F, 0.35F, 0.0F, 0.3F, 0.05F, 0.5F, -0.05F),
            // Raised high behind the head, knees drawn up
            new Frame(12.0F, 0.0F, -0.45F, 0.0F, -3.0F, -0.3F, 0.0F, -3.0F, 0.3F, 0.0F, -1.0F, 0.05F, -0.5F, -0.05F),
            new Frame(16.0F, 0.0F, -0.55F, 0.0F, -3.2F, -0.3F, 0.0F, -3.2F, 0.3F, 0.0F, -1.1F, 0.05F, -0.4F, -0.05F),
            // The dive, the blade coming over
            new Frame(18.0F, 0.0F, 0.35F, 0.0F, -2.4F, -0.35F, 0.0F, -2.4F, 0.35F, 0.0F, -0.2F, 0.05F, 0.2F, -0.05F),
            new Frame(19.5F, 0.0F, 0.6F, 0.0F, -1.2F, -0.4F, 0.0F, -1.2F, 0.4F, 0.0F, -0.6F, 0.05F, 0.4F, -0.05F),
            // Down on one knee, both hands on the hilt of the blade driven into the ground
            new Frame(20.5F, 7.2F, 0.6F, 0.0F, -0.35F, -0.4F, 0.0F, -0.35F, 0.4F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            new Frame(27.0F, 7.0F, 0.5F, 0.0F, -0.4F, -0.4F, 0.0F, -0.4F, 0.4F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            // Leaning on it as the ground goes up again
            new Frame(29.0F, 6.6F, 0.65F, 0.0F, -0.45F, -0.4F, 0.0F, -0.45F, 0.4F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            new Frame(32.0F, 6.4F, 0.4F, 0.0F, -0.45F, -0.4F, 0.0F, -0.45F, 0.4F, 0.0F, -1.2F, 0.05F, 1.2F, -0.05F),
            // Wrenched out and up
            new Frame(34.5F, 2.0F, -0.1F, -0.3F, -2.6F, -0.3F, 0.0F, -2.6F, 0.3F, 0.0F, -0.4F, 0.05F, 0.4F, -0.05F),
            // Laid back over the shoulder
            new Frame(40.0F, 0.6F, 0.0F, -0.15F, -1.9F, -0.7F, 0.0F, -0.15F, 0.1F, -0.05F, -0.1F, 0.05F, 0.1F, -0.05F),
            new Frame(46.0F, 0.4F, 0.0F, -0.1F, -1.85F, -0.7F, 0.0F, -0.1F, 0.0F, -0.05F, -0.05F, 0.0F, 0.05F, 0.0F),
            new Frame(50.0F, 0.0F, 0.0F, 0.0F, -0.4F, -0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
    };

    /**
     * Blade Bending, moment by moment: the palm striking the foe back at 3, the blades called at 4, one ring after another with a flick of the hand, the
     * sword raised to command them, and the fist closing till they burst at 44.
     */
    private static final Frame[] BENDING = {
            //        time   drop  lean   twist   right arm             left arm             right leg     left leg
            new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
            // The blade upright before the face, two fingers raised beside it
            new Frame(1.8F, 0.5F, 0.05F, -0.2F, -1.45F, -0.45F, 0.0F, -1.4F, 0.55F, 0.0F, -0.25F, 0.1F, 0.3F, -0.1F),
            // The palm struck out at the foe, throwing it back, the blade drawn back, a deep step in
            new Frame(3.2F, 1.8F, 0.25F, -0.7F, -0.4F, 0.3F, 0.3F, -1.65F, 0.0F, 0.0F, 0.55F, 0.1F, -0.6F, -0.1F),
            new Frame(6.0F, 1.2F, 0.1F, -0.55F, -0.4F, 0.3F, 0.3F, -1.6F, 0.05F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            // A flick for each ring called up
            new Frame(9.0F, 1.2F, 0.1F, -0.55F, -0.4F, 0.3F, 0.3F, -1.8F, 0.25F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            new Frame(12.0F, 1.2F, 0.1F, -0.55F, -0.4F, 0.3F, 0.3F, -1.5F, -0.15F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            new Frame(15.0F, 1.2F, 0.1F, -0.55F, -0.4F, 0.3F, 0.3F, -1.8F, 0.25F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            new Frame(18.0F, 1.2F, 0.1F, -0.55F, -0.4F, 0.3F, 0.3F, -1.6F, 0.0F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            // The blade raised high to command them
            new Frame(24.0F, 1.0F, -0.1F, -0.3F, -2.85F, 0.1F, 0.0F, -1.6F, 0.0F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            new Frame(34.0F, 1.1F, -0.1F, -0.3F, -2.9F, 0.1F, 0.0F, -1.55F, 0.05F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            // The hand drawn in, closing, leaning back on it
            new Frame(43.0F, 1.6F, -0.2F, -0.35F, -2.95F, 0.1F, 0.0F, -0.9F, 0.8F, 0.0F, 0.5F, 0.1F, -0.5F, -0.1F),
            // Crushed: the fist torn down, the blade swept down with it
            new Frame(44.5F, 2.2F, 0.35F, 0.1F, -0.6F, 0.4F, 0.3F, 0.2F, 0.0F, -0.6F, 0.55F, 0.1F, -0.55F, -0.1F),
            new Frame(48.0F, 0.6F, 0.1F, 0.0F, -0.4F, 0.1F, 0.1F, 0.0F, 0.0F, -0.2F, 0.1F, 0.0F, -0.1F, 0.0F),
    };

    /**
     * Returning Blade, moment by moment: the arm drawn back, the whole body turned into the throw at 6, the empty hand
     * held out after it, and the blade caught and flourished out to the side as it comes back.
     */
    private static final Frame[] THROW = {
            //        time  drop  lean   twist   right arm             left arm             right leg     left leg
            new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
            // Drawn back, turned away, the other hand pointing the way
            new Frame(3.5F, 1.4F, -0.1F, 0.75F, 0.7F, 0.2F, 0.9F, -1.55F, 0.35F, 0.0F, 0.45F, 0.1F, -0.45F, -0.1F),
            new Frame(5.0F, 1.7F, -0.12F, 0.85F, 0.8F, 0.25F, 1.0F, -1.6F, 0.35F, 0.0F, 0.5F, 0.1F, -0.5F, -0.1F),
            // Hurled: the arm flung across, the body turned through after it, a long step in
            new Frame(6.5F, 2.0F, 0.4F, -0.75F, -1.65F, -0.7F, 0.0F, 0.55F, 0.0F, -0.35F, -0.35F, 0.1F, 0.6F, -0.1F),
            new Frame(9.0F, 1.8F, 0.35F, -0.7F, -1.45F, -0.8F, 0.0F, 0.5F, 0.0F, -0.35F, -0.3F, 0.1F, 0.55F, -0.1F),
            // The open hand held out after it, calling it back
            new Frame(14.0F, 0.9F, 0.1F, -0.1F, -1.5F, 0.1F, 0.0F, -0.3F, 0.0F, -0.2F, -0.2F, 0.08F, 0.25F, -0.08F),
            new Frame(26.0F, 1.0F, 0.12F, -0.12F, -1.55F, 0.12F, 0.0F, -0.35F, 0.0F, -0.2F, -0.2F, 0.08F, 0.25F, -0.08F),
            // Caught
            new Frame(29.0F, 1.6F, -0.05F, 0.1F, -1.75F, 0.2F, 0.0F, -0.4F, 0.0F, -0.2F, -0.25F, 0.08F, 0.3F, -0.08F),
            // Flourished out to the side
            new Frame(31.5F, 1.4F, 0.1F, 0.35F, -0.6F, 0.9F, 0.5F, -0.2F, 0.0F, -0.15F, -0.2F, 0.05F, 0.2F, -0.05F),
            new Frame(36.0F, 0.2F, 0.0F, 0.0F, -0.35F, 0.1F, 0.05F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
    };

    /** The Riposte's guard: sunk low, the blade held level before the face, the free hand flat on its back. */
    private static final Frame[] GUARD = {
            //        time  drop  lean   twist   right arm             left arm             right leg     left leg
            new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F),
            new Frame(3.0F, 2.6F, 0.15F, -0.3F, -1.6F, -0.95F, 0.0F, -1.45F, 0.55F, 0.0F, 0.45F, 0.2F, -0.45F, -0.2F),
            new Frame(23.0F, 2.8F, 0.18F, -0.32F, -1.62F, -0.95F, 0.0F, -1.45F, 0.55F, 0.0F, 0.45F, 0.2F, -0.45F, -0.2F),
            new Frame(26.0F, 0.4F, 0.05F, -0.05F, -0.4F, -0.1F, 0.0F, -0.1F, 0.05F, 0.0F, 0.05F, 0.0F, -0.05F, 0.0F),
    };

    /**
     * The counter struck from the guard: jolted back by the blow turned at 0, crouched behind the attacker at 4, cuts
     * at 7, 11 and 15, the leap at 20, cut down at 27, down on one knee, and sheathed at 38.
     */
    private static final Frame[] COUNTER = {
            //        time  drop  lean   twist   right arm             left arm             right leg     left leg
            new Frame(0.0F, 2.6F, 0.15F, -0.3F, -1.6F, -0.95F, 0.0F, -1.45F, 0.55F, 0.0F, 0.45F, 0.2F, -0.45F, -0.2F),
            // The blow turned: the blade knocked up, leaning back from it
            new Frame(1.5F, 2.0F, -0.2F, -0.1F, -2.3F, -0.7F, 0.0F, -0.3F, 0.3F, -0.4F, 0.55F, 0.2F, -0.3F, -0.2F),
            // Crouched low behind the attacker, the blade held back low to strike
            new Frame(4.5F, 3.4F, 0.5F, 0.7F, 0.4F, 0.6F, 0.6F, -0.6F, 0.4F, 0.0F, -0.6F, 0.12F, 0.55F, -0.12F),
            new Frame(6.0F, 3.6F, 0.5F, 0.8F, 0.45F, 0.65F, 0.65F, -0.6F, 0.4F, 0.0F, -0.65F, 0.12F, 0.6F, -0.12F),
            // Across
            new Frame(7.5F, 3.6F, 0.3F, -0.8F, -1.55F, -1.2F, 0.0F, 0.6F, 0.0F, -0.5F, -0.8F, 0.05F, 0.7F, -0.05F),
            new Frame(9.5F, 3.2F, 0.3F, -0.85F, -1.5F, -1.3F, 0.0F, 0.6F, 0.0F, -0.55F, -0.8F, 0.05F, 0.7F, -0.05F),
            // And back
            new Frame(11.5F, 3.0F, 0.3F, 0.85F, -1.5F, 1.35F, 0.0F, 0.55F, 0.0F, -0.5F, -0.75F, 0.05F, 0.65F, -0.05F),
            new Frame(13.5F, 2.2F, 0.4F, 0.5F, -0.4F, 0.6F, 0.35F, -0.7F, 0.45F, 0.0F, -0.6F, 0.05F, 0.5F, -0.05F),
            // Rising, throwing it up
            new Frame(15.5F, 0.6F, -0.1F, -0.5F, -2.75F, -0.6F, 0.0F, 0.4F, 0.0F, -0.65F, -0.3F, 0.05F, 0.35F, -0.05F),
            new Frame(18.0F, 1.2F, 0.0F, -0.3F, -2.5F, -0.5F, 0.0F, 0.3F, 0.0F, -0.6F, -0.3F, 0.05F, 0.4F, -0.05F),
            // Up after it, both hands high, knees tucked
            new Frame(21.0F, 0.0F, -0.25F, 0.0F, -2.9F, 0.3F, 0.0F, -2.9F, -0.3F, 0.0F, -1.1F, 0.05F, -0.6F, -0.05F),
            new Frame(26.0F, 0.0F, -0.4F, 0.0F, -3.1F, 0.3F, 0.0F, -3.1F, -0.3F, 0.0F, -1.2F, 0.05F, -0.7F, -0.05F),
            // Cut down
            new Frame(27.5F, 0.0F, 0.6F, 0.0F, -0.9F, 0.3F, 0.0F, -0.9F, -0.3F, 0.0F, -0.9F, 0.05F, 0.4F, -0.05F),
            new Frame(30.0F, 7.2F, 0.55F, 0.0F, -0.55F, 0.28F, 0.0F, -0.55F, -0.28F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            new Frame(34.0F, 7.0F, 0.42F, 0.0F, -0.72F, 0.28F, 0.0F, -0.72F, -0.28F, 0.0F, -1.25F, 0.05F, 1.25F, -0.05F),
            // Risen, the blade flicked clean and sheathed
            new Frame(36.0F, 3.0F, 0.2F, 0.35F, -0.85F, 1.15F, 0.6F, -0.2F, 0.0F, -0.1F, -0.75F, 0.05F, 0.55F, -0.05F),
            new Frame(38.0F, 1.2F, 0.15F, -0.4F, -0.6F, -1.0F, 0.0F, -0.3F, 0.3F, -0.1F, -0.35F, 0.05F, 0.3F, -0.05F),
            new Frame(44.0F, 0.2F, 0.05F, -0.1F, -0.3F, -0.2F, 0.0F, -0.05F, 0.05F, 0.0F, -0.1F, 0.0F, 0.1F, 0.0F),
    };

    /**
     * Thousand Cuts: the hand to the hilt, sunk low, then each of its eight cuts struck from the far side of a foe,
     * one way and the other, and at the end back where it began, the blade held low, slowly drawn in and sheathed.
     */
    private static final Frame[] CUTS = cuts();

    private static Frame[] cuts() {
        java.util.List<Frame> frames = new java.util.ArrayList<>();
        frames.add(new Frame(0.0F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        frames.add(new Frame(4.0F, 2.2F, 0.4F, -0.7F, -0.7F, -1.0F, 0.0F, -0.25F, 0.2F, -0.1F, -0.6F, 0.1F, 0.55F, -0.1F));
        frames.add(new Frame(7.0F, 3.0F, 0.5F, -0.9F, -0.55F, -1.15F, 0.0F, -0.2F, 0.2F, -0.1F, -0.7F, 0.12F, 0.65F, -0.1F));
        for (int n = 0; n < Techniques.CUTS; n++) {
            float at = Techniques.CUTS_FROM + n * Techniques.CUTS_STEP;
            float side = n % 2 == 0 ? 1.0F : -1.0F;
            // Struck through: the blade flung out the far side, low in a long lunge
            frames.add(new Frame(at + 0.4F, 3.8F, 0.35F, 0.8F * side, -1.5F, 1.35F * side, 0.0F, 0.6F, 0.0F,
                    -0.55F, -0.9F, 0.05F, 0.78F, -0.05F));
            // Drawn back across for the next
            frames.add(new Frame(at + Techniques.CUTS_STEP - 1.0F, 3.0F, 0.45F, -0.6F * side, -0.6F, -0.9F * side,
                    0.0F, -0.4F, 0.3F, -0.1F, -0.7F, 0.1F, 0.6F, -0.1F));
        }
        float end = Techniques.CUTS_END;
        // Standing back where they began, the blade held low out to the side
        frames.add(new Frame(end + 1.0F, 0.8F, 0.05F, 0.3F, -0.3F, 0.9F, 0.5F, -0.1F, 0.0F, -0.1F, -0.1F, 0.05F,
                0.1F, -0.05F));
        frames.add(new Frame(Techniques.CUTS_SHEATHE - 2.0F, 1.0F, 0.1F, 0.0F, -0.7F, -0.5F, 0.2F, -0.3F, 0.3F, -0.1F,
                -0.15F, 0.05F, 0.15F, -0.05F));
        // Sheathed, with a click
        frames.add(new Frame(Techniques.CUTS_SHEATHE, 1.4F, 0.15F, -0.4F, -0.6F, -1.0F, 0.0F, -0.3F, 0.3F, -0.1F,
                -0.35F, 0.05F, 0.3F, -0.05F));
        frames.add(new Frame(Techniques.CUTS_SHEATHE + 8.0F, 0.2F, 0.05F, -0.1F, -0.3F, -0.2F, 0.0F, -0.05F, 0.05F,
                0.0F, -0.1F, 0.0F, 0.1F, 0.0F));
        return frames.toArray(new Frame[0]);
    }

    /**
     * Where in the Ground Slam a player is, for posing and filming it: the landing comes when it comes, so the moves
     * after it are timed from when it did, and the dive held till then.
     */
    public static float slamTime(int player, Abilities.Cast cast, float t) {
        if (t < Abilities.SLAM_DIVE) {
            return t;
        }
        Abilities.Impact hit = Abilities.IMPACTS.get(player);
        if (hit != null && hit.time() >= cast.start) {
            return Abilities.SLAM_HIT + t - (hit.time() - cast.start);
        }
        return Math.min(t, Abilities.SLAM_HIT - 0.5F);
    }

    /** A move's body at a moment, eased from one frame to the next. */
    private static Frame form(Frame[] frames, float t) {
        if (t <= frames[0].time) {
            return frames[0];
        }
        for (int i = 1; i < frames.length; i++) {
            if (t < frames[i].time) {
                Frame from = frames[i - 1];
                return from.lerp(frames[i], ease((t - from.time) / (frames[i].time - from.time)));
            }
        }
        return frames[frames.length - 1];
    }

    /** The whole body set to a frame, the feet kept on the ground as the hips sink. */
    private static void rig(PlayerModel<?> model, Frame f, float weight) {
        float lean = f.lean * weight;
        float twist = f.twist * weight;
        float hips = 12.0F + f.drop * weight;
        // The torso hangs from the shoulders: leaning it carries the shoulders forward over the hips
        float bodyY = hips - 12.0F * Mth.cos(lean);
        float bodyZ = -12.0F * Mth.sin(lean);
        model.body.setPos(0.0F, bodyY, bodyZ);
        model.body.xRot = lean;
        model.body.yRot = twist;
        model.body.zRot = 0.0F;
        model.head.setPos(0.0F, bodyY, bodyZ);
        shoulder(model.rightArm, -5.0F, bodyY, bodyZ, lean, twist);
        shoulder(model.leftArm, 5.0F, bodyY, bodyZ, lean, twist);
        turn(model.rightArm, weight, f.rx, f.ry, f.rz);
        turn(model.leftArm, weight, f.lx, f.ly, f.lz);
        model.rightArm.xRot += lean * 0.5F;
        model.leftArm.xRot += lean * 0.5F;
        model.rightArm.yRot += twist;
        model.leftArm.yRot += twist;
        model.rightLeg.setPos(-1.9F, hips, 0.0F);
        model.leftLeg.setPos(1.9F, hips, 0.0F);
        turn(model.rightLeg, weight, f.rLeg, 0.0F, f.rLegOut);
        turn(model.leftLeg, weight, f.lLeg, 0.0F, f.lLegOut);
    }

    /** Puts an arm's pivot at its shoulder, carried with the torso as it leans and twists. */
    private static void shoulder(ModelPart arm, float side, float bodyY, float bodyZ, float lean, float twist) {
        float y = 2.0F * Mth.cos(lean);
        float z = 2.0F * Mth.sin(lean);
        arm.setPos(side * Mth.cos(twist) + z * Mth.sin(twist), bodyY + y,
                bodyZ - side * Mth.sin(twist) + z * Mth.cos(twist));
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    private static void turn(ModelPart part, float weight, float x, float y, float z) {
        part.xRot = Mth.lerp(weight, part.xRot, x);
        part.yRot = Mth.lerp(weight, part.yRot, y);
        part.zRot = Mth.lerp(weight, part.zRot, z);
    }
}
