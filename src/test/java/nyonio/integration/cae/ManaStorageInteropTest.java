package nyonio.integration.cae;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import net.minecraft.item.Item;
import nyonio.ae2.ManaNetworkAccess;
import nyonio.ae2.ManaStack;
import nyonio.ae2.ManaStorageChannel;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Stateful inventories verify conservation, not just that a monitor method was called. */
public class ManaStorageInteropTest {
    @Test
    public void botaniaConsumerCanReadAndDrainCaeOnlyCells() {
        Storage storage = new Storage(0, 0, 1000, 500);

        assertEquals(500, storage.botania.extractItems(new ManaStack(1000),
                Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(500, storage.caeStored.get());
        assertEquals(120, storage.botania.extractItems(new ManaStack(120),
                Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(380, storage.caeStored.get());
        assertEquals(0, storage.nativeStored.get());
    }

    @Test
    public void botaniaConsumerCanFillCaeOnlyCells() {
        Storage storage = new Storage(0, 0, 1000, 0);

        assertNull(storage.botania.injectItems(new ManaStack(250), Actionable.SIMULATE, storage.source));
        assertEquals(0, storage.caeStored.get());
        assertNull(storage.botania.injectItems(new ManaStack(250), Actionable.MODULATE, storage.source));
        assertEquals(250, storage.caeStored.get());
        assertEquals(0, storage.nativeStored.get());
    }

    @Test
    public void mixedInjectionOnlyForwardsUnacceptedMana() {
        Storage storage = new Storage(60, 40, 100, 50);
        ManaStack input = new ManaStack(100);

        assertEquals(30, storage.botania.injectItems(input, Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(40, storage.nativeStored.get());
        assertEquals(50, storage.caeStored.get());
        assertEquals(30, storage.botania.injectItems(input, Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(60, storage.nativeStored.get());
        assertEquals(100, storage.caeStored.get());
        assertEquals(100, input.getStackSize());
    }

    @Test
    public void mixedExtractionOnlyForwardsMissingMana() {
        Storage storage = new Storage(100, 25, 100, 80);
        ManaStack request = new ManaStack(200);

        assertEquals(105, storage.botania.extractItems(request, Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(25, storage.nativeStored.get());
        assertEquals(80, storage.caeStored.get());
        assertEquals(105, storage.botania.extractItems(request, Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(0, storage.nativeStored.get());
        assertEquals(0, storage.caeStored.get());
        assertEquals(200, request.getStackSize());
        assertNull(storage.botania.extractItems(request, Actionable.MODULATE, storage.source));
    }

    @Test
    public void poolStyleCapacityQueryIncludesBothCellTypesWithoutChangingThem() {
        Storage storage = new Storage(100, 25, 200, 75);
        long stored = ManaNetworkAccess.getStoredMana(storage.botania, storage.source);
        ManaStack rejected = storage.botania.injectItems(new ManaStack(Long.MAX_VALUE),
                Actionable.SIMULATE, storage.source);
        long available = Long.MAX_VALUE - rejected.getStackSize();

        assertEquals(100, stored);
        assertEquals(200, available);
        assertEquals(300, stored + available);
        assertEquals(100, storage.botania.getAvailableItems(ManaStorageChannel.INSTANCE.createList())
                .getFirstItem().getStackSize());
        assertEquals(25, storage.nativeStored.get());
        assertEquals(75, storage.caeStored.get());
    }

    @Test
    public void transferAmountsAreNotTruncatedToInt() {
        Storage storage = new Storage(5_000_000_000L, 3_000_000_000L, 11_000_000_000L, 8_000_000_000L);

        assertEquals(9_000_000_000L, storage.botania.extractItems(new ManaStack(9_000_000_000L),
                Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(11_000_000_000L, storage.botania.getAvailableItems(ManaStorageChannel.INSTANCE.createList())
                .getFirstItem().getStackSize());
        assertEquals(9_000_000_000L, storage.botania.extractItems(new ManaStack(9_000_000_000L),
                Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(0, storage.nativeStored.get());
        assertEquals(2_000_000_000L, storage.caeStored.get());
    }

    @Test
    public void caeConsumerCanMoveBotaniaDiskManaIntoCaeDisk() {
        Storage from = new Storage(1000, 400, 0, 0);
        Storage to = new Storage(0, 0, 1000, 0);
        IAEItemStack extracted = from.cae.extractItems(stack(300, from.manaItem), Actionable.MODULATE, from.source);

        assertEquals(300, extracted.getStackSize());
        assertNull(to.botania.injectItems(new ManaStack(extracted.getStackSize()), Actionable.MODULATE, to.source));
        assertEquals(100, from.nativeStored.get());
        assertEquals(300, to.caeStored.get());
    }

    @Test
    public void botaniaConsumerCanMoveCaeDiskManaIntoBotaniaDisk() {
        Storage from = new Storage(0, 0, 1000, 400);
        Storage to = new Storage(1000, 0, 0, 0);
        ManaStack extracted = from.botania.extractItems(new ManaStack(300), Actionable.MODULATE, from.source);

        assertEquals(300, extracted.getStackSize());
        assertNull(to.cae.injectItems(stack(extracted.getStackSize(), to.manaItem), Actionable.MODULATE, to.source));
        assertEquals(100, from.caeStored.get());
        assertEquals(300, to.nativeStored.get());
    }

    @Test
    public void repeatedCrossAdapterTransfersNeverDuplicateOrLoseMana() {
        Storage storage = new Storage(100, 80, 100, 20);
        for (int i = 0; i < 100; i++) {
            IAEItemStack extracted = storage.cae.extractItems(stack(25, storage.manaItem),
                    Actionable.MODULATE, storage.source);
            assertEquals(25, extracted.getStackSize());
            assertEquals(75, storage.nativeStored.get() + storage.caeStored.get());
            assertNull(storage.botania.injectItems(new ManaStack(extracted.getStackSize()),
                    Actionable.MODULATE, storage.source));
            assertEquals(100, storage.nativeStored.get() + storage.caeStored.get());
        }
    }

    @Test
    public void fullCellsRejectManaInsteadOfDiscardingIt() {
        Storage storage = new Storage(30, 30, 20, 20);
        assertEquals(10, storage.botania.injectItems(new ManaStack(10),
                Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(50, storage.nativeStored.get() + storage.caeStored.get());
    }

    @Test
    public void absentCaeInventoryLeavesNativeStorageUsable() {
        Storage storage = new Storage(100, 0, 0, 0);
        BotaniaManaInventoryAdapter nativeOnly = new BotaniaManaInventoryAdapter(storage.nativeMonitor, null, null);

        assertNull(nativeOnly.injectItems(new ManaStack(50), Actionable.MODULATE, storage.source));
        assertEquals(50, nativeOnly.extractItems(new ManaStack(80), Actionable.MODULATE, storage.source).getStackSize());
        assertNull(nativeOnly.extractItems(new ManaStack(1), Actionable.MODULATE, storage.source));
        assertSame(ManaStorageChannel.INSTANCE, nativeOnly.getChannel());
    }

    @Test
    public void combinedListsAndExtractionSaturateAtLongMaxValue() {
        Storage storage = new Storage(Long.MAX_VALUE, Long.MAX_VALUE - 10, 100, 50);

        assertEquals(Long.MAX_VALUE, storage.botania.getAvailableItems(ManaStorageChannel.INSTANCE.createList())
                .getFirstItem().getStackSize());
        assertEquals(Long.MAX_VALUE, storage.cae.getStorageList().getFirstItem().getStackSize());
        assertEquals(Long.MAX_VALUE, storage.botania.extractItems(new ManaStack(Long.MAX_VALUE),
                Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(Long.MAX_VALUE - 10, storage.nativeStored.get());
        assertEquals(50, storage.caeStored.get());
    }

    @Test
    public void nonPositiveRequestsDoNotModifyStorage() {
        Storage storage = new Storage(100, 30, 100, 20);
        assertNull(storage.botania.injectItems(null, Actionable.MODULATE, storage.source));
        assertNull(storage.botania.extractItems(null, Actionable.MODULATE, storage.source));
        assertNull(storage.botania.extractItems(new ManaStack(-10), Actionable.MODULATE, storage.source));
        assertNull(storage.botania.extractItems(new ManaStack(0), Actionable.MODULATE, storage.source));
        assertEquals(-10, storage.botania.injectItems(new ManaStack(-10),
                Actionable.MODULATE, storage.source).getStackSize());
        assertEquals(30, storage.nativeStored.get());
        assertEquals(20, storage.caeStored.get());
    }

    @Test
    public void caeDiskTotalsReadFullInventoryDespiteIntLimitedExtraction() {
        long fullDiskMana = 17_179_869_168L;
        Storage storage = new Storage(0, 0, fullDiskMana, fullDiskMana, Integer.MAX_VALUE);

        assertEquals(Integer.MAX_VALUE, storage.botania.extractItems(new ManaStack(Long.MAX_VALUE),
                Actionable.SIMULATE, storage.source).getStackSize());
        assertEquals(fullDiskMana, ManaNetworkAccess.getStoredMana(storage.botania, storage.source));
        assertEquals(fullDiskMana, storage.caeStored.get());
        verify(storage.caeMonitor, never()).extractItems(any(IAEItemStack.class),
                eq(Actionable.MODULATE), any(IActionSource.class));
        verify(storage.caeMonitor, never()).injectItems(any(IAEItemStack.class),
                eq(Actionable.MODULATE), any(IActionSource.class));
    }

    @Test
    public void mixedDiskTotalsAndCapacityAreNotLimitedByCaeExtractionRate() {
        long nativeMana = 41_957_492_928L;
        long caeMana = 2 * 17_179_869_168L;
        long nativeCapacity = 536_870_912_000L;
        Storage storage = new Storage(nativeCapacity, nativeMana, caeMana, caeMana, 2L * Integer.MAX_VALUE);

        long stored = ManaNetworkAccess.getStoredMana(storage.botania, storage.source);
        ManaStack rejected = storage.botania.injectItems(new ManaStack(Long.MAX_VALUE),
                Actionable.SIMULATE, storage.source);
        long space = Long.MAX_VALUE - rejected.getStackSize();

        assertEquals(76_317_231_264L, stored);
        assertEquals(nativeCapacity + caeMana, stored + space);
        assertEquals(nativeMana, storage.nativeStored.get());
        assertEquals(caeMana, storage.caeStored.get());
    }

    @Test
    public void storedManaQueryDoesNotBypassCaeExtractionPermissions() {
        Storage storage = new Storage(100, 40, 20_000_000_000L, 17_179_869_168L, Integer.MAX_VALUE);
        when(storage.caeMonitor.extractItems(any(IAEItemStack.class),
                eq(Actionable.SIMULATE), any(IActionSource.class))).thenReturn(null);

        assertEquals(40, ManaNetworkAccess.getStoredMana(storage.botania, storage.source));
        verify(storage.caeMonitor, never()).getAvailableItems(any(IItemList.class));
        assertEquals(17_179_869_168L, storage.caeStored.get());
    }

    @Test
    public void directStoredManaQuerySaturatesWithoutOverflow() {
        Storage storage = new Storage(Long.MAX_VALUE, Long.MAX_VALUE - 10, 100, 50, Integer.MAX_VALUE);

        assertEquals(Long.MAX_VALUE, ManaNetworkAccess.getStoredMana(storage.botania, storage.source));
        assertEquals(Long.MAX_VALUE - 10, storage.nativeStored.get());
        assertEquals(50, storage.caeStored.get());
    }

    @Test
    public void nativeStoredManaQueryRetainsItsOriginalPermissionChecks() {
        Storage storage = new Storage(100, 40, 0, 0);
        assertEquals(40, ManaNetworkAccess.getStoredMana(storage.nativeMonitor, storage.source));
        when(storage.nativeMonitor.extractItems(any(ManaStack.class),
                eq(Actionable.SIMULATE), any(IActionSource.class))).thenReturn(null);
        assertEquals(0, ManaNetworkAccess.getStoredMana(storage.nativeMonitor, storage.source));
        assertEquals(40, storage.nativeStored.get());
    }

    @Test
    public void storedManaQueryHandlesAbsentInventoryOrSource() {
        assertEquals(0, ManaNetworkAccess.getStoredMana(null, mock(IActionSource.class)));
        assertEquals(0, ManaNetworkAccess.getStoredMana(mock(IMEMonitor.class), null));
    }

    private static final class Storage {
        private final Item manaItem = mock(Item.class);
        private final IActionSource source = mock(IActionSource.class);
        private final AtomicLong nativeStored;
        private final AtomicLong caeStored;
        private final IMEMonitor<ManaStack> nativeMonitor = mock(IMEMonitor.class);
        private final IMEMonitor<IAEItemStack> caeMonitor = mock(IMEMonitor.class);
        private final IStorageChannel<IAEItemStack> caeChannel = mock(IStorageChannel.class);
        private final BotaniaManaInventoryAdapter botania;
        private final CaeManaMonitorAdapter cae;

        private Storage(long nativeCapacity, long nativeAmount, long caeCapacity, long caeAmount) {
            this(nativeCapacity, nativeAmount, caeCapacity, caeAmount, Long.MAX_VALUE);
        }

        private Storage(long nativeCapacity, long nativeAmount, long caeCapacity, long caeAmount,
                        long caeExtractionLimit) {
            nativeStored = new AtomicLong(nativeAmount);
            caeStored = new AtomicLong(caeAmount);
            when(caeChannel.createList()).thenAnswer(call -> itemList(manaItem));
            when(caeMonitor.getChannel()).thenReturn(caeChannel);
            when(nativeMonitor.injectItems(any(ManaStack.class), any(Actionable.class), any(IActionSource.class)))
                    .thenAnswer(call -> {
                        ManaStack input = call.getArgument(0);
                        long accepted = Math.min(input.getStackSize(), nativeCapacity - nativeStored.get());
                        if (call.getArgument(1) == Actionable.MODULATE) nativeStored.addAndGet(accepted);
                        long rejected = input.getStackSize() - accepted;
                        return rejected == 0 ? null : new ManaStack(rejected);
                    });
            when(nativeMonitor.extractItems(any(ManaStack.class), any(Actionable.class), any(IActionSource.class)))
                    .thenAnswer(call -> {
                        ManaStack request = call.getArgument(0);
                        long amount = Math.min(request.getStackSize(), nativeStored.get());
                        if (call.getArgument(1) == Actionable.MODULATE) nativeStored.addAndGet(-amount);
                        return amount == 0 ? null : new ManaStack(amount);
                    });
            when(nativeMonitor.getAvailableItems(any(IItemList.class))).thenAnswer(call -> {
                IItemList<ManaStack> out = call.getArgument(0);
                if (nativeStored.get() > 0) out.add(new ManaStack(nativeStored.get()));
                return out;
            });
            when(nativeMonitor.getStorageList()).thenAnswer(call ->
                    nativeMonitor.getAvailableItems(ManaStorageChannel.INSTANCE.createList()));
            when(caeMonitor.injectItems(any(IAEItemStack.class), any(Actionable.class), any(IActionSource.class)))
                    .thenAnswer(call -> {
                        IAEItemStack input = call.getArgument(0);
                        assertSame(manaItem, input.getItem());
                        long accepted = Math.min(input.getStackSize(), caeCapacity - caeStored.get());
                        if (call.getArgument(1) == Actionable.MODULATE) caeStored.addAndGet(accepted);
                        long rejected = input.getStackSize() - accepted;
                        return rejected == 0 ? null : stack(rejected, manaItem);
                    });
            when(caeMonitor.extractItems(any(IAEItemStack.class), any(Actionable.class), any(IActionSource.class)))
                    .thenAnswer(call -> {
                        IAEItemStack request = call.getArgument(0);
                        assertSame(manaItem, request.getItem());
                        long amount = Math.min(caeExtractionLimit, Math.min(request.getStackSize(), caeStored.get()));
                        if (call.getArgument(1) == Actionable.MODULATE) caeStored.addAndGet(-amount);
                        return amount == 0 ? null : stack(amount, manaItem);
                    });
            when(caeMonitor.getAvailableItems(any(IItemList.class))).thenAnswer(call -> {
                IItemList<IAEItemStack> out = call.getArgument(0);
                if (caeStored.get() > 0) out.add(stack(caeStored.get(), manaItem));
                return out;
            });
            IAEItemStack prototype = stack(1, manaItem);
            botania = new BotaniaManaInventoryAdapter(nativeMonitor, caeMonitor, prototype);
            cae = new CaeManaMonitorAdapter(caeMonitor, nativeMonitor, caeChannel, prototype);
        }
    }

    private static IItemList<IAEItemStack> itemList(Item manaItem) {
        IItemList<IAEItemStack> list = mock(IItemList.class);
        AtomicLong amount = new AtomicLong();
        doAnswer(call -> {
            IAEItemStack input = call.getArgument(0);
            assertSame(manaItem, input.getItem());
            amount.set(Math.addExact(amount.get(), input.getStackSize()));
            return null;
        }).when(list).add(any(IAEItemStack.class));
        when(list.findPrecise(any(IAEItemStack.class))).thenAnswer(call -> {
            IAEItemStack request = call.getArgument(0);
            return amount.get() > 0 && request.getItem() == manaItem ? stack(amount.get(), manaItem) : null;
        });
        when(list.getFirstItem()).thenAnswer(call -> amount.get() > 0 ? stack(amount.get(), manaItem) : null);
        return list;
    }

    private static IAEItemStack stack(long amount, Item item) {
        AtomicLong size = new AtomicLong(amount);
        IAEItemStack stack = mock(IAEItemStack.class);
        when(stack.getStackSize()).thenAnswer(call -> size.get());
        doAnswer(call -> {
            size.set(call.getArgument(0));
            return stack;
        }).when(stack).setStackSize(anyLong());
        when(stack.copy()).thenAnswer(call -> stack(size.get(), item));
        when(stack.getItem()).thenReturn(item);
        when(stack.getItemDamage()).thenReturn(0);
        return stack;
    }
}
