package fr.kodistan.interregne.ecurie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The five Écurie blueprints (mod/tools/gen_ecurie_blueprints.py, then pad_blueprints.py): one hut at the anchor, one
 * footprint and one anchor for all levels, more blocks each level, the horseshoe on the gable at every level and the
 * weathervane at level 5. Read by palette name: the plan is checked without the hut's own registration.
 */
class EcurieBlueprintTest
{
    static final String HUT  = "interregne:ecurie";
    static final String DIR  = "/blueprints/interregne/interregne/ecurie/ecurie";
    private static final String SIGN = "interregne:enseigne_ecurie";
    private static final String VANE = "interregne:girouette_fer_a_cheval";

    /** One level, read raw: sizes, palette, blocks, the hut's offset. */
    record Plan(int level, int sx, int sy, int sz, int hx, int hy, int hz, ListTag palette, int[] packed)
    {
        static Plan load(final int level) throws Exception
        {
            final CompoundTag root;
            try (InputStream in = EcurieBlueprintTest.class.getResourceAsStream(DIR + level + ".blueprint"))
            {
                assertNotNull(in, "ecurie" + level + ".blueprint is missing from the resources");
                root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            }
            final CompoundTag offset = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
            return new Plan(level, root.getShort("size_x"), root.getShort("size_y"), root.getShort("size_z"), offset.getInt("x"),
              offset.getInt("y"), offset.getInt("z"), root.getList("palette", Tag.TAG_COMPOUND), root.getIntArray("blocks"));
        }

        /** The block's name at these coordinates of the file (two palette indexes per int, high half first). */
        String block(final int x, final int y, final int z)
        {
            if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz)
            {
                return "minecraft:air";
            }
            final int i = (y * sz + z) * sx + x;
            final int index = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
            return palette.getCompound(index).getString("Name");
        }

        /** The block's name in blocks from the hut block (the frame of ecurie_ancres.json). */
        String fromHut(final int dx, final int dy, final int dz)
        {
            return block(hx + dx, hy + dy, hz + dz);
        }

        String property(final int dx, final int dy, final int dz, final String key)
        {
            final int x = hx + dx;
            final int y = hy + dy;
            final int z = hz + dz;
            final int i = (y * sz + z) * sx + x;
            final int index = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
            return palette.getCompound(index).getCompound("Properties").getString(key);
        }

        int count(final String name)
        {
            int n = 0;
            for (int y = 0; y < sy; y++)
            {
                for (int z = 0; z < sz; z++)
                {
                    for (int x = 0; x < sx; x++)
                    {
                        n += block(x, y, z).equals(name) ? 1 : 0;
                    }
                }
            }
            return n;
        }

        int blocks()
        {
            int n = 0;
            for (int y = 0; y < sy; y++)
            {
                for (int z = 0; z < sz; z++)
                {
                    for (int x = 0; x < sx; x++)
                    {
                        final String b = block(x, y, z);
                        n += b.endsWith(":air") || b.equals("minecraft:void_air") || b.equals("structurize:blocksubstitution") ? 0 : 1;
                    }
                }
            }
            return n;
        }
    }

    @Test
    void everyLevelHoldsTheHutAtItsAnchor() throws Exception
    {
        for (int level = 1; level <= 5; level++)
        {
            final Plan plan = Plan.load(level);
            assertEquals(HUT, plan.fromHut(0, 0, 0), "level " + level + ": the anchor is not the hut");
            assertEquals(1, plan.count(HUT), "level " + level + ": exactly one hut");
        }
    }

    @Test
    void everyLevelHasTheSameFootprintAndMoreBlocksThanTheLast() throws Exception
    {
        final Plan first = Plan.load(1);
        int previous = 0;
        for (int level = 1; level <= 5; level++)
        {
            final Plan plan = Plan.load(level);
            assertEquals(first.sx(), plan.sx(), "level " + level + ": width");
            assertEquals(first.sy(), plan.sy(), "level " + level + ": height");
            assertEquals(first.sz(), plan.sz(), "level " + level + ": depth");
            assertEquals(new BlockPos(first.hx(), first.hy(), first.hz()), new BlockPos(plan.hx(), plan.hy(), plan.hz()), "level " + level + ": the hut must not move between levels");
            final int blocks = plan.blocks();
            assertTrue(blocks > previous, "level " + level + " should hold more blocks than the one before");
            previous = blocks;
        }
    }

    /** The horseshoe on the front gable at every level, against the wall; the weathervane only on the level 5 cupola. */
    @Test
    void theHorseshoeHangsOnTheGableAndTopsTheCupola() throws Exception
    {
        for (int level = 1; level <= 5; level++)
        {
            final Plan plan = Plan.load(level);
            assertEquals(SIGN, plan.fromHut(0, 7, -9), "level " + level + ": the horseshoe of the gable");
            assertEquals("north", plan.property(0, 7, -9, "facing"), "level " + level + ": the horseshoe faces the street");
            assertEquals(1, plan.count(SIGN), "level " + level + ": one horseshoe on the gable");
            assertEquals(level == 5 ? 1 : 0, plan.count(VANE), "level " + level + ": weathervanes");
            assertEquals(0, plan.count("minecraft:lightning_rod"), "level " + level + ": the lightning rod gave way to the weathervane");
        }
    }
}
