package fr.kodistan.interregne.client.catalogue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.storage.StructurePackMeta;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which packs the catalogue offers as styles, and how the styles are named.
 */
class StylePacksTest
{
    /**
     * The pack.json Structurize writes for every player, as found in a real game folder.
     */
    private static final String LOCAL_JSON =
      "{\"version\":1,\"pack-format\":1,\"desc\":\"This is your local Structurepack. This is where all your scans go.\","
        + "\"authors\":[\"Dev\"],\"mods\":[\"structurize\"],\"name\":\"%s\",\"icon\":\"\"}";

    private static final String STYLE_JSON =
      "{\"version\":1,\"pack-format\":1,\"desc\":\"[Easy] Pagodas everywhere\",\"authors\":[\"Someone\"],"
        + "\"mods\":[\"minecolonies\"],\"name\":\"%s\",\"icon\":\"\"}";

    private static StructurePackMeta pack(final String json, final String name, final String owner, final boolean immutable)
    {
        final JsonObject object = JsonParser.parseString(String.format(json, name)).getAsJsonObject();
        final StructurePackMeta meta = new StructurePackMeta(object, Path.of("blueprints", name), owner);
        meta.setImmutable(immutable);
        return meta;
    }

    @Test
    void localPackIsHiddenWhateverItsName()
    {
        // Structurize creates one per player, under the player's own name
        for (final String name : new String[] {"Dev", "Duncan", "Luca", "Quelqu'un d'autre"})
        {
            final StructurePackMeta local = pack(LOCAL_JSON, name, "Local", false);
            assertTrue(StylePacks.isLocal(local), name);
            assertFalse(StylePacks.isOffered(local, false), name);
        }
    }

    @Test
    void localPackIsRecognisedByItsDescriptionEvenIfTheOwnerDiffers()
    {
        assertFalse(StylePacks.isOffered(pack(LOCAL_JSON, "Dev", "autre", false), false));
    }

    @Test
    void normalStyleStaysVisible()
    {
        final StructurePackMeta style = pack(STYLE_JSON, "Pagoda", "minecolonies", true);
        assertFalse(StylePacks.isLocal(style));
        assertTrue(StylePacks.isOffered(style, false));
        assertTrue(StylePacks.isOffered(style, true));
    }

    @Test
    void aStyleNamedLikeAContributorIsNotHidden()
    {
        // The name never decides: a shipped style called "Dev" would still show
        assertTrue(StylePacks.isOffered(pack(STYLE_JSON, "Dev", "minecolonies", true), false));
    }

    @Test
    void showingLocalPacksBringsThemBack()
    {
        assertTrue(StylePacks.isOffered(pack(LOCAL_JSON, "Duncan", "Local", false), true));
    }

    @Test
    void disabledAndSharedPacksStayHiddenEvenWhenLocalOnesAreShown()
    {
        final StructurePackMeta disabled = pack(STYLE_JSON, "Colonial", "minecolonies", true);
        disabled.setDisabled(true);
        assertFalse(StylePacks.isOffered(disabled, true));
        assertFalse(StylePacks.isOffered(pack(STYLE_JSON, CatalogueIndex.SHARED_PACK, "interregne", true), true));
    }

    @Test
    void pagodaIsNowMedievalJapan()
    {
        final StructurePackMeta pagoda = pack(STYLE_JSON, "Pagoda", "minecolonies", true);
        assertEquals("Japon médiéval", StyleNames.name(pagoda));
        assertTrue(StyleNames.desc(pagoda).contains("Japon médiéval"));
        assertFalse(StyleNames.desc(pagoda).toLowerCase().contains("empire"));
    }
}
