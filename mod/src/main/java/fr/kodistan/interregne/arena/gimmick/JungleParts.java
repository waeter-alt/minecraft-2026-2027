package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of what the gimmick of Jungle suspendue adds, called once from {@code ArenaRegistries}: the Relic of the
 * Fromager, the item its objective ({@code "objet": "interregne:arena_relic"}) shows on its base and on its carrier. Its
 * {@code /arene dev} trigger goes through {@code /arene dev gimmick eclair} ({@link JungleGimmick#devTrigger}).
 */
public final class JungleParts
{
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    /** Only for the look of the relic: never given to a player. */
    public static final DeferredItem<Item> RELIC = ITEMS.registerSimpleItem("arena_relic", new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    private JungleParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ITEMS.register(modBus);
    }
}
