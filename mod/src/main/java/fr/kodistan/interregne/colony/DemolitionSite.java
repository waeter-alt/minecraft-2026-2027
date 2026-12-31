package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.entity.ai.workers.util.IBuilderUndestroyable;
import com.minecolonies.core.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import com.mojang.math.Transformation;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.terrain.AncreSol;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * One demolition in progress: takes the building apart from the roof down over a set duration, the reverse show
 * of a construction (blocks crumbling, some flying off into the sky, dust, blasts, a red countdown bar).
 * Like MineColonies' builders, it only removes the building's own blocks and leaves the hut block to pick up.
 */
public final class DemolitionSite implements Site
{
    private static final int   FLIGHT_TICKS          = 12;
    private static final int   MAX_BREAK_FX_PER_TICK = 4;
    /** A former plan slower to read than this (ticks) is done without. */
    private static final int   ATTENTE_PLANS         = 200;

    /**
     * A block thrown off the building, shown flying away until it fades.
     */
    private record Flight(Display.BlockDisplay display, int launchedAt)
    {
    }

    private final ServerLevel      level;
    private final IColony          colony;
    private final IServerWorkOrder order;
    @Nullable
    private final IBuilding        building;
    private final Blueprint        blueprint;
    private final ServerBossEvent  bossBar;
    private final Component        title;
    private final AABB             area;
    private final RandomSource     random;
    private final List<BlockPos>   toRemove;
    private final List<Flight>     flights = new ArrayList<>();
    private final int              durationTicks;

    /** The plans of the levels before this one, read off the server's thread: an upgrade keeps what its plan says nothing of. */
    private final List<CompletableFuture<Blueprint>> anciens = new ArrayList<>();

    /** Those read and taken apart, their ground to be mended like this plan's. */
    private final List<Blueprint> anciensSols = new ArrayList<>();

    private int age;
    private int removed;

