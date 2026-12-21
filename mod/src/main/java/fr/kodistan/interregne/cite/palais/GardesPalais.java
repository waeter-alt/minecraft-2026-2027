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
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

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
    /** One look every 5 s until done: the city may be generated while the server runs. */
    private static final int PERIODE = 100;

    /** A guard: its block from the fountain, where it looks. */
    record Poste(int dx, int dz, Direction regard)
    {
    }

    static final List<Poste> POSTES = postes();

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

    static String cle(final int index)
    {
        return "palais/garde-" + index;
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
        if (zone.palace().isEmpty())
        {
            final CityZone avecPalais = CiteGenerator.musicZone(plan, zone.dimension(), fx, fz);
            if (!avecPalais.palace().isEmpty())
            {
                MusicSync.setCityZone(server, avecPalais);
                InterregneMod.LOGGER.info("Cité : le palais rejoint la zone de la cité (fontaine en {} {})", fx, fz);
            }
        }
        poster(level, fx, fz);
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
