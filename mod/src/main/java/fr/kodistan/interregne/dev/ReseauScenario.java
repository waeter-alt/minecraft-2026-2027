package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The magic network on a town of about thirty working huts ({@code scenario=reseau}, about 9000 ticks, runs on
 * {@code runServer} without a player): the huts are built for real around the colony, then marker goods nobody in the town
 * makes or uses are followed through the network. The world it leaves is also the town {@link ReseauBanc} measures.
 * <ol>
 *   <li>marker goods left in every hut all reach the warehouse racks;</li>
 *   <li>a hut's request for some of them is delivered, in the exact quantity asked;</li>
 *   <li>at every tick of it, racks and huts together hold exactly the goods put in: nothing lost, nothing doubled.</li>
 * </ol>
 */
public class ReseauScenario implements Scenario
{
    static final int HUTS = 30;
    private static final String PACK = "Medieval Oak";
    private static final String[] PLANS = {
      "craftsmanship/carpentry/sawmill", "craftsmanship/masonry/stonemason", "craftsmanship/metallurgy/blacksmith", "craftsmanship/luxury/baker",
      "craftsmanship/carpentry/fletcher", "craftsmanship/masonry/crusher", "craftsmanship/luxury/dyer", "craftsmanship/metallurgy/smeltery",
      "craftsmanship/luxury/glassblower", "craftsmanship/masonry/sifter", "craftsmanship/metallurgy/mechanic", "craftsmanship/luxury/concretemixer"};
    private static final Item[] MARKERS = {Items.NAUTILUS_SHELL, Items.PRISMARINE_CRYSTALS, Items.ECHO_SHARD};
    private static final int PER_HUT = 24;
    private static final int ASKED = 10;
    private static final long BUILD_TIMEOUT = 7000;

    private final List<IBuilding> sites = new ArrayList<>();
    private final List<IBuilding> huts = new ArrayList<>();
    private long started = -1;
    private long asked = -1;
    private int put;
    private int worst;
    private int received;
    private long receivedAt = -1;
    private boolean collected;

