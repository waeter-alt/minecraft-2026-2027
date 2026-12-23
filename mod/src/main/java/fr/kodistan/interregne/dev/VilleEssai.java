package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import net.minecraft.util.Tuple;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.mixin.CreateColonyMessageInvoker;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Scenario {@code ville-essai} : sur une copie de Terrain_accidente (graine vanilla, relief varié), la ville du joueur Dev
 * pour essayer en créatif la terraformation, les chemins, les murailles, le catalogue et les routes. Hôtel de ville
 * fondé sur l'emplacement plat et monté au niveau 2, puis quelques bâtiments posés par la baguette (vrai chemin serveur) et
 * finis tout de suite, sur le terrain le plus doux à portée ; les emplacements accidentés restent nus, pour la brosse.
 * Un peu de stock à l'entrepôt et au trésor. Lancé par {@code tools/monde_essai.sh}.
 */
final class VilleEssai implements ScenarioRunner.WithoutColony
{
    private static final String PACK = TerrainAvant.PACK;
    private static final String TOWNHALL = "fundamentals/townhall1.blueprint";
    /** {pack, plan} : ce que l'hôtel de ville niveau 2 débloque d'utile à un premier essai. */
    private static final String[][] POSES = {
      {PACK, "craftsmanship/storage/warehouse1.blueprint"},
      {PACK, "fundamentals/residence1.blueprint"},
      {PACK, "fundamentals/residence1.blueprint"},
      {PACK, "fundamentals/lumberjack1.blueprint"},
      {PACK, "agriculture/horticulture/farmer1.blueprint"},
      {PACK, "fundamentals/cook1.blueprint"},
      {PACK, "military/barracks1.blueprint"},
      {"Couronne Vacante", "commerce/relais1.blueprint"}};
    /** Rayon laissé nu autour des emplacements accidentés (carrés de 15 de côté). */
    private static final int RESERVE = 14;
    private static final long TIMEOUT = 24000;

    private enum Phase
    {
        HOTEL, NIVEAU2, POSES, STOCK, FINI
    }

