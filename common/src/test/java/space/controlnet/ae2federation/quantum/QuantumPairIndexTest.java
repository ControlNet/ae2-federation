package space.controlnet.ae2federation.quantum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import space.controlnet.ae2federation.power.CableCrossSection;
import space.controlnet.ae2federation.quantum.QuantumPairIndex.Cube;
import space.controlnet.ae2federation.quantum.QuantumPairIndex.Status;

/** Two loaded cubes of one pair id and one size link; anything else leaves each cube with a reason. */
final class QuantumPairIndexTest {
    private static Cube cube(String dimension, int x, CableCrossSection section, long pairId) {
        return new Cube(dimension, new BlockPos(x, 64, 0), section, pairId);
    }

    private static Cube bound(int x, long pairId, int partnerX) {
        return new Cube("minecraft:overworld", new BlockPos(x, 64, 0), CableCrossSection.ONE_BY_ONE, pairId,
                new QuantumPairIndex.Key("minecraft:overworld", new BlockPos(partnerX, 64, 0)));
    }

    @Test
    void aCopyDoesNotLinkToItsOriginalWhileThePartnerIsUnloaded() {
        var index = new QuantumPairIndex();
        // A at 0 is bound to B at 10, which is not loaded; D at 20 is a copy of A, so it names B too.
        var original = bound(0, 5, 10);
        var copy = bound(20, 5, 10);
        index.put(original);
        index.put(copy);
        assertEquals(Status.Kind.PARTNER_NOT_LOADED, index.status(original).kind());
        assertEquals(Status.Kind.PARTNER_NOT_LOADED, index.status(copy).kind());
    }

    @Test
    void aCopyDoesNotLinkToThePartnerWhileItsOriginalIsUnloaded() {
        var index = new QuantumPairIndex();
        // A at 0 is not loaded; D at 20 is a copy of A, so it names B at 10, while B names A.
        var copy = bound(20, 5, 10);
        var partner = bound(10, 5, 0);
        index.put(copy);
        index.put(partner);
        assertEquals(Status.Kind.PARTNER_NOT_LOADED, index.status(copy).kind());
        assertEquals(Status.Kind.PARTNER_NOT_LOADED, index.status(partner).kind());
    }

    @Test
    void aPairEnlargedInPlaceStillLinks() {
        var index = new QuantumPairIndex();
        // Both 3x3x3 cubes were bound at x 0 and x 10, then built out by one block all round: each lowest block moved,
        // while the partner still names the place it was bound at, now inside the larger cube.
        var first = new Cube("minecraft:overworld", new BlockPos(-1, 63, -1), CableCrossSection.THREE_BY_THREE, 5,
                new QuantumPairIndex.Key("minecraft:overworld", new BlockPos(10, 64, 0)));
        var second = bound(10, 5, 0);
        index.put(first);
        index.put(second);
        assertEquals(new Status(Status.Kind.WRONG_SIZE, null), index.status(second), "only one of them has grown");
        index.remove("minecraft:overworld", second.min());
        var grown = new Cube("minecraft:overworld", new BlockPos(9, 63, -1), CableCrossSection.THREE_BY_THREE, 5,
                new QuantumPairIndex.Key("minecraft:overworld", new BlockPos(0, 64, 0)));
        index.put(grown);
        assertEquals(new Status(Status.Kind.LINKED, grown), index.status(first));
        assertEquals(new Status(Status.Kind.LINKED, first), index.status(grown));
    }

    @Test
    void aCopiedCubeLeavesThePairLinkedAndIsStale() {
        var index = new QuantumPairIndex();
        var first = bound(0, 5, 10);
        var second = bound(10, 5, 0);
        // A creative pick-block or /clone copies the first cube's data, partner included.
        var copy = bound(20, 5, 10);
        index.put(first);
        index.put(second);
        index.put(copy);
        assertEquals(new Status(Status.Kind.LINKED, second), index.status(first));
        assertEquals(new Status(Status.Kind.LINKED, first), index.status(second));
        assertEquals(new Status(Status.Kind.MORE_THAN_TWO, null), index.status(copy));
        assertTrue(index.copy(copy), "the copy is no end of the bound pair");
        assertFalse(index.partnerRebound(copy), "its partner's place holds its pair id");
        for (var end : List.of(first, second)) {
            assertFalse(index.copy(end));
            assertFalse(index.partnerRebound(end));
        }
    }

