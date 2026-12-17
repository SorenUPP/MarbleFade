package com.example.marblefadegolem.glacier.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import static com.example.marblefadegolem.glacier.entity.BarrageFormation.*;

/** What both golem bosses share with the client: timings, synced data and the getters that read it. */
public abstract class GolemState extends Monster {
    /**
     * The Glacier's health as the fight counts it, see MarbleFadeGolem for Ember's. Vanilla stops the max health
     * attribute at 1024 and the attribute is shared by every entity, so the boss carries ATTRIBUTE_HEALTH and
     * its incoming damage is scaled by HEALTH_SCALE to make up the difference.
     */
    public static final double MAX_HEALTH = 1500.0;

    /** What the max health attribute holds for the Glacier and MarbleFade: vanilla's own cap. */
    static final double ATTRIBUTE_HEALTH = 1024.0;

    /** Damage taken by the Glacier and MarbleFade is multiplied by this, so they last as long as MAX_HEALTH. */
    static final float HEALTH_SCALE = (float) (ATTRIBUTE_HEALTH / MAX_HEALTH);

    /** Slam timing in ticks: arms rise, hit the ground at SLAM_IMPACT_TICK, then recover. */
    public static final int SLAM_RAISE_TICKS = 12;
    public static final int SLAM_IMPACT_TICK = 15;
    public static final int SLAM_LENGTH = 30;

    /** From the start of one slam to the next. */
    static final int SLAM_COOLDOWN = 40;

    /** The fused golem's leap: sprint back, jump at the crowd, slam on landing. */
    public static final int LEAP_NONE = 0;
    public static final int LEAP_SPRINT = 1;
    public static final int LEAP_AIR = 2;
    static final int HUNT_ATTACKS = 3;

    /**
     * MarbleFade's spear barrage: stutter on the ground, jump, hang there charging, then rain them down one by one.
     * All in ticks from the start of the move.
     */
    public static final int BARRAGE_JUMP = 30;

    /** At the top of the jump. */
    public static final int BARRAGE_CHARGE = 46;

    /** After five seconds of charging. */
    public static final int BARRAGE_THROW = 146;
    public static final int BARRAGE_SPEARS = 24;

    /** Between spears. */
    public static final int BARRAGE_INTERVAL = 2;

