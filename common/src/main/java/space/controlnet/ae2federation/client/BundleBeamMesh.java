package space.controlnet.ae2federation.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;
import space.controlnet.ae2federation.bundle.BundleBeam;

/**
 * The one beam down a 2x2 or 3x3 bundle (Blender study R, {@code tools/blender/plasma_beam.py}): a white-hot core inside three
 * lobed sheaths that twist round it and roll along the run, and a halo. It follows an ordinary beam's centerlines,
 * stretched over the bundle's box in blocks, so runs, branches and turns meet as theirs do; its pulses and lobes take
 * their phase from world coordinates, so they run on from layer to layer and through joints.
 *
 * <p>The core writes depth and must pass through the artist's rings, whose bore has a radius of 10/32 block in a 2x2 bundle
 * and 1/4 block in a 3x3 one. A 3x3 beam's glow is the 2x2 one scaled by {@link #HUGE_GLOW_SCALE}, as its box is, so
 * it keeps the proportions of the 2x2; its core grows only by {@link #HUGE_CORE_SCALE}, to stay inside the narrower
 * bore. The
 * sheaths and halo are additive, and fade toward their outlines as they turn from the eye ({@link #fade}), so the
 * nested tubes read as one soft volume rather than bands; the renderer applies that per vertex, by view, from the
 * normals this mesh carries.
 *
 * <p>An ordinary 1x1 cell draws R / LITE ({@code tools/blender/cable_beams.py}): the same beam over its own block, its
 * radii scaled until the halo, breathing at an alarm, meets the shell's glass 3/16 block from the axis, with the inner
 * and outer sheaths of eight sides only. Its geometry still reaches the block's faces; only the radii shrink.
 */
