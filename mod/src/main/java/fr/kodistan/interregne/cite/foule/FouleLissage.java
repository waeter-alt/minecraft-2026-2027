package fr.kodistan.interregne.cite.foule;

import java.util.List;

/**
 * What a client adds to the walk of {@link FouleSim}, without any Minecraft class so the tests run it: each one's step to
 * its own side of the way, the gap it leaves to a player who comes within a block, and the place drawn at the last and
 * at the current tick. Both offsets move toward their aim by at most {@link #COTE_MAX} and {@link #DECAL_MAX} per tick,
 * so, with the walk and the seam of a turn at a crossing, nobody moves more than 0.15 block in a tick in plan.
 * <p>
 * Blocks are read through {@link Libre}, the player's place is given at each tick. A move farther than {@link #SAUT}
 * between two ticks is not smoothed: it only happens when the crowd is built and to the far ones, walked by bursts out
 * of sight.
 */
public final class FouleLissage
{
    /** Room for a body standing at this place: the client reads the blocks and the zones there. */
    @FunctionalInterface
    public interface Libre
    {
        boolean test(double x, double y, double z);
    }

    public static final double SAUT = 1.5;
    /** Gap left to a player at a block's distance and less: {@code ECART × (1 − d)}, away from them. */
    public static final double ECART = 0.5;
    /** Widest step to one side of the way (blocks), so the crowd fills a street or a square instead of walking in file. */
    public static final double COTE = 1.25;
    /** The same for those who stand about at night: a gathering in front of the door, not a queue. */
    public static final double COTE_VEILLEE = 2.5;
    public static final double COTE_MAX = 0.03;
    public static final double DECAL_MAX = 0.03;
    /** The side step aimed at is looked for again every this many ticks only: it reads blocks. */
    public static final int REVOIR = 4;

    private final FouleSim sim;
    private final double[] x0;
    private final double[] y0;
    private final double[] z0;
    private final double[] x1;
    private final double[] y1;
    private final double[] z1;
    private final double[] decalX;
    private final double[] decalZ;
    /** Each one's own side of the way, from -1 to 1 (times {@link #COTE}), and the side step it takes now. */
    private final double[] cote;
    private final double[] coteX;
    private final double[] coteZ;
    private final double[] visX;
    private final double[] visZ;
    /** Distance walked on the way at the last tick, without the offsets (0 after a jump). */
    private final double[] marche;
    private final boolean[] saut;

