package nyonio.integration.cae;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IBaseMonitor;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IMEMonitorHandlerReceiver;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import nyonio.ae2.ManaStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/** Presents Botania Applie's long-valued mana monitor through CrazyAE's item-backed channel. */
public final class CaeManaMonitorAdapter implements IMEMonitor<IAEItemStack> {
    private final IMEMonitor<IAEItemStack> caeMonitor;
    private final IMEMonitor<ManaStack> manaMonitor;
    private final IStorageChannel<IAEItemStack> caeChannel;
    private final IAEItemStack manaPrototype;
    private final Map<IMEMonitorHandlerReceiver<IAEItemStack>, ListenerPair> listeners = new IdentityHashMap<>();

    public CaeManaMonitorAdapter(IMEMonitor<IAEItemStack> caeMonitor,
                                 IMEMonitor<ManaStack> manaMonitor,
                                 IStorageChannel<IAEItemStack> caeChannel,
                                 IAEItemStack manaPrototype) {
        this.caeMonitor = caeMonitor;
        this.manaMonitor = manaMonitor;
        this.caeChannel = caeChannel;
        this.manaPrototype = manaPrototype;
    }

    @Override
    public IAEItemStack injectItems(IAEItemStack input, Actionable mode, IActionSource source) {
        if (input == null || input.getStackSize() <= 0 || !isMana(input)) {
            return caeMonitor == null ? input : caeMonitor.injectItems(input, mode, source);
        }

        IAEItemStack remainder = caeMonitor == null ? input.copy()
                : caeMonitor.injectItems(input.copy(), mode, source);
        if (remainder == null || remainder.getStackSize() <= 0) {
            return null;
        }

        if (manaMonitor == null) {
            return remainder;
        }
        ManaStack manaRemainder = manaMonitor.injectItems(new ManaStack(remainder.getStackSize()), mode, source);
        return manaRemainder == null || manaRemainder.getStackSize() <= 0
                ? null : withAmount(remainder, manaRemainder.getStackSize());
    }

    @Override
    public IAEItemStack extractItems(IAEItemStack request, Actionable mode, IActionSource source) {
        if (request == null || request.getStackSize() <= 0 || !isMana(request)) {
            return caeMonitor == null ? null : caeMonitor.extractItems(request, mode, source);
        }

        long extracted = 0;
        if (caeMonitor != null) {
            IAEItemStack caeExtracted = caeMonitor.extractItems(request.copy(), mode, source);
            if (caeExtracted != null) {
                extracted = Math.min(request.getStackSize(), Math.max(0, caeExtracted.getStackSize()));
            }
        }

        long remaining = request.getStackSize() - extracted;
        if (remaining > 0 && manaMonitor != null) {
            ManaStack manaExtracted = manaMonitor.extractItems(new ManaStack(remaining), mode, source);
            if (manaExtracted != null) {
                extracted += Math.min(remaining, Math.max(0, manaExtracted.getStackSize()));
            }
        }
        return extracted == 0 ? null : withAmount(request, extracted);
    }

    @Override
    public IItemList<IAEItemStack> getAvailableItems(IItemList<IAEItemStack> out) {
        if (caeMonitor != null) {
            caeMonitor.getAvailableItems(out);
        }
        if (manaMonitor != null && manaPrototype != null) {
            ManaStack mana = manaMonitor.getStorageList().getFirstItem();
            if (mana != null && mana.getStackSize() > 0) {
                IAEItemStack existing = out.findPrecise(manaPrototype);
                long stored = existing == null ? 0 : Math.max(0, existing.getStackSize());
                long addition = Math.min(mana.getStackSize(), Long.MAX_VALUE - stored);
                if (addition > 0) {
                    out.add(withAmount(manaPrototype, addition));
                }
            }
        }
        return out;
    }

    @Override
    public IItemList<IAEItemStack> getStorageList() {
        return getAvailableItems(caeChannel.createList());
    }

    @Override
    public IStorageChannel<IAEItemStack> getChannel() {
        return caeChannel;
    }

