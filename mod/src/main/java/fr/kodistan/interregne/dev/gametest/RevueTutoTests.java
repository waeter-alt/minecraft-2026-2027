package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Revue du tuto (2026-12-24) : chaque test joue un défaut de l'acte « La guerre ». Il écrit ce qu'il voit au journal
 * (lignes « [revue] ») et réussit toujours : un constat, pas une règle.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RevueTutoTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 8;

    private RevueTutoTests()
    {
    }

    private static void dire(final String quoi)
    {
        InterregneMod.LOGGER.info("[revue] {}", quoi);
    }

    /** La rivale prête à être attaquée en représailles : défense gagnée, guerre déclarée. */
    private static RivaleData.Entree vengeance(final GameTestHelper helper, final Monde m)
    {
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
        e.phase = RivaleData.VENGEANCE;
        final String refus = Diplomacy.apply(m.joueur, m.ville, rivale(m, e), DiplomacyActionPayload.DECLARE_WAR);
        helper.assertTrue(refus == null, "déclaration refusée : " + refus);
        return e;
    }

    @GameTest(template = "empty", batch = "revue_assaut_perdu", timeoutTicks = 600)
    public static void vengeancePerdue(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "vp");
        etape(helper, m, () -> {
            final RivaleData.Entree e = vengeance(helper, m);
            RegionalTreasury.get(m.server).credit(m.ville, 1000);
            final long avant = RegionalTreasury.get(m.server).balance(m.ville);
            Diplomacy.assaultRepelled(m.server, m.ville, rivale(m, e), true);
            dire("vengeance repoussée : guerre en cours=" + Wars.get(m.server).between(m.ville.getID(), e.rivale) + ", actions=" + actions(m)
                   + ", trésor " + avant + " -> " + RegionalTreasury.get(m.server).balance(m.ville));
            dire("vengeance repoussée, on redéclare : " + Diplomacy.apply(m.joueur, m.ville, rivale(m, e), DiplomacyActionPayload.DECLARE_WAR));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_paix", timeoutTicks = 600)
    public static void paixPendantLaVengeance(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "px");
        etape(helper, m, () -> {
            final RivaleData.Entree e = vengeance(helper, m);
            dire("paix : " + Diplomacy.apply(m.joueur, m.ville, rivale(m, e), DiplomacyActionPayload.MAKE_PEACE));
            dire("paix, on redéclare : " + Diplomacy.apply(m.joueur, m.ville, rivale(m, e), DiplomacyActionPayload.DECLARE_WAR));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_avant_defense", timeoutTicks = 600)
    public static void riposteAvantDAvoirRepousse(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "ad");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            final IColony rival = rivale(m, e);
            Diplomacy.victory(m.server, rival, m.ville);
            final String refus = Diplomacy.apply(m.joueur, m.ville, rival, DiplomacyActionPayload.DECLARE_WAR);
            dire("défense perdue, on déclare la guerre avant de reconstruire : " + refus);
            final String marche = WarMarches.start(m.server, m.ville, rival, 0, 0);
            dire("… départ sans aucun soldat à soi : " + marche);
            WarMarches.recall(m.server, m.ville, rival.getID());
            Diplomacy.victory(m.server, m.ville, rival);
            dire("… hôtel de ville rival pris : phase=" + e.phase + " (DETRUITE=" + RivaleData.DETRUITE + "), actions=" + actions(m));
            e.prochain = 0;
            Rivale.etape(m.server, m.ville);
            Rivale.etape(m.server, m.ville);
            dire("… ensuite : rivale=" + e.rivale + ", phase=" + e.phase + ", « repousse » acquis=" + actions(m).contains(Parcours.REPOUSSE));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_capitule", timeoutTicks = 600)
    public static void capitulerDevantLaRivale(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "cp");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            final IColony rival = rivale(m, e);
            dire("assaut : " + Rivale.attaquer(m.level, m.ville, rival, e));
            RegionalTreasury.get(m.server).credit(m.ville, 1000);
            final long avant = RegionalTreasury.get(m.server).balance(m.ville);
            dire("capituler : " + Diplomacy.apply(m.joueur, m.ville, rival, DiplomacyActionPayload.CAPITULATE));
            dire("… trésor " + avant + " -> " + RegionalTreasury.get(m.server).balance(m.ville) + ", phase=" + e.phase);
            e.prochain = 0;
            Rivale.etape(m.server, m.ville);
            dire("… 30 s après, nouvel assaut=" + WarAssaults.hasAssault(m.ville));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_soin_tot", timeoutTicks = 600)
    public static void soinAvantLeNiveau2(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "sn");
        etape(helper, m, () -> {
            Tutorial.onSoin(m.ville, m.joueur);
            final java.util.Set<String> payes = Tutorial.entry(m.server, m.ville).payes();
            dire("soin payé avant tout : payés=" + payes + ", « doléance » payée=" + payes.contains(Parcours.DOLEANCES)
                   + ", niveau 2 payé=" + payes.contains(Parcours.NIVEAU2));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_refondation", timeoutTicks = 600)
    public static void rivaleVaincueVilleSupprimee(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "rf");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            e.phase = RivaleData.DETRUITE;
            final int id = m.ville.getID();
            IColonyManager.getInstance().deleteColonyByWorld(id, false, m.level);
            Rivale.piloter(m.server);
            final RivaleData.Entree reste = m.data().entreeSiPresente(id);
            dire("ville supprimée après sa rivale : état gardé=" + (reste != null) + ", phase=" + (reste == null ? "aucune" : reste.phase));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    // --- Set-up ---

    private record Monde(MinecraftServer server, ServerLevel level, ServerPlayer joueur, IColony ville, Runnable nettoyer, BlockPos[] hotelRival)
    {
        RivaleData data()
        {
            return RivaleData.get(server);
        }
    }

    private static Monde monde(final GameTestHelper helper, final String tag)
    {
        Rivale.auto = false;
        Rivale.oublierEnvois();
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-4, 1, -4)), helper.absolutePos(new BlockPos(8, 1, 8))))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer joueur = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "rivale_" + tag + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        joueur.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        joueur.setGameMode(GameType.SURVIVAL);
        final IColony ville = AdminTests.town(helper, joueur, "Tuto rivale " + tag + NEXT.get(), new BlockPos(2, 2, 2));
        final int cx = ville.getCenter().getX() >> 4;
        final int cz = ville.getCenter().getZ() >> 4;
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                level.setChunkForced(cx + dx, cz + dz, true);
            }
        }
        final BlockPos[] hotel = {BlockPos.ZERO};
        final Runnable nettoyer = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                if (pair[1] == ville || pair[0] == ville)
                {
                    WarAssaults.recall(pair[0], pair[1].getID());
                }
            }
            final RivaleData.Entree e = RivaleData.get(server).entreeSiPresente(ville.getID());
            if (e != null && e.rivale >= 0)
            {
                final IColony rival = IColonyManager.getInstance().getColonyByWorld(e.rivale, level);
                if (rival != null)
                {
                    WarMarches.recall(server, ville, rival.getID());
                    Wars.get(server).removeColony(rival.getID());
                    IColonyManager.getInstance().deleteColonyByWorld(rival.getID(), false, level);
                }
            }
            if (e != null)
            {
                for (final long[] chunk : new ArrayList<>(e.forces))
                {
                    level.setChunkForced((int) chunk[0], (int) chunk[1], false);
                }
            }
            RivaleData.get(server).oublier(ville.getID());
            Wars.get(server).removeColony(ville.getID());
            TutorialData.get(server).forget(RegionalTreasury.keyOf(ville));
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            ArenaSessionTests.leave(joueur);
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    level.setChunkForced(cx + dx, cz + dz, false);
                }
            }
            Rivale.auto = true;
        };
        return new Monde(server, level, joueur, ville, nettoyer, hotel);
    }

    private static IColony rivale(final Monde m, final RivaleData.Entree e)
    {
        final IColony rival = IColonyManager.getInstance().getColonyByWorld(e.rivale, m.level);
        if (rival == null)
        {
            throw new net.minecraft.gametest.framework.GameTestAssertException("pas de rivale (id " + e.rivale + ")");
        }
        return rival;
    }

    private static java.util.Set<String> actions(final Monde m)
    {
        return Tutorial.entry(m.server, m.ville).actions();
    }

    private static void etape(final GameTestHelper helper, final Monde m, final Runnable corps)
    {
        try
        {
            corps.run();
        }
        catch (final RuntimeException ex)
        {
            m.nettoyer.run();
            throw ex;
        }
    }
}
