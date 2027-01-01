package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.TutorialActionPayload;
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
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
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
 * Revue du tuto (2026-12-24) : chaque test rejoue un défaut trouvé dans l'acte « La guerre » et vérifie qu'il est corrigé.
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


    /** La rivale prête à être attaquée en représailles : défense gagnée, troupes devant elle. */
    private static RivaleData.Entree vengeance(final GameTestHelper helper, final Monde m)
    {
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
        e.phase = RivaleData.VENGEANCE;
        final String refus = GuerreEssai.attaquer(m.joueur, m.ville, rivale(m, e), 0, 0);
        helper.assertTrue(refus == null, "attaque refusée : " + refus);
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
            // The march gave way to the assault just repelled
            fr.kodistan.interregne.war.WarMarches.recall(m.server, m.ville, e.rivale);
            Diplomacy.assaultRepelled(m.server, m.ville, rivale(m, e), true);
            helper.assertTrue(!Wars.get(m.server).between(m.ville.getID(), e.rivale), "la guerre dure après l'assaut repoussé");
            helper.assertTrue(!actions(m).contains(Parcours.GUERRE) && !actions(m).contains(Parcours.ASSAUT), "la carte ne redemande pas la guerre : " + actions(m));
            helper.assertTrue(RegionalTreasury.get(m.server).balance(m.ville) == avant, "la rivale a pris un tribut");
            redeclarer(helper, m, e);
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_paix", timeoutTicks = 600)
    public static void seRendreALaRivaleNeCouteRien(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "px");
        etape(helper, m, () -> {
            final RivaleData.Entree e = vengeance(helper, m);
            RegionalTreasury.get(m.server).credit(m.ville, 1000);
            final long avant = RegionalTreasury.get(m.server).balance(m.ville);
            final long influence = fr.kodistan.interregne.politics.Influence.get(m.server, m.ville.getID());
            final String refus = Diplomacy.apply(m.joueur, m.ville, rivale(m, e), DiplomacyActionPayload.SE_RENDRE);
            helper.assertTrue(refus == null, "reddition refusée : " + refus);
            helper.assertTrue(!Wars.get(m.server).between(m.ville.getID(), e.rivale) && e.phase == RivaleData.VENGEANCE, "la guerre dure, ou phase " + e.phase);
            helper.assertTrue(!actions(m).contains(Parcours.GUERRE) && !actions(m).contains(Parcours.ASSAUT), "la carte ne redemande pas l'attaque après la reddition");
            helper.assertTrue(RegionalTreasury.get(m.server).balance(m.ville) == avant && fr.kodistan.interregne.politics.Influence.get(m.server, m.ville.getID()) == influence,
              "se rendre à la rivale coûte quelque chose");
            final long now = m.server.overworld().getGameTime();
            helper.assertTrue(Wars.get(m.server).shieldLeft(m.ville.getID(), now) == 0 && Wars.get(m.server).shieldLeft(e.rivale, now) == 0, "un bouclier après la reddition du tuto");
            helper.assertTrue(fr.kodistan.interregne.politics.Influence.get(m.server, e.rivale) == 0, "la rivale gagne de l'Influence");
            redeclarer(helper, m, e);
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
            final String refus = GuerreEssai.attaquer(m.joueur, m.ville, rival, 0, 0);
            helper.assertTrue(refus != null && refus.contains("Repousse d'abord"), "riposte acceptée avant la défense : " + refus);
            helper.assertTrue(!Wars.get(m.server).declaredBy(m.ville.getID(), rival.getID()), "guerre déclarée malgré le refus");
            // Même par un autre chemin (guerre ouverte par l'Intendance), la rivale prise ne laisse rien d'infaisable
            helper.assertTrue(fr.kodistan.interregne.politics.Guerres.attaquerGratuitement(m.server, m.ville, rival) == null, "attaque de l'Intendance refusée");
            fr.kodistan.interregne.war.WarMarches.recall(m.server, m.ville, rival.getID());
            Diplomacy.victory(m.server, m.ville, rival);
            helper.assertTrue(e.phase == RivaleData.DETRUITE && actions(m).contains(Parcours.REPOUSSE) && actions(m).contains(Parcours.CONQUETE),
              "rivale prise, phase " + e.phase + ", actions " + actions(m));
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_capitule", timeoutTicks = 600)
    public static void seRendreQuandLaRivaleAttaque(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "cp");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            final IColony rival = rivale(m, e);
            final String assaut = Rivale.attaquer(m.level, m.ville, rival, e);
            helper.assertTrue(assaut == null, "assaut refusé : " + assaut);
            RegionalTreasury.get(m.server).credit(m.ville, 1000);
            final long avant = RegionalTreasury.get(m.server).balance(m.ville);
            final String refus = Diplomacy.apply(m.joueur, m.ville, rival, DiplomacyActionPayload.SE_RENDRE);
            helper.assertTrue(refus != null && refus.contains("repousse son assaut"), "reddition acceptée par la rivale : " + refus);
            helper.assertTrue(RegionalTreasury.get(m.server).balance(m.ville) == avant, "tribut payé à la rivale");
            helper.assertTrue(WarAssaults.hasAssault(m.ville), "l'assaut s'est arrêté");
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
            helper.assertTrue(!payes.contains(Parcours.DOLEANCES), "un soin payé avant le niveau 2 valide l'étape : " + payes);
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
            helper.assertTrue(reste == null, "l'état de la rivale vaincue reste au numéro " + id);
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_loin", timeoutTicks = 600)
    public static void laCarteRameneQuiEstLoin(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "ln");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            for (final int phase : new int[] {RivaleData.A_BATIR, RivaleData.DEFENSE})
            {
                e.phase = phase;
                final var chez = m.ville.getCenter();
                m.joueur.setPos(chez.getX() + 0.5, chez.getY(), chez.getZ() + 0.5);
                final int pres = Rivale.etat(m.level, m.ville, e).phase();
                helper.assertTrue(pres == fr.kodistan.interregne.network.RivaleSyncPayload.EN_ROUTE, "chez lui, la rivale est en route : " + pres);
                m.joueur.setPos(chez.getX() + 400, chez.getY(), chez.getZ());
                final int loin = Rivale.etat(m.level, m.ville, e).phase();
                helper.assertTrue(loin == fr.kodistan.interregne.network.RivaleSyncPayload.AUCUNE, "loin de sa ville, la carte ne le ramène pas : " + loin);
            }
            helper.assertTrue(!Wars.get(m.server).between(m.ville.getID(), e.rivale), "en guerre avant « Je suis prêt »");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_messager", timeoutTicks = 600)
    public static void lAssautAttendLeMessagerEtUnSoldat(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "pr");
        etape(helper, m, () -> {
            final RivaleData.Entree e = m.data().entree(m.ville.getID());
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(e.messager != null, "pas de messager");
            helper.assertTrue(m.level.getEntity(e.messager) != null, "le messager n'est pas dans le monde");
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(!WarAssaults.hasAssault(m.ville), "assaut sans « Je suis prêt »");
            // A building site laid over him: he comes out of it, the player has to be able to talk to him
            final net.minecraft.core.BlockPos enterre = e.messagerPos;
            m.level.setBlockAndUpdate(enterre, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(e.messager != null && m.level.getEntity(e.messager) != null && !e.messagerPos.equals(enterre)
              && m.level.getBlockState(e.messagerPos).isAir(), "le messager reste enterré sous le chantier");
            // Aucun soldat : le serveur refuse aussi
            m.joueur.setPos(e.messagerPos.getX() + 0.5, e.messagerPos.getY(), e.messagerPos.getZ() + 0.5);
            Tutorial.handle(m.joueur, m.ville, TutorialActionPayload.of(TutorialActionPayload.Kind.PRET));
            helper.assertTrue(!e.pret, "« Je suis prêt » accepté sans soldat");
            e.pret = true;
            final var messager = m.level.getEntity(e.messager);
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(WarAssaults.hasAssault(m.ville), "pas d'assaut après « Je suis prêt »");
            helper.assertTrue(e.messager == null && messager.isRemoved(), "le messager reste pendant l'assaut");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_manger", timeoutTicks = 600)
    public static void onMangeChezLEnnemi(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "mg");
        etape(helper, m, () -> {
            final RivaleData.Entree e = vengeance(helper, m);
            final IColony rival = rivale(m, e);
            final BlockPos chez = rival.getCenter();
            m.joueur.setPos(chez.getX() + 0.5, chez.getY() + 1, chez.getZ() + 0.5);
            m.joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
            final var manger = new PlayerInteractEvent.RightClickItem(m.joueur, InteractionHand.MAIN_HAND);
            NeoForge.EVENT_BUS.post(manger);
            helper.assertTrue(!manger.isCanceled(), "manger est refusé chez la rivale");
            final var viser = new PlayerInteractEvent.RightClickBlock(m.joueur, InteractionHand.MAIN_HAND, chez,
              new BlockHitResult(chez.getCenter(), Direction.UP, chez, false));
            NeoForge.EVENT_BUS.post(viser);
            helper.assertTrue(!viser.isCanceled() && viser.getUseBlock().isFalse(), "le bloc visé en mangeant s'ouvre, ou bloque le repas : refusé "
              + viser.isCanceled() + ", bloc " + viser.getUseBlock() + ", rang " + rival.getPermissions().getRank(m.joueur).getName() + ", sur ses terres "
              + rival.isCoordInColony(m.level, chez) + ", " + m.level.getBlockState(chez));
            for (int i = 0; i < 30; i++)
            {
                NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(m.level, chez, m.level.getBlockState(chez), m.joueur));
            }
            helper.assertTrue(!m.joueur.hasEffect(MobEffects.LEVITATION), "l'attaquant est projeté en l'air : " + m.joueur.getEffect(MobEffects.LEVITATION)
              + ", en guerre " + fr.kodistan.interregne.politics.WarRules.enGuerreContre(m.joueur, rival) + ", déclarée " + Wars.get(m.server).between(m.ville.getID(), rival.getID())
              + ", membre " + m.ville.getPermissions().isColonyMember(m.joueur) + ", serveur " + (m.joueur.getServer() != null));
            final var casser = new BlockEvent.BreakEvent(m.level, chez, m.level.getBlockState(chez), m.joueur);
            NeoForge.EVENT_BUS.post(casser);
            helper.assertTrue(casser.isCanceled(), "la rivale n'est plus protégée");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "revue_quitter", timeoutTicks = 600)
    public static void quitterAvecUnTransfertEnRoute(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "qt");
        etape(helper, m, () -> {
            final BlockPos pos = helper.absolutePos(new BlockPos(6, 2, 6));
            final var bloc = com.minecolonies.api.blocks.ModBlocks.blockHutWareHouse.defaultBlockState();
            m.level.setBlock(pos, bloc, Block.UPDATE_ALL);
            bloc.getBlock().setPlacedBy(m.level, pos, bloc, null, ItemStack.EMPTY);
            final var hut = (com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding) m.level.getBlockEntity(pos);
            final var hotel = m.ville.getBuildingManager().getTownHall();
            hut.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(hotel.getStructurePack()));
            // La pose l'a déjà inscrit : une seconde inscription rendrait null
            m.ville.getBuildingManager().addNewBuilding(hut, m.level);
            final var entrepot = m.ville.getBuildingManager().getBuilding(pos);
            entrepot.setBuildingLevel(1);
            final var demandes = m.ville.getRequestManager();
            demandes.createAndAssignRequest(hotel.getRequester(), new com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup(5));
            helper.assertTrue(MagicNetwork.enRoute(m.ville) == 1, MagicNetwork.enRoute(m.ville) + " transfert en route, 1 attendu");
            // L'arrêt plantait ici ; le transfert reprend au démarrage suivant
            MagicNetwork.onServerStopping(null);
            helper.assertTrue(MagicNetwork.enRoute(m.ville) == 0, "la file n'est pas vide après l'arrêt");
            helper.assertTrue(MagicNetwork.reprendre(m.ville) == 1 && MagicNetwork.enRoute(m.ville) == 1, "le transfert n'est pas repris");
            helper.assertTrue(MagicNetwork.reprendre(m.ville) == 0, "le transfert est repris deux fois");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    private static void redeclarer(final GameTestHelper helper, final Monde m, final RivaleData.Entree e)
    {
        final String refus = GuerreEssai.attaquer(m.joueur, m.ville, rivale(m, e), 0, 0);
        helper.assertTrue(refus == null, "nouvelle attaque refusée : " + refus);
        helper.assertTrue(actions(m).contains(Parcours.GUERRE), "« guerre » pas recomptée");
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
