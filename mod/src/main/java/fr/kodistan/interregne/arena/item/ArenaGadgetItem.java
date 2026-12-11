package fr.kodistan.interregne.arena.item;

import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.entity.ArenaThrownItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * One of the five arena items a pedestal may give (retours 1, point 10, {@link ArenaItemParts}): the grenade, the smoke
 * bomb, the lightning flask and the jump pearl are thrown with a right click ({@link ArenaThrownItem} does the rest);
 * the last-chance totem only has to be carried. Stacks of one, emptied at the exit with the rest of the arena bag.
 * Names and tooltips read the language files, with the French text until they have it.
 */
public class ArenaGadgetItem extends Item
{
    /** Between two throws of the same item. */
    public static final int COOLDOWN_TICKS = 20;

    private final String kind;
    private final String name;
    private final List<String> lines;

    /**
     * @param kind  {@link ArenaThrownItem#GRENADE}, {@link ArenaThrownItem#SMOKE}, {@link ArenaThrownItem#FLASK},
     *              {@link ArenaThrownItem#PEARL}, or {@link ArenaItemParts#TOTEM_KIND} (never thrown)
     * @param name  the French name, until the language files have it
     * @param lines the French tooltip, line by line
     */
    public ArenaGadgetItem(final String kind, final String name, final List<String> lines, final Properties properties)
    {
        super(properties.stacksTo(1));
        this.kind = kind;
        this.name = name;
        this.lines = List.copyOf(lines);
    }

    public String kind()
    {
        return kind;
    }

    public boolean thrown()
    {
        return !ArenaItemParts.TOTEM_KIND.equals(kind);
    }

    @Override
    public Component getName(final ItemStack stack)
    {
        return Component.translatableWithFallback(getDescriptionId(), name);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag)
    {
        for (int i = 0; i < lines.size(); i++)
        {
            tooltip.add(Component.translatableWithFallback(getDescriptionId() + ".infobulle." + (i + 1), lines.get(i)).withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand)
    {
        final ItemStack stack = player.getItemInHand(hand);
        if (!thrown())
        {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide)
        {
            final ArenaThrownItem projectile = ArenaThrownItem.thrownBy(player, kind, stack.copyWithCount(1));
            projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, ArenaThrownItem.speed(kind), 0.5F);
            level.addFreshEntity(projectile);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6F, 0.5F);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
