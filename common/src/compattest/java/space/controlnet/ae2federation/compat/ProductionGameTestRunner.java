package space.controlnet.ae2federation.compat;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import org.slf4j.Logger;
import space.controlnet.ae2federation.power.OperatingPowerRule;

/**
 * Runs the selected compatibility GameTests in an ordinary (production) dedicated server, then stops it.
 *
 * <p>NeoForge registers and ticks GameTests only outside production, so this registers the test methods with vanilla's
 * {@link GameTestRegistry} itself and ticks {@link GameTestTicker} from the server tick. Tests run side by side, up to
 * {@code ae2federation.compat.parallel} at a time (default 1, one after another), each in a {@link CellGridSpawner}
 * cell of its own; a {@link RunsAlone} test gets a batch of its own. A joined run ({@link NativeParity}) skips
 * {@link FederationOnly} tests, and every run skips the tests of a {@link NeedsMod} addon the server lacks; both are
 * reported as skipped. The report is a JSON file; the server log also gets vanilla's summary lines.
 */
final class ProductionGameTestRunner {
    private static final Logger LOGGER = LogUtils.getLogger();
    // Near the origin on a superflat level's surface: some mods keep positions as floats, which lose sub-block
    // precision millions of blocks out.
    private static final BlockPos ORIGIN = new BlockPos(0, -59, 0);

    private final List<String> requested;
    private final Path report;
    private final int parallel;
    private final Set<String> alone = new HashSet<>();
    /** The tests this run skips, with why: they check only Federation in a joined run, or their addon is absent. */
    private final Map<String, String> skipped = new LinkedHashMap<>();
    private MultipleTestTracker tracker;
    private List<GameTestInfo> infos = List.of();
    private long started;

    private ProductionGameTestRunner(List<String> requested, Path report, int parallel) {
        this.requested = requested;
        this.report = report;
        this.parallel = parallel;
    }

    /** Starts the run when {@code ae2federation.compat.tests} names tests or groups; {@code all} excludes opt-in groups. */
    static void registerIfRequested() {
        var selection = System.getProperty("ae2federation.compat.tests", "").trim();
        if (selection.isEmpty()) return;
        var report = Path.of(System.getProperty("ae2federation.compat.report", "compat-report.json"));
        var requested = Arrays.stream(selection.split(",")).map(String::trim).filter(id -> !id.isEmpty())
                .map(id -> id.toLowerCase(Locale.ROOT)).distinct().toList();
        var parallel = Math.max(1, Integer.getInteger("ae2federation.compat.parallel", 1));
        var runner = new ProductionGameTestRunner(requested, report, parallel);
        // FML's config watcher can reload the freshly written server configuration after the server has started,
        // which would turn the operating power requirement back on and stop every domain.
        FMLConfig.updateConfig(FMLConfig.ConfigValue.DISABLE_CONFIG_WATCHER, true);
        NeoForge.EVENT_BUS.addListener(runner::onServerStarted);
        NeoForge.EVENT_BUS.addListener(runner::onServerTick);
        NeoForge.EVENT_BUS.addListener(runner::onServerStopping);
        NeoForge.EVENT_BUS.addListener(runner::onServerStopped);
    }

    private void onServerStarted(ServerStartedEvent event) {
        var server = event.getServer();
        // The compat tests build domains without Beam Converters; the power tests turn the requirement on themselves.
        OperatingPowerRule.set(false, OperatingPowerRule.DEFAULT_MULTIPLIER);
        try {
            var functions = select(CompatTestClasses.groups());
            var level = server.overworld();
            var rules = level.getGameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            level.setWeatherParameters(20_000_000, 20_000_000, false, false);
            var runner = GameTestRunner.Builder.fromBatches(batches(functions, level), level)
                    .newStructureSpawner(new CellGridSpawner(ORIGIN.offset(
                            Integer.getInteger("ae2federation.compat.originX", 0), 0, 0), 8)).build();
            infos = List.copyOf(runner.getTestInfos());
            tracker = new MultipleTestTracker(infos);
            started = System.nanoTime();
            LOGGER.info("AE2F_COMPAT_START parallel={} tests={}", parallel,
                    functions.stream().map(TestFunction::testName).toList());
            runner.start();
        } catch (RuntimeException exception) {
            LOGGER.error("AE2F_COMPAT_SETUP_FAILED", exception);
            writeReport(server, exception.toString());
            server.halt(false);
        }
    }

