package space.controlnet.ae2federation.quantum;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.power.CableCrossSection;

/**
 * The formed, loaded Quantum Cubes of a server by pair id. A pair links when exactly two cubes of one id are loaded and
 * they are the same size; a pair id of 0 is no pair. Each bound cube also names where its partner was bound, so a
 * copied cube (creative pick-block, {@code /clone}) cannot break the pair it copies, and a cube whose partner was
 * bound elsewhere while it was unloaded is found out once both are loaded ({@link #copy}, {@link #partnerRebound}).
 */
public final class QuantumPairIndex {
    /**
     * A formed cube: its dimension, lowest block, the square it takes, its pair id, and where its partner's lowest
     * block was when the pair was bound (null when unknown or not bound).
     */
    public record Cube(String dimension, BlockPos min, CableCrossSection section, long pairId, @Nullable Key boundTo) {
        public Cube {
            Objects.requireNonNull(dimension);
            min = min.immutable();
            Objects.requireNonNull(section);
        }

        public Cube(String dimension, BlockPos min, CableCrossSection section, long pairId) {
            this(dimension, min, section, pairId, null);
        }

        Key key() {
            return new Key(dimension, min);
        }

        /**
         * Whether this cube was bound to {@code other}: the place it names lies in that cube, not only at its lowest
         * block, which moves when the cube is built out to a larger one.
         */
        boolean names(Cube other) {
            if (boundTo == null || !boundTo.dimension().equals(other.dimension())) return false;
            var last = QuantumCubeShape.edge(other.section()) - 1;
            return BoundingBox.fromCorners(other.min(), other.min().offset(last, last, last)).isInside(boundTo.min());
        }
    }

    /** Where a cube is: its dimension and lowest block. */
    public record Key(String dimension, BlockPos min) {
        public Key {
            Objects.requireNonNull(dimension);
            min = min.immutable();
        }
    }

    /** What a cube's link is doing; {@code partner} is set while linked. */
    public record Status(Kind kind, @Nullable Cube partner) {
        public enum Kind { LINKED, NOT_BOUND, PARTNER_NOT_LOADED, WRONG_SIZE, MORE_THAN_TWO }
    }

    private final Map<Key, Cube> cubes = new HashMap<>();
    private final Map<Long, List<Cube>> pairs = new HashMap<>();

    /** Adds or replaces the cube at its place; returns the pair ids whose links may have changed. */
    public Set<Long> put(Cube cube) {
        var previous = cubes.put(cube.key(), cube);
        if (cube.equals(previous)) return Set.of();
        var changed = new LinkedHashSet<Long>();
        if (previous != null) detach(previous, changed);
        if (cube.pairId() != 0) {
            pairs.computeIfAbsent(cube.pairId(), ignored -> new ArrayList<>()).add(cube);
            changed.add(cube.pairId());
        }
        // A cube bound to this place may have just lost its pair here.
        for (var other : cubes.values()) {
            if (other.pairId() != 0 && cube.key().equals(other.boundTo())) changed.add(other.pairId());
        }
        return changed;
    }

    /** Removes the cube at a place; returns the pair ids whose links may have changed. */
    public Set<Long> remove(String dimension, BlockPos min) {
        var previous = cubes.remove(new Key(dimension, min));
        if (previous == null) return Set.of();
        var changed = new LinkedHashSet<Long>();
        detach(previous, changed);
        return changed;
    }

    /** Removes every cube of a dimension that unloads; returns the pair ids whose links may have changed. */
    public Set<Long> removeDimension(String dimension) {
        var changed = new LinkedHashSet<Long>();
        for (var key : List.copyOf(cubes.keySet())) {
            if (key.dimension().equals(dimension)) changed.addAll(remove(key.dimension(), key.min()));
        }
        return changed;
    }

    private void detach(Cube cube, Set<Long> changed) {
        if (cube.pairId() == 0) return;
        var members = pairs.get(cube.pairId());
        members.remove(cube);
        if (members.isEmpty()) pairs.remove(cube.pairId());
        changed.add(cube.pairId());
    }

    /** The cube at a place, if formed and loaded. */
    public @Nullable Cube at(String dimension, BlockPos min) {
        return cubes.get(new Key(dimension, min));
    }

    /** The loaded cubes of one pair id. */
    public List<Cube> members(long pairId) {
        return List.copyOf(pairs.getOrDefault(pairId, List.of()));
    }

    /** What the cube's link is doing. */
    public Status status(Cube cube) {
        if (cube.pairId() == 0) return new Status(Status.Kind.NOT_BOUND, null);
        var members = pairs.getOrDefault(cube.pairId(), List.of());
        Cube partner = null;
        if (members.size() > 2) {
            // A copy joined the pair; the two cubes bound to each other still link.
            partner = mutualPartner(cube, members);
            if (partner == null) return new Status(Status.Kind.MORE_THAN_TWO, null);
        } else {
            for (var member : members) {
                if (!member.key().equals(cube.key())) partner = member;
            }
            // Two cubes that each name where their partner was bound are a pair only if they name each other: a copy
            // made while the partner was unloaded names that partner, not the cube it copies.
            if (partner != null && cube.boundTo() != null && partner.boundTo() != null
                    && mutualPartner(cube, members) == null) {
                partner = null;
            }
        }
        if (partner == null) return new Status(Status.Kind.PARTNER_NOT_LOADED, null);
        if (partner.section() != cube.section()) return new Status(Status.Kind.WRONG_SIZE, null);
        return new Status(Status.Kind.LINKED, partner);
    }

    /**
     * Whether the cube at the place its partner was bound is loaded and holds another pair id: it was bound elsewhere
     * or cleared while this one was unloaded. The index may lag a fresh bind until that cube reports again, so the
     * caller confirms with the block itself.
     */
    public boolean partnerRebound(Cube cube) {
        if (cube.pairId() == 0 || cube.boundTo() == null) return false;
        var there = cubes.get(cube.boundTo());
        return there != null && there.pairId() != cube.pairId();
    }

    /** Whether the cube is one of more than two cubes of its pair while two others are bound to each other. */
    public boolean copy(Cube cube) {
        if (cube.pairId() == 0) return false;
        var members = pairs.getOrDefault(cube.pairId(), List.of());
        if (members.size() <= 2 || mutualPartner(cube, members) != null) return false;
        for (var member : members) {
            var partner = member.key().equals(cube.key()) ? null : mutualPartner(member, members);
            if (partner != null && !partner.key().equals(cube.key())) return true;
        }
        return false;
    }

    /** The member bound to {@code cube} where {@code cube} is bound to it, or null. */
    private static @Nullable Cube mutualPartner(Cube cube, List<Cube> members) {
        for (var member : members) {
            if (!member.key().equals(cube.key()) && cube.names(member) && member.names(cube)) return member;
        }
        return null;
    }

    public void clear() {
        cubes.clear();
        pairs.clear();
    }
}
