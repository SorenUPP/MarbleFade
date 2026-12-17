package com.example.marblefadegolem.glacier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a golem has walked lately: the air blocks just above the ground it left, each remembered for a while.
 * It lives only in memory, on the golem. Nothing is ever placed in, or removed from, the world: frost and flame
 * are drawn as particles, and the flame also withers whoever stands in it.
 */
final class TrailZones {
    /** A golem never remembers more than this, however long it runs. */
    private static final int MAX_ZONES = 256;

    private final Map<BlockPos, Long> expiry = new HashMap<>();
    private final int lifetime;

    TrailZones(int lifetime) {
        this.lifetime = lifetime;
    }

    /** Remembers the air above each of these ground blocks, for the lifetime from now. */
    void addAll(Iterable<BlockPos> ground, long now) {
        for (BlockPos pos : ground) {
            BlockPos above = pos.above();
            if (this.expiry.size() < MAX_ZONES || this.expiry.containsKey(above)) {
                this.expiry.put(above, now + this.lifetime);
            }
        }
    }

    void prune(long now) {
        this.expiry.values().removeIf(until -> until <= now);
    }

    boolean isEmpty() {
        return this.expiry.isEmpty();
    }

    Iterable<BlockPos> positions() {
        return this.expiry.keySet();
    }

    /** The box round every remembered block. */
    AABB bounds() {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : this.expiry.keySet()) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    /** Whether the box is inside any remembered block. */
    boolean touches(AABB box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX - 1.0E-7); x++) {
            for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY - 1.0E-7); y++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ - 1.0E-7); z++) {
                    if (this.expiry.containsKey(pos.set(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The ground blocks an entity standing in the given box is over. */
    static Set<BlockPos> under(AABB feet) {
        Set<BlockPos> blocks = new HashSet<>();
        int y = Mth.floor(feet.minY - 0.2);
        for (int x = Mth.floor(feet.minX); x <= Mth.floor(feet.maxX); x++) {
            for (int z = Mth.floor(feet.minZ); z <= Mth.floor(feet.maxZ); z++) {
                blocks.add(new BlockPos(x, y, z));
            }
        }
        return blocks;
    }

    /** Changes whenever the ground under the box changes, so callers can skip work on ticks where it hasn't. */
    static int footprintKey(AABB feet) {
        int key = Mth.floor(feet.minY - 0.2);
        key = key * 31 + Mth.floor(feet.minX);
        key = key * 31 + Mth.floor(feet.maxX);
        key = key * 31 + Mth.floor(feet.minZ);
        return key * 31 + Mth.floor(feet.maxZ);
    }

    /** Ground blocks on a ring round a centre. */
    static List<BlockPos> ring(Vec3 centre, double radius, int points) {
        List<BlockPos> ring = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            ring.add(BlockPos.containing(centre.x + Math.cos(angle) * radius, centre.y - 0.2,
                    centre.z + Math.sin(angle) * radius));
        }
        return ring;
    }
}