    public DemolitionSite(final ServerLevel level, final IColony colony, final IServerWorkOrder order, @Nullable final IBuilding building, final Blueprint blueprint)
    {
        this.level = level;
        this.colony = colony;
        this.order = order;
        this.building = building;
        this.blueprint = blueprint;
        this.random = level.getRandom();
        this.toRemove = blocksToRemove(level, order.getLocation(), blueprint, random);
        this.durationTicks = Config.DEMOLITION_SECONDS.get() * 20;
        final int niveau = building == null ? 0 : building.getBuildingLevel();
        for (int n = 1; n < niveau; n++)
        {
            final String chemin = PlacementOverlap.cheminNiveau(order.getStructurePath(), n);
            if (chemin != null && !chemin.equals(order.getStructurePath()))
            {
                anciens.add(StructurePacks.getBlueprintFuture(order.getStructurePack(), chemin, true, level.registryAccess()));
            }
        }
        this.area = order instanceof AbstractWorkOrder abstractOrder && abstractOrder.getBoundingBox() != null
                      ? abstractOrder.getBoundingBox()
                      : new AABB(order.getLocation()).inflate(Math.max(blueprint.getSizeX(), blueprint.getSizeZ()) / 2.0);
        this.title = Component.literal("⛏ Démolition : ").append(DecoNames.of(order));
        this.bossBar = new ServerBossEvent(title, BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    }

    @Override
    public net.minecraft.world.level.levelgen.structure.BoundingBox emprise()
    {
        final BlockPos origin = order.getLocation().subtract(blueprint.getPrimaryBlockOffset());
        return net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(origin,
          origin.offset(blueprint.getSizeX() - 1, blueprint.getSizeY() - 1, blueprint.getSizeZ() - 1));
    }

    @Override
    public BlockPos anchor()
    {
        return building != null ? building.getPosition() : order.getLocation();
    }

    @Override
    public float progress()
    {
        return durationTicks <= 0 ? 1 : Math.min(1F, (float) age / durationTicks);
    }

    @Override
    @Nullable
    public IBuilding building()
    {
        return building;
    }

    @Override
    public int targetLevel()
    {
        return order.getTargetLevel();
    }

    @Override
    public void start()
    {
        final BlockPos center = BlockPos.containing(area.getCenter());
        level.playSound(null, center, SoundEvents.RAVAGER_ROAR, SoundSource.BLOCKS, 0.6F, 0.7F);
        level.playSound(null, center, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 0.5F);
        updateBossBar(true);
        viderBassins(level, order.getLocation(), blueprint);
    }

    @Override
    public boolean tick()
    {
        age++;
        for (final CompletableFuture<Blueprint> ancien : anciens)
        {
            if (ancien.isDone())
            {
                anciens.remove(ancien);
                ajouterRestes(ancien);
                break;
            }
        }
        final int target = Math.min(toRemove.size(), (int) Math.ceil((double) toRemove.size() * age / durationTicks));
        int effects = 0;
        while (removed < target)
        {
            removeNext(effects++ < MAX_BREAK_FX_PER_TICK);
        }

        if (age % 6 == 0 && removed > 0)
        {
            final BlockPos last = toRemove.get(removed - 1);
            level.sendParticles(ParticleTypes.POOF, last.getX() + 0.5, last.getY() + 0.5, last.getZ() + 0.5, 4, 0.6, 0.4, 0.6, 0.02);
        }
        if (age % 20 == 0 && removed > 0)
        {
            SiteEffects.blastPuff(level, area, toRemove.get(removed - 1).getY() + 0.5, random);
            SiteEffects.chimneySmoke(level, area);
        }
        if (age % 5 == 0)
        {
            updateBossBar(age % 20 == 0);
        }

        tickFlights(false);

        if (removed >= toRemove.size() && flights.isEmpty() && (anciens.isEmpty() || age > durationTicks + ATTENTE_PLANS))
        {
            finish();
            return true;
        }
        return false;
    }

    @Override
    public void finishNow()
    {
        anciens.forEach(this::ajouterRestes);
        anciens.clear();
        while (removed < toRemove.size())
        {
            removeNext(false);
        }
        tickFlights(true);
        finish();
    }

    /** What a former level built and this one's plan leaves alone, still there: a fence was left hanging, a log set in the lawn. */
    private void ajouterRestes(final CompletableFuture<Blueprint> lecture)
    {
        final Blueprint ancien;
        try
        {
            ancien = lecture.join();
        }
        catch (final CompletionException | CancellationException e)
        {
            return;
        }
        if (ancien == null)
        {
            return;
        }
        ancien.setRotationMirror(order.getRotationMirror(), level);
        final BlockState[] palette = ancien.getPalette();
        final short[][][] structure = ancien.getStructure();
        final BlockPos origin = order.getLocation().subtract(ancien.getPrimaryBlockOffset());
        viderBassins(level, order.getLocation(), ancien);
        final int sol = order.getLocation().getY() - AncreSol.decalage(ancien);
        final Set<BlockPos> vus = new HashSet<>(toRemove);
        final List<BlockPos> restes = new ArrayList<>();
        anciensSols.add(ancien);
        for (int y = 0; y < structure.length; y++)
        {
            for (int z = 0; z < structure[y].length; z++)
            {
                for (int x = 0; x < structure[y][z].length; x++)
                {
                    final BlockState planned = palette[structure[y][z][x]];
                    final BlockPos pos = origin.offset(x, y, z);
                    final boolean remblai = remblai(level, planned, pos, emprise(), sol);
                    final BlockState state = level.getBlockState(pos);
                    if (planned.isAir() && pos.getY() <= sol)
                    {
                        // A cellar this level dug and a later one filled up, with stone: earth again
                        if (!state.isAir() && !state.is(Blocks.WATER) && !state.is(Blocks.DIRT) && !state.is(Blocks.GRASS_BLOCK) && !(state.getBlock() instanceof IBuilderUndestroyable) && !vus.contains(pos))
                        {
                            restes.add(pos);
                        }
                        continue;
                    }
                    if (planned.isAir() || pos.getY() <= sol && (planned.is(Blocks.DIRT) || planned.is(Blocks.GRASS_BLOCK)) || !remblai && BuiltInRegistries.BLOCK.getKey(planned.getBlock()).getNamespace().equals("structurize"))
                    {
                        continue;
                    }
                    if ((remblai ? !state.isAir() : state.is(planned.getBlock())) && !(state.getBlock() instanceof IBuilderUndestroyable) && state.getBlock() != Blocks.WATER && !vus.contains(pos))
                    {
                        restes.add(pos);
                    }
                }
            }
        }
        restes.sort(Comparator.comparing((BlockPos pos) -> !accroche(level.getBlockState(pos)))
          .thenComparing(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed()));
        toRemove.addAll(restes);
    }

    /** The plan's water over the ground, all its springs at once: one at a time they fill each other again, and spread once the walls are gone. */
    private static void viderBassins(final ServerLevel level, final BlockPos anchor, final Blueprint plan)
    {
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final BlockPos origin = anchor.subtract(plan.getPrimaryBlockOffset());
        final List<BlockPos> videes = new ArrayList<>();
        for (int y = Math.max(0, anchor.getY() - AncreSol.decalage(plan) + 1 - origin.getY()); y < structure.length; y++)
        {
            for (int z = 0; z < structure[y].length; z++)
            {
                for (int x = 0; x < structure[y][z].length; x++)
                {
                    final BlockPos pos = origin.offset(x, y, z);
                    if (palette[structure[y][z][x]].is(Blocks.WATER) && level.getBlockState(pos).is(Blocks.WATER))
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        videes.add(pos);
                    }
                }
            }
        }
        videes.forEach(pos -> level.updateNeighborsAt(pos, Blocks.WATER));
    }

