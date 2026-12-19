package space.controlnet.ae2federation.test.ui;

import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.ServerContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import space.controlnet.ae2federation.client.menu.FederationDomainPolicyMenu;
import space.controlnet.ae2federation.domain.FederationDomainRegistryAccess;
import space.controlnet.ae2federation.processing.ProcessingRegistration;
import space.controlnet.ae2federation.router.RouterRegistration;
import space.controlnet.ae2federation.test.perf.DomainFarmScene;

/**
 * TEST-ONLY in-game check of the 2026-12-19 review fixes for large domains: a domain of a thousand subnets and the main
 * network ({@link DomainFarmScene}), plus a Provider of its own small network on the first Router. Shoots the Switch's
 * topology, its statistics page and the Provider's screen. Test-world scene only.
 */
@LDLRegisterClient(name = "ui.large-domain-screens", group = "ae2federation", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public final class LargeDomainScreensScenario implements UIScenario {
    private static final String SCENE = "largeDomain.scene";
    private static final String PROVIDER = "largeDomain.provider";
    private static final int SUBNETS = 1000;

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("actual-client").guiScale(3).defaultTimeoutMs(60_000).scenarioTimeoutMs(1_800_000);
    }

    @Override
    public void define(ScenarioBuilder scenario) {
        scenario.timeoutMs(60_000).waitUntil("resources finish loading", context -> context.mc().getOverlay() == null)
                .step("hide the tutorial toast", context -> {
                    context.mc().getToasts().clear();
                    context.mc().getTutorial().stop();
                })
                .server("plan a domain of a thousand subnets", LargeDomainScreensScenario::plan)
                .teardownServer("release the scene", context -> {
                    DomainFarmScene scene = context.get(SCENE);
                    if (scene != null) scene.close();
                })
                .timeoutMs(1_200_000)
                .waitUntilServer("every subnet reaches the main network", context -> {
                    DomainFarmScene scene = context.get(SCENE);
                    return scene.build() && scene.ready();
                })
                .server("add a Provider on the first Router", LargeDomainScreensScenario::provider)
                .timeoutMs(120_000)
                .waitUntilServer("the Provider's network joins the domain", context -> {
                    DomainFarmScene scene = context.get(SCENE);
                    var level = context.level();
                    var node = FederationDomainRegistryAccess.nodeId(level, scene.besideFirstRouter());
                    return FederationDomainRegistryAccess.get(level).federationDomainOf(node)
                            .map(domain -> domain.memberships().size() == scene.networks() + 1).orElse(false);
                })
                .server("open the main Switch", context -> {
                    DomainFarmScene scene = context.get(SCENE);
                    var at = scene.mainSwitch();
                    context.player().connection.teleport(at.getX() + 0.5, at.getY() + 2, at.getZ() - 3.5, 0, 30);
                    if (!FederationDomainPolicyMenu.openRouter(context.player(), at)) {
                        throw new IllegalStateException("the main Switch's screen must open");
                    }
                })
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                // Wall time, not frames: the two builds draw at different rates, and the server answers in seconds.
                .waitMs(15_000)
                .screenshot("large-topology")
                .click("#graph_fit").waitMs(5_000)
                .screenshot("large-topology-fit")
                .click("#tab_statistics").frames(5)
                .click("#stats_range_SECONDS").waitMs(40_000)
                .screenshot("large-statistics")
                .closeScreen()
                .server("open the Provider", context -> {
                    if (!FederationDomainPolicyMenu.openProvider(context.player(), context.<BlockPos>get(PROVIDER))) {
                        throw new IllegalStateException("the Provider's screen must open");
                    }
                })
                .waitMs(15_000)
                .screenshot("large-provider");
    }

    private static void plan(ServerContext context) {
        var level = context.level();
        var ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 64, 64);
        var base = new BlockPos(64, ground - 1, 64);
        context.put(SCENE, new DomainFarmScene(new LevelHelper(level, base), SUBNETS, 2, 16));
        context.player().connection.teleport(64.5, ground + 30, 40.5, 0, 30);
    }

    private static void provider(ServerContext context) {
        DomainFarmScene scene = context.get(SCENE);
        var level = context.level();
        var cable = scene.besideFirstRouter();
        var provider = cable.west();
        level.setBlockAndUpdate(cable, RouterRegistration.FEDERATION_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(provider, ProcessingRegistration.PROVIDER.get().defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(provider.above(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(provider.below(), AEBlocks.ME_CHEST.block().defaultBlockState());
        ((MEChestBlockEntity) level.getBlockEntity(provider.below())).setCell(AEItems.ITEM_CELL_1K.stack());
        context.put(PROVIDER, provider);
    }

    /**
     * TEST-ONLY: the four calls {@link DomainFarmScene} makes on a GameTest helper, answered for a plain position in
     * the UI test world. No GameTest runs, so there is no test info behind it.
     */
    private static final class LevelHelper extends GameTestHelper {
        private final ServerLevel level;
        private final BlockPos base;

        LevelHelper(ServerLevel level, BlockPos base) {
            super(null);
            this.level = level;
            this.base = base;
        }

        @Override
        public ServerLevel getLevel() {
            return level;
        }

        @Override
        public BlockPos absolutePos(BlockPos position) {
            return base.offset(position);
        }

        @Override
        public AABB getBounds() {
            return new AABB(base);
        }

        @Override
        public void setBlock(BlockPos position, BlockState state) {
            level.setBlock(absolutePos(position), state, Block.UPDATE_ALL);
        }

        @Override
        public void setBlock(BlockPos position, Block block) {
            setBlock(position, block.defaultBlockState());
        }
    }
}
