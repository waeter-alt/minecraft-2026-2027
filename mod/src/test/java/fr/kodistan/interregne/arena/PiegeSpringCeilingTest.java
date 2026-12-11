package fr.kodistan.interregne.arena;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lab's spring of the Piège throws its victims against a real ceiling: the 3×3 shaft that was open above it is
 * closed (Duncan, 2026-12-11), so the crush hurts instead of the landing. Reads the shipped piege.nbt where the spring's
 * volume says, every column must meet a solid block within the throw's reach.
 */
class PiegeSpringCeilingTest
{
    /** Blocks between the top of the spring's volume and the ceiling that still count as "against the ceiling". */
    private static final int REACH = 8;

    @Test
    void theLabSpringHasACeiling() throws Exception
    {
        final JsonObject arena;
        try (InputStream in = PiegeSpringCeilingTest.class.getResourceAsStream("/data/interregne/arene/piege.json"))
        {
            assertNotNull(in, "piege.json is missing");
            arena = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        final JsonArray origin = arena.getAsJsonArray("couches").get(0).getAsJsonObject().getAsJsonArray("origine");
        JsonObject spring = null;
        for (final JsonElement trap : arena.getAsJsonObject("gimmick").getAsJsonArray("pieges"))
        {
            if ("ressort_labo".equals(trap.getAsJsonObject().get("id").getAsString()))
            {
                spring = trap.getAsJsonObject().getAsJsonObject("volume");
            }
        }
        assertNotNull(spring, "the lab's spring (ressort_labo) is gone from piege.json");
        final JsonArray from = spring.getAsJsonArray("de");
        final JsonArray to = spring.getAsJsonArray("a");

        final CompoundTag structure;
        try (InputStream in = PiegeSpringCeilingTest.class.getResourceAsStream("/data/interregne/structure/arene/piege.nbt"))
        {
            assertNotNull(in, "piege.nbt is missing");
            structure = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        final ListTag palette = structure.getList("palette", Tag.TAG_COMPOUND);
        final Map<Long, String> blocks = new HashMap<>();
        for (final Tag tag : structure.getList("blocks", Tag.TAG_COMPOUND))
        {
            final CompoundTag block = (CompoundTag) tag;
            final ListTag pos = block.getList("pos", Tag.TAG_INT);
            blocks.put(key(pos.getInt(0), pos.getInt(1), pos.getInt(2)), palette.getCompound(block.getInt("state")).getString("Name"));
        }

        final List<String> open = new ArrayList<>();
        final int ox = origin.get(0).getAsInt(), oy = origin.get(1).getAsInt(), oz = origin.get(2).getAsInt();
        final int top = to.get(1).getAsInt();
        for (int x = from.get(0).getAsInt(); x <= to.get(0).getAsInt(); x++)
        {
            for (int z = from.get(2).getAsInt(); z <= to.get(2).getAsInt(); z++)
            {
                boolean ceiling = false;
                for (int y = top + 1; y <= top + REACH && !ceiling; y++)
                {
                    final String name = blocks.get(key(x - ox, y - oy, z - oz));
                    ceiling = name != null && !name.endsWith("air") && !name.equals("minecraft:structure_void");
                }
                if (!ceiling)
                {
                    open.add(x + "," + z);
                }
            }
        }
        assertTrue(open.isEmpty(), "no ceiling within " + REACH + " blocks above the lab's spring at " + open);
    }

    private static long key(final int x, final int y, final int z)
    {
        return ((long) x & 0xFFFF) << 32 | ((long) y & 0xFFFF) << 16 | ((long) z & 0xFFFF);
    }
}
