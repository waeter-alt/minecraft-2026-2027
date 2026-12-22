package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGenerator;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.music.MusicSync;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The palace's guards on the great stair (Duncan, 2026-12-21: in rows, motionless, menacing), and the palace in the
 * city's zone of a world whose zone was saved before the palace had one.
 * <p>
 * Duncan's city world is locked against generation (CiteLock), so neither comes from the "pnj" layer: once the city's
 * zone is known, each guard is brought to life through {@link CiteSpawns} under its own key, once; a world that already
 * has them is left alone. The guards stand on the stair's landings, backs to the parapets, facing its axis, and four
 * stand on the top terrace facing down the stair. Their height is the ground's: no plan height is needed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class GardesPalais
{
    public static final String ROLE = "garde_palais";
    /** The imperial throne (Hall: local 49, 4 of the palace, plan x -1, z -246). */
    private static final ResourceLocation TRONE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "trone_imperial");
    private static final int TRONE_DX = -1;
    private static final int TRONE_DZ = -246;
    /** One look every 5 s until done: the city may be generated while the server runs. */
    private static final int PERIODE = 100;

    /** A guard: its block from the fountain, where it looks. */
    record Poste(int dx, int dz, Direction regard)
    {
    }

    static final List<Poste> POSTES = postes();

    /**
     * The throne hall's guards (Duncan, 2026-12-22: two rows along the pillars and by the imperial throne): the palace's
     * frame is the plan's (lx - 50, lz - 250), so the hall's pillar rows x 40 and 59 stand at dx -10 and 9, the throne at
     * dz -246. One row a side, each guard beside a pillar facing the nave; two on the dais beside the throne, two at its foot.
     */
    static final List<Poste> POSTES_SALLE = postesSalle();

    /** The imperial guards the throne hall had before (Hall's figurants), by their marker's tag: Duncan wants them gone. */
    static final Set<String> ANCIENS_DE_LA_SALLE = Set.of("garde_imperial#trone-o", "garde_imperial#trone-e", "garde_imperial#porte-salle",
      "garde_imperial#porte-salle-b");

    private static boolean fait;

    private GardesPalais()
    {
    }

    private static List<Poste> postes()
    {
        final List<Poste> out = new ArrayList<>();
        // Landings A, B (the middle, where the palace's sign comes down) and C: three a side; the foot of the stair: one a side
        for (final int dz : new int[] {-107, -102, -97, -81, -76, -71, -55, -50, -45, -30})
        {
            out.add(new Poste(-14, dz, Direction.EAST));
            out.add(new Poste(13, dz, Direction.WEST));
        }
        for (final int dx : new int[] {-13, -10, 9, 12})
        {
            out.add(new Poste(dx, -123, Direction.SOUTH));
        }
        return List.copyOf(out);
    }

    private static List<Poste> postesSalle()
    {
        final List<Poste> out = new ArrayList<>();
        for (final int dz : new int[] {-237, -232, -227, -222, -217})
        {
            out.add(new Poste(-8, dz, Direction.EAST));
            out.add(new Poste(7, dz, Direction.WEST));
        }
        // On the dais, either side of the throne, and at the dais' foot either side of the runner
        out.add(new Poste(-5, -243, Direction.SOUTH));
        out.add(new Poste(4, -243, Direction.SOUTH));
        out.add(new Poste(-5, -239, Direction.SOUTH));
        out.add(new Poste(4, -239, Direction.SOUTH));
        return List.copyOf(out);
    }

    static String cle(final int index)
    {
        return "palais/garde-" + index;
    }

    static String cleSalle(final int index)
    {
        return "palais/salle-garde-" + index;
    }

    /**
     * The hall's old imperial guards never come back into the world: each one that loads with its chunk is turned away,
     * and so leaves the save with it. Nothing else is touched.
     */
    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ShopkeeperEntity garde && ancienDeLaSalle(
          garde.getPersistentData().getString(CiteSpawns.TAG)))
        {
            event.setCanceled(true);
        }
    }

    static boolean ancienDeLaSalle(final String cle)
    {
        final int slash = cle.lastIndexOf('/');
        return cle.startsWith("palais_imperial") && ANCIENS_DE_LA_SALLE.contains(cle.substring(slash + 1));
    }

    /** Another world may open next in the same game. */
    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        fait = false;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (fait || server.getTickCount() % PERIODE != 7)
        {
            return;
        }
        final CityZone zone = Empire.get(server).cityZone();
        if (zone == null || zone.walls().isEmpty())
        {
            return;
        }
        final CitePlan plan = CitePlan.load();
        final double[] fontaine = fontaine(plan, zone);
        final ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(zone.dimension())));
        if (fontaine == null || level == null)
        {
            fait = true;
            return;
        }
        final int fx = (int) Math.round(fontaine[0]);
        final int fz = (int) Math.round(fontaine[1]);
        // A zone saved before the palace had one, or when it started in the middle of the stair: only its palace changes
        final List<CityZone.Point> palais = CiteGenerator.musicZone(plan, zone.dimension(), fx, fz).palace();
        if (!palais.isEmpty() && !palais.equals(zone.palace()))
        {
            MusicSync.setCityZone(server, new CityZone(zone.dimension(), zone.walls(), zone.towers(), zone.boxes(), palais));
            InterregneMod.LOGGER.info("Cité : le palais de la zone de la cité est remis au plan (fontaine en {} {})", fx, fz);
        }
        poster(level, fx, fz);
        posterSalle(level, fx, fz);
        fait = true;
    }

    /**
     * The fountain of the city whose zone this is: the zone's first wall point is the plan's first hexagon point moved
     * there. Null when the zone was not made from this plan (its walls do not match).
     */
    @Nullable
    public static double[] fontaine(final CitePlan plan, final CityZone zone)
    {
        final double fx = zone.walls().get(0).x() - plan.hexagon[0][0];
        final double fz = zone.walls().get(0).z() - plan.hexagon[0][1];
        if (zone.walls().size() != plan.hexagon.length)
        {
            return null;
        }
        for (int i = 0; i < plan.hexagon.length; i++)
        {
            if (Math.abs(zone.walls().get(i).x() - fx - plan.hexagon[i][0]) > 0.01 || Math.abs(zone.walls().get(i).z() - fz - plan.hexagon[i][1]) > 0.01)
            {
                return null;
            }
        }
        return new double[] {fx, fz};
    }

    private static void posterSalle(final ServerLevel level, final int fx, final int fz)
    {
        final CiteSpawns spawns = CiteSpawns.get(level.getServer());
        // The world's height is looked at, not the plan's (a test world sits lower): the throne stands three blocks over the
        // hall's floor (Hall: throne at a + 3); the search starts a little above the dais
        final Integer trone = trone(level, fx + TRONE_DX, fz + TRONE_DZ);
        if (trone == null)
        {
            InterregneMod.LOGGER.warn("Cité : trône impérial introuvable en {} {}, pas de gardes dans la salle du trône", fx + TRONE_DX, fz + TRONE_DZ);
            return;
        }
        final int haut = trone + 3;
        int poses = 0;
        for (int i = 0; i < POSTES_SALLE.size(); i++)
        {
            final String cle = cleSalle(i);
            if (spawns.known(cle))
            {
                continue;
            }
            final Poste poste = POSTES_SALLE.get(i);
            final int x = fx + poste.dx();
            final int z = fz + poste.dz();
            level.getChunk(x >> 4, z >> 4);
            final BlockPos pos = sol(level, x, haut, z);
            if (pos == null)
            {
                InterregneMod.LOGGER.warn("Cité : pas de sol pour le garde {} de la salle du trône en {} {}", i, x, z);
                continue;
            }
            final Object cree = spawns.apply(level, new Marker(Marker.Kind.PNJ, x, pos.getY(), z, poste.regard(), ROLE, cle), pos);
            if (cree instanceof ShopkeeperEntity garde)
            {
                garde.place(garde.getX(), garde.getY(), garde.getZ(), poste.regard().toYRot(), true);
                poses++;
            }
        }
        if (poses > 0)
        {
            InterregneMod.LOGGER.info("Cité : {} gardes en poste dans la salle du trône (trône en Y {})", poses, trone);
        }
    }

    /** The imperial throne's height in its column, null when it is not there. */
    @Nullable
    static Integer trone(final ServerLevel level, final int x, final int z)
    {
        level.getChunk(x >> 4, z >> 4);
        for (int y = level.getMaxBuildHeight() - 1; y >= level.getMinBuildHeight(); y--)
        {
            final ResourceLocation id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock());
            if (TRONE.equals(id))
            {
                return y;
            }
        }
        return null;
    }

    /** The first cell under {@code haut} where a guard stands: feet and head free and dry, a sturdy floor (a carpet's cell counts). */
    @Nullable
    static BlockPos sol(final ServerLevel level, final int x, final int haut, final int z)
    {
        for (int y = haut; y > haut - 16; y--)
        {
            final BlockPos pieds = new BlockPos(x, y, z);
            if (libre(level, pieds) && libre(level, pieds.above()) && level.getBlockState(pieds.below()).isFaceSturdy(level, pieds.below(), Direction.UP))
            {
                return pieds;
            }
        }
        return null;
    }

    private static boolean libre(final ServerLevel level, final BlockPos p)
    {
        final BlockState s = level.getBlockState(p);
        return s.getFluidState().isEmpty() && !s.isCollisionShapeFullBlock(level, p) && s.getCollisionShape(level, p).max(Direction.Axis.Y) <= 0.5;
    }

    private static void poster(final ServerLevel level, final int fx, final int fz)
    {
        final CiteSpawns spawns = CiteSpawns.get(level.getServer());
        int poses = 0;
        for (int i = 0; i < POSTES.size(); i++)
        {
            final String cle = cle(i);
            if (spawns.known(cle))
            {
                continue;
            }
            final Poste poste = POSTES.get(i);
            final int x = fx + poste.dx();
            final int z = fz + poste.dz();
            level.getChunk(x >> 4, z >> 4);
            final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            final BlockPos pos = new BlockPos(x, y, z);
            final Object cree = spawns.apply(level, new Marker(Marker.Kind.PNJ, x, y, z, poste.regard(), ROLE, cle), pos);
            if (cree instanceof ShopkeeperEntity garde)
            {
                // Body locked toward the stair's axis: a guard never turns to follow a player
                garde.place(garde.getX(), garde.getY(), garde.getZ(), poste.regard().toYRot(), true);
                poses++;
            }
        }
        if (poses > 0)
        {
            InterregneMod.LOGGER.info("Cité : {} gardes du palais en poste sur le grand escalier", poses);
        }
    }
}
