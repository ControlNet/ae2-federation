package space.controlnet.ae2federation.compat.data_energistics;

import com.fish_dan_.data_energistics.blockentity.trinity.TrinityDataCoreBlockEntity;
import java.lang.reflect.Field;
import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.crafting.projection.AddonCraftingCpus;

/**
 * {@link DataEnergisticsCraftingCpus}' anchor through the core of Data Energistics 3.3.5, before 3.4.0 moved it. Its
 * CPUs are read as 3.4.0's, by {@link DataEnergisticsCraftingCpusDirect}.
 */
final class DataEnergistics335CraftingCpusDirect {
    private DataEnergistics335CraftingCpusDirect() {
    }

    /** Null when the core's private removal flags cannot be read: without them no job is proven ended. */
    static AddonCraftingCpus.@Nullable Anchor anchor() {
        Field removal;
        Field quarantine;
        try {
            // Private: read by reflection, the core has no accessor for them alone.
            removal = TrinityDataCoreBlockEntity.class.getDeclaredField("cpuRemovalPrepared");
            quarantine = TrinityDataCoreBlockEntity.class.getDeclaredField("cpuRecoveryQuarantined");
        } catch (NoSuchFieldException otherVersion) {
            return null;
        }
        if (!removal.trySetAccessible() || !quarantine.trySetAccessible()) return null;
        return (anchor, craftingId) -> {
            var core = (TrinityDataCoreBlockEntity) anchor;
            // A core being removed, or one that could not verify the CPU state it was placed back with, keeps that
            // state in Data Energistics' removal journal, and its runtime can be empty meanwhile.
            if (removal.getBoolean(core) || quarantine.getBoolean(core) || !core.isOnline()) return false;
            // Busy jobs include the ones still waiting to be restored from the core's saved data.
            return !core.getCraftingRuntime().hasBusyJobs();
        };
    }
}
