package fr.kodistan.interregne.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The character who changes the kits is named for what they do, and no sign over them says it again (Duncan, 2026-12-24). */
class ArenaCounterSignTest
{
    private static final List<String> ARENAS = List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes");

    @Test
    void noCounterSignInTheSevenStructures() throws IOException
    {
        final List<String> found = new ArrayList<>();
        for (final String id : ARENAS)
        {
            final CompoundTag structure;
            try (InputStream in = ArenaCounterSignTest.class.getResourceAsStream("/data/interregne/structure/arene/" + id + ".nbt"))
            {
                assertNotNull(in, id + ".nbt is missing");
                structure = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            }
            final ListTag palette = structure.getList("palette", Tag.TAG_COMPOUND);
            final ListTag blocks = structure.getList("blocks", Tag.TAG_COMPOUND);
            int signs = 0;
            for (int i = 0; i < blocks.size(); i++)
            {
                final CompoundTag block = blocks.getCompound(i);
                final String name = palette.getCompound(block.getInt("state")).getString("Name");
                signs += name.endsWith("_sign") ? 1 : 0;
                if (name.endsWith("_hanging_sign") || block.getCompound("nbt").toString().contains("GUICHET"))
                {
                    found.add(id + " " + name + " " + block.get("pos"));
                }
            }
            assertEquals(8, signs, id + ": the threshold signs of the four zones stay");
        }
        assertTrue(found.isEmpty(), "counter signs left: " + found);
    }

    @Test
    void theCharacterIsNamedForWhatTheyDo() throws IOException
    {
        try (InputStream in = ArenaCounterSignTest.class.getResourceAsStream("/assets/interregne/lang/fr_fr.json"))
        {
            assertNotNull(in);
            final Map<String, JsonElement> lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().asMap();
            assertEquals("Changer de kit", lang.get("entity.interregne.arena_vendor").getAsString());
            lang.forEach((key, text) -> {
                if (key.contains(".arena"))
                {
                    assertFalse(text.getAsString().toLowerCase(Locale.ROOT).contains("guichet"), key + ": " + text);
                }
            });
        }
    }
}
