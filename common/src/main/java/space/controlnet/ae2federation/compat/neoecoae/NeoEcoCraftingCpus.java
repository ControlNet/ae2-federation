package space.controlnet.ae2federation.compat.neoecoae;

import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.crafting.projection.AddonCraftingCpus;

/**
 * Neo ECO's crafting CPUs: getOwner, getLogic, and the logic's getLastLink and getWaitingFor. A job has ended once its
 * formed threading core neither runs it nor holds deferred CPU state, read from the private deferredInit array: any
 * deferred or quarantined slot suppresses the inference. This class only names Neo ECO's classes;
 * {@link NeoEcoCraftingCpusDirect} and, for Neo ECO 21.2, {@link NeoEco212CraftingCpusDirect} call them and are loaded
 * once one of them was seen. A Neo ECO whose API differs from both gets null.
 */
public final class NeoEcoCraftingCpus implements AddonCraftingCpus {
    private static final String CPU = "cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU";
    /** Where Neo ECO 21.2 has it. */
    private static final String CPU_212 = "cn.dancingsnow.neoecoae.crafting.execution.ECOCraftingCPU";
    private static final String HOST =
            "cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationThreadingCoreBlockEntity";

    @Override
    public @Nullable Cpu cpu(Class<?> type) {
        try {
            return switch (type.getName()) {
                case CPU -> NeoEcoCraftingCpusDirect.cpu();
                case CPU_212 -> NeoEco212CraftingCpusDirect.cpu();
                default -> null;
            };
        } catch (LinkageError otherApi) {
            return null;
        }
    }

    @Override
    public @Nullable Anchor anchor(Class<?> type) {
        if (!type.getName().equals(HOST)) return null;
        try {
            // The core's class kept its name; the CPUs it hosts tell the version.
            return switch (type.getMethod("getCpus").getReturnType().getComponentType().getName()) {
                case CPU -> NeoEcoCraftingCpusDirect.anchor();
                case CPU_212 -> NeoEco212CraftingCpusDirect.anchor();
                default -> null;
            };
        } catch (NoSuchMethodException | LinkageError otherApi) {
            return null;
        }
    }
}
