package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.entity.pathfinding.navigation.AbstractAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.walls.WallBlocks;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The portcullises of the town walls ({@link Herses}), on a real town with a real wall: a straight one with a gate in its
 * middle, along x or along z, the town hall well behind it.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class HersesTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int BOUT = 16;
    private static final int LARGE = 14;
    /** From the click to the blocks shut: the fall, and a margin. */
    private static final int FERME = 12;
    /** From a war or a peace to the blocks: the second between two looks, the fall, and a margin. */
    private static final int GUERRE = 45;

    private HersesTests()
    {
    }

    /** The scene: « along » the wall, « across » it, the town at the negative across. */
    private record Scene(GameTestHelper helper, ServerLevel level, boolean selonX, ServerPlayer maire, ServerPlayer etranger, IColony ville, List<Entity> entites)
    {
        BlockPos en(final int along, final int y, final int across)
        {
            return helper.absolutePos(selonX ? new BlockPos(along, y, across) : new BlockPos(across, y, along));
        }

        /** How far out of the gate's middle, positive outside. */
        double dehors(final Entity entity)
        {
            final Vec3 milieu = herse().pied().getBottomCenter();
            return selonX ? entity.getZ() - milieu.z : entity.getX() - milieu.x;
        }

        Vec3 passage(final double along, final double across)
        {
            final Vec3 milieu = herse().pied().getBottomCenter();
            return selonX ? milieu.add(along, 0, across) : milieu.add(across, 0, along);
        }

        Herses.Herse herse()
        {
            final List<Herses.Herse> toutes = Herses.toutes(level.getServer(), ville);
            helper.assertTrue(toutes.size() == 1, toutes.size() + " herses, 1 attendue");
            return toutes.getFirst();
        }

        /** The first wall is always of level 1, then one level at a time. */
        void batir(final int niveau)
        {
            final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(ville);
            for (int n = mur == null ? 1 : mur.level() + 1; n <= niveau; n++)
            {
                lancer(n);
                finir();
            }
        }

        void lancer(final int niveau)
        {
            final BlockPos a = en(-BOUT, 0, 0);
            final BlockPos b = en(BOUT, 0, 0);
            final BlockPos porte = en(0, 0, 0);
            Walls.build(maire, new WallBuildPayload(ville.getID(),
              WallTrace.flat(List.of(new WallTrace.Point(a.getX(), a.getZ()), new WallTrace.Point(b.getX(), b.getZ()))),
              WallTrace.flat(List.of(new WallTrace.Point(porte.getX(), porte.getZ()))), false, niveau));
        }

        void finir()
        {
            final ConstructionManager.SiteView site = ConstructionManager.sitesOf(ville).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
            helper.assertTrue(site != null, "aucun chantier de muraille : " + Walls.dernierRefus());
            helper.assertTrue(ConstructionManager.finishNow(ville, site.anchor()), "le chantier de muraille n'a pas fini");
        }

        /** A real right click, through every handler between the player and the block. */
        void clic(final ServerPlayer player)
        {
            clic(player, 2, ItemStack.EMPTY);
        }

        /** The same, from there across the wall and with that in hand; mounted, he stays where he is. */
        void clic(final ServerPlayer player, final double across, final ItemStack main)
        {
            final Vec3 at = passage(0, across);
            if (!player.isPassenger())
            {
                player.teleportTo(level, at.x, at.y, at.z, 0, 0);
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            final BlockPos vise = herse().pied().above();
            player.gameMode.useItemOn(player, level, main, InteractionHand.MAIN_HAND, new BlockHitResult(vise.getCenter(), selonX ? Direction.SOUTH : Direction.EAST, vise, false));
        }

        void etat(final Boolean ouverte, final String quand)
        {
            final Boolean vu = Herses.ouverte(level, herse());
            helper.assertTrue(java.util.Objects.equals(ouverte, vu), quand + " : porte " + (vu == null ? "absente" : vu ? "ouverte" : "fermée"));
        }

        <E extends Entity> E poser(final E entity, final double along, final double across)
        {
            final Vec3 at = passage(along, across);
            entity.moveTo(at.x, at.y, at.z, 0, 0);
            level.addFreshEntity(entity);
            entites.add(entity);
            return entity;
        }

        AbstractEntityCitizen habitant()
        {
            final ICitizenData data = ville.getCitizenManager().createAndRegisterCivilianData();
            ville.getCitizenManager().spawnOrCreateCivilian(data, level, en(0, 1, -10), true);
            final AbstractEntityCitizen habitant = data.getEntity().orElse(null);
            helper.assertTrue(habitant != null, "aucun habitant n'est apparu");
            entites.add(habitant);
            return habitant;
        }

        /** Pushes it across the gate by its own collisions, from outside in, and says where it ended. */
        double pousser(final Entity entity)
        {
            final Vec3 depart = passage(0, 1.5);
            entity.setPos(depart.x, depart.y, depart.z);
            final Vec3 arrivee = passage(0, -1.5);
            entity.move(MoverType.SELF, new Vec3(arrivee.x - depart.x, 0, arrivee.z - depart.z));
            return dehors(entity);
        }

        void vider()
        {
            entites.forEach(Entity::discard);
            Wars.get(level.getServer()).removeColony(ville.getID());
            WallRegistry.get(level.getServer()).remove(ville);
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            sol(this.helper, selonX, true);
            level.setBlock(en(4, 1, -48), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(en(4, 0, -48), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(en(0, 0, 0)).inflate(60)).forEach(Entity::discard);
            ArenaSessionTests.leave(maire);
            ArenaSessionTests.leave(etranger);
        }
    }

    private static void sol(final GameTestHelper helper, final boolean selonX, final boolean vide)
    {
        sol(helper, BlockPos.ZERO, selonX, vide);
    }

    /** A strip of meadow one block over the test world's own ground; {@code vide} gives that ground back, not a hole for the next test. */
    static void sol(final GameTestHelper helper, final BlockPos ici, final boolean selonX, final boolean vide)
    {
        for (int along = -BOUT - 8; along <= BOUT + 8; along++)
        {
            for (int across = -LARGE; across <= LARGE; across++)
            {
                for (int y = -4; y <= 26; y++)
                {
                    final int dessus = vide ? -1 : 0;
                    final BlockState state = (y > dessus ? Blocks.AIR : y == dessus ? Blocks.GRASS_BLOCK : y == -4 ? Blocks.BEDROCK : Blocks.DIRT).defaultBlockState();
                    helper.getLevel().setBlock(helper.absolutePos(ici.offset(selonX ? new BlockPos(along, y, across) : new BlockPos(across, y, along))), state,
                      Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
    }

    private static Scene scene(final GameTestHelper helper, final boolean selonX)
    {
        final int n = NEXT.incrementAndGet();
        sol(helper, selonX, false);
        final ServerPlayer maire = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "herse_m" + n));
        maire.setGameMode(GameType.CREATIVE);
        final ServerPlayer etranger = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "herse_e" + n));
        final BlockPos hall = selonX ? new BlockPos(4, 1, -48) : new BlockPos(-48, 1, 4);
        final BlockPos at = helper.absolutePos(hall);
        maire.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 0, 0);
        etranger.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 0, 0);
        final IColony ville = AdminTests.town(helper, maire, "Herse " + n, hall);
        ville.getBuildingManager().getTownHall().setBuildingLevel(5);
        return new Scene(helper, helper.getLevel(), selonX, maire, etranger, ville, new ArrayList<>());
    }

    /** Runs each step at its tick; whatever fails, nothing is left for the next test. */
    private static void derouler(final Scene s, final Map<Integer, Runnable> etapes)
    {
        final boolean[] fini = {false};
        final int dernier = etapes.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
        etapes.forEach((tick, etape) -> {
            final Runnable pas = () -> {
                if (fini[0])
                {
                    return;
                }
                try
                {
                    etape.run();
                }
                catch (final RuntimeException e)
                {
                    fini[0] = true;
                    s.vider();
                    throw e;
                }
                if (tick == dernier)
                {
                    fini[0] = true;
                    s.vider();
                    s.helper().succeed();
                }
            };
            if (tick == 0)
            {
                pas.run();
            }
            else
            {
                s.helper().runAfterDelay(tick, pas);
            }
        });
    }

    // --- Real gates, five levels, two ways round ---

    @GameTest(template = "empty", batch = "herses_niveaux_x", timeoutTicks = 400)
    public static void uneVraieHerseAuxCinqNiveauxDansUnMurEnX(final GameTestHelper helper)
    {
        niveaux(helper, true);
    }

    @GameTest(template = "empty", batch = "herses_niveaux_z", timeoutTicks = 400)
    public static void uneVraieHerseAuxCinqNiveauxDansUnMurEnZ(final GameTestHelper helper)
    {
        niveaux(helper, false);
    }

    private static void niveaux(final GameTestHelper helper, final boolean selonX)
    {
        final Scene s = scene(helper, selonX);
        final int[] rangs = {3, 4, 6, 8, 8};
        final Map<Integer, Runnable> etapes = new java.util.TreeMap<>();
        for (int n = 1; n <= 5; n++)
        {
            final int niveau = n;
            etapes.put((n - 1) * 50, () -> {
                s.batir(niveau);
                final Herses.Herse herse = s.herse();
                helper.assertTrue(herse.hauteur() == rangs[niveau - 1] && herse.selonX() == selonX && herse.interieur() == -1, "niveau " + niveau + " : " + herse);
                blocs(s, niveau, true);
                libre(s, niveau, true);
                facade(s, niveau);
                if (niveau == 5)
                {
                    final BlockState dessus = s.level().getBlockState(herse.pied().above(herse.hauteur()));
                    helper.assertTrue(WallBlocks.isWallBlock(dessus) && !(dessus.getBlock() instanceof AbstractBlockGate), "au-dessus de la herse, pas de mur : " + dessus);
                }
                s.clic(s.maire());
            });
            etapes.put((n - 1) * 50 + FERME, () -> {
                blocs(s, niveau, false);
                libre(s, niveau, false);
                s.clic(s.maire());
                blocs(s, niveau, true);
            });
        }
        derouler(s, etapes);
    }

    /** One block behind the outer face: the turrets stand beside it and one further out, the open ground begins at the next. */
    private static void facade(final Scene s, final int niveau)
    {
        for (final int cote : new int[] {-2, 2})
        {
            for (int dehors = 0; dehors <= 2; dehors++)
            {
                final BlockState state = s.level().getBlockState(BlockPos.containing(s.passage(cote, dehors)));
                s.helper().assertTrue(WallBlocks.isWallBlock(state) == (dehors < 2), "niveau " + niveau + ", à " + dehors + " blocs devant la herse, côté " + cote + " : " + state);
            }
        }
        // The assault still breaks in at the middle of the wall
        final BlockPos breche = Herses.viser(s.level(), s.ville(), s.en(3, 0, 0), java.util.function.Function.<BlockPos>identity(), (centre, ax, az, ox, oz) -> centre);
        final BlockPos milieu = s.en(0, 0, 1);
        s.helper().assertTrue(breche.getX() == milieu.getX() && breche.getZ() == milieu.getZ(), "niveau " + niveau + " : l'assaut vise " + breche.subtract(milieu).toShortString() + " à côté");
    }

    private static void blocs(final Scene s, final int niveau, final boolean ouverte)
    {
        final Herses.Herse herse = s.herse();
        for (final BlockPos pos : herse.blocs())
        {
            final BlockState state = s.level().getBlockState(pos);
            final String ou = "niveau " + niveau + ", " + pos.subtract(herse.pied()).toShortString() + " : " + state;
            s.helper().assertTrue(state.is(niveau == 1 ? com.minecolonies.api.blocks.ModBlocks.blockWoodenGate : com.minecolonies.api.blocks.ModBlocks.blockIronGate), ou);
            final boolean haut = pos.getY() == herse.pied().getY() + herse.hauteur() - 1;
            s.helper().assertTrue(state.getValue(DoorBlock.OPEN) == (ouverte && !haut), ou);
            s.helper().assertTrue(!haut || state.getValue(DoorBlock.HINGE) == (ouverte ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT), ou);
            s.helper().assertTrue(state.getValue(DoorBlock.FACING).getAxis() == (s.selonX() ? Direction.Axis.Z : Direction.Axis.X), ou);
        }
        s.helper().assertTrue(Herses.toutes(s.level().getServer(), s.ville()).size() == 1, "une herse de trop");
    }

    /** A player fits through each of its three columns, or through none. */
    private static void libre(final Scene s, final int niveau, final boolean ouverte)
    {
        for (int along = -1; along <= 1; along++)
        {
            s.helper().assertTrue(s.level().noCollision(s.etranger(), s.etranger().getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(s.passage(along, 0))) == ouverte,
              "niveau " + niveau + ", colonne " + along + " : passage " + (ouverte ? "bouché" : "libre"));
        }
    }

    // --- Who opens and shuts it ---

    @GameTest(template = "empty", batch = "herses_membre", timeoutTicks = 200)
    public static void seulUnMembreOuvreEtFerme(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.clic(s.etranger());
        }, FERME, () -> {
            s.etat(true, "clic d'un étranger sur une porte ouverte");
            s.clic(s.maire());
            s.etat(true, "la herse tombe encore");
        }, 2 * FERME, () -> {
            s.etat(false, "clic d'un membre");
            s.clic(s.etranger());
            s.etat(false, "clic d'un étranger sur une porte fermée");
        }, 3 * FERME, () -> {
            s.etat(false, "clic d'un étranger, un peu après");
            s.clic(s.maire());
            s.etat(true, "second clic d'un membre");
        }, 5 * FERME, () -> s.etat(true, "un peu après")));
    }

    /** The click sent from further than the hand reaches: as far as the hint shows it, not further, not through a wall, not a stranger's. */
    @GameTest(template = "empty", batch = "herses_loin", timeoutTicks = 200)
    public static void unMembreLActionneAHuitBlocs(final GameTestHelper helper)
    {
        final Scene s = scene(helper, false);
        final ServerLevel level = helper.getLevel();
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.etranger().setGameMode(GameType.SURVIVAL);
            deLoin(s, s.etranger(), 7.5);
            deLoin(s, s.maire(), 10);
        }, FERME, () -> {
            s.etat(true, "clic d'un étranger, puis d'un membre à 10 blocs");
            deLoin(s, s.maire(), 7.5);
        }, 2 * FERME, () -> {
            s.etat(false, "clic d'un membre à 7,5 blocs");
            for (int y = 0; y < 3; y++)
            {
                level.setBlock(BlockPos.containing(s.passage(0, 4)).above(y), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            deLoin(s, s.maire(), 7.5);
            s.etat(false, "clic à travers un bloc");
            for (int y = 0; y < 3; y++)
            {
                level.setBlock(BlockPos.containing(s.passage(0, 4)).above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            deLoin(s, s.maire(), -7.5);
            s.etat(true, "clic du dedans, à 7,5 blocs");
        }));
    }

    private static void deLoin(final Scene s, final ServerPlayer player, final double across)
    {
        final Vec3 at = s.passage(0, across);
        player.teleportTo(s.level(), at.x, at.y, at.z, 0, 0);
        final BlockPos vise = s.herse().pied().above();
        Herses.deLoin(player, new BlockHitResult(vise.getCenter(), s.selonX() ? Direction.SOUTH : Direction.EAST, vise, false));
    }

    /** The wall is being raised a level, its gate shut: its member is not locked in for the length of the works. */
    @GameTest(template = "empty", batch = "herses_chantier", timeoutTicks = 300)
    public static void unMembreOuvrePendantLeChantier(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.clic(s.maire());
        }, FERME, () -> {
            s.etat(false, "fermée par un membre");
            s.lancer(3);
        }, FERME + 2, () -> {
            helper.assertTrue(Walls.building(s.ville()), "mise en place : le chantier est déjà fini");
            s.clic(s.etranger());
            s.etat(false, "clic d'un étranger pendant le chantier");
            s.clic(s.maire());
            s.etat(true, "clic d'un membre pendant le chantier");
        }, 2 * FERME, () -> s.clic(s.maire()), 3 * FERME + 2, () -> {
            helper.assertTrue(Walls.building(s.ville()), "mise en place : le chantier est déjà fini");
            s.etat(false, "second clic pendant le chantier");
            s.finir();
        }, 3 * FERME + GUERRE, () -> {
            s.etat(false, "chantier fini, la porte garde l'état choisi");
            blocs(s, 3, false);
        }));
    }

    @GameTest(template = "empty", batch = "herses_voisin", timeoutTicks = 200)
    public static void unBlocVoisinNeLaRefermePas(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            final BlockPos pied = s.herse().pied();
            // MineColonies' own gate shuts on any of these
            s.level().setBlock(pied.south(), Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
            s.level().setBlock(pied.south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            s.level().setBlock(pied.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            s.etat(true, "blocs posés à côté");
            s.level().setBlock(pied.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            // Its people's « open the door », then « shut it behind me »
            final BlockState state = s.level().getBlockState(pied);
            ((DoorBlock) state.getBlock()).setOpen(null, s.level(), state, pied, false);
            s.etat(true, "ordre d'un habitant");
        }, 2 * FERME, () -> {
            blocs(s, 2, true);
            s.clic(s.maire());
        }, 3 * FERME, () -> {
            s.level().setBlock(s.herse().pied().north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            s.etat(false, "signal de redstone sur une porte fermée");
            // Its foot blown away: what is left still answers its members
            s.level().setBlock(s.herse().pied(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            s.clic(s.maire());
            s.etat(true, "porte entamée, clic d'un membre");
        }));
    }

    /** Somebody not of the town, shut inside: his click sets him outside and the gate stays shut, in peace and at war. */
    @GameTest(template = "empty", batch = "herses_sortie", timeoutTicks = 300)
    public static void unEtrangerEnfermeSortSansOuvrir(final GameTestHelper helper)
    {
        final Scene s = scene(helper, false);
        final ServerLevel level = helper.getLevel();
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.etranger().setGameMode(GameType.SURVIVAL);
            s.clic(s.maire());
        }, FERME, () -> {
            s.etat(false, "fermée par un membre");
            s.clic(s.etranger(), -2, ItemStack.EMPTY);
            sorti(s, s.etranger(), "en paix");
            s.clic(s.etranger(), 2, ItemStack.EMPTY);
            helper.assertTrue(Math.abs(s.dehors(s.etranger()) - 2) < 0.01, "du dehors, un clic déplace l'étranger : " + s.dehors(s.etranger()));
            s.etat(false, "clic du dehors");
            // MineColonies' rights shut every block to whoever holds food
            s.clic(s.etranger(), -2, new ItemStack(Items.APPLE));
            sorti(s, s.etranger(), "une pomme en main");
            // Mounted, both go
            final Horse cheval = s.poser(EntityType.HORSE.create(level), 0, -2.5);
            cheval.setNoAi(true);
            cheval.setTamed(true);
            cheval.equipSaddle(new ItemStack(Items.SADDLE), null);
            final Vec3 dedans = s.passage(0, -2.5);
            s.etranger().teleportTo(level, dedans.x, dedans.y, dedans.z, 0, 0);
            helper.assertTrue(s.etranger().startRiding(cheval, true), "l'étranger ne monte pas à cheval");
            s.clic(s.etranger(), -2.5, ItemStack.EMPTY);
            helper.assertTrue(s.etranger().getVehicle() == cheval, "l'étranger a perdu son cheval");
            sorti(s, cheval, "à cheval");
            helper.assertTrue(s.dehors(s.etranger()) > 0.2, "le cavalier est resté dedans");
            s.etranger().stopRiding();
            cheval.discard();
            // Lava before the gate, then a wall: past them, on the ground
            for (int along = -1; along <= 1; along++)
            {
                final BlockPos la = BlockPos.containing(s.passage(along, 1));
                level.setBlock(la, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                for (int y = 0; y < 5; y++)
                {
                    level.setBlock(BlockPos.containing(s.passage(along, 2)).above(y), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            s.clic(s.etranger(), -2, ItemStack.EMPTY);
            sorti(s, s.etranger(), "de la lave devant la porte");
            for (int along = -1; along <= 1; along++)
            {
                level.setBlock(BlockPos.containing(s.passage(along, 1)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = 0; y < 5; y++)
                {
                    level.setBlock(BlockPos.containing(s.passage(along, 2)).above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            Wars.get(level.getServer()).declare(9_000_001, s.ville().getID(), level.getServer().overworld().getGameTime());
        }, FERME + GUERRE, () -> {
            s.etat(false, "guerre");
            s.clic(s.etranger(), -2, ItemStack.EMPTY);
            sorti(s, s.etranger(), "en guerre");
            s.clic(s.etranger(), 2, ItemStack.EMPTY);
            s.etat(false, "en guerre, clic du dehors");
            // A member, inside or out, opens it and stays where he is
            s.clic(s.maire(), -2, ItemStack.EMPTY);
            s.etat(true, "clic d'un membre du dedans");
            helper.assertTrue(Math.abs(s.dehors(s.maire()) + 2) < 0.01, "le clic d'un membre le déplace : " + s.dehors(s.maire()));
            // Open, a stranger just walks through
            s.clic(s.etranger(), -2, ItemStack.EMPTY);
            helper.assertTrue(Math.abs(s.dehors(s.etranger()) + 2) < 0.01, "porte ouverte, un clic déplace l'étranger : " + s.dehors(s.etranger()));
            s.etat(true, "porte ouverte, clic d'un étranger");
        }));
    }

    private static void sorti(final Scene s, final Entity entity, final String quand)
    {
        final ServerLevel level = s.level();
        s.etat(false, quand + ", après la sortie");
        s.helper().assertTrue(s.dehors(entity) > 0.2 && s.dehors(entity) < 6, quand + " : l'étranger n'est pas juste dehors, " + s.dehors(entity));
        s.helper().assertTrue(level.noCollision(entity) && !level.containsAnyLiquid(entity.getBoundingBox()), quand + " : pris dans un bloc à " + s.dehors(entity));
        s.helper().assertTrue(!level.noCollision(entity, entity.getBoundingBox().move(0, -0.1, 0)), quand + " : posé dans le vide");
    }

    // --- War and peace ---

    @GameTest(template = "empty", batch = "herses_guerre", timeoutTicks = 600)
    public static void laGuerreLaFermeEtLaPaixLaRouvre(final GameTestHelper helper)
    {
        final Scene s = scene(helper, false);
        final MinecraftServer server = helper.getLevel().getServer();
        final Wars wars = Wars.get(server);
        // Two towns that need not exist: only the wars are looked at
        final int autre = 9_000_001;
        final int tiers = 9_000_002;
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            // Declared this instant: the notice runs, the gates shut all the same
            wars.declare(autre, s.ville().getID(), server.overworld().getGameTime());
        }, GUERRE, () -> {
            s.etat(false, "guerre déclarée contre la ville");
            s.clic(s.maire());
            s.etat(true, "un membre rouvre pendant la guerre");
        }, 2 * GUERRE, () -> {
            s.etat(true, "rouverte par un membre, la guerre dure");
            s.clic(s.maire());
            wars.declare(s.ville().getID(), tiers, server.overworld().getGameTime());
            wars.end(autre, s.ville().getID());
        }, 3 * GUERRE, () -> {
            s.etat(false, "une guerre finie, une autre en cours");
            wars.end(s.ville().getID(), tiers);
        }, 4 * GUERRE, () -> {
            s.etat(true, "paix");
            wars.declare(s.ville().getID(), tiers, server.overworld().getGameTime());
        }, 5 * GUERRE, () -> {
            s.etat(false, "guerre déclarée par la ville");
            // A wall raised a level in the middle of a war keeps its gate shut
            s.batir(3);
        }, 6 * GUERRE, () -> {
            s.etat(false, "muraille améliorée en pleine guerre");
            wars.end(s.ville().getID(), tiers);
        }, 7 * GUERRE, () -> s.etat(true, "paix, après l'amélioration")));
    }

    // --- Who passes ---

    @GameTest(template = "empty", batch = "herses_passants", timeoutTicks = 300)
    public static void unHabitantTraverseUneHerseFermeePasUneTroupe(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        final ServerLevel level = helper.getLevel();
        final AbstractEntityCitizen[] habitant = {null};
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            Wars.get(level.getServer()).declare(9_000_001, s.ville().getID(), level.getServer().overworld().getGameTime());
            habitant[0] = s.habitant();
        }, GUERRE, () -> {
            s.etat(false, "guerre");
            helper.assertTrue(s.pousser(habitant[0]) < -1, "l'habitant est arrêté par sa porte : " + s.dehors(habitant[0]));
            final AssaultTroop troupe = WarEntities.LEGIONNAIRE.get().create(level);
            helper.assertTrue(s.pousser(troupe) > 0.2, "une troupe ennemie traverse la herse : " + s.dehors(troupe));
            helper.assertTrue(s.pousser(s.etranger()) > 0.2, "un joueur étranger traverse la herse");
            helper.assertTrue(s.pousser(s.maire()) > 0.2, "un joueur membre traverse la herse sans l'ouvrir");
            final Mob vache = EntityType.COW.create(level);
            helper.assertTrue(s.pousser(vache) > 0.2, "une vache traverse la herse");
            final AbstractArrow fleche = EntityType.ARROW.create(level);
            fleche.setOwner(habitant[0]);
            helper.assertTrue(s.pousser(fleche) < -1, "la flèche d'un garde est arrêtée par sa herse");
            // The troop's way goes round the end of the wall, the inhabitant's straight through
            helper.assertTrue(passeParLaPorte(s, chemin(s, habitant[0])), "le chemin de l'habitant évite sa porte");
            helper.assertTrue(!passeParLaPorte(s, chemin(s, troupe)), "le chemin de la troupe passe par la herse fermée");
            s.clic(s.maire());
            helper.assertTrue(passeParLaPorte(s, chemin(s, troupe)), "porte ouverte, la troupe n'y passe pas");
        }));
    }

    private static Path chemin(final Scene s, final Mob mob)
    {
        final Vec3 depart = s.passage(0, 6);
        mob.setPos(depart.x, depart.y, depart.z);
        mob.setOnGround(true);
        final PathJobMoveToLocation job = new PathJobMoveToLocation(s.level(), BlockPos.containing(depart), BlockPos.containing(s.passage(0, -10)), 100, mob);
        // Its own: whether it opens doors is one of them
        job.setPathingOptions(((AbstractAdvancedPathNavigate) mob.getNavigation()).getPathingOptions());
        return job.call();
    }

    private static boolean passeParLaPorte(final Scene s, final Path path)
    {
        s.helper().assertTrue(path != null && path.getNodeCount() > 3, "pas de chemin");
        for (int i = 0; i < path.getNodeCount(); i++)
        {
            if (s.herse().blocs().contains(path.getNode(i).asBlockPos()))
            {
                return true;
            }
        }
        return false;
    }

    /** In peace, a gate its members shut lifts for an inhabitant whose way goes through, and falls again behind him. */
    @GameTest(template = "empty", batch = "herses_releve", timeoutTicks = 700)
    public static void elleSeLevePourUnHabitantEnPaix(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        final AbstractEntityCitizen[] habitant = {null};
        final boolean[] vu = new boolean[2];
        final int[] fin = {-1};
        final int[] tick = {0};
        try
        {
            s.batir(2);
            s.clic(s.maire());
            habitant[0] = s.habitant();
        }
        catch (final RuntimeException e)
        {
            s.vider();
            throw e;
        }
        helper.onEachTick(() -> {
            final int t = ++tick[0];
            if (t < 30 || fin[0] == -2)
            {
                return;
            }
            try
            {
                if (t == 30)
                {
                    s.etat(false, "fermée par un membre");
                    // Beside it, going nowhere: it stays shut
                    final Vec3 at = s.passage(0, -1.6);
                    habitant[0].setNoAi(true);
                    habitant[0].getNavigation().stop();
                    habitant[0].setPos(at.x, at.y, at.z);
                }
                else if (t == 50)
                {
                    s.etat(false, "un habitant à côté, qui ne passe pas");
                    habitant[0].setNoAi(false);
                }
                else if (t > 50 && fin[0] < 0)
                {
                    if (t % 10 == 1 && s.dehors(habitant[0]) < 5)
                    {
                        final Vec3 la = s.passage(0, 8);
                        habitant[0].getNavigation().moveTo(la.x, la.y, la.z, 1);
                    }
                    vu[0] |= Boolean.TRUE.equals(Herses.ouverte(s.level(), s.herse()));
                    if (s.dehors(habitant[0]) >= 5)
                    {
                        fin[0] = t;
                        helper.assertTrue(vu[0], "l'habitant est passé, la herse ne s'est pas levée");
                        habitant[0].discard();
                    }
                    helper.assertTrue(t < 600, "l'habitant n'est pas passé : " + s.dehors(habitant[0]) + ", herse levée : " + vu[0]);
                }
                else if (fin[0] > 0 && t == fin[0] + 30)
                {
                    s.etat(false, "l'habitant passé");
                    fin[0] = -2;
                    s.vider();
                    helper.succeed();
                }
            }
            catch (final RuntimeException e)
            {
                fin[0] = -2;
                s.vider();
                throw e;
            }
        });
    }

    // --- Nobody under it is hurt or stuck ---

    @GameTest(template = "empty", batch = "herses_ecrase", timeoutTicks = 200)
    public static void personneNestEcraseNiCoince(final GameTestHelper helper)
    {
        final Scene s = scene(helper, false);
        final ServerLevel level = helper.getLevel();
        final List<Entity> dessous = new ArrayList<>();
        final float[] vies = new float[8];
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.maire().setGameMode(GameType.SURVIVAL);
            s.etranger().setGameMode(GameType.SURVIVAL);
            s.clic(s.maire());
        }, 5, () -> {
            // Two ticks before the impact
            final Mob vache = EntityType.COW.create(level);
            final Mob mouton = EntityType.SHEEP.create(level);
            vache.setNoAi(true);
            mouton.setNoAi(true);
            dessous.add(s.poser(vache, -1, 0.3));
            dessous.add(s.poser(mouton, 1, -0.2));
            for (final ServerPlayer player : List.of(s.maire(), s.etranger()))
            {
                final Vec3 at = s.passage(0, 0);
                player.teleportTo(level, at.x, at.y, at.z, 0, 0);
                dessous.add(player);
            }
            for (int i = 0; i < dessous.size(); i++)
            {
                vies[i] = dessous.get(i) instanceof LivingEntity vivant ? vivant.getHealth() : 0;
            }
        }, 9, () -> {
            s.etat(false, "tombée");
            for (int i = 0; i < dessous.size(); i++)
            {
                final Entity entity = dessous.get(i);
                final String qui = entity.getType() + " à " + s.dehors(entity);
                helper.assertTrue(entity.isAlive() && (!(entity instanceof LivingEntity vivant) || vivant.getHealth() == vies[i]), qui + " : blessé");
                helper.assertTrue(s.herse().blocs().stream().noneMatch(pos -> s.level().getBlockState(pos).getCollisionShape(level, pos).toAabbs().stream()
                  .anyMatch(box -> box.move(pos).intersects(entity.getBoundingBox()))), qui + " : pris dans la herse");
            }
            helper.assertTrue(s.dehors(dessous.get(0)) > 0 && s.dehors(dessous.get(1)) < 0, "un animal a changé de côté");
            helper.assertTrue(s.dehors(s.maire()) < 0, "le membre au milieu doit finir dedans");
            helper.assertTrue(s.dehors(s.etranger()) > 0, "l'étranger au milieu doit finir dehors");
            s.entites().forEach(Entity::discard);
            final Vec3 loin = s.passage(0, 5);
            s.etranger().teleportTo(level, loin.x, loin.y, loin.z, 0, 0);
            s.clic(s.maire());
            s.etat(true, "rouverte");
        }, 12, () -> {
            // A boat would have taken the sheep aboard: on its own, wider than the column it stands in
            s.clic(s.maire());
            dessous.add(s.poser(EntityType.BOAT.create(level), 0, 0.4));
        }, 22, () -> {
            s.etat(false, "retombée");
            final Entity bateau = dessous.getLast();
            // It may lean on it: the tests stand millions of blocks out, where a position is only good to a billionth
            helper.assertTrue(bateau.isAlive() && s.dehors(bateau) > 0.2 + bateau.getBbWidth() / 2 - 1.0E-4, "le bateau est pris dans la herse : " + s.dehors(bateau));
        }));
    }

    // --- Broken, repaired ---

    @GameTest(template = "empty", batch = "herses_explosion", timeoutTicks = 200)
    public static void uneExplosionNeDonnePasLaHerse(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        final ServerLevel level = helper.getLevel();
        derouler(s, Map.of(0, () -> {
            s.batir(1);
            s.clic(s.maire());
        }, FERME, () -> {
            s.etat(false, "fermée");
            final Herses.Herse herse = s.herse();
            s.maire().teleportTo(level, s.passage(0, 14).x, s.passage(0, 14).y, s.passage(0, 14).z, 0, 0);
            // MineColonies spares a town's blocks by default
            final var reglage = com.minecolonies.core.MineColonies.getConfig().getServer().turnOffExplosionsInColonies;
            final var avant = reglage.get();
            try
            {
                reglage.set(com.minecolonies.api.colony.permissions.Explosions.DAMAGE_EVERYTHING);
                final Vec3 at = s.passage(0, 1);
                // TNT (4) is too weak: a wooden gate holds up to 8, an iron one up to 12
                level.explode(null, at.x, at.y + 1, at.z, 12, Level.ExplosionInteraction.TNT);
            }
            finally
            {
                reglage.set(avant);
            }
            final long restes = herse.blocs().stream().filter(pos -> level.getBlockState(pos).getBlock() instanceof AbstractBlockGate).count();
            helper.assertTrue(restes < herse.blocs().size(), "l'explosion n'a pas touché la herse");
            final List<ItemStack> objets = level.getEntitiesOfClass(ItemEntity.class, new AABB(herse.pied()).inflate(16)).stream().map(ItemEntity::getItem).toList();
            helper.assertTrue(!objets.isEmpty(), "l'explosion ne lâche rien du tout, le test ne prouve rien");
            helper.assertTrue(objets.stream().noneMatch(each -> Block.byItem(each.getItem()) instanceof AbstractBlockGate), "l'explosion donne la herse : " + objets);
        }));
    }

    @GameTest(template = "empty", batch = "herses_reparation", timeoutTicks = 300)
    public static void casseeElleTombeEntiereEtLaReparationLaRemet(final GameTestHelper helper)
    {
        final Scene s = scene(helper, true);
        final ServerLevel level = helper.getLevel();
        derouler(s, Map.of(0, () -> {
            s.batir(2);
            s.clic(s.maire());
        }, FERME, () -> {
            s.maire().setGameMode(GameType.SURVIVAL);
            s.maire().getInventory().setItem(s.maire().getInventory().selected, new ItemStack(Items.DIAMOND_AXE));
            final Herses.Herse herse = s.herse();
            helper.assertTrue(s.maire().gameMode.destroyBlock(herse.pied().above()), "le membre ne peut pas casser sa herse");
            helper.assertTrue(herse.blocs().stream().allMatch(pos -> level.getBlockState(pos).isAir()), "il reste des morceaux de herse");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(herse.pied()).inflate(8)).isEmpty(), "la herse cassée donne des objets");
            helper.assertTrue(Walls.manque(level, s.ville()) >= herse.blocs().size(), "« Réparer » ne compte pas la herse : " + Walls.manque(level, s.ville()));
        }, 2 * GUERRE, () -> {
            s.etat(null, "cassée, elle ne revient pas toute seule");
            Walls.repair(s.maire(), s.ville());
            s.finir();
            blocs(s, 2, true);
        }, 3 * GUERRE, () -> {
            s.etat(false, "réparée, elle reprend l'état voulu");
            helper.assertTrue(Walls.manque(level, s.ville()) == 0, "réparée, il manque encore " + Walls.manque(level, s.ville()));
        }));
    }
}
