package fr.kodistan.interregne.cite.kit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlock;
import fr.kodistan.interregne.cite.eglise.HorlogeBlock;
import fr.kodistan.interregne.cite.jeux.AmpouleBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The new kinds of kit blocks are wired like their vanilla counterparts: doors placed whole (double item), railings linked
 * through the fence tags, hedges that never decay, panes and lanterns; and the blocks written in Java (giant pieces, their
 * filler, the effect source, the bulb, the clocks, the cloth banner) have the item, the block entity and the shape planned.
 */
class KitGenresTest
{
    private static Block block(final String id)
    {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id));
    }

    private static JsonObject json(final String path)
    {
        try (InputStream in = KitGenresTest.class.getResourceAsStream("/" + path))
        {
            assertNotNull(in, "missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /** Tag entries are optional: a kit block not registered yet must not break the vanilla tag it joins. */
    private static Set<String> optionalTagValues(final String path)
    {
        final Set<String> ids = new HashSet<>();
        for (final JsonElement v : json(path).getAsJsonArray("values"))
        {
            final JsonObject o = v.getAsJsonObject();
            assertFalse(o.get("required").getAsBoolean(), path + ": " + o.get("id") + " must be optional");
            ids.add(o.get("id").getAsString());
        }
        return ids;
    }

    @Test
    void kindsAreTheirVanillaCounterparts()
    {
        final Map<String, Class<?>> kinds = Map.of("door", DoorBlock.class, "pane", IronBarsBlock.class, "fence", FenceBlock.class, "lantern", LanternBlock.class,
          "leaves", LeavesBlock.class);
        final Set<String> fences = optionalTagValues("data/minecraft/tags/block/fences.json");
        final Set<String> wooden = optionalTagValues("data/minecraft/tags/block/wooden_fences.json");
        for (final KitCatalog.Entry e : KitCatalog.load())
        {
            final Class<?> expected = kinds.get(e.kind());
            if (expected == null)
            {
                continue;
            }
            final Block b = block(e.id());
            assertInstanceOf(expected, b, e.id());
            final Item item = b.asItem();
            if (e.kind().equals("door"))
            {
                assertInstanceOf(DoubleHighBlockItem.class, item, e.id() + ": a door item places both halves");
            }
            if (e.kind().equals("fence"))
            {
                assertTrue(fences.contains("interregne:" + e.id()) && wooden.contains("interregne:" + e.id()), e.id() + " in the fence tags");
            }
            if (e.kind().equals("leaves"))
            {
                final BlockState s = b.defaultBlockState();
                assertTrue(s.getValue(LeavesBlock.PERSISTENT), e.id() + " never decays");
                assertFalse(s.isRandomlyTicking(), e.id() + " has no random tick");
                assertFalse(s.canOcclude(), e.id() + " drawn like foliage");
            }
        }
    }

    @Test
    void railingIsListedInTheFenceAndAxeTags()
    {
        assertTrue(optionalTagValues("data/minecraft/tags/block/fences.json").contains("interregne:rambarde"));
        assertTrue(optionalTagValues("data/minecraft/tags/block/wooden_fences.json").contains("interregne:rambarde"));
        assertTrue(optionalTagValues("data/minecraft/tags/block/mineable/axe.json").containsAll(List.of("interregne:rambarde", "interregne:porte_cloutee",
          "interregne:porte_sombre")));
    }

    @Test
    void giantPiecesHaveTheirItemAndNoFillerItem()
    {
        final Set<Item> kit = new HashSet<>(KitBlocks.items());
        for (final Geant.Piece p : Geant.pieces())
        {
            final Block b = KitBlocks.get(p.id());
            assertInstanceOf(GeantBlock.class, b, p.id());
            assertInstanceOf(GeantItem.class, b.asItem(), p.id() + " is placed whole by its item");
            assertTrue(kit.contains(b.asItem()), p.id() + " in the city's tab");
            assertTrue(b.defaultBlockState().getValues().containsKey(GeantBlock.PART), p.id());
        }
        final Block filler = KitBlocks.get(GeantPleinBlock.ID);
        assertInstanceOf(GeantPleinBlock.class, filler);
        assertSame(Items.AIR, filler.asItem(), "the filler has no item");
        assertEquals(RenderShape.INVISIBLE, filler.defaultBlockState().getRenderShape());
        assertTrue(filler.defaultBlockState().propagatesSkylightDown(null, null), "the filler lets light through");
    }

    @Test
    void javaBlocksAreWiredAsPlanned()
    {
        final Set<Item> kit = new HashSet<>(KitBlocks.items());
        for (final String id : List.of(FoyerBlock.ID, AmpouleBlock.ID, HorlogeBlock.CLOCHER, HorlogeBlock.LANTERNON, BanniereTissuBlock.ID))
        {
            assertTrue(kit.contains(KitBlocks.get(id).asItem()), id + " in the city's tab");
        }
        for (final String id : List.of(AmpouleBlock.ID, HorlogeBlock.CLOCHER, HorlogeBlock.LANTERNON, BanniereTissuBlock.ID))
        {
            assertInstanceOf(EntityBlock.class, KitBlocks.get(id), id + " has a block entity");
            assertTrue(KitBlocks.get(id).defaultBlockState().hasBlockEntity(), id);
        }
        assertEquals(RenderShape.ENTITYBLOCK_ANIMATED, KitBlocks.get(HorlogeBlock.CLOCHER).defaultBlockState().getRenderShape());
        assertEquals(RenderShape.ENTITYBLOCK_ANIMATED, KitBlocks.get(BanniereTissuBlock.ID).defaultBlockState().getRenderShape());
        assertTrue(KitBlockEntities.HORLOGE_CLOCHER.get().isValid(KitBlocks.get(HorlogeBlock.CLOCHER).defaultBlockState()));
        assertTrue(KitBlockEntities.HORLOGE_LANTERNON.get().isValid(KitBlocks.get(HorlogeBlock.LANTERNON).defaultBlockState()));

        final BlockState foyer = KitBlocks.get(FoyerBlock.ID).defaultBlockState();
        assertEquals(RenderShape.INVISIBLE, foyer.getRenderShape());
        assertTrue(foyer.getCollisionShape(null, null).isEmpty(), "the effect source has no collision");
        for (final FoyerBlock.Effet effet : FoyerBlock.Effet.values())
        {
            assertNotNull(FoyerBlock.particule(effet), effet.getSerializedName());
            assertEquals(effet, foyer.setValue(FoyerBlock.EFFET, effet).getValue(FoyerBlock.EFFET));
        }
        assertEquals(List.of("fumee", "etincelles", "enchantement", "bulles", "scintillement", "portail"),
          List.of(FoyerBlock.Effet.values()).stream().map(FoyerBlock.Effet::getSerializedName).toList());
    }
}
