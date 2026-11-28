package nyonio.integration.cae;

import appeng.api.AEApi;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.util.item.AEItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import nyonio.ae2.ManaStack;
import nyonio.ae2.ManaStorageChannel;

public final class CaeManaCompatibility {
    private static final ResourceLocation CAE_MANA_ITEM = new ResourceLocation("crazyae", "mana_as_aestack");
    private static final String CAE_MANA_CHANNEL = "dev.beecube31.crazyae2.core.api.storage.ManaChannel";
    private static IStorageChannel<IAEItemStack> cachedCaeChannel;
    private static IAEItemStack cachedManaPrototype;

    private CaeManaCompatibility() {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static IMEMonitor<IAEItemStack> getManaInventory(IStorageGrid grid,
                                                            IStorageChannel<IAEItemStack> caeChannel) {
        IMEMonitor<IAEItemStack> caeMonitor = grid.getInventory(caeChannel);

        IMEMonitor<ManaStack> manaMonitor = grid.getInventory(ManaStorageChannel.INSTANCE);
        if (manaMonitor == null) {
            return caeMonitor;
        }

        IAEItemStack prototype = getManaPrototype();
        if (prototype == null) {
            return caeMonitor;
        }

        return new CaeManaMonitorAdapter(caeMonitor, manaMonitor, caeChannel, prototype);
    }

    public static IMEInventory<ManaStack> getBotaniaManaInventory(IStorageGrid grid) {
        // Always query the two raw monitors, never the opposite adapter: no recursive bridge
        // and no duplicated cell inventories or stored-mana snapshots.
        IMEMonitor<ManaStack> manaMonitor = grid.getInventory(ManaStorageChannel.INSTANCE);
        IAEItemStack prototype = getManaPrototype();
        if (prototype == null) {
            return manaMonitor;
        }
        IStorageChannel<IAEItemStack> caeChannel = getCaeChannel();
        if (caeChannel == null) {
            return manaMonitor;
        }
        IMEMonitor<IAEItemStack> caeMonitor = grid.getInventory(caeChannel);
        return caeMonitor == null ? manaMonitor
                : new BotaniaManaInventoryAdapter(manaMonitor, caeMonitor, prototype);
    }

    private static IAEItemStack getManaPrototype() {
        if (cachedManaPrototype == null) {
            Item manaItem = ForgeRegistries.ITEMS.getValue(CAE_MANA_ITEM);
            if (manaItem != null) {
                cachedManaPrototype = AEItemStack.fromItemStack(new ItemStack(manaItem));
            }
        }
        return cachedManaPrototype;
    }

    @SuppressWarnings("unchecked")
    private static IStorageChannel<IAEItemStack> getCaeChannel() {
        if (cachedCaeChannel == null) {
            // Use AE2's public channel registry. CrazyAE stays optional without reflection
            // or a compile-time dependency on any of its classes.
            for (IStorageChannel<? extends IAEStack<?>> channel : AEApi.instance().storage().storageChannels()) {
                if (CAE_MANA_CHANNEL.equals(channel.getClass().getName())) {
                    cachedCaeChannel = (IStorageChannel<IAEItemStack>) channel;
                    break;
                }
            }
        }
        return cachedCaeChannel;
    }
}
