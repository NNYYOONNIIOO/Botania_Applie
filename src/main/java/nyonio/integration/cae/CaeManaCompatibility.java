package nyonio.integration.cae;

import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.util.item.AEItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import nyonio.ae2.ManaStack;
import nyonio.ae2.ManaStorageChannel;

public final class CaeManaCompatibility {
    private static final ResourceLocation CAE_MANA_ITEM = new ResourceLocation("crazyae", "mana_as_aestack");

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

        Item manaItem = ForgeRegistries.ITEMS.getValue(CAE_MANA_ITEM);
        IAEItemStack prototype = manaItem == null ? null : AEItemStack.fromItemStack(new ItemStack(manaItem));
        if (prototype == null) {
            return caeMonitor;
        }

        return new CaeManaMonitorAdapter(caeMonitor, manaMonitor, caeChannel, prototype);
    }
}