    @Override
    public AccessRestriction getAccess() {
        AccessRestriction access = caeMonitor == null ? AccessRestriction.NO_ACCESS : caeMonitor.getAccess();
        if (manaMonitor != null) {
            access = access.addPermissions(manaMonitor.getAccess());
        }
        return access;
    }

    @Override
    public boolean isPrioritized(IAEItemStack input) {
        if (caeMonitor != null && caeMonitor.isPrioritized(input)) {
            return true;
        }
        return manaMonitor != null && isMana(input)
                && manaMonitor.isPrioritized(new ManaStack(input.getStackSize()));
    }

    @Override
    public boolean canAccept(IAEItemStack input) {
        if (caeMonitor != null && caeMonitor.canAccept(input)) {
            return true;
        }
        return manaMonitor != null && isMana(input)
                && manaMonitor.canAccept(new ManaStack(input.getStackSize()));
    }

    @Override
    public int getPriority() {
        return caeMonitor == null ? 0 : caeMonitor.getPriority();
    }

    @Override
    public int getSlot() {
        return caeMonitor == null ? 0 : caeMonitor.getSlot();
    }

    @Override
    public boolean validForPass(int pass) {
        return caeMonitor != null && caeMonitor.validForPass(pass)
                || manaMonitor != null && manaMonitor.validForPass(pass);
    }

    @Override
    public void addListener(IMEMonitorHandlerReceiver<IAEItemStack> listener, Object verificationToken) {
        removeListener(listener);
        ListenerPair pair = new ListenerPair(listener);
        listeners.put(listener, pair);
        if (caeMonitor != null) {
            caeMonitor.addListener(pair.caeListener, verificationToken);
        }
        if (manaMonitor != null) {
            manaMonitor.addListener(pair.manaListener, verificationToken);
        }
    }

    @Override
    public void removeListener(IMEMonitorHandlerReceiver<IAEItemStack> listener) {
        ListenerPair pair = listeners.remove(listener);
        if (pair == null) {
            return;
        }
        if (caeMonitor != null) {
            caeMonitor.removeListener(pair.caeListener);
        }
        if (manaMonitor != null) {
            manaMonitor.removeListener(pair.manaListener);
        }
    }

    private boolean isMana(IAEItemStack stack) {
        return stack != null && manaPrototype != null
                && stack.getItem() == manaPrototype.getItem()
                && stack.getItemDamage() == manaPrototype.getItemDamage();
    }

    private static IAEItemStack withAmount(IAEItemStack basis, long amount) {
        return basis.copy().setStackSize(amount);
    }

    private final class ListenerPair {
        private final IMEMonitorHandlerReceiver<IAEItemStack> delegate;
        private final IMEMonitorHandlerReceiver<IAEItemStack> caeListener = new IMEMonitorHandlerReceiver<IAEItemStack>() {
            @Override public boolean isValid(Object token) { return delegate.isValid(token); }
            @Override public void postChange(IBaseMonitor<IAEItemStack> monitor, Iterable<IAEItemStack> change, IActionSource source) {
                delegate.postChange(CaeManaMonitorAdapter.this, change, source);
            }
            @Override public void onListUpdate() { delegate.onListUpdate(); }
        };
        private final IMEMonitorHandlerReceiver<ManaStack> manaListener = new IMEMonitorHandlerReceiver<ManaStack>() {
            @Override public boolean isValid(Object token) { return delegate.isValid(token); }
            @Override public void postChange(IBaseMonitor<ManaStack> monitor, Iterable<ManaStack> change, IActionSource source) {
                ArrayList<IAEItemStack> converted = new ArrayList<>();
                for (ManaStack stack : change) {
                    if (stack != null && stack.getStackSize() != 0 && manaPrototype != null) {
                        converted.add(withAmount(manaPrototype, stack.getStackSize()));
                    }
                }
                if (!converted.isEmpty()) {
                    delegate.postChange(CaeManaMonitorAdapter.this, converted, source);
                }
            }
            @Override public void onListUpdate() { delegate.onListUpdate(); }
        };

        private ListenerPair(IMEMonitorHandlerReceiver<IAEItemStack> delegate) {
            this.delegate = delegate;
        }
    }
}
