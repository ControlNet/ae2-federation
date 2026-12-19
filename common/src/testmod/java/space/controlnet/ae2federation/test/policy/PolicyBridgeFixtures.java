package space.controlnet.ae2federation.test.policy;

import appeng.api.networking.IGrid;
import appeng.api.parts.PartHelper;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import space.controlnet.ae2federation.bridge.BridgeRegistration;
import space.controlnet.ae2federation.bridge.MultipartBridgePart;
import space.controlnet.ae2federation.domain.FederationDomainRegistryAccess;
import space.controlnet.ae2federation.identity.NetworkId;
import space.controlnet.ae2federation.test.bridge.BridgeFixtures;
import space.controlnet.ae2federation.test.storage.InvalidSecondCallbackProvider;
import space.controlnet.ae2federation.bridge.BridgeRightClickContext;
import space.controlnet.ae2federation.bridge.BridgeOperationalReason;

public final class PolicyBridgeFixtures implements AutoCloseable {
    private final GameTestHelper helper;
    private final BridgeFixtures bridges;
    private final BlockPos firstPosition;
    private final BlockPos secondPosition;
    private final boolean withProviderFluidChest;
    private MultipartBridgePart first;
    private MultipartBridgePart second;
    private final InvalidSecondCallbackProvider callbackProbe = new InvalidSecondCallbackProvider();

    public PolicyBridgeFixtures(GameTestHelper helper, BlockPos firstPosition) {
        this(helper, firstPosition, false);
    }

    public PolicyBridgeFixtures(GameTestHelper helper, BlockPos firstPosition, boolean withProviderFluidChest) {
        this.helper = helper;
        this.firstPosition = firstPosition;
        this.withProviderFluidChest = withProviderFluidChest;
        secondPosition = firstPosition.east();
        bridges = new BridgeFixtures(helper);
        bridges.nativePorts().placeCable(firstPosition, AEColor.RED);
        bridges.nativePorts().placeCable(secondPosition, AEColor.RED);
        bridges.nativePorts().placeChest(firstPosition.south());
        bridges.nativePorts().placeCable(firstPosition.north(), AEColor.BLUE);
        bridges.nativePorts().placeCable(secondPosition.north(), AEColor.BLUE);
        bridges.nativePorts().placeChest(firstPosition.north(2));
        if (withProviderFluidChest) {
            bridges.nativePorts().placeChest(secondPosition.north(2));
        }
    }

    public String settlementDiagnostics() {
        var main = mainGrid();
        var outer = outerGrid();
        return "main=" + (main == null ? "absent" : main.getService(
                space.controlnet.ae2federation.identity.NetworkIdentityService.class).settlement())
                + " outer=" + (outer == null ? "absent" : outer.getService(
                space.controlnet.ae2federation.identity.NetworkIdentityService.class).settlement());
    }

    public boolean networksSettled() {
        return FederationDomainRegistryAccess.confirmedNetworkId(mainGrid()).isPresent()
                && FederationDomainRegistryAccess.confirmedNetworkId(outerGrid()).isPresent();
    }

    public void installStorageCells() {
        installStorageCells(true);
    }