    /** Ticks into the move, 0 when not in it. */
    static final EntityDataAccessor<Integer> DATA_BARRAGE =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    static final EntityDataAccessor<Float> DATA_BARRAGE_PITCH =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.FLOAT);

    /**
     * MarbleFade's dash, arms flung open: after a leap slam at someone the slam missed, and to close on
     * whoever it is hunting when they are a long way off.
     */
    static final double DASH_RANGE = 20.0;

    /** Blocks a tick. */
    static final double DASH_SPEED = 1.5;

    static final EntityDataAccessor<Boolean> DATA_DASH =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.BOOLEAN);

    /**
     * Glacier's double stomp, only before the fusion: a leg drawn up and stamped down, a dash to its target
     * and a second, quicker stomp.
     *
     * Ticks from drawing the leg up to the first stomp landing.
     */
    public static final int STOMP_IMPACT = 24;

    /** 10 seconds. */
    static final int STOMP_COOLDOWN = 200;

    /** Ticks into the stomp, 0 when not stomping. */
    static final EntityDataAccessor<Integer> DATA_STOMP =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    public static final int MORTAR_SPEARS = 5;

    static final EntityDataAccessor<Boolean> DATA_RUNNING =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.BOOLEAN);

    static final byte LEAP_LAND_EVENT = 104;

    /** From touching down to the fists hitting the ground. */
    public static final int LEAP_SWING_TICKS = 6;

    /**
     * The shows in the manner of the dying ender dragon: turning into the fusion, and the fusion's death.
     */
    public static final int TRANSFORM_TICKS = 100;
    public static final int DEATH_SHOW_TICKS = 140;

    /** Ticks into the change, 0 when not changing. */
    static final EntityDataAccessor<Integer> DATA_TRANSFORM =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    static final EntityDataAccessor<Integer> DATA_LEAP =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    /** Tags on the boss bar name that tell the client which themed bar to draw. */
    public static final String ICE_BAR = "marblefadegolem:ice_bar";
    public static final String LAVA_BAR = "marblefadegolem:lava_bar";
    public static final String RAGE_BAR = "marblefadegolem:rage_bar";

    /** Glacier's last stand. Synced so the client can change its model and add the flames. */
    static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.BOOLEAN);

    /** Glacier's arm swipe, its attack on anyone it hasn't tethered. */
    public static final int SWIPE_RAISE_TICKS = 6;

    /** The arm has crossed the body. */
    public static final int SWIPE_END_TICK = 10;
    public static final int SWIPE_LENGTH = 16;

    /**
     * Ember's ranged attack.
     *
     * 3.5 seconds of charging.
     */
    public static final int CAST_THROW_TICK = 70;
    public static final int CAST_LENGTH = 80;
    static final double CAST_RANGE = 24.0;
    static final byte CAST_EVENT = 102;
    static final double GUARD_SEARCH = 48.0;

    static final EntityDataAccessor<Integer> DATA_SPEARS =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    /** Entity id of the gaze target, 0 when not gazing. Synced so the client can draw the beam. */
    static final EntityDataAccessor<Integer> DATA_GAZE_TARGET =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.INT);

    /** Where the slam lands, relative to the golem. Synced so the client can draw the ice spikes. */
    static final EntityDataAccessor<Vector3f> DATA_SLAM_OFFSET =
            SynchedEntityData.defineId(GolemState.class, EntityDataSerializers.VECTOR3);

    protected GolemState(EntityType<? extends GolemState> type, Level level) {
        super(type, level);
    }

    /** Goals live in their own classes, so they write synced data through here. */
    <T> void setSynced(EntityDataAccessor<T> accessor, T value) {
        this.entityData.set(accessor, value);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_GAZE_TARGET, 0);
        builder.define(DATA_SPEARS, 1);
        builder.define(DATA_ENRAGED, false);
        builder.define(DATA_LEAP, LEAP_NONE);
        builder.define(DATA_TRANSFORM, 0);
        builder.define(DATA_RUNNING, false);
        builder.define(DATA_BARRAGE, 0);
        builder.define(DATA_DASH, false);
        builder.define(DATA_STOMP, 0);
        builder.define(DATA_BARRAGE_PITCH, 45.0F);
        builder.define(DATA_SLAM_OFFSET, new Vector3f());
    }

    /** How many spears are being charged. */
    public int getSpearCount() {
        return this.entityData.get(DATA_SPEARS);
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }

    public int getTransformTicks() {
        return this.entityData.get(DATA_TRANSFORM);
    }

    /** How far through the transformation or death show, 0 to 1, or 0 when in neither. */
    public float getShowProgress(float partialTick) {
        if (this.deathTime > 0 && this.isEnraged()) {
            return Math.min(1.0F, (this.deathTime + partialTick) / DEATH_SHOW_TICKS);
        }
        int ticks = this.getTransformTicks();
        return ticks == 0 ? 0.0F : Math.min(1.0F, (ticks + partialTick) / TRANSFORM_TICKS);
    }

    public boolean isRunning() {
        return this.entityData.get(DATA_RUNNING);
    }

    public int getBarrageTick() {
        return this.entityData.get(DATA_BARRAGE);
    }

    /** How many of the barrage's spears have left, at this point of the move. */
    public static int spearsThrown(int tick) {
        return tick < BARRAGE_THROW ? 0 : Math.min(BARRAGE_SPEARS, (tick - BARRAGE_THROW) / BARRAGE_INTERVAL + 1);
    }

    /** How steeply the charging star of spears is tipped down at its target, in degrees. */
    public float getBarragePitch() {
        return this.entityData.get(DATA_BARRAGE_PITCH);
    }

    /** How far the barrage has charged, 0 to 1; 0 when not charging. */
    public float getBarrageCharge(float partialTick) {
        int tick = this.getBarrageTick();
        return tick < BARRAGE_CHARGE || tick >= BARRAGE_THROW ? 0.0F
                : (tick + partialTick - BARRAGE_CHARGE) / (BARRAGE_THROW - BARRAGE_CHARGE);
    }

    public boolean isDashing() {
        return this.entityData.get(DATA_DASH);
    }

    public int getStompTick() {
        return this.entityData.get(DATA_STOMP);
    }

    @Nullable
    public LivingEntity getGazeTarget() {
        int id = this.entityData.get(DATA_GAZE_TARGET);
        return id != 0 && this.level().getEntity(id) instanceof LivingEntity living ? living : null;
    }

    /** Where the slam lands, relative to the golem. */
    public Vector3f getSlamOffset() {
        return this.entityData.get(DATA_SLAM_OFFSET);
    }

    public int getLeapPhase() {
        return this.entityData.get(DATA_LEAP);
    }

    /** Where each of the sky-bound spears is held, relative to the feet. */
    public static Vec3 mortarOffset(float bodyYaw, int index) {
        double across = index - (MORTAR_SPEARS - 1) / 2.0;
        Vec3 right = Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F);
        return right.scale(across * 0.75).add(0.0, 3.6 - Math.abs(across) * 0.2, 0.0);
    }

    /** Which way it points: up, leaning a little forward and fanned out. */
    public static Vec3 mortarAim(float bodyYaw, int index) {
        double across = index - (MORTAR_SPEARS - 1) / 2.0;
        return Vec3.directionFromRotation(0.0F, bodyYaw).scale(0.15)
                .add(Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F).scale(across * 0.14))
                .add(0.0, 1.0, 0.0).normalize();
    }

    /**
     * Where each spear is held, relative to the feet of a golem facing this way. The first is in the right
     * hand, over the shoulder, and the rest hang in a row above the head.
     */
    public static Vec3 spearOffset(float bodyYaw, int index) {
        Vec3 ahead = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = Vec3.directionFromRotation(0.0F, bodyYaw + 90.0F);
        return ahead.scale(0.4).add(right.scale(0.9 - 0.45 * index)).add(0.0, index == 0 ? 2.95 : 4.0, 0.0);
    }
}
