package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.war.ZoneDeBataille;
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
 * Tuto n°2 (tutorial.Rivale): the rival town is founded about 300 blocks away and built (town hall level 2, wall); its
 * assault is repelled; the player declares war for free, sends no troop of his own and the offered ones join; its town
 * hall taken, the town is deleted and falls ({@link GrisemontTests}). A lost defence waits for the ruins to be rebuilt, and an assault
 * cut short (restart, recall) comes back.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RivaleTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 8;

    private RivaleTests()
    {
    }

    /** A finished barracks for a town that has none. */
    static void caserne(final GameTestHelper helper, final Monde m, final IColony rival)
    {
        final BlockPos pos = m.level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, rival.getCenter().offset(-20, 0, -20));
        final var bloc = com.minecolonies.api.blocks.ModBlocks.blockHutBarracks.defaultBlockState();
        m.level.setBlock(pos, bloc, net.minecraft.world.level.block.Block.UPDATE_ALL);
        bloc.getBlock().setPlacedBy(m.level, pos, bloc, null, net.minecraft.world.item.ItemStack.EMPTY);
        final var hut = (com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding) m.level.getBlockEntity(pos);
        hut.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(rival.getBuildingManager().getTownHall().getStructurePack()));
        rival.getBuildingManager().addNewBuilding(hut, m.level);
        final var caserne = rival.getBuildingManager().getBuilding(pos);
        helper.assertTrue(caserne != null, "caserne de la rivale non inscrite");
        caserne.setBuildingLevel(1);
    }

    @GameTest(template = "empty", batch = "tuto_rivale", timeoutTicks = 2400)
    public static void laRivaleAttaqueEstRepousseePuisTombe(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "rv");
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            final IColony rival = rivale(m, e);
            final double d = Math.sqrt(rival.getCenter().distSqr(new BlockPos(m.ville.getCenter().getX(), rival.getCenter().getY(), m.ville.getCenter().getZ())));
            helper.assertTrue(d > 250 && d < 350, "rivale à " + (int) d + " blocs, pas ~300");
            helper.assertTrue(Rivale.estRivale(m.server, rival.getID()) && Rivale.estRivaleDe(m.server, m.ville.getID(), rival.getID()), "rivale non reconnue");
            helper.assertTrue(Fondation.centres(null).stream().noneMatch(c -> c.x() == rival.getCenter().getX() && c.z() == rival.getCenter().getZ()),
              "la rivale compte dans l'espacement des villes");
            // Loaded for the whole test: its wall needs the ground read, and the offered troops, up to 120 blocks out, vanish as
            // soon as spawned where nothing is loaded for entities
            final int rx = rival.getCenter().getX() >> 4;
            final int rz = rival.getCenter().getZ() >> 4;
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    if (m.level.setChunkForced(rx + dx, rz + dz, true))
                    {
                        e.forces.add(new long[] {rx + dx, rz + dz});
                    }
                }
            }
        });
        final int[] essais = {0};
        final boolean[] bati = {false};
        // One building step every 10 ticks: each blueprint loads on the server's next tasks
        for (int t = 20; t <= 900; t += 10)
        {
            helper.runAfterDelay(t, () -> etape(helper, m, () -> {
                if (!bati[0])
                {
                    essais[0]++;
                    bati[0] = Rivale.batir(m.level, m.ville, rivale(m, e), e);
                }
            }));
        }
        helper.runAfterDelay(910, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(bati[0], "la rivale n'est pas finie après " + essais[0] + " étapes");
            e.batie = true;
            helper.assertTrue(rival.getBuildingManager().getTownHall() != null && rival.getBuildingManager().getTownHall().getBuildingLevel() >= 2,
              "hôtel de ville de la rivale pas au niveau 2");
            helper.assertTrue(WallRegistry.get(m.server).of(rival) != null, "la rivale n'a pas de muraille");
            e.phase = RivaleData.DEFENSE;
            final String refus = Rivale.attaquer(m.level, m.ville, rival, e);
            helper.assertTrue(refus == null, "assaut de la rivale refusé : " + refus);
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(m.ville);
            helper.assertTrue(troupes.size() == Rivale.LEGION_ATTAQUE.size() + Rivale.ARCHERES_ATTAQUE.size(), troupes.size() + " troupes");
            WarAssaults.debugRunOutClock(m.ville);
        }));
        helper.runAfterDelay(920, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(!WarAssaults.hasAssault(m.ville), "l'assaut n'a pas fini au chrono");
            helper.assertTrue(e.phase == RivaleData.VENGEANCE, "phase " + e.phase + " après la défense");
            helper.assertTrue(actions(m).contains(Parcours.REPOUSSE), "« repousse » pas compté");
            helper.assertTrue(!Wars.get(m.server).between(m.ville.getID(), rival.getID()), "la guerre de la rivale dure encore");
            final long influence = Influence.get(m.server, m.ville.getID());
            final String refus = GuerreEssai.attaquer(m.joueur, m.ville, rival, 0, 0);
            helper.assertTrue(refus == null, "attaque sans soldat refusée : " + refus);
            helper.assertTrue(Influence.get(m.server, m.ville.getID()) == influence, "l'attaque a coûté de l'Influence");
            helper.assertTrue(actions(m).contains(Parcours.GUERRE) && actions(m).contains(Parcours.ASSAUT), "« guerre » ou « assaut » pas compté : " + actions(m));
            final String reddition = Diplomacy.apply(m.joueur, m.ville, rival, DiplomacyActionPayload.SE_RENDRE);
            helper.assertTrue(reddition == null && !WarMarches.marching(m.ville.getID(), rival.getID()), "reddition à la rivale refusée, ou troupes restées : " + reddition);
            helper.assertTrue(!actions(m).contains(Parcours.GUERRE) && !actions(m).contains(Parcours.ASSAUT), "il s'est rendu, et la carte ne redemande pas l'attaque");
            helper.assertTrue(GuerreEssai.attaquer(m.joueur, m.ville, rival, 0, 0) == null, "seconde attaque refusée");
            final int vus = PillagesTests.synchro(m.server, m.ville).entries().stream().filter(v -> v.id() == rival.getID()).findFirst().orElseThrow().troupes();
            helper.assertTrue(vus == Rivale.RENFORTS_LEGION.size() + Rivale.RENFORTS_ARCHERES.size(), vus + " soldats affichés pendant la marche, sans les renforts offerts");
        }));
        helper.runAfterDelay(940, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(!WarAssaults.hasAssault(rival) && WarMarches.marching(m.ville.getID(), rival.getID()),
              "les troupes n'ont pas attendu le joueur");
            final BlockPos devant = rival.getCenter();
            m.joueur.teleportTo(m.level, devant.getX() + 80.5, devant.getY() + 30, devant.getZ() + 0.5, 0, 0);
        }));
        helper.runAfterDelay(1060, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(WarAssaults.hasAssault(rival), "le joueur est devant la rivale, et l'assaut ne part pas");
            final var herses = fr.kodistan.interregne.walls.Herses.toutes(m.server, rival);
            helper.assertTrue(!herses.isEmpty() && herses.stream().allMatch(herse -> Boolean.FALSE.equals(fr.kodistan.interregne.walls.Herses.ouverte(m.level, herse))),
              "la guerre du tuto n'a pas fermé les " + herses.size() + " portes de la rivale");
            final int renforts = Rivale.RENFORTS_LEGION.size() + Rivale.RENFORTS_ARCHERES.size();
            helper.assertTrue(WarAssaults.troopsOf(rival).size() == renforts, WarAssaults.troopsOf(rival).size() + " renforts sur le terrain");
            // Somebody to fight: posted at the assault, and MineColonies' ban on blows between them and the player is lifted
            final List<com.minecolonies.api.entity.citizen.AbstractEntityCitizen> gardes = rival.getCitizenManager().getCitizens().stream()
              .flatMap(c -> c.getEntity().stream()).toList();
            helper.assertTrue(gardes.size() == Rivale.DEFENSEURS, gardes.size() + " défenseurs chez la rivale");
            final var garde = gardes.get(0);
            helper.assertTrue(com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard.isAttackableTarget(garde, m.joueur),
              "les gardes ignorent le joueur");
            final var coup = new net.neoforged.neoforge.event.entity.player.AttackEntityEvent(m.joueur, garde);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(coup);
            helper.assertTrue(!coup.isCanceled(), "frapper un garde est refusé");
            garde.invulnerableTime = 0;
            final float vie = garde.getHealth();
            garde.hurt(m.level.damageSources().playerAttack(m.joueur), 6);
            helper.assertTrue(garde.getHealth() < vie, "le coup du joueur ne blesse pas le garde");
            WarAssaults.recall(m.ville, rival.getID());
            helper.assertTrue(!com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard.isAttackableTarget(garde, m.joueur),
              "les gardes attaquent encore hors de l'assaut");
            Diplomacy.victory(m.server, m.ville, rival);
            helper.assertTrue(e.phase == RivaleData.DETRUITE, "phase " + e.phase + " après la prise");
            helper.assertTrue(actions(m).contains(Parcours.CONQUETE), "« conquete » pas comptée");
            m.hotelRival[0] = rival.getCenter();
            Rivale.etape(m.server, m.ville);
        }));
        helper.runAfterDelay(1070, () -> etape(helper, m, () -> {
            helper.assertTrue(e.rivale < 0 && IColonyManager.getInstance().getColonyByPosFromWorld(m.level, m.hotelRival[0]) == null,
              "la rivale existe encore comme ville");
            helper.assertTrue(m.level.getBlockEntity(m.hotelRival[0]) == null, "le bloc de l'hôtel de ville est encore là");
            helper.succeed();
            m.nettoyer.run();
        }));
    }

    /** Deleted by hand while its troops get ready: nothing stays loaded, and another one is founded. */
    @GameTest(template = "empty", batch = "tuto_rivale_supprimee", timeoutTicks = 200)
    public static void laRivaleSupprimeeALaMainNeGardeRien(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "sp");
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            final int ville = m.ville.getID();
            final int rivale = e.rivale;
            e.phase = RivaleData.DEFENSE;
            e.pret = true;
            Rivale.auto = true;
            try
            {
                Rivale.etape(m.server, m.ville);
            }
            finally
            {
                Rivale.auto = false;
            }
            helper.assertTrue(!WarAssaults.hasAssault(m.ville) && ZoneDeBataille.tickets(rivale, ville) > 0, "ses troupes ne se préparent pas");
            helper.assertTrue(ZoneDeBataille.tickets(ville, rivale) > 0, "la rivale n'est pas gardée chargée");
            IColonyManager.getInstance().deleteColonyByWorld(rivale, false, m.level);
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(e.rivale == -1 && e.phase == RivaleData.A_BATIR, "rivale " + e.rivale + ", phase " + e.phase);
            helper.assertTrue(ZoneDeBataille.tickets(rivale, ville) == 0 && ZoneDeBataille.tickets(ville, rivale) == 0, "du terrain reste chargé");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    @GameTest(template = "empty", batch = "tuto_rivale_defaite", timeoutTicks = 600)
    public static void uneDefaiteAttendLaReconstructionPuisLaRivaleRevient(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "df");
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            final String refus = Rivale.attaquer(m.level, m.ville, rivale(m, e), e);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            // Cut short (a restart): its war is called off with no winner, and the rival comes back with a new one
            Guerres.annuler(m.server, Wars.get(m.server).war(e.rivale, m.ville.getID()), "Essai.");
            helper.assertTrue(!WarAssaults.hasAssault(m.ville), "l'assaut dure après sa guerre");
            helper.assertTrue(e.phase == RivaleData.DEFENSE, "un assaut écourté a changé la phase : " + e.phase);
            helper.assertFalse(Wars.get(m.server).between(e.rivale, m.ville.getID()), "la rivale est encore en guerre sans assaut");
            helper.assertFalse(fr.kodistan.interregne.politics.membres.Membres.guerre(m.server, m.ville.getID()), "la rivale au loin empêche de quitter la ville");
            e.pret = true;
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(WarAssaults.hasAssault(m.ville), "après un assaut écourté, la rivale ne revient pas");
            // Lost for real: the town hall falls, a ruin stays
            WarAssaults.recall(rivale(m, e), m.ville.getID());
            Diplomacy.victory(m.server, rivale(m, e), m.ville);
            WarAssaults.debugMarkRuined(m.level, m.ville.getBuildingManager().getTownHall().getPosition());
            helper.assertTrue(!e.pret, "la rivale revient sans attendre « Je suis prêt »");
            e.pret = true;
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(!WarAssaults.hasAssault(m.ville), "la rivale attaque une ville en ruines");
            helper.assertTrue(e.phase == RivaleData.DEFENSE, "une défaite a changé la phase : " + e.phase);
            WarAssaults.onRepairCompleted(m.level, m.ville, m.ville.getBuildingManager().getTownHall().getPosition());
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(WarAssaults.hasAssault(m.ville), "la ville reconstruite, la rivale ne revient pas");
            helper.assertTrue(e.defaites == 1, e.defaites + " défaite(s) comptée(s)");
            helper.assertTrue(WarAssaults.troopsOf(m.ville).size() == 2, WarAssaults.troopsOf(m.ville).size() + " troupes après une défaite, 2 attendues");
            helper.assertTrue(!actions(m).contains(Parcours.REPOUSSE), "« repousse » compté sans victoire");
            helper.succeed();
            m.nettoyer.run();
        });
    }

    /** The tutorial's war, by the driver's own way: it shuts the gate of the player's town, and the peace that follows opens it. */
    @GameTest(template = "empty", batch = "tuto_rivale_porte", timeoutTicks = 600)
    public static void laGuerreDuTutoFermeLaPorteEtSaPaixLaRouvre(final GameTestHelper helper)
    {
        final Monde seul = monde(helper, "pt");
        final BlockPos ici = new BlockPos(0, 0, 24);
        final Monde m = new Monde(seul.server, seul.level, seul.joueur, seul.ville, () -> {
            WallRegistry.get(seul.server).remove(seul.ville);
            seul.nettoyer.run();
            HersesTests.sol(helper, ici, true, true);
        }, seul.hotelRival);
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        etape(helper, m, () -> {
            HersesTests.sol(helper, ici, true, false);
            m.joueur.setGameMode(GameType.CREATIVE);
            m.ville.getBuildingManager().getTownHall().setBuildingLevel(5);
            final BlockPos porte = helper.absolutePos(ici);
            Walls.build(m.joueur, new WallBuildPayload(m.ville.getID(),
              WallTrace.flat(List.of(new WallTrace.Point(porte.getX() - 16, porte.getZ()), new WallTrace.Point(porte.getX() + 16, porte.getZ()))),
              WallTrace.flat(List.of(new WallTrace.Point(porte.getX(), porte.getZ()))), false, 1));
            final var site = ConstructionManager.sitesOf(m.ville).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
            helper.assertTrue(site != null && ConstructionManager.finishNow(m.ville, site.anchor()), "pas de muraille : " + Walls.dernierRefus());
            porte(helper, m, true, "avant la guerre");
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            e.pret = true;
            Rivale.etape(m.server, m.ville);
            helper.assertTrue(WarAssaults.hasAssault(m.ville) && Wars.get(m.server).declaredBy(e.rivale, m.ville.getID()), "« Je suis prêt », et la rivale n'attaque pas");
        });
        helper.runAfterDelay(45, () -> etape(helper, m, () -> {
            porte(helper, m, false, "la rivale attaque");
            WarAssaults.debugRunOutClock(m.ville);
        }));
        helper.runAfterDelay(100, () -> etape(helper, m, () -> {
            helper.assertTrue(e.phase == RivaleData.VENGEANCE && !Wars.get(m.server).between(m.ville.getID(), e.rivale), "assaut repoussé, pas de paix : phase " + e.phase);
            porte(helper, m, true, "assaut repoussé, la paix");
            helper.succeed();
            m.nettoyer.run();
        }));
    }

    private static void porte(final GameTestHelper helper, final Monde m, final boolean ouverte, final String quand)
    {
        final var herses = Herses.toutes(m.server, m.ville);
        helper.assertTrue(herses.size() == 1 && Boolean.valueOf(ouverte).equals(Herses.ouverte(m.level, herses.getFirst())), quand + " : porte pas " + (ouverte ? "ouverte" : "fermée"));
    }

    /** Two players at the tutorial's war together, each in his town: neither's rival, troops nor defeat reaches the other. */
    @GameTest(template = "empty", batch = "tuto_rivale_deux", timeoutTicks = 600)
    public static void deuxVillesOntChacuneLeurGuerre(final GameTestHelper helper)
    {
        final Monde a = monde(helper, "da");
        final Monde b = monde(helper, "db", 900);
        final Monde deux = new Monde(a.server, a.level, a.joueur, a.ville, () -> {
            a.nettoyer.run();
            b.nettoyer.run();
        }, a.hotelRival);
        etape(helper, deux, () -> {
            final RivaleData.Entree ea = a.data().entree(a.ville.getID());
            final RivaleData.Entree eb = b.data().entree(b.ville.getID());
            helper.assertTrue(Rivale.fonder(a.level, a.ville, ea), "la rivale de A n'a pas pu être fondée");
            helper.assertTrue(Rivale.fonder(b.level, b.ville, eb), "la rivale de B n'a pas pu être fondée");
            helper.assertTrue(ea.rivale != eb.rivale, "A et B ont la même rivale");
            ea.phase = RivaleData.DEFENSE;
            eb.phase = RivaleData.DEFENSE;
            helper.assertTrue(Rivale.attaquer(a.level, a.ville, rivale(a, ea), ea) == null, "assaut sur A refusé");
            helper.assertTrue(Rivale.attaquer(b.level, b.ville, rivale(b, eb), eb) == null, "assaut sur B refusé pendant celui sur A");
            final int attendues = Rivale.LEGION_ATTAQUE.size() + Rivale.ARCHERES_ATTAQUE.size();
            helper.assertTrue(WarAssaults.troopsOf(a.ville).size() == attendues && WarAssaults.troopsOf(b.ville).size() == attendues, "troupes mélangées");
            helper.assertTrue(java.util.Collections.disjoint(WarAssaults.troopsOf(a.ville), WarAssaults.troopsOf(b.ville)), "une troupe attaque les deux villes");
            helper.assertTrue(Membership.colonyOf(a.server, b.joueur.getUUID()) == b.ville, "le joueur B n'est pas dans sa ville");
            // A loses: B fights on, and only A counts a defeat
            WarAssaults.recall(rivale(a, ea), a.ville.getID());
            Diplomacy.victory(a.server, rivale(a, ea), a.ville);
            helper.assertTrue(ea.defaites == 1 && eb.defaites == 0, "défaites comptées : " + ea.defaites + " et " + eb.defaites);
            helper.assertTrue(WarAssaults.hasAssault(b.ville) && !WarAssaults.hasAssault(a.ville), "la fin de l'assaut sur A touche B");
            helper.assertTrue(eb.phase == RivaleData.DEFENSE && rivale(b, eb) != null, "la rivale de B a changé avec la défaite de A");
            helper.succeed();
            deux.nettoyer.run();
        });
    }

    /** The tutorial's defeat takes nothing: what a building held is still there once it has fallen (verif8). */
    @GameTest(template = "empty", batch = "tuto_rivale_stock", timeoutTicks = 600)
    public static void leStockResteQuandLaRivaleRaseUnBatiment(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "st");
        final RivaleData.Entree e = m.data().entree(m.ville.getID());
        final IBuilding hotel = m.ville.getBuildingManager().getTownHall();
        final BlockPos hut = hotel.getPosition();
        final List<BlockPos> caisses = new ArrayList<>();
        final BlockPos coffre = hut.offset(0, 2, -2);
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level, m.ville, e), "la rivale n'a pas pu être fondée");
            e.phase = RivaleData.DEFENSE;
            hotel.setCorners(hut.offset(-3, -1, -3), hut.offset(3, 5, 3));
            for (int dx = -2; dx <= 2; dx++)
            {
                final BlockPos caisse = hut.offset(dx, 3, 2);
                m.level.setBlock(caisse, com.minecolonies.api.blocks.ModBlocks.blockRack.defaultBlockState(), Block.UPDATE_ALL);
                final var items = m.level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, caisse, null);
                helper.assertTrue(items != null, "une caisse sans contenu");
                items.insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 16), false);
                caisses.add(caisse);
                for (int dz = -2; dz <= 0; dz++)
                {
                    m.level.setBlock(hut.offset(dx, 3, dz), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            m.level.setBlock(coffre, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            ((net.minecraft.world.Container) m.level.getBlockEntity(coffre)).setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
            final String refus = Rivale.attaquer(m.level, m.ville, rivale(m, e), e);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            fr.kodistan.interregne.pvp.VueAerienne.signaler(m.joueur, true);
            helper.assertFalse(fr.kodistan.interregne.pvp.VueAerienne.protege(m.joueur), "protégé en vue aérienne pendant l'assaut");
            helper.assertTrue(fr.kodistan.interregne.politics.membres.Membres.guerre(m.server, m.ville.getID()), "on quitte sa ville en plein assaut");
            WarAssaults.debugFell(m.ville, hut);
        });
        helper.runAfterDelay(100, () -> etape(helper, m, () -> {
            int planches = 0;
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 0; dz++)
                {
                    planches += m.level.getBlockState(hut.offset(dx, 3, dz)).is(Blocks.OAK_PLANKS) ? 1 : 0;
                }
            }
            helper.assertTrue(planches < 15, "le bâtiment n'est pas tombé");
            for (final BlockPos caisse : caisses)
            {
                final var items = m.level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, caisse, null);
                helper.assertTrue(items != null && items.getStackInSlot(0).getCount() == 16, "le stock est perdu en " + caisse);
            }
            helper.assertTrue(m.level.getBlockState(coffre).isAir(), "le coffre du joueur est resté debout");
            WarAssaults.onRepairCompleted(m.level, m.ville, hut);
            helper.assertTrue(m.level.getBlockEntity(coffre) instanceof net.minecraft.world.Container rendu && rendu.getItem(0).getCount() == 5,
              "le coffre du joueur n'est pas revenu avec son contenu");
            helper.assertTrue(m.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(hut).inflate(8)).isEmpty(),
              "des objets sont tombés au sol");
            // Left standing, they would spill their bread in the next test's plot, which counts what lies on its ground
            for (final BlockPos caisse : caisses)
            {
                m.level.removeBlockEntity(caisse);
                m.level.setBlock(caisse, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            m.level.removeBlockEntity(coffre);
            m.level.setBlock(coffre, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            helper.succeed();
            m.nettoyer.run();
        }));
    }

    // --- Set-up ---

    record Monde(MinecraftServer server, ServerLevel level, ServerPlayer joueur, IColony ville, Runnable nettoyer, BlockPos[] hotelRival)
    {
        RivaleData data()
        {
            return RivaleData.get(server);
        }
    }

    static Monde monde(final GameTestHelper helper, final String tag)
    {
        return monde(helper, tag, 0);
    }

    /** @param loin blocks to the east of the test's plot, for a second town */
    private static Monde monde(final GameTestHelper helper, final String tag, final int loin)
    {
        Rivale.auto = false;
        Rivale.oublierEnvois();
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(loin - 4, 1, -4)), helper.absolutePos(new BlockPos(loin + 8, 1, 8))))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer joueur = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "rivale_" + tag + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(new BlockPos(loin + 1, 2, 1));
        joueur.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        joueur.setGameMode(GameType.SURVIVAL);
        final IColony ville = AdminTests.town(helper, joueur, "Tuto rivale " + tag + NEXT.get(), new BlockPos(loin + 2, 2, 2));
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
            // What the assaults broke must not lie in the next test's plot (terra_vivants counted it as its own)
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(joueur.blockPosition()).inflate(64))
              .forEach(net.minecraft.world.entity.Entity::discard);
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

    static IColony rivale(final Monde m, final RivaleData.Entree e)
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

    static void etape(final GameTestHelper helper, final Monde m, final Runnable corps)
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
