package space.controlnet.ae2federation.compat.data_energistics;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import com.fish_dan_.data_energistics.common.blockentity.trinity.TrinityDataCoreBlockEntity;
import com.fish_dan_.data_energistics.common.crafting.trinity.execution.cpu.TrinityDataCoreVirtualCpu;
import java.lang.reflect.Field;
import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.crafting.projection.AddonCraftingCpus;

/**
 * {@link DataEnergisticsCraftingCpus} through Data Energistics' own types; loaded only after one of its classes was
 * seen.
 */
final class DataEnergisticsCraftingCpusDirect {
    private DataEnergisticsCraftingCpusDirect() {
    }

    /** Null when the CPU's private host, logic, job or link cannot be read: without them no job is watched. */
    static AddonCraftingCpus.@Nullable Cpu cpu() {
        Field host;
        Field logic;
        Field job;
        Field link;
        try {
            // Private: read by reflection, the CPU has no public accessor for its core or its job's link. The logic
            // and job classes are not public, so their fields are found through the field types.
            host = TrinityDataCoreVirtualCpu.class.getDeclaredField("host");
            logic = TrinityDataCoreVirtualCpu.class.getDeclaredField("logic");
            job = logic.getType().getDeclaredField("job");
            link = job.getType().getDeclaredField("link");
        } catch (NoSuchFieldException otherVersion) {
            return null;
        }
        if (!host.trySetAccessible() || !logic.trySetAccessible() || !job.trySetAccessible()
                || !link.trySetAccessible()) return null;
        return new AddonCraftingCpus.Cpu() {
            @Override
            public Object owner(ICraftingCPU cpu) throws IllegalAccessException {
                return host.get(cpu);
            }

            @Override
            public @Nullable Object lastLink(ICraftingCPU cpu) throws IllegalAccessException {
                var current = job.get(logic.get(cpu));
                return current == null ? null : link.get(current);
            }

            @Override
            public long waitingFor(ICraftingCPU cpu, AEKey key) {
                var waiting = ((TrinityDataCoreVirtualCpu) cpu).getWaitingFor(key);
                return waiting.bitLength() < Long.SIZE ? waiting.longValue() : Long.MAX_VALUE;
            }
        };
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
