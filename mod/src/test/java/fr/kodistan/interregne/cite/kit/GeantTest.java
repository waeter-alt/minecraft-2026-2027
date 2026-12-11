package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Giant pieces: placed whole and solid (a tile block at each tile anchor, the filler everywhere else), turned like a
 * blockstate, every tile's model within -16..32, and breaking one cell takes the whole piece but spares its neighbour.
 */
class GeantTest
{
    private static final Direction[] OUTS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int Y = 64;

    @Test
    void tableIsSound()
    {
        final Set<String> ids = new HashSet<>();
        assertTrue(Geant.pieces().size() >= 21, "the pieces of the concepts, the dial and the leaves of the doors");
        for (final Geant.Piece p : Geant.pieces())
        {
            assertTrue(ids.add(p.id()), "duplicate " + p.id());
            assertTrue(p.tuile() >= 1 && p.tuile() <= 3, p.id() + " tile of 1 to 3");
            assertTrue(p.tuiles() <= Geant.MAX_TUILES, p.id() + " at most 64 tiles");
            assertTrue(p.inside(p.accroche()[0], p.accroche()[1], p.accroche()[2]), p.id() + " anchor inside the piece");
            assertFalse(Geant.modelCells(p).isEmpty(), p.id() + " fills something");
            for (final int[] b : p.creux())
            {
                assertTrue(p.inside(b[0], b[1], b[2]) && p.inside(b[3], b[4], b[5]), p.id() + " hollow inside the piece");
            }
        }
        for (final String id : List.of("piece_or_geante", "bourse_geante", "nom_casino", "de_geant", "tonneau_geant", "chope_geante", "enclume_geante",
          "marteau_geant", "tete_cheval_geante", "fer_cheval_geant", "trophee_armes", "etoile_geante", "livre_geant", "fiole_geante", "sac_dos_geant",
          "gemme_taillee_geante", "arc_geant", "panneau_arche", "rosace", "cadran_clocher", "vantail_bronze"))
        {
            assertTrue(ids.contains(id), "missing piece " + id);
        }
        assertEquals(64, Geant.piece("gemme_taillee_geante").tuiles(), "the gem is the biggest piece allowed");
    }

    /** Every piece of geants.json is named in both languages: KitResourcesTest only walks the catalogue, which holds no giant piece. */
    @Test
    void everyPieceHasItsNameInFrenchAndEnglish() throws java.io.IOException
    {
        for (final String lang : List.of("fr_fr", "en_us"))
        {
            final com.google.gson.JsonObject names;
            try (java.io.Reader in = new java.io.InputStreamReader(GeantTest.class.getResourceAsStream("/assets/interregne/lang/" + lang + ".json"),
              java.nio.charset.StandardCharsets.UTF_8))
            {
                names = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            }
            for (final Geant.Piece p : Geant.pieces())
            {
                final String key = "block.interregne." + p.id();
                assertTrue(names.has(key) && !names.get(key).getAsString().isBlank(), p.id() + ": no " + key + " in " + lang);
            }
        }
    }

    /** Concepts: the rosace and the pages of the giant book glow, so their tiles give light and some faces of their models are lit. */
    @Test
    void rosaceAndBookPagesGlow() throws java.io.IOException
    {
        for (final String id : List.of("rosace", "livre_geant"))
        {
            final Geant.Piece p = Geant.piece(id);
            assertTrue(p.lumiere() > 0, id + " gives light");
            int lit = 0;
            for (int part = 0; part < p.tuiles(); part++)
            {
                try (java.io.InputStream in = GeantTest.class.getResourceAsStream("/assets/interregne/models/block/" + id + "_t" + part + ".json"))
                {
                    if (in != null && new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("\"block_light\": 15"))
                    {
                        lit++;
                    }
                }
            }
            assertTrue(lit > 0, id + ": no tile model with a lit face");
        }
        assertEquals(0, Geant.piece("tonneau_geant").lumiere(), "the other pieces stay dark");
    }

    @Test
    void tileModelsStayWithinWhatTheGameAccepts()
    {
        for (final Geant.Piece p : Geant.pieces())
        {
            final Map<BlockPos, Integer> anchors = Geant.anchors(p);
            for (final BlockPos m : Geant.modelCells(p))
            {
                final BlockPos a = p.ancre(p.part(m.getX(), m.getY(), m.getZ()));
                for (final int d : new int[] {m.getX() - a.getX(), m.getY() - a.getY(), m.getZ() - a.getZ()})
                {
                    assertTrue(d * 16 >= -16 && (d + 1) * 16 <= 32, p.id() + ": cell " + m + " is out of reach of its tile model at " + a);
                }
            }
            for (final BlockPos a : anchors.keySet())
            {
                assertFalse(Geant.inHollow(p, a.getX(), a.getY(), a.getZ()), p.id() + ": a tile block would sit in a hollow at " + a);
            }
        }
    }

