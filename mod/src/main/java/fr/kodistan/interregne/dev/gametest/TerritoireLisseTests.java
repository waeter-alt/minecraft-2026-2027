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
import fr.kodistan.interregne.terrain.Lissage;
import fr.kodistan.interregne.terrain.TerritoireLisse;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Le premier territoire lissé à la fondation (chantier terraformation, T8 ; conception G et arbitrage 28 à 33) : bosse
 * rabotée, fente comblée ; falaise, eau, grotte et entrée de galerie intactes ; arbre du centre abattu entier, arbre de la
 * forêt gardé avec son sol ; une seule fois par endroit ; et la vraie chaîne (ville fondée → hôtel de ville → lissage →
 * message au fondateur). Chaque test fabrique son terrain (le monde de GameTest est vide), dans son propre lot car il
 * déborde de sa boîte, et le retire à la fin. Les tests sans ville mènent le lissage eux-mêmes
 * ({@link TerritoireLisse#preparer}), d'un coup.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TerritoireLisseTests
{
    /** Demi-côté du terrain fabriqué. */
    private static final int R = 26;
    private static final int BAS = 12;
    /** Demi-côté du carré de la bosse du test de la ville. */
    private static final int CARRE = 7;
    private static final int HAUT = 30;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TerritoireLisseTests()
    {
    }

    /** Une bosse d'une colonne (+2) est rabotée ; une fente de 3 de large et 4 de profondeur est comblée au ras du sol. */
    @GameTest(template = "empty", batch = "territoire_bosse", timeoutTicks = 100)
    public static void bosseRaboteeFenteComblee(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> dx == -10 && dz == -10 ? h + 2 : dx >= 4 && dx <= 6 && Math.abs(dz) <= 10 ? h - 4 : h);
            final TerritoireLisse.Chantier c = lisser(level, o, o.getX(), o.getZ(), false);
            final int bosse = sol(level, o, -10, -10);
            check(bosse <= h + 1, "bosse non rabotée : Y " + bosse + " pour un sol à " + h + " ; " + c.ligne());
            for (int dz = -10; dz <= 10; dz++)
            {
                for (int dx = 4; dx <= 6; dx++)
                {
                    final int y = sol(level, o, dx, dz);
                    check(y == h, "fente non comblée en " + dx + "," + dz + " : Y " + y + " pour " + h + " ; " + c.ligne());
                }
            }
            // Comblée par de la terre sous l'herbe, pas de vide dessous
            check(level.getBlockState(o.offset(5, h - 1 - o.getY(), 0)).is(BlockTags.DIRT), "pas de terre sous la fente comblée");
            check(!level.getBlockState(o.offset(5, h - 4 - o.getY(), 0)).isAir(), "vide sous la fente comblée");
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /**
     * Falaise de 8, mare, grotte juste sous une bosse, et une fosse dont la paroi ouvre sur une galerie : rien de tout ça
     * ne bouge, l'eau ne coule pas.
     */
    @GameTest(template = "empty", batch = "territoire_intact", timeoutTicks = 100)
    public static void falaiseEauGrotteIntactes(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            terrain(level, o, (dx, dz) -> {
                if (dx >= 12)
                {
                    return h + 8;
                }
                if (dx == -12 && dz == 12)
                {
                    return h + 2;
                }
                if (dz >= -18 && dz <= -16 && dx >= -10 && dx <= 0)
                {
                    return h - 4;
                }
                return h;
            });
            // Mare de 5 × 5, surface au ras du sol
            for (int dx = -14; dx <= -10; dx++)
            {
                for (int dz = -4; dz <= 0; dz++)
                {
                    level.setBlock(o.offset(dx, 0, dz), Blocks.WATER.defaultBlockState(), DRAPEAUX);
                    level.setBlock(o.offset(dx, -1, dz), Blocks.WATER.defaultBlockState(), DRAPEAUX);
                }
            }
            // Grotte sous la bosse de (-12, 12)
            final BlockPos grotte = o.offset(-12, 0, 12);
            level.setBlock(grotte, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            level.setBlock(grotte.below(), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            // Galerie qui part de la paroi nord de la fosse, à 2 sous le sol, sur 4 blocs
            final BlockPos galerie = o.offset(-5, -2, -19);
            for (int k = 0; k < 4; k++)
            {
                level.setBlock(galerie.north(k), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                level.setBlock(galerie.north(k).above(), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }

            final TerritoireLisse.Chantier c = lisser(level, o, o.getX(), o.getZ(), false);
            helper.runAfterDelay(40, () -> {
              try
              {
                for (int dz = -20; dz <= 20; dz++)
                {
                    check(sol(level, o, 12, dz) == h + 8, "haut de falaise changé en 12," + dz + " ; " + c.ligne());
                    check(sol(level, o, 11, dz) == h, "pied de falaise changé en 11," + dz + " ; " + c.ligne());
                }
                for (int dx = -14; dx <= -10; dx++)
                {
                    for (int dz = -4; dz <= 0; dz++)
                    {
                        check(level.getBlockState(o.offset(dx, 0, dz)).is(Blocks.WATER), "eau disparue en " + dx + "," + dz);
                    }
                }
                check(level.getBlockState(o.offset(-15, 1, -2)).isAir() && level.getBlockState(o.offset(-9, 1, -2)).isAir(),
                  "de l'eau a coulé hors de la mare");
                check(sol(level, o, -12, 12) == h + 2, "la bosse sur la grotte a bougé : Y " + sol(level, o, -12, 12));
                check(level.getBlockState(grotte).isAir() && level.getBlockState(grotte.below()).isAir(), "grotte comblée");
                for (int k = 0; k < 4; k++)
                {
                    check(level.getBlockState(galerie.north(k)).isAir(), "galerie bouchée à " + k);
                }
                check(sol(level, o, -5, -18) < h - 1, "l'entrée de la galerie a été comblée : Y " + sol(level, o, -5, -18) + " ; " + c.ligne());
                helper.succeed();
              }
              finally
              {
                  vider(level, o);
              }
            });
        }
        catch (final RuntimeException e)
        {
            vider(level, o);
            throw e;
        }
    }

    /**
     * Centre à 60 blocs à l'ouest du terrain : un arbre à moins de 42 blocs du centre (hors de la part gardée) est abattu
     * entier, feuilles comprises ; un arbre à plus de 79 blocs est gardé, et la petite bosse à son pied ne bouge pas.
     */
    @GameTest(template = "empty", batch = "territoire_arbres", timeoutTicks = 100)
    public static void arbreDuCentreAbattuForetGardee(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        final int cx = o.getX() - 60;
        final int cz = o.getZ();
        try
        {
            int[] rase = null;
            int[] foret = null;
            for (int dz = -R + 4; dz <= R - 4 && (rase == null || foret == null); dz++)
            {
                for (int dx = -R + 4; dx <= R - 4; dx++)
                {
                    final int x = o.getX() + dx;
                    final int z = o.getZ() + dz;
                    final double r = Math.hypot(x - cx, z - cz);
                    if (rase == null && r <= 42 && !Lissage.arbreGarde(x, z, cx, cz, 48, 72))
                    {
                        rase = new int[] {dx, dz};
                    }
                    if (foret == null && r >= 79 && Lissage.arbreGarde(x, z, cx, cz, 48, 72))
                    {
                        foret = new int[] {dx, dz};
                    }
                }
            }
            check(rase != null && foret != null, "mise en place : aucun emplacement d'arbre trouvé");
            final int[] bosse = {foret[0] + 1, foret[1]};
            terrain(level, o, (dx, dz) -> dx == bosse[0] && dz == bosse[1] ? h + 1 : h);
            final BlockPos piedRase = o.offset(rase[0], 1, rase[1]);
            final BlockPos piedForet = o.offset(foret[0], 1, foret[1]);
            arbre(level, piedRase);
            arbre(level, piedForet);
            // Comme sous un vrai arbre : de la terre nue sous le tronc
            level.setBlock(piedRase.below(), Blocks.DIRT.defaultBlockState(), DRAPEAUX);
            int arbreRase = 0;
            for (final BlockPos at : BlockPos.betweenClosed(piedRase.offset(-3, 0, -3), piedRase.offset(3, 8, 3)))
            {
                arbreRase += level.getBlockState(at).isAir() ? 0 : 1;
            }

            final TerritoireLisse.Chantier c = lisser(level, o, cx, cz, false);
            // Le vrai compte de l'abattage (bûches, feuilles, souche recouverte) à la place du forfait de 100 par arbre
            check(c.blocs() == arbreRase + 1, "blocs comptés " + c.blocs() + " pour un arbre de " + arbreRase + " blocs et sa souche ; " + c.ligne());
            check(level.getBlockState(piedRase.below()).is(Blocks.GRASS_BLOCK), "souche de l'arbre abattu pas recouverte d'herbe : "
              + level.getBlockState(piedRase.below()));
            for (final BlockPos at : BlockPos.betweenClosed(piedRase.offset(-3, -1, -3), piedRase.offset(3, 8, 3)))
            {
                final BlockState s = level.getBlockState(at);
                check(!s.is(BlockTags.LOGS) && !(s.getBlock() instanceof LeavesBlock), "arbre du centre pas abattu entier : " + s + " en "
                  + at.toShortString() + " ; " + c.ligne());
            }
            for (int dy = 0; dy < 5; dy++)
            {
                check(level.getBlockState(piedForet.above(dy)).is(Blocks.OAK_LOG), "arbre de la forêt touché à " + dy + " ; " + c.ligne());
            }
            check(sol(level, o, bosse[0], bosse[1]) == h + 1, "le sol au pied de l'arbre gardé a bougé ; " + c.ligne());
            check(c.abattus()[0] == 1 && c.gardes()[2] == 1, "bilan des arbres faux : " + c.ligne());
            helper.succeed();
        }
        finally
        {
            vider(level, o);
        }
    }

    /** Un endroit lissé ne l'est plus une seconde fois : une bosse refaite après le premier lissage reste. */
    @GameTest(template = "empty", batch = "territoire_unique", timeoutTicks = 100)
    public static void uneSeuleFoisParEndroit(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        try
        {
            TerritoireLisse.oublier(level, o.getX() - R, o.getZ() - R, o.getX() + R, o.getZ() + R);
            terrain(level, o, (dx, dz) -> dx == 0 && dz == 0 ? h + 2 : h);
            lisser(level, o, o.getX(), o.getZ(), true);
            check(sol(level, o, 0, 0) <= h + 1, "première fois : bosse non rabotée");
            terrain(level, o, (dx, dz) -> dx == 3 && dz == 3 ? h + 2 : h);
            final TerritoireLisse.Chantier c = lisser(level, o, o.getX(), o.getZ(), true);
            check(sol(level, o, 3, 3) == h + 2 && c.modifiees() == 0, "seconde fois : le terrain a encore bougé ; " + c.ligne());
            helper.succeed();
        }
        finally
        {
            TerritoireLisse.oublier(level, o.getX() - R, o.getZ() - R, o.getX() + R, o.getZ() + R);
            vider(level, o);
        }
    }

    /**
     * La vraie chaîne : une ville fondée (événement de MineColonies), son hôtel de ville enregistré, le lissage part tout
     * seul, étalé sur les ticks, rabote une bosse près de l'hôtel de ville et prévient le fondateur. Les chunks du
     * territoire que le monde de GameTest n'a pas chargés sont abandonnés au bout de 60 s.
     */
    @GameTest(template = "empty", batch = "territoire_ville", timeoutTicks = 2400)
    public static void villeFondeeLisseEtPrevient(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, BAS, 1));
        final int h = o.getY();
        terrain(level, o, R, (dx, dz) -> h);
        // La bosse sur un carré à part, hors de l'emprise de l'hôtel de ville au niveau max + 25 (laissée au sol automatique)
        final BlockPos carre = o.offset(44, 0, 0);
        terrain(level, carre, CARRE, (dx, dz) -> dx == 0 && dz == 0 ? h + 2 : h);
        garder(level, carre, true);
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
            garder(level, carre, false);
            vider(level, o, R);
            vider(level, carre, CARRE);
            throw e;
        }
        TerritoireLisse.forcer(true);
        IMinecoloniesAPI.getInstance().getEventBus().post(new ColonyCreatedModEvent(ville));
        final Runnable fin = () -> {
            TerritoireLisse.forcer(false);
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            ArenaSessionTests.leave(proprio);
            garder(level, carre, false);
            vider(level, o, R);
            vider(level, carre, CARRE);
        };
        // The runner's own timeout runs no clean-up: the town left standing then refused the tests next to it (six at once)
        helper.runAfterDelay(2390, () -> {
            final TerritoireLisse.Chantier c = TerritoireLisse.de(ville.getID());
            fin.run();
            helper.fail("lissage pas fini : " + (c == null ? "pas commencé" : c.ligne()));
        });
        helper.onEachTick(() -> {
            final TerritoireLisse.Chantier c = TerritoireLisse.de(ville.getID());
            if (c == null || !c.fini())
            {
                return;
            }
            try
            {
                check(sol(level, carre, 0, 0) <= h + 1, "bosse près de l'hôtel de ville non rabotée ; " + c.ligne());
                check(c.prevenu(), "fondateur pas prévenu ; " + c.ligne());
                check(c.duree() > 1, "lissage fait d'un coup, pas étalé ; " + c.ligne());
                helper.succeed();
            }
            catch (final GameTestAssertException e)
            {
                fin.run();
                throw e;
            }
            fin.run();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static TerritoireLisse.Chantier lisser(final ServerLevel level, final BlockPos o, final int cx, final int cz, final boolean unique)
    {
        final TerritoireLisse.Zone zone = new TerritoireLisse.Zone(cx, cz, o.getX() - R, o.getZ() - R, o.getX() + R, o.getZ() + R, (x, z) -> true,
          List.of(), 48, 72, 8, unique, null, -1);
        final TerritoireLisse.Chantier c = TerritoireLisse.preparer(level, zone);
        c.finir(level.getServer().getTickCount(), false);
        return c;
    }

    /** Les chunks du carré restent chargés pendant le test (le lissage abandonne un chunk non chargé). */
    private static void garder(final ServerLevel level, final BlockPos carre, final boolean oui)
    {
        for (int cx = (carre.getX() - CARRE) >> 4; cx <= (carre.getX() + CARRE) >> 4; cx++)
        {
            for (int cz = (carre.getZ() - CARRE) >> 4; cz <= (carre.getZ() + CARRE) >> 4; cz++)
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

    /** Un chêne : tronc de 5, couronne de rayon 2 (feuilles naturelles). */
    private static void arbre(final ServerLevel level, final BlockPos pied)
    {
        final BlockState feuille = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int dy = 0; dy < 5; dy++)
        {
            level.setBlock(pied.above(dy), Blocks.OAK_LOG.defaultBlockState(), DRAPEAUX);
        }
        final BlockPos centre = pied.above(5);
        for (final BlockPos at : BlockPos.betweenClosed(centre.offset(-2, -2, -2), centre.offset(2, 2, 2)))
        {
            if (at.distSqr(centre) <= 5 && level.getBlockState(at).isAir())
            {
                level.setBlock(at, feuille, DRAPEAUX);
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
