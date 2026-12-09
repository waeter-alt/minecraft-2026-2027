package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

/**
 * The casino's token, the only stake Kirri's Casino's tables take (kirriscasino.json): the croupier sells and buys it back
 * at one Couronne. It is not a coin on purpose: the Wallet never counts it, never melts it into change, and the Empire's
 * buyback refuses it, so tokens only ever come from and go back to the changer.
 * <p>
 * Registered here rather than in InterregneMod's list of registers, so the casino keeps its pieces in its own package.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class Jetons
{
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "jeton");
    public static final DeferredItem<Item> JETON = DeferredItem.createItem(ID);

    private Jetons()
    {
    }

    @SubscribeEvent
    static void register(final RegisterEvent event)
    {
        event.register(Registries.ITEM, ID, () -> new Item(new Item.Properties())
        {
            @Override
            public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag)
            {
                tooltip.add(Component.translatable("item.interregne.jeton.desc").withStyle(ChatFormatting.GRAY));
            }
        });
    }
}
