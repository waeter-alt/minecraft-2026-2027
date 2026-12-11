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
 */
public final class FouleSim
{
    /** Blocks of way per passer-by (the old crowd of entities stood one every 38 blocks of street). */
    public static final double DENSITE = 9;
    public static final List<String> ROLES = List.of("passant", "passante", "bourgeois", "ouvrier");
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
        float lacet;

        Passant(final int index, final long graine)
        {
            this.index = index;
            this.graine = graine;
            this.rng = graine;
            this.role = ROLES.get((int) Math.floorMod(next(), (long) ROLES.size()));
            this.vitesse = VITESSE_MIN + (VITESSE_MAX - VITESSE_MIN) * unit();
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

        public double x()
        {
            return x;
        }

        public double y()
        {
            return y;
        }

        public double z()
        {
            return z;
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
        for (int i = 0; total > 0 && i < n; i++)
        {
            final Passant p = new Passant(i, graine * 0x2545F4914F6CDD1DL + i * 0x9E3779B97F4A7C15L);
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
        final int i = Math.max(0, Math.min(v.size() - 2, (int) Math.floor(p.s)));
        final double seg = Math.max(1e-6, Math.hypot(v.x()[i + 1] - v.x()[i], v.z()[i + 1] - v.z()[i]));
        p.s += p.sens * vitesse / seg;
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
            place(p);
            return;
        }
        if (Math.abs(p.x - ox) + Math.abs(p.z - oz) > 1e-6)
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

    /** Cells of different ways that touch (one block apart at most, one step up or down at most). */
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
                            if (l.voie() != v && Math.abs(voies.get(l.voie()).y()[l.cellule()] - voie.y()[i]) <= 1
                                  && voies.get(l.voie()).size() >= 2 && found.stream().noneMatch(f -> f.voie() == l.voie()))
                            {
                                found.add(l);
                            }
                        }
                    }
                }
                liens[v][i] = found.isEmpty() ? null : found.toArray(new Lien[0]);
            }
        }
        return liens;
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