    /**
     * Without {@code outerPowered} the outer network gets no energy cell of its own; it runs only once an ME power rule
     * pools it with the main network's.
     */
    public void installStorageCells(boolean outerPowered) {
        helper.setBlock(firstPosition.south().below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        if (outerPowered) helper.setBlock(firstPosition.north(2).below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.<MEChestBlockEntity>getBlockEntity(firstPosition.south()).setCell(AEItems.ITEM_CELL_1K.stack());
        helper.<MEChestBlockEntity>getBlockEntity(firstPosition.north(2)).setCell(AEItems.ITEM_CELL_1K.stack());
        if (withProviderFluidChest) {
            if (outerPowered) helper.setBlock(secondPosition.north(2).below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
            providerFluidChest().setCell(AEItems.FLUID_CELL_1K.stack());
        } else {
            bridges.nativePorts().createStorageProvider(Direction.SOUTH, secondPosition.north(2), callbackProbe);
        }
    }

    /** Gives the outer network an energy cell of its own after {@code installStorageCells(false)}. */
    public void powerOuter() {
        helper.setBlock(firstPosition.north(2).below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
    }

    public MultipartBridgePart placeFirstBridge() {
        first = bridges.placeBridge(firstPosition, Direction.NORTH);
        return first;
    }

    public MultipartBridgePart placeSecondBridge() {
        second = bridges.placeBridge(secondPosition, Direction.NORTH);
        return second;
    }

    public boolean firstBridgeReady() {
        return bridgeReady(first);
    }

    public void refreshFirstBridge() {
        first.onNeighborChanged(helper.getLevel(), helper.absolutePos(firstPosition),
                helper.absolutePos(firstPosition.north()));
    }

    public boolean secondBridgeReady() {
        return bridgeReady(second);
    }

    public void refreshSecondBridge() {
        second.onNeighborChanged(helper.getLevel(), helper.absolutePos(secondPosition),
                helper.absolutePos(secondPosition.north()));
    }

    /**
     * Saves the first Bridge's cable bus, replaces the block and loads the saved data into the new one in the same
     * tick, as a chunk load restores it: the new Bridge part reads its NBT before its nodes join a Grid.
     *
     * @return the saved cable bus data
     */
    public CompoundTag reloadFirstBridgeHost() {
        var registries = helper.getLevel().registryAccess();
        var state = helper.getBlockState(firstPosition);
        var saved = helper.getLevel().getBlockEntity(helper.absolutePos(firstPosition)).saveWithFullMetadata(registries);
        helper.setBlock(firstPosition, Blocks.AIR);
        helper.setBlock(firstPosition, state);
        helper.getLevel().getBlockEntity(helper.absolutePos(firstPosition)).loadWithComponents(saved, registries);
        refreshFirstBridgePart();
        return saved;
    }

    /** Finds the first Bridge part again after its cable bus was reloaded; the old part object is dead. */
    public void refreshFirstBridgePart() {
        first = PartHelper.getPart(BridgeRegistration.BRIDGE.get(), helper.getLevel(),
                helper.absolutePos(firstPosition), Direction.NORTH);
        helper.assertTrue(first != null, "The reloaded cable bus must restore the Bridge part");
    }

    public void removeFirstBridge() {
        helper.assertTrue(first.getHost().removePart(first), "Original Bridge part must be removed from its AE2 host");
    }

    public void removeSecondBridge() {
        helper.assertTrue(second.getHost().removePart(second), "Redundant Bridge part must be removed from its AE2 host");
    }

    public MEChestBlockEntity providerChest() {
        return helper.getBlockEntity(firstPosition.north(2));
    }

    public MEChestBlockEntity providerFluidChest() {
        if (!withProviderFluidChest) {
            throw new IllegalStateException("Provider fluid chest is not installed");
        }
        return helper.getBlockEntity(secondPosition.north(2));
    }

    public MEChestBlockEntity consumerChest() {
        return helper.getBlockEntity(firstPosition.south());
    }

    public void replaceCallbackProbeWithSecondChest() {
        helper.setBlock(secondPosition.north(2), AEBlocks.ME_CHEST.block());
        secondProviderChest().setCell(AEItems.ITEM_CELL_1K.stack());
    }

    public MEChestBlockEntity secondProviderChest() {
        return helper.getBlockEntity(secondPosition.north(2));
    }

    /** Adds a native node storage provider to the provider (outer) Grid, west of its first cable. */
    public appeng.api.networking.IManagedGridNode addOuterStorageProvider(appeng.api.storage.IStorageProvider provider) {
        return bridges.nativePorts().createStorageProvider(Direction.EAST, firstPosition.north().west(), provider);
    }

    /**
     * The native AE2 alternative to a Bridge: an ME Storage Bus on the consumer (main) cable facing an ME Interface on
     * the provider (outer) cable, where the first Bridge would go.
     */
    public void placeNativeStorageBusToInterface() {
        var bus = appeng.api.parts.PartHelper.setPart(helper.getLevel(), helper.absolutePos(firstPosition),
                Direction.NORTH, null, appeng.core.definitions.AEParts.STORAGE_BUS.asItem());
        var face = appeng.api.parts.PartHelper.setPart(helper.getLevel(), helper.absolutePos(firstPosition.north()),
                Direction.SOUTH, null, appeng.core.definitions.AEParts.INTERFACE.asItem());
        helper.assertTrue(bus != null && face != null, "Native Storage Bus and Interface parts must be placeable");
    }

    /**
     * The same the other way round, west of the first cables: an ME Storage Bus on the provider (outer) network facing
     * an unconfigured ME Interface of the consumer (main) network, so each network's Bus reads the other's storage.
     */
    public void placeNativeStorageBusBack() {
        bridges.nativePorts().placeCable(firstPosition.west(), AEColor.RED);
        bridges.nativePorts().placeCable(firstPosition.north().west(), AEColor.BLUE);
        var face = appeng.api.parts.PartHelper.setPart(helper.getLevel(), helper.absolutePos(firstPosition.west()),
                Direction.NORTH, null, appeng.core.definitions.AEParts.INTERFACE.asItem());
        var bus = appeng.api.parts.PartHelper.setPart(helper.getLevel(), helper.absolutePos(firstPosition.north().west()),
                Direction.SOUTH, null, appeng.core.definitions.AEParts.STORAGE_BUS.asItem());
        helper.assertTrue(bus != null && face != null, "Native Storage Bus and Interface parts must be placeable");
    }

    public InvalidSecondCallbackProvider callbackProbe() {
        return callbackProbe;
    }

    public void removeProviderChest() {
        helper.setBlock(firstPosition.north(2), Blocks.AIR);
    }

    public IGrid mainGrid() {
        return bridges.nativePorts().exposedNode(firstPosition, Direction.UP).getGrid();
    }

    public IGrid outerGrid() {
        return bridges.nativePorts().exposedNode(firstPosition.north(), Direction.UP).getGrid();
    }

    public NetworkId mainNetwork() {
        return FederationDomainRegistryAccess.confirmedNetworkId(mainGrid()).orElseThrow();
    }

    public NetworkId outerNetwork() {
        return FederationDomainRegistryAccess.confirmedNetworkId(outerGrid()).orElseThrow();
    }

    public int firstBridgeIdentity() {
        return System.identityHashCode(first);
    }

    public int secondBridgeIdentity() {
        return System.identityHashCode(second);
    }

    public BridgeRightClickContext firstBridgeContext() {
        if (!firstBridgeReady()) {
            throw new IllegalStateException("First Bridge is not ready");
        }
        return new BridgeRightClickContext(helper.absolutePos(firstPosition), Direction.NORTH,
                BridgeOperationalReason.VALID, mainGrid(), outerGrid());
    }

    private boolean bridgeReady(MultipartBridgePart bridge) {
        if (bridge == null || bridge.membershipCandidate().isEmpty()) {
            return false;
        }
        var mainFederationDomains = FederationDomainRegistryAccess.get(helper.getLevel()).federationdomainsFor(mainNetwork());
        var outerFederationDomains = FederationDomainRegistryAccess.get(helper.getLevel()).federationdomainsFor(outerNetwork());
        return mainFederationDomains.stream().anyMatch(outerFederationDomains::contains);
    }

    @Override
    public void close() {
        bridges.close();
    }
}