    private void onServerTick(ServerTickEvent.Post event) {
        if (tracker == null) return;
        // Outside production NeoForge already ticks the GameTest ticker.
        if (!GameTestHooks.isGametestEnabled()) {
            try {
                GameTestTicker.SINGLETON.tick();
            } catch (RuntimeException exception) {
                // A test that throws something other than an assertion would stop the server; it fails instead, with
                // every other test still running beside it, since the ticker does not say which one threw, and the run
                // goes on with the next batch.
                LOGGER.error("AE2F_COMPAT_TEST_THREW", exception);
                infos.stream().filter(info -> info.hasStarted() && !info.isDone()).forEach(info -> info.fail(exception));
            }
        }
        if (!tracker.isDone()) return;
        var server = event.getServer();
        LOGGER.info("========= {} GAME TESTS COMPLETE IN {} ms ======================", tracker.getTotalCount(),
                (System.nanoTime() - started) / 1_000_000);
        if (tracker.hasFailedRequired()) {
            LOGGER.info("{} required tests failed :(", tracker.getFailedRequiredCount());
            tracker.getFailedRequired().forEach(info -> LOGGER.info("   - {}", info.getTestName()));
        } else {
            LOGGER.info("All {} required tests passed :)", tracker.getTotalCount());
        }
        writeReport(server, null);
        tracker = null;
        server.halt(false);
    }

    /** A server that stops before the run is done still leaves a report, with the unfinished tests as missing. */
    private void onServerStopping(ServerStoppingEvent event) {
        if (tracker == null) return;
        LOGGER.error("AE2F_COMPAT_STOPPED_EARLY done={}/{}", tracker.getDoneCount(), tracker.getTotalCount());
        writeReport(event.getServer(), "The server stopped before every test finished");
        tracker = null;
    }

    /** A crashed server skips the stopping event and only reports that it stopped. */
    private void onServerStopped(ServerStoppedEvent event) {
        if (tracker == null) return;
        LOGGER.error("AE2F_COMPAT_CRASHED done={}/{}", tracker.getDoneCount(), tracker.getTotalCount());
        writeReport(event.getServer(), "The server crashed before every test finished; see crash-reports/");
        tracker = null;
    }

    /**
     * The fewest batches of at most {@link #parallel} tests, all about the same size, in the selected order; a
     * {@link RunsAlone} test is a batch of its own, first. Vanilla starts a batch's tests together and the next batch
     * once all of them are done. The spawner never reuses a cell, so a test never starts where an earlier one ran.
     */
    private List<GameTestBatch> batches(List<TestFunction> functions, ServerLevel level) {
        var batches = new ArrayList<GameTestBatch>();
        var shared = new ArrayList<GameTestInfo>();
        for (var function : functions) {
            var info = GameTestBatchFactory.toGameTestInfo(function, 0, level);
            if (alone.contains(function.testName())) {
                batches.add(GameTestBatchFactory.toGameTestBatch(List.of(info), function.testName(), batches.size()));
            } else {
                shared.add(info);
            }
        }
        var size = Math.ceilDiv(shared.size(), Math.max(1, Math.ceilDiv(shared.size(), parallel)));
        for (int from = 0; from < shared.size(); from += size) {
            batches.add(GameTestBatchFactory.toGameTestBatch(
                    List.copyOf(shared.subList(from, Math.min(from + size, shared.size()))), "compat", batches.size()));
        }
        return batches;
    }

