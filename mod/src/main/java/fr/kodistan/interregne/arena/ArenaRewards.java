package fr.kodistan.interregne.arena;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Supplier;

/**
 * The rare items (mod/docs/mode-pvp.md, 5.7): what a golden pedestal or an airdrop crate holds. The bat and the banner
 * register here from their own parts, so that the pedestals (T9), the bat (T10), the banner (T11) and the airdrops
 * (T12) share no file. Drawn at even odds. A reward that would wear out is handed out unbreakable, like the kits:
 * nothing breaks in an arena.
 */
public final class ArenaRewards
{
    /** Sorted by id: the same draw from the same random, whatever the order of registration. */
    private static final Map<String, Supplier<ItemStack>> REWARDS = new ConcurrentSkipListMap<>();

    private ArenaRewards()
    {
    }

    public static void register(final String id, final Supplier<ItemStack> reward)
    {
        REWARDS.put(id, reward);
    }

    /** For the GameTests: takes back a reward they registered. */
    public static void unregister(final String id)
    {
        REWARDS.remove(id);
    }

    public static List<String> ids()
    {
        return List.copyOf(REWARDS.keySet());
    }

    /** A new stack of one rare item, empty while none is registered. */
    public static ItemStack draw(final RandomSource random)
    {
        final List<Supplier<ItemStack>> rewards = List.copyOf(REWARDS.values());
        return rewards.isEmpty() ? ItemStack.EMPTY : unbreakable(rewards.get(random.nextInt(rewards.size())).get());
    }

    /** One rare item by id, empty when unknown (the dev commands). */
    public static ItemStack get(final String id)
    {
        final Supplier<ItemStack> reward = REWARDS.get(id);
        return reward == null ? ItemStack.EMPTY : unbreakable(reward.get());
    }

    private static ItemStack unbreakable(final ItemStack stack)
    {
        if (stack.isDamageableItem())
        {
            stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        }
        return stack;
    }
}
