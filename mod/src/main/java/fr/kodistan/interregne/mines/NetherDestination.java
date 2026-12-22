package fr.kodistan.interregne.mines;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the Nether mine's worker goes, chosen in its hut window: each place has its own loot, its own danger, its own
 * length, and the food the trip needs. The farther ones open with the hut's level.
 */
public enum NetherDestination
{
    FORET_CARMIN("Forêt carmin", Items.CRIMSON_NYLIUM, 1, 4, 0.10, 8, List.of(
      new Loot(Items.CRIMSON_STEM, 12, 24, 1.0),
      new Loot(Items.NETHER_WART, 3, 8, 1.0),
      new Loot(Items.WEEPING_VINES, 2, 6, 0.8),
      new Loot(Items.CRIMSON_FUNGUS, 1, 3, 0.8),
      new Loot(Items.SHROOMLIGHT, 1, 3, 0.6),
      new Loot(Items.GOLD_NUGGET, 4, 10, 0.7),
      new Loot(Items.QUARTZ, 2, 6, 0.6),
      new Loot(Items.NETHERRACK, 16, 32, 1.0))),
    VALLEE_AMES("Vallée des âmes", Items.SOUL_SAND, 2, 6, 0.25, 12, List.of(
      new Loot(Items.QUARTZ, 6, 14, 1.0),
      new Loot(Items.BONE, 6, 14, 1.0),
      new Loot(Items.SOUL_SAND, 8, 16, 1.0),
      new Loot(Items.SOUL_SOIL, 4, 10, 0.8),
      new Loot(Items.GHAST_TEAR, 1, 2, 0.35),
      new Loot(Items.GOLD_NUGGET, 2, 6, 0.6),
      new Loot(Items.BASALT, 16, 32, 1.0))),
    BASTION("Bastion", Items.GILDED_BLACKSTONE, 4, 9, 0.45, 16, List.of(
      new Loot(Items.GOLD_INGOT, 2, 6, 1.0),
      new Loot(Items.GOLD_NUGGET, 8, 20, 1.0),
      new Loot(Items.QUARTZ, 4, 10, 0.8),
      new Loot(Items.GILDED_BLACKSTONE, 1, 2, 0.5),
      new Loot(Items.ANCIENT_DEBRIS, 1, 1, 0.25),
      new Loot(Items.BLACKSTONE, 16, 32, 1.0)));

    public record Loot(Item item, int min, int max, double chance)
    {
    }

    public final String label;
    public final Item icon;
    /** The Nether mine's level the place opens at. */
    public final int level;
    /** Length of the trip in minutes. */
    public final int minutes;
    /** Chance of coming back wounded with no armour at all. */
    public final double risk;
    /** Food the trip takes from the warehouse. */
    public final int food;
    public final List<Loot> loot;

    NetherDestination(final String label, final Item icon, final int level, final int minutes, final double risk, final int food, final List<Loot> loot)
    {
        this.label = label;
        this.icon = icon;
        this.level = level;
        this.minutes = minutes;
        this.risk = risk;
        this.food = food;
        this.loot = loot;
    }

    public static NetherDestination of(final int ordinal)
    {
        final NetherDestination[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : FORET_CARMIN;
    }

    /**
     * The risk once armour is worn: every point of armour takes a share off, at most 70 %.
     */
    public double riskWith(final int armor)
    {
        return risk * (1.0 - Math.min(0.7, armor / 30.0));
    }

    /**
     * One trip's loot, before the level's bonus and the wound.
     */
    public List<ItemStack> roll(final RandomSource random)
    {
        final List<ItemStack> out = new ArrayList<>();
        for (final Loot entry : loot)
        {
            if (random.nextDouble() < entry.chance())
            {
                out.add(new ItemStack(entry.item(), entry.min() + random.nextInt(entry.max() - entry.min() + 1)));
            }
        }
        return out;
    }

    /**
     * What the place can bring back, for the window.
     */
    public List<Item> highlights()
    {
        final List<Item> items = new ArrayList<>();
        for (final Loot entry : loot)
        {
            if (!MineWaste.NETHER_ROCK.contains(entry.item()))
            {
                items.add(entry.item());
            }
        }
        return items;
    }
}