    @Test
    void placedWholeAndSolidInEveryDirection()
    {
        for (final Geant.Piece p : Geant.pieces())
        {
            for (final Direction out : OUTS)
            {
                final MemoryCanvas c = new MemoryCanvas();
                Geant.put(c, p.id(), 0, Y, 0, out, true);
                final Set<BlockPos> expected = new HashSet<>();
                for (final BlockPos off : Geant.cells(p.id(), out))
                {
                    expected.add(off.offset(0, Y, 0));
                }
                final Set<BlockPos> drawn = new HashSet<>();
                final int[] tiles = {0};
                c.forEach((x, y, z, s) -> {
                    drawn.add(new BlockPos(x, y, z));
                    if (s.getBlock() instanceof GeantBlock g)
                    {
                        tiles[0]++;
                        assertEquals(p.id(), g.piece());
                        assertEquals(out, s.getValue(GeantBlock.FACING));
                        assertTrue(s.getValue(GeantBlock.PART) < p.tuiles());
                    }
                    else
                    {
                        assertInstanceOf(GeantPleinBlock.class, s.getBlock(), p.id() + " filler");
                    }
                });
                assertEquals(expected, drawn, p.id() + " facing " + out + ": no hollow cell, nothing outside the piece");
                assertEquals(Geant.anchors(p).size(), tiles[0], p.id() + " one tile block per tile");
            }
        }
    }

    @Test
    void turnsLikeABlockstateAndLooksOut()
    {
        for (final Geant.Piece p : Geant.pieces())
        {
            final List<BlockPos> north = Geant.cells(p.id(), Direction.NORTH);
            for (int q = 0; q < 4; q++)
            {
                final Direction out = OUTS[q];
                final Set<BlockPos> turned = new HashSet<>();
                for (final BlockPos b : north)
                {
                    int dx = b.getX();
                    int dz = b.getZ();
                    for (int i = 0; i < q; i++)
                    {
                        final int t = dx;
                        dx = -dz;
                        dz = t;
                    }
                    turned.add(new BlockPos(dx, b.getY(), dz));
                }
                assertEquals(turned, new HashSet<>(Geant.cells(p.id(), out)), p.id() + " turned toward " + out);
            }
            // the front (model z = 0) is the farthest toward out, the back (z = p - 1) against the wall
            final List<BlockPos> model = new ArrayList<>(Geant.modelCells(p));
            for (final Direction out : OUTS)
            {
                for (final BlockPos m : model)
                {
                    final BlockPos off = Geant.offset(p, m, out);
                    final int depth = off.getX() * out.getStepX() + off.getZ() * out.getStepZ();
                    assertEquals(p.accroche()[2] - m.getZ(), depth, p.id() + " front toward " + out);
                }
                assertEquals(BlockPos.ZERO, Geant.offset(p, new BlockPos(p.accroche()[0], p.accroche()[1], p.accroche()[2]), out), "the anchor lands on the point");
            }
        }
    }

    @Test
    void anEmptyAnchorHoldsATileWithoutCollision()
    {
        // a 3 x 3 x 1 ring: one tile of 3 anchored at its middle, which kb.js leaves empty
        final Geant.Piece ring = new Geant.Piece("anneau", "Anneau", new int[] {3, 3, 1}, new int[] {1, 0, 0}, 3, "white", "stone", List.of());
        final Set<BlockPos> border = new HashSet<>();
        for (int x = 0; x < 3; x++)
        {
            for (int y = 0; y < 3; y++)
            {
                if (x != 1 || y != 1)
                {
                    border.add(new BlockPos(x, y, 0));
                }
            }
        }
        assertEquals(new BlockPos(1, 1, 0), ring.ancre(0));
        assertNull(Geant.boite(ring, 0, border, null), "empty anchor: no invisible solid cube in the hole");
        border.add(new BlockPos(1, 1, 0));
        assertTrue(java.util.Arrays.equals(new int[] {0, 0, 0, 16, 16, 16}, Geant.boite(ring, 0, border, null)), "occupied anchor: the full cell");
        final int[] given = {2, 0, 0, 14, 8, 4};
        assertTrue(Geant.boite(ring, 0, border, given) == given, "the box kb.js gives wins");
        for (final Geant.Piece p : Geant.pieces())
        {
            for (final int part : Geant.anchors(p).values())
            {
                final boolean filled = Geant.volume(p).contains(p.ancre(part));
                assertEquals(filled, Geant.boite(p, part) != null, p.id() + " part " + part + ": collision only where the anchor is filled");
            }
        }
    }

    @Test
    void tileShapeTurnsWithTheBlockstate()
    {
        final int[] front = {0, 0, 0, 4, 16, 2};
        assertTrue(GeantBlock.forme(null, Direction.EAST).isEmpty());
        assertEquals(new AABB(0, 0, 0, 4 / 16.0, 1, 2 / 16.0), GeantBlock.forme(front, Direction.NORTH).bounds());
        assertEquals(new AABB(14 / 16.0, 0, 0, 1, 1, 4 / 16.0), GeantBlock.forme(front, Direction.EAST).bounds(), "front toward the east");
        assertEquals(new AABB(12 / 16.0, 0, 14 / 16.0, 1, 1, 1), GeantBlock.forme(front, Direction.SOUTH).bounds());
        assertEquals(new AABB(0, 0, 12 / 16.0, 2 / 16.0, 1, 1), GeantBlock.forme(front, Direction.WEST).bounds());
    }

