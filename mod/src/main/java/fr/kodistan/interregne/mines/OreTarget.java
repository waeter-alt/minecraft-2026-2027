package fr.kodistan.interregne.mines;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * The ore a mine's worker looks for first, chosen in its hut window. {@link #ALL} leaves MineColonies' own choice of
 * gallery. Each ore has the depth where it is most common in 1.21 (for the hint and the simulated production), what one
 * of its blocks drops and how common it is underground.
 */
public enum OreTarget
{
    ALL("Tout", Items.STONE_PICKAXE, null, 0, Items.AIR, 0, 0, 0),
    COAL("Charbon", Items.COAL, BlockTags.COAL_ORES, 48, Items.COAL, 1, 1, 30),
    IRON("Fer", Items.RAW_IRON, BlockTags.IRON_ORES, 16, Items.RAW_IRON, 1, 1, 25),
    COPPER("Cuivre", Items.RAW_COPPER, BlockTags.COPPER_ORES, 48, Items.RAW_COPPER, 2, 5, 20),
    GOLD("Or", Items.RAW_GOLD, BlockTags.GOLD_ORES, -16, Items.RAW_GOLD, 1, 1, 6),
    REDSTONE("Redstone", Items.REDSTONE, BlockTags.REDSTONE_ORES, -58, Items.REDSTONE, 4, 5, 8),
    LAPIS("Lapis", Items.LAPIS_LAZULI, BlockTags.LAPIS_ORES, 0, Items.LAPIS_LAZULI, 4, 9, 5),
    DIAMOND("Diamant", Items.DIAMOND, BlockTags.DIAMOND_ORES, -58, Items.DIAMOND, 1, 1, 2);

    public final String label;
    public final Item icon;
    @Nullable
    public final TagKey<Block> blocks;
    /** The height where the ore is most common. */
    public final int bestY;
    public final Item drop;
    public final int dropMin;
    public final int dropMax;
    /** How common the ore is at its best height, against the others. */
    public final int abundance;

    OreTarget(final String label, final Item icon, @Nullable final TagKey<Block> blocks, final int bestY, final Item drop, final int dropMin, final int dropMax,
      final int abundance)
    {
        this.label = label;
        this.icon = icon;
        this.blocks = blocks;
        this.bestY = bestY;
        this.drop = drop;
        this.dropMin = dropMin;
        this.dropMax = dropMax;
        this.abundance = abundance;
    }

    public static OreTarget of(final int ordinal)
    {
        final OreTarget[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ALL;
    }

    /**
     * How often this ore turns up at height {@code y}: its abundance, falling off away from its best height (never to
     * nothing), four times more for the ore the miner looks for.
     */
    public double weightAt(final int y, final OreTarget wanted)
    {
        if (this == ALL)
        {
            return 0;
        }
        final double depth = Math.max(0.15, 1.0 - Math.abs(y - bestY) / 64.0);
        return abundance * depth * (this == wanted ? 4.0 : 1.0);
    }
}
