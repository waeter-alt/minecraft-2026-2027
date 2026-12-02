package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * La forge: a damaged item, in the bag, worn or in the off hand, is made whole again for Couronnes. The price follows
 * the damage and the item's rarity, and is shown on the button before it is paid.
 */
public final class Forge implements Services.Service
{
    /**
     * The price of a full repair, 0 for an item with nothing to repair.
     */
    public static long price(final ItemStack stack)
    {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getDamageValue() <= 0)
        {
            return 0;
        }
        final ServiceData.Smith smith = ServiceData.smith();
        final double rarity = smith.rarity().getOrDefault(stack.getRarity().name().toLowerCase(Locale.ROOT), 1.0);
        final long byDamage = Math.max(smith.minimum(), (long) Math.ceil(stack.getDamageValue() * smith.perPoint() * rarity));
        // never cheaper than the value a repair adds in the Empire's eyes, or repairing then selling would print money
        final ItemStack whole = stack.copy();
        whole.setDamageValue(0);
        final long gained = Appraisal.unit(whole) - Appraisal.unit(stack);
        return Math.max(byDamage, gained > 0 ? gained + 1 : 0);
    }

    private static String where(final Inventory inventory, final int slot)
    {
        if (slot < inventory.items.size())
        {
            return "";
        }
        return slot == inventory.getContainerSize() - 1 ? "main gauche" : "portée";
    }

    @Override
    public ServiceStatePayload state(final ServerPlayer player, final ShopkeeperEntity vendor, final String name, @Nullable final String notice, final boolean ok)
    {
        final Inventory inventory = player.getInventory();
        final List<Row> rows = new ArrayList<>();
        long all = 0;
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
        {
            final ItemStack stack = inventory.getItem(slot);
            final long price = price(stack);
            if (price > 0)
            {
                all += price;
                count++;
                final int max = stack.getMaxDamage();
                final String place = where(inventory, slot);
                rows.add(new Row(slot, stack.copy(), stack.getHoverName().getString(),
                  "Durabilité " + Wallet.format(max - stack.getDamageValue()) + " / " + Wallet.format(max) + (place.isEmpty() ? "" : " · " + place), price, true, "",
                  List.of(Math.round(100f * (max - stack.getDamageValue()) / max)), 0));
            }
        }
        if (count > 1)
        {
            rows.addFirst(new Row(ServiceActionPayload.ALL, new ItemStack(Items.ANVIL), "Tout réparer", count + " objets abîmés", all, true, "", List.of(), 0));
        }
        return new ServiceStatePayload(vendor.getId(), vendor.vendor(), name, rows, List.of(), notice == null ? "" : notice, ok);
    }

    @Override
    public Services.Result act(final ServerPlayer player, final ShopkeeperEntity vendor, final ServiceActionPayload action)
    {
        if (action.action() != ServiceActionPayload.REPAIR)
        {
            return new Services.Result(null, true);
        }
        final Inventory inventory = player.getInventory();
        final List<ItemStack> targets = new ArrayList<>();
        long total = 0;
        if (action.index() == ServiceActionPayload.ALL)
        {
            for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            {
                final long price = price(inventory.getItem(slot));
                if (price > 0)
                {
                    targets.add(inventory.getItem(slot));
                    total += price;
                }
            }
        }
        else if (action.index() >= 0 && action.index() < inventory.getContainerSize())
        {
            final ItemStack stack = inventory.getItem(action.index());
            if (price(stack) > 0)
            {
                targets.add(stack);
                total = price(stack);
            }
        }
        if (targets.isEmpty())
        {
            return new Services.Result("Il n'y a plus rien à réparer là.", false);
        }
        if (total != action.quote())
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(inventory);
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, total, change -> player.drop(change, false)))
        {
            return new Services.Result("Il vous manque " + Wallet.format(total - have) + " Couronnes.", false);
        }
        targets.forEach(stack -> stack.setDamageValue(0));
        return new Services.Result(targets.size() == 1 ? "Réparé : " + targets.getFirst().getHoverName().getString() + "." : targets.size() + " objets réparés.", true);
    }
}