    private final List<String> lines = new ArrayList<>();
    private final List<Object> recus = new ArrayList<>();
    private final List<AABB> pris = new ArrayList<>();
    private ServerPlayer joueur;
    private IColony colony;
    private Phase phase = Phase.HOTEL;
    private int next;
    private int attente;
    private boolean done;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final String command : List.of("time set 6000", "weather clear", "gamerule doInsomnia false", "gamerule spawnRadius 0"))
        {
            command(server, command);
        }
        final Map<String, BlockPos> spots;
        try
        {
            spots = TerrainAccidente.read(server);
        }
        catch (final IOException e)
        {
            lines.add("FAIL " + TerrainAccidente.FILE + " illisible : " + e);
            done = true;
            return List.of();
        }
        for (final Map.Entry<String, BlockPos> spot : spots.entrySet())
        {
            if (!spot.getKey().equals("plat"))
            {
                final BlockPos p = spot.getValue();
                pris.add(new AABB(p.getX() - RESERVE, -64, p.getZ() - RESERVE, p.getX() + RESERVE + 1, 320, p.getZ() + RESERVE + 1));
            }
        }
        StructurePacks.waitUntilFinishedLoading();
        final BlockPos plat = spots.get("plat");
        joueur = TerrainAvant.joueur(level, recus);
        joueur.setGameMode(GameType.CREATIVE);
        joueur.moveTo(plat.getX() + 0.5, plat.getY() + 1, plat.getZ() + 0.5);
        final Blueprint plan = plan(level, PACK, TOWNHALL);
        if (plan == null)
        {
            done = true;
            return List.of();
        }
        final BlockPos anchor = ancre(level, plan, plat.getX(), plat.getZ());
        new SurvivalHandler().handle(plan, PACK, TOWNHALL, false, level, joueur, anchor, RotationMirror.NONE);
        ((CreateColonyMessageInvoker) new CreateColonyMessage(anchor, false, "Essai", PACK, TOWNHALL)).interregne$execute(null, joueur);
        colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, anchor);
        if (colony == null)
        {
            lines.add("FAIL aucune ville fondée en " + anchor.toShortString() + " ; reçu : " + recus);
            done = true;
            return List.of();
        }
        fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
        lines.add("ville « Essai » fondée en " + anchor.toShortString() + " (id " + colony.getID() + ")");
        return List.of();
    }

    @Override
    public void tick(final IColony ignored, final ServerLevel level, final long tick)
    {
        if (done || tick % 20 != 0)
        {
            return;
        }
        // Chaque chantier est fini tout de suite : la ville est livrée bâtie
        for (final ConstructionManager.SiteView site : ConstructionManager.sitesOf(colony))
        {
            ConstructionManager.finishNow(colony, site.anchor());
        }
        final IBuilding hotel = colony.getBuildingManager().getTownHall();
        switch (phase)
        {
            case HOTEL ->
            {
                if (hotel != null && hotel.getBuildingLevel() >= 1)
                {
                    lines.add("hôtel de ville niveau 1 fini au tick " + tick);
                    demander(hotel);
                    phase = Phase.NIVEAU2;
                }
            }
            case NIVEAU2 ->
            {
                if (hotel.getBuildingLevel() >= 2)
                {
                    lines.add("hôtel de ville niveau 2 fini au tick " + tick);
                    final Tuple<BlockPos, BlockPos> c = hotel.getCorners();
                    pris.add(new AABB(Math.min(c.getA().getX(), c.getB().getX()) - 5, -64, Math.min(c.getA().getZ(), c.getB().getZ()) - 5,
                      Math.max(c.getA().getX(), c.getB().getX()) + 6, 320, Math.max(c.getA().getZ(), c.getB().getZ()) + 6));
                    apparition(level, hotel);
                    phase = Phase.POSES;
                }
                else if (++attente > 30)
                {
                    lines.add("FAIL l'hôtel de ville reste au niveau " + hotel.getBuildingLevel() + " ; reçu : " + recus);
                    done = true;
                }
            }
            case POSES ->
            {
                if (!ConstructionManager.sitesOf(colony).isEmpty())
                {
                    return;
                }
                if (next >= POSES.length)
                {
                    phase = Phase.STOCK;
                    return;
                }
                poser(level, POSES[next][0], POSES[next][1]);
                next++;
            }
            case STOCK ->
            {
                stock(level);
                phase = Phase.FINI;
                done = true;
            }
            default ->
            {
            }
        }
    }

    private void demander(final IBuilding building)
    {
        recus.clear();
        BuildContext.begin(joueur);
        try
        {
            building.requestUpgrade(joueur, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    /** La baguette visant le sol au centre de la place trouvée, hauteur conseillée par le sol automatique. */
    private void poser(final ServerLevel level, final String pack, final String path)
    {
        final Blueprint plan = plan(level, pack, path);
        if (plan == null)
        {
            return;
        }
        final BlockPos anchor = place(level, plan);
        if (anchor == null)
        {
            lines.add("FAIL aucune place pour " + path);
            return;
        }
        recus.clear();
        new SurvivalHandler().handle(plan, pack, path, false, level, joueur, anchor, RotationMirror.NONE);
        final IBuilding building = colony.getBuildingManager().getBuilding(anchor);
        if (building == null)
        {
            lines.add("FAIL pose refusée : " + path + " en " + anchor.toShortString() + " ; reçu : " + recus);
            return;
        }
        if (path.contains("farmer"))
        {
            FarmFieldScenario.answer(joueur, building, Farms.Crop.BLE);
        }
        lines.add("posé " + path + " en " + anchor.toShortString());
    }

    /** Une place dans la ville, hors des emplacements accidentés et des bâtiments déjà posés, sur le terrain le plus doux. */
    @Nullable
    private BlockPos place(final ServerLevel level, final Blueprint plan)
    {
        final BlockPos c = colony.getCenter();
        BlockPos best = null;
        AABB bestBox = null;
        int bestDenivele = Integer.MAX_VALUE;
        for (int r = 18; r <= 100; r += 3)
        {
            for (int a = 0; a < 32; a++)
            {
                final double angle = a * Math.PI * 2 / 32;
                final int x = c.getX() + (int) (Math.cos(angle) * r);
                final int z = c.getZ() + (int) (Math.sin(angle) * r);
                level.getChunk(x >> 4, z >> 4);
                final BlockPos anchor = ancre(level, plan, x, z);
                // Le sol lu doit être celui du dessus, pas une grotte ni le toit d'un voisin
                final int dessus = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.getX(), anchor.getZ()) - 1;
                if (Math.abs(Terrain.probe(level, anchor.getX(), anchor.getZ()).ground() - dessus) > 4)
                {
                    continue;
                }
                final Tuple<BlockPos, BlockPos> corners = com.minecolonies.api.util.ColonyUtils.calculateCorners(anchor, level, plan, RotationMirror.NONE);
                final AABB box = AABB.encapsulatingFullBlocks(corners.getA(), corners.getB());
                if (pris.stream().anyMatch(box::intersects) || !dansLaVille(level, corners))
                {
                    continue;
                }
                final int d = denivele(level, box.inflate(3, 0, 3));
                if (d >= Integer.MAX_VALUE / 8)
                {
                    continue;
                }
                // Pénalité de distance : à relief égal, la place la plus proche
                if (d * 4 + r / 6 < bestDenivele)
                {
                    bestDenivele = d * 4 + r / 6;
                    best = anchor;
                    bestBox = box;
                }
            }
        }
        if (best != null)
        {
            pris.add(new AABB(bestBox.minX - 4, -64, bestBox.minZ - 4, bestBox.maxX + 4, 320, bestBox.maxZ + 4));
        }
        return best;
    }

    private static int denivele(final ServerLevel level, final AABB box)
    {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int x = (int) box.minX; x < box.maxX; x += 2)
        {
            for (int z = (int) box.minZ; z < box.maxZ; z += 2)
            {
                final Terrain.Probe sonde = Terrain.probe(level, x, z);
                if (sonde.water())
                {
                    return Integer.MAX_VALUE / 8;
                }
                final int y = sonde.ground();
                min = Math.min(min, y);
                max = Math.max(max, y);
            }
        }
        return max - min;
    }

    private boolean dansLaVille(final ServerLevel level, final Tuple<BlockPos, BlockPos> corners)
    {
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        return colony.isCoordInColony(level, a) && colony.isCoordInColony(level, b) && colony.isCoordInColony(level, new BlockPos(a.getX(), a.getY(), b.getZ()))
                 && colony.isCoordInColony(level, new BlockPos(b.getX(), a.getY(), a.getZ()));
    }

    /** Où la baguette pose ce plan en visant le sol en (x, z), à la hauteur conseillée par le sol automatique. */
    private BlockPos ancre(final ServerLevel level, final Blueprint plan, final int cx, final int cz)
    {
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final int x = cx - plan.getSizeX() / 2 + offset.getX();
        final int z = cz - plan.getSizeZ() / 2 + offset.getZ();
        final int sol = Terrain.probe(level, x, z).ground();
        final int decalage = BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
        return new BlockPos(x, sol + decalage, z);
    }

    /** Duncan apparaît devant l'hôtel de ville, au sol, pas dedans. */
    private void apparition(final ServerLevel level, final IBuilding hotel)
    {
        final Tuple<BlockPos, BlockPos> c = hotel.getCorners();
        final int x = (c.getA().getX() + c.getB().getX()) / 2;
        final int z = Math.max(c.getA().getZ(), c.getB().getZ()) + 6;
        level.getChunk(x >> 4, z >> 4);
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        level.setDefaultSpawnPos(new BlockPos(x, y, z), 180);
        lines.add("apparition en " + x + " " + y + " " + z);
    }

    /** Un peu de tout à l'entrepôt, des caisses et des couronnes au trésor, pour que le catalogue ne soit pas grisé en survie. */
    private void stock(final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        command(server, "commerce tresor " + colony.getID() + " 20000");
        for (final String crate : List.of("bois", "pierre", "ble"))
        {
            command(server, "commerce caisses " + colony.getID() + " " + crate + " 10");
        }
        final List<ItemStack> lots = new ArrayList<>();
        for (final var item : List.of(Items.OAK_LOG, Items.SPRUCE_LOG, Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.COBBLESTONE, Items.STONE_BRICKS,
          Items.DIRT, Items.GLASS, Items.WHEAT, Items.BREAD, Items.IRON_INGOT, Items.TORCH))
        {
            for (int i = 0; i < 4; i++)
            {
                lots.add(new ItemStack(item, item.getDefaultMaxStackSize()));
            }
        }
        int ranges = 0;
        final IBuilding entrepot = colony.getBuildingManager().getBuildings().values().stream()
                                     .filter(b -> b.getSchematicName().contains("warehouse")).findFirst().orElse(null);
        if (entrepot == null)
        {
            lines.add("FAIL pas d'entrepôt pour le stock");
            return;
        }
        for (final BlockPos pos : entrepot.getContainers())
        {
            if (lots.isEmpty())
            {
                break;
            }
            if (level.getBlockEntity(pos) instanceof final AbstractTileEntityRack rack)
            {
                final var inv = rack.getInventory();
                for (int slot = 0; slot < inv.getSlots() && !lots.isEmpty(); slot++)
                {
                    if (inv.getStackInSlot(slot).isEmpty())
                    {
                        inv.insertItem(slot, lots.remove(0), false);
                        ranges++;
                    }
                }
            }
        }
        lines.add("stock : " + ranges + " piles à l'entrepôt" + (lots.isEmpty() ? "" : ", " + lots.size() + " sans place") + ", 20000 couronnes au trésor, 30 caisses");
    }

    @Nullable
    private Blueprint plan(final ServerLevel level, final String pack, final String path)
    {
        final Blueprint plan = StructurePacks.getBlueprint(pack, path, true, level.registryAccess());
        if (plan == null)
        {
            lines.add("FAIL plan introuvable : " + pack + " / " + path);
        }
        return plan;
    }

    private static void command(final MinecraftServer server, final String command)
    {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done || tick > TIMEOUT;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "phase " + phase + (colony == null ? "" : ", bâtiments " + colony.getBuildingManager().getBuildings().size());
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(lines);
        if (colony != null)
        {
            final IBuilding hotel = colony.getBuildingManager().getTownHall();
            out.add((hotel != null && hotel.getBuildingLevel() == 2 ? "PASS" : "FAIL") + " hôtel de ville niveau " + (hotel == null ? "?" : hotel.getBuildingLevel()));
            for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
            {
                out.add("  " + b.getSchematicName() + " niveau " + b.getBuildingLevel() + " en " + b.getPosition().toShortString());
            }
            final long bati = colony.getBuildingManager().getBuildings().values().stream().filter(b -> b.getBuildingLevel() >= 1).count();
            out.add((bati >= 1 + POSES.length ? "PASS " : "FAIL ") + bati + " bâtiments construits sur " + (1 + POSES.length));
        }
        if (phase != Phase.FINI)
        {
            out.add("FAIL arrêté en phase " + phase);
        }
        level.getServer().saveEverything(true, true, true);
        return out;
    }
}
