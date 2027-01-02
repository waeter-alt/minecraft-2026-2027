package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.terrain.Foret;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Place nette à la fondation : autour de l'hôtel de ville, sol plat et plein, trous et mares bouchés, aucun arbre ni rien qui
 * flotte ; la forêt au-delà intacte ; et la vraie chaîne (ville fondée → hôtel de ville → travaux → message au fondateur).
 * Chaque test fabrique son terrain (le monde de GameTest est vide), dans son propre lot car il déborde de sa boîte, et le
 * retire à la fin.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TerritoireLisseTests
{
    /** Demi-côté du terrain fabriqué. */
    private static final int R = 26;
    /**
     * Celui de la ville fondée. Le sol rejoint ce qui est bâti à moins de 16 blocs (Lissage.abords) : les restes des tests voisins
     * tiraient vers eux, selon la place du test dans la suite, le sol contrôlé à 22 blocs.
     */
    private static final int R_VILLE = 42;
    private static final int BAS = 12;
    private static final int HAUT = 30;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TerritoireLisseTests()
    {
    }

    /** Bosses, fosse de 9, mare et grotte affleurante : tout le disque finit au même niveau, plein dessous et sans eau. */
    @GameTest(template = "empty", batch = "territoire_plat", timeoutTicks = 100)
    public static void placeNettePlateEtPleine(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> Math.abs(dx - 8) <= 2 && Math.abs(dz) <= 3 ? h - 9 : dx < -8 ? h + (-8 - dx) / 2 : h + (dx * 7 + dz * 3 & 1));
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-4, -1, 6), o.offset(0, 0, 10)))
            {
                level.setBlock(p, p.getY() == h ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState(), DRAPEAUX);
                level.setBlock(p.atY(h + 1), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-4, -2, -8), o.offset(0, -1, -5)))
            {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            final TerritoireLisse.Chantier c = lisser(level, o, o.getX(), o.getZ(), h, 14, 24);
            for (int dx = -14; dx <= 14; dx++)
            {
                for (int dz = -14; dz <= 14; dz++)
                {
                    if (dx * dx + dz * dz > 14 * 14)
                    {
                        continue;
                    }
                    check(sol(level, o, dx, dz) == h, "pas plat en " + dx + "," + dz + " : " + (sol(level, o, dx, dz) - h) + " ; " + c.ligne());
                    for (int y = h - 3; y <= h; y++)
                    {
                        final BlockState s = level.getBlockState(new BlockPos(o.getX() + dx, y, o.getZ() + dz));
                        check(!s.isAir() && s.getFluidState().isEmpty(), "vide ou eau sous la place en " + dx + "," + (y - h) + "," + dz);
                    }
                }
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Un palétuvier les pieds dans un lac : ses racines partent avec lui, l'eau reprend leur place, aucun pilier de terre. */
    @GameTest(template = "empty", batch = "territoire_mangrove", timeoutTicks = 100)
    public static void lesRacinesDePaletuvierNeSontPasDuSol(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> dx >= 4 && dx <= 19 && Math.abs(dz) <= 8 ? h - 4 : h);
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(4, -3, -8), o.offset(19, -1, 8)))
            {
                level.setBlock(p, Blocks.WATER.defaultBlockState(), DRAPEAUX);
            }
            final BlockState racine = Blocks.MANGROVE_ROOTS.defaultBlockState();
            for (final int[] r : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                for (int y = -3; y <= 3; y++)
                {
                    level.setBlock(o.offset(11 + r[0], y, r[1]), racine.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, y < 0), DRAPEAUX);
                }
            }
            for (int y = 4; y <= 8; y++)
            {
                level.setBlock(o.offset(11, y, 0), Blocks.MANGROVE_LOG.defaultBlockState(), DRAPEAUX);
            }
            level.setBlock(o.offset(11, 9, 0), Blocks.MANGROVE_LEAVES.defaultBlockState(), DRAPEAUX);
            final TerritoireLisse.Chantier c = lisser(level, o, o.getX(), o.getZ(), h, 14, 24);
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(8, -3, -4), o.offset(14, 10, 4)))
            {
                final BlockState s = level.getBlockState(p);
                check(p.getY() < h ? s.is(Blocks.WATER) : s.isAir(), s + " à la place du palétuvier en " + p.subtract(o).toShortString() + " ; " + c.ligne());
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Une vraie forêt serrée (chênes, chênes noirs, champignon géant) : plus un bloc d'arbre près du centre, celle d'après entière. */
    @GameTest(template = "empty", batch = "territoire_arbres", timeoutTicks = 100)
    public static void aucunArbreNiRienQuiFlotte(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            int poses = 0;
            for (int dz = -21; dz <= 21; dz += 6)
            {
                for (int dx = -21; dx <= 21; dx += 6)
                {
                    final var quoi = (dx + dz) % 4 == 0 ? TreeFeatures.DARK_OAK : (dx + dz) % 4 == 2 ? TreeFeatures.OAK : TreeFeatures.HUGE_RED_MUSHROOM;
                    final BlockPos pied = o.offset(dx, 1, dz);
                    poses += level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(quoi)
                      .place(level, level.getChunkSource().getGenerator(), RandomSource.create(pied.asLong()), pied) ? 1 : 0;
                }
            }
            check(poses > 40, "mise en place : " + poses + " arbres seulement");
            // Des restes d'un ancien abattage, qui flottent déjà
            level.setBlock(o.offset(3, 14, 0), Blocks.OAK_LEAVES.defaultBlockState(), DRAPEAUX);
            level.setBlock(o.offset(4, 14, 0), Blocks.OAK_LOG.defaultBlockState(), DRAPEAUX);
            final TerritoireLisse.Chantier c = lisser(level, o, o.getX() - R, o.getZ(), h, 14, 30);
            int flottants = 0;
            int gardes = 0;
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-R, 1, -R), o.offset(R, HAUT - 1, R)))
            {
                final BlockState s = level.getBlockState(p);
                if (s.isAir())
                {
                    continue;
                }
                flottants += Foret.flotte(level, p.immutable()) ? 1 : 0;
                gardes += s.is(BlockTags.LOGS) ? 1 : 0;
                // Le bord du rayon ondule de 6 et une couronne déborde de 6
                check(Math.hypot(p.getX() - (o.getX() - R), p.getZ() - o.getZ()) > 18, s + " encore près du centre en " + p.toShortString() + " ; " + c.ligne());
            }
            check(flottants == 0, flottants + " blocs flottent ; " + c.ligne());
            check(gardes > 20, "la forêt au-delà du rayon a disparu ; " + c.ligne());
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Contre-visite 5 : des bambous restaient collés à l'hôtel de ville, dans l'emprise de son plan. */
    @GameTest(template = "empty", batch = "territoire_bambou", timeoutTicks = 100)
    public static void aucunBambouContreLHotelDeVille(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            for (final int dx : new int[] {-4, 9, 14})
            {
                for (int y = 1; y <= 12; y++)
                {
                    level.setBlock(o.offset(dx, y, 0), Blocks.BAMBOO.defaultBlockState(), DRAPEAUX);
                }
            }
            final TerritoireLisse.Zone zone = new TerritoireLisse.Zone(o.getX(), o.getZ(), h, o.getX() - R, o.getZ() - R, o.getX() + R, o.getZ() + R,
              (x, z) -> true, List.of(new net.minecraft.world.level.levelgen.structure.BoundingBox(o.getX() - 10, h, o.getZ() - 10, o.getX() + 10, h + 20, o.getZ() + 10)),
              14, 30, null, -1);
            TerritoireLisse.preparer(level, zone).finir(level.getServer().getTickCount(), false);
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-14, 1, 0), o.offset(14, 13, 0)))
            {
                check(!level.getBlockState(p).is(Blocks.BAMBOO), "bambou resté en " + (p.getX() - o.getX()));
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Contre-visite 7 : la fondation remplissait de terre la rigole d'un potager et la fontaine d'un village. */
    @GameTest(template = "empty", batch = "territoire_potager", timeoutTicks = 100)
    public static void leauDUnPotagerReste(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> h);
            for (int dx = 12; dx <= 16; dx++)
            {
                for (int dz = -4; dz <= 4; dz++)
                {
                    level.setBlock(o.offset(dx, 0, dz), dx == 14 && Math.abs(dz) < 4 ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState(), DRAPEAUX);
                }
            }
            lisser(level, o, o.getX(), o.getZ(), h, 14, 30).finir(level.getServer().getTickCount(), false);
            check(level.getBlockState(o.offset(14, 0, 0)).is(Blocks.WATER), "la rigole du potager est comblée");
            check(level.getBlockState(o.offset(13, 0, 0)).is(Blocks.FARMLAND), "le potager est entamé");
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Contre-visite 8 : la branche du voisin prenait la cime d'un tronc, dont le bas restait debout sur une butte. */
    @GameTest(template = "empty", batch = "territoire_tronc", timeoutTicks = 100)
    public static void unTroncGardeSaCimeMalgreLaBrancheDuVoisin(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> dx >= 2 ? h + 3 : h);
            for (int y = 1; y <= 9; y++)
            {
                level.setBlock(o.offset(0, y, 0), Blocks.DARK_OAK_LOG.defaultBlockState(), DRAPEAUX);
                if (y >= 4)
                {
                    level.setBlock(o.offset(2, y, 0), Blocks.DARK_OAK_LOG.defaultBlockState(), DRAPEAUX);
                }
            }
            level.setBlock(o.offset(1, 6, 0), Blocks.DARK_OAK_LOG.defaultBlockState(), DRAPEAUX);
            for (int dx = -2; dx <= 4; dx++)
            {
                level.setBlock(o.offset(dx, 10, 0), Blocks.DARK_OAK_LEAVES.defaultBlockState(), DRAPEAUX);
            }
            final var voisin = Foret.arbre(level, o.offset(2, 4, 0));
            final var arbre = Foret.arbre(level, o.offset(0, 1, 0));
            for (int y = 1; y <= 9; y++)
            {
                check(!voisin.bois().contains(o.offset(0, y, 0).asLong()), "le voisin prend le tronc à " + y);
                check(arbre.bois().contains(o.offset(0, y, 0).asLong()), "le tronc perd son bois à " + y);
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Contre-visite 8 : refaite au-dessus d'une grotte, la pente n'avait qu'un bloc d'épaisseur et se voyait percée. */
    @GameTest(template = "empty", batch = "territoire_peau", timeoutTicks = 100)
    public static void unePenteSurUneGrotteNEstPasPercee(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> dx > 16 ? h + 12 : h);
            for (int dx = 17; dx <= 26; dx++)
            {
                for (int y = 1; y <= 9; y++)
                {
                    level.setBlock(o.offset(dx, y, 0), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
            }
            lisser(level, o, o.getX(), o.getZ(), h, 10, 28);
            for (int dx = 11; dx <= 26; dx++)
            {
                final int ici = sol(level, o, dx, 0);
                for (final int[] d : new int[][] {{-1, 0}, {0, 1}, {0, -1}})
                {
                    for (int y = sol(level, o, dx + d[0], d[1]) + 1; y < ici; y++)
                    {
                        check(!level.getBlockState(new BlockPos(o.getX() + dx, y, o.getZ())).isAir(), "trou dans la pente à " + dx + ", " + (y - h));
                    }
                }
            }
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Contre-visite 6 : autour d'une cabane de marais sur pilotis, le sol remonté laissait une cuvette de cinq blocs. */
    @GameTest(template = "empty", batch = "territoire_pilotis", timeoutTicks = 100)
    public static void cabaneSurPilotisSansCuvette(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        final var avant = level.getBiome(o.offset(19, 0, 0));
        final var marais = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                             .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.SWAMP);
        try
        {
            terrain(level, o, (dx, dz) -> dx > 9 ? h - 5 : h);
            net.minecraft.server.commands.FillBiomeCommand.fill(level, o.offset(10, -8, -9), o.offset(27, 6, 9), marais);
            for (int dx = 17; dx <= 22; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    level.setBlock(o.offset(dx, -1, dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), DRAPEAUX);
                    level.setBlock(o.offset(dx, 2, dz), Blocks.SPRUCE_PLANKS.defaultBlockState(), DRAPEAUX);
                    for (int y = dx == 17 && dz == 3 ? -3 : -4; y < -1 && (dx == 17 || dx == 22) && Math.abs(dz) == 3; y++)
                    {
                        level.setBlock(o.offset(dx, y, dz), Blocks.OAK_LOG.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
            lisser(level, o, o.getX(), o.getZ(), h, 14, 30).finir(level.getServer().getTickCount(), false);
            for (int dx = 9; dx <= 16; dx++)
            {
                check(sol(level, o, dx, 0) >= h - 2, "cuvette devant la cabane, à " + dx + " : " + (sol(level, o, dx, 0) - h));
            }
            for (int y = -5; y <= -2; y++)
            {
                check(!level.getBlockState(o.offset(19, y, 0)).isAir(), "vide resté sous le plancher, à " + y);
            }
            check(level.getBlockState(o.offset(19, -1, 0)).is(Blocks.SPRUCE_PLANKS), "le plancher a disparu");
            helper.succeed();
        }
        finally
        {
            net.minecraft.server.commands.FillBiomeCommand.fill(level, o.offset(10, -8, -9), o.offset(27, 6, 9), avant);
            vider(level, o);
        }
    }

    /**
     * La vraie chaîne : une ville fondée (événement de MineColonies), son hôtel de ville enregistré, les travaux partent tout
     * seuls, étalés sur les ticks. Les chunks que le monde de GameTest n'a pas chargés sont abandonnés au bout de 60 s : le
     * fondateur n'est alors pas prévenu, puisque ce serait faux.
     */
    @GameTest(template = "empty", batch = "territoire_ville", timeoutTicks = 4000)
    public static void villeFondeePlaceNette(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        terrain(level, o, R_VILLE, (dx, dz) -> dx > 14 ? h - 8 : dx < -8 ? h + 6 : h);
        garder(level, o, true);
        final ServerPlayer proprio = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "territoire"));
        proprio.teleportTo(level, o.getX() + 0.5, h + 1, o.getZ() + 0.5, 0, 0);
        final IColony ville;
        try
        {
            ville = ville(level, proprio, o.above());
        }
        catch (final RuntimeException e)
        {
            ArenaSessionTests.leave(proprio);
            garder(level, o, false);
            vider(level, o, R_VILLE);
            throw e;
        }
        TerritoireLisse.forcer(true);
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(ville));
        final Runnable fin = () -> {
            TerritoireLisse.forcer(false);
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            ArenaSessionTests.leave(proprio);
            garder(level, o, false);
            vider(level, o, R_VILLE);
        };
        final boolean[] arrete = {false};
        final java.util.concurrent.CompletableFuture<?>[] lumiere = {null};
        // The runner's own timeout runs no clean-up: the town left standing then refused the tests next to it (six at once)
        helper.runAfterDelay(3900, () -> {
            if (arrete[0])
            {
                return;
            }
            final TerritoireLisse.Chantier c = TerritoireLisse.de(ville.getID());
            fin.run();
            helper.fail("lissage pas fini : " + (c == null ? "pas commencé" : c.ligne()));
        });
        helper.onEachTick(() -> {
            if (arrete[0])
            {
                // 60 000 blocs changés : la lumière en retard ferait tomber les tests d'éclairage qui suivent (la salle de tir)
                if (lumiere[0] != null && lumiere[0].isDone())
                {
                    helper.succeed();
                }
                else
                {
                    // Le calcul de la lumière suit l'horloge, pas les ticks : 4000 ticks de GameTest passent en 2 s, moins qu'il ne lui faut sur une machine occupée
                    java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
                }
                return;
            }
            final TerritoireLisse.Chantier c = TerritoireLisse.de(ville.getID());
            if (c == null || !c.fini())
            {
                return;
            }
            arrete[0] = true;
            try
            {
                for (final int dx : new int[] {-22, -18, -14, -11, 18, 22})
                {
                    check(sol(level, o, dx, 0) == h, "pas plat à " + dx + " blocs de l'hôtel de ville : " + (sol(level, o, dx, 0) - h) + " ; " + c.ligne());
                }
                check(c.prevenu() == (c.abandonnes() == 0), "message au fondateur faux ; " + c.ligne());
                check(c.duree() > 1, "travaux faits d'un coup, pas étalés ; " + c.ligne());
            }
            finally
            {
                fin.run();
            }
            lumiere[0] = level.getChunkSource().getLightEngine().waitForPendingTasks(o.getX() >> 4, o.getZ() >> 4);
        });
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static TerritoireLisse.Chantier lisser(final ServerLevel level, final BlockPos o, final int cx, final int cz, final int h, final int plat,
      final int rayon)
    {
        final TerritoireLisse.Zone zone = new TerritoireLisse.Zone(cx, cz, h, o.getX() - R, o.getZ() - R, o.getX() + R, o.getZ() + R, (x, z) -> true,
          List.of(), plat, rayon, null, -1);
        final TerritoireLisse.Chantier c = TerritoireLisse.preparer(level, zone);
        c.finir(level.getServer().getTickCount(), false);
        return c;
    }

    /** Les chunks du carré restent chargés pendant le test (le lissage abandonne un chunk non chargé). */
    private static void garder(final ServerLevel level, final BlockPos carre, final boolean oui)
    {
        for (int cx = (carre.getX() - R_VILLE) >> 4; cx <= (carre.getX() + R_VILLE) >> 4; cx++)
        {
            for (int cz = (carre.getZ() - R_VILLE) >> 4; cz <= (carre.getZ() + R_VILLE) >> 4; cz++)
            {
                level.setChunkForced(cx, cz, oui);
            }
        }
    }

    private static int sol(final ServerLevel level, final BlockPos o, final int dx, final int dz)
    {
        return Terrain.probe(level, o.getX() + dx, o.getZ() + dz).ground();
    }

    @FunctionalInterface
    private interface Hauteur
    {
        int at(int dx, int dz);
    }

    /** Pierre, trois de terre, herbe à la hauteur donnée ; air au-dessus. */
    private static void terrain(final ServerLevel level, final BlockPos o, final Hauteur hauteur)
    {
        terrain(level, o, R, hauteur);
    }

    private static void terrain(final ServerLevel level, final BlockPos o, final int r, final Hauteur hauteur)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int h = hauteur.at(dx, dz);
                // Une île laissée très haut par un autre test cacherait ce terrain
                for (int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, o.getX() + dx, o.getZ() + dz); y >= o.getY() + HAUT; y--)
                {
                    level.setBlock(pos.set(o.getX() + dx, y, o.getZ() + dz), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    final Block b = y > h ? Blocks.AIR : y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).is(b))
                    {
                        level.setBlock(pos, b.defaultBlockState(), DRAPEAUX);
                    }
                }
            }
        }
    }

    private static void vider(final ServerLevel level, final BlockPos o)
    {
        vider(level, o, R);
    }

    private static void vider(final ServerLevel level, final BlockPos o, final int r)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r - 1; dx <= r + 1; dx++)
        {
            for (int dz = -r - 1; dz <= r + 1; dz++)
            {
                for (int y = o.getY() - BAS; y < o.getY() + HAUT; y++)
                {
                    pos.set(o.getX() + dx, y, o.getZ() + dz);
                    if (!level.getBlockState(pos).isAir())
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /** Une vraie ville (hôtel de ville seul, sur une dalle de pierre), sans l'événement de fondation. */
    private static IColony ville(final ServerLevel level, final ServerPlayer proprio, final BlockPos hall)
    {
        StructurePacks.waitUntilFinishedLoading();
        final BlockState etat = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, etat, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(hall) instanceof final AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte d'hôtel de ville");
        }
        hut.setStructurePack(StructurePacks.getStructurePack("Medieval Spruce"));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, proprio, "Territoire lissé", "Medieval Spruce");
        if (ville == null)
        {
            throw new GameTestAssertException("la ville n'a pas pu être fondée");
        }
        ville.getBuildingManager().addNewBuilding(hut, level);
        return ville;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }
}
