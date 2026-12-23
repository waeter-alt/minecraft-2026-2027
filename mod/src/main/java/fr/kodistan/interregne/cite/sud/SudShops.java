package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What the south's smith does beyond selling his catalogue: he repairs (paid in Couronnes, by the
 * missing durability). The stables' three vendors are in fr.kodistan.interregne.ecurie; the other shops of the class quarter only sell, buy back and have their catalogue in data/interregne/cite_shops.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class SudShops
{
    public static final String SMITH  = "forgeron";
    /** The saddler, inside the stables. */
    public static final String STABLE = "palefrenier";

    /** The smith's two service lines, always the first two of his catalogue. */
    public static final int REPAIR_HAND = 0;
    public static final int REPAIR_ALL  = 1;

    private SudShops()
    {
    }

    @SubscribeEvent
    public static void onCommonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> {
            ShopBehaviour.register(SMITH, new Smith());
        });
    }

    // ---------------------------------------------------------------- Repairs

    /**
     * What the smith asks to make this item whole: nothing for an item that is not damaged, else a few Couronnes plus one
     * per eight missing points of durability, a quarter more when it is enchanted (the work is finer). Never less than
     * what the repair adds to the Empire's buyback price, plus one: otherwise repairing then selling would print money.
     */
    public static long repairPrice(final ItemStack stack)
    {
        if (stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged())
        {
            return 0;
        }
        final long base = 3 + (stack.getDamageValue() + 7) / 8;
        final long byDamage = stack.isEnchanted() ? base + (base + 3) / 4 : base;
        final ItemStack whole = stack.copy();
        whole.setDamageValue(0);
        final long gained = Appraisal.unit(whole) - Appraisal.unit(stack);
        return Math.max(byDamage, gained > 0 ? gained + 1 : 0);
    }

    /** Everything a player wears or holds that the smith can repair. */
    public static List<ItemStack> repairable(final ServerPlayer player)
    {
        final List<ItemStack> list = new ArrayList<>();
        for (final EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
          EquipmentSlot.FEET})
        {
            final ItemStack stack = player.getItemBySlot(slot);
            if (repairPrice(stack) > 0)
            {
                list.add(stack);
            }
        }
        return list;
    }

    private static final class Smith implements ShopBehaviour
    {
        @Override
        public long price(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem());
                case REPAIR_ALL -> repairable(player).stream().mapToLong(SudShops::repairPrice).sum();
                default -> offer.price();
            };
        }

        @Nullable
        @Override
        public String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem()) == 0 ? "Rien à réparer dans ta main." : null;
                case REPAIR_ALL -> repairable(player).isEmpty() ? "Rien à réparer sur toi." : null;
                default -> null;
            };
        }

        /** What the repair line would mend on this player, with how worn each piece is and its share of the price. */
        @Override
        public String detail(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return switch (offer.index())
            {
                case REPAIR_HAND -> repairPrice(player.getMainHandItem()) == 0 ? "Rien à réparer dans ta main." : wear(player.getMainHandItem());
                case REPAIR_ALL -> {
                    final List<ItemStack> worn = repairable(player);
                    yield worn.isEmpty() ? "Rien à réparer sur toi." : String.join(" · ", worn.stream().map(SudShops::wear).toList());
                }
                default -> "";
            };
        }

        @Override
        public ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            switch (offer.index())
            {
                case REPAIR_HAND -> player.getMainHandItem().setDamageValue(0);
                case REPAIR_ALL -> repairable(player).forEach(stack -> stack.setDamageValue(0));
                default -> {
                    return offer.item().copy();
                }
            }
            return ItemStack.EMPTY;
        }
    }

    /** « Pioche en fer, usée à 63 % (12) » : the item, its wear and what the smith asks to mend it. */
    static String wear(final ItemStack stack)
    {
        final int percent = (int) Math.round(100.0 * stack.getDamageValue() / Math.max(1, stack.getMaxDamage()));
        return stack.getHoverName().getString() + ", usée à " + percent + " % (" + fr.kodistan.interregne.economy.Wallet.format(repairPrice(stack)) + ")";
    }
}
