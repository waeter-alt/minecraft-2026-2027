package fr.kodistan.interregne.client.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.foule.FouleGraphe;
import fr.kodistan.interregne.cite.foule.FoulePayload;
import fr.kodistan.interregne.cite.foule.FouleReception;
import fr.kodistan.interregne.cite.foule.FouleSim;
import fr.kodistan.interregne.cite.foule.FouleVoies;
import fr.kodistan.interregne.cite.foule.FouleZones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The city's crowd on this client: takes the ways and zones the server sends ({@link FouleReception}), clips the ways
 * and walks the passers-by ({@link FouleSim}) every tick within {@link #PORTEE} blocks of the player, the others by
 * bursts of {@link #LOINTAINS} ticks. Keeps for each one what the renderer needs between two ticks (last and current
 * place, way faced, stride), and the little it does on its own: a step aside from a player who comes within a block,
 * facing a player who talks to it.
 * <p>
 * Everything is forgotten at logout and as soon as the client's level is another one (other dimension, other world):
 * the city's crowd never shows at the same coordinates elsewhere.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FouleClient
{
    public static final double PORTEE = 128;
    public static final int LOINTAINS = 20;
    /** Same seed on every client, so two players see the same passers-by. */
    private static final long GRAINE = 0x43495445L;
    /** A jump farther than this between two ticks (a far one's burst, a turn at a crossing) is not smoothed. */
    private static final double SAUT = 1.5;
    private static final double ECART = 0.5;

    @Nullable
    private static FouleGraphe brut;
    @Nullable
    private static FouleSim sim;
    @Nullable
    private static ClientLevel niveau;
    private static boolean lie;

    private static double[] x0 = new double[0];
    private static double[] y0 = new double[0];
    private static double[] z0 = new double[0];
    private static double[] x1 = new double[0];
    private static double[] y1 = new double[0];
    private static double[] z1 = new double[0];
    private static float[] lacet0 = new float[0];
    private static float[] lacet1 = new float[0];
    private static float[] pas0 = new float[0];
    private static float[] pas1 = new float[0];
    private static float[] ampleur0 = new float[0];
    private static float[] ampleur1 = new float[0];
    private static double[] decalX = new double[0];
    private static double[] decalZ = new double[0];
    /** Game time until which this one faces {@link #interlocuteur}. */
    private static long[] parle = new long[0];

    static
    {
        FouleReception.ecouteur = FouleClient::recevoir;
        FouleReception.ecouteurZones = FouleClient::zones;
    }

    private FouleClient()
    {
    }

    private static void recevoir(final FoulePayload.Donnees donnees)
    {
        if (donnees.graphe().voies().isEmpty())
        {
            vider();
            return;
        }
        brut = donnees.graphe();
        niveau = Minecraft.getInstance().level;
        lie = niveau != null;
        construire(donnees.zones());
    }

    private static void zones(final FouleZones zones)
    {
        if (brut != null)
        {
            construire(zones);
        }
    }

    private static void construire(final FouleZones zones)
    {
        final FouleSim s = new FouleSim(FouleVoies.clip(brut, zones), zones, GRAINE);
        final int n = s.passants().size();
        x0 = new double[n];
        y0 = new double[n];
        z0 = new double[n];
        x1 = new double[n];
        y1 = new double[n];
        z1 = new double[n];
        lacet0 = new float[n];
        lacet1 = new float[n];
        pas0 = new float[n];
        pas1 = new float[n];
        ampleur0 = new float[n];
        ampleur1 = new float[n];
        decalX = new double[n];
        decalZ = new double[n];
        parle = new long[n];
        final List<FouleSim.Passant> list = s.passants();
        for (int i = 0; i < n; i++)
        {
            final FouleSim.Passant p = list.get(i);
            x0[i] = x1[i] = p.x();
            y0[i] = y1[i] = p.y();
            z0[i] = z1[i] = p.z();
            lacet0[i] = lacet1[i] = p.lacet();
        }
        sim = s;
        InterregneMod.LOGGER.info("Cité : foule reçue, {} passants sur {} blocs de voie", n, Math.round(s.graphe().longueur()));
    }

    /** Forgets the crowd (logout, another level, a sending of "no crowd here"). */
    public static void vider()
    {
        brut = null;
        sim = null;
        niveau = null;
        lie = false;
        x0 = y0 = z0 = x1 = y1 = z1 = decalX = decalZ = new double[0];
        lacet0 = lacet1 = pas0 = pas1 = ampleur0 = ampleur1 = new float[0];
        parle = new long[0];
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        vider();
        FouleReception.vider();
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (sim == null)
        {
            return;
        }
        if (!lie && mc.level != null)
        {
            niveau = mc.level;
            lie = true;
        }
        if (lie && mc.level != niveau)
        {
            vider();
            FouleReception.vider();
            return;
        }
        final Player player = mc.player;
        if (player == null || mc.isPaused())
        {
            return;
        }
        final FouleSim s = sim;
        final double px = player.getX();
        final double pz = player.getZ();
        final double portee2 = PORTEE * PORTEE;
        s.step(p -> Mth.lengthSquared(p.x() - px, p.z() - pz) < portee2, LOINTAINS);
        final long now = mc.level.getGameTime();
        final List<FouleSim.Passant> list = s.passants();
        for (int i = 0; i < list.size(); i++)
        {
            final FouleSim.Passant p = list.get(i);
            final double nx = p.x();
            final double nz = p.z();
            final double marche = Math.hypot(nx - x1[i], nz - z1[i]);
            final boolean saut = marche > SAUT;
            x0[i] = saut ? nx + decalX[i] : x1[i];
            y0[i] = saut ? p.y() : y1[i];
            z0[i] = saut ? nz + decalZ[i] : z1[i];
            lacet0[i] = lacet1[i];
            pas0[i] = pas1[i];
            ampleur0[i] = ampleur1[i];

            // A step aside, never in the player's way: within a block, half a block away from them
            final double dx = nx - px;
            final double dz = nz - pz;
            final double d = Math.sqrt(dx * dx + dz * dz);
            final double cibleX = d < 1 && d > 1e-3 ? dx / d * ECART : 0;
            final double cibleZ = d < 1 && d > 1e-3 ? dz / d * ECART : 0;
            decalX[i] += (cibleX - decalX[i]) * 0.3;
            decalZ[i] += (cibleZ - decalZ[i]) * 0.3;

            x1[i] = nx + decalX[i];
            y1[i] = p.y();
            z1[i] = nz + decalZ[i];
            if (saut)
            {
                x0[i] = x1[i];
                z0[i] = z1[i];
            }
            if (parle[i] > now)
            {
                lacet1[i] = (float) Math.toDegrees(Math.atan2(-(px - x1[i]), pz - z1[i]));
            }
            else
            {
                lacet1[i] = p.lacet();
            }
            if (saut)
            {
                lacet0[i] = lacet1[i];
            }
            final float vise = (float) Math.min(1, (saut ? 0 : marche) * 4);
            ampleur1[i] += (vise - ampleur1[i]) * 0.4f;
            pas1[i] += ampleur1[i];
        }
    }

    // ---- read by the renderer, the interaction and the bench

    public static boolean actif()
    {
        return sim != null && lie && Minecraft.getInstance().level == niveau;
    }

    public static int nombre()
    {
        return sim == null ? 0 : x1.length;
    }

    public static String role(final int i)
    {
        return sim.passants().get(i).role;
    }

    public static double x(final int i, final float t)
    {
        return Mth.lerp(t, x0[i], x1[i]);
    }

    public static double y(final int i, final float t)
    {
        return Mth.lerp(t, y0[i], y1[i]);
    }

    public static double z(final int i, final float t)
    {
        return Mth.lerp(t, z0[i], z1[i]);
    }

    public static float lacet(final int i, final float t)
    {
        return Mth.rotLerp(t, lacet0[i], lacet1[i]);
    }

    public static float pas(final int i, final float t)
    {
        return Mth.lerp(t, pas0[i], pas1[i]);
    }

    public static float ampleur(final int i, final float t)
    {
        return Mth.lerp(t, ampleur0[i], ampleur1[i]);
    }

    /** Stops this one and turns it to the player for {@code ticks}. */
    public static void parler(final int i, final int ticks)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (sim == null || mc.level == null || i < 0 || i >= parle.length)
        {
            return;
        }
        sim.passants().get(i).arreter(ticks);
        parle[i] = mc.level.getGameTime() + ticks;
    }

    /** How many passers-by stand within this distance (horizontal) of the point. */
    public static int autour(final double x, final double z, final double distance)
    {
        final double d2 = distance * distance;
        int n = 0;
        for (int i = 0; i < x1.length; i++)
        {
            if (Mth.lengthSquared(x1[i] - x, z1[i] - z) <= d2)
            {
                n++;
            }
        }
        return n;
    }
}
