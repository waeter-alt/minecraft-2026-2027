package fr.kodistan.interregne.client.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.foule.FouleGraphe;
import fr.kodistan.interregne.cite.foule.FouleLissage;
import fr.kodistan.interregne.cite.foule.FoulePayload;
import fr.kodistan.interregne.cite.foule.FoulePortes;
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

import java.util.Arrays;
import java.util.List;

/**
 * The city's crowd on this client: takes the ways and zones the server sends ({@link FouleReception}), clips the ways
 * and walks the passers-by ({@link FouleSim}) every tick within {@link #PORTEE} blocks of the player, the others by
 * bursts of {@link #LOINTAINS} ticks. Keeps for each one what the renderer needs between two ticks (last and current
 * place, way faced, stride), and the little it does on its own: its step to its side of the way and aside from a player
 * who comes within a block ({@link FouleLissage}, which bounds how far anybody moves in a tick), facing a player who
 * talks to it.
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
    /**
     * Passers-by per {@link FouleSim#nombre} on this client. The server's count (one per 9 blocks of way, spread over the
     * whole city) left the squares sparse to the eye: most of the crowd within 128 blocks stands behind houses and stalls.
     * Walking costs next to nothing and drawing is capped by {@link FouleNiveaux}, so the client walks more of them.
     * 2.5 until Duncan's visit of 2026-12-11, which found the streets too full: divided by 1.5, then 30 % fewer on
     * 2027-01-01 (FouleDensiteTest). The day's crowd: the night's is a share of it (FouleSim).
     */
    public static final double FACTEUR = 2.5 / 1.5 * 0.7;
    /** A door with the player behind it, this close, lets nobody in or out: they would vanish before their eyes. */
    private static final double DERRIERE = 24;

    @Nullable
    private static FouleGraphe brut;
    @Nullable
    private static FouleSim sim;
    @Nullable
    private static FouleLissage lissage;
    /** The ways and zones the crowd was built from, as sent: the same ones sent again leave it walking. */
    @Nullable
    private static byte[] recu;
    private static List<FoulePortes.Porte> portes = List.of();
    @Nullable
    private static ClientLevel niveau;
    private static boolean lie;

    /** Where each one was drawn at the end of the tick before the last (the bench measures the step from there). */
    private static double[] xp = new double[0];
    private static double[] yp = new double[0];
    private static double[] zp = new double[0];
    private static float[] lacet0 = new float[0];
    private static float[] lacet1 = new float[0];
    private static float[] pas0 = new float[0];
    private static float[] pas1 = new float[0];
    private static float[] ampleur0 = new float[0];
    private static float[] ampleur1 = new float[0];
    /** Game time until which this one faces {@link #interlocuteur}. */
    private static long[] parle = new long[0];
    /** A light tint of each one's clothes and face (ARGB), so two passers-by of the same role are never twins. */
    private static int[] teinte = new int[0];
    /** Each one's height, times a player's, or a child's model for a child (from 0.95 to 1.05). */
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
        final ClientLevel level = Minecraft.getInstance().level;
        final byte[] octets = donnees.octets();
        // Sent again as it was (back in the city, a new sending of the same city): rebuilding would put everybody back
        // at their starting place in one tick
        if (sim != null && level == niveau && Arrays.equals(octets, recu))
        {
            return;
        }
        brut = FoulePortes.auSol(donnees.graphe());
        portes = FoulePortes.de(brut);
        niveau = level;
        lie = niveau != null;
        construire(donnees.zones(), octets);
    }

    private static void zones(final FouleZones zones)
    {
        if (brut == null)
        {
            return;
        }
        final byte[] octets = new FoulePayload.Donnees(brut, zones).octets();
        if (sim == null || !Arrays.equals(octets, recu))
        {
            construire(zones, octets);
        }
    }

    private static void construire(final FouleZones zones, final byte[] octets)
    {
        final FouleGraphe clipped = FouleVoies.clip(brut, zones);
        final FouleSim s = new FouleSim(clipped, zones, GRAINE, (int) Math.round(FouleSim.nombre(clipped) * FACTEUR),
          portes, heure(Minecraft.getInstance().level));
        FoulePortesClient.vider();
        final FouleLissage l = new FouleLissage(s);
        final int n = s.passants().size();
        xp = new double[n];
        yp = new double[n];
        zp = new double[n];
        lacet0 = new float[n];
        lacet1 = new float[n];
        pas0 = new float[n];
        pas1 = new float[n];
        ampleur0 = new float[n];
        ampleur1 = new float[n];
        parle = new long[n];
        teinte = new int[n];
        taille = new float[n];
        final List<FouleSim.Passant> list = s.passants();
        for (int i = 0; i < n; i++)
        {
            final FouleSim.Passant p = list.get(i);
            xp[i] = p.x();
            yp[i] = p.y();
            zp[i] = p.z();
            lacet0[i] = lacet1[i] = p.lacet();
            // The client's own hash of the seed; its low bits are the side of the way (FouleLissage)
            final long h = FouleLissage.hache(p.graine);
            final float clair = 0.78f + 0.22f * ((h >>> 16) & 0xFF) / 255f;
            final float[] ton = TONS[(int) ((h >>> 24) & 0xFF) % TONS.length];
            teinte[i] = 0xFF000000 | canal(clair * ton[0]) << 16 | canal(clair * ton[1]) << 8 | canal(clair * ton[2]);
            taille[i] = 0.95f + 0.1f * ((h >>> 32) & 0xFF) / 255f;
        }
        lissage = l;
        recu = octets;
        sim = s;
        InterregneMod.LOGGER.info("Cité : foule reçue, {} passants dont {} dehors, {} blocs de voie, {} portes", n, dehors(),
          Math.round(s.graphe().longueur()), s.portes().size());
    }

    private static long heure(@Nullable final ClientLevel level)
    {
        return level == null ? 6000 : level.getDayTime();
    }

    /** How many passers-by are in the streets now. */
    public static int dehors()
    {
        return sim == null ? 0 : (int) sim.passants().stream().filter(p -> !p.dedans()).count();
    }

    /** At home: not drawn, not met. */
    public static boolean dedans(final int i)
    {
        return sim.passants().get(i).dedans();
    }

    /** Forgets the crowd (logout, another level, a sending of "no crowd here"). */
    public static void vider()
    {
        FoulePortesClient.vider();
        brut = null;
        portes = List.of();
        sim = null;
        lissage = null;
        recu = null;
        niveau = null;
        lie = false;
        xp = yp = zp = new double[0];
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
        final FouleLissage l = lissage;
        final ClientLevel level = mc.level;
        final double px = player.getX();
        final double pz = player.getZ();
        final double portee2 = PORTEE * PORTEE;
        s.heure(heure(level));
        final double py = player.getY();
        // Nor while they stand in the doorway: the leaf shuts on whoever goes in
        s.fermer(d -> d.derriere(px, py, pz, DERRIERE) || Mth.lengthSquared(d.x() + 0.5 - px, d.y() - py, d.z() + 0.5 - pz) < 2.25);
        s.step(p -> Mth.lengthSquared(p.x() - px, p.z() - pz) < portee2, LOINTAINS);
        FoulePortesClient.tick(level, s, px, pz);
        final int n = l.nombre();
        for (int i = 0; i < n; i++)
        {
            xp[i] = l.x1(i);
            yp[i] = l.y1(i);
            zp[i] = l.z1(i);
        }
        final long now = level.getGameTime();
        l.pas(now, px, pz, PORTEE, (x, y, z) -> libre(s, level, x, y, z));
        final List<FouleSim.Passant> list = s.passants();
        for (int i = 0; i < n; i++)
        {
            final FouleSim.Passant p = list.get(i);
            final boolean saut = l.saut(i);
            lacet0[i] = lacet1[i];
            pas0[i] = pas1[i];
            ampleur0[i] = ampleur1[i];
            if (parle[i] > now)
            {
                lacet1[i] = (float) Math.toDegrees(Math.atan2(-(px - l.x1(i)), pz - l.z1(i)));
            }
            else
            {
                final FouleSim.Passant v = s.voisin(p);
                lacet1[i] = v == null ? p.lacet()
                  : Mth.approachDegrees(lacet1[i], (float) Math.toDegrees(Math.atan2(-(l.x1(v.index) - l.x1(i)), l.z1(v.index) - l.z1(i))), 12);
            }
            if (saut)
            {
                lacet0[i] = lacet1[i];
            }
            final float vise = (float) Math.min(1, l.marche(i) * 4);
            ampleur1[i] += (vise - ampleur1[i]) * 0.4f;
            pas1[i] += ampleur1[i];
        }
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
        return sim == null ? 0 : lissage.nombre();
    }

    public static String role(final int i)
    {
        return sim.passants().get(i).role;
    }

    /** The skin worn (FouleSim.PEAUX_ADULTES or PEAUX_ENFANTS). */
    public static String peau(final int i)
    {
        return sim.passants().get(i).peau;
    }

    public static boolean enfant(final int i)
    {
        return sim.passants().get(i).enfant;
    }

    public static double x(final int i, final float t)
    {
        return Mth.lerp(t, lissage.x0(i), lissage.x1(i));
    }

    public static double y(final int i, final float t)
    {
        return Mth.lerp(t, lissage.y0(i), lissage.y1(i));
    }

    public static double z(final int i, final float t)
    {
        return Mth.lerp(t, lissage.z0(i), lissage.z1(i));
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
        for (int i = 0; i < nombre(); i++)
        {
            if (!dedans(i) && Mth.lengthSquared(lissage.x1(i) - x, lissage.z1(i) - z) <= d2)
            {
                n++;
            }
        }
        return n;
    }

    /**
     * The steps of the last tick of those within {@code distance} (horizontal) of the point, as drawn, a jump that was
     * not smoothed included: {@code [0]} the longest in plan, {@code [1]} how many were longer than {@code saut} in 3D.
     */
    public static double[] pasDuTick(final double x, final double z, final double distance, final double saut)
    {
        final double d2 = distance * distance;
        double max = 0;
        int sauts = 0;
        for (int i = 0; i < nombre(); i++)
        {
            final double x1 = lissage.x1(i);
            final double y1 = lissage.y1(i);
            final double z1 = lissage.z1(i);
            if (dedans(i) || Mth.lengthSquared(x1 - x, z1 - z) > d2)
            {
                continue;
            }
            max = Math.max(max, Math.hypot(x1 - xp[i], z1 - zp[i]));
            if (Mth.lengthSquared(x1 - xp[i], y1 - yp[i], z1 - zp[i]) > saut * saut)
            {
                sauts++;
            }
        }
        return new double[] {max, sauts};
    }
}
