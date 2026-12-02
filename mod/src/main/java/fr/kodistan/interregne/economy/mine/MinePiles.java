package fr.kodistan.interregne.economy.mine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.api.RotationMirror;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The gold heaps of a Mine à couronnes, in its ore bin: they grow with the stock, like the bank's vault with the treasury.
 * Each level's blueprint leaves the bin's slots empty and lists them in {@code data/interregne/mine_pile.json} (written
 * by tools/gen_mine_blueprints.py), hut-relative in the north-facing frame, in the order they fill. The heaps are the
 * bank's hoard block (coin piles), a decoration with no item and no drop: the mine is not robbed by breaking them. Only
 * air and our own heaps are ever replaced.
 */
public final class MinePiles
{
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "mine_pile.json");

    private static Map<Integer, List<BlockPos>> layouts;

    private MinePiles()
    {
    }

    /**
     * How many heap stages this stock shows at this level: what is compared to decide whether to lay them again.
     */
    static int units(final BuildingMineCouronnes mine, final MinecraftServer server)
    {
        final List<BlockPos> slots = slots(server, mine.getBuildingLevel());
        int total = 0;
        for (final int stage : MineStock.heaps(mine.stockMilli(), mine.cap(), slots.size(), VaultHoardBlock.MAX_STAGE))
        {
            total += stage;
        }
        return total;
    }

    /**
     * Lay the heaps for the mine's stock (none when decorations are switched off).
     */
    public static void refresh(final ServerLevel level, final BuildingMineCouronnes mine)
    {
        final List<BlockPos> slots = slots(level.getServer(), mine.getBuildingLevel());
        if (!Config.VAULT_DECORATIONS.get())
        {
            clear(level, mine);
            return;
        }
        final int[] stages = MineStock.heaps(mine.stockMilli(), mine.cap(), slots.size(), VaultHoardBlock.MAX_STAGE);
        final RotationMirror rm = rotation(mine);
        for (int i = 0; i < slots.size(); i++)
        {
            final BlockState state = stages[i] == 0 ? null : rm.applyToBlockState(RegionalBanks.HOARD.get().defaultBlockState()
                                                                                    .setValue(VaultHoardBlock.KIND, VaultHoardBlock.Kind.PILE)
                                                                                    .setValue(VaultHoardBlock.STAGE, stages[i])
                                                                                    .setValue(VaultHoardBlock.FACING, Direction.NORTH));
            place(level, mine.getPosition().offset(rm.applyToPos(slots.get(i))), state);
        }
    }

    /**
     * Remove every heap of the mine, at every level's slots (the mine may have been upgraded or lost a level since).
     */
    public static void clear(final ServerLevel level, final BuildingMineCouronnes mine)
    {
        final RotationMirror rm = rotation(mine);
        for (final List<BlockPos> slots : layouts(level.getServer()).values())
        {
            for (final BlockPos slot : slots)
            {
                place(level, mine.getPosition().offset(rm.applyToPos(slot)), null);
            }
        }
    }

    private static RotationMirror rotation(final BuildingMineCouronnes mine)
    {
        final RotationMirror rm = mine.getRotationMirror();
        return rm == null ? RotationMirror.NONE : rm;
    }

    private static void place(final ServerLevel level, final BlockPos pos, final BlockState wanted)
    {
        if (!level.isLoaded(pos))
        {
            return;
        }
        final BlockState current = level.getBlockState(pos);
        final boolean ours = current.is(RegionalBanks.HOARD.get());
        if (wanted == null)
        {
            if (ours)
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        else if ((ours || current.isAir()) && !current.equals(wanted))
        {
            level.setBlock(pos, wanted, Block.UPDATE_ALL);
        }
    }

    private static List<BlockPos> slots(final MinecraftServer server, final int level)
    {
        return layouts(server).getOrDefault(level, List.of());
    }

    private static synchronized Map<Integer, List<BlockPos>> layouts(final MinecraftServer server)
    {
        if (layouts == null)
        {
            final Map<Integer, List<BlockPos>> loaded = new HashMap<>();
            try (Reader reader = new InputStreamReader(server.getResourceManager().getResourceOrThrow(FILE).open()))
            {
                for (final Map.Entry<String, JsonElement> level : JsonParser.parseReader(reader).getAsJsonObject().entrySet())
                {
                    final List<BlockPos> slots = new ArrayList<>();
                    for (final JsonElement element : level.getValue().getAsJsonArray())
                    {
                        final JsonArray pos = element.getAsJsonArray();
                        slots.add(new BlockPos(pos.get(0).getAsInt(), pos.get(1).getAsInt(), pos.get(2).getAsInt()));
                    }
                    loaded.put(Integer.parseInt(level.getKey()), List.copyOf(slots));
                }
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("Mine à couronnes: heap layout unreadable, no gold heaps: {}", e.toString());
            }
            layouts = loaded;
        }
        return layouts;
    }
}
