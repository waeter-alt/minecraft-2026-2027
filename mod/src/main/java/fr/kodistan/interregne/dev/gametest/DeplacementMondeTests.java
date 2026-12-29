package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionSite;
import fr.kodistan.interregne.deplacement.BlocsDuJoueur;
import fr.kodistan.interregne.deplacement.CaptureBatiment;
import fr.kodistan.interregne.deplacement.CopieDeSecours;
import fr.kodistan.interregne.deplacement.DeplacementsData;
import fr.kodistan.interregne.deplacement.Occupants;
import fr.kodistan.interregne.deplacement.RemappageColonie;
import fr.kodistan.interregne.deplacement.SolAncien;
import fr.kodistan.interregne.deplacement.SousSol;
import fr.kodistan.interregne.deplacement.Transformation;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.DepotDecor;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntBinaryOperator;

/**
 * Déplacer un bâtiment, côté monde : blocs et objets comptés un par un, rien par terre, ancien sol colonne par colonne, trous de
 * mine et de carrière, habitants, bêtes et joueurs (présents ou non), blocs du joueur, moulin du Dépôt. L'enchaînement est celui
 * du vrai déplacement, sans les sauvegardes ni les refus.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeplacementMondeTests
{
    private static final String PACK = "Medieval Spruce";
    private static final String ORIGINAL = "Minecolonies Original";
    private static final String NOTRE = "Couronne Vacante";
    private static final String MAISON = "fundamentals/residence1.blueprint";
    /** Demi-côté du terrain fabriqué, sa profondeur et sa hauteur. */
    private static final int R = 46;
    private static final int FOND = 32;
    private static final int HAUT = 46;
    /** Au-dessus du sol du monde de test : une mine a besoin de profondeur. */
    private static final int ALTITUDE = 60;
    private static final int PRET = 60;
    private static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private DeplacementMondeTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le banc

    private interface Essai
    {
        void lancer(Banc banc) throws Exception;
    }

    /** Un terrain à soi, une ville, un maire connecté. */
    private static final class Banc
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos o;
        final ServerPlayer maire;
        final List<ServerPlayer> joueurs = new ArrayList<>();
        IColony ville;

        Banc(final GameTestHelper helper, final BlockPos o)
        {
            this.helper = helper;
            this.level = helper.getLevel();
            this.o = o;
            this.maire = joueur(new GameProfile(UUID.randomUUID(), "depl_maire"));
        }

        ServerPlayer joueur(final GameProfile profil)
        {
            final ServerPlayer j = ArenaSessionTests.join(helper, profil);
            joueurs.add(j);
            return j;
        }

        void partir(final ServerPlayer j)
        {
            joueurs.remove(j);
            ArenaSessionTests.leave(j);
        }

        void fermer()
        {
            if (ville != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            List.copyOf(joueurs).forEach(this::partir);
            level.getEntities((Entity) null, zone(), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
            for (final BlockPos p : BlockPos.betweenClosed(o.offset(-R, -FOND, -R), o.offset(R, HAUT, R)))
            {
                if (!level.getBlockState(p).isAir())
                {
                    level.removeBlockEntity(p);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
            }
            level.getEntities((Entity) null, zone(), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
            forcer(false);
        }

        AABB zone()
        {
            return new AABB(o.getX() - R, o.getY() - FOND, o.getZ() - R, o.getX() + R + 1, o.getY() + HAUT, o.getZ() + R + 1);
        }

        void forcer(final boolean oui)
        {
            for (int x = o.getX() - R >> 4; x <= o.getX() + R >> 4; x++)
            {
                for (int z = o.getZ() - R >> 4; z <= o.getZ() + R >> 4; z++)
                {
                    level.setChunkForced(x, z, oui);
                }
            }
        }

        int butin()
        {
            return level.getEntities((Entity) null, zone(), e -> e instanceof ItemEntity || e instanceof ExperienceOrb).size();
        }
    }

    private static void banc(final GameTestHelper helper, final IntBinaryOperator relief, final Essai essai)
    {
        StructurePacks.waitUntilFinishedLoading();
        final BlockPos o = helper.absolutePos(BlockPos.ZERO).above(ALTITUDE);
        final Banc banc = new Banc(helper, o);
        banc.forcer(true);
        // Les entités d'un chunk ne se voient qu'une fois lues sur le disque
        helper.runAfterDelay(PRET, () -> {
            try
            {
                terrain(banc.level, o, relief);
                banc.ville = ville(banc);
                banc.maire.teleportTo(banc.level, o.getX() - R + 1.5, o.getY() + relief.applyAsInt(-R + 1, R - 1) + 1, o.getZ() + R - 0.5, 0, 0);
                essai.lancer(banc);
                helper.succeed();
            }
            catch (final GameTestAssertException e)
            {
                throw e;
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.error("DeplacementMondeTests", e);
                throw new GameTestAssertException(e.toString());
            }
            finally
            {
                banc.fermer();
            }
        });
    }

    private static final IntBinaryOperator PLAT = (dx, dz) -> 0;

    private static void terrain(final ServerLevel level, final BlockPos o, final IntBinaryOperator relief)
    {
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++)
        {
            for (int dz = -R; dz <= R; dz++)
            {
                final int h = relief.applyAsInt(dx, dz);
                for (int y = -FOND; y <= h; y++)
                {
                    final Block b = y == h ? Blocks.GRASS_BLOCK : y >= h - 3 ? Blocks.DIRT : Blocks.STONE;
                    level.setBlock(p.set(o.getX() + dx, o.getY() + y, o.getZ() + dz), b.defaultBlockState(), DRAPEAUX);
                }
            }
        }
    }

    private static IColony ville(final Banc banc)
    {
        final ServerLevel level = banc.level;
        final BlockPos hall = banc.o.offset(0, 1, -R + 3);
        final BlockState etat = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, etat, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, etat, null, ItemStack.EMPTY);
        final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(hall);
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony ville = IColonyManager.getInstance().createColony(level, hall, banc.maire, "Déplacement", PACK);
        check(ville != null, "la ville n'a pas pu être fondée");
        ville.getBuildingManager().addNewBuilding(hut, level);
        return ville;
    }

    private static Blueprint plan(final ServerLevel level, final String pack, final String chemin)
    {
        final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
        check(plan != null, "plan introuvable : " + pack + " / " + chemin);
        return plan;
    }

    /** Une hutte bâtie par le vrai chantier, son plan centré sur {@code (dx, dz)}. */
    private static IBuilding batir(final Banc banc, final Block bloc, final String pack, final String chemin, final int niveau, final int dx, final int dz)
    {
        final ServerLevel level = banc.level;
        final Blueprint plan = plan(level, pack, chemin);
        final BlockPos off = plan.getPrimaryBlockOffset();
        final int x = banc.o.getX() + dx - plan.getSizeX() / 2 + off.getX();
        final int z = banc.o.getZ() + dz - plan.getSizeZ() / 2 + off.getZ();
        final int sol = Terrain.probe(level, banc.o.getX() + dx, banc.o.getZ() + dz).ground();
        final IBuilding b = hutte(banc, bloc, new BlockPos(x, sol + AncreSol.decalage(plan), z), pack, chemin);
        if (niveau > 1)
        {
            b.setBuildingLevel(niveau - 1);
        }
        final ConstructionSite site = new ConstructionSite(level, banc.ville,
          WorkOrderBuilding.create(niveau > 1 ? WorkOrderType.UPGRADE : WorkOrderType.BUILD, b), b, plan, null);
        site.start();
        site.finishNow();
        if (b.getBuildingLevel() != niveau)
        {
            b.setBuildingLevel(niveau);
        }
        level.getEntities((Entity) null, banc.zone(), e -> e instanceof ItemEntity || e instanceof ExperienceOrb).forEach(Entity::discard);
        return b;
    }

    private static IBuilding hutte(final Banc banc, final Block bloc, final BlockPos pos, final String pack, final String chemin)
    {
        final ServerLevel level = banc.level;
        final BlockState etat = bloc.defaultBlockState();
        level.setBlock(pos, etat, Block.UPDATE_ALL);
        bloc.setPlacedBy(level, pos, etat, null, ItemStack.EMPTY);
        final AbstractTileEntityColonyBuilding hut = (AbstractTileEntityColonyBuilding) level.getBlockEntity(pos);
        check(hut != null, "pas d'entité de hutte pour " + bloc);
        hut.setStructurePack(StructurePacks.getStructurePack(pack));
        hut.setBlueprintPath(chemin);
        IBuilding b = banc.ville.getBuildingManager().getBuilding(pos);
        if (b == null)
        {
            b = banc.ville.getBuildingManager().addNewBuilding(hut, level);
        }
        check(b != null, "hutte non enregistrée : " + bloc);
        b.setStructurePack(pack);
        b.setBlueprintPath(chemin);
        return b;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le déplacement, dans l'ordre du vrai

    private record Fait(Transformation t, CaptureBatiment capture, SousSol sousSol, Occupants occupants, Set<BlockPos> quittees, SolAncien.Rendu rendu)
    {
    }

    private static Fait deplacer(final Banc banc, final IBuilding b, final BlockPos vers, final Rotation rotation)
    {
        final ServerLevel level = banc.level;
        final List<IBuilding> ensemble = CaptureBatiment.ensemble(b);
        final Transformation t = new Transformation(ensemble.getFirst().getPosition(), vers, rotation, CaptureBatiment.emprise(level, ensemble));
        final int butin = banc.butin();
        CaptureBatiment.preparer(level, ensemble, t.emprise());
        Occupants.reveiller(level, t);
        final CaptureBatiment capture = CaptureBatiment.lire(level, ensemble, t);
        final SousSol sousSol = SousSol.lire(level, ensemble, t, capture.prises());
        check(capture.occupees(level).isEmpty(), "arrivée dite occupée : " + capture.occupees(level));
        check(!sousSol.occupe(level, banc.ville, ensemble, capture.prises()), "sous-sol dit occupé");
        final Occupants occupants = Occupants.relever(level, t, sousSol);

        capture.retirer(level);
        sousSol.retirer(level);
        final Set<BlockPos> quittees = new HashSet<>(capture.prises());
        quittees.addAll(sousSol.prises());
        final SolAncien.Rendu rendu = SolAncien.rendre(level, quittees, capture.plateau());
        final List<String> defauts = SolAncien.controler(level, quittees, rendu);
        check(defauts.isEmpty(), defauts.size() + " défauts à l'ancien emplacement : " + tete(defauts));

        SolAncien.preparerArrivee(level, banc.ville, ensemble, t);
        sousSol.poser(level);
        capture.poser(level);
        RemappageColonie.appliquer((Colony) banc.ville, t);
        DeplacementsData.get(level.getServer()).enregistrer(level, t, sousSol);
        occupants.placer(level);
        check(banc.butin() == butin, "butin par terre : " + butin + " avant, " + banc.butin() + " après");
        return new Fait(t, capture, sousSol, occupants, quittees, rendu);
    }

    private static List<String> tete(final List<String> l)
    {
        return l.subList(0, Math.min(6, l.size()));
    }

    /** Les blocs relevés à la main avant, pour ne pas se fier à la vérification de la capture. */
    private static Map<BlockPos, BlockState> photo(final ServerLevel level, final Set<BlockPos> cases)
    {
        final Map<BlockPos, BlockState> photo = new HashMap<>();
        cases.forEach(p -> photo.put(p, level.getBlockState(p)));
        return photo;
    }

    /** Un bloc planté dans une case vide du plan, au sol, dans la maison ; {@code n} pour en avoir plusieurs. */
    private static List<BlockPos> casesLibres(final ServerLevel level, final IBuilding b)
    {
        final BoundingBox e = CaptureBatiment.emprise(level, List.of(b));
        final List<BlockPos> libres = new ArrayList<>();
        for (final BlockPos p : BlockPos.betweenClosed(e.minX() + 1, b.getPosition().getY(), e.minZ() + 1, e.maxX() - 1, b.getPosition().getY(), e.maxZ() - 1))
        {
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && !cielLibre(level, p)
                  && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP))
            {
                libres.add(p.immutable());
            }
        }
        return libres;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Blocs, objets, cadres

    @GameTest(template = "empty", batch = "depl_monde_objets", timeoutTicks = 400)
    public static void objetsEtCadresComptes(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BlockPos depart = maison.getPosition();
            final List<BlockPos> libres = casesLibres(level, maison);
            check(libres.size() >= 5, "mise en place : " + libres.size() + " cases libres dans la maison");

            level.setBlock(libres.get(0), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            final Container coffre = (Container) level.getBlockEntity(libres.get(0));
            final ItemStack epee = new ItemStack(Items.DIAMOND_SWORD);
            epee.set(DataComponents.CUSTOM_NAME, Component.literal("Épée du maire"));
            coffre.setItem(0, epee);
            coffre.setItem(1, new ItemStack(Items.IRON_INGOT, 64));
            coffre.setItem(26, new ItemStack(Items.IRON_INGOT, 13));
            level.setBlock(libres.get(1), Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
            ((Container) level.getBlockEntity(libres.get(1))).setItem(5, new ItemStack(Items.EMERALD, 7));
            level.setBlock(libres.get(2), ModBlocks.blockRack.defaultBlockState(), Block.UPDATE_ALL);
            ((com.minecolonies.api.tileentities.AbstractTileEntityRack) level.getBlockEntity(libres.get(2))).getInventory()
              .setStackInSlot(3, new ItemStack(Items.BREAD, 21));

            final ItemFrame cadre = new ItemFrame(level, libres.get(3), Direction.UP);
            cadre.setItem(new ItemStack(Items.CLOCK), false);
            cadre.setRotation(1);
            check(level.addFreshEntity(cadre), "cadre refusé");
            final ArmorStand support = new ArmorStand(level, libres.get(4).getX() + 0.5, libres.get(4).getY(), libres.get(4).getZ() + 0.5);
            support.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            support.setYRot(45);
            level.addFreshEntity(support);

            // Une torche accrochée dehors, hors du plan si le mur est au bord : elle doit suivre le mur
            final BoundingBox e = CaptureBatiment.emprise(level, List.of(maison));
            BlockPos torche = null;
            for (int y = depart.getY(); y < e.maxY() && torche == null; y++)
            {
                for (int x = e.minX(); x <= e.maxX() && torche == null; x++)
                {
                    for (int z = e.minZ(); z <= e.maxZ(); z++)
                    {
                        final BlockPos mur = new BlockPos(x, y, z);
                        final BlockPos dehors = mur.south();
                        if (level.getBlockState(mur).isFaceSturdy(level, mur, Direction.SOUTH) && level.getBlockState(dehors).isAir() && cielLibre(level, dehors))
                        {
                            torche = dehors;
                            break;
                        }
                    }
                }
            }
            check(torche != null, "mise en place : aucun mur extérieur");
            level.setBlock(torche, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);

            final Rotation[] tours = {Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90, Rotation.NONE};
            BlockPos la = torche;
            int quarts = 0;
            for (int i = 0; i < tours.length; i++)
            {
                final BlockPos avant = maison.getPosition();
                final BlockPos vers = i % 2 == 0 ? depart.east(38).above(0) : depart;
                final List<IBuilding> ensemble = CaptureBatiment.ensemble(maison);
                final Transformation t = new Transformation(avant, vers, tours[i], CaptureBatiment.emprise(level, ensemble));
                final Map<BlockPos, BlockState> photo = photo(level, CaptureBatiment.lire(level, ensemble, t).prises());
                final Map<CaptureBatiment.Objet, Long> objets = CaptureBatiment.compter(level, photo.keySet(), List.of(cadre, support));

                final Fait fait = deplacer(banc, maison, vers, tours[i]);
                quarts += tours[i].ordinal();
                check(maison.getPosition().equals(vers), "le bâtiment est en " + maison.getPosition());
                final List<String> faux = new ArrayList<>();
                photo.forEach((p, s) -> {
                    final BlockState attendu = s.rotate(tours[i0(fait)]);
                    final BlockState vu = level.getBlockState(fait.t().deplacer(p));
                    if (!vu.is(attendu.getBlock()))
                    {
                        faux.add(p.toShortString() + " " + attendu + " -> " + vu);
                    }
                });
                check(faux.isEmpty(), "tour " + tours[i] + " : " + faux.size() + " blocs faux, " + tete(faux));

                final Set<BlockPos> arrivees = new HashSet<>();
                photo.keySet().forEach(p -> arrivees.add(fait.t().deplacer(p)));
                final Entity c = level.getEntity(cadre.getUUID());
                final Entity a = level.getEntity(support.getUUID());
                check(c instanceof ItemFrame && a instanceof ArmorStand, "cadre " + c + ", support " + a);
                final List<String> ecarts = CaptureBatiment.ecarts(objets, CaptureBatiment.compter(level, arrivees, List.of(c, a)));
                check(ecarts.isEmpty(), "objets : " + ecarts);
                check(objets.values().stream().mapToLong(Long::longValue).sum() >= 1 + 64 + 13 + 7 + 21 + 2, "tout n'a pas été compté : " + objets);
                check(((ItemFrame) c).getRotation() == (1 + 2 * quarts) % 8, "cadre au sol tourné de " + ((ItemFrame) c).getRotation());
                la = fait.t().deplacer(la);
                final BlockState flamme = level.getBlockState(la);
                check(flamme.is(Blocks.WALL_TORCH) && flamme.canSurvive(level, la), "torche du dehors : " + flamme);
                check(level.getBlockEntity(vers) instanceof AbstractTileEntityColonyBuilding hut
                        && hut.getBuilding() == maison && !hut.getSchematicCorners().getA().equals(hut.getSchematicCorners().getB()), "hutte mal rattachée");
                check(level.getEntities((Entity) null, banc.zone(), x -> x instanceof ItemFrame || x instanceof ArmorStand).size() == 2, "cadre ou support doublé");
            }
        });
    }

    /** Par les hauteurs : dans le tick, la lumière du ciel n'est pas encore recalculée. */
    private static boolean cielLibre(final ServerLevel level, final BlockPos p)
    {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) <= p.getY();
    }

    private static int i0(final Fait fait)
    {
        return switch (fait.t().rotation())
        {
            case CLOCKWISE_90 -> 0;
            case CLOCKWISE_180 -> 1;
            case COUNTERCLOCKWISE_90 -> 2;
            case NONE -> 3;
        };
    }

    @GameTest(template = "empty", batch = "depl_monde_unbloc", timeoutTicks = 400)
    public static void hutteDUnBloc(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            for (final Block bloc : List.of(ModBlocks.blockPostBox, ModBlocks.blockStash))
            {
                final BlockPos pos = banc.o.offset(bloc == ModBlocks.blockStash ? 6 : -6, 1, 0);
                final IBuilding b = hutte(banc, bloc, pos, PACK, "");
                ((com.minecolonies.api.tileentities.AbstractTileEntityRack) level.getBlockEntity(pos)).getInventory()
                  .setStackInSlot(0, new ItemStack(Items.PAPER, 9));
                final Fait fait = deplacer(banc, b, pos.offset(3, 0, 12), Rotation.CLOCKWISE_90);
                check(fait.quittees().equals(Set.of(pos)), "une hutte d'un bloc en a pris " + fait.quittees().size());
                check(level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK), "ancienne place : " + level.getBlockState(pos));
                check(level.getBlockState(pos.offset(3, 0, 12)).is(bloc), "pas de hutte à l'arrivée");
                check(fait.capture().objets().values().stream().mapToLong(Long::longValue).sum() == 9, "papier : " + fait.capture().objets());
            }
        });
    }

    /** Sur un plancher, un ponton, un coffre : la hutte part seule, rien de ce qui la portait ne change. */
    @GameTest(template = "empty", batch = "depl_monde_plancher", timeoutTicks = 400)
    public static void hutteDUnBlocSurUnOuvrage(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            // Plancher à deux épaisseurs au-dessus d'un vide avec un coffre, ponton sur l'eau, simple coffre, une étagère au-dessus
            final BlockPos plancher = banc.o.offset(-12, 0, 0);
            for (final BlockPos p : BlockPos.betweenClosed(plancher.offset(-2, -3, -2), plancher.offset(2, -1, 2)))
            {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            final BlockPos ponton = banc.o.offset(-4, 0, 0);
            for (final BlockPos p : BlockPos.betweenClosed(ponton.offset(-2, -3, -2), ponton.offset(2, -1, 2)))
            {
                level.setBlock(p, Blocks.WATER.defaultBlockState(), DRAPEAUX);
            }
            for (final BlockPos p : List.of(plancher, ponton))
            {
                for (final BlockPos q : BlockPos.betweenClosed(p.offset(-2, 0, -2), p.offset(2, 0, 2)))
                {
                    level.setBlock(q, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
                }
            }
            coffre(level, plancher.below());
            level.setBlock(plancher.offset(1, -1, 0), Blocks.COBBLESTONE.defaultBlockState(), DRAPEAUX);
            final BlockPos meuble = banc.o.offset(4, 0, 0);
            coffre(level, meuble);
            level.setBlock(meuble.above(2), Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
            for (final BlockPos sous : List.of(plancher, ponton, meuble))
            {
                final BlockPos pos = sous.above();
                final IBuilding b = hutte(banc, ModBlocks.blockPostBox, pos, PACK, "");
                final Map<BlockPos, BlockState> avant = autour(level, sous);
                avant.put(pos, Blocks.AIR.defaultBlockState());
                deplacer(banc, b, pos.offset(0, 0, 14), Rotation.CLOCKWISE_90);
                inchange(level, avant, "sous la boîte postale en " + sous.toShortString());
            }
            coffrePlein(level, plancher.below());
            coffrePlein(level, meuble);
        });
    }

    private static void coffre(final ServerLevel level, final BlockPos p)
    {
        level.setBlock(p, Blocks.CHEST.defaultBlockState(), DRAPEAUX);
        ((Container) level.getBlockEntity(p)).setItem(4, new ItemStack(Items.DIAMOND, 11));
    }

    private static void coffrePlein(final ServerLevel level, final BlockPos p)
    {
        check(level.getBlockEntity(p) instanceof Container c && c.getItem(4).is(Items.DIAMOND) && c.getItem(4).getCount() == 11,
          "le coffre en " + p.toShortString() + " a perdu son contenu : " + level.getBlockState(p));
    }

    private static Map<BlockPos, BlockState> autour(final ServerLevel level, final BlockPos p)
    {
        final Set<BlockPos> cases = new HashSet<>();
        BlockPos.betweenClosed(p.offset(-2, -5, -2), p.offset(2, 3, 2)).forEach(q -> cases.add(q.immutable()));
        return photo(level, cases);
    }

    private static void inchange(final ServerLevel level, final Map<BlockPos, BlockState> avant, final String ou)
    {
        final List<String> faux = new ArrayList<>();
        avant.forEach((p, s) -> {
            if (level.getBlockState(p) != s)
            {
                faux.add(p.toShortString() + " : " + s + " devenu " + level.getBlockState(p));
            }
        });
        check(faux.isEmpty(), faux.size() + " blocs changés " + ou + " : " + tete(faux));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ancien sol

    /** Une cave creusée sous la maison : son coffre, sa torche et ses planches restent, la surface se referme au-dessus. */
    @GameTest(template = "empty", batch = "depl_monde_cave", timeoutTicks = 400)
    public static void caveDuJoueurSousLaMaison(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BoundingBox e = CaptureBatiment.emprise(level, List.of(maison));
            final int plafond = Math.min(e.minY() - 1, banc.o.getY() - 1);
            final int fond = plafond - 5;
            final BlockPos centre = new BlockPos(e.getCenter().getX(), fond, e.getCenter().getZ());
            // Six de haut, moitié terre nue, moitié planches, et un puits d'accès ouvert jusque sous le plancher
            for (final BlockPos p : BlockPos.betweenClosed(centre.offset(-3, 0, -3), centre.offset(3, 5, 3)))
            {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            for (final BlockPos p : BlockPos.betweenClosed(centre.offset(1, -1, -3), centre.offset(3, -1, 3)))
            {
                level.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
            }
            coffre(level, centre);
            coffre(level, centre.offset(2, 0, 0));
            level.setBlock(centre.offset(-2, 0, 0), Blocks.TORCH.defaultBlockState(), DRAPEAUX);
            level.setBlock(centre.offset(-2, 0, 2), Blocks.RAIL.defaultBlockState(), DRAPEAUX);
            level.setBlock(centre.offset(0, 0, 2), Blocks.RED_CARPET.defaultBlockState(), DRAPEAUX);
            final Set<BlockPos> cave = new HashSet<>();
            // Le haut de la cave peut servir à refermer le sol
            BlockPos.betweenClosed(centre.offset(-4, -2, -4), centre.offset(4, 3, 4)).forEach(p -> cave.add(p.immutable()));
            final Map<BlockPos, BlockState> avant = photo(level, cave);
            final Cow vache = EntityType.COW.create(level);
            vache.moveTo(centre.getX() + 0.5, fond, centre.getZ() - 1.5, 0, 0);
            level.addFreshEntity(vache);

            deplacer(banc, maison, maison.getPosition().offset(38, 0, 4), Rotation.CLOCKWISE_90);
            inchange(level, avant, "dans la cave");
            coffrePlein(level, centre);
            coffrePlein(level, centre.offset(2, 0, 0));
            surfacePlate(banc, e);
            check(vache.isAlive() && !level.getBlockCollisions(vache, vache.getBoundingBox().deflate(0.01)).iterator().hasNext(), "la vache de la cave est prise");
        });
    }

    /** La maison était la seule sortie de la cave : qui s'y trouve est remonté ; qui a une autre sortie y reste. */
    @GameTest(template = "empty", batch = "depl_monde_cellier", timeoutTicks = 400)
    public static void personneEnfermeDansLaCave(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BoundingBox e = CaptureBatiment.emprise(level, List.of(maison));
            final BlockPos trappe = casesLibres(level, maison).getFirst();
            final int fond = Math.min(e.minY(), banc.o.getY()) - 6;
            for (final BlockPos p : BlockPos.betweenClosed(trappe.offset(-1, 0, -1).atY(fond), trappe.offset(1, 0, 1).atY(fond + 2)))
            {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            for (int y = fond + 3; y < trappe.getY(); y++)
            {
                level.setBlock(trappe.atY(y), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            coffre(level, trappe.offset(1, 0, 1).atY(fond));
            // Plus loin, une galerie avec sa propre sortie
            final BlockPos galerie = new BlockPos(e.minX() - 4, fond, e.getCenter().getZ());
            for (int y = fond; y <= banc.o.getY(); y++)
            {
                level.setBlock(galerie.atY(y), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            final Cow enfermee = EntityType.COW.create(level);
            enfermee.moveTo(trappe.getX() + 0.5, fond, trappe.getZ() + 0.5, 0, 0);
            level.addFreshEntity(enfermee);
            final Cow libre = EntityType.COW.create(level);
            libre.moveTo(galerie.getX() + 0.5, fond, galerie.getZ() + 0.5, 0, 0);
            level.addFreshEntity(libre);

            final Fait fait = deplacer(banc, maison, maison.getPosition().offset(38, 0, 4), Rotation.NONE);
            coffrePlein(level, trappe.offset(1, 0, 1).atY(fond));
            check(level.getBlockState(trappe.atY(banc.o.getY())).is(Blocks.GRASS_BLOCK) && level.getBlockState(trappe.atY(fond)).isAir(), "la trappe est restée ouverte ou la cave est comblée");
            check(enfermee.isAlive() && cielLibre(level, enfermee.blockPosition()) && !fait.t().empriseArrivee().isInside(enfermee.blockPosition()),
              "enfermée dans la cave : " + enfermee.position());
            check(libre.blockPosition().equals(galerie), "celle qui pouvait sortir a été déplacée en " + libre.position());
        });
    }

    /** Des coffres au fond de puits de toutes les profondeurs, ouverts jusqu'au plancher : recouverts sans être touchés, ou affleurants. */
    @GameTest(template = "empty", batch = "depl_monde_coffres", timeoutTicks = 400)
    public static void coffresSousUnTrou(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final Set<BlockPos> trou = new HashSet<>();
            BlockPos.betweenClosed(banc.o.offset(-6, 0, -6), banc.o.offset(6, 5, 6)).forEach(p -> trou.add(p.immutable()));
            trou.forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX));
            final List<BlockPos> coffres = new ArrayList<>();
            for (int i = 1; i <= 6; i++)
            {
                final BlockPos fond = banc.o.offset(2 * i - 7, -i, 0);
                for (int y = 0; y < i; y++)
                {
                    level.setBlock(fond.above(y), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                }
                coffre(level, fond);
                coffres.add(fond);
            }
            final SolAncien.Rendu rendu = SolAncien.rendre(level, trou, banc.o.getY());
            final List<String> defauts = SolAncien.controler(level, trou, rendu);
            check(defauts.isEmpty(), defauts.size() + " défauts : " + tete(defauts));
            coffres.forEach(p -> coffrePlein(level, p));
            for (final BlockPos p : coffres)
            {
                final BlockState sol = level.getBlockState(p.atY(banc.o.getY()));
                check(p.getY() == banc.o.getY() - 1 ? sol.isAir() : sol.is(Blocks.GRASS_BLOCK), "au-dessus du coffre en " + p.toShortString() + " : " + sol);
                check(level.getBlockState(p.above()).isAir(), "le coffre en " + p.toShortString() + " ne s'ouvre plus : " + level.getBlockState(p.above()));
            }

            // Le contrôle voit un coffre écrasé, un trou et un pilier
            level.setBlock(coffres.get(5), Blocks.STONE.defaultBlockState(), DRAPEAUX);
            level.setBlock(banc.o.offset(5, 0, 5), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            level.setBlock(banc.o.offset(-5, 1, 5), Blocks.STONE.defaultBlockState(), DRAPEAUX);
            final String vus = String.join("\n", SolAncien.controler(level, trou, rendu));
            check(vus.contains("bloc de quelqu'un") && vus.contains("trou en") && vus.contains("pilier en"), "le contrôle laisse passer des défauts : " + vus);
        });
    }

    /** Un pont de pierre, herbe dessus, passe au-dessus de la maison sans la toucher ; dehors, une torche au-dessus d'un toit plus bas. */
    @GameTest(template = "empty", batch = "depl_monde_pont", timeoutTicks = 400)
    public static void pontAuDessusDeLaMaison(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BoundingBox e = CaptureBatiment.emprise(level, List.of(maison));
            final int y = e.maxY() + 3;
            final Set<BlockPos> pont = new HashSet<>();
            for (int x = e.minX() - 3; x <= e.maxX() + 3; x++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    final BlockPos p = new BlockPos(x, y, e.getCenter().getZ() + dz);
                    level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), DRAPEAUX);
                    level.setBlock(p.above(), (dz == 0 ? Blocks.GRASS_BLOCK : Blocks.STONE_BRICK_WALL).defaultBlockState(), DRAPEAUX);
                    pont.add(p);
                    pont.add(p.above());
                }
            }
            final Map<BlockPos, BlockState> avant = photo(level, pont);
            deplacer(banc, maison, maison.getPosition().offset(38, 0, 4), Rotation.NONE);
            inchange(level, avant, "sur le pont");
            for (final BlockPos p : pont)
            {
                check(p.getY() > y || level.getBlockState(p.below()).isAir(), "un pilier monte au pont en " + p.toShortString());
            }
            surfacePlate(banc, e);
        });
    }

    /** Une torche du bâtiment, dehors, au-dessus du toit plus bas d'un voisin : ni le toit ni ce qu'il abrite ne changent. */
    @GameTest(template = "empty", batch = "depl_monde_toit", timeoutTicks = 400)
    public static void torcheAuDessusDUnToit(final GameTestHelper helper)
    {
        // Le voisin est deux marches plus bas : son toit est sous le sol du bâtiment
        final IntBinaryOperator marche = (dx, dz) -> dx >= 7 ? -6 : 0;
        banc(helper, marche, banc -> {
            final ServerLevel level = banc.level;
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(7, -2, -4), banc.o.offset(12, -2, 4)))
            {
                level.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), DRAPEAUX);
            }
            coffre(level, banc.o.offset(7, -5, 0));
            final Set<BlockPos> trou = new HashSet<>();
            BlockPos.betweenClosed(banc.o.offset(-6, 1, -6), banc.o.offset(6, 6, 6)).forEach(p -> trou.add(p.immutable()));
            trou.add(banc.o.offset(7, 3, 0));
            final Set<BlockPos> voisin = new HashSet<>();
            BlockPos.betweenClosed(banc.o.offset(7, -7, -5), banc.o.offset(13, 6, 5)).forEach(p -> voisin.add(p.immutable()));
            final Map<BlockPos, BlockState> avant = photo(level, voisin);
            final SolAncien.Rendu rendu = SolAncien.rendre(level, trou, banc.o.getY());
            final List<String> defauts = SolAncien.controler(level, trou, rendu);
            check(defauts.isEmpty(), defauts.size() + " défauts : " + tete(defauts));
            inchange(level, avant, "chez le voisin");
            coffrePlein(level, banc.o.offset(7, -5, 0));
        });
    }

    /** Du sable refermé au-dessus d'une cave ne tombe pas dedans. */
    @GameTest(template = "empty", batch = "depl_monde_sable", timeoutTicks = 400)
    public static void sableAuDessusDUneCave(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-12, -3, -12), banc.o.offset(12, 0, 12)))
            {
                level.setBlock(p, (p.getY() == banc.o.getY() - 3 ? Blocks.SANDSTONE : Blocks.SAND).defaultBlockState(), DRAPEAUX);
            }
            final Set<BlockPos> trou = new HashSet<>();
            BlockPos.betweenClosed(banc.o.offset(-5, 0, -5), banc.o.offset(5, 5, 5)).forEach(p -> trou.add(p.immutable()));
            trou.forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX));
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-3, -6, -3), banc.o.offset(3, -1, 3)))
            {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            level.setBlock(banc.o.offset(0, -6, 0), Blocks.TORCH.defaultBlockState(), DRAPEAUX);
            final SolAncien.Rendu rendu = SolAncien.rendre(level, trou, banc.o.getY());
            final List<String> defauts = SolAncien.controler(level, trou, rendu);
            check(defauts.isEmpty(), defauts.size() + " défauts : " + tete(defauts));
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-5, 0, -5), banc.o.offset(5, 0, 5)))
            {
                final BlockState s = level.getBlockState(p);
                final boolean vide = level.getBlockState(p.below()).isAir();
                check(s.is(vide ? Blocks.SANDSTONE : Blocks.SAND), "surface en " + p.toShortString() + " : " + s + (vide ? " au-dessus du vide" : ""));
            }
            check(level.getBlockState(banc.o.offset(0, -6, 0)).is(Blocks.TORCH) && level.getBlockState(banc.o.offset(2, -3, 2)).isAir(), "la cave a été comblée");
        });
    }

    /** Toute l'emprise au niveau du terrain, sous ce qui passe au-dessus. */
    private static void surfacePlate(final Banc banc, final BoundingBox e)
    {
        final List<String> faux = new ArrayList<>();
        for (final BlockPos p : BlockPos.betweenClosed(e.minX(), banc.o.getY(), e.minZ(), e.maxX(), banc.o.getY(), e.maxZ()))
        {
            final BlockState dessus = banc.level.getBlockState(p.above());
            if (!banc.level.getBlockState(p).is(Blocks.GRASS_BLOCK) || !Terrain.clearable(banc.level, p.above(), dessus))
            {
                faux.add(p.toShortString() + " " + banc.level.getBlockState(p) + " sous " + dessus);
            }
        }
        check(faux.isEmpty(), faux.size() + " colonnes ne sont pas au niveau du terrain : " + tete(faux));
    }

    @GameTest(template = "empty", batch = "depl_monde_plat", timeoutTicks = 400)
    public static void ancienSolPlat(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final Fait fait = deplacer(banc, maison, maison.getPosition().offset(38, 0, 4), Rotation.NONE);
            final List<String> faux = new ArrayList<>();
            fait.rendu().sommets().forEach((c, y) -> {
                final BlockPos p = c.atY(banc.o.getY());
                if (y != banc.o.getY() || !banc.level.getBlockState(p).is(Blocks.GRASS_BLOCK) || !banc.level.getBlockState(p.below()).is(Blocks.DIRT)
                      || !Terrain.clearable(banc.level, p.above(), banc.level.getBlockState(p.above())))
                {
                    faux.add(c.getX() + " " + c.getZ() + " à " + y + " " + banc.level.getBlockState(p) + " sur " + banc.level.getBlockState(p.below())
                               + " sous " + banc.level.getBlockState(p.above()));
                }
            });
            check(faux.isEmpty(), faux.size() + " colonnes ne sont pas au niveau du terrain : " + tete(faux));
        });
    }

    /** Des murs posés sur le sol, sans l'avoir creusé : l'herbe y est devenue terre, et la neige n'y est pas tombée. */
    @GameTest(template = "empty", batch = "depl_monde_murs", timeoutTicks = 400)
    public static void terreNueSousLesMurs(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            for (final boolean neige : new boolean[] {false, true})
            {
                final BlockPos o = banc.o.offset(0, 0, neige ? 10 : -4);
                final Set<BlockPos> murs = new HashSet<>();
                for (final BlockPos p : BlockPos.betweenClosed(o.offset(-6, 0, -6), o.offset(6, 0, 6)))
                {
                    final int bord = Math.max(Math.abs(p.getX() - o.getX()), Math.abs(p.getZ() - o.getZ()));
                    if (bord <= 4)
                    {
                        // Un mur au bord, une pièce au milieu dont le sol est resté en herbe
                        murs.add(p.above(4).immutable());
                        for (int y = 1; y <= 3; y++)
                        {
                            murs.add(p.above(y).immutable());
                        }
                        banc.level.setBlock(p, (bord == 4 ? Blocks.DIRT : Blocks.GRASS_BLOCK).defaultBlockState(), DRAPEAUX);
                    }
                    else if (neige)
                    {
                        banc.level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState().setValue(BlockStateProperties.SNOWY, true), DRAPEAUX);
                        banc.level.setBlock(p.above(), Blocks.SNOW.defaultBlockState(), DRAPEAUX);
                    }
                }
                final SolAncien.Rendu rendu = SolAncien.rendre(banc.level, murs, o.getY());
                final List<String> faux = new ArrayList<>(SolAncien.controler(banc.level, murs, rendu));
                for (final BlockPos p : BlockPos.betweenClosed(o.offset(-4, 0, -4), o.offset(4, 0, 4)))
                {
                    final BlockState s = banc.level.getBlockState(p);
                    if (!s.is(Blocks.GRASS_BLOCK) || s.getValue(BlockStateProperties.SNOWY) != neige || banc.level.getBlockState(p.above()).is(Blocks.SNOW) != neige)
                    {
                        faux.add(p.toShortString() + " " + s + " sous " + banc.level.getBlockState(p.above()));
                    }
                }
                check(faux.isEmpty(), (neige ? "neige : " : "herbe : ") + faux.size() + " colonnes n'ont pas la surface d'autour : " + tete(faux));
            }
        });
    }

    @GameTest(template = "empty", batch = "depl_monde_desert", timeoutTicks = 400)
    public static void ancienSolDansLeSable(final GameTestHelper helper)
    {
        ancienSolComme(helper, Blocks.SAND, false);
    }

    @GameTest(template = "empty", batch = "depl_monde_neige", timeoutTicks = 400)
    public static void ancienSolDansLaNeige(final GameTestHelper helper)
    {
        ancienSolComme(helper, Blocks.GRASS_BLOCK, true);
    }

    /** L'ancien emplacement prend la surface d'autour, bloc et neige. */
    private static void ancienSolComme(final GameTestHelper helper, final Block surface, final boolean neige)
    {
        banc(helper, PLAT, banc -> {
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-R, 0, -R + 12), banc.o.offset(R, 0, R)))
            {
                banc.level.setBlock(p, surface.defaultBlockState(), DRAPEAUX);
                if (neige)
                {
                    banc.level.setBlock(p, surface.defaultBlockState().setValue(BlockStateProperties.SNOWY, true), DRAPEAUX);
                    banc.level.setBlock(p.above(), Blocks.SNOW.defaultBlockState(), DRAPEAUX);
                }
            }
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final Fait fait = deplacer(banc, maison, maison.getPosition().offset(38, 0, 4), Rotation.NONE);
            final List<String> faux = new ArrayList<>();
            fait.rendu().sommets().forEach((c, y) -> {
                final BlockState s = banc.level.getBlockState(c.atY(y));
                final BlockState dessus = banc.level.getBlockState(c.atY(y + 1));
                if (y != banc.o.getY() || !s.is(surface) || dessus.is(Blocks.SNOW) != neige)
                {
                    faux.add(c.getX() + " " + c.getZ() + " à " + y + " " + s + " sous " + dessus);
                }
            });
            check(faux.isEmpty(), faux.size() + " colonnes n'ont pas la surface d'autour : " + tete(faux));
        });
    }

    /** Un trou taillé dans une pente, cave comprise : la surface rendue suit la pente. */
    @GameTest(template = "empty", batch = "depl_monde_pente", timeoutTicks = 400)
    public static void ancienSolEnPenteAvecCave(final GameTestHelper helper)
    {
        final IntBinaryOperator pente = (dx, dz) -> Math.floorDiv(dx, 3);
        banc(helper, pente, banc -> {
            final ServerLevel level = banc.level;
            final Set<BlockPos> trou = new HashSet<>();
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-6, -2, -6), banc.o.offset(6, 8, 6)))
            {
                trou.add(p.immutable());
            }
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-3, -10, -3), banc.o.offset(3, -3, 3)))
            {
                trou.add(p.immutable());
            }
            trou.forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX));
            final SolAncien.Rendu rendu = SolAncien.rendre(level, trou, banc.o.getY());
            final List<String> defauts = SolAncien.controler(level, trou, rendu);
            check(defauts.isEmpty(), defauts.size() + " défauts : " + tete(defauts));
            for (int dx = -6; dx <= 6; dx++)
            {
                for (int dz = -6; dz <= 6; dz++)
                {
                    final int y = Terrain.probe(level, banc.o.getX() + dx, banc.o.getZ() + dz).ground();
                    final int attendu = banc.o.getY() + pente.applyAsInt(dx, dz);
                    check(Math.abs(y - attendu) <= 1, "colonne " + dx + " " + dz + " à " + y + ", la pente est à " + attendu);
                    check(level.getBlockState(new BlockPos(banc.o.getX() + dx, y, banc.o.getZ() + dz)).is(Blocks.GRASS_BLOCK), "sans herbe en " + dx + " " + dz);
                }
            }
        });
    }

    /** À cheval sur la rive d'un lac : l'eau revient dans le lac et ne s'échappe pas ; la rive est de la terre. */
    @GameTest(template = "empty", batch = "depl_monde_eau", timeoutTicks = 400)
    public static void ancienSolAuBordDeLEau(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(0, -5, -20), banc.o.offset(24, 0, 20)))
            {
                level.setBlock(p, (p.getY() == banc.o.getY() - 5 ? Blocks.SAND : Blocks.WATER).defaultBlockState(), DRAPEAUX);
            }
            final Set<BlockPos> trou = new HashSet<>();
            for (final BlockPos p : BlockPos.betweenClosed(banc.o.offset(-8, -4, -7), banc.o.offset(8, 6, 7)))
            {
                trou.add(p.immutable());
                level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            final SolAncien.Rendu rendu = SolAncien.rendre(level, trou, banc.o.getY());
            final List<String> defauts = SolAncien.controler(level, trou, rendu);
            check(defauts.isEmpty(), defauts.size() + " défauts : " + tete(defauts));
            check(level.getFluidState(banc.o.offset(7, 0, 0)).isSource() && level.getFluidState(banc.o.offset(7, -3, 0)).isSource(), "le lac n'est pas revenu");
            check(level.getBlockState(banc.o.offset(-7, 0, 0)).is(Blocks.GRASS_BLOCK), "la rive : " + level.getBlockState(banc.o.offset(-7, 0, 0)));
            for (int dx = -8; dx <= 8; dx++)
            {
                for (int dz = -7; dz <= 7; dz++)
                {
                    final BlockPos p = banc.o.offset(dx, 0, dz);
                    check(!level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir(), "surface en " + dx + " " + dz + " : " + level.getBlockState(p));
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sous-sol

    @GameTest(template = "empty", batch = "depl_monde_fosse", timeoutTicks = 400)
    public static void fosseDeCarriere(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding carriere = batir(banc, ModBlocks.blockSimpleQuarry, ORIGINAL, "infrastructure/mineshafts/simplequarry1.blueprint", 1, -22, 6);
            final Blueprint fosse = plan(level, ORIGINAL, "infrastructure/mineshafts/simplequarryshaft1.blueprint");
            final BlockPos origine = carriere.getPosition().below(2).subtract(fosse.getPrimaryBlockOffset());
            final Set<BlockPos> batiment = CaptureBatiment.lire(level, List.of(carriere),
              new Transformation(carriere.getPosition(), carriere.getPosition(), Rotation.NONE, CaptureBatiment.emprise(level, List.of(carriere)))).prises();
            // L'ouvrier a creusé huit couches depuis le haut
            final int couches = 8;
            final Set<BlockPos> creusees = new HashSet<>();
            for (int y = fosse.getSizeY() - 1; y >= fosse.getSizeY() - couches; y--)
            {
                for (int x = 0; x < fosse.getSizeX(); x++)
                {
                    for (int z = 0; z < fosse.getSizeZ(); z++)
                    {
                        final BlockPos p = origine.offset(x, y, z);
                        final BlockState s = fosse.getBlockState(new BlockPos(x, y, z));
                        final boolean repere = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("structurize");
                        if (!batiment.contains(p) && !repere)
                        {
                            level.setBlock(p, s, DRAPEAUX);
                            if (s.isAir())
                            {
                                creusees.add(p);
                            }
                        }
                    }
                }
            }
            check(creusees.size() > 200, "mise en place : " + creusees.size() + " cases creusées");
            final BlockPos vers = carriere.getPosition().offset(42, 0, 2);
            final Fait fait = deplacer(banc, carriere, vers, Rotation.CLOCKWISE_180);
            int fausses = 0;
            for (final BlockPos p : creusees)
            {
                fausses += level.getBlockState(fait.t().deplacer(p)).isAir() ? 0 : 1;
            }
            check(fausses == 0, fausses + " cases de la fosse ne sont pas recreusées sur " + creusees.size());
            int dessous = 0;
            for (int x = 0; x < fosse.getSizeX(); x++)
            {
                for (int z = 0; z < fosse.getSizeZ(); z++)
                {
                    dessous += level.getBlockState(fait.t().deplacer(origine.offset(x, fosse.getSizeY() - couches - 2, z))).isAir() ? 1 : 0;
                }
            }
            check(dessous == 0, dessous + " cases creusées sous la couche atteinte");
        });
    }

    @GameTest(template = "empty", batch = "depl_monde_puits", timeoutTicks = 400)
    public static void puitsDeMine(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final BuildingMiner mine = (BuildingMiner) batir(banc, ModBlocks.blockHutMiner, PACK, "fundamentals/miner1.blueprint", 1, -22, 6);
            final BlockPos echelle = mine.getLadderLocation();
            final BlockPos mur = mine.getCobbleLocation();
            check(echelle != null && mur != null, "mise en place : la mine n'a pas trouvé son échelle");
            final BlockPos v = echelle.subtract(mur);
            final BlockPos centre = echelle.offset(v.multiply(3));
            final int haut = CaptureBatiment.emprise(level, List.of(mine)).minY() - 1;
            final int bas = banc.o.getY() - 20;
            final BlockState barreau = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.getNearest(v.getX(), 0, v.getZ()));
            int premier = echelle.getY();
            while (level.getBlockState(echelle.atY(premier)).is(Blocks.LADDER))
            {
                premier--;
            }
            for (int y = premier; y >= bas; y--)
            {
                for (int dx = -3; dx <= 3; dx++)
                {
                    for (int dz = -3; dz <= 3; dz++)
                    {
                        if (y <= haut)
                        {
                            level.setBlock(centre.offset(dx, 0, dz).atY(y), Blocks.AIR.defaultBlockState(), DRAPEAUX);
                        }
                    }
                }
                level.setBlock(mur.atY(y), Blocks.COBBLESTONE.defaultBlockState(), DRAPEAUX);
                level.setBlock(echelle.atY(y), barreau, DRAPEAUX);
            }
            final Cow vache = EntityType.COW.create(level);
            vache.moveTo(centre.getX() + 0.5, bas, centre.getZ() + 0.5, 0, 0);
            level.addFreshEntity(vache);

            // Un bloc posé par quelqu'un sur le trajet du puits
            final IBuilding b = mine;
            final Transformation t = new Transformation(mine.getPosition(), mine.getPosition().offset(44, 2, 2), Rotation.CLOCKWISE_90,
              CaptureBatiment.emprise(level, List.of(b)));
            final BlockPos gene = t.deplacer(centre).atY(bas + 4);
            final Set<BlockPos> prises = CaptureBatiment.lire(level, List.of(b), t).prises();
            level.setBlock(gene, Blocks.GOLD_BLOCK.defaultBlockState(), DRAPEAUX);
            check(SousSol.lire(level, List.of(b), t, prises).occupe(level, banc.ville, List.of(b), prises), "un bloc sur le trajet du puits n'est pas vu");
            level.setBlock(gene, Blocks.STONE.defaultBlockState(), DRAPEAUX);

            final Fait fait = deplacer(banc, mine, t.nouvelleAncre(), t.rotation());
            final BlockPos e2 = fait.t().deplacer(echelle);
            for (int y = bas; y <= e2.getY(); y++)
            {
                check(level.getBlockState(e2.atY(y)).is(Blocks.LADDER), "échelle coupée à " + y + " : " + level.getBlockState(e2.atY(y)));
            }
            check(!level.getBlockState(e2.atY(bas - 1)).is(Blocks.LADDER), "le puits descend plus bas qu'avant");
            final BlockPos c2 = fait.t().deplacer(centre);
            check(level.getBlockState(c2.atY(bas)).isAir() && level.getBlockState(c2.atY(bas - 1)).is(Blocks.STONE), "fond du puits : "
              + level.getBlockState(c2.atY(bas)) + " sur " + level.getBlockState(c2.atY(bas - 1)));
            check(Math.abs(vache.getX() - c2.getX() - 0.5) < 0.1 && Math.abs(vache.getY() - bas) < 0.1, "la vache du puits est en " + vache.position());
            for (int y = bas; y <= haut; y++)
            {
                final BlockState s = level.getBlockState(centre.atY(y));
                check(Terrain.natural(s) && s.isCollisionShapeFullBlock(level, centre.atY(y)), "l'ancien puits n'est pas rebouché à " + y + " : " + s);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Personnes

    @GameTest(template = "empty", batch = "depl_monde_gens", timeoutTicks = 400)
    public static void gensDegagesOuEmmenes(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BlockPos vers = maison.getPosition().offset(38, 0, 4);
            final List<BlockPos> libres = casesLibres(level, maison);
            final BlockPos lit = lit(level, maison);

            final ICitizenData data = banc.ville.getCitizenManager().createAndRegisterCivilianData();
            banc.ville.getCitizenManager().spawnOrCreateCivilian(data, level, libres.get(0), true);
            final AbstractEntityCitizen habitant = data.getEntity().orElseThrow();
            habitant.moveTo(lit.getX() + 0.5, lit.getY() + 0.6, lit.getZ() + 0.5);
            habitant.getCitizenSleepHandler().trySleep(lit);
            check(habitant.isSleeping(), "mise en place : l'habitant ne dort pas");

            final Vec3 dans = Vec3.atBottomCenterOf(libres.get(1));
            final ServerPlayer dedans = banc.joueur(new GameProfile(UUID.randomUUID(), "depl_dedans"));
            dedans.teleportTo(level, dans.x, dans.y, dans.z, 30, 0);
            dedans.setRespawnPosition(level.dimension(), lit, 90, false, false);
            final ItemEntity objet = new ItemEntity(level, dans.x, dans.y, dans.z, new ItemStack(Items.APPLE, 3), 0, 0, 0);
            level.addFreshEntity(objet);

            final Vec3 arrivee = Vec3.atBottomCenterOf(vers.atY(banc.o.getY() + 1));
            final ServerPlayer gene = banc.joueur(new GameProfile(UUID.randomUUID(), "depl_gene"));
            gene.teleportTo(level, arrivee.x + 1, arrivee.y, arrivee.z, 0, 0);
            final Cow vache = EntityType.COW.create(level);
            vache.moveTo(arrivee.x, arrivee.y, arrivee.z, 0, 0);
            level.addFreshEntity(vache);

            final Fait fait = deplacer(banc, maison, vers, Rotation.CLOCKWISE_90);
            final Transformation t = fait.t();
            check(dedans.position().distanceTo(t.deplacer(dans)) < 0.1 && Mth.degreesDifferenceAbs(dedans.getYRot(), 120) < 1,
              "le joueur du dedans est en " + dedans.position() + " vers " + dedans.getYRot() + ", attendu " + t.deplacer(dans));
            check(objet.isAlive() && objet.position().distanceTo(t.deplacer(dans)) < 0.1, "l'objet au sol est en " + objet.position());
            check(t.deplacer(lit).equals(dedans.getRespawnPosition()) && Mth.degreesDifferenceAbs(dedans.getRespawnAngle(), 180) < 1,
              "lit de réapparition : " + dedans.getRespawnPosition() + " " + dedans.getRespawnAngle());
            check(level.getBlockState(dedans.getRespawnPosition()).getBlock() instanceof BedBlock, "le point de réapparition n'est pas sur le lit");
            check(!habitant.isSleeping() && habitant.isAlive(), "l'habitant dort encore");
            check(!level.getBlockState(t.deplacer(lit)).getValue(BedBlock.OCCUPIED), "le lit est resté occupé");
            for (final Entity e : List.of(habitant, dedans, gene, vache))
            {
                check(!level.getBlockCollisions(e, e.getBoundingBox().deflate(0.01)).iterator().hasNext(), e.getName().getString() + " est pris dans un bloc en " + e.position());
            }
            for (final Entity e : List.of(gene, vache))
            {
                check(!AABB.of(t.empriseArrivee()).intersects(e.getBoundingBox()) && !level.getBlockState(e.blockPosition().below()).isAir()
                        && cielLibre(level, e.blockPosition()), e.getName().getString() + " n'est pas dehors, au sol : " + e.position());
            }
            objet.discard();
        });
    }

    private static BlockPos lit(final ServerLevel level, final IBuilding b)
    {
        final BoundingBox e = CaptureBatiment.emprise(level, List.of(b));
        for (final BlockPos p : BlockPos.betweenClosed(e.minX(), e.minY(), e.minZ(), e.maxX(), e.maxY(), e.maxZ()))
        {
            final BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.BEDS) && s.getValue(BedBlock.PART) == BedPart.HEAD)
            {
                return p.immutable();
            }
        }
        throw new GameTestAssertException("pas de lit dans la maison");
    }

    /** Déconnecté dans la maison, déconnecté à l'arrivée, parti dans une autre dimension, et l'hôte après une restauration. */
    @GameTest(template = "empty", batch = "depl_monde_absents", timeoutTicks = 400)
    public static void joueursAbsents(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            final IBuilding maison = batir(banc, ModBlocks.blockHutHome, PACK, MAISON, 1, -20, 6);
            final BlockPos vers = maison.getPosition().offset(38, 0, 4);
            final BlockPos lit = lit(level, maison);
            final Vec3 dans = Vec3.atBottomCenterOf(casesLibres(level, maison).get(1));

            final GameProfile absent = new GameProfile(UUID.randomUUID(), "depl_absent");
            final ServerPlayer a = banc.joueur(absent);
            a.teleportTo(level, dans.x, dans.y, dans.z, 0, 0);
            a.setRespawnPosition(level.dimension(), lit, 0, false, false);
            banc.partir(a);
            final GameProfile mur = new GameProfile(UUID.randomUUID(), "depl_mur");
            final ServerPlayer m = banc.joueur(mur);
            m.teleportTo(level, vers.getX() + 0.5, banc.o.getY() + 1, vers.getZ() + 0.5, 0, 0);
            banc.partir(m);
            final ServerPlayer ailleurs = banc.joueur(new GameProfile(UUID.randomUUID(), "depl_ailleurs"));
            ailleurs.setRespawnPosition(level.dimension(), lit, 0, false, false);
            ailleurs.teleportTo(level, dans.x, dans.y, dans.z, 0, 0);
            final ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            ailleurs.teleportTo(nether, 0.5, 200, 0.5, 0, 0);

            final Fait fait = deplacer(banc, maison, vers, Rotation.COUNTERCLOCKWISE_90);
            final Transformation t = fait.t();
            final Vec3 attendu = t.deplacer(dans);

            final ServerPlayer a2 = banc.joueur(absent);
            check(a2.position().distanceTo(attendu) < 0.1, "l'absent revient en " + a2.position() + ", attendu " + attendu);
            check(t.deplacer(lit).equals(a2.getRespawnPosition()), "lit de l'absent : " + a2.getRespawnPosition());
            banc.partir(a2);
            final ServerPlayer a3 = banc.joueur(absent);
            check(a3.position().distanceTo(attendu) < 0.1, "déplacé deux fois : " + a3.position());

            final ServerPlayer m2 = banc.joueur(mur);
            check(!t.empriseArrivee().isInside(m2.blockPosition()), "l'absent de l'arrivée est dans les murs : " + m2.position());

            check(t.deplacer(lit).equals(ailleurs.getRespawnPosition()), "lit de celui qui est ailleurs : " + ailleurs.getRespawnPosition());
            ailleurs.teleportTo(level, dans.x, dans.y, dans.z, 0, 0);
            check(ailleurs.position().distanceTo(attendu) < 0.1, "retour d'une autre dimension en " + ailleurs.position());

            // La coupure pendant le déplacement suivant : le monde revient, l'hôte non
            final DeplacementsData donnees = DeplacementsData.get(level.getServer());
            final Transformation rate = new Transformation(vers, vers.east(500), Rotation.COUNTERCLOCKWISE_90, t.empriseArrivee()).inverse();
            final Vec3 avantCoupure = rate.inverse().deplacer(a3.position());
            final Path monde = level.getServer().getWorldPath(LevelResource.ROOT);
            final Method ecrire = CopieDeSecours.class.getDeclaredMethod("ecrireNote", Path.class, CopieDeSecours.Note.class);
            ecrire.setAccessible(true);
            ecrire.invoke(null, monde, new CopieDeSecours.Note(donnees.prochain(), level.dimension(), rate));
            final CompoundTag vus = a3.getPersistentData().getCompound("PlayerPersisted").getCompound("interregne_deplacements");
            for (final String quoi : List.of("positions", "lits"))
            {
                vus.getCompound(quoi).putInt(level.dimension().location().toString(), donnees.prochain());
            }
            level.getChunkAt(BlockPos.containing(avantCoupure));
            banc.partir(a3);
            final ServerPlayer hote = banc.joueur(absent);
            check(hote.position().distanceTo(avantCoupure) < 0.1, "l'hôte après restauration est en " + hote.position() + ", attendu " + avantCoupure);
            check(CopieDeSecours.note(monde) == null, "la note de restauration n'est pas effacée");
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Blocs du joueur

    /** Rien n'est signalé dans un bâtiment neuf, en prairie comme en forêt ; trois blocs ajoutés, trois signalés. */
    @GameTest(template = "empty", batch = "depl_monde_blocs", timeoutTicks = 600)
    public static void blocsDuJoueurSansFausseAlerte(final GameTestHelper helper)
    {
        banc(helper, PLAT, banc -> {
            final ServerLevel level = banc.level;
            foret(level, banc.o);
            final List<String> faux = new ArrayList<>();
            for (final Neuf n : List.of(
              new Neuf(ModBlocks.blockHutHome, PACK, MAISON, 1),
              new Neuf(ModBlocks.blockHutMiner, PACK, "fundamentals/miner1.blueprint", 1),
              new Neuf(ModBlocks.blockHutLumberjack, PACK, "fundamentals/lumberjack1.blueprint", 1),
              new Neuf(ModBlocks.blockHutBeekeeper, PACK, "agriculture/husbandry/beekeeper1.blueprint", 1),
              new Neuf(ModBlocks.blockHutCowboy, PACK, "agriculture/husbandry/cowboy1.blueprint", 1),
              new Neuf(ModBlocks.blockHutBlacksmith, PACK, "craftsmanship/metallurgy/blacksmith1.blueprint", 1),
              new Neuf(ModBlocks.blockHutWareHouse, PACK, "craftsmanship/storage/warehouse1.blueprint", 1),
              new Neuf(ModBlocks.blockHutEnchanter, PACK, "mystic/enchanter1.blueprint", 1),
              new Neuf(ModBlocks.blockHutTavern, PACK, "fundamentals/tavern1.blueprint", 1),
              new Neuf(ModBlocks.blockSimpleQuarry, ORIGINAL, "infrastructure/mineshafts/simplequarry1.blueprint", 1),
              new Neuf(Crates.DEPOT.get(), NOTRE, "regions/depot3.blueprint", 3)))
            {
                final IBuilding b = batir(banc, n.bloc(), n.pack(), n.chemin(), n.niveau(), 0, 8);
                if (b instanceof BuildingDepotRegional depot)
                {
                    DepotDecor.refresh(level, depot);
                }
                final List<IBuilding> ensemble = CaptureBatiment.ensemble(b);
                final List<BlockPos> trouves = BlocsDuJoueur.chercher(level, ensemble);
                if (!trouves.isEmpty())
                {
                    faux.add(n.chemin() + " : " + trouves.size() + " " + trouves.stream().map(p -> BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString())
                                                                         .distinct().limit(6).toList());
                }
                if (n.chemin().equals(MAISON))
                {
                    final List<BlockPos> libres = casesLibres(level, b);
                    level.setBlock(libres.get(0), Blocks.CRAFTING_TABLE.defaultBlockState(), DRAPEAUX);
                    level.setBlock(libres.get(1), Blocks.GOLD_BLOCK.defaultBlockState(), DRAPEAUX);
                    level.setBlock(libres.get(2), Blocks.CHEST.defaultBlockState(), DRAPEAUX);
                    final Set<BlockPos> vus = new HashSet<>(BlocsDuJoueur.chercher(level, ensemble));
                    vus.removeAll(trouves);
                    check(vus.equals(Set.of(libres.get(0), libres.get(1), libres.get(2))), "blocs ajoutés vus : " + vus);
                }
                final Transformation sur = new Transformation(b.getPosition(), b.getPosition(), Rotation.NONE, CaptureBatiment.emprise(level, ensemble));
                CaptureBatiment.preparer(level, ensemble, sur.emprise());
                final CaptureBatiment c = CaptureBatiment.lire(level, ensemble, sur);
                c.retirer(level);
                SolAncien.rendre(level, c.prises(), c.plateau());
                if (b instanceof BuildingBeekeeper rucher)
                {
                    // Ses ruches sont dehors : le bâtiment suivant de l'essai se pose dessus
                    check(!rucher.getHives().isEmpty(), "mise en place : un rucher sans ruche");
                    rucher.getHives().forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), DRAPEAUX));
                }
                ensemble.forEach(x -> banc.ville.getBuildingManager().removeBuilding(x, Set.of()));
            }
            check(faux.isEmpty(), "fausses alertes : " + faux);
        });
    }

    private record Neuf(Block bloc, String pack, String chemin, int niveau)
    {
    }

    /** Un chêne tous les 7 blocs, des herbes et des fleurs entre eux. */
    private static void foret(final ServerLevel level, final BlockPos o)
    {
        for (int dx = -R + 4; dx <= R - 4; dx++)
        {
            for (int dz = -R + 10; dz <= R - 4; dz++)
            {
                final BlockPos pied = o.offset(dx, 1, dz);
                if (Math.floorMod(dx, 7) == 0 && Math.floorMod(dz, 7) == 0)
                {
                    for (int dy = 0; dy < 5; dy++)
                    {
                        level.setBlock(pied.above(dy), Blocks.OAK_LOG.defaultBlockState(), DRAPEAUX);
                    }
                    for (final BlockPos f : BlockPos.betweenClosed(pied.offset(-2, 3, -2), pied.offset(2, 6, 2)))
                    {
                        if (level.getBlockState(f).isAir())
                        {
                            level.setBlock(f, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), DRAPEAUX);
                        }
                    }
                }
                else if (Math.floorMod(dx * 5 + dz * 3, 11) == 0)
                {
                    level.setBlock(pied, (dx % 2 == 0 ? Blocks.SHORT_GRASS : Blocks.POPPY).defaultBlockState(), DRAPEAUX);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dépôt

    /** Le moulin démonté sans rien lâcher et remonté, aux quatre rotations, une fois ses ailes devenues une structure mobile. */
    @GameTest(template = "empty", batch = "depl_monde_moulin", timeoutTicks = 900)
    public static void moulinDuDepotRemonte(final GameTestHelper helper)
    {
        StructurePacks.waitUntilFinishedLoading();
        final BlockPos o = helper.absolutePos(BlockPos.ZERO).above(ALTITUDE);
        final Banc banc = new Banc(helper, o);
        banc.forcer(true);
        final IBuilding[] depot = new IBuilding[1];
        final Rotation[] tours = {Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90, Rotation.NONE};
        helper.runAfterDelay(PRET, () -> gardee(banc, () -> {
            terrain(banc.level, o, PLAT);
            banc.ville = ville(banc);
            banc.maire.teleportTo(banc.level, o.getX() - R + 1.5, o.getY() + 1, o.getZ() + R - 0.5, 0, 0);
            depot[0] = batir(banc, Crates.DEPOT.get(), NOTRE, "regions/depot3.blueprint", 3, -22, 8);
            DepotDecor.refresh(banc.level, (BuildingDepotRegional) depot[0]);
        }));
        for (int i = 0; i < tours.length; i++)
        {
            final int n = i;
            helper.runAfterDelay(PRET + 40 + 60L * i, () -> gardee(banc, () -> {
                moulinDebout(banc, (BuildingDepotRegional) depot[0], "avant le tour " + tours[n]);
                final Set<BlockPos> decor = DepotDecor.positions(banc.level, (BuildingDepotRegional) depot[0]);
                final Fait fait = deplacer(banc, depot[0], depot[0].getPosition().offset(n % 2 == 0 ? 44 : -44, 0, 0), tours[n]);
                for (final BlockPos p : decor)
                {
                    check(!create(banc.level.getBlockState(p)), "reste du moulin en " + p.toShortString() + " : " + banc.level.getBlockState(p));
                }
                check(contraptions(banc) == 0, "les ailes tournent encore à l'ancienne place");
                DepotDecor.refresh(banc.level, (BuildingDepotRegional) depot[0]);
                final Set<BlockPos> attendu = new HashSet<>();
                decor.forEach(p -> attendu.add(fait.t().deplacer(p)));
                check(DepotDecor.positions(banc.level, (BuildingDepotRegional) depot[0]).equals(attendu), "le décor n'a pas tourné avec le Dépôt : " + tours[n]);
            }));
        }
        helper.runAfterDelay(PRET + 40 + 60L * tours.length, () -> gardee(banc, () -> {
            moulinDebout(banc, (BuildingDepotRegional) depot[0], "à la fin");
            check(banc.butin() == 0, "butin du moulin : " + banc.butin());
            banc.fermer();
            helper.succeed();
        }));
    }

    private static void gardee(final Banc banc, final Runnable etape)
    {
        try
        {
            etape.run();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("DeplacementMondeTests", e);
            banc.fermer();
            throw e instanceof GameTestAssertException ? e : new GameTestAssertException(e.toString());
        }
    }

    private static boolean create(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("create");
    }

    private static int contraptions(final Banc banc)
    {
        return banc.level.getEntities((Entity) null, banc.zone(), e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("create")).size();
    }

    private static void moulinDebout(final Banc banc, final BuildingDepotRegional depot, final String quand)
    {
        final Set<BlockPos> decor = DepotDecor.positions(banc.level, depot);
        final long paliers = decor.stream().filter(p -> BuiltInRegistries.BLOCK.getKey(banc.level.getBlockState(p).getBlock()).getPath().equals("windmill_bearing")).count();
        check(paliers == 1, quand + " : " + paliers + " palier de moulin");
        check(contraptions(banc) == 1, quand + " : " + contraptions(banc) + " roue d'ailes");
        final long courroies = decor.stream().filter(p -> BuiltInRegistries.BLOCK.getKey(banc.level.getBlockState(p).getBlock()).getPath().equals("belt")).count();
        check(courroies > 0, quand + " : la courroie a disparu");
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }
}
