package fr.kodistan.interregne.economy.mine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The five Mine à couronnes blueprints (mod/tools/gen_mine_blueprints.py): one hut at the anchor, one footprint for all
 * levels, more blocks each level, and the gold heaps of data/interregne/mine_pile.json in empty cells on a floor.
 */
class MineBlueprintTest
{
    private static final String DIR = "/blueprints/interregne/interregne/mine/mine";

    private static CompoundTag raw(final int level) throws Exception
    {
        try (InputStream in = MineBlueprintTest.class.getResourceAsStream(DIR + level + ".blueprint"))
        {
            assertNotNull(in, "mine" + level + ".blueprint is missing from the resources");
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    private static Blueprint load(final int level) throws Exception
    {
        return BlueprintUtil.readBlueprintFromNBT(raw(level), VanillaRegistries.createLookup());
    }

    @Test
    void everyLevelHoldsTheHutAtItsAnchor() throws Exception
    {
        for (int level = 1; level <= 5; level++)
        {
            final Blueprint blueprint = load(level);
            assertEquals(MineCouronnes.BLOCK.get(), blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock(), "level " + level + ": the anchor is not the hut");
            int huts = 0;
            for (int y = 0; y < blueprint.getSizeY(); y++)
            {
                for (int z = 0; z < blueprint.getSizeZ(); z++)
                {
                    for (int x = 0; x < blueprint.getSizeX(); x++)
                    {
                        huts += blueprint.getBlockState(new BlockPos(x, y, z)).getBlock() == MineCouronnes.BLOCK.get() ? 1 : 0;
                    }
                }
            }
            assertEquals(1, huts, "level " + level + ": exactly one hut");
        }
    }

    @Test
    void everyLevelHasTheSameFootprintAndMoreBlocksThanTheLast() throws Exception
    {
        final Blueprint first = load(1);
        int previous = 0;
        for (int level = 1; level <= 5; level++)
        {
            final Blueprint blueprint = load(level);
            assertEquals(first.getSizeX(), blueprint.getSizeX(), "level " + level + ": width");
            assertEquals(first.getSizeY(), blueprint.getSizeY(), "level " + level + ": height");
            assertEquals(first.getSizeZ(), blueprint.getSizeZ(), "level " + level + ": depth");
            assertEquals(first.getPrimaryBlockOffset(), blueprint.getPrimaryBlockOffset(), "level " + level + ": the hut must not move between levels");
            int blocks = 0;
            for (int y = 0; y < blueprint.getSizeY(); y++)
            {
                for (int z = 0; z < blueprint.getSizeZ(); z++)
                {
                    for (int x = 0; x < blueprint.getSizeX(); x++)
                    {
                        final BlockState state = blueprint.getBlockState(new BlockPos(x, y, z));
                        blocks += state.isAir() || state.getBlock() == ModBlocks.blockSubstitution.get() ? 0 : 1;
                    }
                }
            }
            assertTrue(blocks > previous, "level " + level + " should hold more blocks than the one before");
            previous = blocks;
        }
    }

    /**
     * The mod only lays a heap on air: a slot must be empty in the blueprint and stand on something, the floor of the bin or
     * a heap listed before it (they fill in order). Read by palette name,
     * not through Blueprint: Create is not loaded in the unit tests and its blocks would read as air.
     */
    @Test
    void heapSlotsAreEmptyCellsOnAFloor() throws Exception
    {
        final JsonObject piles;
        try (InputStream in = MineBlueprintTest.class.getResourceAsStream("/data/interregne/mine_pile.json"))
        {
            assertNotNull(in, "data/interregne/mine_pile.json is missing");
            piles = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        final List<String> wrong = new ArrayList<>();
        for (int level = 1; level <= 5; level++)
        {
            final JsonArray slots = piles.getAsJsonArray(String.valueOf(level));
            assertNotNull(slots, "no heap slots for level " + level);
            assertTrue(slots.size() > 0, "no heap slots for level " + level);
            final CompoundTag root = raw(level);
            final int sx = root.getShort("size_x");
            final int sz = root.getShort("size_z");
            final CompoundTag offset = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
            final ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
            final int[] packed = root.getIntArray("blocks");
            final Set<String> seen = new HashSet<>();
            for (int i = 0; i < slots.size(); i++)
            {
                final JsonArray slot = slots.get(i).getAsJsonArray();
                final int x = offset.getInt("x") + slot.get(0).getAsInt();
                final int y = offset.getInt("y") + slot.get(1).getAsInt();
                final int z = offset.getInt("z") + slot.get(2).getAsInt();
                if (!seen.add(x + "," + y + "," + z))
                {
                    wrong.add("mine" + level + ": slot " + i + " listed twice");
                }
                final String here = name(palette, packed, sx, sz, x, y, z);
                final String below = name(palette, packed, sx, sz, x, y - 1, z);
                if (!here.equals("minecraft:air"))
                {
                    wrong.add("mine" + level + ": slot " + i + " holds " + here);
                }
                // Or on a heap that fills before it: the bin heaps up in layers
                if ((below.endsWith("air") || below.equals("structurize:blocksubstitution")) && !seen.contains(x + "," + (y - 1) + "," + z))
                {
                    wrong.add("mine" + level + ": slot " + i + " floats over " + below);
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    private static String name(final ListTag palette, final int[] packed, final int sx, final int sz, final int x, final int y, final int z)
    {
        final int i = (y * sz + z) * sx + x;
        final int index = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
        return palette.getCompound(index).getString("Name");
    }
}
