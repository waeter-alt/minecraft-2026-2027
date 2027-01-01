package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAssignsCitizen;
import com.minecolonies.api.colony.buildings.registry.IBuildingDataManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingCrusher;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionSite;
import fr.kodistan.interregne.deplacement.ArretNet;
import fr.kodistan.interregne.deplacement.CaptureBatiment;
import fr.kodistan.interregne.deplacement.DeplacementsData;
import fr.kodistan.interregne.deplacement.Journal;
import fr.kodistan.interregne.deplacement.LecteurRegion;
import fr.kodistan.interregne.deplacement.RetraitJournal;
import fr.kodistan.interregne.deplacement.Retenue;
import fr.kodistan.interregne.deplacement.Deplacement;
import fr.kodistan.interregne.deplacement.DeplacementDemandePayload;
import fr.kodistan.interregne.deplacement.DeplacementNetwork;
import fr.kodistan.interregne.deplacement.DeplacementRegles;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.DepotDecor;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Le vrai déroulé d'un déplacement, règles et réseau compris, sur les bâtiments qui ont le plus à perdre. L'enregistrement et
 * l'arrêt du serveur sont remplacés, sauf dans {@link #leVraiJournal} ; les arrêts brutaux sont dans
 * {@code dev/DeplacementCoupureScenario}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeplacementDerouleTests
{
    static final String PACK = "Medieval Spruce";
    static final String ORIGINAL = "Minecolonies Original";
    static final String NOTRE = "Couronne Vacante";
    private static final String MAISON = "fundamentals/residence1.blueprint";
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private DeplacementDerouleTests()
    {
    }

    static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le banc

    /** Un terrain plat à soi, une ville dessus, un maire ; deux places, à l'ouest et à l'est. */
    static final class Banc
    {
        /** Demi-côté du terrain, sa profondeur, sa hauteur. */
        static final int R = 56;
        static final int FOND = 34;
        static final int HAUT = 50;
        /** Une mine a besoin de profondeur : loin au-dessus du sol du monde de test. */
        private static final int ALTITUDE = 60;
        private static final int PRET = 60;
        private static final int EST = 25;
        private static final int SUD = 12;

        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos o;
        final List<ServerPlayer> joueurs = new ArrayList<>();
        final List<ICitizenData> gens = new ArrayList<>();
        ServerPlayer maire;
        IColony ville;
        private boolean ferme;

        Banc(final GameTestHelper helper)
        {
            StructurePacks.waitUntilFinishedLoading();
            this.helper = helper;
            this.level = helper.getLevel();
            this.o = helper.absolutePos(BlockPos.ZERO).above(ALTITUDE);
            forcer(true);
        }

        /** Une étape, ce nombre de ticks après la mise en place des chunks ; un échec ferme le banc. */
        void apres(final long ticks, final Runnable corps)
        {
            helper.runAfterDelay(PRET + ticks, () -> garder(corps));
        }

        void garder(final Runnable corps)
        {
            if (ferme)
            {
                return;
            }
            try
            {
                corps.run();
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Banc du déplacement", e);
                fermer();
                throw e instanceof GameTestAssertException ? e : new GameTestAssertException(e.toString());
            }
        }

        /** Attend une condition, regardée à chaque tick. */
        void quand(final long depuis, final long max, final String attente, final BooleanSupplier vrai, final Runnable corps)
        {
            apres(depuis, () -> guetter(max, () -> attente, vrai, corps));
        }

        private void guetter(final long reste, final Supplier<String> attente, final BooleanSupplier vrai, final Runnable corps)
        {
            if (vrai.getAsBoolean())
            {
                corps.run();
                return;
            }
            check(reste > 0, reste > 0 ? "" : "toujours pas : " + attente.get());
            helper.runAfterDelay(1, () -> garder(() -> guetter(reste - 1, attente, vrai, corps)));
        }

        void ouvrir()
        {
            terrain(-R, R, -R, R);
            maire = joueur("depl_maire");
            final BlockPos hall = o.offset(0, 1, -R + 6);
            poser(hall, ModBlocks.blockHutTownHall, PACK, "fundamentals/townhall1.blueprint");
            ville = IColonyManager.getInstance().createColony(level, hall, maire, "Déroulé", PACK);
            check(ville != null, "la ville n'a pas pu être fondée");
            ville.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(hall), level);
            Tutorial.exempt(ville);
            // Lire la banque d'une ville neuve crée son compte : fait ici, pour comparer deux états qui l'ont tous les deux
            fr.kodistan.interregne.economy.RegionalTreasury.get(level.getServer()).bank(ville);
            BancRoutes.terres(level, ville, 6);
            // Une route laissée ici par un autre test ferait refuser les grands bâtiments
            final RouteRegistry routes = RouteRegistry.get(level.getServer());
            for (int i = 0; i < routes.roadCount(); i++)
            {
                final int[][] cases = routes.standing(i) ? routes.cells(i) : new int[2][0];
                for (int c = 0; c < cases[0].length; c++)
                {
                    if (Math.abs(cases[0][c] - o.getX()) <= R + 16 && Math.abs(cases[1][c] - o.getZ()) <= R + 16)
                    {
                        routes.erase(i);
                        break;
                    }
                }
            }
        }

        /** Un bâtiment enlevé par le test laisse ses lignes dans les tables du mod : le suivant arrive à la même place. */
        private void oublier()
        {
            for (final String nom : List.of("COMPOST", "LEFTOVER", "CARRIED", "LAST_COMPOST", "CARE", "CURED", "FED"))
            {
                oublier(RemappeurTemoin.table(fr.kodistan.interregne.production.ServiceHuts.class, nom, null));
            }
            for (final String nom : List.of("HEAT", "MESH_LIFE", "MESH_GONE_SINCE"))
            {
                oublier(RemappeurTemoin.table(fr.kodistan.interregne.production.Workshops.class, nom, null));
            }
            oublier(RemappeurTemoin.table(fr.kodistan.interregne.mines.MinesData.class, "huts", fr.kodistan.interregne.mines.MinesData.of(level.getServer())));
            oublier(RemappeurTemoin.table(fr.kodistan.interregne.production.ArtisanRecipes.class, "SYNCED", null));
            oublier(RemappeurTemoin.table(fr.kodistan.interregne.colony.FarmChoice.class, "PENDING_CROP", null));
            oublier(RemappeurTemoin.cultures(level));
            final var champs = fr.kodistan.interregne.production.FarmFieldsData.get(level);
            oublier(RemappeurTemoin.table(champs.getClass(), "cellsOfHut", champs));
            oublier(RemappeurTemoin.table(champs.getClass(), "hutOfCell", champs));
        }

        private void oublier(final Map<Object, Object> table)
        {
            table.keySet().removeIf(cle -> {
                if (cle instanceof BlockPos p)
                {
                    return zone().contains(p.getCenter());
                }
                final java.util.regex.Matcher m = java.util.regex.Pattern.compile(".*[:|](-?\\d+)(#\\d+)?").matcher(String.valueOf(cle));
                return m.matches() && zone().contains(BlockPos.of(Long.parseLong(m.group(1))).getCenter());
            });
        }

        ServerPlayer joueur(final String nom)
        {
            final ServerPlayer j = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
            joueurs.add(j);
            j.teleportTo(level, o.getX() - R + 1.5, o.getY() + 1, o.getZ() + R - 0.5, 0, 0);
            return j;
        }

        private void terrain(final int x0, final int x1, final int z0, final int z1)
        {
            final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int dx = x0; dx <= x1; dx++)
            {
                for (int dz = z0; dz <= z1; dz++)
                {
                    for (int y = -FOND; y <= HAUT; y++)
                    {
                        final BlockState s = (y > 0 ? Blocks.AIR : y == 0 ? Blocks.GRASS_BLOCK : y >= -3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState();
                        if (level.getBlockState(p.set(o.getX() + dx, o.getY() + y, o.getZ() + dz)) != s)
                        {
                            level.removeBlockEntity(p);
                            level.setBlock(p, s, DRAPEAUX);
                        }
                    }
                }
            }
        }

        AABB zone()
        {
            return new AABB(o.getX() - R - 8, o.getY() - FOND - 40, o.getZ() - R - 8, o.getX() + R + 9, o.getY() + HAUT, o.getZ() + R + 9);
        }

        private void forcer(final boolean oui)
        {
            // Un chunk de plus : le déplacement attend aussi les abords
            for (int x = o.getX() - R - 32 >> 4; x <= o.getX() + R + 32 >> 4; x++)
            {
                for (int z = o.getZ() - R - 32 >> 4; z <= o.getZ() + R + 32 >> 4; z++)
                {
                    level.setChunkForced(x, z, oui);
                }
            }
        }

        /** Enlève les bâtiments et leurs gens, et remet le terrain ; la ville reste. */
        void nettoyer()
        {
            gens.forEach(g -> {
                g.getEntity().ifPresent(Entity::discard);
                ville.getCitizenManager().removeCivilian(g);
            });
            gens.clear();
            for (final IBuilding b : List.copyOf(ville.getBuildingManager().getBuildings().values()))
            {
                if (b != ville.getBuildingManager().getTownHall())
                {
                    // Seul, removeBuilding garde ses terres (en jeu, c'est la destruction qui les rend) : le type suivant les trouverait sous lui
                    ChunkDataHelper.claimBuildingChunks((Colony) ville, false, b.getPosition(), b.getClaimRadius(b.getBuildingLevel()), b.getCorners());
                    ville.getBuildingManager().removeBuilding(b, Set.of());
                }
            }
            ville.getBuildingManager().getBuildingExtensions(e -> true).forEach(e -> ville.getBuildingManager().removeBuildingExtension(x -> x == e));
            entites().forEach(Entity::discard);
            terrain(-R, R, -R + 20, R);
            oublier();
            entites().forEach(Entity::discard);
        }

        List<Entity> entites()
        {
            return level.getEntities((Entity) null, zone(), e -> !(e instanceof ServerPlayer));
        }

        void fermer()
        {
            if (ferme)
            {
                return;
            }
            ferme = true;
            Deplacement.vraisOutils();
            if (ville != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            List.copyOf(joueurs).forEach(ArenaSessionTests::leave);
            entites().forEach(Entity::discard);
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-R, -FOND, -R), o.offset(R, HAUT, R)))
            {
                if (!level.getBlockState(p).isAir())
                {
                    level.removeBlockEntity(p);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
            }
            entites().forEach(Entity::discard);
            forcer(false);
        }

        Blueprint plan(final String pack, final String chemin)
        {
            final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
            check(plan != null, "plan introuvable : " + pack + " / " + chemin);
            return plan;
        }

        private void poser(final BlockPos pos, final Block bloc, final String pack, final String chemin)
        {
            poserHutte(level, pos, bloc, pack, chemin);
        }

        /** Bâti par le vrai chantier, à la place de l'ouest. */
        IBuilding batir(final Block bloc, final String pack, final String chemin, final int niveau)
        {
            final Blueprint plan = plan(pack, chemin);
            final BlockPos off = plan.getPrimaryBlockOffset();
            final BlockPos pos = new BlockPos(o.getX() - EST - plan.getSizeX() / 2 + off.getX(), o.getY() + AncreSol.decalage(plan),
              o.getZ() + SUD - plan.getSizeZ() / 2 + off.getZ());
            return construire(level, ville, pos, bloc, pack, chemin, niveau, zone());
        }

        /** Une hutte qui tient en un bloc. */
        IBuilding hutteSeule(final Block bloc)
        {
            final BlockPos pos = o.offset(-EST, 1, SUD);
            poser(pos, bloc, PACK, "");
            return enregistrer(level, ville, pos);
        }

        /** Une hutte de plus dans un bâtiment, qui dépend de lui comme la tour d'une caserne. */
        IBuilding annexe(final IBuilding parent, final Block bloc)
        {
            final BlockPos pos = libre(parent);
            poser(pos, bloc, parent.getStructurePack(), "");
            final IBuilding b = enregistrer(level, ville, pos);
            b.setParent(parent.getPosition());
            check(CaptureBatiment.ensemble(b).size() == 2, "mise en place : l'annexe n'est pas liée");
            return b;
        }

        /** Où mettre l'ancre pour que le bâtiment tourné soit centré sur la place de l'est. */
        BlockPos placeEst(final IBuilding b, final Rotation tour)
        {
            return place(b, tour, EST);
        }

        BlockPos place(final IBuilding b, final Rotation tour, final int dx)
        {
            final BoundingBox la = new Transformation(b.getPosition(), b.getPosition(), tour, CaptureBatiment.emprise(level, CaptureBatiment.ensemble(b))).empriseArrivee();
            return b.getPosition().offset(o.getX() + dx - (la.minX() + la.maxX()) / 2, 0, o.getZ() + SUD - (la.minZ() + la.maxZ()) / 2);
        }

        /** Un habitant par logement et par métier, présent dans le bâtiment. */
        int habiter(final List<IBuilding> famille)
        {
            int n = 0;
            for (final IBuilding b : famille)
            {
                for (final IAssignsCitizen module : b.getModulesByType(IAssignsCitizen.class))
                {
                    if (module.isFull())
                    {
                        continue;
                    }
                    final ICitizenData g = ville.getCitizenManager().createAndRegisterCivilianData();
                    ville.getCitizenManager().spawnOrCreateCivilian(g, level, libre(b), true);
                    gens.add(g);
                    if (module.assignCitizen(g))
                    {
                        n++;
                    }
                }
            }
            return n;
        }

        /** Une case où tenir debout dans le bâtiment, sinon devant l'hôtel de ville. */
        BlockPos libre(final IBuilding b)
        {
            final BoundingBox e = CaptureBatiment.emprise(level, List.of(b));
            for (int y = b.getPosition().getY(); y <= Math.min(e.maxY(), b.getPosition().getY() + 4); y++)
            {
                for (int x = e.minX() + 1; x < e.maxX(); x++)
                {
                    for (int z = e.minZ() + 1; z < e.maxZ(); z++)
                    {
                        final BlockPos p = new BlockPos(x, y, z);
                        if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                              && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP))
                        {
                            return p;
                        }
                    }
                }
            }
            return ville.getCenter().south(12);
        }

        /** Un objet reconnaissable dans chaque coffre, chaque casier et chaque hutte. */
        int marquer(final List<IBuilding> famille, final String nom)
        {
            int n = 0;
            final BoundingBox e = CaptureBatiment.emprise(level, famille);
            for (final BlockPos p : BlockPos.betweenClosed(e.minX(), e.minY(), e.minZ(), e.maxX(), e.maxY(), e.maxZ()))
            {
                final ItemStack marque = new ItemStack(Items.PAPER, 1 + n % 60);
                marque.set(DataComponents.CUSTOM_NAME, Component.literal(nom + " " + n));
                if (level.getBlockEntity(p) instanceof AbstractTileEntityRack casier)
                {
                    final int slot = 3 + n % 20;
                    casier.getInventory().setStackInSlot(slot, marque);
                    n++;
                }
                else if (level.getBlockEntity(p) instanceof Container coffre && coffre.getContainerSize() >= 27)
                {
                    coffre.setItem(n % 27, marque);
                    n++;
                }
            }
            return n;
        }

        /** Par le vrai déroulé, sans l'écriture sur le disque ; un arrêt net devient un échec du test. */
        Deplacement.Resultat demander(final IBuilding b, final BlockPos vers, final Rotation tour, final boolean averti)
        {
            sansDisque();
            try
            {
                return Deplacement.executer(level, maire, ville, b, vers, tour, averti);
            }
            finally
            {
                Deplacement.vraisOutils();
            }
        }

        void sansDisque()
        {
            Deplacement.outils(false, ARRET_DIT, etape -> { });
        }

        void accorde(final Deplacement.Resultat r)
        {
            check(r.issue() == DeplacementRegles.Issue.ACCORD, "déplacement refusé : " + r.issue() + " « " + r.raison().getString() + " », "
              + r.interieur().stream().limit(5).map(p -> level.getBlockState(p).toString()).toList());
        }

        void deplacer(final IBuilding b, final BlockPos vers, final Rotation tour)
        {
            accorde(demander(b, vers, tour, true));
        }
    }

    private static final ArretNet ARRET_DIT = (raison, cause) -> InterregneMod.LOGGER.error("Le serveur se serait arrêté : {}", raison, cause);

    public static void poserHutte(final ServerLevel level, final BlockPos pos, final Block bloc, final String pack, final String chemin)
    {
        final BlockState etat = bloc.defaultBlockState();
        level.setBlock(pos, etat, Block.UPDATE_ALL);
        bloc.setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("pas d'entité de hutte pour " + bloc);
        }
        hut.setStructurePack(StructurePacks.getStructurePack(pack));
        if (!chemin.isEmpty())
        {
            hut.setBlueprintPath(chemin);
        }
    }

    private static IBuilding enregistrer(final ServerLevel level, final IColony ville, final BlockPos pos)
    {
        IBuilding b = ville.getBuildingManager().getBuilding(pos);
        if (b == null)
        {
            b = ville.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(pos), level);
        }
        check(b != null, "hutte non enregistrée en " + pos.toShortString());
        return b;
    }

    /** Terres de {@code rayon} chunks autour de l'hôtel de ville, et rien d'autre. */
    public static void terres(final ServerLevel level, final IColony ville, final int rayon)
    {
        BancRoutes.terres(level, ville, rayon);
    }

    public static IBuilding construire(final ServerLevel level, final IColony ville, final BlockPos pos, final Block bloc, final String pack, final String chemin, final int niveau,
      final AABB zone)
    {
        poserHutte(level, pos, bloc, pack, chemin);
        final IBuilding b = enregistrer(level, ville, pos);
        b.setStructurePack(pack);
        b.setBlueprintPath(chemin);
        if (niveau > 1)
        {
            b.setBuildingLevel(niveau - 1);
        }
        chantier(level, ville, b, chemin, niveau, zone);
        return b;
    }

    /** Le vrai chantier, fini d'un coup. */
    private static void chantier(final ServerLevel level, final IColony ville, final IBuilding b, final String chemin, final int niveau, final AABB zone)
    {
        final Blueprint plan = StructurePacks.getBlueprint(b.getStructurePack(), chemin, true, level.registryAccess());
        check(plan != null, "plan introuvable : " + chemin);
        plan.setRotationMirror(b.getRotationMirror(), level);
        final ConstructionSite site = new ConstructionSite(level, ville, WorkOrderBuilding.create(niveau > 1 ? WorkOrderType.UPGRADE : WorkOrderType.BUILD, b), b, plan, null);
        site.start();
        site.finishNow();
        if (b.getBuildingLevel() != niveau)
        {
            b.setBuildingLevel(niveau);
        }
        level.getEntities((Entity) null, zone, e -> e instanceof ItemEntity || e instanceof ExperienceOrb).forEach(Entity::discard);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Comparer

    /** Les blocs et les contenus d'un bâtiment, relevés à la main : la vérification du déplacement ne se juge pas elle-même. */
    record Etat(Map<BlockPos, BlockState> blocs, Map<BlockPos, List<ItemStack>> contenus, Map<UUID, String> entites)
    {
        static Etat lire(final Banc banc, final List<IBuilding> famille, final Transformation t)
        {
            final Map<BlockPos, BlockState> blocs = new HashMap<>();
            final Map<BlockPos, List<ItemStack>> contenus = new HashMap<>();
            for (final BlockPos p : CaptureBatiment.lire(banc.level, famille, t).prises())
            {
                blocs.put(p, banc.level.getBlockState(p));
                final List<ItemStack> contenu = contenu(banc.level, p);
                if (!contenu.isEmpty())
                {
                    contenus.put(p, contenu);
                }
            }
            final Map<UUID, String> entites = new HashMap<>();
            banc.level.getEntities((Entity) null, AABB.of(t.emprise()), e -> true).stream().filter(e -> !create(e)).forEach(e -> entites.put(e.getUUID(), e.toString()));
            return new Etat(blocs, contenus, entites);
        }

        private static boolean create(final Entity e)
        {
            return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("create");
        }

        private static List<ItemStack> contenu(final ServerLevel level, final BlockPos p)
        {
            final BlockEntity be = level.getBlockEntity(p);
            final List<ItemStack> piles = new ArrayList<>();
            if (be instanceof AbstractTileEntityRack casier)
            {
                final IItemHandler h = casier.getInventory();
                for (int i = 0; i < h.getSlots(); i++)
                {
                    piles.add(h.getStackInSlot(i).copy());
                }
            }
            else if (be instanceof Container c)
            {
                for (int i = 0; i < c.getContainerSize(); i++)
                {
                    piles.add(c.getItem(i).copy());
                }
            }
            return piles;
        }

        void comparer(final Banc banc, final Transformation t)
        {
            final List<String> faux = new ArrayList<>();
            blocs.forEach((p, s) -> {
                final BlockState vu = banc.level.getBlockState(t.deplacer(p));
                if (!vu.is(s.getBlock()))
                {
                    faux.add(p.toShortString() + " " + s + " devenu " + vu);
                }
            });
            contenus.forEach((p, piles) -> {
                final List<ItemStack> vues = contenu(banc.level, t.deplacer(p));
                for (int i = 0; i < piles.size(); i++)
                {
                    if (i >= vues.size() || !ItemStack.matches(piles.get(i), vues.get(i)))
                    {
                        faux.add("coffre " + p.toShortString() + " case " + i + " : " + piles.get(i) + " devenu " + (i < vues.size() ? vues.get(i) : "rien"));
                    }
                }
            });
            entites.forEach((id, nom) -> {
                final Entity e = banc.level.getEntity(id);
                if (e == null || !e.isAlive())
                {
                    faux.add("disparu : " + nom);
                }
            });
            check(faux.isEmpty(), faux.size() + " différences de contenu : " + faux.stream().limit(6).toList());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Types représentatifs

    private record Type(String nom, Block bloc, String pack, String chemin, int niveau)
    {
    }

    /** Quatre rotations, un bloc de décalage, un tour sur place et retour : à la fin, tout est exactement comme au départ. */
    @GameTest(template = "empty", batch = "depl_deroule_tours", timeoutTicks = 4000)
    public static void toursDecalageEtRetour(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final List<Type> types = List.of(
          new Type("habitation", ModBlocks.blockHutHome, PACK, MAISON, 1),
          new Type("entrepôt", ModBlocks.blockHutWareHouse, PACK, "craftsmanship/storage/warehouse1.blueprint", 1),
          new Type("ferme", ModBlocks.blockHutFarmer, PACK, "", 1),
          new Type("caserne", ModBlocks.blockHutBarracks, PACK, "military/barracks1.blueprint", 1),
          new Type("enchanteur", ModBlocks.blockHutEnchanter, PACK, "mystic/enchanter1.blueprint", 1),
          new Type("mine", ModBlocks.blockHutMiner, PACK, "fundamentals/miner1.blueprint", 1),
          new Type("carrière", ModBlocks.blockSimpleQuarry, ORIGINAL, "infrastructure/mineshafts/simplequarry1.blueprint", 1),
          new Type("Dépôt", Crates.DEPOT.get(), NOTRE, "regions/depot3.blueprint", 3),
          new Type("mine à couronnes", null, NOTRE, "mine/mine2.blueprint", 2),
          new Type("boîte postale", ModBlocks.blockPostBox, PACK, null, 0));
        final Map<String, DeplacementTypesTests.Plan> plans = new HashMap<>();
        final List<String> rates = new ArrayList<>();
        final List<String> bilan = new ArrayList<>();
        banc.apres(0, () -> {
            banc.ouvrir();
            plans.putAll(DeplacementTypesTests.plans(banc));
        });
        for (int i = 0; i < types.size(); i++)
        {
            final Type type = types.get(i);
            banc.apres(1 + i, () -> {
                final long debut = System.nanoTime();
                try
                {
                    tours(banc, type, plans);
                    bilan.add(type.nom() + " " + (System.nanoTime() - debut) / 1_000_000 + " ms");
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("[deplacement tours] {}", type.nom(), e);
                    rates.add(type.nom() + " : " + (e.getCause() == null ? e.getMessage() : e.getMessage() + ", " + e.getCause().getMessage()));
                }
                banc.nettoyer();
            });
        }
        banc.apres(1 + types.size(), () -> {
            InterregneMod.LOGGER.info("[deplacement tours] {} réussis : {}", bilan.size(), bilan);
            check(rates.isEmpty(), rates.size() + " types ratés : " + rates);
            banc.fermer();
            helper.succeed();
        });
    }

    private static void tours(final Banc banc, final Type type, final Map<String, DeplacementTypesTests.Plan> plans)
    {
        final Block bloc = type.bloc() != null ? type.bloc() : (Block) fr.kodistan.interregne.economy.mine.MineCouronnes.ENTRY.get().getBuildingBlock();
        final IBuilding b = type.chemin() == null ? banc.hutteSeule(bloc)
                              : banc.batir(bloc, type.pack(), type.chemin().isEmpty() ? plans.get("farmer").chemin() : type.chemin(), type.niveau());
        final List<IBuilding> famille = CaptureBatiment.ensemble(b);
        if (b instanceof BuildingDepotRegional depot)
        {
            DepotDecor.refresh(banc.level, depot);
        }
        banc.habiter(famille);
        banc.marquer(famille, type.nom());
        final Colony colony = (Colony) banc.ville;
        final BlockPos depart = b.getPosition();
        final Transformation surPlace = new Transformation(famille.getFirst().getPosition(), famille.getFirst().getPosition(), Rotation.NONE, CaptureBatiment.emprise(banc.level, famille));
        final Etat debut = Etat.lire(banc, famille, surPlace);
        DeplacementTypesTests.calculer(colony);
        final CompoundTag villeAvant = colony.getColonyTag().copy();
        final Map<String, String> cartes = RemappeurTemoin.cartes(banc.level);

        DeplacementTypesTests.deplacerEtComparer(banc, b, banc.placeEst(b, Rotation.CLOCKWISE_90), Rotation.CLOCKWISE_90);
        DeplacementTypesTests.deplacerEtComparer(banc, b, b.getPosition().east(), Rotation.NONE);
        DeplacementTypesTests.deplacerEtComparer(banc, b, banc.place(b, Rotation.CLOCKWISE_180, -Banc.EST), Rotation.CLOCKWISE_180);
        DeplacementTypesTests.deplacerEtComparer(banc, b, b.getPosition(), Rotation.CLOCKWISE_90);
        DeplacementTypesTests.deplacerEtComparer(banc, b, banc.placeEst(b, Rotation.COUNTERCLOCKWISE_90), Rotation.COUNTERCLOCKWISE_90);
        // 90 + 180 + 90 - 90 : il reste un quart de tour à faire pour revenir au sens de départ
        DeplacementTypesTests.deplacerEtComparer(banc, b, depart, Rotation.CLOCKWISE_90);

        debut.comparer(banc, surPlace);
        final List<String> ecarts = RemappeurTemoin.comparer(villeAvant, colony.getColonyTag());
        check(ecarts.isEmpty(), "au retour, " + ecarts.size() + " écart(s) avec le départ : " + ecarts.stream().limit(6).toList());
        check(cartes.equals(RemappeurTemoin.cartes(banc.level)), "les données du mod ont changé après un aller-retour");
        relire(banc, colony);
    }

    /** Chaque bâtiment relu depuis ce qui serait enregistré est à la même place, avec les mêmes coffres. */
    private static void relire(final Banc banc, final Colony colony)
    {
        // La ville entière ne se recharge que sur un vrai serveur (annuaire des joueurs) : le scénario de coupure le fait
        colony.getBuildingManager().getBuildings().forEach((pos, b) -> {
            final IBuilding relu = IBuildingDataManager.getInstance().createFrom(colony, b.serializeNBT(banc.level.registryAccess()), banc.level.registryAccess());
            check(relu != null && relu.getPosition().equals(pos) && relu.getBuildingLevel() == b.getBuildingLevel()
                    && Set.copyOf(relu.getContainers()).equals(Set.copyOf(b.getContainers())) && relu.getRotationMirror() == b.getRotationMirror(),
              "relu autrement : " + b.getBuildingDisplayName());
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // La vie après le déplacement

    /** Une forge attend du fer, l'entrepôt part : la livraison arrive quand même, le forgeron travaille, et l'entrepôt monte de niveau. */
    @GameTest(template = "empty", batch = "depl_deroule_vie", timeoutTicks = 6000)
    public static void livraisonTravailEtAmelioration(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final IBuilding[] b = new IBuilding[2];
        final IToken<?>[] jeton = new IToken<?>[1];
        banc.apres(0, () -> {
            banc.ouvrir();
            final Blueprint plan = banc.plan(PACK, "craftsmanship/metallurgy/blacksmith1.blueprint");
            // Au sud, hors des deux places de l'entrepôt
            b[0] = construire(banc.level, banc.ville, banc.o.offset(0, AncreSol.decalage(plan), Banc.R - 14), ModBlocks.blockHutBlacksmith, PACK,
              "craftsmanship/metallurgy/blacksmith1.blueprint", 1, banc.zone());
            b[1] = banc.batir(ModBlocks.blockHutWareHouse, PACK, "craftsmanship/storage/warehouse1.blueprint", 1);
            banc.maire.teleportTo(banc.level, banc.o.getX() + 0.5, banc.o.getY() + 1, banc.o.getZ() - 20, 0, 0);
            banc.habiter(b[0].getModulesByType(IAssignsCitizen.class).isEmpty() ? List.of() : List.of(b[0]));
            check(!banc.gens.isEmpty(), "mise en place : aucun forgeron");
            final AbstractTileEntityRack casier = b[1].getContainers().stream().map(banc.level::getBlockEntity).filter(AbstractTileEntityRack.class::isInstance)
              .map(AbstractTileEntityRack.class::cast).findFirst().orElseThrow();
            casier.getInventory().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 16));
        });
        banc.apres(40, () -> {
            jeton[0] = b[0].createRequest(new Stack(new ItemStack(Items.GOLD_INGOT, 9)), true);
            final IRequest<?> demande = banc.ville.getRequestManager().getRequestForToken(jeton[0]);
            check(demande != null, "mise en place : aucune demande");
            banc.deplacer(b[1], banc.place(b[1], Rotation.CLOCKWISE_90, Banc.EST), Rotation.CLOCKWISE_90);
            check(banc.ville.getRequestManager().getRequestForToken(jeton[0]) == demande, "la demande a perdu son jeton");
            check(combien(b[0], Items.GOLD_INGOT) == 0, "mise en place : livrée avant le déplacement");
        });
        banc.quand(41, 3000, "la livraison", () -> combien(b[0], Items.GOLD_INGOT) >= 9, () -> {
            check(combien(b[0], Items.GOLD_INGOT) == 9 && combien(b[1], Items.GOLD_INGOT) == 7, "or : " + combien(b[0], Items.GOLD_INGOT) + " à la forge, "
              + combien(b[1], Items.GOLD_INGOT) + " à l'entrepôt, 16 au départ");
            final IRequest<?> demande = banc.ville.getRequestManager().getRequestForToken(jeton[0]);
            check(demande == null || demande.getState() == RequestState.COMPLETED || demande.getState() == RequestState.RECEIVED || demande.getState() == RequestState.OVERRULED
                    || demande.getState() == RequestState.RESOLVED || demande.getState() == RequestState.FOLLOWUP_IN_PROGRESS || demande.getState() == RequestState.FINALIZING,
              "la demande est restée " + demande);
            // La forge à son tour, avec son forgeron
            banc.deplacer(b[0], b[0].getPosition().offset(-2, 0, 0), Rotation.CLOCKWISE_180);
            final AbstractEntityCitizen forgeron = banc.gens.getFirst().getEntity().orElseThrow();
            forgeron.moveTo(banc.o.getX() + 0.5, banc.o.getY() + 1, banc.o.getZ() + 0.5);
            banc.level.setDayTime(1000);
            banc.guetter(2500, () -> "le forgeron au travail dans sa forge déplacée, en " + b[0].getPosition().toShortString() + " : " + forgeron.blockPosition().toShortString()
              + ", " + etat(forgeron) + ", lieu de travail " + forgeron.getCitizenData().getWorkBuilding(), () -> auTravail(banc, b[0], forgeron), () -> {
                chantier(banc.level, banc.ville, b[1], "craftsmanship/storage/warehouse2.blueprint", 2, banc.zone());
                // Le forgeron sans commande a pu rendre l'or à l'entrepôt : seul le total compte
                check(b[1].getBuildingLevel() == 2 && or(b, forgeron) == 16, "l'entrepôt amélioré : niveau " + b[1].getBuildingLevel() + ", " + or(b, forgeron) + " lingots en tout");
                // Le plan du niveau 2 laisse en place quatre barrières du niveau 1 : elles ne sont pas au joueur
                final var annonces = fr.kodistan.interregne.deplacement.BlocsDuJoueur.chercher(banc.level, List.of(b[1]));
                check(annonces.isEmpty(), "blocs annoncés à tort après une amélioration : " + annonces);
                banc.deplacer(b[1], banc.place(b[1], Rotation.NONE, -Banc.EST), Rotation.NONE);
                check(or(b, forgeron) == 16, "amélioré puis déplacé : " + or(b, forgeron) + " lingots en tout");
                banc.fermer();
                helper.succeed();
            });
        });
    }

    private static boolean auTravail(final Banc banc, final IBuilding b, final AbstractEntityCitizen ouvrier)
    {
        final BoundingBox e = CaptureBatiment.emprise(banc.level, List.of(b));
        return ouvrier.isAlive() && ouvrier.getCitizenData().getWorkBuilding() == b && AABB.of(e).inflate(2).contains(ouvrier.position())
                 && etat(ouvrier) instanceof AIWorkerState etat && etat != AIWorkerState.IDLE && etat != AIWorkerState.INIT;
    }

    /** Ce que fait l'ouvrier ; un artisan sans commande reste à son poste en START_WORKING. */
    private static Object etat(final AbstractEntityCitizen ouvrier)
    {
        return ouvrier.getCitizenData().getJob() != null && ouvrier.getCitizenData().getJob().getWorkerAI() instanceof com.minecolonies.core.entity.ai.workers.AbstractAISkeleton<?> ia
                 ? ia.getState() : null;
    }

    private static int or(final IBuilding[] batiments, final AbstractEntityCitizen ouvrier)
    {
        return combien(batiments[0], Items.GOLD_INGOT) + combien(batiments[1], Items.GOLD_INGOT)
                 + com.minecolonies.api.util.InventoryUtils.getItemCountInItemHandler(ouvrier.getInventoryCitizen(), pile -> pile.is(Items.GOLD_INGOT));
    }

    private static int combien(final IBuilding b, final net.minecraft.world.item.Item objet)
    {
        int n = 0;
        final IItemHandler h = b.getItemHandlerCap();
        for (int i = 0; h != null && i < h.getSlots(); i++)
        {
            n += h.getStackInSlot(i).is(objet) ? h.getStackInSlot(i).getCount() : 0;
        }
        return n;
    }

    /** La mine part, puis le mineur creuse vraiment, sous la nouvelle place et nulle part ailleurs. */
    @GameTest(template = "empty", batch = "depl_deroule_mineur", timeoutTicks = 9000)
    public static void leMineurCreuseSousLaNouvellePlace(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final BuildingMiner[] mine = new BuildingMiner[1];
        final int[] pleins = new int[2];
        final BoundingBox[] ancienne = new BoundingBox[1];
        banc.apres(0, () -> {
            banc.ouvrir();
            mine[0] = (BuildingMiner) banc.batir(ModBlocks.blockHutMiner, PACK, "fundamentals/miner3.blueprint", 3);
            banc.maire.teleportTo(banc.level, banc.o.getX() + 0.5, banc.o.getY() + 1, banc.o.getZ() - 20, 0, 0);
            final ICitizenData mineur = banc.ville.getCitizenManager().createAndRegisterCivilianData();
            banc.ville.getCitizenManager().spawnOrCreateCivilian(mineur, banc.level, banc.libre(mine[0]), true);
            banc.gens.add(mineur);
            check(mine[0].getModule(BuildingModules.MINER_WORK).assignCitizen(mineur), "mise en place : pas de mineur");
            final AbstractTileEntityRack casier = mine[0].getContainers().stream().map(banc.level::getBlockEntity).filter(AbstractTileEntityRack.class::isInstance)
              .map(AbstractTileEntityRack.class::cast).findFirst().orElseThrow();
            for (int i = 0; i < 4; i++)
            {
                casier.getInventory().setStackInSlot(i, new ItemStack(List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE, Items.LADDER).get(i), i == 3 ? 64 : 1));
            }
            casier.getInventory().setStackInSlot(4, new ItemStack(Items.COBBLESTONE, 64));
            casier.getInventory().setStackInSlot(5, new ItemStack(Items.TORCH, 64));
            banc.level.setDayTime(1000);
        });
        banc.apres(40, () -> {
            ancienne[0] = CaptureBatiment.emprise(banc.level, List.of(mine[0]));
            banc.deplacer(mine[0], banc.placeEst(mine[0], Rotation.CLOCKWISE_90), Rotation.CLOCKWISE_90);
            pleins[0] = pleins(banc, CaptureBatiment.emprise(banc.level, List.of(mine[0])));
            pleins[1] = pleins(banc, ancienne[0]);
        });
        banc.quand(41, 8000, "un bloc creusé sous la mine", () -> pleins(banc, CaptureBatiment.emprise(banc.level, List.of(mine[0]))) <= pleins[0] - 3, () -> {
            check(pleins(banc, ancienne[0]) == pleins[1], "le mineur a creusé sous l'ancienne place");
            banc.fermer();
            helper.succeed();
        });
    }

    /** Ce qui est plein sous cette emprise. */
    private static int pleins(final Banc banc, final BoundingBox e)
    {
        int n = 0;
        for (final BlockPos p : BlockPos.betweenClosed(e.minX(), banc.o.getY() - Banc.FOND, e.minZ(), e.maxX(), e.minY() - 1, e.maxZ()))
        {
            n += Terrain.natural(banc.level.getBlockState(p)) ? 1 : 0;
        }
        return n;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Les autres joueurs, la gratuité

    @GameTest(template = "empty", batch = "depl_deroule_coffre", timeoutTicks = 400)
    public static void coffreOuvertParUnAutreJoueur(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        banc.apres(0, () -> {
            banc.ouvrir();
            final IBuilding maison = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            final BlockPos place = banc.libre(maison);
            banc.level.setBlock(place, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            ((Container) banc.level.getBlockEntity(place)).setItem(0, new ItemStack(Items.DIAMOND, 20));
            ((Container) banc.level.getBlockEntity(place)).setItem(1, new ItemStack(Items.EMERALD, 5));
            final ServerPlayer voisin = banc.joueur("depl_voisin");
            voisin.teleportTo(banc.level, place.getX() + 0.5, place.getY() + 1, place.getZ() + 0.5, 0, 0);
            voisin.openMenu((MenuProvider) banc.level.getBlockEntity(place));
            final AbstractContainerMenu menu = voisin.containerMenu;
            check(menu != voisin.inventoryMenu, "mise en place : le coffre ne s'ouvre pas");
            menu.clicked(0, 0, ClickType.PICKUP, voisin);
            check(menu.getCarried().getCount() == 20, "mise en place : rien au curseur");

            final Rotation tour = Rotation.CLOCKWISE_90;
            final Transformation t = new Transformation(maison.getPosition(), banc.placeEst(maison, tour), tour, CaptureBatiment.emprise(banc.level, List.of(maison)));
            banc.deplacer(maison, t.nouvelleAncre(), tour);

            check(voisin.containerMenu == voisin.inventoryMenu && menu.getCarried().isEmpty(), "le coffre est resté ouvert");
            check(voisin.getInventory().countItem(Items.DIAMOND) == 20, "au curseur : 20 diamants, rendus : " + voisin.getInventory().countItem(Items.DIAMOND));
            // Ce qu'un client triché enverrait encore
            menu.clicked(1, 0, ClickType.QUICK_MOVE, voisin);
            menu.clicked(0, 0, ClickType.PICKUP, voisin);
            final Container coffre = (Container) banc.level.getBlockEntity(t.deplacer(place));
            check(coffre != null && coffre.countItem(Items.EMERALD) == 5 && coffre.countItem(Items.DIAMOND) == 0, "le coffre déplacé a changé");
            banc.fermer();
            helper.succeed();
        });
    }

    /** Toutes les données enregistrées du mod et la ville, avant et après vingt déplacements : seul le journal des déplacements change. */
    @GameTest(template = "empty", batch = "depl_deroule_gratuit", timeoutTicks = 400)
    public static void vingtDeplacementsNeCoutentNiNeDonnentRien(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        banc.apres(0, () -> {
            banc.ouvrir();
            // Un quota du jour, à moitié entamé : le rendre à chaque déplacement donnerait du gravier sans fin
            final DeplacementTypesTests.Plan concasseur = DeplacementTypesTests.plans(banc).get("crusher");
            final IBuilding maison = banc.batir(ModBlocks.blockHutCrusher, concasseur.pack(), concasseur.chemin(), 1);
            banc.habiter(List.of(maison));
            banc.marquer(List.of(maison), "gratuit");
            ((BuildingCrusher) maison).setCurrentDailyQuantity(5);
            maison.markDirty();
            final BlockPos depart = maison.getPosition();
            ((Colony) banc.ville).markDirty();
            final Map<String, String> avant = donnees(banc);
            final int xp = banc.maire.totalExperience;
            final String sac = banc.maire.getInventory().save(new net.minecraft.nbt.ListTag()).toString();
            final BlockPos est = banc.place(maison, Rotation.NONE, Banc.EST);
            for (int i = 0; i < 20; i++)
            {
                banc.deplacer(maison, i % 2 == 0 ? est : depart, Rotation.NONE);
            }
            ((Colony) banc.ville).markDirty();
            final Map<String, String> apres = donnees(banc);
            final List<String> changes = new ArrayList<>();
            avant.forEach((nom, texte) -> {
                if (!texte.equals(apres.get(nom)))
                {
                    changes.add(nom + difference(texte, String.valueOf(apres.get(nom))));
                }
            });
            check(changes.isEmpty(), "données changées par vingt déplacements : " + changes);
            check(banc.maire.totalExperience == xp && banc.maire.getInventory().save(new net.minecraft.nbt.ListTag()).toString().equals(sac), "le maire a gagné quelque chose");
            banc.fermer();
            helper.succeed();
        });
    }

    private static String difference(final String a, final String b)
    {
        int i = 0;
        while (i < Math.min(a.length(), b.length()) && a.charAt(i) == b.charAt(i))
        {
            i++;
        }
        final int de = Math.max(0, i - 80);
        return " : « " + a.substring(de, Math.min(a.length(), i + 60)) + " » devenu « " + b.substring(Math.min(de, b.length()), Math.min(b.length(), i + 60)) + " »";
    }

    private static Map<String, String> donnees(final Banc banc)
    {
        final Map<String, SavedData> cache = ObfuscationReflectionHelper.getPrivateValue(DimensionDataStorage.class, banc.level.getServer().overworld().getDataStorage(), "cache");
        final Map<String, String> out = new TreeMap<>();
        cache.forEach((nom, donnee) -> {
            if (donnee != null && nom.startsWith("interregne") && !nom.equals("interregne_deplacements"))
            {
                out.put(nom, canonique(donnee.save(new CompoundTag(), banc.level.registryAccess())));
            }
        });
        final CompoundTag ville = ((Colony) banc.ville).getColonyTag().copy();
        ville.remove("event_desc_manager");
        ville.remove("interregne_deplacement");   // le numéro du dernier déplacement : il doit changer
        out.put("ville", canonique(ville));
        return out;
    }

    /** L'ordre d'une liste sortie d'une table dépend des positions, pas de son contenu. */
    private static String canonique(final net.minecraft.nbt.Tag tag)
    {
        if (tag instanceof CompoundTag c)
        {
            final Map<String, String> champs = new TreeMap<>();
            c.getAllKeys().forEach(cle -> champs.put(cle, canonique(c.get(cle))));
            return champs.toString();
        }
        return tag instanceof net.minecraft.nbt.ListTag l ? l.stream().map(DeplacementDerouleTests::canonique).sorted().toList().toString() : String.valueOf(tag);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // La file et les échecs

    /** Par le réseau : sans le droit rien ne bouge ; deux demandes le même tick passent l'une après l'autre, avec un répit. */
    @GameTest(template = "empty", batch = "depl_deroule_file", timeoutTicks = 1_000_000)
    public static void lesDemandesPassentUneParUne(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final IBuilding[] maisons = new IBuilding[2];
        final BlockPos[] vers = new BlockPos[2];
        banc.apres(0, () -> {
            banc.ouvrir();
            maisons[0] = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            final BlockPos autre = maisons[0].getPosition().offset(0, 0, 26);
            maisons[1] = construire(banc.level, banc.ville, autre, ModBlocks.blockHutHome, PACK, MAISON, 1, banc.zone());
            vers[0] = maisons[0].getPosition().east(40);
            vers[1] = autre.east(40);
            final ServerPlayer etranger = banc.joueur("depl_etranger");
            DeplacementNetwork.recevoir(etranger, new DeplacementDemandePayload(banc.ville.getID(), maisons[0].getPosition(), vers[0], Rotation.NONE, true, false));
            check(!Deplacement.enAttente(), "la demande d'un étranger est entrée dans la file");
            DeplacementNetwork.recevoir(banc.maire, new DeplacementDemandePayload(banc.ville.getID(), maisons[0].getPosition(), vers[0].east(2000), Rotation.NONE, true, false));
            check(!Deplacement.enAttente(), "une demande loin de la ville est entrée dans la file");

            final ServerPlayer second = banc.joueur("depl_adjoint");
            banc.ville.getPermissions().addPlayer(second.getGameProfile(), banc.ville.getPermissions().getRankOfficer());
            banc.sansDisque();
            DeplacementNetwork.recevoir(banc.maire, new DeplacementDemandePayload(banc.ville.getID(), maisons[0].getPosition(), vers[0], Rotation.NONE, false, false));
            DeplacementNetwork.recevoir(second, new DeplacementDemandePayload(banc.ville.getID(), maisons[1].getPosition(), vers[1], Rotation.NONE, false, false));
            check(Deplacement.enAttente() && maisons[0].getPosition().equals(vers[0].west(40)), "rien ne doit bouger avant le tick suivant");
        });
        banc.quand(1, 400_000, "le premier déplacement", () -> maisons[0].getPosition().equals(vers[0]), () -> {
            check(maisons[1].getPosition().equals(vers[1].west(40)), "les deux ont bougé dans le même tick");
            banc.guetter(400_000, () -> "le second déplacement", () -> maisons[1].getPosition().equals(vers[1]) && !Deplacement.enAttente(), () -> {
                banc.fermer();
                helper.succeed();
            });
        });
    }

    /** L'étude dure plusieurs ticks : un coffre posé pendant ce temps là où le bâtiment arrive ne disparaît pas dessous. */
    @GameTest(template = "empty", batch = "depl_deroule_pendant", timeoutTicks = 400_000)
    public static void unCoffrePosePendantLEtudeResteEntier(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final IBuilding[] maison = new IBuilding[1];
        final BlockPos[] avant = new BlockPos[1];
        final BlockPos[] coffre = new BlockPos[1];
        banc.apres(0, () -> {
            banc.ouvrir();
            maison[0] = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            avant[0] = maison[0].getPosition();
            coffre[0] = avant[0].east(40);
            banc.sansDisque();
            DeplacementNetwork.recevoir(banc.maire, new DeplacementDemandePayload(banc.ville.getID(), avant[0], avant[0].east(40), Rotation.NONE, true, false));
        });
        banc.quand(1, 200_000, "le début de l'étude", () -> Deplacement.derniereEtape().equals("PREPARER"), () -> {
            banc.level.setBlock(coffre[0], net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            ((net.minecraft.world.level.block.entity.ChestBlockEntity) banc.level.getBlockEntity(coffre[0])).setItem(3, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
            banc.guetter(200_000, () -> "la réponse", () -> !Deplacement.enAttente(), () -> {
                check(maison[0].getPosition().equals(avant[0]), "la maison est venue sur le coffre");
                check(banc.level.getBlockEntity(coffre[0]) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c && c.getItem(3).getCount() == 7, "le coffre a perdu son contenu");
                banc.fermer();
                helper.succeed();
            });
        });
    }

    /** Un moulin de Create du joueur : refusé s'il tourne hors des murs, emporté et relancé s'il tourne dedans, même quand l'étude dure. */
    @GameTest(template = "empty", batch = "depl_deroule_machine", timeoutTicks = 400_000)
    public static void leMoulinDuJoueurSuit(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        final IBuilding[] maison = new IBuilding[1];
        final BlockPos[] avant = new BlockPos[1];
        final BoundingBox[] e = new BoundingBox[1];
        final BlockPos[] dehors = new BlockPos[1];
        banc.apres(0, () -> {
            banc.ouvrir();
            maison[0] = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            avant[0] = maison[0].getPosition();
            e[0] = CaptureBatiment.emprise(banc.level, List.of(maison[0]));
            banc.sansDisque();
            dehors[0] = new BlockPos(e[0].maxX(), e[0].minY() + 3, e[0].getCenter().getZ());
            moulin(banc.level, dehors[0], net.minecraft.core.Direction.EAST);
        });
        banc.quand(1, 400, "le moulin de façade tourne", () -> mobiles(banc, e[0]) == 1, () -> {
            final Deplacement.Resultat r = Deplacement.executer(banc.level, banc.maire, banc.ville, maison[0], avant[0].east(40), Rotation.NONE, true);
            check(r.raison().getString().contains("machine en marche"), "moulin de façade : " + r.issue() + " " + r.raison().getString());
            check(maison[0].getPosition().equals(avant[0]) && mobiles(banc, e[0]) == 1, "le refus a touché au moulin");
            CaptureBatiment.sansButin(() -> {
                banc.level.setBlock(dehors[0], net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                BlockPos.betweenClosed(dehors[0].offset(1, -3, -3), dehors[0].offset(1, 3, 3)).forEach(p -> banc.level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
                final BlockPos c = new BlockPos(e[0].getCenter().getX(), e[0].minY() + 3, e[0].getCenter().getZ());
                BlockPos.betweenClosed(c.offset(-2, 0, -2), c.offset(2, 2, 2)).forEach(p -> {
                    if (!p.equals(avant[0]))
                    {
                        banc.level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                });
                moulin(banc.level, c, net.minecraft.core.Direction.UP);
            });
            banc.guetter(400, () -> "le moulin intérieur ne tourne pas", () -> mobiles(banc, e[0]) == 1, () -> {
                DeplacementNetwork.recevoir(banc.maire, new DeplacementDemandePayload(banc.ville.getID(), avant[0], avant[0].east(40), Rotation.CLOCKWISE_90, true, false));
                banc.guetter(200_000, () -> "la réponse", () -> !Deplacement.enAttente(), () -> {
                    check(maison[0].getPosition().equals(avant[0].east(40)), "la maison n'a pas bougé");
                    check(mobiles(banc, e[0]) == 0, "les ailes tournent encore à l'ancienne place");
                    final BoundingBox la = CaptureBatiment.emprise(banc.level, List.of(maison[0]));
                    banc.guetter(400, () -> "le moulin ne repart pas à l'arrivée", () -> mobiles(banc, la) == 1, () -> {
                        banc.fermer();
                        helper.succeed();
                    });
                });
            });
        });
    }

    private static long mobiles(final Banc banc, final BoundingBox ici)
    {
        return banc.level.getEntities((Entity) null, AABB.of(ici).inflate(3), e -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("create")).size();
    }

    /** Un palier et neuf ailes, assemblés au tick suivant. */
    private static void moulin(final ServerLevel level, final BlockPos palier, final net.minecraft.core.Direction vers)
    {
        final java.util.function.Function<String, BlockState> bloc = nom -> net.minecraft.core.registries.BuiltInRegistries.BLOCK
          .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", nom)).defaultBlockState()
          .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, vers);
        final BlockPos moyeu = palier.relative(vers);
        for (final BlockPos p : BlockPos.betweenClosed(moyeu.offset(-1, -1, -1), moyeu.offset(1, 1, 1)))
        {
            if (vers.getAxis().choose(p.getX() - moyeu.getX(), p.getY() - moyeu.getY(), p.getZ() - moyeu.getZ()) == 0)
            {
                level.setBlock(p, bloc.apply("white_sail"), Block.UPDATE_ALL);
            }
        }
        level.setBlock(palier, bloc.apply("windmill_bearing"), Block.UPDATE_ALL);
        final net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(palier);
        final net.minecraft.nbt.CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
        tag.putBoolean("QueueAssembly", true);
        be.loadWithComponents(tag, level.registryAccess());
        be.setChanged();
    }

    /** Ce qu'on écrit dans l'ombre n'atteint pas le vrai monde, même quand une section y reçoit bien plus de sortes de blocs. */
    @GameTest(template = "empty", batch = "depl_deroule_ombre", timeoutTicks = 400)
    public static void lOmbreNeTouchePasLeVraiMonde(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos coin = helper.absolutePos(new BlockPos(1, 1, 1));
        final List<BlockPos> cases = BlockPos.betweenClosedStream(coin, coin.offset(7, 7, 7)).map(BlockPos::immutable).toList();
        final List<BlockState> avant = cases.stream().map(level::getBlockState).toList();
        final fr.kodistan.interregne.deplacement.Ombre ombre = fr.kodistan.interregne.deplacement.Ombre.de(level);
        final List<BlockState> sortes = net.minecraft.core.registries.BuiltInRegistries.BLOCK.stream().map(Block::defaultBlockState).filter(s -> !s.hasBlockEntity()).limit(cases.size()).toList();
        for (int i = 0; i < cases.size(); i++)
        {
            ombre.setBlock(cases.get(i), sortes.get(i), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (int i = 0; i < cases.size(); i++)
        {
            check(ombre.getBlockState(cases.get(i)) == sortes.get(i), "l'ombre a perdu " + sortes.get(i));
            check(level.getBlockState(cases.get(i)) == avant.get(i), "le vrai monde a changé en " + cases.get(i).toShortString());
        }
        helper.succeed();
    }

    /** Une sauvegarde ratée ne change rien ; une erreur en route coupe le serveur, une seule fois, et rien ne continue. */
    @GameTest(template = "empty", batch = "depl_deroule_echecs", timeoutTicks = 400)
    public static void unEchecNeLaissePasContinuer(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        banc.apres(0, () -> {
            banc.ouvrir();
            final IBuilding maison = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            final BlockPos depart = maison.getPosition();
            final BlockPos vers = banc.placeEst(maison, Rotation.NONE);
            final Transformation ici = new Transformation(depart, depart, Rotation.NONE, CaptureBatiment.emprise(banc.level, List.of(maison)));
            final Etat avant = Etat.lire(banc, List.of(maison), ici);
            final List<String> arrets = new ArrayList<>();
            final ArretNet arret = (raison, cause) -> arrets.add(raison);
            // Un dossier à la place du fichier : le journal ne peut pas s'écrire
            final java.nio.file.Path gene = banc.level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                                              .resolve("interregne/deplacements/" + DeplacementsData.get(banc.level.getServer()).prochain() + ".dat.tmp/la");
            creer(gene);
            Deplacement.outils(true, arret, etape -> { });
            final Deplacement.Resultat r = Deplacement.executer(banc.level, banc.maire, banc.ville, maison, vers, Rotation.NONE, false);
            check(r.issue() == DeplacementRegles.Issue.REFUS && r.raison().getString().equals("La sauvegarde du monde a échoué. Rien n'a bougé."), "réponse : " + r);
            check(arrets.isEmpty() && maison.getPosition().equals(depart), "le journal raté a coupé ou déplacé");
            avant.comparer(banc, ici);
            effacer(gene);
            effacer(gene.getParent());

            final int[] panne = {4};
            final List<Integer> etapes = new ArrayList<>();
            Deplacement.outils(false, arret, etape -> {
                etapes.add(etape);
                if (etape == panne[0])
                {
                    throw new IllegalStateException("panne d'essai");
                }
            });
            check(echoue(() -> Deplacement.executer(banc.level, banc.maire, banc.ville, maison, vers, Rotation.NONE, false)), "la panne en préparant est passée");
            check(arrets.isEmpty() && maison.getPosition().equals(depart), "une panne avant la bascule a coupé ou déplacé");
            avant.comparer(banc, ici);

            etapes.clear();
            panne[0] = 7;
            check(echoue(() -> Deplacement.executer(banc.level, banc.maire, banc.ville, maison, vers, Rotation.NONE, false))
                    && arrets.size() == 1 && arrets.getFirst().startsWith("bascule"), "arrêts : " + arrets);
            check(etapes.equals(List.of(1, 2, 3, 4, 5, 6, 7)), "étapes faites : " + etapes);
            banc.fermer();
            helper.succeed();
        });
    }

    private static boolean echoue(final Runnable action)
    {
        try
        {
            action.run();
            return false;
        }
        catch (final IllegalStateException e)
        {
            return true;
        }
    }

    private static void creer(final java.nio.file.Path dossier)
    {
        try
        {
            java.nio.file.Files.createDirectories(dossier);
        }
        catch (final java.io.IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void effacer(final java.nio.file.Path dossier)
    {
        try
        {
            java.nio.file.Files.delete(dossier);
        }
        catch (final java.io.IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * Le vrai journal et les vrais fichiers : tant qu'il n'est pas complet, un enregistrement du jeu n'écrit rien du nouvel état ;
     * ensuite les chunks y sont, et le journal s'efface une fois la ville enregistrée.
     */
    @GameTest(template = "empty", batch = "depl_deroule_disque", timeoutTicks = 400)
    public static void leVraiJournal(final GameTestHelper helper)
    {
        final Banc banc = new Banc(helper);
        banc.apres(0, () -> {
            banc.ouvrir();
            final IBuilding maison = banc.batir(ModBlocks.blockHutHome, PACK, MAISON, 1);
            banc.habiter(List.of(maison));
            final MinecraftServer server = banc.level.getServer();
            final java.nio.file.Path racine = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
            server.saveEverything(true, true, true);
            for (int i = 0; i < 2; i++)
            {
                final int numero = DeplacementsData.get(server).prochain();
                final java.nio.file.Path journal = racine.resolve("interregne/deplacements/" + numero + ".dat");
                final BlockPos vers = banc.place(maison, Rotation.CLOCKWISE_90, i == 0 ? Banc.EST : -Banc.EST);
                final List<String> faux = new ArrayList<>();
                Deplacement.outils(true, ARRET_DIT, etape -> {
                    if (etape == 8)
                    {
                        server.saveEverything(true, true, true);
                    }
                    if (etape == 8 && marque(racine, vers) >= numero)
                    {
                        faux.add("le nouvel état est sur le disque avant le journal");
                    }
                    if (etape >= 6 && etape < 6 + 8 && !java.nio.file.Files.exists(journal))
                    {
                        faux.add("pas de journal à l'étape " + etape);
                    }
                    if (etape == 13 && marque(racine, vers) != numero)
                    {
                        faux.add("les chunks ne sont pas à leur place : marque " + marque(racine, vers));
                    }
                });
                final Deplacement.Resultat r = Deplacement.executer(banc.level, banc.maire, banc.ville, maison, vers, Rotation.CLOCKWISE_90, false);
                banc.accorde(r);
                check(faux.isEmpty(), faux.toString());
                InterregneMod.LOGGER.info("[deplacement durees] GameTest, maison, passage {} : ({})", i + 1, Deplacement.detail(r));
                check(RetraitJournal.enAttente() > 0, "le journal n'attend pas la ville");
                server.saveEverything(true, true, true);
                RetraitJournal.conclureMaintenant(server);
                check(RetraitJournal.enAttente() == 0 && !java.nio.file.Files.exists(journal), "le journal est resté");
            }
            banc.fermer();
            helper.succeed();
        });
    }

    /** Le dernier déplacement connu du chunk enregistré à cette place. */
    private static int marque(final java.nio.file.Path racine, final BlockPos ou)
    {
        try (LecteurRegion lecteur = new LecteurRegion(Journal.Famille.BLOCS.dossier(racine, net.minecraft.world.level.Level.OVERWORLD)))
        {
            final CompoundTag nbt = lecteur.nbt(new net.minecraft.world.level.ChunkPos(ou));
            return nbt == null ? 0 : nbt.getInt(Retenue.MARQUE);
        }
        catch (final java.io.IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Les routes

    /** Une vraie route entre deux villes : un déplacement accepté ne lui change ni une dalle, ni une porte, ni son tracé. */
    @GameTest(template = "empty", batch = "depl_deroule_route", timeoutTicks = 12000)
    public static void uneRouteVoisineNeChangePas(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 6);
        final IColony[] villes = new IColony[2];
        final IBuilding[] maison = new IBuilding[1];
        banc.etape(() -> {
            villes[0] = banc.ville("Route A", 72, 72, 3);
            villes[1] = banc.ville("Route B", 312, 72, 1);
            final Blueprint plan = StructurePacks.getBlueprint(PACK, MAISON, true, banc.level.registryAccess());
            maison[0] = construire(banc.level, villes[0], banc.at(48, AncreSol.decalage(plan), 100), ModBlocks.blockHutHome, PACK, MAISON, 1,
              new AABB(banc.at(20, -5, 70).getCenter(), banc.at(110, 50, 130).getCenter()));
            AllianceRoad.start(banc.level.getServer(), villes[0], villes[1]);
        });
        final RouteRegistry routes = RouteRegistry.get(banc.level.getServer());
        final Object[] avant = new Object[3];
        final long[] fait = {-1};
        final boolean[] fini = new boolean[1];
        helper.onEachTick(() -> {
            if (fini[0])
            {
                return;
            }
            try
            {
                if (fait[0] < 0)
                {
                    if (helper.getTick() > 11_000)
                    {
                        helper.fail("la route n'est jamais construite");
                    }
                    if (banc.route() < 0)
                    {
                        return;
                    }
                    final int route = banc.route();
                    avant[0] = Arrays.deepToString(routes.cells(route)) + routes.hooks(villes[0].getID()) + routes.hooks(villes[1].getID());
                    avant[1] = banc.releve(5);
                    Deplacement.outils(false, ARRET_DIT, etape -> { });
                    final Deplacement.Resultat r = Deplacement.executer(banc.level, null, villes[0], maison[0], maison[0].getPosition().offset(28, 0, 2), Rotation.CLOCKWISE_90, true);
                    Deplacement.vraisOutils();
                    helper.assertTrue(r.issue() == DeplacementRegles.Issue.ACCORD, "refusé : " + r.raison().getString());
                    memeRoute(banc, routes, route, villes, avant, "juste après");
                    fait[0] = helper.getTick();
                }
                else if (helper.getTick() == fait[0] + 230)
                {
                    // La veille des terres passe toutes les 100 ticks
                    memeRoute(banc, routes, banc.route(), villes, avant, "après deux passages de la veille");
                    fini[0] = true;
                    banc.fermer();
                    helper.succeed();
                }
            }
            catch (final RuntimeException e)
            {
                fini[0] = true;
                Deplacement.vraisOutils();
                banc.fermer();
                throw e;
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void memeRoute(final BancRoutes banc, final RouteRegistry routes, final int route, final IColony[] villes, final Object[] avant, final String quand)
    {
        final String trace = Arrays.deepToString(routes.cells(route)) + routes.hooks(villes[0].getID()) + routes.hooks(villes[1].getID());
        banc.helper.assertTrue(trace.equals(avant[0]), "le tracé ou une porte a changé, " + quand);
        final Map<Long, BlockState> blocs = new LinkedHashMap<>((Map<Long, BlockState>) avant[1]);
        blocs.keySet().removeIf(p -> !routes.inBand(BlockPos.getX(p), BlockPos.getZ(p)) || blocs.get(p).is(Blocks.GRASS_BLOCK) || blocs.get(p).is(Blocks.DIRT));
        final List<String> ecarts = new ArrayList<>();
        blocs.forEach((p, s) -> {
            if (banc.level.getBlockState(BlockPos.of(p)) != s)
            {
                ecarts.add(BlockPos.of(p).toShortString() + " " + s + " devenu " + banc.level.getBlockState(BlockPos.of(p)));
            }
        });
        banc.helper.assertTrue(blocs.size() > 100 && ecarts.isEmpty(), quand + ", " + ecarts.size() + " dalles changées sur " + blocs.size() + " : " + ecarts.stream().limit(5).toList());
    }
}