    public FouleLissage(final FouleSim sim)
    {
        this.sim = sim;
        final List<FouleSim.Passant> list = sim.passants();
        final int n = list.size();
        x0 = new double[n];
        y0 = new double[n];
        z0 = new double[n];
        x1 = new double[n];
        y1 = new double[n];
        z1 = new double[n];
        decalX = new double[n];
        decalZ = new double[n];
        cote = new double[n];
        coteX = new double[n];
        coteZ = new double[n];
        visX = new double[n];
        visZ = new double[n];
        marche = new double[n];
        saut = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            final FouleSim.Passant p = list.get(i);
            x0[i] = x1[i] = p.x();
            y0[i] = y1[i] = p.y();
            z0[i] = z1[i] = p.z();
            cote[i] = ((hache(p.graine) & 0xFFFF) / 65535.0) * 2 - 1;
        }
    }

    /**
     * The client's own hash of a passer-by's seed (FouleSim's draws are not to be reused): its low 16 bits give the side
     * of the way, the client takes the others for the tint and the height.
     */
    public static long hache(final long graine)
    {
        long h = graine ^ 0x5DEECE66DL;
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return h ^ (h >>> 33);
    }

    public FouleSim sim()
    {
        return sim;
    }

    public int nombre()
    {
        return x1.length;
    }

    /**
     * One tick, after {@link FouleSim#step}: {@code tick} spreads the block reads over {@link #REVOIR} ticks; the player
     * stands at ({@code px}, {@code pz}) (NaN: no player); only those within {@code portee} of them step aside.
     */
    public void pas(final long tick, final double px, final double pz, final double portee, final Libre libre)
    {
        final List<FouleSim.Passant> list = sim.passants();
        for (int i = 0; i < list.size(); i++)
        {
            final FouleSim.Passant p = list.get(i);
            final double nx = p.x();
            final double nz = p.z();
            if (p.dedans())
            {
                // Not drawn: waits, without any side step left, exactly where it will be seen again
                decalX[i] = decalZ[i] = coteX[i] = coteZ[i] = visX[i] = visZ[i] = marche[i] = 0;
                saut[i] = false;
                x0[i] = x1[i] = nx;
                y0[i] = y1[i] = p.y();
                z0[i] = z1[i] = nz;
                continue;
            }
            final double m = Math.hypot(nx - (x1[i] - decalX[i] - coteX[i]), nz - (z1[i] - decalZ[i] - coteZ[i]));
            saut[i] = m > SAUT;
            marche[i] = saut[i] ? 0 : m;
            x0[i] = x1[i];
            y0[i] = y1[i];
            z0[i] = z1[i];

            final double dx = nx - px;
            final double dz = nz - pz;
            final double d = Math.sqrt(dx * dx + dz * dz);
            final boolean joueur = !Double.isNaN(d);
            final double k = joueur && d < 1 && d > 1e-3 ? ECART * (1 - d) / d : 0;
            approcher(decalX, decalZ, i, dx * k, dz * k, DECAL_MAX);
            cote(i, p, joueur && d < portee, Math.floorMod(tick + i, REVOIR) == 0, libre);

            x1[i] = nx + decalX[i] + coteX[i];
            y1[i] = p.y();
            z1[i] = nz + decalZ[i] + coteZ[i];
            if (saut[i])
            {
                x0[i] = x1[i];
                y0[i] = y1[i];
                z0[i] = z1[i];
            }
        }
    }

    /**
     * Moves the side step of this one toward its own side of the way: the side is taken across the way, the same
     * whichever way it walks (it does not cross the street at each turn back), fully taken while it is slowed behind
     * somebody (it walks beside them instead of glued behind), and shortened, down to the middle of the way, where the
     * step would put it in a wall, over a hole or in a vendor's zone. Far from the player it walks the middle.
     */
    private void cote(final int i, final FouleSim.Passant p, final boolean proche, final boolean revoir, final Libre libre)
    {
        if (!proche || sim.centre(p))
        {
            visX[i] = visZ[i] = 0;
        }
        else if (revoir)
        {
            final double yaw = Math.toRadians(p.lacet());
            double ax = Math.cos(yaw);
            double az = Math.sin(yaw);
            if (ax < -1e-6 || (Math.abs(ax) <= 1e-6 && az < 0))
            {
                ax = -ax;
                az = -az;
            }
            double voulu = sim.deCote(p, cote[i]);
            while (Math.abs(voulu) > 0.2 && !libre.test(p.x() + ax * voulu, p.y(), p.z() + az * voulu)
                     || Math.abs(voulu) > 0.2 && !libre.test(p.x() + ax * voulu / 2, p.y(), p.z() + az * voulu / 2))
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
        approcher(coteX, coteZ, i, visX[i], visZ[i], COTE_MAX);
    }

    /** Moves (ax[i], az[i]) toward (cx, cz) by at most {@code max}, in a straight line. */
    private static void approcher(final double[] ax, final double[] az, final int i, final double cx, final double cz, final double max)
    {
        final double ex = cx - ax[i];
        final double ez = cz - az[i];
        final double e = Math.hypot(ex, ez);
        if (e <= max)
        {
            ax[i] = cx;
            az[i] = cz;
        }
        else
        {
            ax[i] += ex / e * max;
            az[i] += ez / e * max;
        }
    }

    public double x0(final int i)
    {
        return x0[i];
    }

    public double y0(final int i)
    {
        return y0[i];
    }

    public double z0(final int i)
    {
        return z0[i];
    }

    public double x1(final int i)
    {
        return x1[i];
    }

    public double y1(final int i)
    {
        return y1[i];
    }

    public double z1(final int i)
    {
        return z1[i];
    }

    /** Distance walked on the way at the last tick, without the offsets; 0 at a jump. */
    public double marche(final int i)
    {
        return marche[i];
    }

    /** Whether this one moved farther than {@link #SAUT} at the last tick (not smoothed). */
    public boolean saut(final int i)
    {
        return saut[i];
    }
}
