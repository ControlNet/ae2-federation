package space.controlnet.ae2federation.mixin.compat;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.storage.NetworkStorage;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import space.controlnet.ae2federation.ae2.storage.NativeStorageReentry;

/**
 * A network's own storage answers nothing while a projection of that network runs on this thread. The projection reads
 * the network's drives directly, not through its {@link NetworkStorage}, so AE2's own recursion flag is never set there:
 * a path of Storage Buses that leads back into the network (its Bus into another network's Interface, that network's
 * Bus back into its Interface) would list and offer its drives a second time. AE2 has no API for this, so each operation
 * is wrapped; the wraps chain with other mods' and change nothing while no projection of the network runs.
 */
@Mixin(NetworkStorage.class)
public abstract class NetworkStorageReentryMixin {
    @WrapMethod(method = "insert")
    private long ae2federation$insert(AEKey what, long amount, Actionable mode, IActionSource source,
            Operation<Long> original) {
        return NativeStorageReentry.entered((MEStorage) (Object) this) ? 0 : original.call(what, amount, mode, source);
    }

    @WrapMethod(method = "extract")
    private long ae2federation$extract(AEKey what, long amount, Actionable mode, IActionSource source,
            Operation<Long> original) {
        return NativeStorageReentry.entered((MEStorage) (Object) this) ? 0 : original.call(what, amount, mode, source);
    }

    @WrapMethod(method = "getAvailableStacks")
    private void ae2federation$getAvailableStacks(KeyCounter out, Operation<Void> original) {
        if (!NativeStorageReentry.entered((MEStorage) (Object) this)) original.call(out);
    }
}
