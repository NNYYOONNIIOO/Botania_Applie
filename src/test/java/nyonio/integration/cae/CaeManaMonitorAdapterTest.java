package nyonio.integration.cae;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import net.minecraft.item.Item;
import nyonio.ae2.ManaStack;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CaeManaMonitorAdapterTest {
    @Test
    public void injectionUsesRemainingCapacityInBotaniaManaCells() {
        Item manaItem = mock(Item.class);
        IAEItemStack prototype = stack(1, manaItem);
        IMEMonitor<IAEItemStack> cae = mock(IMEMonitor.class);
        IMEMonitor<ManaStack> botania = mock(IMEMonitor.class);
        IAEItemStack caeRemainder = stack(60, manaItem);
        when(cae.injectItems(any(IAEItemStack.class), eq(Actionable.SIMULATE), any(IActionSource.class)))
                .thenReturn(caeRemainder);
        when(botania.injectItems(any(ManaStack.class), eq(Actionable.SIMULATE), any(IActionSource.class)))
                .thenReturn(new ManaStack(30));

        CaeManaMonitorAdapter monitor = new CaeManaMonitorAdapter(
                cae, botania, mock(IStorageChannel.class), prototype);
        IAEItemStack remainder = monitor.injectItems(stack(100, manaItem), Actionable.SIMULATE,
                mock(IActionSource.class));

        assertEquals(30, remainder.getStackSize());
        verify(cae).injectItems(any(IAEItemStack.class), eq(Actionable.SIMULATE), any(IActionSource.class));
        verify(botania).injectItems(any(ManaStack.class), eq(Actionable.SIMULATE), any(IActionSource.class));
    }

    @Test
    public void extractionCombinesCaeAndBotaniaManaStorage() {
        Item manaItem = mock(Item.class);
        IAEItemStack prototype = stack(1, manaItem);
        IMEMonitor<IAEItemStack> cae = mock(IMEMonitor.class);
        IMEMonitor<ManaStack> botania = mock(IMEMonitor.class);
        IAEItemStack caeExtraction = stack(25, manaItem);
        when(cae.extractItems(any(IAEItemStack.class), eq(Actionable.SIMULATE), any(IActionSource.class)))
                .thenReturn(caeExtraction);
        when(botania.extractItems(any(ManaStack.class), eq(Actionable.SIMULATE), any(IActionSource.class)))
                .thenReturn(new ManaStack(75));

        CaeManaMonitorAdapter monitor = new CaeManaMonitorAdapter(
                cae, botania, mock(IStorageChannel.class), prototype);
        IAEItemStack extracted = monitor.extractItems(stack(100, manaItem), Actionable.SIMULATE,
                mock(IActionSource.class));

        assertEquals(100, extracted.getStackSize());
        verify(botania).extractItems(eq(new ManaStack(75)), eq(Actionable.SIMULATE), any(IActionSource.class));
    }

    @Test
    public void nonManaRequestsNeverTouchBotaniaStorage() {
        Item manaItem = mock(Item.class);
        Item otherItem = mock(Item.class);
        IMEMonitor<IAEItemStack> cae = mock(IMEMonitor.class);
        IMEMonitor<ManaStack> botania = mock(IMEMonitor.class);
        IAEItemStack request = stack(9, otherItem);
        when(cae.extractItems(request, Actionable.SIMULATE, null)).thenReturn(request);

        CaeManaMonitorAdapter monitor = new CaeManaMonitorAdapter(
                cae, botania, mock(IStorageChannel.class), stack(1, manaItem));
        assertEquals(request, monitor.extractItems(request, Actionable.SIMULATE, null));
        verify(botania, never()).extractItems(any(ManaStack.class), any(Actionable.class), any(IActionSource.class));
    }

    @Test
    public void caeChannelFullAcceptanceDoesNotTouchBotaniaStorage() {
        Item manaItem = mock(Item.class);
        IMEMonitor<IAEItemStack> cae = mock(IMEMonitor.class);
        IMEMonitor<ManaStack> botania = mock(IMEMonitor.class);
        when(cae.injectItems(any(IAEItemStack.class), eq(Actionable.MODULATE), any(IActionSource.class)))
                .thenReturn(null);

        CaeManaMonitorAdapter monitor = new CaeManaMonitorAdapter(
                cae, botania, mock(IStorageChannel.class), stack(1, manaItem));
        assertNull(monitor.injectItems(stack(100, manaItem), Actionable.MODULATE, mock(IActionSource.class)));
        verify(botania, never()).injectItems(any(ManaStack.class), any(Actionable.class), any(IActionSource.class));
    }

    @Test
    public void availableListIncludesManaFromBothStorageChannels() {
        Item manaItem = mock(Item.class);
        IAEItemStack prototype = stack(1, manaItem);
        IMEMonitor<IAEItemStack> cae = mock(IMEMonitor.class);
        IMEMonitor<ManaStack> botania = mock(IMEMonitor.class);
        IItemList<IAEItemStack> output = mock(IItemList.class);
        IItemList<ManaStack> botaniaList = mock(IItemList.class);
        when(cae.getAvailableItems(output)).thenReturn(output);
        when(botania.getStorageList()).thenReturn(botaniaList);
        when(botaniaList.getFirstItem()).thenReturn(new ManaStack(5000));

        CaeManaMonitorAdapter monitor = new CaeManaMonitorAdapter(
                cae, botania, mock(IStorageChannel.class), prototype);
        monitor.getAvailableItems(output);

        verify(cae).getAvailableItems(output);
        verify(output).add(argThat(stack -> stack.getItem() == manaItem && stack.getStackSize() == 5000));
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
