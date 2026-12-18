package space.controlnet.ae2federation.test.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.ServerContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import space.controlnet.ae2federation.client.menu.FederationDomainPolicyMenu;
import space.controlnet.ae2federation.client.policy.FixedGuiScale;
import space.controlnet.ae2federation.router.RouterRegistration;

/**
 * The fixed GUI scale belongs to Federation screens only (issue #11): a screen that sets its own scale, as FancyMenu's
 * layouts do, keeps it and is not laid out again, and the player's scale returns once a Federation screen is left.
 */
@LDLRegisterClient(name = "ui.other-screen-scale", group = "ae2federation", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public final class OtherScreenScaleScenario implements UIScenario {
    private static final String SWITCH = "otherScreenScale.switch";
    private static final int OPTION_SCALE = 3;

    /** Test-only stand-in for another mod's screen: sets the window's scale whenever it is laid out. */
    private static final class OwnScaleScreen extends Screen {
        private static final int SCALE = 2;
        private int layouts;

        private OwnScaleScreen() {
            super(Component.literal("Own scale"));
        }

        @Override
        protected void init() {
            layouts++;
            var window = minecraft.getWindow();
            window.setGuiScale(SCALE);
            width = window.getGuiScaledWidth();
            height = window.getGuiScaledHeight();
        }
    }

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("actual-client").guiScale(OPTION_SCALE).defaultTimeoutMs(15_000).scenarioTimeoutMs(120_000);
    }

    @Override
    public void define(ScenarioBuilder scenario) {
        scenario.timeoutMs(45_000).waitUntil("resources finish loading", context -> context.mc().getOverlay() == null)
                .frames(5)
                .server("place a Switch", OtherScreenScaleScenario::place)
                .teardownServer("remove it", OtherScreenScaleScenario::remove)
                .check("the three scales differ", context -> fixedScale(context.mc()) != OPTION_SCALE
                        && fixedScale(context.mc()) != OwnScaleScreen.SCALE)
                .step("open a screen with its own scale", context -> context.mc().setScreen(new OwnScaleScreen()))
                .frames(10)
                .check("it keeps its scale and is laid out once", context -> ownScale(context.mc(), 1))
                .step("resize the window", context -> context.mc().resizeDisplay())
                .frames(10)
                .check("it is laid out once more, by the resize only", context -> ownScale(context.mc(), 2))
                .server("open the Switch", OtherScreenScaleScenario::open)
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                .check("the Federation screen has the fixed scale", context -> scale(context.mc()) == fixedScale(context.mc()))
                .step("resize the window", context -> context.mc().resizeDisplay())
                .frames(3)
                .check("it takes the fixed scale back", context -> scale(context.mc()) == fixedScale(context.mc()))
                .step("switch to the screen with its own scale", context -> context.mc().setScreen(new OwnScaleScreen()))
                .frames(10)
                .check("that screen keeps its scale again", context -> ownScale(context.mc(), 1))
                .server("open the Switch again", OtherScreenScaleScenario::open)
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                .closeScreen()
                .frames(3)
                .check("no screen: the player's scale is back", context -> context.mc().screen == null
                        && scale(context.mc()) == OPTION_SCALE);
    }

    private static double scale(Minecraft minecraft) {
        return minecraft.getWindow().getGuiScale();
    }

    private static int fixedScale(Minecraft minecraft) {
        return FixedGuiScale.forFramebuffer(minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
    }

    private static boolean ownScale(Minecraft minecraft, int layouts) {
        return minecraft.screen instanceof OwnScaleScreen screen && screen.layouts == layouts
                && scale(minecraft) == OwnScaleScreen.SCALE;
    }

    private static void place(ServerContext context) {
        context.level().getChunk(0, 0);
        var ground = context.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 6, 8);
        context.player().connection.teleport(6.5, ground, 8.5, 0, 0);
        var at = new BlockPos(8, ground + 3, 8);
        context.put(SWITCH, at);
        context.level().setBlockAndUpdate(at, RouterRegistration.SWITCH.get().defaultBlockState());
    }

    private static void open(ServerContext context) {
        if (!FederationDomainPolicyMenu.openRouter(context.player(), context.<BlockPos>get(SWITCH))) {
            throw new IllegalStateException("the Switch's screen must open");
        }
    }

    private static void remove(ServerContext context) {
        BlockPos at = context.get(SWITCH);
        if (at != null) context.level().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
    }
}