    @Test
    void doorLeavesLeaveRoomForTheWicket()
    {
        // conception §7.1: a wicket of two leaves (2 x 2) at the bottom of the bay, a single leaf for a bay of 3
        for (final Geant.Piece p : Geant.pieces())
        {
            if (!p.id().startsWith("vantail"))
            {
                continue;
            }
            final int wide = p.l() == 3 ? 1 : 2;
            final int[] b = p.creux().get(0);
            assertEquals(wide, b[3] - b[0] + 1, p.id() + " wicket width");
            assertEquals(2, b[4] - b[1] + 1, p.id() + " wicket height");
            assertEquals(0, b[1], p.id() + " wicket at the bottom");
            assertTrue(Math.abs((b[0] + b[3]) - (p.l() - 1)) <= 1, p.id() + " wicket in the middle of the bay");
        }
    }

    @Test
    void standInConcreteFillsTheSameCellsUntilExported()
    {
        for (final Geant.Piece p : Geant.pieces())
        {
            if (Geant.exportee(p.id()))
            {
                continue;
            }
            final MemoryCanvas c = new MemoryCanvas();
            Geant.put(c, p.id(), 0, Y, 0, Direction.SOUTH);
            final BlockState stand = Geant.repli(p);
            assertTrue(stand.getBlock() != Blocks.AIR && stand.getBlock().getDescriptionId().endsWith("_concrete"), p.id() + " stand-in is concrete: " + p.repli());
            assertEquals(Geant.cells(p.id(), Direction.SOUTH).size(), c.size(), p.id());
            c.forEach((x, y, z, s) -> assertEquals(stand, s, p.id()));
        }
    }

    @Test
    void breakingTakesTheWholePieceButSparesTheNeighbour()
    {
        final String id = "piece_or_geante";
        final Geant.Piece p = Geant.piece(id);
        final MemoryCanvas c = new MemoryCanvas();
        // two identical pieces side by side, and a third of another kind behind
        Geant.put(c, id, 0, Y, 0, Direction.SOUTH, true);
        Geant.put(c, id, p.l(), Y, 0, Direction.SOUTH, true);
        Geant.put(c, "fer_cheval_geant", 0, Y, -1, Direction.SOUTH, true);
        final Set<BlockPos> a = new HashSet<>();
        Geant.cells(id, Direction.SOUTH).forEach(o -> a.add(o.offset(0, Y, 0)));
        final BlockGetter level = getter(c);

        BlockPos filler = null;
        BlockPos tile = null;
        for (final BlockPos w : a)
        {
            final BlockState s = level.getBlockState(w);
            if (s.getBlock() instanceof GeantPleinBlock && filler == null)
            {
                filler = w;
            }
            if (s.getBlock() instanceof GeantBlock && tile == null)
            {
                tile = w;
            }
        }
        assertTrue(filler != null && tile != null, "the piece has filler and tiles");
        for (final BlockPos broken : List.of(filler, tile))
        {
            final Set<BlockPos> expected = new HashSet<>(a);
            expected.remove(broken);
            assertEquals(expected, new HashSet<>(Geant.aCasser(level, broken, level.getBlockState(broken))), "breaking " + broken + " takes the rest of the piece");
        }

        // a cell of the piece rebuilt in stone by a player stays
        final BlockPos firstFiller = filler;
        final BlockPos other = a.stream().filter(w -> !w.equals(firstFiller) && level.getBlockState(w).getBlock() instanceof GeantPleinBlock).findFirst().orElseThrow();
        c.set(other.getX(), other.getY(), other.getZ(), Blocks.STONE.defaultBlockState());
        assertFalse(Geant.aCasser(level, filler, level.getBlockState(filler)).contains(other), "a cell that no longer holds the piece is spared");
        assertTrue(Geant.aCasser(level, BlockPos.ZERO, Blocks.STONE.defaultBlockState()).isEmpty(), "not a piece: nothing to break");
    }

    private static BlockGetter getter(final MemoryCanvas c)
    {
        return new BlockGetter()
        {
            @Override
            public BlockEntity getBlockEntity(final BlockPos pos)
            {
                return null;
            }

            @Override
            public BlockState getBlockState(final BlockPos pos)
            {
                return c.get(pos.getX(), pos.getY(), pos.getZ());
            }

            @Override
            public FluidState getFluidState(final BlockPos pos)
            {
                return getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight()
            {
                return 384;
            }

            @Override
            public int getMinBuildHeight()
            {
                return -64;
            }
        };
    }
}
