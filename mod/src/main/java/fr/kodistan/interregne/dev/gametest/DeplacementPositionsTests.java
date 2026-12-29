package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.Vec2i;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.core.colony.buildings.AbstractSchematicProvider;
import com.minecolonies.core.colony.buildings.modules.BedHandlingModule;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.EnchanterStationsModule;
import com.minecolonies.core.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.core.colony.buildings.modules.MinerBuildingModule;
import com.minecolonies.core.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.core.colony.buildings.modules.QuarryModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBarracksTower;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingLumberjack;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.jobs.JobMiner;
import com.minecolonies.core.colony.jobs.JobQuarrier;
import com.minecolonies.core.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.core.colony.workorders.WorkOrderMiner;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIStructure;
import com.minecolonies.core.entity.ai.workers.production.EntityAIStructureMiner;
import com.minecolonies.core.entity.ai.workers.util.BuildingProgressStage;
import com.minecolonies.core.entity.ai.workers.util.MineNode;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.FarmChoice;
import fr.kodistan.interregne.deplacement.RemappageColonie;
import fr.kodistan.interregne.deplacement.RemappageMod;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.garrison.TourelleTirs;
import fr.kodistan.interregne.mines.MinesData;
import fr.kodistan.interregne.production.ArtisanRecipes;
import fr.kodistan.interregne.production.FarmFieldsData;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.Workshops;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Déplacer un bâtiment : toutes les positions suivent, rien d'autre ne change. Chaque scène fonde sa ville, déplace, et compare la
 * colonie enregistrée à celle que {@link RemappeurTemoin} calcule de son côté. Aucun bloc n'est déplacé ici : seules les
 * positions sont en cause.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeplacementPositionsTests
{
    private static final String PACK = "Medieval Spruce";

    private DeplacementPositionsTests()
    {
    }

    private interface Scene
    {
        void jouer(ServerLevel level, Colony colony, BlockPos o) throws ReflectiveOperationException;
    }

    /** Une maison habitée, son champ, et un bûcheron dont la zone de coupe déborde. */
    @GameTest(template = "empty", batch = "deplacement_habitation", timeoutTicks = 200)
    public static void uneHabitationEmporteLitsHabitantsEtChamp(final GameTestHelper helper)
    {
        scene(helper, "DeplMaison", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            final IBuilding maison = hutte(level, colony, ancre, ModBlocks.blockHutHome, "fundamentals/residence1.blueprint", 2);
            final BlockPos lit = ancre.offset(2, 1, 3);
            lits(maison).add(lit);
            lits(maison).add(ancre.offset(-3, 1, 1));
            final ICitizenData habitant = colony.getCitizenManager().createAndRegisterCivilianData();
            maison.getModulesByType(LivingBuildingModule.class).getFirst().assignCitizen(habitant);
            habitant.setBedPos(lit);
            habitant.setLastPosition(ancre.offset(1, 0, 1));
            habitant.setNextRespawnPosition(ancre.offset(1, 0, 2));
            final ICitizenData voisin = colony.getCitizenManager().createAndRegisterCivilianData();
            voisin.setLastPosition(ancre.offset(30, 0, 1));

            final FarmField champ = FarmField.create(ancre.offset(3, 0, -3));
            champ.setRadius(Direction.NORTH, 1);
            champ.setRadius(Direction.EAST, 2);
            champ.setRadius(Direction.SOUTH, 3);
            champ.setRadius(Direction.WEST, 4);
            champ.setBuilding(ancre);
            colony.getBuildingManager().addBuildingExtension(champ);
            colony.getBuildingManager().addBuildingExtension(FarmField.create(ancre.offset(20, 0, 0)));
            final BuildingLumberjack bucheron = (BuildingLumberjack) hutte(level, colony, o.offset(0, 0, 24), ModBlocks.blockHutLumberjack, "", 1);
            bucheron.setRestrictedArea(ancre.offset(1, 0, 1), ancre.offset(40, 5, 40));

            final Transformation t = transformation(ancre, ancre.offset(20, 3, 6), Rotation.CLOCKWISE_90);
            deplacerEtComparer(level, colony, t);

            check(maison.getID().equals(t.nouvelleAncre()) && colony.getBuildingManager().getBuilding(t.nouvelleAncre()) == maison,
              "la maison doit être rangée à sa nouvelle place, et rester le même bâtiment");
            check(colony.getBuildingManager().getBuilding(ancre) == null, "plus rien ne doit répondre à l'ancienne place");
            check(habitant.getHomeBuilding() == maison && habitant.getBedPos().equals(t.deplacer(lit)), "l'habitant doit garder sa maison et son lit");
            check(champ.getRadius(Direction.EAST) == 1 && champ.getRadius(Direction.SOUTH) == 2, "les largeurs du champ doivent tourner avec lui");
            check(colony.getBuildingManager().getMatchingBuildingExtension(champ.getId()) == champ, "le champ doit se retrouver par sa nouvelle position");
            check(bucheron.getStartRestriction().equals(ancre.offset(1, 0, 1)), "une zone de coupe qui déborde doit rester entière où elle est");
        });
    }

    /** Un coffre, puis un lit, prend l'ancienne place exacte de la hutte : le contrôle ne doit pas y voir un oubli, et en voir un vrai. */
    @GameTest(template = "empty", batch = "deplacement_un_bloc", timeoutTicks = 200)
    public static void unDecalageDUnBlocPoseUnCoffreSurLAnciennePlace(final GameTestHelper helper)
    {
        scene(helper, "DeplUnBloc", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            final IBuilding maison = hutte(level, colony, ancre, ModBlocks.blockHutHome, "fundamentals/residence1.blueprint", 2);
            maison.addContainerPosition(ancre.west());
            lits(maison).add(ancre.south());

            final Transformation t = transformation(ancre, ancre.east(), Rotation.NONE);
            check(deplacerEtComparer(level, colony, t).reprises().equals(Set.of(ancre)), "l'étagère arrive sur l'ancienne place de la hutte");
            check(maison.getContainers().contains(ancre), "l'étagère doit suivre d'un bloc : " + maison.getContainers());

            // Demi-tour et un bloc au sud : le lit posé au sud de la hutte revient sur elle
            final Transformation t2 = transformation(ancre.east(), ancre.east().south(), Rotation.CLOCKWISE_180);
            final RemappageColonie.Bilan bilan = deplacerEtComparer(level, colony, t2);
            check(bilan.reprises().equals(Set.of(ancre.east())), "le lit arrive sur l'ancienne place de la hutte : " + bilan);
            check(lits(maison).equals(Set.of(ancre.east())), "le lit doit suivre : " + lits(maison));

            // Un bâtiment resté à une place reprise se voit toujours
            hutte(level, colony, ancre.east(), ModBlocks.blockHutHome, "fundamentals/residence1.blueprint", 1);
            colony.markDirty();
            check(!RemappageColonie.controler(colony, t2, bilan).isEmpty(), "un bâtiment enregistré à l'ancienne place doit être refusé");
        });
    }

    /** Une livraison part de l'entrepôt déplacé, une autre y arrive : elles gardent leur jeton et visent la nouvelle place. */
    @GameTest(template = "empty", batch = "deplacement_entrepot", timeoutTicks = 200)
    public static void unEntrepotGardeSesLivraisonsEnCours(final GameTestHelper helper)
    {
        scene(helper, "DeplEntrepot", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            final IBuilding entrepot = hutte(level, colony, ancre, ModBlocks.blockHutWareHouse, "craftsmanship/storage/altwarehouse1.blueprint", 1);
            final IBuilding forge = hutte(level, colony, o.offset(0, 0, 24), ModBlocks.blockHutBlacksmith, "craftsmanship/metallurgy/blacksmith1.blueprint", 1);
            final StaticLocation ici = new StaticLocation(ancre, level.dimension());
            final StaticLocation la = new StaticLocation(forge.getID(), level.dimension());
            final IToken<?> depart = forge.createRequest(new Delivery(ici, la, new ItemStack(Items.IRON_INGOT, 8), 5), true);
            final IToken<?> retour = entrepot.createRequest(new Delivery(la, ici, new ItemStack(Items.COAL, 8), 5), true);
            final Object livraison = livraisonEnRoute(colony, ancre);
            try
            {
                final Transformation t = transformation(ancre, ancre.offset(-3, 1, 40), Rotation.COUNTERCLOCKWISE_90);
                deplacerEtComparer(level, colony, t);

                final Delivery sort = (Delivery) colony.getRequestManager().getRequestForToken(depart).getRequest();
                final Delivery entre = (Delivery) colony.getRequestManager().getRequestForToken(retour).getRequest();
                check(sort.getStart().getInDimensionLocation().equals(t.nouvelleAncre()) && sort.getTarget().getInDimensionLocation().equals(forge.getID()),
                  "la livraison en cours doit partir de la nouvelle place de l'entrepôt");
                check(entre.getTarget().getInDimensionLocation().equals(t.nouvelleAncre()), "la livraison attendue doit arriver à la nouvelle place");
                check(colony.getRequestManager().getRequestForToken(retour).getRequester().getLocation().getInDimensionLocation().equals(t.nouvelleAncre()),
                  "le demandeur doit être l'entrepôt à sa nouvelle place");
                check(colony.getBuildingManager().getWareHouses().contains(entrepot), "l'entrepôt doit rester l'entrepôt de la ville");
                check(t.nouvelleAncre().equals(RemappeurTemoin.lire(livraison.getClass(), "warehouse", livraison)),
                  "une livraison magique en route doit viser la nouvelle place de l'entrepôt");
            }
            finally
            {
                ((Collection<?>) RemappeurTemoin.lire(MagicNetwork.class, "QUEUE", null)).remove(livraison);
            }
        });
    }

    /**
     * Une caserne tournée sur place : chaque tour prend l'ancienne place d'une autre. Les tables du mod, remplies d'une valeur
     * différente par tour, ne doivent ni se mélanger ni se perdre.
     */
    @GameTest(template = "empty", batch = "deplacement_caserne", timeoutTicks = 200)
    public static void uneCaserneTourneSurPlaceSansMelangerSesTours(final GameTestHelper helper)
    {
        scene(helper, "DeplCaserne", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            final AbstractBuildingGuards caserne = (AbstractBuildingGuards) hutte(level, colony, ancre, ModBlocks.blockHutBarracks, "military/barracks1.blueprint", 3);
            final List<BuildingBarracksTower> tours = new ArrayList<>();
            for (final BlockPos coin : List.of(new BlockPos(5, 1, 5), new BlockPos(-5, 1, 5), new BlockPos(-5, 1, -5), new BlockPos(5, 1, -5)))
            {
                final BlockPos place = ancre.offset(coin);
                final BuildingBarracksTower tour = (BuildingBarracksTower) hutte(level, colony, place, ModBlocks.blockHutBarracksTower, "", 2);
                tour.setParent(ancre);
                tour.addBarracks(ancre);
                tours.add(tour);
            }
            final BlockPos poste = ancre.offset(2, 4, 1);
            final BlockPos ronde = ancre.offset(30, 0, 1);
            caserne.setGuardPos(poste);
            caserne.addPatrolTarget(ancre.offset(3, 0, 3));
            caserne.addPatrolTarget(ronde);
            final List<IBuilding> huttes = new ArrayList<>(tours);
            huttes.add(caserne);
            remplir(level, colony, huttes);
            try
            {
                final Transformation t = transformation(ancre, ancre, Rotation.CLOCKWISE_90);
                final BlockPos premiere = tours.get(0).getID();
                final BlockPos deuxieme = tours.get(1).getID();
                deplacerEtComparer(level, colony, t);

                check(tours.get(0).getID().equals(deuxieme) && colony.getBuildingManager().getBuilding(deuxieme) == tours.get(0),
                  "la première tour doit être à l'ancienne place de la deuxième");
                check(colony.getBuildingManager().getBuilding(premiere) == tours.get(3), "la quatrième tour doit être à l'ancienne place de la première");
                check(tours.stream().allMatch(tour -> tour.getParent().equals(ancre)), "les tours doivent garder leur caserne");
                check(caserne.getGuardPos().equals(t.deplacer(poste)), "le poste de garde doit tourner avec la caserne");
                check(new HashSet<>(patrouille(caserne)).equals(Set.of(t.deplacer(ancre.offset(3, 0, 3)), ronde)),
                  "un point de patrouille dans la caserne la suit, un autre reste : " + patrouille(caserne));

                // Et ailleurs, dans l'autre sens
                final Transformation loin = transformation(ancre, ancre.offset(9, -2, 33), Rotation.CLOCKWISE_180);
                deplacerEtComparer(level, colony, loin);
                check(tours.stream().allMatch(tour -> tour.getParent().equals(loin.nouvelleAncre())), "les tours doivent suivre leur caserne");
                check(tours.stream().allMatch(tour -> loin.nouvelleAncre().equals(RemappeurTemoin.lire(BuildingBarracksTower.class, "barracks", tour))),
                  "chaque tour doit citer sa caserne à la nouvelle place");
                check(loin.nouvelleAncre().equals(RegionalTreasury.get(level.getServer()).bank(colony)), "la banque de la ville doit suivre");
                check(MinesData.of(level.getServer()).isDirty() && FarmFieldsData.get(level).isDirty(), "ce qui a changé doit être marqué à enregistrer");
            }
            finally
            {
                vider(level, colony);
            }
        });
    }

    /** L'enchanteur puise dans la bibliothèque : c'est elle qui bouge, c'est lui qui la cite. */
    @GameTest(template = "empty", batch = "deplacement_enchanteur", timeoutTicks = 200)
    public static void lEnchanteurSuitLaHutteOuIlPuise(final GameTestHelper helper)
    {
        scene(helper, "DeplEnchanteur", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            hutte(level, colony, ancre, ModBlocks.blockHutLibrary, "", 1);
            final IBuilding enchanteur = hutte(level, colony, o.offset(0, 0, 24), ModBlocks.blockHutEnchanter, "", 1);
            final EnchanterStationsModule stations = enchanteur.getModulesByType(EnchanterStationsModule.class).getFirst();
            stations(stations).put(ancre, true);
            stations(stations).put(o, false);

            final Transformation t = transformation(ancre, ancre.offset(4, 0, 0), Rotation.CLOCKWISE_180);
            deplacerEtComparer(level, colony, t);
            check(stations.getBuildingsToGatherFrom().equals(Set.of(t.nouvelleAncre(), o)), "l'enchanteur doit puiser à la nouvelle place : " + stations.getBuildingsToGatherFrom());
            check(Boolean.TRUE.equals(stations(stations).get(t.nouvelleAncre())), "ce qu'il a déjà puisé aujourd'hui doit rester noté");
        });
    }

    /**
     * La mine part avec ses niveaux, à la même altitude, sans ses galeries ; l'ordre de la carrière voisine reste. Puis la
     * carrière part à son tour, avec son ordre, sans perdre l'avancement rangé dans la mine.
     */
    @GameTest(template = "empty", batch = "deplacement_mine", timeoutTicks = 200)
    public static void uneMineGardeSesNiveauxEtLaCarriereSonAvancement(final GameTestHelper helper)
    {
        scene(helper, "DeplMine", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            final BuildingMiner mine = (BuildingMiner) hutte(level, colony, ancre, ModBlocks.blockHutMiner, "", 3);
            final IBuilding carriere = hutte(level, colony, o.offset(0, 0, 40), ModBlocks.blockSimpleQuarry, "", 1);
            final BlockPos echelle = ancre.offset(2, 0, 4);
            final BlockPos pilier = ancre.offset(2, 0, 5);
            ecrire(BuildingMiner.class, "ladderLocation", mine, echelle);
            ecrire(BuildingMiner.class, "cobbleLocation", mine, pilier);
            final MinerLevelManagementModule niveaux = mine.getModulesByType(MinerLevelManagementModule.class).getFirst();
            niveaux.addLevel(new MinerLevel(mine, 40, echelle.atY(41)));
            niveaux.addLevel(new MinerLevel(mine, 10, null));
            niveaux.setCurrentLevel(1);
            niveaux.getActiveNode();
            final BlockPos avancement = new BlockPos(3, 2, 1);
            mine.setProgressPos(avancement, BuildingProgressStage.CLEAR);

            final BlockPos fosse = carriere.getID().below(2);
            final WorkOrderMiner galerie = new WorkOrderMiner(PACK, "x.blueprint", "x", RotationMirror.R90, echelle.offset(8, -20, 0), false, ancre);
            final WorkOrderMiner creusement = new WorkOrderMiner(PACK, "y.blueprint", "y", RotationMirror.R90, fosse, false, ancre);
            for (final WorkOrderMiner ordre : List.of(galerie, creusement))
            {
                ordre.setClaimedBy(ancre);
                ecrire(com.minecolonies.core.colony.workorders.AbstractWorkOrder.class, "iteratorType", ordre, "default");
                colony.getWorkManager().addWorkOrder(ordre, true);
            }

            final Transformation t = transformation(ancre, ancre.offset(12, 7, -5), Rotation.CLOCKWISE_90);
            final int[] puits = centreDuPuits(niveaux, 0);
            deplacerEtComparer(level, colony, t);

            check(mine.getLadderLocation().equals(t.deplacer(echelle)) && mine.getCobbleLocation().equals(t.deplacer(pilier)), "l'échelle et le pilier doivent suivre");
            check(niveaux.getNumberOfLevels() == 2 && niveaux.getLevelId(niveaux.getCurrentLevel()) == 1, "la mine doit garder ses deux niveaux et le niveau choisi");
            final CompoundTag haut = enregistrer(niveaux, 0);
            check(haut.getInt("Depth") == 40 && enregistrer(niveaux, 1).getInt("Depth") == 10, "les niveaux doivent rester à la même altitude");
            final BlockPos panneau = t.deplacer(echelle);
            check(haut.getCompound("LevelSign").getInt("x") == panneau.getX() && haut.getCompound("LevelSign").getInt("y") == 41
              && haut.getCompound("LevelSign").getInt("z") == panneau.getZ(), "le panneau du niveau doit suivre le puits, à la même altitude : " + haut.get("LevelSign"));
            final BlockPos centre = t.deplacer(new BlockPos(puits[0], 0, puits[1]));
            final int[] apres = centreDuPuits(niveaux, 0);
            check(apres[0] == centre.getX() && apres[1] == centre.getZ(), "les galeries doivent repartir autour du nouveau puits");
            check(colony.getWorkManager().getWorkOrder(galerie.getID()) == null, "la galerie en cours sous l'ancienne place doit être annulée");
            check(colony.getWorkManager().getWorkOrder(creusement.getID()) == creusement && creusement.getLocation().equals(fosse)
              && creusement.getMinerBuilding().equals(t.nouvelleAncre()) && creusement.getClaimedBy().equals(t.nouvelleAncre()),
              "la carrière voisine doit rester en place, creusée par la mine à sa nouvelle adresse");
            check(avancement.equals(mine.getProgress().getA()), "l'avancement de la fosse est rangé dans la mine : il ne doit pas changer");

            // L'emprise de la carrière s'arrête à son bloc : sa fosse est dessous
            final BlockPos base = carriere.getID();
            final Transformation t2 = new Transformation(base, base.offset(30, 1, 2), Rotation.CLOCKWISE_180, BoundingBox.fromCorners(base.offset(-6, 0, -6), base.offset(6, 8, 6)));
            deplacerEtComparer(level, colony, t2);
            check(creusement.getLocation().equals(t2.nouvelleAncre().below(2)) && creusement.getRotationMirror() == RotationMirror.R270,
              "l'ordre de la fosse doit suivre sa carrière, tourné comme elle");
            check(avancement.equals(((AbstractBuildingStructureBuilder) mine).getProgress().getA()), "déplacer la carrière ne doit rien changer à l'avancement");
        });
    }

    @GameTest(template = "empty", batch = "deplacement_mineur", timeoutTicks = 200)
    public static void unMineurEnGalerieRepartSousLaNouvellePlace(final GameTestHelper helper)
    {
        scene(helper, "DeplMineur", (level, colony, o) -> mineurEnGalerie(level, colony, o, false));
    }

    @GameTest(template = "empty", batch = "deplacement_mineur_carriere", timeoutTicks = 200)
    public static void unMineurEnGalerieNEffacePasLaCarriereEnCours(final GameTestHelper helper)
    {
        scene(helper, "DeplCarrier", (level, colony, o) -> mineurEnGalerie(level, colony, o, true));
    }

    /**
     * Un vrai mineur, avec sa vraie IA avancée à la main, commence une galerie ; la mine part. Il doit en rouvrir une au nouvel
     * endroit, sans creuser le puits plus bas. Avec une fosse de carrière en cours, l'avancement, rangé dans la mine, doit rester.
     */
    private static void mineurEnGalerie(final ServerLevel level, final Colony colony, final BlockPos o, final boolean avecCarriere) throws ReflectiveOperationException
    {
        final BlockPos ancre = o.offset(24, 0, 0);
        final BuildingMiner mine = (BuildingMiner) hutte(level, colony, ancre, ModBlocks.blockHutMiner, "fundamentals/miner3.blueprint", 3);
        // Le puits descend déjà jusqu'en bas, et le niveau est en l'air : rien du sol des tests n'est creusé
        final BlockPos echelle = ancre.offset(2, 0, 4).atY(level.getMinBuildHeight() + 2);
        ecrire(BuildingMiner.class, "ladderLocation", mine, echelle);
        ecrire(BuildingMiner.class, "cobbleLocation", mine, echelle.south());
        final int profondeur = ancre.getY() + 16;
        final MinerLevelManagementModule niveaux = mine.getModulesByType(MinerLevelManagementModule.class).getFirst();
        niveaux.addLevel(new MinerLevel(mine, profondeur, null));
        final List<ICitizenData> ouvriers = new ArrayList<>();
        final Transformation t = new Transformation(ancre, ancre.offset(-9, 0, 22), Rotation.CLOCKWISE_90,
          BoundingBox.fromCorners(ancre.offset(-6, 0, -6).atY(level.getMinBuildHeight()), ancre.offset(6, 8, 6)));
        try
        {
            final ICitizenData mineur = ouvrier(level, colony, mine, BuildingModules.MINER_WORK, ouvriers);
            final JobMiner metier = (JobMiner) mineur.getJob();
            final EntityAIStructureMiner avant = metier.getWorkerAI();
            avancer(level, mine, metier, () -> RemappeurTemoin.lire(AbstractEntityAIStructure.class, "structurePlacer", metier.getWorkerAI()) != null, "ouvrir une galerie");
            final int ancienOrdre = metier.getWorkOrderId();
            check(estUneGalerie(niveaux, metier, profondeur), "préparation : la première galerie est celle du niveau : " + metier.getWorkOrder().getLocation());

            final BlockPos avancement = new BlockPos(3, 2, 1);
            WorkOrderMiner creusement = null;
            IBuilding carriere = null;
            if (avecCarriere)
            {
                carriere = hutte(level, colony, o.offset(0, 0, 40), ModBlocks.blockSimpleQuarry, "", 1);
                creusement = new WorkOrderMiner(PACK, "y.blueprint", "y", RotationMirror.NONE, carriere.getID().below(2), false, ancre);
                creusement.setClaimedBy(ancre);
                colony.getWorkManager().addWorkOrder(creusement, true);
            }
            mine.setProgressPos(avancement, BuildingProgressStage.CLEAR);
            mineur.setStatusPosition(ancre);

            final RemappageColonie.Bilan bilan = RemappageColonie.appliquer(colony, t);
            final List<String> ecarts = RemappageColonie.controler(colony, t, bilan);
            check(ecarts.isEmpty(), "contrôle : " + ecarts);
            check(metier.getWorkerAI() != avant, "le mineur doit avoir une IA neuve, l'ancienne garde sa galerie");
            check(colony.getWorkManager().getWorkOrder(ancienOrdre) == null && !metier.hasWorkOrder() && mineur.getStatusPosition() == null, "l'ancienne galerie doit être oubliée");

            if (avecCarriere)
            {
                // Le contrôle « ordre annulé ? » de MineColonies passe à chaque tour : c'est lui qui effaçait l'avancement
                check(!annule(metier.getWorkerAI()), "le mineur ne doit pas croire son ordre annulé");
                check(mine.getProgress() != null && avancement.equals(mine.getProgress().getA()), "l'avancement de la fosse doit rester : " + mine.getProgress());
                check(colony.getWorkManager().getWorkOrder(creusement.getID()) == creusement && creusement.getClaimedBy().equals(t.nouvelleAncre()),
                  "l'ordre de la fosse doit rester à la mine");

                // Une mine n'a qu'un ouvrier : un carrier prend la suite, puis la fosse part, et lui avec
                mine.getModule(BuildingModules.MINER_WORK).removeCitizen(mineur);
                final ICitizenData carrier = ouvrier(level, colony, mine, BuildingModules.QUARRIER_WORK, ouvriers);
                final JobQuarrier fosseur = (JobQuarrier) carrier.getJob();
                check(carriere.getModulesByType(QuarryModule.class).getFirst().assignCitizen(carrier), "préparation : la carrière prend le carrier");
                fosseur.setWorkOrder(creusement);
                mine.setProgressPos(avancement, BuildingProgressStage.CLEAR);
                final Object iaAvant = fosseur.getWorkerAI();
                final BlockPos base = carriere.getID();
                final Transformation t2 = transformation(base, base.offset(-3, 0, 1), Rotation.CLOCKWISE_90);
                final List<String> ecarts2 = RemappageColonie.controler(colony, t2, RemappageColonie.appliquer(colony, t2));
                check(ecarts2.isEmpty(), "contrôle de la carrière : " + ecarts2);
                check(fosseur.getWorkerAI() != iaAvant && !annule(fosseur.getWorkerAI()), "le carrier doit avoir une IA neuve, et garder son ordre");
                check(fosseur.getWorkOrder() == creusement && creusement.getLocation().equals(t2.nouvelleAncre().below(2)), "la fosse doit suivre sa carrière");
                check(mine.getProgress() != null && avancement.equals(mine.getProgress().getA()), "l'avancement doit rester quand la carrière part");
                return;
            }
            check(mine.getProgress() == null, "l'avancement d'une galerie annulée ne sert plus");
            avancer(level, mine, metier, () -> metier.hasWorkOrder()
              && RemappeurTemoin.lire(AbstractEntityAIStructure.class, "structurePlacer", metier.getWorkerAI()) != null, "rouvrir une galerie");
            check(metier.getWorkOrderId() != ancienOrdre && estUneGalerie(niveaux, metier, profondeur),
              "la nouvelle galerie doit partir du nouveau puits : " + metier.getWorkOrder().getLocation());
            check(metier.getWorkOrder().getClaimedBy().equals(t.nouvelleAncre()), "la galerie doit être à la mine, à sa nouvelle adresse");
            avancer(level, mine, metier, () -> mine.getProgress() != null, "avancer dans la nouvelle galerie");
            check(niveaux.getNumberOfLevels() == 1, "aucun niveau ne doit s'ouvrir plus bas");
        }
        finally
        {
            ouvriers.forEach(ouvrier -> ouvrier.getEntity().ifPresent(net.minecraft.world.entity.Entity::discard));
            for (final BlockPos centre : List.of(ancre, t.nouvelleAncre()))
            {
                BlockPos.betweenClosed(centre.offset(-22, 12, -22), centre.offset(22, 24, 22)).forEach(pos -> {
                    if (!level.getBlockState(pos).isAir())
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                });
            }
        }
    }

    private static ICitizenData ouvrier(final ServerLevel level, final Colony colony, final BuildingMiner mine,
      final BuildingEntry.ModuleProducer<MinerBuildingModule, ?> metier, final List<ICitizenData> ouvriers)
    {
        final ICitizenData ouvrier = colony.getCitizenManager().createAndRegisterCivilianData();
        // Loin de l'emprise : seules les positions de la mine sont en cause
        colony.getCitizenManager().spawnOrCreateCivilian(ouvrier, level, colony.getCenter().offset(3, 1, 3), true);
        check(ouvrier.getEntity().isPresent(), "aucun habitant n'est apparu");
        ouvriers.add(ouvrier);
        check(mine.getModule(metier).assignCitizen(ouvrier) && ouvrier.getJob() != null && ouvrier.getJob().getWorkerAI() != null, "l'habitant n'a pas pris son métier");
        return ouvrier;
    }

    /** Fait tourner l'IA dans le même tick, en posant le mineur là où il devrait marcher et en chargeant son plan d'avance. */
    private static void avancer(final ServerLevel level, final BuildingMiner mine, final JobMiner metier, final BooleanSupplier jusqua, final String quoi)
    {
        final Set<Object> etats = new java.util.LinkedHashSet<>();
        for (int tour = 0; tour < 3000 && !jusqua.getAsBoolean(); tour++)
        {
            final EntityAIStructureMiner ia = metier.getWorkerAI();
            etats.add(ia.getState());
            final Object debout = RemappeurTemoin.lire(EntityAIStructureMiner.class, "currentStandingPosition", ia);
            final BlockPos ici = ia.getState() == AIWorkerState.START_WORKING || debout == null ? mine.getPosition() : (BlockPos) debout;
            ia.getWorker().setPos(ici.getX() + 0.5, ici.getY(), ici.getZ() + 0.5);
            if (metier.hasWorkOrder() && metier.getWorkOrder().getBlueprint() == null)
            {
                metier.getWorkOrder().setBlueprint(StructurePacks.getBlueprint(metier.getWorkOrder().getStructurePack(), metier.getWorkOrder().getStructurePath(), level.registryAccess()), level);
            }
            // Le mod ne demande aucun matériau au mineur, et l'ordre reste alors « pas encore demandé » : l'IA attendrait sans fin ici
            if (ia.getState() == AIWorkerState.LOAD_STRUCTURE && metier.hasWorkOrder())
            {
                metier.getWorkOrder().setRequested(true);
            }
            ia.tick();
        }
        final net.minecraft.world.entity.Entity mineur = metier.getWorkerAI().getWorker();
        mineur.setPos(metier.getColony().getCenter().getX() + 3.5, metier.getColony().getCenter().getY() + 1, metier.getColony().getCenter().getZ() + 3.5);
        check(jusqua.getAsBoolean(), "le mineur n'arrive pas à " + quoi + ", états vus : " + etats);
    }

    /** Une galerie part toujours d'un des côtés du puits, à la profondeur du niveau. */
    private static boolean estUneGalerie(final MinerLevelManagementModule niveaux, final JobMiner metier, final int profondeur)
    {
        final BlockPos lieu = metier.getWorkOrder().getLocation();
        final MineNode noeud = niveaux.getCurrentLevel().getNode(new Vec2i(lieu.getX(), lieu.getZ()));
        return lieu.getY() == profondeur && noeud != null && noeud.getStatus() == MineNode.NodeStatus.IN_PROGRESS;
    }

    private static boolean annule(final Object ia) throws ReflectiveOperationException
    {
        for (Class<?> classe = ia.getClass(); classe != null; classe = classe.getSuperclass())
        {
            for (final java.lang.reflect.Method methode : classe.getDeclaredMethods())
            {
                if (methode.getName().equals("checkIfCanceled") && !java.lang.reflect.Modifier.isAbstract(methode.getModifiers()))
                {
                    methode.setAccessible(true);
                    return (boolean) methode.invoke(ia);
                }
            }
        }
        throw new GameTestAssertException("MineColonies a changé : checkIfCanceled");
    }

    /** Prendre le tamis, déplacer la hutte, recommencer : aucun tamis neuf ne doit sortir. */
    @GameTest(template = "empty", batch = "deplacement_tamis", timeoutTicks = 200)
    public static void dixDeplacementsNeDonnentAucunTamis(final GameTestHelper helper)
    {
        scene(helper, "DeplTamis", (level, colony, o) -> {
            BlockPos place = o.offset(24, 0, 0);
            final IBuilding hutte = hutte(level, colony, place, ModBlocks.blockHutSifter, "", 4);
            final ItemStackHandler coffres = new ItemStackHandler(27);
            Workshops.supplyMeshes(coffres, 4, tamis(level, hutte), 1, 0);
            Workshops.noteMeshes(coffres, 4, tamis(level, hutte));
            check(objets(coffres) == 4, "préparation : la hutte reçoit ses quatre tamis");
            for (int slot = 0; slot < coffres.getSlots(); slot++)
            {
                coffres.setStackInSlot(slot, ItemStack.EMPTY);
            }
            try
            {
                for (int i = 1; i <= 10; i++)
                {
                    final Transformation t = transformation(place, place.offset(i % 2 == 0 ? -7 : 5, 0, 3), Rotation.CLOCKWISE_90);
                    deplacerEtComparer(level, colony, t);
                    place = t.nouvelleAncre();
                    Workshops.supplyMeshes(coffres, 4, tamis(level, hutte), 1, i);
                    check(objets(coffres) == 0, "déplacement " + i + " : un tamis retiré ne doit pas être redonné");
                }
            }
            finally
            {
                vider(level, colony);
            }
        });
    }

    /** MineColonies garde sa dernière version enregistrée : juste après un enregistrement, le déplacement doit la refaire. */
    @GameTest(template = "empty", batch = "deplacement_enregistrement", timeoutTicks = 200)
    public static void justeApresUnEnregistrementLaColonieEstAJour(final GameTestHelper helper)
    {
        scene(helper, "DeplSauvegarde", (level, colony, o) -> {
            final BlockPos ancre = o.offset(24, 0, 0);
            hutte(level, colony, ancre, ModBlocks.blockHutHome, "fundamentals/residence1.blueprint", 1);
            final Transformation t = transformation(ancre, ancre.offset(0, 0, 20), Rotation.NONE);
            colony.markDirty();
            final CompoundTag ancienne = colony.getColonyTag();
            check(colony.getColonyTag() == ancienne, "préparation : la version enregistrée est gardée en mémoire");
            check(!RemappageColonie.controler(colony, t, new RemappageColonie.Bilan(List.of(ancre), Set.of())).isEmpty(), "préparation : le contrôle doit refuser une colonie pas encore déplacée");
            final RemappageColonie.Bilan bilan = RemappageColonie.appliquer(colony, t);
            check(bilan.huttes().equals(List.of(ancre)) && bilan.reprises().isEmpty(), "une seule hutte est dans l'emprise : " + bilan);
            check(colony.getColonyTag() != ancienne, "la version enregistrée doit être refaite");
            final List<String> ecarts = RemappageColonie.controler(colony, t, bilan);
            check(ecarts.isEmpty(), "la colonie enregistrée n'est pas à jour : " + ecarts);
        });
    }

    // ---- Le déplacement et sa comparaison

    private static Transformation transformation(final BlockPos avant, final BlockPos apres, final Rotation rotation)
    {
        return new Transformation(avant, apres, rotation, BoundingBox.fromCorners(avant.offset(-6, -1, -6), avant.offset(6, 8, 6)));
    }

    private static RemappageColonie.Bilan deplacerEtComparer(final ServerLevel level, final Colony colony, final Transformation t)
    {
        final RemappeurTemoin temoin = new RemappeurTemoin(t.ancienneAncre(), t.nouvelleAncre(), t.rotation().ordinal(),
          new BlockPos(t.emprise().minX(), t.emprise().minY(), t.emprise().minZ()), new BlockPos(t.emprise().maxX(), t.emprise().maxY(), t.emprise().maxZ()));
        colony.markDirty();
        final CompoundTag avant = colony.getColonyTag().copy();
        final CompoundTag attendue = temoin.remapper(avant);
        final Map<String, String> cartesAttendues = temoin.cartesAttendues(level);
        check(!RemappeurTemoin.comparer(attendue, avant).isEmpty(), "préparation : le témoin doit voir une colonie qui n'a pas bougé");
        final Map<BlockPos, Set<ChunkPos>> terres = terres(colony);

        final RemappageColonie.Bilan bilan = RemappageColonie.appliquer(colony, t);
        final List<BlockPos> huttes = bilan.huttes();
        RemappageMod.appliquer(level, colony, t, huttes);

        final List<String> ecarts = RemappeurTemoin.comparer(attendue, colony.getColonyTag());
        check(ecarts.isEmpty(), ecarts.size() + " écart(s) avec le témoin : " + ecarts.stream().limit(6).toList());
        final Map<String, String> cartes = RemappeurTemoin.cartes(level);
        cartesAttendues.forEach((nom, attendu) -> check(attendu.equals(cartes.get(nom)), nom + " : attendu " + attendu + ", obtenu " + cartes.get(nom)));
        final List<String> controle = RemappageColonie.controler(colony, t, bilan);
        check(controle.isEmpty(), "contrôle : " + controle);
        verifierTerres(colony, t, huttes, terres);
        return bilan;
    }

    /** Les terres du bâtiment sont autour de lui, celles des autres n'ont pas bougé. */
    private static void verifierTerres(final Colony colony, final Transformation t, final List<BlockPos> huttes, final Map<BlockPos, Set<ChunkPos>> avant)
    {
        final Map<BlockPos, Set<ChunkPos>> apres = terres(colony);
        final Set<BlockPos> nouvelles = new HashSet<>(huttes.stream().map(t::deplacer).toList());
        for (final BlockPos hutte : huttes)
        {
            check(nouvelles.contains(hutte) || !apres.containsKey(hutte), "l'ancienne place " + hutte.toShortString() + " revendique encore des terres");
            if (avant.containsKey(hutte))
            {
                final BlockPos ici = t.deplacer(hutte);
                final int rayon = colony.getBuildingManager().getBuilding(ici).getClaimRadius(colony.getBuildingManager().getBuilding(ici).getBuildingLevel());
                final Set<ChunkPos> terres = apres.getOrDefault(ici, Set.of());
                for (int x = -rayon; x <= rayon; x++)
                {
                    for (int z = -rayon; z <= rayon; z++)
                    {
                        final ChunkPos chunk = new ChunkPos((ici.getX() >> 4) + x, (ici.getZ() >> 4) + z);
                        check(terres.contains(chunk), "la nouvelle place doit revendiquer le chunk " + chunk);
                        check(IColonyManager.getInstance().getClaimData(colony.getDimension(), chunk).getOwningColony() == colony.getID(), "le chunk " + chunk + " doit être à la ville");
                    }
                }
            }
        }
        avant.forEach((hutte, chunks) -> check(huttes.contains(hutte) || chunks.equals(apres.get(hutte)), "les terres de " + hutte.toShortString() + " ont changé"));
    }

    private static Map<BlockPos, Set<ChunkPos>> terres(final Colony colony)
    {
        final Map<BlockPos, Set<ChunkPos>> terres = new java.util.HashMap<>();
        IColonyManager.getInstance().getClaimData(colony.getDimension()).forEach((chunk, terre) -> terre.getAllClaimingBuildings().getOrDefault(colony.getID(), Set.of())
          .forEach(hutte -> terres.computeIfAbsent(hutte, h -> new HashSet<>()).add(chunk)));
        return terres;
    }

    // ---- Les tables du mod

    /** Une valeur différente par hutte dans chaque table, pour qu'un échange entre deux huttes se voie. */
    private static void remplir(final ServerLevel level, final Colony colony, final List<IBuilding> huttes) throws ReflectiveOperationException
    {
        int n = 1;
        for (final IBuilding hutte : huttes)
        {
            final BlockPos pos = hutte.getID();
            final String cle = colony.getID() + ":" + pos.asLong();
            RemappeurTemoin.table(ServiceHuts.class, "COMPOST", null).put(cle, n);
            RemappeurTemoin.table(ServiceHuts.class, "LEFTOVER", null).put(cle, 10 + n);
            RemappeurTemoin.table(ServiceHuts.class, "CARRIED", null).put(cle, n + 0.5);
            RemappeurTemoin.table(ServiceHuts.class, "LAST_COMPOST", null).put(cle, new int[] {n, 2 * n});
            RemappeurTemoin.table(ServiceHuts.class, "CARE", null).put(cle, 20 + n);
            RemappeurTemoin.table(ServiceHuts.class, "CURED", null).put(cle, new int[] {3 * n, n});
            RemappeurTemoin.table(ServiceHuts.class, "FED", null).put(cle, 1000L + n);
            RemappeurTemoin.table(Workshops.class, "HEAT", null).put(cle, 30 + n);
            for (int rang = 0; rang < 4; rang++)
            {
                RemappeurTemoin.table(Workshops.class, "MESH_LIFE", null).put(tamis(level, hutte) + "#" + rang, 100 * n + rang);
                RemappeurTemoin.table(Workshops.class, "MESH_GONE_SINCE", null).put(tamis(level, hutte) + "#" + rang, 200L * n + rang);
            }
            RemappeurTemoin.table(FarmChoice.class, "PENDING_CROP", null).put(cle, Farms.Crop.values()[n % Farms.Crop.values().length]);
            RemappeurTemoin.table(ArtisanRecipes.class, "SYNCED", null).put(cle, 2000L + n);
            RemappeurTemoin.cultures(level).put(cle, Farms.Crop.values()[n % Farms.Crop.values().length].name());

            final Object etat = creer(TourelleTirs.class.getName() + "$Etat");
            ecrire(etat.getClass(), "prochainTir", etat, 50L + n);
            RemappeurTemoin.table(TourelleTirs.class, "ETATS", null).put(pos, etat);
            RemappeurTemoin.table(MineCollect.class, "STARTS", null).put(UUID.randomUUID(), creer(MineCollect.class.getName() + "$Start", pos, 5L * n));
            RemappeurTemoin.table(DepotCollect.class, "STARTS", null).put(UUID.randomUUID(), creer(DepotCollect.class.getName() + "$Start", pos, 7L * n));

            final MinesData.HutSettings reglages = new MinesData.HutSettings();
            reglages.returnAt = 60 + n;
            reglages.discarded.add("minecraft:objet" + n);
            reglages.pending.add(new ItemStack(Items.IRON_INGOT, n));
            RemappeurTemoin.table(MinesData.class, "huts", MinesData.of(level.getServer())).put(cle, reglages);

            // Deux cellules dans l'emprise, une loin dehors, qui reste
            final Set<BlockPos> cellules = new HashSet<>(List.of(pos.above(), pos.above(2), pos.offset(100 + n, 0, 0)));
            RemappeurTemoin.table(FarmFieldsData.class, "cellsOfHut", FarmFieldsData.get(level)).put(pos, cellules);
            cellules.forEach(cellule -> RemappeurTemoin.table(FarmFieldsData.class, "hutOfCell", FarmFieldsData.get(level)).put(cellule, pos));
            n++;
        }
        final BlockPos derniere = huttes.getLast().getID();
        RegionalTreasury.get(level.getServer()).setBank(colony, derniere);
        final RegionData.Comptoir comptoir = RegionData.get(level.getServer()).comptoir(colony);
        comptoir.pos = derniere;
        comptoir.stock = 12;
        MinesData.of(level.getServer()).setDirty(false);
        FarmFieldsData.get(level).setDirty(false);
    }

    /** Ce que la suppression de la ville n'efface pas. */
    private static void vider(final ServerLevel level, final Colony colony)
    {
        final Set<BlockPos> places = colony.getBuildingManager().getBuildings().keySet();
        for (final BlockPos place : places)
        {
            RemappeurTemoin.table(TourelleTirs.class, "ETATS", null).remove(place);
            FarmFieldsData.get(level).remove(place);
            for (final String table : List.of("MESH_LIFE", "MESH_GONE_SINCE"))
            {
                RemappeurTemoin.table(Workshops.class, table, null).keySet().removeIf(cle -> cle.toString().contains("|" + place.asLong() + "#"));
            }
            for (final Class<?> collecte : List.of(MineCollect.class, DepotCollect.class))
            {
                RemappeurTemoin.table(collecte, "STARTS", null).values().removeIf(depart -> depart.toString().contains(place.toString()));
            }
        }
        final String ville = colony.getID() + ":";
        for (final String table : List.of("COMPOST", "LEFTOVER", "CARRIED", "LAST_COMPOST", "CARE", "CURED", "FED"))
        {
            RemappeurTemoin.table(ServiceHuts.class, table, null).keySet().removeIf(cle -> cle.toString().startsWith(ville));
        }
        RemappeurTemoin.table(Workshops.class, "HEAT", null).keySet().removeIf(cle -> cle.toString().startsWith(ville));
        RemappeurTemoin.table(FarmChoice.class, "PENDING_CROP", null).keySet().removeIf(cle -> cle.toString().startsWith(ville));
        RemappeurTemoin.table(ArtisanRecipes.class, "SYNCED", null).keySet().removeIf(cle -> cle.toString().startsWith(ville));
        RemappeurTemoin.cultures(level).keySet().removeIf(cle -> cle.toString().startsWith(ville));
        RemappeurTemoin.table(MinesData.class, "huts", MinesData.of(level.getServer())).keySet().removeIf(cle -> cle.toString().startsWith(ville));
    }

    @SuppressWarnings("unchecked")
    private static Object livraisonEnRoute(final Colony colony, final BlockPos entrepot) throws ReflectiveOperationException
    {
        final Object livraison = creer(MagicNetwork.class.getName() + "$Transfer", colony, null, entrepot, Long.MAX_VALUE);
        ((Collection<Object>) RemappeurTemoin.lire(MagicNetwork.class, "QUEUE", null)).add(livraison);
        return livraison;
    }

    private static Object creer(final String classe, final Object... valeurs) throws ReflectiveOperationException
    {
        for (final Constructor<?> constructeur : Class.forName(classe).getDeclaredConstructors())
        {
            if (constructeur.getParameterCount() == valeurs.length && !constructeur.isSynthetic())
            {
                constructeur.setAccessible(true);
                return constructeur.newInstance(valeurs);
            }
        }
        throw new GameTestAssertException(classe + " n'a plus le constructeur attendu");
    }

    private static void ecrire(final Class<?> classe, final String nom, final Object objet, final Object valeur) throws ReflectiveOperationException
    {
        final Field champ = classe.getDeclaredField(nom);
        champ.setAccessible(true);
        champ.set(objet, valeur);
    }

    @SuppressWarnings("unchecked")
    private static Set<BlockPos> lits(final IBuilding maison)
    {
        return (Set<BlockPos>) RemappeurTemoin.lire(BedHandlingModule.class, "bedList", maison.getModulesByType(BedHandlingModule.class).getFirst());
    }

    @SuppressWarnings("unchecked")
    private static List<BlockPos> patrouille(final AbstractBuildingGuards caserne)
    {
        return (List<BlockPos>) RemappeurTemoin.lire(AbstractBuildingGuards.class, "patrolTargets", caserne);
    }

    private static Map<Object, Object> stations(final EnchanterStationsModule module)
    {
        return RemappeurTemoin.table(EnchanterStationsModule.class, "buildingToGatherFrom", module);
    }

    private static String tamis(final ServerLevel level, final IBuilding hutte)
    {
        return level.dimension().location() + "|" + hutte.getID().asLong();
    }

    private static int objets(final ItemStackHandler coffres)
    {
        int total = 0;
        for (int slot = 0; slot < coffres.getSlots(); slot++)
        {
            total += coffres.getStackInSlot(slot).getCount();
        }
        return total;
    }

    private static CompoundTag enregistrer(final MinerLevelManagementModule niveaux, final int rang)
    {
        final CompoundTag tag = new CompoundTag();
        ((MinerLevel) ((List<?>) RemappeurTemoin.lire(MinerLevelManagementModule.class, "levels", niveaux)).get(rang)).write(tag);
        return tag;
    }

    private static int[] centreDuPuits(final MinerLevelManagementModule niveaux, final int rang)
    {
        final CompoundTag niveau = enregistrer(niveaux, rang);
        return new int[] {niveau.getInt("LadderX"), niveau.getInt("LadderZ")};
    }

    // ---- La ville

    private static void scene(final GameTestHelper helper, final String nom, final Scene scene)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, 2, 1));
        StructurePacks.waitUntilFinishedLoading();
        IColony colony = null;
        ServerPlayer joueur = null;
        final Set<BlockPos> poses = new HashSet<>();
        try
        {
            joueur = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
            poser(level, o, ModBlocks.blockHutTownHall, "fundamentals/townhall1.blueprint");
            poses.add(o);
            colony = IColonyManager.getInstance().createColony(level, o, joueur, nom, PACK);
            check(colony != null, "la ville n'a pas pu être fondée");
            colony.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(o), level);
            fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
            // Lire la banque d'une ville neuve crée son compte : fait ici, pour comparer deux états qui l'ont tous les deux
            RegionalTreasury.get(level.getServer()).bank(colony);
            scene.jouer(level, (Colony) colony, o);
            helper.succeed();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
        finally
        {
            if (colony != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
            }
            if (joueur != null)
            {
                ArenaSessionTests.leave(joueur);
            }
            // Les huttes posées à la main restent à leur ancienne place : ici, seules les positions ont bougé
            for (final BlockPos pos : BlockPos.betweenClosed(o.offset(-2, -1, -8), o.offset(34, 4, 42)))
            {
                if (level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding)
                {
                    poses.add(pos.immutable());
                }
            }
            poses.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        }
    }

    private static void poser(final ServerLevel level, final BlockPos pos, final Block bloc, final String plan)
    {
        final BlockState etat = bloc.defaultBlockState();
        level.setBlock(pos, etat, Block.UPDATE_ALL);
        bloc.setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hutte))
        {
            throw new GameTestAssertException("pas de hutte en " + pos.toShortString());
        }
        hutte.setStructurePack(StructurePacks.getStructurePack(PACK));
        if (!plan.isEmpty())
        {
            hutte.setBlueprintPath(plan);
        }
    }

    /** Une hutte posée à la main, avec ses coins et ses terres comme après un chantier. */
    private static IBuilding hutte(final ServerLevel level, final Colony colony, final BlockPos pos, final Block bloc, final String plan, final int niveau) throws ReflectiveOperationException
    {
        poser(level, pos, bloc, plan);
        IBuilding batiment = colony.getBuildingManager().getBuilding(pos);
        if (batiment == null)
        {
            batiment = colony.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(pos), level);
        }
        check(batiment != null, "la hutte n'a pas été enregistrée en " + pos.toShortString());
        batiment.setBuildingLevel(niveau);
        batiment.setRotationMirror(RotationMirror.MIR_R90);
        ecrire(AbstractSchematicProvider.class, "lowerCorner", batiment, pos.offset(-4, -1, -3));
        ecrire(AbstractSchematicProvider.class, "higherCorner", batiment, pos.offset(5, 6, 2));
        if (bloc != ModBlocks.blockHutBarracksTower)
        {
            ChunkDataHelper.claimBuildingChunks(colony, true, pos, batiment.getClaimRadius(niveau), batiment.getCorners());
        }
        return batiment;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }
}