    @Test
    void aCubeWhosePartnerWasReboundIsStale() {
        var index = new QuantumPairIndex();
        var left = bound(0, 1, 10);
        index.put(left);
        assertEquals(new Status(Status.Kind.PARTNER_NOT_LOADED, null), index.status(left));
        assertFalse(index.partnerRebound(left), "its partner is not loaded: nothing says the pair is gone");
        // The partner was bound to another cube while this one was unloaded.
        var rebound = bound(10, 2, 30);
        assertEquals(Set.of(2L, 1L), index.put(rebound), "the cube naming it is judged again");
        assertTrue(index.partnerRebound(left));
        assertFalse(index.copy(left));
        assertFalse(index.partnerRebound(rebound));
        assertFalse(index.copy(rebound));
        var cleared = new Cube("minecraft:overworld", new BlockPos(10, 64, 0), CableCrossSection.ONE_BY_ONE, 0);
        index.put(cleared);
        assertTrue(index.partnerRebound(left), "a partner that lost its pair id leaves this one stale too");
    }

    @Test
    void twoCubesOfOnePairLinkAcrossDimensions() {
        var index = new QuantumPairIndex();
        var here = cube("minecraft:overworld", 0, CableCrossSection.TWO_BY_TWO, 7);
        var there = cube("minecraft:the_nether", 0, CableCrossSection.TWO_BY_TWO, 7);
        assertEquals(Set.of(7L), index.put(here));
        assertEquals(new Status(Status.Kind.PARTNER_NOT_LOADED, null), index.status(here));
        index.put(there);
        assertEquals(new Status(Status.Kind.LINKED, there), index.status(here));
        assertEquals(new Status(Status.Kind.LINKED, here), index.status(there));
    }

    @Test
    void aCubeWithoutAPairIsNotBound() {
        var index = new QuantumPairIndex();
        var cube = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 0);
        assertEquals(Set.of(), index.put(cube), "pair 0 is no pair");
        assertEquals(new Status(Status.Kind.NOT_BOUND, null), index.status(cube));
    }

    @Test
    void anotherSizeDoesNotLink() {
        var index = new QuantumPairIndex();
        var small = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 3);
        var large = cube("minecraft:overworld", 20, CableCrossSection.THREE_BY_THREE, 3);
        index.put(small);
        index.put(large);
        assertEquals(new Status(Status.Kind.WRONG_SIZE, null), index.status(small));
        assertEquals(new Status(Status.Kind.WRONG_SIZE, null), index.status(large));
    }

    @Test
    void aThirdCubeOfOnePairLinksNone() {
        var index = new QuantumPairIndex();
        var first = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 5);
        var second = cube("minecraft:overworld", 10, CableCrossSection.ONE_BY_ONE, 5);
        var third = cube("minecraft:overworld", 20, CableCrossSection.ONE_BY_ONE, 5);
        index.put(first);
        index.put(second);
        index.put(third);
        assertEquals(new Status(Status.Kind.MORE_THAN_TWO, null), index.status(first));
        assertEquals(Set.of(5L), index.remove("minecraft:overworld", third.min()));
        assertEquals(new Status(Status.Kind.LINKED, second), index.status(first), "the third gone, the two link");
    }

    @Test
    void aCubeThatChangesPairOrSizeIsReplaced() {
        var index = new QuantumPairIndex();
        var cube = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 1);
        var partner = cube("minecraft:overworld", 10, CableCrossSection.ONE_BY_ONE, 1);
        index.put(cube);
        index.put(partner);
        var rebound = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 2);
        assertEquals(Set.of(1L, 2L), index.put(rebound), "both the old and the new pair change");
        assertEquals(new Status(Status.Kind.PARTNER_NOT_LOADED, null), index.status(partner));
        assertEquals(Set.of(), index.put(rebound), "the same cube again changes nothing");
        assertEquals(Set.of(), index.remove("minecraft:overworld", new BlockPos(99, 64, 0)), "unknown cube");
    }

    @Test
    void aDimensionThatUnloadsTakesItsCubesAlong() {
        var index = new QuantumPairIndex();
        var here = cube("minecraft:overworld", 0, CableCrossSection.ONE_BY_ONE, 4);
        var there = cube("minecraft:the_nether", 0, CableCrossSection.ONE_BY_ONE, 4);
        index.put(here);
        index.put(there);
        assertEquals(Set.of(4L), index.removeDimension("minecraft:the_nether"));
        assertEquals(new Status(Status.Kind.PARTNER_NOT_LOADED, null), index.status(here));
        assertEquals(Set.of(), index.removeDimension("minecraft:the_end"));
    }
}
