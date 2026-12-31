package fr.kodistan.interregne.arena;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The arrow drawn on every launchpad points where the pad throws (Duncan, 2026-12-31: the pads of the starting rooms
 * were « mal orientés vers la sortie »), and the roofs of the rooms are whole, without the beacons the flags replaced.
 * Reads the files the mod ships: structures, arena files, blockstate and model of the pad.
 */
class ArenaPadArrowTest
{
    private static final String PAD = "interregne:arena_launchpad";
    private static final String BEACON = "minecraft:beacon";

    /** What the model draws is what the block says: without this, the check on the structures would prove nothing. */
    @Test
    void theChevronsPointWhereTheBlockFaces() throws IOException
    {
        final double[] drawn = chevrons(json("/assets/interregne/models/block/arena_launchpad.json"));
        final JsonObject variants = json("/assets/interregne/blockstates/arena_launchpad.json").getAsJsonObject("variants");
        for (final Direction facing : Direction.Plane.HORIZONTAL)
        {
            final JsonObject variant = variants.getAsJsonObject("facing=" + facing.getName());
            assertNotNull(variant, "no variant for " + facing);
            assertEquals("interregne:block/arena_launchpad", variant.get("model").getAsString());
            double x = drawn[0];
            double z = drawn[1];
            // A blockstate turns clockwise seen from above: north, east, south, west
            for (int turn = variant.has("y") ? variant.get("y").getAsInt() : 0; turn > 0; turn -= 90)
            {
                final double old = x;
                x = -z;
                z = old;
            }
            assertEquals(facing, Direction.getNearest(x, 0, z), "the arrow of facing=" + facing.getName());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes"})
    void everyPadPointsAtItsLanding(final String id) throws IOException
    {
        final ArenaLayout layout = ArenaLayout.parse(id, json("/data/interregne/arene/" + id + ".json"));
        final Map<BlockPos, CompoundTag> blocks = blocks(id);
        assertEquals(4, layout.safeZones().size(), "starting rooms");

        final List<String> wrong = new ArrayList<>();
        final Set<BlockPos> known = new HashSet<>();
        for (final ArenaLayout.SafeZone room : layout.safeZones())
        {
            known.add(room.pad());
            check(blocks, "salle " + room.side(), room.type(), room.pad(), room.landing(), wrong);
        }
        for (final ArenaLayout.Launchpad pad : layout.launchpads())
        {
            known.add(pad.pos());
            check(blocks, "tremplin", pad.type(), pad.pos(), pad.landing(), wrong);
        }
        blocks.forEach((pos, state) -> {
            if (PAD.equals(state.getString("Name")) && !known.contains(pos))
            {
                wrong.add("tapis en " + pos.toShortString() + " : absent du fichier d'arène, il ne lance personne");
            }
        });
        assertTrue(wrong.isEmpty(), id + " :\n" + String.join("\n", wrong));
    }

    @ParameterizedTest
    @ValueSource(strings = {"croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes"})
    void theRoofsAreWholeAndCarryNoBeacon(final String id) throws IOException
    {
        final ArenaLayout layout = ArenaLayout.parse(id, json("/data/interregne/arene/" + id + ".json"));
        final Map<BlockPos, CompoundTag> blocks = blocks(id);
        final List<String> wrong = new ArrayList<>();
        for (final ArenaLayout.SafeZone room : layout.safeZones())
        {
            final BoundingBox box = room.box();
            blocks.forEach((pos, state) -> {
                if (BEACON.equals(state.getString("Name")) && pos.getY() >= box.minY()
                      && pos.getX() >= box.minX() && pos.getX() <= box.maxX() && pos.getZ() >= box.minZ() && pos.getZ() <= box.maxZ())
                {
                    wrong.add("salle " + room.side() + " : balise en " + pos.toShortString());
                }
            });
            for (final BlockPos pos : BlockPos.betweenClosed(box.minX(), box.maxY() + 1, box.minZ(), box.maxX(), box.maxY() + 1, box.maxZ()))
            {
                if (!blocks.containsKey(pos))
                {
                    wrong.add("salle " + room.side() + " : trou dans le toit en " + pos.toShortString());
                }
            }
        }
        assertTrue(wrong.isEmpty(), id + " :\n" + String.join("\n", wrong));
    }

    private static void check(final Map<BlockPos, CompoundTag> blocks, final String what, final ArenaLayout.Exit type, final BlockPos pos,
      final BlockPos landing, final List<String> wrong)
    {
        final String where = what + ", " + pos.toShortString();
        final CompoundTag state = blocks.get(pos);
        final boolean pad = state != null && PAD.equals(state.getString("Name"));
        if (type == ArenaLayout.Exit.DROP)
        {
            // One falls through a trapdoor: an arrow there would lie
            if (pad)
            {
                wrong.add(where + " : un tapis sur une chute");
            }
            return;
        }
        if (!pad)
        {
            wrong.add(where + " : pas de tapis");
            return;
        }
        final Direction facing = Direction.byName(state.getCompound("Properties").getString("facing"));
        if (facing == null)
        {
            wrong.add(where + " : aucun facing enregistré, la flèche serait dessinée vers le nord");
            return;
        }
        // Four directions for any landing: the arrow takes the longer axis, either one when they are equal
        final int dx = landing.getX() - pos.getX();
        final int dz = landing.getZ() - pos.getZ();
        final int along = dx * facing.getStepX() + dz * facing.getStepZ();
        if (along <= 0 || along < Math.max(Math.abs(dx), Math.abs(dz)))
        {
            wrong.add(where + " : flèche vers " + facing.getName() + ", atterrissage en " + landing.toShortString());
        }
    }

    /** The direction (x, z) of the model's chevrons, unturned: from the middle of the two bars to the tip where they meet. */
    private static double[] chevrons(final JsonObject model)
    {
        final Map<String, double[][]> bars = new HashMap<>();
        for (final JsonElement element : model.getAsJsonArray("elements"))
        {
            final JsonObject bar = element.getAsJsonObject();
            if (bar.get("name").getAsString().startsWith("chevron"))
            {
                bars.put(bar.get("name").getAsString(), ends(bar));
            }
        }
        assertTrue(bars.size() >= 2, "no chevron left in the model: what draws the arrow now?");
        double x = 0;
        double z = 0;
        for (final Map.Entry<String, double[][]> left : bars.entrySet())
        {
            if (!left.getKey().endsWith("_g"))
            {
                continue;
            }
            final double[][] g = left.getValue();
            final double[][] d = bars.get(left.getKey().replace("_g", "_d"));
            assertNotNull(d, left.getKey() + " has no right half");
            // The bars lie along x: the left one's east end and the right one's west end make the tip
            x += (g[1][0] + d[0][0]) / 2 - (g[0][0] + g[1][0] + d[0][0] + d[1][0]) / 4;
            z += (g[1][1] + d[0][1]) / 2 - (g[0][1] + g[1][1] + d[0][1] + d[1][1]) / 4;
        }
        assertTrue(Math.abs(x) + Math.abs(z) > 1, "the chevrons are flat");
        return new double[] {x, z};
    }

    /** The west and east ends (x, z) of a bar, once turned around its origin as the game does (counterclockwise from above). */
    private static double[][] ends(final JsonObject bar)
    {
        final JsonArray from = bar.getAsJsonArray("from");
        final JsonArray to = bar.getAsJsonArray("to");
        final JsonObject rotation = bar.getAsJsonObject("rotation");
        assertEquals("y", rotation.get("axis").getAsString());
        final double angle = Math.toRadians(rotation.get("angle").getAsDouble());
        final double ox = rotation.getAsJsonArray("origin").get(0).getAsDouble();
        final double oz = rotation.getAsJsonArray("origin").get(2).getAsDouble();
        final double dz = (from.get(2).getAsDouble() + to.get(2).getAsDouble()) / 2 - oz;
        final double[][] ends = new double[2][];
        for (int i = 0; i < 2; i++)
        {
            final double dx = (i == 0 ? from : to).get(0).getAsDouble() - ox;
            ends[i] = new double[] {ox + dx * Math.cos(angle) + dz * Math.sin(angle), oz - dx * Math.sin(angle) + dz * Math.cos(angle)};
        }
        return ends;
    }

    /** Every block of the arena's structure but air, by its position in the arena's world. */
    private static Map<BlockPos, CompoundTag> blocks(final String id) throws IOException
    {
        final JsonArray layers = json("/data/interregne/arene/" + id + ".json").getAsJsonArray("couches");
        assertEquals(1, layers.size(), "one layer per arena");
        final JsonObject layer = layers.get(0).getAsJsonObject();
        assertEquals("interregne:arene/" + id, layer.get("structure").getAsString());
        final JsonArray origin = layer.getAsJsonArray("origine");
        final CompoundTag structure;
        try (InputStream in = ArenaPadArrowTest.class.getResourceAsStream("/data/interregne/structure/arene/" + id + ".nbt"))
        {
            assertNotNull(in, id + ".nbt is missing");
            structure = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        final ListTag palette = structure.getList("palette", Tag.TAG_COMPOUND);
        final Map<BlockPos, CompoundTag> blocks = new HashMap<>();
        for (final Tag tag : structure.getList("blocks", Tag.TAG_COMPOUND))
        {
            final CompoundTag block = (CompoundTag) tag;
            final CompoundTag state = palette.getCompound(block.getInt("state"));
            if (!"minecraft:air".equals(state.getString("Name")))
            {
                final ListTag pos = block.getList("pos", Tag.TAG_INT);
                blocks.put(new BlockPos(pos.getInt(0) + origin.get(0).getAsInt(), pos.getInt(1) + origin.get(1).getAsInt(),
                  pos.getInt(2) + origin.get(2).getAsInt()), state);
            }
        }
        return blocks;
    }

    private static JsonObject json(final String path) throws IOException
    {
        try (InputStream in = ArenaPadArrowTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, path + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
