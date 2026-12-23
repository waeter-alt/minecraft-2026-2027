package fr.kodistan.interregne.admin.tablette;

import fr.kodistan.interregne.admin.Admin;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The admin tablet: a right click opens the /admin window. The server decides, never the client: a stack that is not
 * this operator's own vanishes instead of opening anything.
 */
public final class TabletteItem extends Item
{
    public TabletteItem(final Properties properties)
    {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand)
    {
        final ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server)
        {
            if (!Tablette.mayHold(server, stack))
            {
                Tablette.confiscate(server, stack, "utilisée par un joueur qui n'y a pas droit");
                player.setItemInHand(hand, ItemStack.EMPTY);
                return InteractionResultHolder.fail(ItemStack.EMPTY);
            }
            PacketDistributor.sendToPlayer(server, Admin.header(server, true));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag)
    {
        tooltip.add(Component.literal("Clic droit : ouvre l'administration").withStyle(ChatFormatting.GRAY));
        final String owner = Tablette.ownerName(stack);
        if (!owner.isEmpty())
        {
            tooltip.add(Component.literal("Liée à " + owner).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