    @Override
    public List<String> setup(final IColony colony, final ServerLevel level)
    {
        final List<String> lines = new ArrayList<>();
        final BlockPos c = colony.getCenter();
        for (int cz = (c.getZ() - 160) >> 4; cz <= (c.getZ() + 160) >> 4; cz++)
        {
            for (int cx = (c.getX() - 160) >> 4; cx <= (c.getX() + 160) >> 4; cx++)
            {
                level.setChunkForced(cx, cz, true);
            }
        }
        final List<AABB> taken = new ArrayList<>();
        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            final Tuple<BlockPos, BlockPos> corners = b.getCorners();
            if (corners != null)
            {
                taken.add(AABB.encapsulatingFullBlocks(corners.getA(), corners.getB()).inflate(3));
            }
        }
        if (Huts.warehouse(colony) == null)
        {
            sites.add(build(level, colony, "craftsmanship/storage/warehouse", 1, taken));
        }
        for (int i = workers(colony).size(); i < HUTS; i++)
        {
            sites.add(build(level, colony, PLANS[i % PLANS.length], 1, taken));
        }
        lines.add(sites.size() + " chantiers demandés, " + workers(colony).size() + " huttes de métier");
        return lines;
    }

    private static List<IBuilding> workers(final IColony colony)
    {
        return colony.getBuildingManager().getBuildings().values().stream().filter(b -> b.hasModule(WorkerBuildingModule.class)).toList();
    }

    /** Puts the hut down at the first free spot around the colony and asks for its construction, as a player does. */
    private static IBuilding build(final ServerLevel level, final IColony colony, final String plan, final int niveau, final List<AABB> taken)
    {
        final String path = plan + niveau + ".blueprint";
        final Blueprint blueprint = StructurePacks.getBlueprint(PACK, path, level.registryAccess());
        if (blueprint == null)
        {
            throw new IllegalStateException(PACK + " " + path + " does not load");
        }
        final BlockPos offset = blueprint.getPrimaryBlockOffset();
        final BlockPos c = colony.getCenter();
        for (int r = 16; r <= 140; r += 4)
        {
            for (int a = 0; a < 32; a++)
            {
                final double angle = a * Math.PI * 2 / 32;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                final BlockPos hut = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1 + offset.getY(), z);
                final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(hut, level, blueprint, RotationMirror.NONE);
                final AABB box = AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                if (taken.stream().anyMatch(box::intersects) || !colony.isCoordInColony(level, corners.getA()) || !colony.isCoordInColony(level, corners.getB()))
                {
                    continue;
                }
                final BlockState state = blueprint.getBlockState(offset);
                level.setBlock(hut, state, 3);
                if (level.getBlockEntity(hut) instanceof AbstractTileEntityColonyBuilding be)
                {
                    be.setStructurePack(StructurePacks.getStructurePack(PACK));
                    be.setBlueprintPath(path);
                }
                final var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "reseau-test"));
                state.getBlock().setPlacedBy(level, hut, state, player, ItemStack.EMPTY);
                final IBuilding building = colony.getBuildingManager().getBuilding(hut);
                if (building == null)
                {
                    throw new IllegalStateException(plan + " put at " + hut.toShortString() + " but not registered");
                }
                building.setBuildingLevel(niveau - 1);
                building.requestUpgrade(player, BlockPos.ZERO);
                taken.add(box.inflate(3));
                return building;
            }
        }
        throw new IllegalStateException("no room in the colony for " + plan);
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        if (started < 0)
        {
            final boolean built = sites.stream().allMatch(b -> b.getBuildingLevel() >= 1 && ConstructionManager.siteLevel(b) == null);
            if (built || tick > BUILD_TIMEOUT)
            {
                start(colony, tick);
            }
            return;
        }
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        int total = 0;
        int stored = 0;
        for (final Item marker : MARKERS)
        {
            stored += count(racks, marker);
        }
        total += stored;
        for (final IBuilding hut : huts)
        {
            for (final Item marker : MARKERS)
            {
                total += count(hut.getItemHandlerCap(), marker);
            }
        }
        if (Math.abs(total - put) > Math.abs(worst))
        {
            worst = total - put;
        }
        if (asked < 0 && stored == put)
        {
            collected = true;
            asked = tick;
            final IBuilding hut = huts.get(0);
            hut.createRequest(new Stack(new ItemStack(MARKERS[0], ASKED)), false);
        }
        if (asked >= 0)
        {
            final int there = count(huts.get(0).getItemHandlerCap(), MARKERS[0]);
            if (there > received)
            {
                received = there;
                receivedAt = tick;
            }
        }
    }

    private void start(final IColony colony, final long tick)
    {
        started = tick;
        huts.addAll(workers(colony));
        for (int i = 0; i < huts.size(); i++)
        {
            final ItemStack rest = ItemHandlerHelper.insertItemStacked(huts.get(i).getItemHandlerCap(), new ItemStack(MARKERS[i % MARKERS.length], PER_HUT), false);
            put += PER_HUT - rest.getCount();
        }
    }

    @Override
    public String snapshot(final IColony colony, final ServerLevel level)
    {
        return "chantiers finis " + sites.stream().filter(b -> b.getBuildingLevel() >= 1 && ConstructionManager.siteLevel(b) == null).count() + "/" + sites.size()
                 + ", marqueurs posés " + put + ", demandé au tick " + asked + ", reçu " + received;
    }

    @Override
    public List<String> verdict(final IColony colony, final ServerLevel level)
    {
        final BlockPos c = colony.getCenter();
        for (int cz = (c.getZ() - 160) >> 4; cz <= (c.getZ() + 160) >> 4; cz++)
        {
            for (int cx = (c.getX() - 160) >> 4; cx <= (c.getX() + 160) >> 4; cx++)
            {
                level.setChunkForced(cx, cz, false);
            }
        }
        final List<String> lines = new ArrayList<>();
        lines.add((huts.size() >= HUTS ? "PASS " : "FAIL ") + huts.size() + " huttes de métier");
        lines.add((collected && put > 0 ? "PASS " : "FAIL ") + "ramassage : " + put + " objets posés dans les huttes, tous à l'entrepôt en " + (asked - started) + " ticks (balayage toutes les "
                    + Config.SWEEP_SECONDS.get() + " s)");
        lines.add((received == ASKED ? "PASS " : "FAIL ") + "livraison : " + received + "/" + ASKED + " reçus, " + (receivedAt - asked) + " ticks après la demande");
        lines.add((worst == 0 ? "PASS " : "FAIL ") + "conservation à chaque tick : plus grand écart " + worst);
        // Where to put the cameras (tools/reseau_banc.sh)
        final IBuilding warehouse = Huts.warehouse(colony);
        lines.add("INFO entrepot " + place(level, warehouse));
        huts.stream().filter(hut -> sites.contains(hut)).forEach(hut -> lines.add("INFO hutte " + place(level, hut) + " " + Huts.id(hut)));
        return lines;
    }

    /** Middle of the footprint, with the height of the hut block. */
    private static String place(final ServerLevel level, final IBuilding building)
    {
        final Tuple<BlockPos, BlockPos> corners = building.getCorners();
        return (corners.getA().getX() + corners.getB().getX()) / 2 + " " + building.getPosition().getY() + " " + (corners.getA().getZ() + corners.getB().getZ()) / 2;
    }

    private static int count(final IItemHandler handler, final Item item)
    {
        int total = 0;
        for (int slot = 0; handler != null && slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(item))
            {
                total += stack.getCount();
            }
        }
        return total;
    }
}
