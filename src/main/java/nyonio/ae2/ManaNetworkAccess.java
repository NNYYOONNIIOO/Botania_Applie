package nyonio.ae2;

import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEInventory;
import nyonio.integration.cae.CaeManaCompatibility;

/** Shared mana access for pools, interface cards, wireless terminals and container actions. */
public final class ManaNetworkAccess {
    private ManaNetworkAccess() {
    }

    public static IMEInventory<ManaStack> getInventory(IStorageGrid grid) {
        return grid == null ? null : CaeManaCompatibility.getBotaniaManaInventory(grid);
    }
}
