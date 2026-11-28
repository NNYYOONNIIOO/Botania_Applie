package nyonio.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEInventory;
import nyonio.integration.cae.BotaniaManaInventoryAdapter;
import nyonio.integration.cae.CaeManaCompatibility;

/** Shared mana access for pools, interface cards, wireless terminals and container actions. */
public final class ManaNetworkAccess {
    private ManaNetworkAccess() {
    }

    public static IMEInventory<ManaStack> getInventory(IStorageGrid grid) {
        return grid == null ? null : CaeManaCompatibility.getBotaniaManaInventory(grid);
    }

    /** Inventory totals are not necessarily the amount a cell can extract in one operation. */
    public static long getStoredMana(IMEInventory<ManaStack> inventory, IActionSource source) {
        if (inventory == null || source == null) {
            return 0;
        }
        if (inventory instanceof BotaniaManaInventoryAdapter) {
            return ((BotaniaManaInventoryAdapter) inventory).getStoredMana(source);
        }
        ManaStack available = inventory.extractItems(new ManaStack(Long.MAX_VALUE), Actionable.SIMULATE, source);
        return available == null ? 0 : Math.max(0, available.getStackSize());
    }
}