    private List<TestFunction> select(Map<String, Class<?>> groups) {
        var byName = new LinkedHashMap<String, Method>();
        var byGroup = new LinkedHashMap<String, List<String>>();
        for (var group : groups.entrySet()) {
            var names = new ArrayList<String>();
            for (var method : group.getValue().getDeclaredMethods()) {
                if (!method.isAnnotationPresent(GameTest.class)) continue;
                var name = method.getName().toLowerCase(Locale.ROOT);
                byName.put(name, method);
                names.add(name);
            }
            names.sort(null);
            byGroup.put(group.getKey(), names);
        }
        var wanted = new ArrayList<String>();
        for (var id : requested) {
            if (id.equals("all")) byGroup.forEach((group, names) -> {
                if (CompatTestClasses.includedInAll(group)) wanted.addAll(names);
            });
            else if (byGroup.containsKey(id)) wanted.addAll(byGroup.get(id));
            else wanted.add(id);
        }
        var missing = wanted.stream().filter(id -> !byName.containsKey(id)).toList();
        if (!missing.isEmpty()) throw new IllegalArgumentException("Unknown or unloaded compatibility tests: " + missing);
        var before = new ArrayList<>(GameTestRegistry.getAllTestFunctions());
        wanted.stream().distinct().forEach(id -> GameTestRegistry.register(byName.get(id)));
        var functions = new ArrayList<>(GameTestRegistry.getAllTestFunctions());
        functions.removeAll(before);
        for (var function : List.copyOf(functions)) {
            var name = function.testName().toLowerCase(Locale.ROOT);
            var method = byName.get(name.substring(name.lastIndexOf('.') + 1));
            if (method == null) continue;
            var needs = method.getDeclaringClass().getAnnotation(NeedsMod.class);
            if (needs != null && !net.neoforged.fml.ModList.get().isLoaded(needs.value())) {
                skipped.put(function.testName(), "Needs " + needs.value() + ", which this server does not have");
                functions.remove(function);
            } else if (NativeParity.joinedRun() && method.isAnnotationPresent(FederationOnly.class)) {
                skipped.put(function.testName(), "Federation only: " + method.getAnnotation(FederationOnly.class).value());
                functions.remove(function);
            } else if (method.isAnnotationPresent(RunsAlone.class)) {
                alone.add(function.testName());
            }
        }
        return functions;
    }

    private void writeReport(MinecraftServer server, String setupError) {
        var root = new JsonObject();
        root.addProperty("setupError", setupError);
        root.addProperty("joinBeforeOrder", NativeParity.joinedRun());
        var tests = new JsonArray();
        for (var info : infos) {
            var test = new JsonObject();
            test.addProperty("id", info.getTestName());
            test.addProperty("status", info.hasSucceeded() ? "pass" : info.hasFailed() ? "fail" : "missing");
            test.addProperty("required", info.isRequired());
            test.addProperty("ms", info.hasStarted() ? info.getRunTime() : 0);
            var jobTicks = NativeParity.jobTicks(info.getTestName());
            if (jobTicks != null) test.addProperty("jobTicks", jobTicks);
            if (info.getError() != null) test.addProperty("error", String.valueOf(info.getError().getMessage()));
            tests.add(test);
        }
        skipped.forEach((name, reason) -> {
            var test = new JsonObject();
            test.addProperty("id", name);
            test.addProperty("status", "skipped");
            test.addProperty("reason", reason);
            tests.add(test);
        });
        root.add("tests", tests);
        var mods = new JsonObject();
        for (var mod : net.neoforged.fml.ModList.get().getMods()) mods.addProperty(mod.getModId(), mod.getVersion().toString());
        root.add("mods", mods);
        try {
            if (report.getParent() != null) Files.createDirectories(report.getParent());
            Files.writeString(report, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.error("AE2F_COMPAT_REPORT_FAILED {}", report, exception);
        }
    }
}
