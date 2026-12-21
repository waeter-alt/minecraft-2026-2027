package fr.kodistan.interregne.colony;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No blueprint of ours holds air under its hut's level: Structurize sets air as air, so the Relais, the Banque and the
 * Dépôt dug the terrain all around their floor when posed (playtest 2026-11-29, the second time). Empty cells there are
 * structurize:blocksubstitution, which the placer leaves as it finds it. Same rule as mod/tools/check_blueprints.py.
 * <p>
 * Reads the palette by name, not through Blueprint: Create is not loaded in the unit tests, so its blocks (the Dépôt's
 * casings) would read as air.
 */
class BlueprintGroundTest
{
    private static final String[] PACKS     = {"commerce/relais", "regions/banque", "regions/depot", "mine/mine", "ecurie/ecurie"};
    // cave_air is dug on purpose (the Mine à couronnes' shaft and races), as in check_blueprints.py
    private static final Set<String> AIR    = Set.of("minecraft:air", "minecraft:void_air");
    private static final String SUBSTITUTION = "structurize:blocksubstitution";

    private static CompoundTag load(final String path) throws Exception
    {
        try (InputStream in = BlueprintGroundTest.class.getResourceAsStream("/blueprints/interregne/interregne/" + path + ".blueprint"))
        {
            assertNotNull(in, path + ".blueprint is missing from the resources");
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    @Test
    void nothingUnderTheHutLevelIsAir() throws Exception
    {
        final List<String> dug = new ArrayList<>();
        for (final String pack : PACKS)
        {
            for (int level = 1; level <= 5; level++)
            {
                final String name = pack + level;
                final CompoundTag root = load(name);
                final int sx = root.getShort("size_x");
                final int sz = root.getShort("size_z");
                final int hutY = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset").getInt("y");
                assertTrue(hutY >= 1, name + ": the hut must stand on a floor layer");
                final ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
                final int[] packed = root.getIntArray("blocks");
                int substitutions = 0;
                // two palette indexes per int, high half first, index = (y * sizeZ + z) * sizeX + x
                for (int i = 0; i < hutY * sz * sx; i++)
                {
                    final int index = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
                    final String block = palette.getCompound(index).getString("Name");
                    if (AIR.contains(block))
                    {
                        dug.add(name + " " + (i % sx) + "," + (i / (sx * sz)) + "," + (i / sx % sz));
                    }
                    substitutions += block.equals(SUBSTITUTION) ? 1 : 0;
                }
                // Every level but the biggest is smaller than the shared box: its floor layer has room left to keep
                if (level < 5 && substitutions == 0)
                {
                    dug.add(name + ": no " + SUBSTITUTION + " under the hut (did pad_blueprints.py run?)");
                }
            }
        }
        assertEquals(List.of(), dug.size() > 10 ? dug.subList(0, 10) : dug, dug.size() + " cell(s) under a hut level are air");
    }

    /**
     * The farms of interregne_fermes keep MineColonies' building as it is, and its original shape may already hold air
     * under the hut (question Q2 of the fermes-champ chantier): no regression only, so no air under the hut's level
     * outside the original box, in the ground merge_farms.py added around it.
     */
    @Test
    void theFarmsAddNoAirUnderTheHutLevel() throws Exception
    {
        final JsonObject fields = FarmBlueprintTest.fields();
        final List<String> dug = new ArrayList<>();
        for (final String variant : FarmBlueprintTest.variants())
        {
            final JsonObject box = fields.getAsJsonObject(variant).getAsJsonObject("box");
            final int[] lo = FarmBlueprintTest.xyz(box.get("lo"));
            final int[] hi = FarmBlueprintTest.xyz(box.get("hi"));
            for (int level = 1; level <= 5; level++)
            {
                final FarmBlueprintTest.Plan p = FarmBlueprintTest.load(variant, level);
                for (int y = 0; y < p.hy(); y++)
                {
                    for (int z = 0; z < p.sz(); z++)
                    {
                        for (int x = 0; x < p.sx(); x++)
                        {
                            if (AIR.contains(p.block(x, y, z)) && !FarmBlueprintTest.inside(lo, hi, x - p.hx(), y - p.hy(), z - p.hz()))
                            {
                                dug.add(p.name() + " " + (x - p.hx()) + "," + (y - p.hy()) + "," + (z - p.hz()) + " from the hut");
                            }
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), dug.size() > 10 ? dug.subList(0, 10) : dug, dug.size() + " added cell(s) under a farm's hut level are air");
    }
}
