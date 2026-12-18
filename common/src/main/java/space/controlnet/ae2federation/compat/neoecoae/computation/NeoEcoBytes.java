package space.controlnet.ae2federation.compat.neoecoae.computation;

/**
 * Neo ECO's byte formatter, so the panel writes bandwidth as the host's own screens do. Neo ECO 21.3.0 moved it from
 * {@code crafting.display.format} to {@code grid.crafting.display.format}; each holder below names one of the two and
 * is loaded only when the running Neo ECO has it.
 */
final class NeoEcoBytes {
    private static final boolean GRID = NeoEcoSupport.loadedAtLeast("21.3.0");

    private NeoEcoBytes() {
    }

    static String format(long bytes) {
        return GRID ? Grid.format(bytes) : Eco212.format(bytes);
    }

    private static final class Grid {
        static String format(long bytes) {
            return cn.dancingsnow.neoecoae.grid.crafting.display.format.NEByteFormatter.format(bytes);
        }
    }

    private static final class Eco212 {
        static String format(long bytes) {
            return cn.dancingsnow.neoecoae.crafting.display.format.NEByteFormatter.format(bytes);
        }
    }
}
