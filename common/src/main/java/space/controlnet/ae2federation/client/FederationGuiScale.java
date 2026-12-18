package space.controlnet.ae2federation.client;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.client.policy.FixedGuiScale;

/**
 * Keeps Federation screens at {@link FixedGuiScale} whatever the player's GUI scale option is, and gives the option
 * back once when another screen, or none, replaces one. Every other screen's scale is left alone, since other mods set
 * their own, as FancyMenu's layouts do.
 *
 * <p>The window's own scale is switched rather than scaling the pose: mouse events, tooltips, scissor boxes and the
 * UI test driver then all agree on one logical coordinate space. This is the same space vanilla uses; only the
 * number comes from the window size instead of the option.
 */
public final class FederationGuiScale {
    /** Marks the ModularUI of a screen that uses the fixed scale. */
    public interface Fixed {
    }

    /** Whether the window has the scale of a Federation screen. */
    private static boolean applied;

    private FederationGuiScale() {
    }

    /** Before the screen is initialised, so its first layout already has the right logical size. */
    public static void onOpening(ScreenEvent.Opening event) {
        apply(Minecraft.getInstance(), event.getNewScreen());
    }

    /**
     * Every frame, because vanilla recomputes the scale from the option on window resizes, and a Federation screen then
     * takes its own back; closing to no screen fires no opening event, so the option's scale returns here.
     */
    public static void onFrame(RenderFrameEvent.Pre event) {
        var minecraft = Minecraft.getInstance();
        if (!apply(minecraft, minecraft.screen) || minecraft.screen == null) return;
        var window = minecraft.getWindow();
        minecraft.screen.resize(minecraft, window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }

    /** Gives the window the scale for a screen, if it is a Federation screen or replaces one; whether that changed it. */
    private static boolean apply(Minecraft minecraft, @Nullable Screen screen) {
        boolean fixed = isFixed(screen);
        if (!fixed && !applied) return false;
        applied = fixed;
        var window = minecraft.getWindow();
        int desired = fixed ? FixedGuiScale.forFramebuffer(window.getWidth(), window.getHeight())
                : window.calculateScale(minecraft.options.guiScale().get(), minecraft.isEnforceUnicode());
        if (window.getGuiScale() == desired) return false;
        window.setGuiScale(desired);
        return true;
    }

    static boolean isFixed(@Nullable Screen screen) {
        return screen instanceof ModularUIContainerScreen container && container.getMenu().modularUI instanceof Fixed;
    }
}
