package nyonio.mixin.cae;

import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import nyonio.integration.cae.CaeManaCompatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "dev.beecube31.crazyae2.common.tile.botania.TileBotaniaMechanicalMachineBase", remap = false)
public abstract class MixinCaeMechanicalManaMachines {
    @Redirect(
            method = "tryUseMana",
            at = @At(value = "INVOKE", target = "Lappeng/api/networking/storage/IStorageGrid;getInventory(Lappeng/api/storage/IStorageChannel;)Lappeng/api/storage/IMEMonitor;"),
            remap = false
    )
    @SuppressWarnings("unchecked")
    private IMEMonitor<IAEItemStack> botaniaApplie$bridgeMana(IStorageGrid grid,
                                                              IStorageChannel<?> channel) {
        return CaeManaCompatibility.getManaInventory(
                grid, (IStorageChannel<IAEItemStack>) channel);
    }
}
