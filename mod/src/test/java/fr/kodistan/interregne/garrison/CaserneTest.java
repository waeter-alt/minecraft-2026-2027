package fr.kodistan.interregne.garrison;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.neoforged.fml.ModList;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The barracks as one building (point 15): its places and claim by level, and the merged blueprints of every converted
 * style (mod/tools/merge_barracks.py): read in place of MineColonies' files, one barracks hut at the anchor, no tower hut
 * left, one size for the five levels. Read as raw NBT: MineColonies' blocks are not registered in unit tests.
 */
class CaserneTest
{
    private static final String HUT = "minecolonies:blockhutbarracks";
    private static final String TOWER_HUT = "minecolonies:blockhutbarrackstower";

    @Test
    void placesAreEightPerLevel()
    {
        assertEquals(0, Caserne.places(0));
        assertEquals(8, Caserne.places(1));
        assertEquals(16, Caserne.places(2));
        assertEquals(40, Caserne.places(5));
        assertEquals(40, Caserne.places(6), "no level beyond 5");
    }

    @Test
    void claimFollowsTheLevelOnly()
    {
        assertEquals(0, Caserne.claimRadius(0));
        for (int level = 1; level <= 5; level++)
        {
            assertTrue(Caserne.claimRadius(level) >= Caserne.claimRadius(Math.max(1, level - 1)), "claim never shrinks with the level");
        }
    }

    @Test
    void onlyConvertedBarracksAreReadFromUs()
    {
        assertEquals("/interregne_caserne/medievalspruce/military/barracks3.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "barracks3.blueprint")));
        assertEquals("/interregne_caserne/medievalspruce/military/altbarracks1.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "altbarracks1.blueprint")));
        assertEquals("/interregne_caserne/cavern/military/megahall/barracks5.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "cavern", "military", "megahall", "barracks5.blueprint")));
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "nordic", "military", "altbarracks3.blueprint")), "nordic has no alt barracks");
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "barrackstower3.blueprint")));
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "guardtower3.blueprint")));
    }

    /** Every barracks MineColonies ships (its {@code barracks1}/{@code altbarracks1} files), as index keys. */
    private static Set<String> shippedBarracks() throws Exception
    {
        final var mod = ModList.get().getModFileById("minecolonies");
        assertNotNull(mod, "MineColonies is not loaded in the unit tests");
        final Path root = mod.getFile().findResource("blueprints", "minecolonies");
        try (Stream<Path> files = Files.walk(root))
        {
            return files.filter(f -> f.getFileName() != null && f.getFileName().toString().matches("(alt)?barracks1\\.blueprint"))
              .map(f -> root.relativize(f).toString().replace('\\', '/'))
              .map(f -> f.substring(0, f.length() - "1.blueprint".length()))
              .collect(Collectors.toSet());
        }
    }

    @Test
    void everyStyleHasItsBarracksConverted() throws Exception
    {
        final Set<String> shipped = shippedBarracks();
        assertEquals(30, shipped.size(), "MineColonies changed its barracks: rerun mod/tools/merge_barracks.py");
        assertEquals(shipped, Set.copyOf(Caserne.VARIANTS), "a style a player can choose has no merged barracks (mod/tools/merge_barracks.py)");
    }

    private static CompoundTag load(final String variant, final int level) throws Exception
    {
        final String path = "/interregne_caserne/" + variant + level + ".blueprint";
        try (InputStream in = CaserneTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, path + " is missing: run mod/tools/merge_barracks.py");
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    private static String name(final ListTag palette, final int index)
    {
        return palette.getCompound(index).getString("Name");
    }

    @Test
    void mergedBlueprintsHoldOneHutAndNoTower() throws Exception
    {
        for (final String variant : Caserne.VARIANTS)
        {
            final CompoundTag first = load(variant, 1);
            for (int level = 1; level <= 5; level++)
            {
                final String what = variant + level;
                final CompoundTag tag = load(variant, level);
                assertEquals(first.getShort("size_x"), tag.getShort("size_x"), what + ": width");
                assertEquals(first.getShort("size_y"), tag.getShort("size_y"), what + ": height");
                assertEquals(first.getShort("size_z"), tag.getShort("size_z"), what + ": depth");
                final ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                final int[] packed = tag.getIntArray("blocks");
                final int sx = tag.getShort("size_x");
                final int sz = tag.getShort("size_z");
                final int volume = sx * tag.getShort("size_y") * sz;
                final CompoundTag offset = tag.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
                final int anchor = (offset.getInt("y") * sz + offset.getInt("z")) * sx + offset.getInt("x");
                int huts = 0;
                for (int i = 0; i < volume; i++)
                {
                    final int value = packed[i / 2];
                    final String block = name(palette, i % 2 == 0 ? value >>> 16 : value & 0xFFFF);
                    assertTrue(!TOWER_HUT.equals(block), what + ": a tower hut is left");
                    if (HUT.equals(block))
                    {
                        huts++;
                        assertEquals(anchor, i, what + ": the barracks hut is not at the anchor");
                    }
                }
                assertEquals(1, huts, what + ": exactly one barracks hut");
                for (final Tag tile : tag.getList("tile_entities", Tag.TAG_COMPOUND))
                {
                    assertTrue(!((CompoundTag) tile).getString("type").equals("minecolonies:barrackstower"), what + ": a tower hut's data is left");
                }
            }
        }
    }
}
