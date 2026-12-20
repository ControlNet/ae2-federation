package space.controlnet.ae2federation.compat.data_energistics;

import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.crafting.projection.AddonCraftingCpus;

/**
 * Data Energistics' Trinity CPUs: a Trinity Data Core lists one {@code TrinityDataCoreVirtualCpu} for each running
 * job. Its core and its job's link are private and read by reflection; how much it waits for is public. A job has ended
 * once the loaded, online core's runtime has no busy job, counting jobs still waiting to be restored from the core's
 * saved data, and none of the core's CPU state is parked in Data Energistics' removal journal instead. This class only
 * names Data Energistics' classes; {@link DataEnergisticsCraftingCpusDirect} and, for Data Energistics 3.3.5, whose
 * core is in another package, {@link DataEnergistics335CraftingCpusDirect} call them and are loaded once one of them
 * was seen. A Data Energistics whose API differs from both gets null.
 */
public final class DataEnergisticsCraftingCpus implements AddonCraftingCpus {
    private static final String CPU =
            "com.fish_dan_.data_energistics.common.crafting.trinity.execution.cpu.TrinityDataCoreVirtualCpu";
    private static final String HOST =
            "com.fish_dan_.data_energistics.common.blockentity.trinity.TrinityDataCoreBlockEntity";
    /** Where Data Energistics 3.3.5 has it. */
    private static final String HOST_335 =
            "com.fish_dan_.data_energistics.blockentity.trinity.TrinityDataCoreBlockEntity";

    @Override
    public @Nullable Cpu cpu(Class<?> type) {
        if (!type.getName().equals(CPU)) return null;
        try {
            return DataEnergisticsCraftingCpusDirect.cpu();
        } catch (LinkageError otherApi) {
            return null;
        }
    }

    @Override
    public @Nullable Anchor anchor(Class<?> type) {
        try {
            return switch (type.getName()) {
                case HOST -> DataEnergisticsCraftingCpusDirect.anchor();
                case HOST_335 -> DataEnergistics335CraftingCpusDirect.anchor();
                default -> null;
            };
        } catch (LinkageError otherApi) {
            return null;
        }
    }
}
