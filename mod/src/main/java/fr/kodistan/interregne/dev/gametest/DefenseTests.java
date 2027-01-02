package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.research.util.ResearchConstants;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import com.minecolonies.core.entity.pathfinding.navigation.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveAwayFromLocation;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import com.minecolonies.core.research.GlobalResearchEffect;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.garrison.Caserne;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonStats;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.AllyAid;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.politics.membres.Abandon;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.DefenseVille;
import fr.kodistan.interregne.war.EntArcher;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarEntities;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.war.ZoneDeBataille;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The town defends itself (S15): its guards gather, hold, plug the breach, fall back, and are MineColonies' again once it is
 * over. The attack comes from the east, along x; every player is far away, nobody watches these battles.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DefenseTests
{
    private static final int D = 90;
    private static final int MILIEU = 80;
    /** From the town hall to the wall's axis. */
    private static final int MUR = 40;
    private static final int ETENDARD = D + MUR + 45;
    /** Paths asked for in one tick by 64 guards who fight: 17 to 20 measured, and less than one on average. */
    private static final int RAFALE = 32;

    private DefenseTests()
    {
    }

    private interface Etape
    {
        void faire();
    }

    /** A town to attack and one that attacks, and the steps of the test: each waits for its condition, then does its part. */
    private static final class Siege
    {
        final GameTestHelper helper;
        final BancRoutes banc;
        final IColony a;
        final IColony d;
        final List<Object[]> etapes = new ArrayList<>();
        /** Troops that neither move, fall nor count as stuck: stakes in the ground. */
        final Map<AssaultTroop, Vec3> piquets = new HashMap<>();
        int courante;
        long depuis;
        boolean fini;

        Siege(final GameTestHelper helper, final String nom)
        {
            this.helper = helper;
            banc = new BancRoutes(helper, 256, 160, 6);
            a = banc.ville(nom + " A", 230, MILIEU, 1);
            d = banc.ville(nom + " D", D, MILIEU, 4);
            banc.joueurs.forEach(j -> {
                j.setGameMode(GameType.CREATIVE);
                j.teleportTo(banc.level, banc.x0 + 128, 300, banc.z0 - 900, 0, 0);
            });
            GuerreEssai.garnison(banc.level, d, 0, 0);
            casernes();
        }

        /** Forty places each. */
        private void casernes()
        {
            d.getBuildingManager().getBuildings().values().stream().filter(Caserne::is).forEach(b -> b.setBuildingLevel(5));
        }

        void secondeCaserne()
        {
            final BlockPos pos = banc.at(D - 12, 1, MILIEU + 14);
            final var bloc = com.minecolonies.api.blocks.ModBlocks.blockHutBarracks.defaultBlockState();
            banc.level.setBlock(pos, bloc, Block.UPDATE_ALL);
            final var hutte = (com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding) banc.level.getBlockEntity(pos);
            hutte.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(d.getBuildingManager().getTownHall().getStructurePack()));
            d.getBuildingManager().addNewBuilding(hutte, banc.level);
            casernes();
        }

        /** A real wall, as the town's owner draws it, its gate to the east. */
        void muraille()
        {
            muraille(true);
        }

        /** Closed around the town, or one straight stretch to the east, both ends in the open. */
        void muraille(final boolean fermee)
        {
            final ServerPlayer maire = banc.joueurs.get(1);
            d.getBuildingManager().getTownHall().setBuildingLevel(5);
            final int x = banc.x0 + D;
            final int z = banc.z0 + MILIEU;
            Walls.build(maire, new WallBuildPayload(d.getID(), WallTrace.flat(fermee ? List.of(new WallTrace.Point(x - MUR, z - MUR), new WallTrace.Point(x + MUR, z - MUR),
              new WallTrace.Point(x + MUR, z + MUR), new WallTrace.Point(x - MUR, z + MUR)) : List.of(new WallTrace.Point(x + MUR, z - MUR), new WallTrace.Point(x + MUR, z + MUR))),
              WallTrace.flat(List.of(new WallTrace.Point(x + MUR, z))), fermee, 1));
            final ConstructionManager.SiteView site = ConstructionManager.sitesOf(d).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
            helper.assertTrue(site != null, "aucun chantier de muraille : " + Walls.dernierRefus());
            helper.assertTrue(ConstructionManager.finishNow(d, site.anchor()), "le chantier de muraille n'a pas fini");
        }

        List<AbstractEntityCitizen> garder(final IColony ville, final int legionnaires, final int archeres)
        {
            final List<AbstractEntityCitizen> gardes = new ArrayList<>();
            for (int i = 0; i < legionnaires + archeres; i++)
            {
                final ICitizenData data = Garrison.enlistGuest(banc.level.getServer(), ville, i < legionnaires ? Garrison.LEGIONNAIRE : Garrison.ARCHERE, 1);
                helper.assertTrue(data != null && data.getEntity().isPresent(), "aucun garde recruté");
                GarrisonStats.pretAuCombat(banc.level.getServer(), ville, data);
                gardes.add(data.getEntity().get());
            }
            return gardes;
        }

        List<AssaultTroop> assaut(final int legionnaires, final int archeres, final boolean figees)
        {
            return assaut(legionnaires, archeres, figees, 1);
        }

        List<AssaultTroop> assaut(final int legionnaires, final int archeres, final boolean figees, final int niveau)
        {
            GuerreEssai.ouvrir(banc.level.getServer(), a, d);
            final String refus = WarAssaults.launch(banc.level, a, d, null, Collections.nCopies(legionnaires, niveau), Collections.nCopies(archeres, niveau),
              banc.at(ETENDARD, 1, MILIEU), false);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(d);
            if (figees)
            {
                troupes.forEach(t -> {
                    t.setNoAi(true);
                    piquets.put(t, t.position());
                });
            }
            return troupes;
        }

        void poser(final Entity qui, final double x, final double z)
        {
            qui.teleportTo(banc.x0 + x + 0.5, BancRoutes.SOL + 1, banc.z0 + z + 0.5);
            if (qui instanceof AssaultTroop troupe && piquets.containsKey(troupe))
            {
                piquets.put(troupe, troupe.position());
            }
        }

        double x(final Entity e)
        {
            return e.getX() - banc.x0 - 0.5;
        }

        double z(final Entity e)
        {
            return e.getZ() - banc.z0 - 0.5;
        }

        List<DefenseVille.Poste> postes(final boolean archeres)
        {
            return DefenseVille.postes(d.getID()).stream().filter(p -> p.archere() == archeres).toList();
        }

        boolean tousArrives(final int combien)
        {
            final var postes = DefenseVille.postes(d.getID());
            return postes.size() == combien && postes.stream().allMatch(DefenseVille.Poste::arrive);
        }

        Siege quand(final String quoi, final int delaiMax, final BooleanSupplier condition, final Etape etape)
        {
            etapes.add(new Object[] {quoi, delaiMax, condition, etape});
            return this;
        }

        Siege apres(final int ticks, final String quoi, final Etape etape)
        {
            return quand(quoi, ticks + 1, () -> helper.getTick() - depuis >= ticks, etape);
        }

        void lancer()
        {
            depuis = helper.getTick();
            helper.onEachTick(() -> {
                if (fini)
                {
                    return;
                }
                piquets.forEach((troupe, place) -> {
                    troupe.avance();
                    troupe.setHealth(troupe.getMaxHealth());
                    troupe.setPos(place);
                });
                try
                {
                    final Object[] e = etapes.get(courante);
                    if (!((BooleanSupplier) e[2]).getAsBoolean())
                    {
                        helper.assertTrue(helper.getTick() - depuis <= (int) e[1], "attendu en vain : " + e[0] + " ; " + etat());
                        return;
                    }
                    InterregneMod.LOGGER.info("[défense, test] {} : {} en {} ticks", d.getName(), e[0], helper.getTick() - depuis);
                    depuis = helper.getTick();
                    ((Etape) e[3]).faire();
                    if (++courante == etapes.size())
                    {
                        fini = true;
                        WarAssaults.recall(a, d.getID());
                        banc.fermer();
                        helper.succeed();
                    }
                }
                catch (final RuntimeException ex)
                {
                    fini = true;
                    WarAssaults.recall(a, d.getID());
                    banc.fermer();
                    throw ex;
                }
            });
        }

        String etat()
        {
            final StringBuilder out = new StringBuilder("phase " + DefenseVille.phase(d.getID()));
            for (final DefenseVille.Poste p : DefenseVille.postes(d.getID()))
            {
                out.append(p.archere() ? " | archère " : " | légionnaire ").append(p.place().getX() - banc.x0).append(',').append(p.place().getZ() - banc.z0).append(p.arrive() ? " là" : " absent");
            }
            for (final AbstractEntityCitizen g : WarAssaults.guardsOf(d))
            {
                out.append(" * ").append((int) x(g)).append(',').append((int) g.getY() - BancRoutes.SOL).append(',').append((int) z(g));
            }
            return out.toString();
        }
    }

    private static AbstractEntityAIGuard<?, ?> ia(final AbstractEntityCitizen garde)
    {
        return (AbstractEntityAIGuard<?, ?>) garde.getCitizenJobHandler().getColonyJob().getWorkerAI();
    }

    private static LivingEntity cible(final AbstractEntityCitizen garde)
    {
        return ((EntityCitizen) garde).getThreatTable().getTargetMob();
    }

    private static BlockPos destination(final AbstractEntityCitizen garde)
    {
        final var chemin = ((MinecoloniesAdvancedPathNavigate) garde.getNavigation()).getPathResult();
        return chemin != null && chemin.getJob() instanceof PathJobMoveToLocation vers ? vers.getDestination() : null;
    }

    /** Nothing of the defence holds them any more, and MineColonies' AI sends them on their rounds again. */
    private static Siege patrouille(final Siege s, final List<AbstractEntityCitizen> gardes)
    {
        final Map<Integer, Vec3> depart = new HashMap<>();
        return s.quand("les gardes rendus", 2, () -> true, () -> {
            s.helper.assertTrue(DefenseVille.phase(s.d.getID()) == null, "la défense dure encore");
            for (final AbstractEntityCitizen g : gardes)
            {
                s.helper.assertTrue(DefenseVille.ordre(g) == null, "un garde a encore un poste");
                s.helper.assertTrue(cible(g) == null, "un garde a encore une cible");
                depart.put(g.getId(), g.position());
            }
        }).quand("la patrouille reprise", 900, () -> gardes.stream().filter(LivingEntity::isAlive)
          .allMatch(g -> g.position().distanceTo(depart.get(g.getId())) > 3), () -> {
        });
    }

    /** The whole of it on a walled town, the troops held still: each phase is looked at alone. */
    @GameTest(template = "empty", batch = "defense_phases", timeoutTicks = 5000)
    public static void rassemblementBrecheRepliPatrouille(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Phases");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final List<AssaultTroop> troupes = new ArrayList<>();
        final AbstractEntityCitizen[] auContact = {null};
        s.apres(20, "la ville prête", () -> {
            s.muraille();
            gardes.addAll(s.garder(s.d, 10, 5));
        }).apres(60, "l'assaut", () -> troupes.addAll(s.assaut(12, 4, true)))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(15), () -> {
              helper.assertTrue(DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, s.etat());
              rang(s, gardes, D + MUR, 4, 6, 10, 12);
              // Right behind the wall, in every légionnaire's reach if he went out through his own gate
              s.poser(troupes.get(0), D + MUR + 5, MILIEU);
          })
          .apres(200, "une troupe au pied du mur debout", () -> {
              for (final AbstractEntityCitizen g : gardes)
              {
                  helper.assertTrue(s.x(g) < D + MUR, "un garde est sorti, mur debout : " + s.etat());
                  helper.assertTrue(Garrison.kindOf(g.getCitizenData()) == Garrison.ARCHERE || cible(g) == null, "un légionnaire vise dehors, mur debout");
              }
              s.poser(troupes.get(0), ETENDARD, MILIEU);
              WarAssaults.debugPercer(s.d);
          })
          .quand("la brèche bouchée", 20 * 30, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.BRECHE && s.tousArrives(15), () -> {
              final long dansLeTrou = gardes.stream().filter(g -> Math.abs(s.x(g) - D - MUR) <= 3.5 && Math.abs(s.z(g) - MILIEU) <= 4.5).count();
              helper.assertTrue(dansLeTrou >= 8, dansLeTrou + " gardes dans la brèche ; " + s.etat());
              helper.assertTrue(s.postes(true).stream().allMatch(p -> D + MUR - (p.place().getX() - s.banc.x0) >= 9), "une archère a quitté l'arrière ; " + s.etat());
              auContact[0] = gardes.stream().filter(g -> Garrison.kindOf(g.getCitizenData()) == Garrison.LEGIONNAIRE)
                .max(java.util.Comparator.comparingDouble(s::x)).get();
              s.poser(troupes.get(0), s.x(auContact[0]) + 1.5, s.z(auContact[0]));
          })
          .quand("un garde au contact", 300, () -> cible(auContact[0]) == troupes.get(0) && troupes.get(0).getLastHurtByMob() == auContact[0], () -> {
              for (int i = 1; i <= 5; i++)
              {
                  s.poser(troupes.get(i), D + 23, MILIEU - 6 + 2 * i);
              }
          })
          .quand("le repli", 20 * 40, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI, () -> {
              // Out of their new leash: the walk is looked at, not a fight before the town hall
              for (int i = 1; i <= 5; i++)
              {
                  s.poser(troupes.get(i), ETENDARD, MILIEU - 6 + 2 * i);
              }
          })
          .quand("le garde au contact parti", 20 * 12, () -> auContact[0].distanceTo(troupes.get(0)) > 6, () -> {
          })
          .quand("les gardes à l'hôtel de ville", 20 * 40, () -> s.tousArrives(15), () -> {
              for (final AbstractEntityCitizen g : gardes)
              {
                  helper.assertTrue(Math.abs(s.x(g) - D) < 22 && Math.abs(s.z(g) - MILIEU) < 22, "un garde loin de l'hôtel de ville ; " + s.etat());
              }
              WarAssaults.recall(s.a, s.d.getID());
              helper.assertTrue(ZoneDeBataille.tickets(s.a.getID(), s.d.getID()) == 0, "la zone reste chargée");
          });
        patrouille(s, gardes).lancer();
    }

    /**
     * Only archères are left in front, and they shoot from beyond the guards' leash: the légionnaires go and get them, in front of
     * the town hall as on a line without a wall. The archères do not move: they are killed where they stand.
     */
    @GameTest(template = "empty", batch = "defense_sous_les_fleches", timeoutTicks = 4000)
    public static void lesLegionnairesRepliesChargentLesArcheres(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Flèches");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final List<AssaultTroop> troupes = new ArrayList<>();
        final Map<Integer, BlockPos> postes = new HashMap<>();
        s.apres(20, "la ville prête", () -> gardes.addAll(s.garder(s.d, 6, 0)))
          .apres(60, "l'assaut", () -> troupes.addAll(s.assaut(1, 2, true, 3)))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(6) && DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () -> {
              final AssaultTroop tireuse = troupes.stream().filter(t -> t instanceof EntArcher).findFirst().get();
              s.poser(tireuse, (D + ETENDARD) / 2 + 12, MILIEU);
          })
          .apres(160, "un légionnaire est encore en face", () -> {
              helper.assertTrue(gardes.stream().allMatch(g -> cible(g) == null), "la ligne quittée alors qu'un légionnaire arrive ; " + s.etat());
              final AssaultTroop legionnaire = troupes.stream().filter(t -> !(t instanceof EntArcher)).findFirst().get();
              s.piquets.remove(legionnaire);
              legionnaire.discard();
          })
          .quand("la ligne charge l'archère", 20 * 20, () -> troupes.stream().anyMatch(t -> t instanceof EntArcher && gardes.contains(t.getLastHurtByMob())), () -> {
              s.poser(troupes.stream().filter(t -> t instanceof EntArcher).findFirst().get(), ETENDARD, MILIEU);
              tuer(s, gardes, 3);
          })
          .quand("le repli", 40, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI, () -> {
          })
          .quand("les gardes à l'hôtel de ville", 20 * 40, () -> s.tousArrives(3), () -> {
              troupes.forEach(t -> t.setLastHurtByMob(null));
              DefenseVille.postes(s.d.getID()).forEach(p -> postes.put(postes.size(), p.place()));
              s.poser(troupes.stream().filter(t -> t instanceof EntArcher).findFirst().get(), D + 32, MILIEU);
          })
          .quand("les repliés chargent l'archère", 20 * 20, () -> troupes.stream().anyMatch(t -> t instanceof EntArcher && gardes.contains(t.getLastHurtByMob())), () ->
              troupes.stream().filter(t -> t instanceof EntArcher).forEach(t -> s.poser(t, ETENDARD, MILIEU)))
          .quand("les gardes revenus à leur poste", 20 * 30, () -> s.tousArrives(3), () ->
              helper.assertTrue(DefenseVille.postes(s.d.getID()).stream().allMatch(p -> postes.containsValue(p.place())), "un garde a changé de poste ; " + s.etat()))
          .lancer();
    }

    /** An archère of level 1 (16 blocks) shot by one of level 3 (24 blocks) moves up until she can answer. */
    @GameTest(template = "empty", batch = "defense_archere_ripostent", timeoutTicks = 4000)
    public static void uneArcheremoinsPortanteAvance(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Riposte");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final AssaultTroop[] tireuse = {null};
        s.apres(20, "la ville prête", () -> gardes.addAll(s.garder(s.d, 0, 4)))
          .apres(60, "l'assaut", () -> tireuse[0] = s.assaut(0, 1, true, 3).getFirst())
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(4) && DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () -> tuer(s, gardes, 2))
          .quand("le repli", 20 * 60, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI && s.tousArrives(2), () -> {
              final AbstractEntityCitizen visee = gardes.stream().filter(LivingEntity::isAlive).findFirst().get();
              s.poser(tireuse[0], s.x(visee) + 22, s.z(visee));
              visee.hurt(visee.damageSources().arrow(new net.minecraft.world.entity.projectile.Arrow(s.banc.level, tireuse[0], new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.ARROW), null), tireuse[0]), 1);
          })
          .quand("la riposte", 20 * 20, () -> gardes.contains(tireuse[0].getLastHurtByMob()), () -> {
              // A block too far: accepted as a target from the post, out of reach from where she stands
              final AbstractEntityCitizen visee = gardes.stream().filter(LivingEntity::isAlive).findFirst().get();
              s.poser(tireuse[0], s.x(visee) + 17, s.z(visee));
              gardes.forEach(g -> ((EntityCitizen) g).getThreatTable().resetTable());
              gardes.forEach(g -> ((EntityCitizen) g).getThreatTable().addThreat(tireuse[0], 5));
              tireuse[0].setLastHurtByMob(null);
          })
          .quand("la riposte à un bloc près", 20 * 20, () -> gardes.contains(tireuse[0].getLastHurtByMob()), () -> {
          })
          .lancer();
    }

    private static void rang(final Siege s, final List<AbstractEntityCitizen> gardes, final int front, final int l1, final int l2, final int a1, final int a2)
    {
        for (final boolean archeres : new boolean[] {false, true})
        {
            final List<DefenseVille.Poste> postes = s.postes(archeres);
            for (final DefenseVille.Poste p : postes)
            {
                final int derriere = front - (p.place().getX() - s.banc.x0);
                s.helper.assertTrue(derriere >= (archeres ? a1 : l1) - 1 && derriere <= (archeres ? a2 : l2) + 1,
                  (archeres ? "une archère" : "un légionnaire") + " à " + derriere + " blocs du front ; " + s.etat());
                s.helper.assertTrue(Math.abs(p.place().getZ() - s.banc.z0 - MILIEU) <= 12, "un poste hors du rang ; " + s.etat());
                s.helper.assertTrue(postes.stream().filter(q -> q != p).allMatch(q -> q.place().distSqr(p.place()) >= 3.5), "deux postes l'un sur l'autre ; " + s.etat());
            }
        }
    }

    /** No wall: the line stands half-way. Then a wall the game knows nothing of, blocks laid by a player: the line stays inside it. */
    @GameTest(template = "empty", batch = "defense_sans_mur", timeoutTicks = 3000)
    public static void sansMurailleEtMurPoseALaMain(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Sans mur");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        s.apres(20, "la ville prête", () -> gardes.addAll(s.garder(s.d, 6, 3)))
          .apres(60, "l'assaut", () -> s.assaut(6, 0, true))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(9), () -> {
              rang(s, gardes, (D + ETENDARD) / 2, 4, 6, 10, 12);
              WarAssaults.recall(s.a, s.d.getID());
              for (int i = -25; i <= 25; i++)
              {
                  for (int y = 1; y <= 4; y++)
                  {
                      for (final int[] c : new int[][] {{D + i, MILIEU - 25}, {D + i, MILIEU + 25}, {D - 25, MILIEU + i}, {D + 25, MILIEU + i}})
                      {
                          s.banc.level.setBlock(s.banc.at(c[0], y, c[1]), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
                      }
                  }
              }
              gardes.forEach(g -> s.poser(g, D - 6, MILIEU + 14));
          })
          .apres(20, "le second assaut", () -> s.assaut(6, 0, true))
          .quand("le rassemblement derrière le mur du joueur", 20 * 40, () -> s.tousArrives(9), () -> {
              for (final DefenseVille.Poste p : DefenseVille.postes(s.d.getID()))
              {
                  final int x = p.place().getX() - s.banc.x0;
                  helper.assertTrue(x > D + 5 && x < D + 25, "un poste n'est pas juste derrière le mur ; " + s.etat());
              }
          }).lancer();
    }

    /**
     * Another town is at war: this one's guards must not notice. The same questions, asked of MineColonies' AI, get the answers
     * of its own formulas; the same walks go to the same places.
     */
    @GameTest(template = "empty", batch = "defense_ailleurs", timeoutTicks = 6000)
    public static void horsAssautLeGardeEstCeluiDeMinecolonies(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Ailleurs");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final AssaultTroop[] monstre = {null};
        final java.util.Set<Integer> enRonde = new java.util.HashSet<>();
        final BlockPos poste = s.banc.at(D + 14, 1, MILIEU + 10);
        s.apres(20, "les gardes", () -> {
            gardes.addAll(s.garder(s.d, 2, 2));
            // The attacker is the one attacked here: the map of the defences is not empty
            GuerreEssai.garnison(s.banc.level, s.a, 2, 0);
            GuerreEssai.ouvrir(s.banc.level.getServer(), s.d, s.a);
            final String refus = WarAssaults.launch(s.banc.level, s.d, s.a, null, List.of(1, 1), List.of(), s.banc.at(200, 1, 20), false);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            WarAssaults.troopsOf(s.a).forEach(t -> t.setNoAi(true));
        }).quand("l'autre ville se défend", 600, () -> DefenseVille.postes(s.a.getID()).size() == 2, () -> {
            for (final AbstractEntityCitizen g : gardes)
            {
                helper.assertTrue(DefenseVille.ordre(g) == null, "un garde d'une ville en paix a un poste");
            }
        }).quand("leurs rondes", 1800, () -> {
            // Between two walks to a building, MineColonies' guard wanders: the point is not always there
            gardes.stream().filter(g -> ia(g).getCurrentPatrolPoint() != null && ia(g).getCurrentPatrolPoint().equals(destination(g))).forEach(g -> enRonde.add(g.getId()));
            return enRonde.size() == gardes.size();
        }, () -> {
            for (final AbstractEntityCitizen g : gardes)
            {
                // Patrol: 80 blocks and his reach around the last place he acted from
                final BlockPos la = derniere(g);
                for (final int loin : new int[] {3, 30, 81, 82, 83, 84, 120})
                {
                    helper.assertTrue(ia(g).isWithinPersecutionDistance(la.offset(loin, 0, 0), 2) == loin <= 82, "portée de poursuite changée à " + loin + " blocs");
                }
            }
            final AbstractBuildingGuards tour = (AbstractBuildingGuards) gardes.get(0).getCitizenData().getWorkBuilding();
            tour.setGuardPos(poste);
            tour.getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.GUARD);
            enRonde.clear();
        }).quand("leur poste fixe", 2400, () -> {
            // Each comes from wherever his round had taken him, and all four must be there at once: 393 to 722 ticks over seven runs
            gardes.stream().filter(g -> poste.equals(destination(g))).forEach(g -> enRonde.add(g.getId()));
            return enRonde.size() == gardes.size() && gardes.stream().allMatch(g -> g.blockPosition().distSqr(poste) <= 30);
        }, () -> {
            for (final AbstractEntityCitizen g : gardes)
            {
                final int laisse = 10 + (Garrison.kindOf(g.getCitizenData()) == Garrison.LEGIONNAIRE ? 20 : 0);
                for (final int loin : new int[] {3, laisse + 2, laisse + 3, 80})
                {
                    helper.assertTrue(ia(g).isWithinPersecutionDistance(poste.offset(loin, 0, 0), 2) == loin <= laisse + 2, "laisse du poste fixe changée à " + loin + " blocs");
                }
            }
            enRonde.clear();
        }).quand("libres d'aller manger", 900, () -> {
            gardes.stream().filter(g -> ia(g).canBeInterrupted()).forEach(g -> enRonde.add(g.getId()));
            return enRonde.size() == gardes.size();
        }, () -> {
            enRonde.clear();
            for (final AbstractEntityCitizen g : gardes)
            {
                helper.assertTrue(blesse(g).equals("fuit : true, GUARD_FLEE ; se soigne : GUARD_REGEN"), "blessé en paix : " + blesse(g));
            }
            // The same questions to those who have a post
            final List<AbstractEntityCitizen> postes = WarAssaults.guardsOf(s.a);
            helper.assertTrue(postes.size() == 2, postes.size() + " gardes dans la ville attaquée");
            for (final AbstractEntityCitizen g : postes)
            {
                helper.assertTrue(!ia(g).canBeInterrupted(), "un garde à son poste irait manger");
                helper.assertTrue(blesse(g).equals("fuit : false, NO_TARGET ; se soigne : NO_TARGET"), "blessé à son poste : " + blesse(g));
            }
            // A soldier of no town: a zombie would vanish, the tests run in peaceful
            monstre[0] = WarEntities.LEGIONNAIRE.get().create(s.banc.level);
            monstre[0].setNoAi(true);
            monstre[0].getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            monstre[0].setHealth(1000);
            s.banc.level.addFreshEntity(monstre[0]);
            s.poser(monstre[0], D + 24, MILIEU + 10);
        }).quand("tous sur le monstre", 1800, () -> {
            helper.assertTrue(monstre[0].isAlive(), "le monstre a disparu");
            gardes.stream().filter(g -> cible(g) == monstre[0]).forEach(g -> enRonde.add(g.getId()));
            return enRonde.size() == gardes.size();
        }, () -> {
        }).quand("les légionnaires au contact", 400, () -> monstre[0].getHealth() < 1000
            && gardes.stream().filter(g -> Garrison.kindOf(g.getCitizenData()) == Garrison.LEGIONNAIRE).allMatch(g -> g.distanceTo(monstre[0]) < 4), () -> {
            enRonde.clear();
            ((AbstractBuildingGuards) gardes.get(0).getCitizenData().getWorkBuilding()).getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL);
            s.poser(monstre[0], D + 60, MILIEU + 10);
        }).quand("les archères s'approchent", 900, () -> {
            archeres(gardes).forEach(g -> {
                monstre[0].setHealth(1000);
                if (cible(g) != monstre[0])
                {
                    ((EntityCitizen) g).getThreatTable().addThreat(monstre[0], 50);
                }
                if (monstre[0].blockPosition().equals(destination(g)))
                {
                    enRonde.add(g.getId());
                }
            });
            return enRonde.size() == 2;
        }, enRonde::clear).quand("les archères reculent", 1800, () -> {
            archeres(gardes).filter(g -> !enRonde.contains(g.getId())).forEach(g -> {
                monstre[0].setHealth(1000);
                final var chemin = ((MinecoloniesAdvancedPathNavigate) g.getNavigation()).getPathResult();
                if (chemin != null && chemin.getJob() instanceof PathJobMoveAwayFromLocation)
                {
                    enRonde.add(g.getId());
                }
                else if (g.distanceToSqr(monstre[0]) > 2)
                {
                    // Two blocks away is far enough for MineColonies
                    s.poser(g, s.x(monstre[0]) - 1, s.z(monstre[0]));
                }
            });
            return enRonde.size() == 2;
        }, () -> {
            monstre[0].discard();
            WarAssaults.recall(s.d, s.a.getID());
        }).lancer();
    }

    private static java.util.stream.Stream<AbstractEntityCitizen> archeres(final List<AbstractEntityCitizen> gardes)
    {
        return gardes.stream().filter(g -> Garrison.kindOf(g.getCitizenData()) == Garrison.ARCHERE);
    }

    /** What his AI decides of a guard almost dead whose town has studied the retreat. */
    private static String blesse(final AbstractEntityCitizen garde)
    {
        garde.getCitizenColonyHandler().getColonyOrRegister().getResearchManager().getResearchEffects().applyEffect(new GlobalResearchEffect(ResearchConstants.RETREAT, "", "", 1, 1));
        garde.setHealth(1);
        final String dit = "fuit : " + demander(garde, "shouldFlee") + ", " + demander(garde, "flee") + " ; se soigne : " + demander(garde, "regen");
        garde.setHealth(garde.getMaxHealth());
        garde.removeAllEffects();
        garde.getNavigation().stop();
        return dit;
    }

    private static Object demander(final AbstractEntityCitizen garde, final String question)
    {
        try
        {
            final var methode = AbstractEntityAIGuard.class.getDeclaredMethod(question);
            methode.setAccessible(true);
            return methode.invoke(ia(garde));
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static BlockPos derniere(final AbstractEntityCitizen garde)
    {
        try
        {
            final Field champ = AbstractEntityAIGuard.class.getDeclaredField("lastGuardActionPos");
            champ.setAccessible(true);
            return (BlockPos) champ.get(ia(garde));
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /** However the assault ends, the guards are given back. */
    private static void fin(final GameTestHelper helper, final String nom, final java.util.function.Consumer<Siege> finir)
    {
        final Siege s = new Siege(helper, nom);
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final List<AssaultTroop> troupes = new ArrayList<>();
        s.apres(20, "les gardes", () -> gardes.addAll(s.garder(s.d, 3, 2)))
          .apres(40, "l'assaut", () -> s.assaut(4, 2, true))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(5) && DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () ->
              s.poser(WarAssaults.troopsOf(s.d).getFirst(), s.x(gardes.getFirst()) + 1.5, s.z(gardes.getFirst())))
          .quand("le combat engagé", 20 * 20, () -> gardes.stream().filter(g -> cible(g) != null).map(DefenseVille::ordre).map(DefenseVille.Poste::archere).distinct().count() == 2, () -> {
              troupes.addAll(WarAssaults.troopsOf(s.d));
              finir.accept(s);
              if (!WarAssaults.hasAssault(s.d))
              {
                  combatEfface(s, gardes, troupes);
              }
              helper.assertTrue(WarAssaults.hasAssault(s.d) || ZoneDeBataille.tickets(s.a.getID(), s.d.getID()) == 0, "la zone reste chargée");
          })
          .quand("la fin de l'assaut", 25, () -> !WarAssaults.hasAssault(s.d), () -> combatEfface(s, gardes, troupes));
        patrouille(s, gardes).lancer();
    }

    /** Asked of the table itself: a target that left the world is no longer given as one, whether it was forgotten or not. */
    private static void combatEfface(final Siege s, final List<AbstractEntityCitizen> gardes, final List<AssaultTroop> troupes)
    {
        for (final AbstractEntityCitizen g : gardes)
        {
            s.helper.assertTrue(troupes.stream().allMatch(t -> ((EntityCitizen) g).getThreatTable().getThreatFor(t) == -1), "un garde garde une troupe en tête après l'assaut");
        }
    }

    @GameTest(template = "empty", batch = "defense_fin_temps", timeoutTicks = 3000)
    public static void tempsEcouleLesGardesSontRendus(final GameTestHelper helper)
    {
        fin(helper, "Temps", s -> WarAssaults.debugRunOutClock(s.d));
    }

    @GameTest(template = "empty", batch = "defense_fin_abandon", timeoutTicks = 3000)
    public static void villeAbandonneeLesGardesSontRendus(final GameTestHelper helper)
    {
        fin(helper, "Abandon", s -> Abandon.abandonner(s.banc.level.getServer(), s.d, s.banc.joueurs.get(1).getUUID()));
    }

    /** What the server does as it stops; the restart itself, on a real server, is {@code tools/guerre_simple/redemarrage.txt}. */
    @GameTest(template = "empty", batch = "defense_fin_arret", timeoutTicks = 3000)
    public static void serveurArreteLesGardesSontRendus(final GameTestHelper helper)
    {
        fin(helper, "Arrêt", s -> WarAssaults.onServerStopping(new ServerStoppingEvent(s.banc.level.getServer())));
    }

    /** One guard dies, one is unloaded with his chunk and comes back, one comes back once it is over. */
    @GameTest(template = "empty", batch = "defense_gardes", timeoutTicks = 4000)
    public static void gardeMortOuDecharge(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Gardes");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final CompoundTag[] tag = {null};
        final BlockPos[] place = {null};
        final int[] numero = new int[2];
        s.apres(20, "les gardes", () -> gardes.addAll(s.garder(s.d, 4, 2)))
          .apres(40, "l'assaut", () -> s.assaut(4, 2, true))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(6), () -> {
              numero[0] = gardes.get(0).getCivilianID();
              // No blow takes more than a fifth of an inhabitant's life
              gardes.get(0).setHealth(0.5F);
              gardes.get(0).hurt(s.banc.level.damageSources().mobAttack(WarAssaults.troopsOf(s.d).getFirst()), 50);
              helper.assertTrue(!gardes.get(0).isAlive(), "le garde a survécu");
              numero[1] = gardes.get(1).getCivilianID();
              place[0] = DefenseVille.ordre(gardes.get(1)).place();
              tag[0] = decharger(gardes.get(1));
          })
          .apres(60, "un mort, un déchargé", () -> {
              helper.assertTrue(DefenseVille.postes(s.d.getID()).size() == 5, "le mort garde son poste : " + s.etat());
              final AbstractEntityCitizen revenu = recharger(s, tag[0], D - 20, MILIEU);
              gardes.set(1, revenu);
          })
          .quand("le garde rechargé à son poste", 600, () -> DefenseVille.ordre(gardes.get(1)) != null && DefenseVille.ordre(gardes.get(1)).place().equals(place[0])
              && gardes.get(1).blockPosition().distSqr(place[0]) <= 4 && s.tousArrives(5), () -> tag[0] = decharger(gardes.get(1)))
          .apres(20, "la fin sans lui", () -> WarAssaults.recall(s.a, s.d.getID()))
          .apres(20, "son retour en paix", () -> {
              gardes.set(1, recharger(s, tag[0], D - 20, MILIEU));
              gardes.remove(0);
          });
        patrouille(s, gardes).lancer();
    }

    /**
     * Two guards in a hole with no way out, one of them under a player's eyes: each is put back at his post, the watched one
     * later. Meanwhile they look for one other place at most, and nobody else's moves: they used to strike nine cells of the
     * town's ground off every second.
     */
    @GameTest(template = "empty", batch = "defense_coinces", timeoutTicks = 4000)
    public static void gardesCoincesRemisALeurPoste(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Coincés");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        final Map<Integer, java.util.Set<BlockPos>> places = new HashMap<>();
        final long[] remis = {-1, -1};
        s.apres(20, "les gardes", () -> gardes.addAll(s.garder(s.d, 5, 3)))
          .apres(40, "l'assaut", () -> s.assaut(4, 0, true))
          .quand("le rassemblement", 20 * 40, () -> s.tousArrives(8), () -> {
              for (int i = 0; i < 2; i++)
              {
                  final int z = MILIEU - 20 + 40 * i;
                  for (int dx = -2; dx <= 2; dx++)
                  {
                      for (int dz = -2; dz <= 2; dz++)
                      {
                          for (int y = -2; y <= 0; y++)
                          {
                              s.banc.level.setBlock(s.banc.at(D - 20 + dx, y, z + dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                          }
                      }
                  }
                  gardes.get(i).teleportTo(s.banc.x0 + D - 19.5, BancRoutes.SOL - 2, s.banc.z0 + z + 0.5);
              }
              s.banc.joueurs.get(0).teleportTo(s.banc.level, s.banc.x0 + D - 19.5, BancRoutes.SOL + 2, s.banc.z0 + MILIEU - 19.5, 0, 90);
          })
          .quand("les deux gardes remis à leur poste", 20 * 40, () -> {
              final long t = helper.getTick() - s.depuis;
              for (int i = 0; i < gardes.size(); i++)
              {
                  final DefenseVille.Poste p = DefenseVille.ordre(gardes.get(i));
                  helper.assertTrue(p != null, "un garde a perdu son poste ; " + s.etat());
                  final var vues = places.computeIfAbsent(i, k -> new java.util.HashSet<>());
                  vues.add(p.place());
                  helper.assertTrue(vues.size() <= (i < 2 ? 2 : 1), "le garde " + i + " a changé " + (vues.size() - 1) + " fois de place en " + t + " ticks");
                  if (i < 2 && remis[i] < 0 && gardes.get(i).getY() > BancRoutes.SOL)
                  {
                      remis[i] = t;
                  }
              }
              return remis[0] >= 0 && remis[1] >= 0 && s.tousArrives(8);
          }, () -> {
              InterregneMod.LOGGER.info("[défense, test] gardes coincés remis en {} ticks sous les yeux d'un joueur, {} sans témoin", remis[0], remis[1]);
              helper.assertTrue(remis[1] <= 20 * 16, "sans témoin, remis en " + remis[1] + " ticks");
              helper.assertTrue(remis[0] >= 20 * 19 && remis[0] <= 20 * 26, "sous les yeux d'un joueur, remis en " + remis[0] + " ticks");
              gardes.addAll(s.garder(s.d, 1, 0));
          })
          .quand("une recrue dans le rang", 20 * 30, () -> s.tousArrives(9), () -> rang(s, gardes, (D + ETENDARD) / 2, 4, 6, 10, 12)).lancer();
    }

    /** More guards than the ground has room for: every one has a post all the same, none goes back on his rounds. */
    @GameTest(template = "empty", batch = "defense_serres", timeoutTicks = 2000)
    public static void plusDeGardesQueDePlace(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Serrés");
        s.apres(20, "les gardes", () -> {
            s.garder(s.d, 20, 10);
            final var coins = s.d.getBuildingManager().getTownHall().getCorners();
            final int x1 = Math.max(coins.getA().getX(), coins.getB().getX());
            final BlockPos hotel = s.d.getCenter();
            for (int x = hotel.getX() - 45; x <= hotel.getX() + 45; x++)
            {
                for (int z = hotel.getZ() - 45; z <= hotel.getZ() + 45; z++)
                {
                    final boolean sec = x > x1 && x <= x1 + 4 && Math.abs(z - hotel.getZ()) <= 9 || x == hotel.getX() && z == hotel.getZ();
                    if (!sec)
                    {
                        s.banc.level.setBlock(new BlockPos(x, BancRoutes.SOL, z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }).apres(20, "l'assaut", () -> s.assaut(4, 0, true))
          .quand("un poste chacun", 200, () -> s.postes(false).size() == 20 && s.postes(true).size() == 10, () -> {
              for (final DefenseVille.Poste p : DefenseVille.postes(s.d.getID()))
              {
                  helper.assertTrue(s.banc.level.getBlockState(p.place().below()).is(Blocks.GRASS_BLOCK), "un poste dans l'eau ; " + s.etat());
              }
          }).lancer();
    }

    /** An ally's contingent comes at the gathering and takes posts like the others; the march called off, it goes home whole. */
    @GameTest(template = "empty", batch = "defense_allies", timeoutTicks = 3000)
    public static void lesAlliesPrennentPosteEtRepartent(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Renforts");
        final IColony c = s.banc.ville("Renforts C", 200, 16, 0);
        final var serveur = s.banc.level.getServer();
        final int n = AllyAid.max();
        s.apres(20, "la ville prête", () -> {
            s.garder(s.d, 2, 1);
            Alliances.get(serveur).doPropose(c.getID(), s.d.getID());
            Alliances.get(serveur).doAccept(s.d.getID(), c.getID());
            helper.assertTrue(Alliances.get(serveur).areAllied(c.getID(), s.d.getID()), "pas alliées");
            helper.assertTrue(AllyAid.get(serveur).refill(c.getID(), s.d.getID(), true, prix -> true) == null, "contingent refusé");
            WarMarches.lancerEssai(s.a, s.d, Collections.nCopies(4, 1), List.of(), 1500);
        }).apres(200, "la marche encore loin", () -> helper.assertTrue(WarAssaults.guardsOf(s.d).size() == 3, "les renforts sont venus avant le rassemblement"))
          .quand("les renforts à leur poste", 20 * 50, () -> s.tousArrives(3 + n), () -> {
              helper.assertTrue(!WarAssaults.hasAssault(s.d), "l'assaut a déjà commencé");
              final List<AllyAid.Guest> venus = AllyAid.get(serveur).guestsOf(s.d.getID());
              helper.assertTrue(venus.size() == n, venus.size() + " renforts sur " + n);
              for (final AllyAid.Guest un : venus)
              {
                  final DefenseVille.Poste p = DefenseVille.ordre(s.d.getCitizenManager().getCivilian(un.citizen()).getEntity().get());
                  helper.assertTrue(p != null && p.archere() == (un.kind() == Garrison.ARCHERE), "un renfort sans poste à lui ; " + s.etat());
              }
              // The march chose its banner itself: the front is where the town's own guards are
              helper.assertTrue(DefenseVille.postes(s.d.getID()).stream().allMatch(p -> p.place().closerThan(s.postes(false).getFirst().place(), 16)), "un renfort loin du rang ; " + s.etat());
              helper.assertTrue(Guerres.annuler(serveur, Wars.get(serveur).war(s.a.getID(), s.d.getID()), "essai"), "guerre pas annulée");
              helper.assertTrue(DefenseVille.phase(s.d.getID()) == null, "marche annulée, et les gardes attendent encore");
          })
          .quand("les renforts repartis", 45, () -> WarAssaults.guardsOf(s.d).size() == 3, () -> {
              final AllyAid aide = AllyAid.get(serveur);
              helper.assertTrue(aide.guestsOf(s.d.getID()).isEmpty() && !aide.isEngaged(c.getID(), s.d.getID()), "des renforts sont encore comptés ici");
              helper.assertTrue(aide.reserve(c.getID(), s.d.getID()) == n, aide.reserve(c.getID(), s.d.getID()) + " renforts rentrés sur " + n);
              Alliances.get(serveur).doBreak(c.getID(), s.d.getID());
          }).lancer();
    }

    private static CompoundTag decharger(final AbstractEntityCitizen garde)
    {
        final CompoundTag tag = new CompoundTag();
        garde.saveAsPassenger(tag);
        garde.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        return tag;
    }

    private static AbstractEntityCitizen recharger(final Siege s, final CompoundTag tag, final int x, final int z)
    {
        // MineColonies may have brought its citizen back by itself meanwhile
        final ICitizenData data = s.d.getCitizenManager().getCivilian(tag.getInt("citizen"));
        final AbstractEntityCitizen deja = data == null ? null : data.getEntity().filter(e -> e.isAlive() && !e.isRemoved()).orElse(null);
        final AbstractEntityCitizen garde = deja != null ? deja : (AbstractEntityCitizen) EntityType.create(tag, s.banc.level).orElseThrow();
        if (deja == null)
        {
            s.banc.level.addWithUUID(garde);
        }
        s.poser(garde, x, z);
        return garde;
    }

    /** Unannounced troops stay in ranks fifteen seconds, the clock stopped; the guards gather meanwhile. */
    @GameTest(template = "empty", batch = "defense_en_rangs", timeoutTicks = 4000)
    public static void lesTroupesAttendentEnRangs(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Rangs");
        final Map<Integer, Vec3> rangs = new HashMap<>();
        final long[] chrono = {0};
        s.apres(20, "la ville prête", () -> {
            s.garder(s.d, 4, 2);
            WarMarches.lancerEssai(s.a, s.d, Collections.nCopies(4, 1), List.of(1, 1));
        }).quand("l'assaut", 1200, () -> WarAssaults.hasAssault(s.d), () -> {
            helper.assertTrue(WarAssaults.enRangs(s.d), "les troupes n'attendent pas");
            WarAssaults.troopsOf(s.d).forEach(t -> rangs.put(t.getId(), t.position()));
            chrono[0] = WarAssaults.secondsLeft(s.d);
        }).apres(280, "quatorze secondes", () -> {
            helper.assertTrue(WarAssaults.enRangs(s.d) && DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.RASSEMBLEMENT, "l'attente est finie trop tôt");
            WarAssaults.troopsOf(s.d).forEach(t -> helper.assertTrue(t.position().distanceTo(rangs.get(t.getId())) < 2, "une troupe a quitté son rang"));
            helper.assertTrue(chrono[0] - WarAssaults.secondsLeft(s.d) <= 1, "le chronomètre a tourné pendant l'attente");
            // Here a tick is shorter than in the game and paths are found in real time: the last steps may be missing
            final Map<Integer, BlockPos> places = new HashMap<>();
            WarAssaults.guardsOf(s.d).stream().filter(g -> DefenseVille.ordre(g) != null).forEach(g -> places.put(g.getId(), DefenseVille.ordre(g).place()));
            helper.assertTrue(places.size() == 6 && WarAssaults.guardsOf(s.d).stream().allMatch(g -> g.blockPosition().distSqr(places.get(g.getId())) <= 5 * 5),
              "les gardes ne sont pas rassemblés ; " + s.etat());
        }).quand("les troupes parties", 200, () -> WarAssaults.troopsOf(s.d).stream().anyMatch(t -> t.position().distanceTo(rangs.get(t.getId())) > 5), () -> {
        }).quand("les gardes tiennent", 25, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () -> {
        }).lancer();
    }

    /** Shot at from behind the wall, the troops batter it: they used to run along it after the archères until they all fell. */
    @GameTest(template = "empty", batch = "defense_sous_le_mur", timeoutTicks = 4000)
    public static void lesTroupesPercentLeMurSousLesFleches(final GameTestHelper helper)
    {
        sousLesFleches(helper, "Flèches", true);
    }

    /** The same before a wall that does not close: it has no inside, and the troops batter it all the same. */
    @GameTest(template = "empty", batch = "defense_mur_ouvert", timeoutTicks = 4000)
    public static void lesTroupesPercentAussiUnMurOuvert(final GameTestHelper helper)
    {
        sousLesFleches(helper, "Ouvert", false);
    }

    private static void sousLesFleches(final GameTestHelper helper, final String nom, final boolean fermee)
    {
        final Siege s = new Siege(helper, nom);
        final boolean[] auMur = {false};
        final Map<AssaultTroop, Integer> chasse = new HashMap<>();
        s.apres(20, "la ville prête", () -> {
            s.muraille(fermee);
            s.garder(s.d, 8, 6);
        }).apres(60, "l'assaut", () -> s.assaut(12, 8, false))
          .quand("le mur percé", 20 * 120, () -> {
              final List<AssaultTroop> troupes = WarAssaults.troopsOf(s.d);
              auMur[0] |= troupes.stream().filter(t -> s.x(t) < D + MUR + 8).count() >= 12;
              for (final AssaultTroop t : troupes)
              {
                  helper.assertTrue(!auMur[0] || Math.abs(s.z(t) - MILIEU) <= 20, "une troupe longe le mur en " + (int) s.x(t) + "," + (int) s.z(t) + " ; " + s.etat());
                  // Only an archer may aim over it
                  final LivingEntity proie = t.getTarget();
                  final boolean derriere = !(t instanceof EntArcher) && proie != null && proie.isAlive() && s.x(proie) < D + MUR - 1 && s.x(t) > D + MUR + 1 && t.distanceTo(proie) > 3;
                  helper.assertTrue(chasse.merge(t, derriere ? 1 : 0, (a, b) -> b == 0 ? 0 : a + b) <= 40, "une troupe poursuit depuis deux secondes un garde derrière le mur, en "
                    + (int) s.x(t) + "," + (int) s.z(t) + " ; " + s.etat());
              }
              return DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.BRECHE;
          }, () -> helper.assertTrue(WarAssaults.troopsOf(s.d).size() >= 10, WarAssaults.troopsOf(s.d).size() + " troupes debout à la brèche")).lancer();
    }

    private static void tuer(final Siege s, final List<AbstractEntityCitizen> gardes, final int combien)
    {
        for (int i = 0; i < combien; i++)
        {
            final AbstractEntityCitizen garde = gardes.removeFirst();
            garde.setHealth(0.5F);
            garde.hurt(s.banc.level.damageSources().mobAttack(WarAssaults.troopsOf(s.d).getFirst()), 50);
            s.helper.assertTrue(!garde.isAlive(), "le garde a survécu");
        }
    }

    /** Half of those who were there, rounded up: 2 of 4, 3 of 5, 2 of 3, 1 of 2; a lone guard has nobody left to fall back. All the others get there. */
    @GameTest(template = "empty", batch = "defense_moitie", timeoutTicks = 12000)
    public static void repliALaMoitieDesGardes(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Moitié");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        for (final int[] cas : new int[][] {{4, 2}, {5, 3}, {3, 2}, {2, 1}, {1, 1}})
        {
            final int n = cas[0];
            final int seuil = cas[1];
            helper.assertTrue(!DefenseVille.cede(n, n - seuil + 1) && DefenseVille.cede(n, n - seuil), "seuil de " + n + " gardes");
            s.apres(40, n + " gardes", () -> gardes.addAll(s.garder(s.d, n - n / 2, n / 2)))
              .apres(20, "l'assaut contre " + n, () -> s.assaut(4, 0, true))
              .quand("le rassemblement de " + n, 20 * 40, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR && s.tousArrives(n), () -> tuer(s, gardes, seuil - 1))
              .apres(60, (seuil - 1) + " tombés sur " + n, () -> {
                  helper.assertTrue(DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, "repli trop tôt : " + (seuil - 1) + " tombés sur " + n);
                  tuer(s, gardes, 1);
              });
            if (n == 1)
            {
                s.apres(60, "le seul garde tombé", () -> helper.assertTrue(DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, "personne ne peut se replier"));
            }
            else
            {
                s.quand("le repli de " + (n - seuil) + " sur " + n, 20, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI, () -> {
                }).quand("les survivants à l'hôtel de ville", 20 * 40, () -> s.tousArrives(n - seuil), () ->
                  helper.assertTrue(gardes.stream().allMatch(DefenseVille::abrite), "un survivant loin de l'hôtel de ville ; " + s.etat()));
            }
            s.apres(5, "la fin contre " + n, () -> {
                tuer(s, gardes, gardes.size());
                WarAssaults.recall(s.a, s.d.getID());
            });
        }
        s.lancer();
    }

    /** The guards of a town not loaded yet when the battle starts (a player who comes by the portal) count once there: half of them down, the others fall back. */
    @GameTest(template = "empty", batch = "defense_tardifs", timeoutTicks = 6000)
    public static void gardesArrivesApresLeDebut(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Tardifs");
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        s.apres(20, "l'attaque sur une ville sans garde", () -> s.assaut(4, 0, true))
          .quand("la bataille", 20 * 60, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () -> gardes.addAll(s.garder(s.d, 4, 0)))
          .apres(60, "quatre gardes arrivés", () -> tuer(s, gardes, 2))
          // Before the ground is read: the last two may fall meanwhile
          .quand("l'annonce du repli", 20, () -> signaux(s.banc.joueurs.get(1)).stream().anyMatch(p -> p.genre() == SignalDefensePayload.Genre.REPLI),
            () -> helper.assertTrue(DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, "le repli n'est annoncé qu'une fois le terrain lu"))
          .quand("le repli de 2 sur 4", 40, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI, () -> tuer(s, gardes, 1))
          .apres(5, "la fin", () -> WarAssaults.recall(s.a, s.d.getID()))
          .apres(40, "la paix", () -> {
              helper.assertTrue(morts(s.banc.joueurs.get(1)) == 0, "la mort d'un garde remplit le tchat en pleine bataille");
              gardes.getFirst().setHealth(0.5F);
              gardes.getFirst().hurt(s.banc.level.damageSources().generic(), 50);
              helper.assertTrue(!gardes.removeFirst().isAlive(), "le garde a survécu");
          }).apres(10, "un garde mort en paix", () -> helper.assertTrue(morts(s.banc.joueurs.get(1)) == 1, morts(s.banc.joueurs.get(1)) + " annonce d'un garde mort hors bataille"));
        s.lancer();
    }

    /** Their barracks gone, the guards paid for stay counted, as the attack counts them; the next one built lodges them. */
    @GameTest(template = "empty", batch = "defense_sans_caserne", timeoutTicks = 3000)
    public static void gardesSansCaserneComptesPuisReloges(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Sans caserne");
        final var server = s.banc.level.getServer();
        s.apres(20, "quatre gardes logés", () -> {
            for (int i = 0; i < 4; i++)
            {
                helper.assertTrue(Garrison.welcomeBack(server, s.d, i < 3 ? Garrison.LEGIONNAIRE : Garrison.ARCHERE, 1), "pas de place");
            }
        }).apres(20, "la caserne tombe", () -> {
            final var caserne = s.d.getBuildingManager().getBuildings().values().stream().filter(Caserne::is).findFirst().orElseThrow();
            caserne.destroy();
            s.banc.level.setBlock(caserne.getPosition(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }).apres(220, "les gardes sans poste", () -> {
            helper.assertTrue(Garrison.count(s.d, -1) == 0 && Garrison.sansPoste(server, s.d).size() == 4, Garrison.count(s.d, -1) + " logés, " + Garrison.sansPoste(server, s.d).size() + " sans poste");
            helper.assertTrue(Garrison.available(server, s.d, Garrison.LEGIONNAIRE) == 3 && Garrison.available(server, s.d, Garrison.ARCHERE) == 1, "gardes perdus avec leur caserne");
            final ServerPlayer maire = s.banc.joueurs.get(1);
            fr.kodistan.interregne.garrison.GarrisonDesk.send(maire, s.d, Garrison.LEGIONNAIRE, null);
        }).apres(5, "l'écran de l'Académie", () -> {
            final ServerPlayer maire = s.banc.joueurs.get(1);
            final var lu = ((EmbeddedChannel) maire.connection.getConnection().channel()).outboundMessages().stream()
              .filter(p -> p instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof fr.kodistan.interregne.garrison.GarrisonStatePayload)
              .map(p -> (fr.kodistan.interregne.garrison.GarrisonStatePayload) ((ClientboundCustomPayloadPacket) p).payload()).reduce((x, y) -> y).orElseThrow();
            helper.assertTrue(lu.count() == 3 && lu.total() == 4, "l'Académie annonce " + lu);
            s.secondeCaserne();
        }).quand("les gardes relogés", 220, () -> Garrison.sansPoste(server, s.d).isEmpty(), () ->
          helper.assertTrue(Garrison.count(s.d, Garrison.LEGIONNAIRE) == 3 && Garrison.count(s.d, Garrison.ARCHERE) == 1, "mal relogés"));
        s.lancer();
    }

    /** MineColonies gives a dead citizen's number, and with it his UUID, to the next one: that newcomer is no soldier. */
    @GameTest(template = "empty", batch = "defense_numero_repris", timeoutTicks = 1200)
    public static void unHabitantNePrendPasLaPlaceDUnGardeMort(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Numéro repris");
        final var server = s.banc.level.getServer();
        final ICitizenData[] nouveau = {null};
        s.apres(20, "deux gardes, un mort, un habitant", () -> {
            final AbstractEntityCitizen mort = s.garder(s.d, 2, 0).getFirst();
            final int numero = mort.getCitizenData().getId();
            final java.util.UUID uuid = mort.getCitizenData().getUUID();
            mort.setHealth(0.5F);
            mort.hurt(s.banc.level.damageSources().generic(), 50);
            helper.assertTrue(!mort.isAlive() && s.d.getCitizenManager().getCivilian(numero) == null, "le garde a survécu");
            nouveau[0] = s.d.getCitizenManager().createAndRegisterCivilianData();
            helper.assertTrue(nouveau[0].getId() == numero && nouveau[0].getUUID().equals(uuid), "le numéro n'est plus repris : essai sans objet");
        }).apres(220, "onze secondes après", () -> {
            helper.assertTrue(Garrison.kindOf(nouveau[0]) < 0 && nouveau[0].getWorkBuilding() == null, "l'habitant est devenu garde");
            helper.assertTrue(Garrison.available(server, s.d, Garrison.LEGIONNAIRE) == 1, Garrison.available(server, s.d, Garrison.LEGIONNAIRE) + " légionnaires annoncés");
        }).lancer();
    }

    /** Nobody else tells it to a player who comes back: « Tout reconstruire » and « En ruines » were gone with the connection. */
    @GameTest(template = "empty", batch = "defense_ruines_connexion", timeoutTicks = 400)
    public static void lesRuinesSeDisentALaConnexion(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Ruines");
        final BlockPos hotel = s.d.getBuildingManager().getTownHall().getID();
        final ServerPlayer maire = s.banc.joueurs.get(1);
        s.apres(20, "la ville prête", () -> {
            WarAssaults.debugMarkRuined(s.banc.level, hotel);
            WarAssaults.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(maire));
        }).apres(5, "les ruines dites", () -> {
            helper.assertTrue(((EmbeddedChannel) maire.connection.getConnection().channel()).outboundMessages().stream()
              .anyMatch(p -> p instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof fr.kodistan.interregne.network.WarRuinsSyncPayload r && r.ruines().equals(List.of(hotel))),
              "le joueur qui revient ne sait rien des ruines");
            WarAssaults.onRepairCompleted(s.banc.level, s.d, hotel);
        }).lancer();
    }

    /** The deaths of citizens told to this player, a tick ago at least. */
    private static int morts(final ServerPlayer joueur)
    {
        return (int) ((EmbeddedChannel) joueur.connection.getConnection().channel()).outboundMessages().stream()
                       .filter(p -> p instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket c && c.content().toString().contains("messagecolonistgravelocation")).count();
    }

    static List<SignalDefensePayload> signaux(final ServerPlayer joueur)
    {
        return ((EmbeddedChannel) joueur.connection.getConnection().channel()).outboundMessages().stream()
                 .filter(p -> p instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof SignalDefensePayload)
                 .map(p -> (SignalDefensePayload) ((ClientboundCustomPayloadPacket) p).payload()).toList();
    }

    /** What this player was told from the start: as many words, in this order, all of this side. */
    private static void lu(final Siege s, final String qui, final ServerPlayer joueur, final SignalDefensePayload.Camp camp, final SignalDefensePayload.Genre... genres)
    {
        final List<SignalDefensePayload> recus = signaux(joueur);
        s.helper.assertTrue(recus.stream().map(SignalDefensePayload::genre).toList().equals(List.of(genres)) && recus.stream().allMatch(p -> p.camp() == camp && p.ville().equals(s.d.getName())),
          qui + " a reçu " + recus);
    }

    /** Each call once for each player it concerns, with his side, even if he logs back in; the far attacker and the stranger hear nothing. */
    @GameTest(template = "empty", batch = "defense_signaux", timeoutTicks = 6000)
    public static void chaqueSignalUneFoisAQuiDeDroit(final GameTestHelper helper)
    {
        final SignalDefensePayload.Genre formation = SignalDefensePayload.Genre.FORMATION;
        final SignalDefensePayload.Genre repli = SignalDefensePayload.Genre.REPLI;
        final Siege s = new Siege(helper, "Signaux");
        final IColony c = s.banc.ville("Signaux C", 200, 16, 0);
        final var serveur = s.banc.level.getServer();
        final ServerPlayer attaquant = s.banc.joueurs.get(0);
        final ServerPlayer[] maire = {s.banc.joueurs.get(1)};
        final ServerPlayer allie = s.banc.joueurs.get(2);
        final ServerPlayer passant = s.banc.joueur("passant_", D + 20, MILIEU + 30);
        final List<AbstractEntityCitizen> gardes = new ArrayList<>();
        s.apres(20, "la ville prête", () -> {
            for (final ServerPlayer each : List.of(allie, passant))
            {
                each.setGameMode(GameType.CREATIVE);
                s.banc.placer(each, D + 20, MILIEU + 30);
            }
            gardes.addAll(s.garder(s.d, 4, 2));
            Alliances.get(serveur).doPropose(c.getID(), s.d.getID());
            Alliances.get(serveur).doAccept(s.d.getID(), c.getID());
            WarMarches.lancerEssai(s.a, s.d, Collections.nCopies(4, 1), List.of(1, 1));
        }).quand("l'assaut", 1200, () -> WarAssaults.hasAssault(s.d), () -> {
            WarAssaults.troopsOf(s.d).forEach(t -> {
                t.setNoAi(true);
                s.piquets.put(t, t.position());
            });
            helper.assertTrue(signaux(maire[0]).isEmpty(), "signal avant les postes");
        }).quand("les postes", 200, () -> DefenseVille.postes(s.d.getID()).size() == 6, () -> {
        }).apres(45, "le signal de la formation", () -> {
            lu(s, "le maire, au loin,", maire[0], SignalDefensePayload.Camp.SIEN, formation);
            lu(s, "l'allié", allie, SignalDefensePayload.Camp.ALLIE, formation);
            lu(s, "l'attaquant", attaquant, SignalDefensePayload.Camp.ENNEMI);
        }).quand("les gardes en formation", 20 * 40, () -> s.tousArrives(6), () -> {
            lu(s, "l'attaquant, au loin,", attaquant, SignalDefensePayload.Camp.ENNEMI);
            s.banc.placer(attaquant, ETENDARD, MILIEU);
        }).apres(25, "l'attaquant sur place", () -> {
            lu(s, "l'attaquant", attaquant, SignalDefensePayload.Camp.ENNEMI, formation);
            ArenaSessionTests.leave(maire[0]);
            maire[0] = ArenaSessionTests.join(helper, maire[0].getGameProfile());
            s.banc.joueurs.set(1, maire[0]);
            maire[0].setGameMode(GameType.CREATIVE);
            maire[0].teleportTo(s.banc.level, s.banc.x0 + 128, 300, s.banc.z0 - 900, 0, 0);
        }).quand("les troupes en route", 400, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.TENIR, () -> tuer(s, gardes, 3))
          .quand("le repli", 20, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.REPLI, () -> {
          })
          .apres(280, "quatorze secondes après", () -> {
              lu(s, "le maire revenu", maire[0], SignalDefensePayload.Camp.SIEN, repli);
              lu(s, "l'allié", allie, SignalDefensePayload.Camp.ALLIE, formation, repli);
              lu(s, "l'attaquant", attaquant, SignalDefensePayload.Camp.ENNEMI, formation, repli);
              lu(s, "le passant", passant, SignalDefensePayload.Camp.ENNEMI);
              helper.assertTrue(signaux(attaquant).get(1).gardes().size() == 3 && signaux(attaquant).get(1).ou().equals(s.d.getCenter()), "signal du repli : " + signaux(attaquant).get(1));
              WarAssaults.recall(s.a, s.d.getID());
          })
          .apres(20, "un second assaut aussitôt", () -> s.assaut(4, 0, true))
          .quand("les postes du second", 20 * 20, () -> DefenseVille.postes(s.d.getID()).size() == 3, () -> {
          })
          .apres(60, "trois secondes après", () -> {
              lu(s, "le maire revenu", maire[0], SignalDefensePayload.Camp.SIEN, repli, formation);
              lu(s, "l'attaquant", attaquant, SignalDefensePayload.Camp.ENNEMI, formation, repli, formation);
              lu(s, "le passant", passant, SignalDefensePayload.Camp.ENNEMI);
              Alliances.get(serveur).doBreak(c.getID(), s.d.getID());
          }).lancer();
    }

    /** A war on the road: the guards gather a minute before the troops are there, and these do not wait. */
    @GameTest(template = "empty", batch = "defense_annoncee", timeoutTicks = 4000)
    public static void uneMinuteAvantLArrivee(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Annoncée");
        s.apres(20, "la ville prête", () -> {
            s.garder(s.d, 4, 2);
            WarMarches.lancerEssai(s.a, s.d, Collections.nCopies(4, 1), List.of(1, 1), 1600);
        }).apres(360, "encore soixante-deux secondes", () -> helper.assertTrue(DefenseVille.phase(s.d.getID()) == null, "rassemblés trop tôt"))
          .quand("le rassemblement", 60, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.RASSEMBLEMENT, () -> {
          })
          .quand("les gardes en place", 20 * 40, () -> s.tousArrives(6), () -> helper.assertTrue(!WarAssaults.hasAssault(s.d), "l'assaut a déjà commencé"))
          .quand("l'assaut", 1300, () -> WarAssaults.hasAssault(s.d), () -> helper.assertTrue(!WarAssaults.enRangs(s.d) && s.tousArrives(6), "les troupes attendent des gardes déjà là"))
          .apres(40, "la marche suivante", () -> {
              WarAssaults.recall(s.a, s.d.getID());
              Wars.get(s.banc.level.getServer()).shield(s.a.getID(), 0);
              Wars.get(s.banc.level.getServer()).end(s.a.getID(), s.d.getID());
              WarMarches.lancerEssai(s.a, s.d, List.of(1), List.of(), 600);
          })
          .quand("le second rassemblement", 400, () -> DefenseVille.postes(s.d.getID()).size() == 6, () -> {
              WarMarches.recall(s.banc.level.getServer(), s.a, s.d.getID());
              helper.assertTrue(DefenseVille.phase(s.d.getID()) == null, "marche rappelée, et les gardes attendent encore");
          }).lancer();
    }

    /**
     * Sixty-four guards and twenty-four troops who really fight: what it costs the server. The paths are counted on the guards
     * themselves, whoever asked for them: four a tick at most once they have a post, no burst once they fight.
     */
    @GameTest(template = "empty", batch = "defense_cout", timeoutTicks = 4000)
    public static void soixanteGardesSansGel(final GameTestHelper helper)
    {
        final Siege s = new Siege(helper, "Coût");
        final List<Long> defense = new ArrayList<>();
        final List<Long> avant = new ArrayList<>();
        final List<Long> pendant = new ArrayList<>();
        final int[] marches = new int[1];
        final Map<Integer, Object> chemins = new HashMap<>();
        final List<Integer> ronde = new ArrayList<>();
        final List<Integer> aller = new ArrayList<>();
        final List<Integer> melee = new ArrayList<>();
        final List<Integer> retour = new ArrayList<>();
        final int[] etape = {0};
        final long[] dernier = {-1};
        // The server thread's own work: a clock would also count the rest of the machine
        final java.lang.management.ThreadMXBean fil = java.lang.management.ManagementFactory.getThreadMXBean();
        final long[] cpu = {-1};
        s.apres(20, "la ville prête", () -> {
            s.muraille();
            s.secondeCaserne();
            s.garder(s.d, 40, 24);
        }).apres(100, "la paix mesurée", () -> etape[0] = 1)
          .apres(600, "l'assaut", () -> {
              etape[0] = 2;
              s.assaut(16, 8, true);
          })
          .quand("le rassemblement", 20 * 60, () -> DefenseVille.postes(s.d.getID()).stream().filter(DefenseVille.Poste::arrive).count() == 64, () -> {
              s.piquets.keySet().forEach(t -> t.setNoAi(false));
              s.piquets.clear();
          })
          .apres(600, "trente secondes de siège", () -> WarAssaults.debugPercer(s.d))
          .quand("la brèche", 400, () -> DefenseVille.phase(s.d.getID()) == DefenseVille.Phase.BRECHE, () -> {
          })
          .apres(600, "trente secondes de mêlée", () -> {
              etape[0] = 0;
              InterregneMod.LOGGER.info("[défense, coût] 64 gardes, 24 troupes : {} ; tick du serveur en paix {} ; en bataille {} ; marches demandées {} ; chemins des gardes avant leurs postes {} ({} ticks), au rassemblement {}, au combat {}, une fois l'assaut battu {}",
                chiffres(defense), chiffres(avant), chiffres(pendant), marches[0], parTick(ronde), ronde.size(), parTick(aller), parTick(melee), parTick(retour));
              helper.assertTrue(ronde.size() <= 20, "la ville met " + ronde.size() + " ticks à donner ses postes");
              helper.assertTrue(aller.stream().mapToInt(Integer::intValue).sum() >= 64, "le compteur de chemins ne voit rien : " + parTick(aller));
              helper.assertTrue(Collections.max(aller) <= DefenseVille.MARCHES_PAR_TICK, "chemins des gardes au rassemblement : " + parTick(aller));
              helper.assertTrue(Collections.max(melee) <= RAFALE && melee.stream().mapToInt(Integer::intValue).sum() <= 2 * melee.size(), "chemins des gardes au combat : " + parTick(melee));
              Collections.sort(defense);
              helper.assertTrue(defense.get(defense.size() * 99 / 100) < 5_000_000L, "la défense coûte trop : " + chiffres(defense));
              // The ground is shared out in one tick per phase: one slow tick may be the machine's, two are ours
              helper.assertTrue(auDela(defense, 25) <= 1 && auDela(defense, 50) == 0, "la défense fige le serveur : " + chiffres(defense) + ", " + auDela(defense, 25) + " ticks au-delà de 25 ms");
              helper.assertTrue(moyenne(pendant) < moyenne(avant) + 10 && auDela(pendant, 50) <= auDela(avant, 50) + 3,
                "le serveur ralentit : " + chiffres(pendant) + " contre " + chiffres(avant) + " en paix");
          });
        helper.onEachTick(() -> {
            if (etape[0] == 0)
            {
                return;
            }
            final var serveur = s.banc.level.getServer();
            final long travail = fil.getCurrentThreadCpuTime();
            final long tick = cpu[0] < 0 ? 0 : travail - cpu[0];
            cpu[0] = travail;
            if (serveur.getTickCount() != dernier[0])
            {
                dernier[0] = serveur.getTickCount();
                (etape[0] == 1 ? avant : pendant).add(tick);
                if (etape[0] == 2)
                {
                    defense.add(DefenseVille.nanosDuTick());
                    marches[0] += DefenseVille.marchesDuTick();
                }
            }
            int neufs = 0;
            for (final AbstractEntityCitizen g : WarAssaults.guardsOf(s.d))
            {
                final Object chemin = ((MinecoloniesAdvancedPathNavigate) g.getNavigation()).getPathResult();
                neufs += chemin != null && chemins.put(g.getId(), chemin) != chemin ? 1 : 0;
            }
            if (etape[0] == 2)
            {
                // A few ticks before the posts are given, and once the assault is beaten, the guards are on MineColonies' rounds
                final boolean postes = !DefenseVille.postes(s.d.getID()).isEmpty();
                (s.piquets.isEmpty() ? postes ? melee : retour : postes ? aller : ronde).add(neufs);
            }
        });
        s.lancer();
    }

    private static double moyenne(final List<Long> nanos)
    {
        return nanos.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
    }

    private static long auDela(final List<Long> nanos, final int ms)
    {
        return nanos.stream().filter(n -> n > ms * 1_000_000L).count();
    }

    private static String parTick(final List<Integer> chemins)
    {
        return chemins.isEmpty() ? "aucun" : chemins.stream().mapToInt(Integer::intValue).sum() + " dont " + Collections.max(chemins) + " au plus par tick";
    }

    private static String chiffres(final List<Long> nanos)
    {
        final long[] t = nanos.stream().mapToLong(Long::longValue).sorted().toArray();
        return t.length == 0 ? "rien" : String.format(java.util.Locale.ROOT, "moyenne %.2f ms, médiane %.2f ms, 99e centile %.2f ms, pire %.2f ms (%d ticks)",
          moyenne(nanos), t[t.length / 2] / 1e6, t[t.length * 99 / 100] / 1e6, Arrays.stream(t).max().getAsLong() / 1e6, t.length);
    }
}
