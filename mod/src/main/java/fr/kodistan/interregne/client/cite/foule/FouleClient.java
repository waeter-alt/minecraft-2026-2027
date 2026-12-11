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
import net.minecraft.core.BlockPos;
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
    /**
     * Passers-by per {@link FouleSim#nombre} on this client. The server's count (one per 9 blocks of way, spread over the
     * whole city) left the squares sparse to the eye: most of the crowd within 128 blocks stands behind houses and stalls.
     * Walking costs next to nothing and drawing is capped by {@link FouleNiveaux}, so the client walks more of them.
     * 2.5 until Duncan's visit of 2026-12-11, which found the streets too full: divided by 1.5 (FouleDensiteTest).
     */
    public static final double FACTEUR = 2.5 / 1.5;
    /** Widest step to one side of the way (blocks), so the crowd fills a street or a square instead of walking in file. */
    private static final double COTE = 1.25;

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
    /** Each one's own side of the way, from -1 to 1 (times {@link #COTE}), and the side step it takes now. */
    private static double[] cote = new double[0];
    private static double[] coteX = new double[0];
    private static double[] coteZ = new double[0];
    /** The side step aimed at (x, z), looked for again every {@link #REVOIR} ticks only: it reads blocks. */
    private static double[] visX = new double[0];
    private static double[] visZ = new double[0];
    private static final int REVOIR = 4;
    /** A light tint of each one's clothes and face (ARGB), so two passers-by of the same role are never twins. */
    private static int[] teinte = new int[0];
    /** Each one's height, times a player's (from 0.9 to 1.03). */
    private static float[] taille = new float[0];
    /** Tones the tint picks from (red, green, blue factors): plain, warm, cool, faded green. */
    private static final float[][] TONS = {{1f, 1f, 1f}, {1f, 0.9f, 0.78f}, {0.85f, 0.92f, 1f}, {0.92f, 0.97f, 0.82f}};
    private static final BlockPos.MutableBlockPos CASE = new BlockPos.MutableBlockPos();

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
        final FouleGraphe clipped = FouleVoies.clip(brut, zones);
        final FouleSim s = new FouleSim(clipped, zones, GRAINE, (int) Math.round(FouleSim.nombre(clipped) * FACTEUR));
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
        cote = new double[n];
        coteX = new double[n];
        coteZ = new double[n];
        visX = new double[n];
        visZ = new double[n];
        teinte = new int[n];
        taille = new float[n];
        final List<FouleSim.Passant> list = s.passants();
        for (int i = 0; i < n; i++)
        {
            final FouleSim.Passant p = list.get(i);
            x0[i] = x1[i] = p.x();
            y0[i] = y1[i] = p.y();
            z0[i] = z1[i] = p.z();
            lacet0[i] = lacet1[i] = p.lacet();
            // Own hash of the passer-by's seed: FouleSim's draws are not to be reused here
            long h = p.graine ^ 0x5DEECE66DL;
            h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
            h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
            h ^= h >>> 33;
            cote[i] = ((h & 0xFFFF) / 65535.0) * 2 - 1;
            final float clair = 0.78f + 0.22f * ((h >>> 16) & 0xFF) / 255f;
            final float[] ton = TONS[(int) ((h >>> 24) & 0xFF) % TONS.length];
            teinte[i] = 0xFF000000 | canal(clair * ton[0]) << 16 | canal(clair * ton[1]) << 8 | canal(clair * ton[2]);
            taille[i] = 0.9f + 0.13f * ((h >>> 32) & 0xFF) / 255f;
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
        x0 = y0 = z0 = x1 = y1 = z1 = decalX = decalZ = cote = coteX = coteZ = visX = visZ = new double[0];
        teinte = new int[0];
        taille = new float[0];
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
            // Measured on the way itself, without the steps aside of the last tick
            final double marche = Math.hypot(nx - (x1[i] - decalX[i] - coteX[i]), nz - (z1[i] - decalZ[i] - coteZ[i]));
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
            cote(s, mc.level, i, p, d < PORTEE, (now + i) % REVOIR == 0);

            x1[i] = nx + decalX[i] + coteX[i];
            y1[i] = p.y();
            z1[i] = nz + decalZ[i] + coteZ[i];
            if (saut)
            {
                coteX[i] = coteZ[i] = 0;
                x1[i] = nx + decalX[i];
                z1[i] = nz + decalZ[i];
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

    /**
     * Moves the side step of this one toward its own side of the way: the side is taken across the way, the same
     * whichever way it walks (it does not cross the street at each turn back), fully taken while it is slowed behind
     * somebody (it walks beside them instead of glued behind), and shortened, down to the middle of the way, where the
     * step would put it in a wall, over a hole or in a vendor's zone. Far from the player it walks the middle.
     */
    private static void cote(final FouleSim s, final ClientLevel level, final int i, final FouleSim.Passant p, final boolean proche, final boolean revoir)
    {
        if (!proche)
        {
            visX[i] = visZ[i] = 0;
        }
        else if (revoir)
        {
            double voulu;
            double ax;
            double az;
            final double yaw = Math.toRadians(p.lacet());
            ax = Math.cos(yaw);
            az = Math.sin(yaw);
            if (ax < -1e-6 || (Math.abs(ax) <= 1e-6 && az < 0))
            {
                ax = -ax;
                az = -az;
            }
            final double c = p.ralenti() ? Math.copySign(1, cote[i]) : cote[i];
            voulu = c * COTE;
            while (Math.abs(voulu) > 0.2 && !libre(s, level, p.x() + ax * voulu, p.y(), p.z() + az * voulu)
                     || Math.abs(voulu) > 0.2 && !libre(s, level, p.x() + ax * voulu / 2, p.y(), p.z() + az * voulu / 2))
            {
                voulu /= 2;
            }
            if (Math.abs(voulu) <= 0.2)
            {
                voulu = 0;
            }
            visX[i] = ax * voulu;
            visZ[i] = az * voulu;
        }
        coteX[i] += (visX[i] - coteX[i]) * 0.12;
        coteZ[i] += (visZ[i] - coteZ[i]) * 0.12;
    }

    /** Room for a body standing at this place: no wall at the feet nor at the head, a floor under them, out of any zone. */
    private static boolean libre(final FouleSim s, final ClientLevel level, final double x, final double y, final double z)
    {
        if (s.zones().dedans(x, z))
        {
            return false;
        }
        final int bx = Mth.floor(x);
        final int by = Mth.floor(y + 0.1);
        final int bz = Mth.floor(z);
        if (!level.hasChunkAt(CASE.set(bx, by, bz)))
        {
            return false;
        }
        if (!level.getBlockState(CASE).getCollisionShape(level, CASE).isEmpty())
        {
            return false;
        }
        CASE.set(bx, by + 1, bz);
        if (!level.getBlockState(CASE).getCollisionShape(level, CASE).isEmpty())
        {
            return false;
        }
        CASE.set(bx, by - 1, bz);
        return !level.getBlockState(CASE).getCollisionShape(level, CASE).isEmpty();
    }

    private static int canal(final float f)
    {
        return Mth.clamp(Math.round(f * 255), 0, 255);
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

    /** This one's tint, as the color argument of a model or a vertex (ARGB). */
    public static int teinte(final int i)
    {
        return teinte[i];
    }

    public static float taille(final int i)
    {
        return taille[i];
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
