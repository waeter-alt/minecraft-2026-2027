package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.CiteScene;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.eglise.EgliseBlocks;
import fr.kodistan.interregne.cite.kit.GeantPleinBlock;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The city's creative tab holds the city's domain: every interregne block the generator places, read from the whole city
 * in memory, has its item in {@link CiteItems#all()}. A block added to a generator and forgotten in the list fails here.
 */
class CiteItemsTest
{
    /**
     * Blocks the city places that are registered without an item, so no tab can show them. {@code geant_plein} is the
     * invisible filler of giant pieces: the player places the piece through its tile's {@code GeantItem}, never the filler.
     */
    private static final Set<String> WITHOUT_ITEM = Set.of("tresor_de_la_banque", GeantPleinBlock.ID);

    @Test
    void everyInterregneBlockTheCityPlacesIsACiteItem()
    {
        final Set<Item> cite = new HashSet<>(CiteItems.all());
        final Map<String, String> missing = new TreeMap<>();
        for (final CiteScene.Part part : CiteScene.get().parts)
        {
            final String where = part.job().name();
            part.canvas().forEach((x, y, z, state) -> check(state.getBlock(), where, cite, missing));
            for (final Marker m : part.canvas().markers())
            {
                if (m.kind() == Marker.Kind.COMPTOIR)
                {
                    BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(m.id())).ifPresent(b -> check(b, where + " (comptoir)", cite, missing));
                }
            }
        }
        assertEquals(Map.of(), missing, "interregne blocks placed by the city but missing from CiteItems (block -> a structure that places it)");
    }

    @Test
    void everyKitAndChurchItemIsACiteItem()
    {
        final Set<Item> cite = new HashSet<>(CiteItems.all());
        final List<String> missing = new ArrayList<>();
        KitBlocks.ITEMS.getEntries().forEach(h -> {
            if (!cite.contains(h.get()))
            {
                missing.add(h.getId().toString());
            }
        });
        EgliseBlocks.ITEMS.getEntries().forEach(h -> {
            if (!cite.contains(h.get()))
            {
                missing.add(h.getId().toString());
            }
        });
        assertEquals(List.of(), missing);
    }

    private static void check(final Block block, final String where, final Set<Item> cite, final Map<String, String> missing)
    {
        final ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (!InterregneMod.MODID.equals(id.getNamespace()) || WITHOUT_ITEM.contains(id.getPath()))
        {
            return;
        }
        final Item item = block.asItem();
        if (item == Items.AIR)
        {
            missing.putIfAbsent(id.toString(), where + " (no item registered)");
        }
        else if (!cite.contains(item))
        {
            missing.putIfAbsent(id.toString(), where);
        }
    }
}
