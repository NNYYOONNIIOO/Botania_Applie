package nyonio.integration.cae;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import nyonio.ae2.ManaStack;
import nyonio.ae2.ManaStorageChannel;

/** Reads and writes both physical cell channels without mounting any cell a second time. */
public final class BotaniaManaInventoryAdapter implements IMEInventory<ManaStack> {
    private final IMEInventory<ManaStack> manaInventory;
    private final IMEInventory<IAEItemStack> caeInventory;
    private final IAEItemStack manaPrototype;

    public BotaniaManaInventoryAdapter(IMEInventory<ManaStack> manaInventory,
                                       IMEInventory<IAEItemStack> caeInventory,
                                       IAEItemStack manaPrototype) {
        this.manaInventory = manaInventory;
        this.caeInventory = caeInventory;
        this.manaPrototype = manaPrototype;
    }

    @Override
    public ManaStack injectItems(ManaStack input, Actionable mode, IActionSource source) {
        if (input == null || input.getStackSize() <= 0) {
            return input;
        }

        ManaStack remainder = manaInventory == null ? input.copy()
                : manaInventory.injectItems(input.copy(), mode, source);
        if (remainder == null || remainder.getStackSize() <= 0) {
            return null;
        }
        if (caeInventory == null || manaPrototype == null) {
            return remainder;
        }

        IAEItemStack caeRemainder = caeInventory.injectItems(
                toCaeStack(remainder.getStackSize()), mode, source);
        return caeRemainder == null || caeRemainder.getStackSize() <= 0
                ? null : new ManaStack(caeRemainder.getStackSize());
    }

    @Override
    public ManaStack extractItems(ManaStack request, Actionable mode, IActionSource source) {
        if (request == null || request.getStackSize() <= 0) {
            return null;
        }

        long extracted = 0;
        if (manaInventory != null) {
            ManaStack nativeExtracted = manaInventory.extractItems(request.copy(), mode, source);
            if (nativeExtracted != null) {
                extracted = Math.min(request.getStackSize(), Math.max(0, nativeExtracted.getStackSize()));
            }
        }
        long remaining = request.getStackSize() - extracted;
        if (remaining > 0 && caeInventory != null && manaPrototype != null) {
            IAEItemStack caeExtracted = caeInventory.extractItems(toCaeStack(remaining), mode, source);
            if (caeExtracted != null) {
                extracted += Math.min(remaining, Math.max(0, caeExtracted.getStackSize()));
            }
        }
        return extracted == 0 ? null : new ManaStack(extracted);
    }

    public long getStoredMana(IActionSource source) {
        long stored = 0;
        if (manaInventory != null) {
            ManaStack nativeMana = manaInventory.extractItems(new ManaStack(Long.MAX_VALUE),
                    Actionable.SIMULATE, source);
            if (nativeMana != null) {
                stored = Math.max(0, nativeMana.getStackSize());
            }
        }
        if (caeInventory != null && manaPrototype != null) {
            // A one-unit simulation checks AE2's extraction permissions, not the inventory
            // total. CrazyAE cells use BasicCellInventory, whose per-call extraction is int-capped.
            IAEItemStack readable = caeInventory.extractItems(toCaeStack(1), Actionable.SIMULATE, source);
            if (readable != null && readable.getStackSize() > 0) {
                IItemList<IAEItemStack> caeItems = caeInventory.getAvailableItems(
                        caeInventory.getChannel().createList());
                IAEItemStack caeMana = caeItems.findPrecise(manaPrototype);
                if (caeMana != null && caeMana.getStackSize() > 0) {
                    stored += Math.min(caeMana.getStackSize(), Long.MAX_VALUE - stored);
                }
            }
        }
        return stored;
    }

    @Override
    public IItemList<ManaStack> getAvailableItems(IItemList<ManaStack> out) {
        if (manaInventory != null) {
            manaInventory.getAvailableItems(out);
        }
        if (caeInventory != null && manaPrototype != null) {
            IItemList<IAEItemStack> caeItems = caeInventory.getAvailableItems(
                    caeInventory.getChannel().createList());
            IAEItemStack caeMana = caeItems.findPrecise(manaPrototype);
            if (caeMana != null && caeMana.getStackSize() > 0) {
                ManaStack existing = out.getFirstItem();
                long stored = existing == null ? 0 : Math.max(0, existing.getStackSize());
                long addition = Math.min(caeMana.getStackSize(), Long.MAX_VALUE - stored);
                if (addition > 0) {
                    out.add(new ManaStack(addition));
                }
            }
        }
        return out;
    }

    @Override
    public IStorageChannel<ManaStack> getChannel() {
        return ManaStorageChannel.INSTANCE;
    }

    private IAEItemStack toCaeStack(long amount) {
        return manaPrototype.copy().setStackSize(amount);
    }
}