    private void removeNext(final boolean withEffects)
    {
        final BlockPos pos = toRemove.get(removed++);
        final BlockState state = level.getBlockState(pos);
        if (state.isAir())
        {
            return;
        }
        if (accroche(state))
        {
            // Without waking its other half or what hangs beside it: they would drop as items
            if (withEffects)
            {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        else if (withEffects)
        {
            // Break particles and sound, without drops
            level.destroyBlock(pos, false);
        }
        else
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }

        final int share = Config.FLYING_SHARE.get();
        if (share > 0 && removed % share == 0 && flights.size() < Config.MAX_FLYING.get() && !state.hasBlockEntity())
        {
            throwOff(pos, state);
        }
    }

    /**
     * The removed block shows as a display that spins up and away while shrinking.
     */
    private void throwOff(final BlockPos pos, final BlockState state)
    {
        final Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        display.setBlockState(state);
        display.moveTo(pos.getX(), pos.getY(), pos.getZ());
        display.setTransformation(Transformation.identity());
        display.addTag(ConstructionSite.FLYING_TAG);
        level.addFreshEntity(display);
        flights.add(new Flight(display, age));
    }

    private void tickFlights(final boolean dropAll)
    {
        flights.removeIf(flight -> {
            final int flown = age - flight.launchedAt();
            if (!dropAll && flown == 1)
            {
                final float scale = 0.15F;
                final float offset = (1 - scale) / 2;
                flight.display().setTransformationInterpolationDelay(0);
                flight.display().setTransformationInterpolationDuration(FLIGHT_TICKS);
                flight.display().setTransformation(new Transformation(
                  new Vector3f(offset + (random.nextFloat() - 0.5F) * 4, 7.0F + random.nextFloat() * 3, offset + (random.nextFloat() - 0.5F) * 4),
                  new Quaternionf().rotationXYZ(random.nextFloat() * 6.28F, random.nextFloat() * 6.28F, 0),
                  new Vector3f(scale, scale, scale),
                  new Quaternionf()));
            }
            if (dropAll || flown > FLIGHT_TICKS + 1)
            {
                final Vec3 pos = flight.display().position();
                if (!dropAll)
                {
                    level.sendParticles(ParticleTypes.POOF, pos.x + 0.5, pos.y + 8, pos.z + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
                }
                flight.display().discard();
                return true;
            }
            return false;
        });
    }

    private void finish()
    {
        bossBar.setProgress(1);
        bossBar.removeAllPlayers();
        final Vec3 center = area.getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, area.minY + 1, center.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.POOF, center.x, area.minY + 1, center.z, 60, area.getXsize() / 3, 1.0, area.getZsize() / 3, 0.05);
        level.playSound(null, center.x, area.minY, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.6F, 0.8F);
        final List<ICitizenData> loges = building == null ? List.of()
          : colony.getCitizenManager().getCitizens().stream().filter(c -> c.getHomeBuilding() == building).toList();
        InstantBuilder.completeDemolition(colony, order, building);
        reboucher(level, order.getLocation(), blueprint);
        anciensSols.forEach(ancien -> reboucher(level, order.getLocation(), ancien));
        colony.getMessagePlayerEntities().forEach(p -> p.sendSystemMessage(
          Component.literal("Démolition terminée : ").append(DecoNames.of(order)).withStyle(ChatFormatting.GRAY)));
        // Those the town's other houses take in move by themselves: only the others are the player's business
        final String sansToit = sansToit(loges.stream().map(ICitizenData::getName).toList(), placesLibres());
        if (sansToit != null)
        {
            colony.getMessagePlayerEntities().forEach(p -> p.sendSystemMessage(Component.literal(sansToit).withStyle(ChatFormatting.GOLD)));
        }
    }

    private int placesLibres()
    {
        int libres = 0;
        for (final IBuilding autre : colony.getBuildingManager().getBuildings().values())
        {
            for (final LivingBuildingModule logement : autre.getModulesByType(LivingBuildingModule.class))
            {
                libres += Math.max(0, logement.getModuleMax() - logement.getAssignedCitizen().size());
            }
        }
        return libres;
    }

    /** Who lost his home for good, in one line, or null when the other houses have room for all of them. */
    @Nullable
    static String sansToit(final List<String> loges, final int places)
    {
        final int dehors = loges.size() - places;
        if (dehors <= 0)
        {
            return null;
        }
        final String qui = places > 0 ? dehors == 1 ? "Un habitant n'a" : dehors + " habitants n'ont"
          : dehors == 1 ? loges.getFirst() + " n'a"
          : String.join(", ", loges.subList(0, loges.size() - 1)) + " et " + loges.getLast() + " n'ont";
        return qui + " plus de logement : construis une habitation.";
    }

    /**
     * The plan's ground layer went with the building and left a pit one block deep: every cell of the plan at or under its
     * ground is earth again, with the skin of the place on top (water where water stands beside it).
     */
    public static void reboucher(final ServerLevel level, final BlockPos anchor, final Blueprint blueprint)
    {
        viderBassins(level, anchor, blueprint);
        final BlockState[] palette = blueprint.getPalette();
        final short[][][] structure = blueprint.getStructure();
        final BlockPos origin = anchor.subtract(blueprint.getPrimaryBlockOffset());
        final int sol = anchor.getY() - AncreSol.decalage(blueprint);
        final Map<Long, BlockState> peaux = new HashMap<>();
        for (int y = 0; y < structure.length && origin.getY() + y <= sol; y++)
        {
            // The plan's own basin goes with it; only a lake beside the plan gives its water back
            final Map<BlockPos, Boolean> fosse = new LinkedHashMap<>();
            for (int z = 0; z < structure[y].length; z++)
            {
                for (int x = 0; x < structure[y][z].length; x++)
                {
                    final BlockPos pos = origin.offset(x, y, z);
                    final BlockState planned = palette[structure[y][z][x]];
                    final BlockState state = level.getBlockState(pos);
                    // A cell the plan left as it found it was never the building's
                    final boolean laisse = planned.is(com.ldtteam.structurize.blocks.ModBlocks.blockSubstitution.get());
                    if (laisse || planned.is(com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get()) && !state.isAir())
                    {
                        if (pos.getY() == sol && state.is(Blocks.DIRT) && level.getBlockState(pos.above()).isAir())
                        {
                            // Grass the building had smothered
                            level.setBlock(pos, InstantBuildHandler.peau(level, pos, peaux), Block.UPDATE_ALL);
                        }
                        continue;
                    }
                    if (state.isAir() || state.is(Blocks.WATER))
                    {
                        fosse.put(pos, planned.getFluidState().is(FluidTags.WATER));
                    }
                }
            }
            final Set<BlockPos> eau = eauDuDehors(level, fosse);
            for (final BlockPos pos : fosse.keySet())
            {
                level.setBlock(pos, eau.contains(pos) ? Blocks.WATER.defaultBlockState()
                  : pos.getY() == sol ? InstantBuildHandler.peau(level, pos, peaux) : Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /** The cells of a pit's layer that are the lake's: those its water touches, and the plan's own water open on them. */
    private static Set<BlockPos> eauDuDehors(final ServerLevel level, final Map<BlockPos, Boolean> fosse)
    {
        final Set<BlockPos> eau = new HashSet<>();
        final ArrayDeque<BlockPos> suite = new ArrayDeque<>();
        for (final BlockPos pos : fosse.keySet())
        {
            for (final Direction cote : Direction.Plane.HORIZONTAL)
            {
                final BlockPos voisin = pos.relative(cote);
                if (!fosse.containsKey(voisin) && level.getFluidState(voisin).is(Fluids.WATER))
                {
                    eau.add(pos);
                    suite.add(pos);
                    break;
                }
            }
        }
        while (!suite.isEmpty())
        {
            final BlockPos pos = suite.poll();
            for (final Direction cote : Direction.Plane.HORIZONTAL)
            {
                final BlockPos voisin = pos.relative(cote);
                if (fosse.getOrDefault(voisin, false) && eau.add(voisin))
                {
                    suite.add(voisin);
                }
            }
        }
        return eau;
    }

    /** What only holds on another block, or in two halves: torches, doors, lanterns, carpets, beds, signs. */
    private static boolean accroche(final BlockState state)
    {
        return state.getPistonPushReaction() == PushReaction.DESTROY || state.getBlock() instanceof SignBlock
                 || state.getBlock() instanceof AbstractBannerBlock || state.getBlock() instanceof BaseRailBlock;
    }

    private void updateBossBar(final boolean refreshViewers)
    {
        bossBar.setProgress(Math.min(1.0F, (float) age / durationTicks));
        if (age % 20 == 0 || age <= 1)
        {
            bossBar.setName(SiteEffects.withCountdown(title, durationTicks - age));
        }
        if (refreshViewers)
        {
            SiteEffects.showToNearby(bossBar, level, area);
        }
    }

    /**
     * The earth and stone heaped under the walls where the plan asks for « any solid block »: over the ground around, it is the
     * building's too, and stayed as a bank one block high.
     */
    private static boolean remblai(final ServerLevel level, final BlockState planned, final BlockPos pos, final BoundingBox emprise, final int sol)
    {
        if (pos.getY() <= sol || !planned.is(com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get()))
        {
            return false;
        }
        // The nearest column outside the plan: a hill as high as this is no bank of ours
        final int ouest = pos.getX() - emprise.minX();
        final int est = emprise.maxX() - pos.getX();
        final int nord = pos.getZ() - emprise.minZ();
        final int sud = emprise.maxZ() - pos.getZ();
        final int pres = Math.min(Math.min(ouest, est), Math.min(nord, sud));
        final int x = pres == ouest ? emprise.minX() - 2 : pres == est ? emprise.maxX() + 2 : pos.getX();
        final int z = pres == ouest || pres == est ? pos.getZ() : pres == nord ? emprise.minZ() - 2 : emprise.maxZ() + 2;
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) <= pos.getY();
    }

    /**
     * The building's own blocks still standing, roof first, shuffled within each layer so it crumbles unevenly. What hangs on
     * them goes before them all: left for its layer, it fell as an item once its wall was gone.
     * Same rules as MineColonies' builders: skip placeholders, huts and other undestroyable blocks, and water.
     */
    private static List<BlockPos> blocksToRemove(final ServerLevel level, final BlockPos anchor, final Blueprint blueprint, final RandomSource random)
    {
        final BlockState[] palette = blueprint.getPalette();
        final short[][][] structure = blueprint.getStructure();
        final BlockPos origin = anchor.subtract(blueprint.getPrimaryBlockOffset());
        final int sol = anchor.getY() - AncreSol.decalage(blueprint);
        final BoundingBox emprise = BoundingBox.fromCorners(origin, origin.offset(blueprint.getSizeX() - 1, blueprint.getSizeY() - 1, blueprint.getSizeZ() - 1));
        final List<BlockPos> positions = new ArrayList<>();
        for (int y = 0; y < structure.length; y++)
        {
            for (int z = 0; z < structure[y].length; z++)
            {
                for (int x = 0; x < structure[y][z].length; x++)
                {
                    final BlockState planned = palette[structure[y][z][x]];
                    final BlockPos pos = origin.offset(x, y, z);
                    if (planned.isAir() || !remblai(level, planned, pos, emprise, sol) && BuiltInRegistries.BLOCK.getKey(planned.getBlock()).getNamespace().equals("structurize"))
                    {
                        continue;
                    }
                    final BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && !(state.getBlock() instanceof IBuilderUndestroyable) && state.getBlock() != Blocks.WATER)
                    {
                        positions.add(pos);
                    }
                }
            }
        }
        Collections.shuffle(positions, new java.util.Random(random.nextLong()));
        positions.sort(Comparator.comparing((BlockPos pos) -> !accroche(level.getBlockState(pos)))
          .thenComparing(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed()));
        return positions;
    }
}
