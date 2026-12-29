package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.configuration.ServerConfiguration;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.MineColonies;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import com.minecolonies.core.colony.workorders.WorkOrderMiner;
import com.minecolonies.core.util.ChunkDataHelper;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.ConstructionSite;
import fr.kodistan.interregne.deplacement.Barriere;
import fr.kodistan.interregne.deplacement.CopieDeSecours;
import fr.kodistan.interregne.deplacement.DeplacementRegles;
import fr.kodistan.interregne.deplacement.LecteurRegion;
import fr.kodistan.interregne.deplacement.TerresFutures;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarRuinsData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Les refus du déplacement d'un bâtiment, une ligne du tableau de la conception (§ 5) par test, sur une vraie ville et une
 * vraie maison ; les terres futures comparées à ce que MineColonies fait ; la barrière sur le vrai serveur.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeplacementReglesTests
{
    private static final String PACK = "Medieval Spruce";
    private static final String MAISON = "fundamentals/residence1.blueprint";
    private static final String LOT = "deplacement_regles";

    private DeplacementReglesTests()
    {
    }

    /** Une plaine, une ville au milieu, une maison de niveau 1 à l'ouest, et la place où elle irait à l'est. */
    private static final class Cas
    {
        final GameTestHelper helper;
        final BancRoutes banc;
        final IColony ville;
        final IBuilding maison;
        BlockPos arrivee;

        Cas(final GameTestHelper helper, final int rayon, final int xMaison, final int xArrivee)
        {
            this.helper = helper;
            banc = new BancRoutes(helper, 176, 112, 5);
            ville = banc.ville("Déplacement", 88, 56, rayon);
            maison = hutte(ModBlocks.blockHutHome.defaultBlockState(), MAISON, xMaison, 1);
            arrivee = ancre(xArrivee, 36);
        }

        private Blueprint plan()
        {
            final Blueprint plan = StructurePacks.getBlueprint(PACK, MAISON, true, banc.level.registryAccess());
            if (plan == null)
            {
                throw new GameTestAssertException("plan introuvable : " + MAISON);
            }
            return plan;
        }

        private BlockPos ancre(final int x, final int z)
        {
            return banc.at(x, AncreSol.decalage(plan()), z);
        }

        IBuilding hutte(final BlockState etat, final String chemin, final int x, final int niveau)
        {
            final BlockPos pos = ancre(x, 36);
            banc.level.setBlock(pos, etat, Block.UPDATE_ALL);
            etat.getBlock().setPlacedBy(banc.level, pos, etat, null, ItemStack.EMPTY);
            final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) banc.level.getBlockEntity(pos);
            hut.setStructurePack(StructurePacks.getStructurePack(PACK));
            hut.setBlueprintPath(chemin);
            IBuilding batiment = ville.getBuildingManager().getBuilding(pos);
            if (batiment == null)
            {
                batiment = ville.getBuildingManager().addNewBuilding(hut, banc.level);
            }
            batiment.setStructurePack(PACK);
            batiment.setBlueprintPath(chemin);
            batiment.calculateCorners();
            batiment.setBuildingLevel(niveau);
            return batiment;
        }

        BoundingBox emprise()
        {
            return BoundingBox.fromCorners(maison.getCorners().getA(), maison.getCorners().getB());
        }

        Transformation vers()
        {
            return new Transformation(maison.getPosition(), arrivee, Rotation.NONE, emprise());
        }

        DeplacementRegles.Verdict examiner()
        {
            return examiner(DeplacementRegles.Releve.vide(vers()), false);
        }

        DeplacementRegles.Verdict examiner(final DeplacementRegles.Releve releve, final boolean averti)
        {
            return DeplacementRegles.examiner(banc.level, null, ville, List.of(maison), vers(), releve, averti);
        }

        void accord()
        {
            final DeplacementRegles.Verdict verdict = examiner();
            check(verdict.issue() == DeplacementRegles.Issue.ACCORD, "accord attendu, eu " + verdict.issue() + " « " + verdict.raison().getString() + " »");
        }

        void refus(final String message)
        {
            final DeplacementRegles.Verdict verdict = examiner();
            check(verdict.issue() == DeplacementRegles.Issue.REFUS && verdict.raison().getString().equals(message),
              "« " + message + " » attendu, eu " + verdict.issue() + " « " + verdict.raison().getString() + " »");
        }

        void refusDepart(final ServerPlayer joueur, final String message)
        {
            final Component refus = DeplacementRegles.refusDepart(banc.level, joueur, ville, List.of(maison));
            check(message == null ? refus == null : refus != null && refus.getString().equals(message),
              "« " + message + " » attendu à l'ouverture, eu « " + (refus == null ? null : refus.getString()) + " »");
        }

        /** Un chunk tenu par la maison seule. */
        void tenir(final BlockPos pos)
        {
            ChunkDataHelper.tryClaimBuilding(banc.level, new ChunkPos(pos).getWorldPosition(), true, (Colony) ville, maison.getPosition());
        }

        /** Une route droite du nord au sud, enregistrée sans ses blocs. */
        void route(final int x, final int z0, final int longueur)
        {
            route(x, z0, longueur, 0);
        }

        /** @param profondeur au-dessus de 0, tout sauf les bouts est un tunnel, à cette profondeur */
        void route(final int x, final int z0, final int longueur, final int profondeur)
        {
            final int[] xs = new int[longueur];
            final int[] zs = new int[longueur];
            final int[] ys = new int[longueur];
            final byte[] half = new byte[longueur];
            final byte[] mode = new byte[longueur];
            for (int i = 0; i < longueur; i++)
            {
                final boolean tunnel = profondeur > 0 && i >= 4 && i < longueur - 4;
                mode[i] = tunnel ? RoutePlan.TUNNEL : RoutePlan.SURFACE;
                final BlockPos cellule = banc.at(x, tunnel ? -profondeur : 0, z0 + i);
                xs[i] = cellule.getX();
                ys[i] = cellule.getY();
                zs[i] = cellule.getZ();
            }
            Arrays.fill(half, (byte) 3);
            RouteRegistry.get(banc.level.getServer()).record(RoutePlan.restore(xs, zs, ys, mode, new boolean[longueur], half),
              new RouteEnds.End(banc.at(x, 0, z0), null, 0, -1, false), new RouteEnds.End(banc.at(x, 0, z0 + longueur - 1), null, 0, -1, false));
        }
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    private static void essayer(final GameTestHelper helper, final Consumer<Cas> test)
    {
        essayer(helper, 4, 36, 136, test);
    }

    /** Tout dans le même tick : ni la ville ni les veilles ne tournent pendant le test. */
    private static void essayer(final GameTestHelper helper, final int rayon, final int xMaison, final int xArrivee, final Consumer<Cas> test)
    {
        StructurePacks.waitUntilFinishedLoading();
        final Cas cas = new Cas(helper, rayon, xMaison, xArrivee);
        try
        {
            test.accept(cas);
        }
        finally
        {
            ruines(cas).remove(cas.maison.getPosition());
            cas.banc.fermer();
        }
        helper.succeed();
    }

    private static Set<BlockPos> ruines(final Cas cas)
    {
        return ObfuscationReflectionHelper.getPrivateValue(WarRuinsData.class, WarRuinsData.get(cas.banc.level), "ruined");
    }

    // --- Issues ---

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unePlaceLibreEstAccordee(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.accord();
            final DeplacementRegles.Releve releve = new DeplacementRegles.Releve(List.of(cas.maison.getPosition()), List.of(), null, cas.vers()::contient);
            check(cas.examiner(releve, false).issue() == DeplacementRegles.Issue.AVERTISSEMENT, "les blocs du joueur ne sont pas annoncés");
            check(cas.examiner(releve, true).issue() == DeplacementRegles.Issue.ACCORD, "le joueur averti est encore arrêté");
            cas.arrivee = cas.maison.getPosition();
            check(cas.examiner().issue() == DeplacementRegles.Issue.SUR_PLACE, "même place, même sens : " + cas.examiner());
        });
    }

    /** Quelques blocs plus loin : la maison ne gêne pas sa propre arrivée. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unBatimentPeutChevaucherSonAnciennePlace(final GameTestHelper helper)
    {
        essayer(helper, 4, 36, 41, cas -> {
            cas.banc.level.setBlockAndUpdate(cas.maison.getPosition().above(), Blocks.BRICKS.defaultBlockState());
            cas.accord();
        });
    }

    // --- Le bâtiment là où il est ---

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void lHotelDeVilleNeSeDeplacePas(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final Component refus = DeplacementRegles.refusDepart(cas.banc.level, null, cas.ville, List.of(cas.ville.getBuildingManager().getTownHall()));
            check(refus != null && refus.getString().equals("L'hôtel de ville ne se déplace pas."), "eu " + refus);
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void rienNeBougePendantUnAssaut(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final Map<Integer, Object> assauts = ObfuscationReflectionHelper.getPrivateValue(WarAssaults.class, null, "BY_DEFENDER");
            assauts.put(cas.ville.getID(), null);
            try
            {
                cas.refus("Impossible de déplacer pendant un assaut.");
            }
            finally
            {
                assauts.remove(cas.ville.getID());
            }
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void ilFautLeDroitDeGererLesBatiments(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.refusDepart(cas.banc.joueurs.getFirst(), null);
            cas.refusDepart(cas.banc.joueur("intrus_", 60, 36), "Tu n'as pas le droit de déplacer ce bâtiment.");
        });
    }

    /** Une galerie de mine au travail n'est pas un chantier. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unBatimentEnChantierNeBougePas(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.ville.getWorkManager().addWorkOrder(new WorkOrderMiner(PACK, MAISON, "galerie", RotationMirror.NONE, cas.maison.getPosition(), false,
              cas.maison.getPosition()), true);
            cas.accord();
            final IServerWorkOrder ordre = WorkOrderBuilding.create(WorkOrderType.UPGRADE, cas.maison);
            cas.ville.getWorkManager().addWorkOrder(ordre, true);
            cas.refus("Ce bâtiment est en chantier.");
        });
    }

    /** Une boîte postale a pour niveau maximum 0 : son niveau 0 n'est pas « pas construit ». */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unBatimentJamaisConstruitNeBougePas(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.maison.setBuildingLevel(0);
            cas.refus("Ce bâtiment n'est pas encore construit.");
            final BlockPos pos = cas.banc.at(60, 1, 20);
            final BlockState etat = ModBlocks.blockPostBox.defaultBlockState();
            cas.banc.level.setBlock(pos, etat, Block.UPDATE_ALL);
            etat.getBlock().setPlacedBy(cas.banc.level, pos, etat, null, ItemStack.EMPTY);
            final IBuilding boite = cas.ville.getBuildingManager().getBuilding(pos);
            check(boite != null && boite.getMaxBuildingLevel() == 0, "pas de boîte postale : " + boite);
            final BlockPos la = cas.banc.at(136, 1, 36);
            final DeplacementRegles.Verdict verdict = DeplacementRegles.examiner(cas.banc.level, null, cas.ville, List.of(boite),
              new Transformation(pos, la, Rotation.NONE, new BoundingBox(pos)), new DeplacementRegles.Releve(List.of(), null, null, pos::equals), false);
            check(verdict.issue() == DeplacementRegles.Issue.ACCORD, "boîte postale : " + verdict.raison().getString());
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unBatimentEnRuineSeRepareDAbord(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            WarAssaults.debugMarkRuined(cas.banc.level, cas.maison.getPosition());
            cas.refus("Répare d'abord ce bâtiment.");
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void uneRouteDansLeBatimentLeRetient(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final MarketSites postes = MarketSites.get(cas.banc.level.getServer());
            postes.add(cas.maison.getPosition().above());
            cas.refus("Un poste commercial est dans ce bâtiment.");
            postes.remove(cas.maison.getPosition().above());
            cas.accord();
            cas.route(36, 20, 40);
            cas.refus("Une route traverse ce bâtiment.");
        });
    }

    /** La veille des routes creuse elle-même sous les villes : un tunnel ne retient ni ne gêne ce qui est au-dessus. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unTunnelSousLaVilleNeGenePas(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final RouteRegistry routes = RouteRegistry.get(cas.banc.level.getServer());
            for (final int x : new int[] {36, 136})
            {
                cas.route(x, 2, 100, 12);
                final int route = routes.roadCount() - 1;
                check(routes.standing(route) && routes.plan(route).count(RoutePlan.TUNNEL) == 1, "pas de tunnel en x = " + x);
                cas.accord();
            }
        });
    }

    // --- Là où il irait ---

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void horsDeLaVilleEstRefuse(final GameTestHelper helper)
    {
        essayer(helper, 2, 60, 148, cas -> cas.refus("Hors de ta ville."));
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unAutreBatimentOuUnChantierGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final IServerWorkOrder ordre = new WorkOrderMiner(PACK, MAISON, "ailleurs", RotationMirror.NONE, cas.arrivee, false, cas.arrivee);
            cas.ville.getWorkManager().addWorkOrder(ordre, true);
            cas.accord();
            final IBuilding voisine = cas.hutte(ModBlocks.blockHutHome.defaultBlockState(), MAISON, 140, 0);
            final DeplacementRegles.Verdict verdict = cas.examiner();
            check(verdict.issue() == DeplacementRegles.Issue.REFUS && verdict.raison().getString().startsWith("Impossible de construire ici : l'emprise touche "),
              "voisine en " + voisine.getPosition().toShortString() + " : " + verdict.raison().getString());
        });
    }

    /** Le vrai chemin d'une décoration : son ordre n'entre jamais dans ceux de la ville. Son plan n'existe pas, rien ne se bâtira. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void uneDecorationCommandeeGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.ville.getWorkManager().addWorkOrder(WorkOrderDecoration.create(WorkOrderType.BUILD, "pack-absent", "regles/deco_absente.blueprint", "regles",
              cas.arrivee, RotationMirror.NONE, 0), false);
            check(cas.ville.getWorkManager().getWorkOrders().isEmpty(), "l'ordre est resté dans la ville");
            cas.refus(CHANTIER_PRES);
        });
    }

    /** Jugée sur l'emprise de son plan, qui peut tomber sur la place alors que son ancre est à côté. Le chantier d'un voisin, lui, se juge sur son emprise. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void uneDecorationQuiSeBatitGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            for (final int recul : new int[] {0, 5})
            {
                pendant(chantier(cas, cas.arrivee.west(recul), null), () -> cas.refus(CHANTIER_PRES));
                cas.accord();
            }
            pendant(chantier(cas, cas.arrivee.west(28), null), cas::accord);
            final IBuilding voisine = cas.hutte(ModBlocks.blockHutHome.defaultBlockState(), MAISON, 104, 1);
            cas.accord();
            pendant(chantier(cas, voisine.getPosition(), voisine), cas::accord);
        });
    }

    private static final String CHANTIER_PRES = "Un chantier est en cours tout près : attends qu'il soit fini.";

    private static ConstructionSite chantier(final Cas cas, final BlockPos pos, final IBuilding batiment)
    {
        final IServerWorkOrder ordre = batiment != null ? WorkOrderBuilding.create(WorkOrderType.UPGRADE, batiment)
                                         : WorkOrderDecoration.create(WorkOrderType.BUILD, PACK, MAISON, "décoration", pos, RotationMirror.NONE, 0);
        return new ConstructionSite(cas.banc.level, cas.ville, ordre, batiment, cas.plan(), null);
    }

    /** Le chantier est dans la liste de ceux en cours le temps du contrôle, sans poser un bloc. */
    private static void pendant(final ConstructionSite chantier, final Runnable controle)
    {
        final List<Object> chantiers = ObfuscationReflectionHelper.getPrivateValue(ConstructionManager.class, null, "SITES");
        chantiers.add(chantier);
        try
        {
            controle.run();
        }
        finally
        {
            chantiers.remove(chantier);
        }
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void laMurailleGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.banc.muraille(cas.ville, 52);
            cas.refus("Impossible de construire ici : l'emprise touche ta muraille.");
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void uneRouteALArriveeGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            cas.route(136, 16, 40);
            cas.refus("Une route passe ici.");
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void unCheminALArriveeGene(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            for (final Block sol : new Block[] {Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.GRASS_BLOCK})
            {
                for (int z = 20; z < 52; z++)
                {
                    for (int x = 135; x <= 137; x++)
                    {
                        cas.banc.level.setBlock(cas.banc.at(x, 0, z), sol.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                if (sol == Blocks.GRASS_BLOCK)
                {
                    cas.accord();
                }
                else
                {
                    cas.refus("Un chemin passe ici.");
                }
            }
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void desBlocsPosesALArriveeGenent(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final BlockPos la = cas.arrivee.above(2);
            cas.banc.level.setBlockAndUpdate(la, Blocks.BRICKS.defaultBlockState());
            cas.refus("Des blocs posés ici seraient détruits.");
            check(cas.examiner().genants().equals(List.of(la)), "les blocs gênants ne sont pas donnés : " + cas.examiner().genants());
            cas.banc.level.setBlockAndUpdate(la, Blocks.AIR.defaultBlockState());
            cas.accord();
            // Un rocher de forêt, de pavé moussu, n'a été posé par personne
            final BlockPos rocher = new BlockPos(la.getX(), cas.emprise().minY(), la.getZ());
            cas.banc.level.setBlockAndUpdate(rocher, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
            cas.accord();
            cas.banc.level.setBlockAndUpdate(rocher, Blocks.GRASS_BLOCK.defaultBlockState());
            final DeplacementRegles.Verdict verdict = cas.examiner(new DeplacementRegles.Releve(List.of(), List.of(la), null, pos -> false), true);
            check(verdict.raison().getString().equals("Des blocs posés ici seraient détruits."), "le relevé n'est pas suivi : " + verdict);
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void leSousSolEtLeSolPeuventRefuser(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final Component occupe = Component.literal("Le sous-sol est occupé ici.");
            check(cas.examiner(new DeplacementRegles.Releve(List.of(), List.of(), occupe, pos -> false), true).raison().equals(occupe), "sous-sol non suivi");
            // L'étude de ce sol est gardée : le trou creusé juste après doit la faire refaire
            cas.accord();
            // Plus de sol du tout sous la moitié de la place
            for (int x = 136; x < 160; x++)
            {
                for (int z = 16; z < 60; z++)
                {
                    for (int y = -4; y <= 0; y++)
                    {
                        cas.banc.level.setBlock(cas.banc.at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            final DeplacementRegles.Verdict verdict = cas.examiner();
            check(verdict.issue() == DeplacementRegles.Issue.REFUS && !verdict.raison().getString().isBlank(), "le vide est accepté : " + verdict);
            InterregneMod.LOGGER.info("[deplacement] refus du sol : {}", verdict.raison().getString());
        });
    }

    // --- Terres ---

    /** La ville s'arrête à x = 144 ; déplacée à l'est, la maison lui ferait gagner la suite. */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void uneRouteDansLesTerresGagneesEstRefusee(final GameTestHelper helper)
    {
        essayer(helper, 3, 56, 124, cas -> {
            cas.accord();
            final TerresFutures terres = TerresFutures.de(cas.banc.level, cas.ville, List.of(cas.maison), cas.vers());
            check(terres.gagnes().contains(new ChunkPos(cas.banc.at(166, 0, 36))), "pas de terre gagnée à l'est : " + terres.gagnes());
            cas.route(166, 20, 40);
            cas.refus("Ta ville s'étendrait sur une route.");
        });
    }

    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void rienNeResteHorsDeLaVille(final GameTestHelper helper)
    {
        essayer(helper, 3, 124, 56, cas -> {
            final BlockPos loin = cas.banc.at(166, 1, 36);
            cas.tenir(loin);
            check(cas.banc.ville(loin) == cas.ville.getID(), "le chunk n'a pas été pris");
            cas.accord();

            final FarmField champ = FarmField.create(loin);
            cas.ville.getBuildingManager().addBuildingExtension(champ);
            cas.refus("Un champ se retrouverait hors de ta ville.");
            cas.ville.getBuildingManager().removeBuildingExtension(champ::equals);
            cas.accord();

            final WallRegistry murs = WallRegistry.get(cas.banc.level.getServer());
            final List<WallTrace.Point> trace = List.of(point(cas, 160, 40), point(cas, 172, 40), point(cas, 172, 46), point(cas, 160, 46));
            murs.put(cas.ville, new WallRegistry.Wall(trace, List.of(), true, 1, new HashMap<>(), new long[0], 0));
            cas.refus("Ta muraille se retrouverait hors de ta ville.");
            murs.put(cas.ville, new WallRegistry.Wall(trace, List.of(point(cas, 166, 40)), true, 1, new HashMap<>(), new long[0], 0));
            cas.refus("Une porte se retrouverait hors de ta ville.");
            murs.remove(cas.ville);

            final IBuilding voisine = cas.hutte(ModBlocks.blockHutHome.defaultBlockState(), MAISON, 166, 1);
            // Sa propre prise l'aurait gardée en ville
            ChunkDataHelper.tryClaimBuilding(cas.banc.level, new ChunkPos(voisine.getPosition()).getWorldPosition(), false, (Colony) cas.ville, voisine.getPosition());
            cas.refus("Un bâtiment se retrouverait hors de ta ville.");
        });
    }

    private static WallTrace.Point point(final Cas cas, final int x, final int z)
    {
        final BlockPos pos = cas.banc.at(x, 0, z);
        return new WallTrace.Point(pos.getX(), pos.getZ());
    }

    /**
     * Deux bâtiments déplacés tour à tour au bout des terres que l'autre a données : la ville avance, mais jamais plus loin que
     * {@code maxColonySize}. À chaque tour, les terres prévues sont celles que MineColonies donne vraiment.
     */
    @GameTest(template = "empty", batch = LOT, timeoutTicks = 400)
    public static void deuxBatimentsAlternesNePassentPasLaLimite(final GameTestHelper helper)
    {
        final ModConfigSpec.IntValue limite = ((ServerConfiguration) MineColonies.getConfig().getServer()).maxColonySize;
        final int avant = limite.get();
        final int max = 8;
        limite.set(max);
        try
        {
            essayer(helper, 1, 88, 88, cas -> alterner(cas, max));
        }
        finally
        {
            limite.set(avant);
        }
    }

    private static void alterner(final Cas cas, final int max)
    {
        final BlockPos centre = cas.ville.getCenter();
        final BlockPos[] places = {centre.offset(1, 0, 1), centre.offset(2, 0, 2)};
        final Colony ville = (Colony) cas.ville;
        int tours = 0;
        int dernierGain = 0;
        double plusLoin = 0;
        for (; tours < 14; tours++)
        {
            final BlockPos ancienne = places[tours % 2];
            final ChunkPos bout = terres(cas).stream().max(Comparator.<ChunkPos>comparingInt(c -> c.x).thenComparingInt(c -> -Math.abs(c.z - (centre.getZ() >> 4))))
                                    .orElseThrow();
            final BlockPos nouvelle = bout.getMiddleBlockPosition(centre.getY()).offset(tours % 2, 0, tours);
            final TerresFutures prevu = TerresFutures.de(cas.banc.level, cas.ville, Set.of(ancienne), List.of(new TerresFutures.Prise(nouvelle, 3, new BoundingBox(nouvelle))));
            final Set<ChunkPos> attendu = terres(cas);
            attendu.addAll(prevu.gagnes());
            attendu.removeAll(prevu.perdus());

            final Set<ChunkPos> anciennes = new HashSet<>();
            IColonyManager.getInstance().getClaimData(cas.banc.level.dimension()).forEach((chunk, tenu) -> {
                if (tenu.getAllClaimingBuildings().getOrDefault(ville.getID(), Set.of()).contains(ancienne))
                {
                    anciennes.add(chunk);
                }
            });
            // Par l'emprise et non par le rayon : ce chemin-là annonce l'agrandissement au nom du bâtiment, et il n'y en a pas ici
            ChunkDataHelper.claimBuildingChunks(ville, true, nouvelle, 0, new Tuple<>(nouvelle.offset(-48, 0, -48), nouvelle.offset(48, 0, 48)));
            anciennes.forEach(chunk -> ChunkDataHelper.tryClaimBuilding(cas.banc.level, chunk.getWorldPosition(), false, ville, ancienne));
            check(terres(cas).equals(attendu), "tour " + tours + " : prévu " + attendu.size() + " chunks, MineColonies en donne " + terres(cas).size());

            places[tours % 2] = nouvelle;
            dernierGain = prevu.gagnes().size();
            for (final ChunkPos chunk : terres(cas))
            {
                plusLoin = Math.max(plusLoin, Math.sqrt(chunk.getWorldPosition().distSqr(centre.atY(0))));
            }
        }
        check(plusLoin <= max * 16, "la ville va jusqu'à " + plusLoin + " blocs");
        check(plusLoin > (max - 2) * 16, "la limite n'a jamais été atteinte : " + plusLoin);
        check(dernierGain < 49, "la ville avance encore au dernier tour");
        for (final BlockPos place : places)
        {
            IColonyManager.getInstance().getClaimData(cas.banc.level.dimension()).forEach((chunk, tenu) -> {
                if (tenu.getAllClaimingBuildings().getOrDefault(ville.getID(), Set.of()).contains(place))
                {
                    ChunkDataHelper.tryClaimBuilding(cas.banc.level, chunk.getWorldPosition(), false, ville, place);
                }
            });
        }
    }

    private static Set<ChunkPos> terres(final Cas cas)
    {
        final Set<ChunkPos> out = new HashSet<>();
        IColonyManager.getInstance().getClaimData(cas.banc.level.dimension()).forEach((chunk, tenu) -> {
            if (tenu.getOwningColony() == cas.ville.getID())
            {
                out.add(chunk);
            }
        });
        return out;
    }

    // --- Barrière ---

    /** Le vrai enregistrement du vrai serveur : il passe, un fichier tenu par un autre programme se voit, puis il repasse. */
    @GameTest(template = "empty", batch = "deplacement_barriere", timeoutTicks = 1200)
    public static void laBarriereRelitCeQuElleEcrit(final GameTestHelper helper)
    {
        essayer(helper, cas -> {
            final MinecraftServer server = cas.banc.level.getServer();
            final BlockPos temoin = cas.arrivee.above(3);
            final ChunkPos chunk = new ChunkPos(temoin);
            final Barriere.Portee portee = new Barriere.Portee(true, Map.of(Level.OVERWORLD, List.of(chunk, new ChunkPos(cas.maison.getPosition()))),
              List.of(new Barriere.Batiment(Level.OVERWORLD, cas.ville.getID(), cas.maison.getPosition(), cas.arrivee)));
            cas.banc.level.setBlockAndUpdate(temoin, Blocks.BRICKS.defaultBlockState());
            // Un « save-off » de l'administrateur ne retient pas l'enregistrement, et il est rendu tel quel
            final ServerLevel nether = server.getLevel(Level.NETHER);
            final boolean avantMonde = cas.banc.level.noSave;
            final boolean avantNether = nether.noSave;
            cas.banc.level.noSave = true;
            nether.noSave = false;
            final List<String> echecs = new ArrayList<>(Barriere.DISQUE.franchir(server, portee));
            final boolean rendus = cas.banc.level.noSave && !nether.noSave;
            cas.banc.level.noSave = avantMonde;
            nether.noSave = avantNether;
            check(rendus, "l'arrêt des sauvegardes n'est pas rendu tel quel");
            check(echecs.isEmpty(), "premier passage : " + echecs);
            check(!Barriere.modifies(server).getOrDefault(Level.OVERWORLD, Set.of()).contains(chunk), "chunk encore à enregistrer");
            check(Barriere.fichiers(server).contains("data/minecolonies.dat") || Barriere.fichiers(server).stream().anyMatch(f -> f.contains("minecolonies")),
              "la ville manque : " + Barriere.fichiers(server));

            final Barriere.Portee faux = new Barriere.Portee(false, Map.of(),
              List.of(new Barriere.Batiment(Level.OVERWORLD, cas.ville.getID(), cas.arrivee, cas.maison.getPosition())));
            check(!Barriere.DISQUE.franchir(server, faux).isEmpty(), "un bâtiment à la mauvaise place passe");

            // Sous Linux, un verrou n'empêche pas d'écrire
            if (System.getProperty("os.name").startsWith("Windows"))
            {
                cas.banc.level.setBlockAndUpdate(temoin, Blocks.STONE.defaultBlockState());
                final Path region = CopieDeSecours.Famille.BLOCS.dossier(Barriere.monde(server), Level.OVERWORLD).resolve(LecteurRegion.fichier(chunk));
                try (FileChannel autre = FileChannel.open(region, StandardOpenOption.WRITE); FileLock verrou = autre.lock())
                {
                    check(verrou.isValid() && !Barriere.DISQUE.franchir(server, portee).isEmpty(), "une région verrouillée passe inaperçue");
                }
                catch (final IOException e)
                {
                    throw new GameTestAssertException("verrou : " + e);
                }
                check(Barriere.modifies(server).getOrDefault(Level.OVERWORLD, Set.of()).contains(chunk), "chunk raté non remarqué");
                final List<String> apres = Barriere.DISQUE.franchir(server, portee);
                check(apres.isEmpty(), "après déverrouillage : " + apres);
            }
        });
    }
}
