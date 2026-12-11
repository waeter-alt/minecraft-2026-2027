package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The crowd's walk, without any entity: N passers-by on the clipped ways, each led by its own seed (role, skin, pace,
 * stops, choices at crossings), so the same seed gives the same walk on every client and in the tests.
 * <p>
 * Two rules hold at every step: nobody is ever inside a zone ({@link FouleZones}): a step that would enter one is
 * refused and the passer-by turns back, counted in {@link #refus()}; and on a way, one who comes within
 * {@link #PROCHE} of another walking the same way ahead slows down behind them instead of walking through.
 * <p>
 * Nobody jumps either: taking another way at a crossing lands on a cell of that way up to a block and a half away, so
 * the place shown keeps a {@link Passant#raccord seam} to the old one, worn away by at most {@link #RACCORD_MAX} per tick.
 */
public final class FouleSim
{
    /** Blocks of way per passer-by (the old crowd of entities stood one every 38 blocks of street). */
    public static final double DENSITE = 9;
    /** The adults' roles; an adult wears the skin of its role. */
    public static final List<String> ROLES = List.of("passant", "passante", "bourgeois", "ouvrier");
    /** The children's role, out of {@link #ROLES}: they have their own lines and none of the adults' skins. */
    public static final String ROLE_ENFANT = "enfant";
    public static final double PART_ENFANTS = 0.3;
    public static final List<String> PEAUX_ADULTES = ROLES;
    public static final List<String> PEAUX_ENFANTS = List.of("enfant_garcon", "enfant_fille", "enfant_mousse");
    /** Most the seam left by a turn at a crossing shrinks in a tick (blocks, in a straight line). */
    public static final double RACCORD_MAX = 0.03;
    public static final double VITESSE_MIN = 0.035;
    public static final double VITESSE_MAX = 0.06;
    public static final int PAUSE_MIN = 40;
    public static final int PAUSE_MAX = 120;
    public static final double PROCHE = 0.8;
    /** Chance, at each new cell, of a stop; and of taking another way at a crossing. */
    private static final double CHANCE_PAUSE = 1.0 / 160;
    private static final double CHANCE_BIFURQUE = 0.3;
    /** Cells walked after a turn at a crossing before the next one is considered. */
    private static final int APRES_BIFURCATION = 6;

    public static final class Passant
    {
        public final int index;
        public final long graine;
        public final String role;
        public final boolean enfant;
        /** The id of the skin worn: textures/entity/foule/&lt;id&gt;.png, or textures/entity/vendeur/&lt;id&gt;.png for an adult. */
        public final String peau;
        public final double vitesse;
        private long rng;
        int voie;
        double s;
        int sens;
        int pause;
        int calme;
        int cellule;
        boolean ralenti;
        double x;
        double y;
        double z;
        /** Shown place minus place on the way, left by the last turn at a crossing and worn away tick after tick. */
        double rx;
        double ry;
        double rz;
        float lacet;

        Passant(final int index, final long graine, final double phase)
        {
            this.index = index;
            this.graine = graine;
            this.rng = graine;
            final String adulte = ROLES.get((int) Math.floorMod(next(), (long) ROLES.size()));
            this.vitesse = VITESSE_MIN + (VITESSE_MAX - VITESSE_MIN) * unit();
            // Children one passer-by in three or so along the index, not at random: a client of any size sees 30 %
            // of them, and the seed's draws above stay those of the walk
            final double rang = phase + index * 0.6180339887498949;
            this.enfant = rang - Math.floor(rang) < PART_ENFANTS;
            long h = graine ^ 0x6A09E667F3BCC909L;
            h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
            h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
            h ^= h >>> 33;
            this.role = enfant ? ROLE_ENFANT : adulte;
            this.peau = enfant ? PEAUX_ENFANTS.get((int) Math.floorMod(h, (long) PEAUX_ENFANTS.size())) : adulte;
        }

        long next()
        {
            rng += 0x9E3779B97F4A7C15L;
            long z = rng;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }

        double unit()
        {
            return (next() >>> 11) * 0x1.0p-53;
        }

        /** The place shown: on the way, plus what is left of the seam of the last turn at a crossing. */
        public double x()
        {
            return x + rx;
        }

        public double y()
        {
            return y + ry;
        }

        public double z()
        {
            return z + rz;
        }

        /** What is left of the seam (blocks). */
        public double raccord()
        {
            return Math.sqrt(rx * rx + ry * ry + rz * rz);
        }

        /** Where the body faces, in Minecraft's degrees (0 = south). */
        public float lacet()
        {
            return lacet;
        }

        public boolean enPause()
        {
            return pause > 0;
        }

        /** Stops for at least this many ticks (a player talks to them); the walk goes on as before afterwards. */
        public void arreter(final int ticks)
        {
            pause = Math.max(pause, ticks);
        }

        public boolean ralenti()
        {
            return ralenti;
        }

        public int voie()
        {
            return voie;
        }
    }

    private record Lien(int voie, int cellule)
    {
    }

    private final FouleGraphe graphe;
    private final FouleZones zones;
    private final Passant[] passants;
    /** For each way, for each cell, the cells of other ways next to it (null where there is none). */
    private final Lien[][][] liens;
    private long refus;
    private long ticks;
    private long bifurcations;

    public FouleSim(final FouleGraphe clipped, final FouleZones zones, final long graine)
    {
        this(clipped, zones, graine, nombre(clipped));
    }

    public FouleSim(final FouleGraphe clipped, final FouleZones zones, final long graine, final int n)
    {
        this.graphe = clipped;
        this.zones = zones;
        this.liens = liens(clipped);
        final List<Voie> voies = clipped.voies();
        final double[] cumul = new double[voies.size()];
        double total = 0;
        for (int i = 0; i < voies.size(); i++)
        {
            total += voies.get(i).size() >= 2 ? voies.get(i).longueur() : 0;
            cumul[i] = total;
        }
        final List<Passant> list = new ArrayList<>();
        final double phase = Math.floorMod(graine * 0x9E3779B97F4A7C15L >>> 11, 1L << 53) * 0x1.0p-53;
        for (int i = 0; total > 0 && i < n; i++)
        {
            final Passant p = new Passant(i, graine * 0x2545F4914F6CDD1DL + i * 0x9E3779B97F4A7C15L, phase);
            final double pick = p.unit() * total;
            int v = Arrays.binarySearch(cumul, pick);
            v = v >= 0 ? v : Math.min(-v - 1, voies.size() - 1);
            while (voies.get(v).size() < 2)
            {
                v = (v + 1) % voies.size();
            }
            p.voie = v;
            p.s = p.unit() * (voies.get(v).size() - 1);
            p.sens = p.unit() < 0.5 ? 1 : -1;
            p.cellule = (int) Math.floor(p.s);
            place(p);
            if (zones.dedans(p.x, p.z))
            {
                // Clipped ways keep nobody in a zone; a graph that was not clipped is the caller's mistake, made visible
                refus++;
            }
            list.add(p);
        }
        this.passants = list.toArray(new Passant[0]);
    }

    /** How many passers-by these ways hold: one per {@link #DENSITE} blocks. */
    public static int nombre(final FouleGraphe clipped)
    {
        return (int) Math.round(clipped.longueur() / DENSITE);
    }

    public List<Passant> passants()
    {
        return Arrays.asList(passants);
    }

    public FouleGraphe graphe()
    {
        return graphe;
    }

    public FouleZones zones()
    {
        return zones;
    }

    /** Steps refused because they entered a zone, since the start. 0 on a clipped graph. */
    public long refus()
    {
        return refus;
    }

    public long ticks()
    {
        return ticks;
    }

    /** Turns taken at a crossing or at a way's end, since the start. */
    public long bifurcations()
    {
        return bifurcations;
    }

    /** One tick for everybody. */
    public void step()
    {
        step(p -> true, 1);
    }

    /**
     * One tick for those {@code actif} picks; the others walk {@code lointains} ticks at once every {@code lointains}
     * ticks, without slowing for anybody (far from every player, nobody sees it).
     */
    public void step(final java.util.function.Predicate<Passant> actif, final int lointains)
    {
        ticks++;
        ralentir();
        final boolean tourLointain = lointains <= 1 || ticks % lointains == 0;
        for (final Passant p : passants)
        {
            if (actif.test(p))
            {
                avancer(p, p.ralenti ? p.vitesse * 0.35 : p.vitesse);
            }
            else if (tourLointain)
            {
                for (int i = 0; i < Math.max(1, lointains); i++)
                {
                    avancer(p, p.vitesse);
                }
            }
        }
    }

    /** Marks who walks too close behind somebody going the same way on the same way. */
    private void ralentir()
    {
        final Long2ObjectOpenHashMap<List<Passant>> parVoie = new Long2ObjectOpenHashMap<>();
        for (final Passant p : passants)
        {
            p.ralenti = false;
            parVoie.computeIfAbsent(p.voie, k -> new ArrayList<>()).add(p);
        }
        for (final List<Passant> sur : parVoie.values())
        {
            if (sur.size() < 2)
            {
                continue;
            }
            sur.sort((a, b) -> Double.compare(a.s, b.s));
            for (int i = 0; i < sur.size(); i++)
            {
                final Passant a = sur.get(i);
                for (int j = i + a.sens; j >= 0 && j < sur.size() && Math.abs(j - i) <= 3; j += a.sens)
                {
                    final Passant b = sur.get(j);
                    if ((b.s - a.s) * a.sens > PROCHE)
                    {
                        break;
                    }
                    if (b.sens == a.sens || b.pause > 0)
                    {
                        a.ralenti = true;
                        break;
                    }
                }
            }
        }
    }

    private void avancer(final Passant p, final double vitesse)
    {
        if (p.pause > 0)
        {
            p.pause--;
            return;
        }
        final Voie v = graphe.voies().get(p.voie);
        final double oldS = p.s;
        final int oldVoie = p.voie;
        final int oldSens = p.sens;
        final double orx = p.rx;
        final double ory = p.ry;
        final double orz = p.rz;
        final double montreX = p.x();
        final double montreY = p.y();
        final double montreZ = p.z();
        final long avant = bifurcations;
        // The pace is measured along the way itself, one segment after the other: a straight cell then a diagonal one,
        // or a step up, never makes a longer stride than the pace
        double reste = vitesse;
        for (int k = 0; k < 4 && reste > 1e-9; k++)
        {
            final int i = p.sens > 0 ? Math.max(0, Math.min(v.size() - 2, (int) Math.floor(p.s)))
                            : Math.max(0, Math.min(v.size() - 2, (int) Math.ceil(p.s) - 1));
            final double seg = Math.max(1e-6, Math.sqrt(carre(v.x()[i + 1] - v.x()[i]) + carre(v.y()[i + 1] - v.y()[i]) + carre(v.z()[i + 1] - v.z()[i])));
            final double bout = p.sens > 0 ? i + 1 : i;
            final double jusque = Math.max(0, (bout - p.s) * p.sens);
            if (reste / seg <= jusque)
            {
                p.s += p.sens * reste / seg;
                reste = 0;
            }
            else
            {
                p.s = bout;
                reste -= jusque * seg;
                if (bout <= 0 || bout >= v.size() - 1)
                {
                    break;
                }
            }
        }
        if (p.s <= 0 || p.s >= v.size() - 1)
        {
            p.s = Math.max(0, Math.min(v.size() - 1, p.s));
            if (!bifurquer(p, (int) Math.round(p.s), 0.7))
            {
                p.sens = -p.sens;
            }
        }
        final int cell = (int) Math.floor(p.s + (p.sens < 0 ? 1 - 1e-9 : 0));
        if (cell != p.cellule)
        {
            p.cellule = cell;
            if (p.calme > 0)
            {
                p.calme--;
            }
            else
            {
                bifurquer(p, cell, CHANCE_BIFURQUE);
            }
            if (p.unit() < CHANCE_PAUSE)
            {
                p.pause = PAUSE_MIN + (int) (p.unit() * (PAUSE_MAX - PAUSE_MIN));
            }
        }
        final double ox = p.x;
        final double oz = p.z;
        place(p);
        if (zones.dedans(p.x, p.z))
        {
            refus++;
            p.voie = oldVoie;
            p.s = oldS;
            p.sens = -oldSens;
            p.cellule = (int) Math.floor(oldS);
            p.rx = orx;
            p.ry = ory;
            p.rz = orz;
            place(p);
            return;
        }
        final boolean tourne = bifurcations != avant;
        if (tourne)
        {
            // The shown place stays where it was; the seam takes up the gap between the two ways
            p.rx = montreX - p.x;
            p.ry = montreY - p.y;
            p.rz = montreZ - p.z;
        }
        final double r = p.raccord();
        if (r <= RACCORD_MAX)
        {
            p.rx = p.ry = p.rz = 0;
        }
        else
        {
            final double k = (r - RACCORD_MAX) / r;
            p.rx *= k;
            p.ry *= k;
            p.rz *= k;
        }
        if ((p.rx != 0 || p.rz != 0) && zones.dedans(p.x(), p.z()))
        {
            // The straight line between two ways cut a zone's edge: better a small jump than a body in a stall
            refus++;
            p.rx = p.ry = p.rz = 0;
        }
        if (!tourne && Math.abs(p.x - ox) + Math.abs(p.z - oz) > 1e-6)
        {
            p.lacet = (float) Math.toDegrees(Math.atan2(-(p.x - ox), p.z - oz));
        }
    }

    /** Takes another way at this cell, with this chance, when one crosses it. */
    private boolean bifurquer(final Passant p, final int cell, final double chance)
    {
        final Lien[][] voie = liens[p.voie];
        if (cell < 0 || cell >= voie.length || voie[cell] == null || p.unit() >= chance)
        {
            return false;
        }
        final Lien[] options = voie[cell];
        final Lien choix = options[(int) Math.floorMod(p.next(), (long) options.length)];
        final Voie dest = graphe.voies().get(choix.voie());
        p.voie = choix.voie();
        p.s = choix.cellule();
        p.sens = choix.cellule() == 0 ? 1 : choix.cellule() == dest.size() - 1 ? -1 : p.unit() < 0.5 ? 1 : -1;
        p.cellule = choix.cellule();
        p.calme = APRES_BIFURCATION;
        bifurcations++;
        return true;
    }

    private void place(final Passant p)
    {
        final Voie v = graphe.voies().get(p.voie);
        final int i = Math.max(0, Math.min(v.size() - 2, (int) Math.floor(p.s)));
        final double t = Math.max(0, Math.min(1, p.s - i));
        p.x = v.x()[i] + 0.5 + (v.x()[i + 1] - v.x()[i]) * t;
        p.y = v.y()[i] + (v.y()[i + 1] - v.y()[i]) * t;
        p.z = v.z()[i] + 0.5 + (v.z()[i + 1] - v.z()[i]) * t;
    }

    /**
     * Cells of different ways that touch (one block apart at most, one step up or down at most): for each other way,
     * its cell nearest to this one, so a turn lands as close as it can.
     */
    private static Lien[][][] liens(final FouleGraphe g)
    {
        final List<Voie> voies = g.voies();
        final Long2ObjectOpenHashMap<List<Lien>> parCase = new Long2ObjectOpenHashMap<>();
        for (int v = 0; v < voies.size(); v++)
        {
            final Voie voie = voies.get(v);
            for (int i = 0; i < voie.size(); i++)
            {
                parCase.computeIfAbsent(cle(voie.x()[i], voie.z()[i]), k -> new ArrayList<>()).add(new Lien(v, i));
            }
        }
        final Lien[][][] liens = new Lien[voies.size()][][];
        for (int v = 0; v < voies.size(); v++)
        {
            final Voie voie = voies.get(v);
            liens[v] = new Lien[voie.size()][];
            for (int i = 0; i < voie.size(); i++)
            {
                final List<Lien> found = new ArrayList<>();
                final List<Integer> ecarts = new ArrayList<>();
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        final List<Lien> there = parCase.get(cle(voie.x()[i] + dx, voie.z()[i] + dz));
                        if (there == null)
                        {
                            continue;
                        }
                        for (final Lien l : there)
                        {
                            final int dy = voies.get(l.voie()).y()[l.cellule()] - voie.y()[i];
                            if (l.voie() == v || Math.abs(dy) > 1 || voies.get(l.voie()).size() < 2)
                            {
                                continue;
                            }
                            final int ecart = dx * dx + dy * dy + dz * dz;
                            int k = 0;
                            while (k < found.size() && found.get(k).voie() != l.voie())
                            {
                                k++;
                            }
                            if (k == found.size())
                            {
                                found.add(l);
                                ecarts.add(ecart);
                            }
                            else if (ecart < ecarts.get(k))
                            {
                                found.set(k, l);
                                ecarts.set(k, ecart);
                            }
                        }
                    }
                }
                liens[v][i] = found.isEmpty() ? null : found.toArray(new Lien[0]);
            }
        }
        return liens;
    }

    private static double carre(final int d)
    {
        return (double) d * d;
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
