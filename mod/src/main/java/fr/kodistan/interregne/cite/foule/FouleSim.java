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
 * <p>
 * With the city's doors ({@link FoulePortes}) the crowd follows the hour ({@link FouleHeures}, {@link #heure}): one whose
 * time has come walks to the nearest door, passes it and is {@link Passant#dedans() inside}, not drawn; the other way in
 * the morning. Nobody appears or disappears anywhere else. {@link #PART_NUIT} of the day's number is out at night, most of
 * them {@link FouleHeures.Habitude#VEILLEE staying up} in front of the tavern and the casino.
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
    /**
     * The adults' skins by role: a role keeps its look (its lines go with it), each with several skins so the streets are
     * not walked by a few clones; the bourgeois' second coat is the courtier's, the passer-by's the minstrel's.
     */
    public static final java.util.Map<String, List<String>> PEAUX_PAR_ROLE = java.util.Map.of(
      "passant", List.of("passant", "menestrel"),
      "passante", List.of("passante"),
      "bourgeois", List.of("bourgeois", "courtisan"),
      "ouvrier", List.of("ouvrier"));
    public static final List<String> PEAUX_ADULTES = List.of("passant", "passante", "bourgeois", "ouvrier", "courtisan", "menestrel");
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
    /**
     * Nobody walks through anybody: one who has another body less than {@link #AVANT} ahead and less than
     * {@link #LARGEUR} to the side waits, and turns back after {@link #ATTENTE_MAX} ticks or so (two face to face on a
     * narrow way). Places are those the client draws, side step of {@link FouleLissage} included, as near as the
     * simulation can tell without reading blocks.
     */
    public static final double AVANT = 0.7;
    public static final double LARGEUR = 0.55;
    public static final int ATTENTE_MAX = 40;
    /** Out at night, as a share of the day's crowd; and out at any hour, walking the whole city (part of the former). */
    public static final double PART_NUIT = 0.15;
    public static final double PART_TOUJOURS = 0.045;
    /** Those who stay up keep within this many blocks of their door's way, and stop there long and often. */
    public static final double RAYON_VEILLEE = 14;
    private static final double CHANCE_PAUSE_VEILLEE = 1.0 / 10;
    private static final int PAUSE_VEILLEE = 900;
    /** This far from the end of a door's walk, a body is clear of the leaf. */
    private static final double FOND = 1.2;
    private static final int ATTENTE_VEILLEE = 4;
    /** One who stays up and stops turns to whoever stands this close. */
    private static final double COMPAGNIE = 4;
    /** They never stop this close to somebody who stands: they would line up glued to each other along the way. */
    static final double COLLE = 1.3;
    /** A change of hour by more than this in a tick is a skip (a night slept, a command), not the clock. */
    private static final int SAUT_HEURE = 200;
    /** After a skip, each one sets off within this many ticks (the evening itself takes three times longer). */
    public static final int ETALE_SAUT = 600;
    /** Ticks between two people out of the same door. */
    private static final int ECART_SORTIES = 25;

    /** Where a passer-by is between the street and home. */
    enum Etat
    {
        DEHORS,
        /** On the ways, heading for the nearest door. */
        RENTRE,
        /** On a door's walk, inward or outward. */
        SEUIL_ENTRE,
        SEUIL_SORT,
        DEDANS
    }

    public static final class Passant
    {
        public final int index;
        public final long graine;
        public final String role;
        public final boolean enfant;
        /** The id of the skin worn: textures/entity/foule/&lt;id&gt;.png, or textures/entity/vendeur/&lt;id&gt;.png for an adult. */
        public final String peau;
        public final double vitesse;
        /** Its own side of the way, from -1 to 1, as {@link FouleLissage} takes it. */
        final double cote;
        final FouleHeures.Habitude habitude;
        Etat etat = Etat.DEHORS;
        /** Wanted out at this hour; ticks before acting on it; in a hurry since a skip of the hour. */
        boolean voulu = true;
        int delai;
        boolean presse;
        /** The door it comes out of (an index in {@link #portes}); -1 without doors. */
        int logis = -1;
        /** Walking back toward the door it stays up in front of. */
        boolean revient;
        /** Whom it faces while stopped with company (an index), or -1. */
        int voisin = -1;
        /** Walks on through whoever blocks, after too long a wait on its way home. */
        int passe;
        private long rng;
        int voie;
        double s;
        int sens;
        int pause;
        int calme;
        int cellule;
        boolean ralenti;
        boolean bloque;
        int attente;
        /** The side step the client takes, as near as can be told without blocks: aimed and worn like FouleLissage's. */
        double sx;
        double sz;
        double x;
        double y;
        double z;
        /** Shown place minus place on the way, left by the last turn at a crossing and worn away tick after tick. */
        double rx;
        double ry;
        double rz;
        float lacet;

        Passant(final int index, final long graine, final double phase, final FouleHeures.Habitude habitude)
        {
            this.index = index;
            this.graine = graine;
            this.habitude = habitude;
            this.rng = graine;
            final String adulte = ROLES.get((int) Math.floorMod(next(), (long) ROLES.size()));
            this.vitesse = VITESSE_MIN + (VITESSE_MAX - VITESSE_MIN) * unit();
            // Children one passer-by in three or so along the index, not at random: a client of any size sees 30 %
            // of them, and the seed's draws above stay those of the walk
            final double rang = phase + index * 0.6180339887498949;
            this.enfant = habitude == FouleHeures.Habitude.JOUR && rang - Math.floor(rang) < PART_ENFANTS;
            long h = graine ^ 0x6A09E667F3BCC909L;
            h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
            h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
            h ^= h >>> 33;
            this.role = enfant ? ROLE_ENFANT : adulte;
            final List<String> peaux = enfant ? PEAUX_ENFANTS : PEAUX_PAR_ROLE.get(adulte);
            this.peau = peaux.get((int) Math.floorMod(h, (long) peaux.size()));
            this.cote = ((FouleLissage.hache(graine) & 0xFFFF) / 65535.0) * 2 - 1;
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

        /** Waits this tick: somebody stands just ahead. */
        public boolean bloque()
        {
            return bloque;
        }

        /** Home, behind a door: neither drawn nor met. */
        public boolean dedans()
        {
            return etat == Etat.DEDANS;
        }

        /** On the walk between a way and a door, where it keeps to the middle. */
        public boolean surSeuil()
        {
            return etat == Etat.SEUIL_ENTRE || etat == Etat.SEUIL_SORT;
        }

        public int voie()
        {
            return voie;
        }
    }

    record Lien(int voie, int cellule)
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
    private long attentes;
    private long demiTours;
    private final List<FoulePortes.Porte> portes;
    /** The clipped ways, then one way per door of {@link #portes}. */
    private final List<Voie> voies;
    /** How to walk to the nearest door, and back to each door of those who stay up. */
    private FouleChamp versPortes;
    private final FouleChamp[] versVeillee;
    private final boolean[] fermee;
    private final long[] sortie;
    private final boolean[] passage;
    /** Somebody is coming in through it: who wants out waits. */
    private final boolean[] entre;
    /** Somebody stands right behind the leaf: on the point of vanishing, or just there. */
    private final boolean[] fond;
    /** Somebody stands in the doorway itself. */
    private final boolean[] bouchee;
    /** The other leaf of a double door, or -1. */
    private final int[] jumelle;
    private long heure;
    /** Off only in the tests, to measure the crowd walking through itself as before. */
    boolean evite = true;

    public FouleSim(final FouleGraphe clipped, final FouleZones zones, final long graine)
    {
        this(clipped, zones, graine, nombre(clipped));
    }

    public FouleSim(final FouleGraphe clipped, final FouleZones zones, final long graine, final int n)
    {
        this(clipped, zones, graine, n, List.of(), 6000);
    }

    /**
     * {@code n} passers-by by day, on the city's doors, at this time of day: those home at this hour start inside, the
     * others in the streets, so whoever arrives at night finds the night's crowd.
     */
    public FouleSim(final FouleGraphe clipped, final FouleZones zones, final long graine, final int n, final List<FoulePortes.Porte> doors, final long heure)
    {
        this.graphe = clipped;
        this.zones = zones;
        this.heure = heure;
        final Lien[][][] rues = liens(clipped);
        final FouleChamp.Noeuds noeuds = new FouleChamp.Noeuds(clipped, rues);
        this.portes = doors.stream().filter(d -> ouvrable(d, noeuds, zones)).toList();
        final List<Voie> voies = new ArrayList<>(clipped.voies());
        final int rue = voies.size();
        portes.forEach(d -> voies.add(d.chemin()));
        this.voies = List.copyOf(voies);
        this.liens = Arrays.copyOf(rues, voies.size());
        for (int k = 0; k < portes.size(); k++)
        {
            liens[rue + k] = new Lien[portes.get(k).chemin().size()][];
        }
        this.fermee = new boolean[portes.size()];
        this.sortie = new long[portes.size()];
        Arrays.fill(sortie, -ECART_SORTIES);
        this.passage = new boolean[portes.size()];
        this.fond = new boolean[portes.size()];
        this.bouchee = new boolean[portes.size()];
        this.jumelle = new int[portes.size()];
        for (int k = 0; k < jumelle.length; k++)
        {
            jumelle[k] = -1;
            for (int j = 0; j < jumelle.length; j++)
            {
                final FoulePortes.Porte a = portes.get(k);
                final FoulePortes.Porte b = portes.get(j);
                if (a.y() == b.y() && Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()) == 1)
                {
                    jumelle[k] = j;
                }
            }
        }
        this.entre = new boolean[portes.size()];
        final int[] seuils = portes.stream().mapToInt(d -> noeuds.de(d.chemin().x()[0], d.chemin().y()[0], d.chemin().z()[0])).toArray();
        this.versPortes = portes.isEmpty() ? null : new FouleChamp(noeuds, seuils, fermee);
        final int[] veillees = java.util.stream.IntStream.range(0, portes.size()).filter(k -> portes.get(k).veillee()).toArray();
        this.versVeillee = new FouleChamp[portes.size()];
        for (final int k : veillees)
        {
            versVeillee[k] = new FouleChamp(noeuds, new int[] {seuils[k]}, new boolean[1]);
        }

        final double[] cumul = new double[rue];
        double total = 0;
        for (int i = 0; i < rue; i++)
        {
            total += voies.get(i).size() >= 2 ? voies.get(i).longueur() : 0;
            cumul[i] = total;
        }
        final int toujours = portes.isEmpty() ? 0 : (int) Math.round(n * PART_TOUJOURS);
        final int veillent = veillees.length == 0 ? 0 : (int) Math.round(n * PART_NUIT) - toujours;
        final List<Passant> list = new ArrayList<>();
        final double phase = Math.floorMod(graine * 0x9E3779B97F4A7C15L >>> 11, 1L << 53) * 0x1.0p-53;
        for (int i = 0; total > 0 && i < n + veillent; i++)
        {
            final FouleHeures.Habitude habitude = i >= n ? FouleHeures.Habitude.VEILLEE
              : toujours > 0 && (long) (i + 1) * toujours / n > (long) i * toujours / n ? FouleHeures.Habitude.TOUJOURS : FouleHeures.Habitude.JOUR;
            final Passant p = new Passant(i, graine * 0x2545F4914F6CDD1DL + i * 0x9E3779B97F4A7C15L, phase, habitude);
            final int veillee = i >= n ? veillees[(i - n) % veillees.length] : -1;
            // With doors, nobody starts where no door can be walked to; who stays up starts near its own
            for (int essai = 0; essai < 400; essai++)
            {
                final double pick = p.unit() * total;
                int v = Arrays.binarySearch(cumul, pick);
                v = v >= 0 ? v : Math.min(-v - 1, rue - 1);
                while (voies.get(v).size() < 2)
                {
                    v = (v + 1) % rue;
                }
                p.voie = v;
                p.s = p.unit() * (voies.get(v).size() - 1);
                place(p);
                if (portes.isEmpty() || versPortes.atteint(v, (int) Math.round(p.s)) && (veillee < 0 || loin(p, veillee) < RAYON_VEILLEE))
                {
                    break;
                }
            }
            p.sens = p.unit() < 0.5 ? 1 : -1;
            p.cellule = (int) Math.floor(p.s);
            if (zones.dedans(p.x, p.z))
            {
                // Clipped ways keep nobody in a zone; a graph that was not clipped is the caller's mistake, made visible
                refus++;
            }
            if (!portes.isEmpty())
            {
                p.logis = veillee >= 0 ? veillee : versPortes.source(p.voie, (int) Math.round(p.s));
                p.voulu = p.logis < 0 || FouleHeures.dehors(habitude, p.enfant, p.graine, heure);
                if (!p.voulu)
                {
                    rentrer(p);
                }
            }
            list.add(p);
        }
        this.passants = list.toArray(new Passant[0]);
    }

    /** A door whose walk starts on a way still there and keeps out of every vendor's zone. */
    private static boolean ouvrable(final FoulePortes.Porte d, final FouleChamp.Noeuds noeuds, final FouleZones zones)
    {
        final Voie c = d.chemin();
        if (noeuds.de(c.x()[0], c.y()[0], c.z()[0]) < 0)
        {
            return false;
        }
        for (int i = 0; i < c.size(); i++)
        {
            if (zones.distanceMin(c.x()[i] + 0.5, c.z()[i] + 0.5) < FouleZones.R + FouleVoies.MARGE)
            {
                return false;
            }
        }
        return true;
    }

    /** The doors this crowd uses. */
    public List<FoulePortes.Porte> portes()
    {
        return portes;
    }

    /** Whether somebody is going through this door now (the client draws it open). */
    public boolean passage(final int porte)
    {
        return passage[porte];
    }

    /** Whether this leaf must be drawn shut even where the world left it open: somebody vanishes or appears behind it. */
    public boolean cachee(final int porte)
    {
        return !passage[porte] && (fond[porte] || jumelle[porte] >= 0 && fond[jumelle[porte]]);
    }

    /** Nothing right behind this door is seen: each leaf is shut, or the next one stands in the doorway and hides it. */
    boolean masquee(final int porte)
    {
        return (!passage[porte] || bouchee[porte])
          && (jumelle[porte] < 0 || !passage[jumelle[porte]] || bouchee[jumelle[porte]]);
    }

    /**
     * The world's time of day, given before each {@link #step}. Ordinary time moves each one at its own moment; a skip
     * sends everybody concerned on their way within {@link #ETALE_SAUT} ticks, at a brisk pace.
     */
    public void heure(final long maintenant)
    {
        final long ecart = Math.floorMod(maintenant - heure, (long) FouleHeures.JOUR);
        final boolean saut = ecart > SAUT_HEURE && ecart < FouleHeures.JOUR - SAUT_HEURE;
        heure = maintenant;
        for (final Passant p : passants)
        {
            final boolean voulu = p.logis < 0 || FouleHeures.dehors(p.habitude, p.enfant, p.graine, maintenant);
            if (voulu != p.voulu)
            {
                p.voulu = voulu;
                p.presse = saut;
                p.delai = saut ? (int) ((FouleLissage.hache(p.graine) >>> 40 & 0xFFFF) * ETALE_SAUT >> 16) : 0;
            }
        }
    }

    /** Shuts the doors behind which somebody would see people appear or vanish; those outside take another one. */
    public void fermer(final java.util.function.Predicate<FoulePortes.Porte> vue)
    {
        boolean change = false;
        for (int k = 0; k < fermee.length; k++)
        {
            final boolean f = vue.test(portes.get(k));
            change |= f != fermee[k];
            fermee[k] = f;
        }
        if (change)
        {
            versPortes = new FouleChamp(versPortes, fermee);
        }
    }

    /** Straight distance from the start of this door's walk. */
    private double loin(final Passant p, final int porte)
    {
        final Voie c = portes.get(porte).chemin();
        return Math.hypot(p.x - c.x()[0] - 0.5, p.z - c.z()[0] - 0.5);
    }

    /** Blocks this one would walk to the nearest door. */
    double jusquaLaPorte(final Passant p)
    {
        return p.etat == Etat.DEHORS || p.etat == Etat.RENTRE ? versPortes.distance(p.voie, (int) Math.round(p.s)) : 0;
    }

    /** Inside from now on, behind the door it will come out of. */
    private void rentrer(final Passant p)
    {
        p.etat = Etat.DEDANS;
        p.voie = graphe.voies().size() + p.logis;
        p.s = voies.get(p.voie).size() - 1;
        p.sens = -1;
        p.pause = 0;
        p.presse = false;
        p.passe = 0;
        p.revient = false;
        p.ralenti = p.bloque = false;
        p.rx = p.ry = p.rz = p.sx = p.sz = 0;
        place(p);
    }

    /** What each one does about the hour, and which doors somebody is going through. */
    private void suivreHeure()
    {
        if (portes.isEmpty())
        {
            return;
        }
        Arrays.fill(passage, false);
        Arrays.fill(entre, false);
        Arrays.fill(fond, false);
        Arrays.fill(bouchee, false);
        final int rue = graphe.voies().size();
        for (final Passant p : passants)
        {
            // From just before the leaf to just behind it: then it shuts, and only then does one vanish
            if (p.surSeuil() && p.s > voies.get(p.voie).size() - 3.3)
            {
                final boolean derriere = p.s > voies.get(p.voie).size() - FOND;
                passage[p.voie - rue] |= !derriere;
                fond[p.voie - rue] |= derriere;
                bouchee[p.voie - rue] |= !derriere && p.s > voies.get(p.voie).size() - 2.6;
                entre[p.voie - rue] |= p.etat == Etat.SEUIL_ENTRE;
            }
        }
        for (final Passant p : passants)
        {
            if (p.delai > 0)
            {
                p.delai--;
                continue;
            }
            switch (p.etat)
            {
                case DEHORS -> {
                    if (!p.voulu && p.pause == 0)
                    {
                        p.etat = Etat.RENTRE;
                    }
                }
                case RENTRE -> {
                    if (p.voulu)
                    {
                        p.etat = Etat.DEHORS;
                    }
                }
                case DEDANS -> {
                    final int k = p.logis;
                    if (p.voulu && !fermee[k] && !entre[k] && masquee(k) && ticks - sortie[k] >= ECART_SORTIES)
                    {
                        sortie[k] = ticks;
                        fond[k] = true;
                        p.etat = Etat.SEUIL_SORT;
                    }
                }
                case SEUIL_ENTRE -> {
                    // Too late to turn back once at the leaf
                    if ((p.voulu || fermee[p.voie - rue]) && p.s < voies.get(p.voie).size() - 3.3)
                    {
                        p.etat = Etat.SEUIL_SORT;
                        p.sens = -1;
                    }
                }
                case SEUIL_SORT -> {
                    if (!p.voulu && !fermee[p.voie - rue])
                    {
                        p.etat = Etat.SEUIL_ENTRE;
                        p.sens = 1;
                    }
                }
            }
        }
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

    /** Ticks spent waiting behind somebody, and turns back after a wait, since the start. */
    public long attentes()
    {
        return attentes;
    }

    public long demiTours()
    {
        return demiTours;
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
        suivreHeure();
        ralentir();
        if (evite)
        {
            bloquer(actif);
        }
        final boolean tourLointain = lointains <= 1 || ticks % lointains == 0;
        for (final Passant p : passants)
        {
            if (p.etat == Etat.DEDANS)
            {
                continue;
            }
            if (p.passe > 0)
            {
                p.passe--;
            }
            if (actif.test(p) && p.bloque)
            {
                attendre(p);
            }
            else if (actif.test(p))
            {
                p.attente = 0;
                avancer(p, p.ralenti && p.passe == 0 ? allure(p) * 0.35 : allure(p));
            }
            else if (tourLointain)
            {
                for (int i = 0; i < Math.max(1, lointains); i++)
                {
                    avancer(p, allure(p));
                }
            }
        }
    }

    private static double allure(final Passant p)
    {
        // Nobody dawdles on the way home
        return p.presse || p.etat == Etat.RENTRE ? VITESSE_MAX : p.vitesse;
    }

    /** Whether it keeps to the middle of its way: at a door's walk and just before it, so it meets the door squarely. */
    boolean centre(final Passant p)
    {
        return p.surSeuil() || p.etat == Etat.RENTRE && jusquaLaPorte(p) < 2;
    }

    /** Marks who walks too close behind somebody going the same way on the same way. */
    private void ralentir()
    {
        final Long2ObjectOpenHashMap<List<Passant>> parVoie = new Long2ObjectOpenHashMap<>();
        for (final Passant p : passants)
        {
            p.ralenti = false;
            if (p.etat == Etat.DEDANS)
            {
                continue;
            }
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

    /**
     * Marks who has a body just ahead, among those {@code actif} picks. Each is taken where the client draws it: on the
     * way, plus the seam, plus its side step across the way ({@link FouleLissage#COTE} times its side, all of it while
     * slowed), so two who walk the same way on its two sides pass each other.
     */
    private void bloquer(final java.util.function.Predicate<Passant> actif)
    {
        final int n = passants.length;
        final double[] ex = new double[n];
        final double[] ez = new double[n];
        final double[] hx = new double[n];
        final double[] hz = new double[n];
        final Long2ObjectOpenHashMap<it.unimi.dsi.fastutil.ints.IntArrayList> grille = new Long2ObjectOpenHashMap<>();
        for (int i = 0; i < n; i++)
        {
            final Passant p = passants[i];
            if (p.etat == Etat.DEDANS)
            {
                continue;
            }
            final double yaw = Math.toRadians(p.lacet);
            hx[i] = -Math.sin(yaw);
            hz[i] = Math.cos(yaw);
            double ax = Math.cos(yaw);
            double az = Math.sin(yaw);
            if (ax < -1e-6 || (Math.abs(ax) <= 1e-6 && az < 0))
            {
                ax = -ax;
                az = -az;
            }
            final double cote = actif.test(p) && !centre(p) ? deCote(p, p.cote) : 0;
            final double vx = ax * cote - p.sx;
            final double vz = az * cote - p.sz;
            final double e = Math.hypot(vx, vz);
            final double f = e <= FouleLissage.COTE_MAX ? 1 : FouleLissage.COTE_MAX / e;
            p.sx += vx * f;
            p.sz += vz * f;
            ex[i] = p.x() + p.sx;
            ez[i] = p.z() + p.sz;
            grille.computeIfAbsent(cle((int) Math.floor(ex[i]), (int) Math.floor(ez[i])), k -> new it.unimi.dsi.fastutil.ints.IntArrayList()).add(i);
        }
        for (int i = 0; i < n; i++)
        {
            final Passant a = passants[i];
            a.bloque = false;
            if (a.pause > 0 || a.etat == Etat.DEDANS || a.passe > 0 || !actif.test(a))
            {
                continue;
            }
            final int cx = (int) Math.floor(ex[i]);
            final int cz = (int) Math.floor(ez[i]);
            for (int dx = -1; dx <= 1 && !a.bloque; dx++)
            {
                for (int dz = -1; dz <= 1 && !a.bloque; dz++)
                {
                    final it.unimi.dsi.fastutil.ints.IntArrayList la = grille.get(cle(cx + dx, cz + dz));
                    if (la == null)
                    {
                        continue;
                    }
                    for (int k = 0; k < la.size(); k++)
                    {
                        final int j = la.getInt(k);
                        if (j == i || Math.abs(passants[j].y() - a.y()) > 1.5)
                        {
                            continue;
                        }
                        final double vx = ex[j] - ex[i];
                        final double vz = ez[j] - ez[i];
                        final double devant = vx * hx[i] + vz * hz[i];
                        final double cote = Math.abs(vx * hz[i] - vz * hx[i]);
                        // Two at the very same place: the first in the list goes on, the other waits
                        final boolean meme = vx * vx + vz * vz < 1e-6;
                        if (meme ? j < i : devant > 0 && devant < AVANT && cote < LARGEUR)
                        {
                            a.bloque = true;
                            break;
                        }
                    }
                }
            }
        }
    }

    /** One tick behind somebody; after a while, turns back (face to face on a narrow way, or behind one who stopped). */
    private void attendre(final Passant p)
    {
        attentes++;
        p.attente++;
        // In front of the tavern most stand about: waiting behind them would line people up
        final int max = p.habitude == FouleHeures.Habitude.VEILLEE && p.etat == Etat.DEHORS ? ATTENTE_VEILLEE : ATTENTE_MAX;
        if (p.attente > max + Math.floorMod(p.index * 7, 23))
        {
            p.attente = 0;
            if (p.etat != Etat.DEHORS)
            {
                // Turning back would undo its walk: two who meet at a door squeeze past each other
                p.passe = ATTENTE_MAX;
                return;
            }
            p.sens = -p.sens;
            p.lacet = p.lacet >= 0 ? p.lacet - 180 : p.lacet + 180;
            demiTours++;
        }
    }

    private void avancer(final Passant p, final double vitesse)
    {
        if (p.pause > 0)
        {
            if (--p.pause == 0)
            {
                p.voisin = -1;
            }
            return;
        }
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
        final boolean guide = guider(p);
        final Voie v = voies.get(p.voie);
        // The pace is measured along the way itself, one segment after the other: a straight cell then a diagonal one,
        // or a step up, never makes a longer stride than the pace
        double reste = vitesse;
        for (int k = 0; k < 4 && reste > 1e-9; k++)
        {
            final int i = p.sens > 0 ? Math.max(0, Math.min(v.size() - 2, (int) Math.floor(p.s)))
                            : Math.max(0, Math.min(v.size() - 2, (int) Math.ceil(p.s) - 1));
            final double seg = Math.max(1e-6, Math.sqrt(carre(v.x()[i + 1] - v.x()[i]) + carre(hauteur(p.voie, i + 1) - hauteur(p.voie, i)) + carre(v.z()[i + 1] - v.z()[i])));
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
            if (p.etat == Etat.SEUIL_ENTRE && p.s > 0)
            {
                if (masquee(p.voie - graphe.voies().size()))
                {
                    rentrer(p);
                }
                return;
            }
            if (p.etat == Etat.SEUIL_SORT && p.s <= 0)
            {
                descendre(p);
            }
            else if (!guide && !p.surSeuil() && !bifurquer(p, (int) Math.round(p.s), 0.7))
            {
                p.sens = -p.sens;
            }
        }
        final int cell = (int) Math.floor(p.s + (p.sens < 0 ? 1 - 1e-9 : 0));
        if (guide || p.surSeuil())
        {
            p.cellule = cell;
        }
        else if (cell != p.cellule)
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
            final boolean veille = p.habitude == FouleHeures.Habitude.VEILLEE;
            if (p.unit() < (veille ? CHANCE_PAUSE_VEILLEE : CHANCE_PAUSE) && !(veille && colle(p)))
            {
                p.pause = PAUSE_MIN + (int) (p.unit() * (PAUSE_MAX - PAUSE_MIN)) + (veille ? (int) (p.unit() * PAUSE_VEILLEE) : 0);
                p.voisin = veille ? compagnie(p) : -1;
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

    /**
     * Leads one who heads somewhere (a door, or back to where it stays up) at each cell it reaches: along its way, onto
     * another, or onto the door's walk. Returns whether it is led: then nothing is left to chance.
     */
    private boolean guider(final Passant p)
    {
        if (p.surSeuil() || portes.isEmpty())
        {
            return false;
        }
        if (p.etat == Etat.DEHORS && p.habitude == FouleHeures.Habitude.VEILLEE)
        {
            final double d = loin(p, p.logis);
            p.revient = d > RAYON_VEILLEE || p.revient && d > RAYON_VEILLEE / 2;
        }
        final FouleChamp champ = p.etat == Etat.RENTRE ? versPortes : p.etat == Etat.DEHORS && p.revient ? versVeillee[p.logis] : null;
        if (champ == null || !champ.atteint(p.voie, (int) Math.round(p.s)))
        {
            return false;
        }
        int c = (int) Math.round(p.s);
        // A step is at most 0.06 of a cell: no cell is passed without stopping here once
        if (Math.abs(p.s - c) > 0.035)
        {
            return true;
        }
        for (int k = 0; k < 8; k++)
        {
            final int suite = champ.suite(p.voie, c);
            if (suite == FouleChamp.ARRIVE)
            {
                if (p.etat == Etat.RENTRE)
                {
                    p.voie = graphe.voies().size() + champ.source(p.voie, c);
                    p.s = 0;
                    p.sens = 1;
                    p.cellule = 0;
                    p.etat = Etat.SEUIL_ENTRE;
                    bifurcations++;
                }
                return true;
            }
            final int voie = champ.voie(suite);
            final int cellule = champ.cellule(suite);
            if (voie == p.voie && Math.abs(cellule - c) == 1)
            {
                p.sens = cellule - c;
                return true;
            }
            p.voie = voie;
            p.s = c = cellule;
            p.cellule = cellule;
            bifurcations++;
        }
        return true;
    }

    /** The step aside aimed at: wide at night in front of the doors, a gathering and not a queue. */
    double deCote(final Passant p, final double cote)
    {
        return veille(p) ? cote * FouleLissage.COTE_VEILLEE : (p.ralenti ? Math.copySign(1, cote) : cote) * FouleLissage.COTE;
    }

    private boolean colle(final Passant p)
    {
        for (final Passant q : passants)
        {
            if (q != p && !q.dedans() && q.pause > 0 && Math.abs(q.y - p.y) < 1.5 && Math.hypot(q.x - p.x, q.z - p.z) < COLLE)
            {
                return true;
            }
        }
        return false;
    }

    /** One of those who stand about in front of the tavern or the casino at night, and is out there now. */
    boolean veille(final Passant p)
    {
        return p.habitude == FouleHeures.Habitude.VEILLEE && p.etat == Etat.DEHORS;
    }

    /** The nearest other one standing close by, or -1. */
    private int compagnie(final Passant p)
    {
        int meilleur = -1;
        double d = COMPAGNIE;
        for (final Passant q : passants)
        {
            final double e = Math.hypot(q.x - p.x, q.z - p.z);
            if (q != p && !q.dedans() && q.pause > 0 && e < d && Math.abs(q.y - p.y) < 1.5)
            {
                d = e;
                meilleur = q.index;
            }
        }
        // The other one turns too, if it was facing nobody
        if (meilleur >= 0 && passants[meilleur].voisin < 0)
        {
            passants[meilleur].voisin = p.index;
        }
        return meilleur;
    }

    /** Whom this one faces while it stands, or null. */
    @org.jetbrains.annotations.Nullable
    public Passant voisin(final Passant p)
    {
        return p.pause > 0 && p.voisin >= 0 && !passants[p.voisin].dedans() ? passants[p.voisin] : null;
    }

    /** Off a door's walk, onto the way it starts from. */
    private void descendre(final Passant p)
    {
        final int noeud = versPortes.seuil(p.voie - graphe.voies().size());
        p.voie = versPortes.voie(noeud);
        p.s = p.cellule = versPortes.cellule(noeud);
        p.sens = p.s == 0 ? 1 : p.s == voies.get(p.voie).size() - 1 ? -1 : p.unit() < 0.5 ? 1 : -1;
        p.calme = APRES_BIFURCATION;
        p.etat = Etat.DEHORS;
        p.presse = false;
        bifurcations++;
    }

    /** The ground's height at a cell: exact on a door's walk. */
    private double hauteur(final int voie, final int i)
    {
        final int k = voie - graphe.voies().size();
        return k < 0 ? voies.get(voie).y()[i] : portes.get(k).hauteurs()[i];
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
        final Voie dest = voies.get(choix.voie());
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
        final Voie v = voies.get(p.voie);
        final int i = Math.max(0, Math.min(v.size() - 2, (int) Math.floor(p.s)));
        final double t = Math.max(0, Math.min(1, p.s - i));
        p.x = v.x()[i] + 0.5 + (v.x()[i + 1] - v.x()[i]) * t;
        final double bas = hauteur(p.voie, i);
        final double monte = hauteur(p.voie, i + 1) - bas;
        // A whole block without a stair: up before its edge, down once past it, or the legs go through the stone
        final double th = monte > 0.8 ? t * 2 : monte < -0.8 ? t * 2 - 1 : t;
        p.y = bas + monte * Math.max(0, Math.min(1, th));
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

    private static double carre(final double d)
    {
        return d * d;
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