public final class BundleBeamMesh {
    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, float z, float red, float green, float blue, float alpha, float nx, float ny,
                float nz);
    }

    private static final int CORE_SIDES = 8;
    private static final int HALO_SIDES = 8;
    /** Sides round each sheath and centerline samples per block, near, medium and distant; distant has no sheaths. */
    private static final int[] SHEATH_SIDES = {16, 12, 0};
    private static final int[] SAMPLES_PER_BLOCK = {16, 8, 2};
    private static final int MAX_SIDES = 16;
    /** Inside out: lobes round the tube, how fast they roll (whole turns per beam cycle), and how deep. */
    private static final int[] LOBES = {3, 4, 5};
    private static final int[] ROLL = {1, -1, 2};
    private static final float[] DEPTH = {.22f, .16f, .10f};
    private static final float[] SHEATH_ALPHA = {.40f, .32f, .22f};
    private static final float HALO_ALPHA = .10f;
    private static final int[] BUNDLE_SHEATHS = {0, 1, 2};
    /** R / LITE: radii scaled so that a halo of .44 breathing by a tenth reaches the 1x1 glass at 3/16 block. */
    private static final float CELL_SCALE = (3 / 16f) / (.44f * 1.1f);
    private static final int[] CELL_SHEATHS = {0, 2};
    private static final int[] CELL_SHEATH_SIDES = {8, 8, 0};
    private static final float[] CELL_EXTENT = {1, 1, 1};
    /** A 3x3 beam's sheaths and halo: its box is 1.5 times the 2x2 one. */
    static final float HUGE_GLOW_SCALE = 1.5f;
    /** A 3x3 beam's core: at most .165 x 4/3 = .22 block at an alarm's breath, inside the 1/4-block ring bore. */
    static final float HUGE_CORE_SCALE = 4 / 3f;
    /** Paths by detail, then box length (1 to 3 layers), then mask. */
    private static final List<List<List<List<CableBeamMesh.Path>>>> PATHS = buildPaths();
    /** By detail, box length and mask, as {@link #PATHS}: the axes the paths run along, as bits x 1, y 2, z 4. */
    private static final int[][][] PATH_AXES = pathAxes();
    /** A branch box's turns off its middle ({@link #turn}), built as they are first drawn. */
    private static final java.util.Map<Integer, List<CableBeamMesh.Path>> TURNS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<float[]> RADII =
            ThreadLocal.withInitial(() -> new float[CableBeamMesh.MAX_SAMPLES * (MAX_SIDES + 1)]);
    private static final ThreadLocal<float[]> POINTS = ThreadLocal.withInitial(() -> new float[CableBeamMesh.MAX_SAMPLES * 3]);

    /**
     * cos and sin of {@code TAU * k / sides} for every side count up to {@link #MAX_SIDES}, {@code k} up to two past a
     * full turn (a core cap reaches {@code k + 2}): taken per vertex, they were most of a mesh's cost.
     */
    private static final float[][] COS = new float[MAX_SIDES + 1][];
    private static final float[][] SIN = new float[MAX_SIDES + 1][];

    static {
        for (int sides = 1; sides <= MAX_SIDES; sides++) {
            COS[sides] = new float[sides + 3];
            SIN[sides] = new float[sides + 3];
            for (int k = 0; k < sides + 3; k++) {
                double angle = Math.TAU * k / sides;
                COS[sides][k] = (float) Math.cos(angle);
                SIN[sides][k] = (float) Math.sin(angle);
            }
        }
    }

    private BundleBeamMesh() {}

    /**
     * How much of a soft layer's light a vertex keeps, seen along the unit vector {@code v} from it to the eye:
     * twice as much face-on, none edge-on, so a tube gives about the light of an even one in all.
     */
    public static float fade(float nx, float ny, float nz, float vx, float vy, float vz) {
        float facing = nx * vx + ny * vy + nz * vz;
        return 2 * facing * facing;
    }

    /**
     * Which of the drawing cell's coordinates {@link #emit} reads for {@code beam}'s glow or core at {@code detail}, as
     * bits x 1, y 2, z 4: only the sheaths read any, each the parity of the coordinate along its arms (their lobes and
     * pulses). The core and the halo are even tubes, and a distant beam has no sheaths. Cells whose coordinates differ
     * in parity only off these axes draw the same vertices.
     */
    public static int parityAxes(BundleBeam beam, int detail, boolean glow) {
        if (!glow || SHEATH_SIDES[detail] == 0) return 0;
        // A bundle joined to nothing shows a stub along its own axis.
        if (beam.mask() == 0) return 1 << beam.axis().ordinal();
        int axes = PATH_AXES[detail][beam.length() - 1][beam.mask()];
        if (beam.turns() == 0) return axes;
        // The beam runs along the bundle out to its turns, even where nothing leaves the box that way.
        axes |= 1 << beam.axis().ordinal();
        for (int half = 1; half < 2 * beam.length(); half++) {
            // Mask 0 is a lone cable's stub along X, not a turn.
            if (beam.turnsAt(half) != 0) axes |= PATH_AXES[detail][beam.length() - 1][beam.turnsAt(half)];
        }
        return axes;
    }

    /** {@link #parityAxes} for an ordinary cell's beam with connections {@code mask}. */
    public static int cellParityAxes(int mask, int detail, boolean glow) {
        if (!glow || CELL_SHEATH_SIDES[detail] == 0) return 0;
        return PATH_AXES[detail][0][mask];
    }

    /**
     * The glow (sheaths and halo) or the core of {@code beam}, drawn by the cell at {@code x, y, z}, in blocks from
     * that cell's low corner.
     */
    public static void emit(BundleBeam beam, int x, int y, int z, long tick, float partialTick, CableBeamStyle style,
            int detail, boolean glow, Sink sink) {
        if (detail < 0 || detail > 2 || beam.length() < 1 || beam.length() > 3) {
            throw new IllegalArgumentException("Invalid bundle beam");
        }
        float[] extent = {beam.extent(Direction.Axis.X), beam.extent(Direction.Axis.Y), beam.extent(Direction.Axis.Z)};
        boolean huge = beam.side() == 3;
        emit(paths(beam, detail), extent, huge ? HUGE_CORE_SCALE : 1, huge ? HUGE_GLOW_SCALE : 1, BUNDLE_SHEATHS,
                SHEATH_SIDES[detail], x, y, z, tick, partialTick, style, glow, sink);
    }

    /**
     * The glow or the core of an ordinary cell's beam (R / LITE) with connections {@code mask}, in blocks from the
     * cell's low corner.
     */
    public static void emitCell(int mask, int x, int y, int z, long tick, float partialTick, CableBeamStyle style,
            int detail, boolean glow, Sink sink) {
        if (detail < 0 || detail > 2 || mask < 0 || mask > 63) throw new IllegalArgumentException("Invalid cell beam");
        emit(PATHS.get(detail).get(0).get(mask), CELL_EXTENT, CELL_SCALE, CELL_SCALE, CELL_SHEATHS,
                CELL_SHEATH_SIDES[detail], x, y, z, tick, partialTick, style, glow, sink);
    }

    private static void emit(List<CableBeamMesh.Path> paths, float[] extent, float coreScale, float scale,
            int[] sheaths, int sides, int x, int y, int z, long tick, float partialTick, CableBeamStyle style,
            boolean glow, Sink sink) {
        float u = (float) Math.min(style.load(), 1);
        float strength = style.strength(tick, partialTick);
        float breath = style.breath(tick, partialTick);
        boolean red = style.overloaded();
        float pulse = (.10f + .05f * u) * breath;
        float core = pulse * coreScale;
        int[] world = {x, y, z};
        double time = (Math.floorMod(tick, 64) + partialTick) / 64.0;
        for (var path : paths) {
            var samples = path.samples();
            float[] points = POINTS.get();
            for (int i = 0; i < samples.length; i++) {
                var p = samples[i].point();
                points[i * 3] = p.x() * extent[0];
                points[i * 3 + 1] = p.y() * extent[1];
                points[i * 3 + 2] = p.z() * extent[2];
            }
            // A straight arm's core and halo are even tubes: its two ends are enough.
            boolean straight = path.firstAxis() == path.secondAxis();
            if (!glow) {
                float r = red ? 1 : .96f, g = red ? .9f : 1, b = red ? .82f : 1, alpha = Math.min(1, strength);
                even(sink, samples, points, straight, core, CORE_SIDES, r, g, b, alpha);
                cap(sink, samples, points, 0, core, r, g, b, alpha);
                cap(sink, samples, points, samples.length - 1, core, r, g, b, alpha);
                continue;
            }
            // Even idle the sheaths keep a third of their light, so an idle bundle still reads as one broad beam;
            // past 1.15 they stop brightening, so full load keeps its colour rather than clipping to white.
            float opacity = (.35f + .65f * u) * Math.min(Math.max(strength, .8f), 1.15f);
            for (int index = 0; sides > 0 && index < sheaths.length; index++) {
                int sheath = sheaths[index];
                float base = switch (sheath) {
                    case 0 -> pulse * scale * 1.6f;
                    case 1 -> (.22f + .04f * u) * scale;
                    default -> (.31f + .02f * u) * scale;
                };
                float[] radii = RADII.get();
                radii(radii, sheath, base, sides, path, points, world, time, style, u);
                float r, g, b;
                switch (sheath) {
                    // An alarm must read red: no pale sheath that would add up to white.
                    case 0 -> { r = red ? 1 : .55f; g = red ? .25f : .95f; b = red ? .18f : 1; }
                    case 1 -> { r = red ? 1 : .14f; g = red ? .045f : .85f; b = red ? .015f : 1; }
                    default -> { r = red ? 1 : .08f; g = red ? .025f : .7f; b = red ? .012f : 1; }
                }
                lobed(sink, samples, points, radii, sides, r, g, b, Math.min(1, SHEATH_ALPHA[sheath] * opacity));
            }
            even(sink, samples, points, straight, .44f * breath * scale, HALO_SIDES, red ? 1 : .15f, red ? .025f : .68f,
                    red ? .012f : 1, Math.min(1, HALO_ALPHA * opacity));
        }
    }

    /**
     * How far a sheath reaches round each sample, as its base radius times a shape: lobes that repeat every 2 blocks,
     * as the beam clock does, swelled where a pulse passes. Across an elbow the shape read along the first arm's axis
     * fades into the second's, as an ordinary beam's pulses do. The pulse and the lobes' phase along the run depend on
     * the sample only, so they are taken once per sample, not once per side.
     */
    private static void radii(float[] radii, int sheath, float base, int sides, CableBeamMesh.Path path,
            float[] points, int[] world, double time, CableBeamStyle style, float u) {
        var samples = path.samples();
        int first = path.firstAxis(), second = path.secondAxis();
        boolean elbow = first != second;
        for (int i = 0; i < samples.length; i++) {
            double position = (Math.floorMod(world[first], 2) + points[i * 3 + first]) / 2.0;
            float wave = style.wave(position - time);
            double phase = Math.TAU * (position - ROLL[sheath] * time);
            float wave2 = 0;
            double phase2 = 0;
            if (elbow) {
                double position2 = (Math.floorMod(world[second], 2) + points[i * 3 + second]) / 2.0;
                wave2 = style.wave(position2 - time);
                phase2 = Math.TAU * (position2 - ROLL[sheath] * time);
            }
            float mix = samples[i].point().mix();
            for (int k = 0; k <= sides; k++) {
                double angle = Math.TAU * k / sides;
                float shape = 1 + DEPTH[sheath] * (float) Math.sin(LOBES[sheath] * angle + phase) + .18f * wave * u;
                if (elbow) {
                    float along = 1 + DEPTH[sheath] * (float) Math.sin(LOBES[sheath] * angle + phase2)
                            + .18f * wave2 * u;
                    shape = shape + (along - shape) * mix;
                }
                radii[i * (MAX_SIDES + 1) + k] = base * shape;
            }
        }
    }

    private static void even(Sink sink, CableBeamMesh.Sample[] samples, float[] points, boolean straight, float radius,
            int sides, float r, float g, float b, float alpha) {
        int step = straight ? samples.length - 1 : 1;
        for (int i = 0; i + step < samples.length; i += step) {
            for (int k = 0; k < sides; k++) {
                around(sink, samples[i], points, i, radius, k, sides, r, g, b, alpha);
                around(sink, samples[i + step], points, i + step, radius, k, sides, r, g, b, alpha);
                around(sink, samples[i + step], points, i + step, radius, k + 1, sides, r, g, b, alpha);
                around(sink, samples[i], points, i, radius, k + 1, sides, r, g, b, alpha);
            }
        }
    }

    private static void lobed(Sink sink, CableBeamMesh.Sample[] samples, float[] points, float[] radii, int sides,
            float r, float g, float b, float alpha) {
        for (int i = 0; i + 1 < samples.length; i++) {
            for (int k = 0; k < sides; k++) {
                int a = i * (MAX_SIDES + 1), c = (i + 1) * (MAX_SIDES + 1);
                around(sink, samples[i], points, i, radii[a + k], k, sides, r, g, b, alpha);
                around(sink, samples[i + 1], points, i + 1, radii[c + k], k, sides, r, g, b, alpha);
                around(sink, samples[i + 1], points, i + 1, radii[c + k + 1], k + 1, sides, r, g, b, alpha);
                around(sink, samples[i], points, i, radii[a + k + 1], k + 1, sides, r, g, b, alpha);
            }
        }
    }

    /** The core's end, as quads from its centre, unless the beam runs on through the box's face there. */
    private static void cap(Sink sink, CableBeamMesh.Sample[] samples, float[] points, int i, float radius, float r,
            float g, float b, float alpha) {
        var p = samples[i].point();
        if (p.x() == 0 || p.x() == 1 || p.y() == 0 || p.y() == 1 || p.z() == 0 || p.z() == 1) return;
        for (int k = 0; k < CORE_SIDES; k += 2) {
            around(sink, samples[i], points, i, 0, k, CORE_SIDES, r, g, b, alpha);
            around(sink, samples[i], points, i, radius, k, CORE_SIDES, r, g, b, alpha);
            around(sink, samples[i], points, i, radius, k + 1, CORE_SIDES, r, g, b, alpha);
            around(sink, samples[i], points, i, radius, k + 2, CORE_SIDES, r, g, b, alpha);
        }
    }

    private static void around(Sink sink, CableBeamMesh.Sample sample, float[] points, int i, float radius, int k,
            int sides, float r, float g, float b, float alpha) {
        float c = COS[sides][k], s = SIN[sides][k];
        float nx = c * sample.nx() + s * sample.bx(), ny = c * sample.ny() + s * sample.by(),
                nz = c * sample.nz() + s * sample.bz();
        sink.vertex(points[i * 3] + radius * nx, points[i * 3 + 1] + radius * ny, points[i * 3 + 2] + radius * nz,
                r, g, b, alpha, nx, ny, nz);
    }

    private static List<CableBeamMesh.Path> paths(BundleBeam beam, int detail) {
        int mask = beam.mask();
        if (mask != 0 && beam.turns() != 0) return turningPaths(beam, detail);
        if (mask != 0) return PATHS.get(detail).get(beam.length() - 1).get(mask);
        // A bundle joined to nothing shows a short stub along its own axis, as a lone cable does.
        int axis = beam.axis().ordinal();
        var through = PATHS.get(detail).get(beam.length() - 1).get(3 << (2 * axis)).get(0);
        var stub = Arrays.stream(through.samples())
                .filter(sample -> component(sample.point(), axis) >= .375f && component(sample.point(), axis) <= .625f)
                .toArray(CableBeamMesh.Sample[]::new);
        if (stub.length < 2) return List.of();
        return List.of(new CableBeamMesh.Path(axis, axis, stub));
    }

    /**
     * The paths of a branch box that also turns off its middle. Where the run ends at the box, no arm leaves toward a
     * turn past the middle, so the beam runs along the axis out to the furthest one; its arms then all meet at the
     * middle, as at any junction, instead of bending past it.
     */
    private static List<CableBeamMesh.Path> turningPaths(BundleBeam beam, int detail) {
        int axis = beam.axis().ordinal();
        int length = beam.length();
        // Along each axis the lower bit of a mask is the positive side.
        int positive = 1 << 2 * axis;
        int negative = positive << 1;
        int first = 0;
        int last = 0;
        var paths = new ArrayList<CableBeamMesh.Path>();
        for (int half = 1; half < 2 * length; half++) {
            if (beam.turnsAt(half) == 0) continue;
            if (first == 0) first = half;
            last = half;
            for (int sides = beam.turnsAt(half); sides != 0; sides &= sides - 1) {
                paths.addAll(turn(axis, detail, length, half, Integer.lowestOneBit(sides)));
            }
        }
        boolean toFirst = first < length && (beam.mask() & negative) == 0;
        boolean toLast = last > length && (beam.mask() & positive) == 0;
        var arms = PATHS.get(detail).get(length - 1);
        if (!toFirst && !toLast) {
            paths.addAll(arms.get(beam.mask()));
            return paths;
        }
        for (int along = 0; along < 3; along++) {
            int pair = beam.mask() & 3 << 2 * along;
            if (pair != 0) paths.addAll(arms.get(pair));
        }
        if (toFirst) paths.addAll(turn(axis, detail, length, first, negative));
        if (toLast) paths.addAll(turn(axis, detail, length, last, positive));
        return paths;
    }

    /**
     * The arm of a turn toward {@code side} (one bit) {@code half} half-layers along a box of {@code length} layers on
     * {@code axis}: the arm the box's middle would have, moved along the axis. For a side along {@code axis} itself, it
     * is the beam from the box's middle to there. Built once for each.
     */
    private static List<CableBeamMesh.Path> turn(int axis, int detail, int length, int half, int side) {
        int key = (((axis * 3 + detail) * 3 + length - 1) * 6 + half - 1) * 6 + Integer.numberOfTrailingZeros(side);
        return TURNS.computeIfAbsent(key, ignored -> {
            float along = half / (2f * length);
            // From the box's middle to the place, as a part of the arm from its middle to its end.
            boolean reach = (side >> 2 * axis & 3) != 0;
            float part = Math.abs(2 * along - 1);
            var moved = new ArrayList<CableBeamMesh.Path>();
            for (var path : PATHS.get(detail).get(length - 1).get(side)) {
                var samples = new CableBeamMesh.Sample[path.samples().length];
                for (int i = 0; i < samples.length; i++) {
                    var sample = path.samples()[i];
                    var p = sample.point();
                    float at = reach ? .5f + (component(p, axis) - .5f) * part : along;
                    var point = new CableBeamMesh.Point(axis == 0 ? at : p.x(), axis == 1 ? at : p.y(),
                            axis == 2 ? at : p.z(), p.mix());
                    samples[i] = new CableBeamMesh.Sample(point, sample.nx(), sample.ny(), sample.nz(), sample.bx(),
                            sample.by(), sample.bz());
                }
                moved.add(new CableBeamMesh.Path(path.firstAxis(), path.secondAxis(), samples));
            }
            return List.copyOf(moved);
        });
    }

    private static float component(CableBeamMesh.Point point, int axis) {
        return axis == 0 ? point.x() : axis == 1 ? point.y() : point.z();
    }

    private static int[][][] pathAxes() {
        var axes = new int[PATHS.size()][3][64];
        for (int detail = 0; detail < axes.length; detail++) {
            for (int length = 0; length < 3; length++) {
                for (int mask = 0; mask < 64; mask++) {
                    for (var path : PATHS.get(detail).get(length).get(mask)) {
                        axes[detail][length][mask] |= 1 << path.firstAxis() | 1 << path.secondAxis();
                    }
                }
            }
        }
        return axes;
    }

    private static List<List<List<List<CableBeamMesh.Path>>>> buildPaths() {
        var details = new ArrayList<List<List<List<CableBeamMesh.Path>>>>();
        for (int perBlock : SAMPLES_PER_BLOCK) {
            var lengths = new ArrayList<List<List<CableBeamMesh.Path>>>();
            for (int length = 1; length <= 3; length++) {
                var masks = new ArrayList<List<CableBeamMesh.Path>>();
                for (int mask = 0; mask < 64; mask++) masks.add(CableBeamMesh.build(mask, perBlock * length));
                lengths.add(List.copyOf(masks));
            }
            details.add(List.copyOf(lengths));
        }
        return List.copyOf(details);
    }
}
