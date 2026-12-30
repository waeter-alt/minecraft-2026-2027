package fr.kodistan.interregne.client.tutorial.consigne;

import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Etat;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne.Pas;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Where every piece of a {@link Consigne} goes, for the three shapes of the card: a pure function of the task, the screen
 * and a way to measure text. Nothing is ever cut: a text that does not fit wraps on measured words, and the box grows.
 * <ul>
 * <li>{@link Style#A} « La consigne seule », top left: the task, its pale reason, where, then dots and chapter;</li>
 * <li>{@link Style#B} « La consigne et ses pas », top left: the same under the steps already done, ticked;</li>
 * <li>{@link Style#C} « Le bandeau d'objectif », top centre: a one-line plate, the dots on a tag under it.</li>
 * </ul>
 */
public final class ConsigneMise
{
    public enum Style
    {
        A, B, C
    }

    /** How wide a text is, in GUI units. */
    @FunctionalInterface
    public interface Mesure
    {
        int largeur(String texte, boolean gras);
    }

    /**
     * The screen, in GUI units.
     *
     * @param sousBarres  the first free row under the boss bars (a site's bar is one), 0 when there is none
     * @param droiteLibre where the counters of the top right corner begin: the centred plate stays left of it
     */
    public record Place(int largeur, int hauteur, int sousBarres, int droiteLibre)
    {
    }

    public enum Genre
    {
        CONSIGNE, FAIT, RAISON, LONG, IDEE, OU, CIBLE, NOTE, PIED
    }

    /**
     * One text of the card, already wrapped.
     *
     * @param x       where its lines start
     * @param largeur the room its lines have
     * @param source  the text before wrapping
     * @param surCuir drawn on a leather tag under the plate (style C), not on the parchment
     */
    public record Bloc(Genre genre, int x, int y, List<String> lignes, int largeur, boolean gras, String source, boolean surCuir)
    {
    }

    /**
     * @param boite      the parchment, {x0, y0, x1, y1}
     * @param onglets    the leather tags under it (style C)
     * @param englobante everything drawn
     * @param icone      the task's icon corner, or null
     * @param pilule     the counter's plate, or null
     * @param filet      the rule above the dots {x0, y, x1}, or null
     * @param separateur the rule between the task and where to do it, on the plate (style C), {x, y0, y1}, or null
     */
    public record Mise(Style style, int[] boite, List<Bloc> blocs, List<int[]> onglets, int[] englobante, @Nullable int[] icone,
                       @Nullable int[] pilule, @Nullable String piluleTexte, @Nullable int[] filet, @Nullable int[] separateur)
    {
        /** The lines of text on the parchment, the dots' line included. */
        public int lignes()
        {
            int n = 0;
            for (final Bloc each : blocs)
            {
                // Where to go, on the plate of style C, shares the task's line
                final boolean memeLigne = style == Style.C && (each.genre() == Genre.CIBLE || each.genre() == Genre.OU);
                if (!each.surCuir() && !memeLigne)
                {
                    n += each.lignes().size();
                }
            }
            return n;
        }

        @Nullable
        public Bloc bloc(final Genre genre)
        {
            for (final Bloc each : blocs)
            {
                if (each.genre() == genre)
                {
                    return each;
                }
            }
            return null;
        }
    }

    public static final int LIGNE = 10;
    public static final int ICONE = 16;
    public static final int PASTILLE = 5;
    static final int PAD = 5;
    static final int COLONNE = ICONE + 4;
    static final int PILULE_H = 11;
    static final int ONGLET_H = 12;
    /** Half a boss bar. */
    private static final int DEMI_BARRE = 91;
    /** How much wider a card with a place gets, at most, to keep its reason on one line. */
    private static final int RAISON_ENTIERE = 20;

    private ConsigneMise()
    {
    }

    public static Mise calculer(final Mesure m, final Style style, final Consigne c, final Place place, final boolean relance)
    {
        return style == Style.C ? bandeau(m, c, place, relance) : carte(m, style, c, place, relance);
    }

    /** The widest the corner card gets: half the tight screens, a fixed width on the roomy ones. */
    static int largeurMax(final int ecran)
    {
        return Math.min(ecran - 8, Math.min(210, ecran * 52 / 100));
    }

    /**
     * Where a sign hung at the top centre of the screen goes so that it covers none of {@code boites} (the quest card, the
     * central plate): its own place when it is free, else right of them while it stays left of the counters, else under
     * them while it stays clear of the crosshair. Null when none of the three holds: the card steps aside for it.
     *
     * @param boites       {x0, y0, x1, y1} each
     * @param x            the sign's left edge at its own place, its top being the top of the screen
     * @param droiteLibre  where the counters of the top right corner begin
     * @param hauteurEcran the screen's height
     * @return {x, y} of its top left corner
     */
    @Nullable
    public static int[] degager(final List<int[]> boites, final int x, final int w, final int h, final int droiteLibre, final int hauteurEcran)
    {
        if (!touche(boites, x, 0, w, h))
        {
            return new int[] {x, 0};
        }
        int droite = x;
        int bas = 0;
        for (final int[] b : boites)
        {
            droite = Math.max(droite, b[2] + 4);
            bas = Math.max(bas, b[3] + 3);
        }
        if (droite + w <= droiteLibre - 2 && !touche(boites, droite, 0, w, h))
        {
            return new int[] {droite, 0};
        }
        if (bas + h <= hauteurEcran / 2 - 10 && !touche(boites, x, bas, w, h))
        {
            return new int[] {x, bas};
        }
        return null;
    }

    private static boolean touche(final List<int[]> boites, final int x, final int y, final int w, final int h)
    {
        for (final int[] b : boites)
        {
            if (x < b[2] + 2 && b[0] - 2 < x + w && y < b[3] + 2 && b[1] - 2 < y + h)
            {
                return true;
            }
        }
        return false;
    }

    /** The room the chapter's dots take before its name: none for « Facultatif ». */
    private static int points(final Consigne c)
    {
        return c.total() > 0 ? c.total() * (PASTILLE + 2) - 2 + 5 : 0;
    }

    // --- A and B: the card of the top left corner ---

    private static Mise carte(final Mesure m, final Style style, final Consigne c, final Place place, final boolean relance)
    {
        final List<Pas> faits = new ArrayList<>();
        final List<Pas> idees = new ArrayList<>();
        for (final Pas each : c.pas())
        {
            if (each.etat() == Etat.FAIT && style == Style.B)
            {
                faits.add(each);
            }
            else if (each.etat() == Etat.IDEE)
            {
                idees.add(each);
            }
        }
        final int col = c.icone() != null ? COLONNE : faits.isEmpty() && idees.isEmpty() ? 0 : 11;
        final String pilule = c.compteur() != null ? c.compteur().texte()
                                : style == Style.A && c.compteurDePas() != null ? c.compteurDePas().texte() : null;
        final int pw = pilule == null ? 0 : m.largeur(pilule, false) + 7;
        final int place1 = pilule == null ? 0 : pw + 5;
        final String second = relance && c.texteLong() != null ? c.texteLong() : c.raison();
        // The long sentence of the nudge often says where: the line « où » is not written twice
        final Consigne.Ou ou = c.ou() != null && second != null && second.contains(c.ou().texte()) ? null : c.ou();
        final int dots = points(c);
        final int pied = !c.chapitre().isEmpty() ? 2 * PAD + dots + m.largeur(c.chapitre(), false) : 0;

        final int min = Math.max(120, pied);
        final int max = Math.max(min, largeurMax(place.largeur()));
        // Wide enough for the task on one line, and for the pale sentences on two: a short task does not make a narrow, tall card
        // Two bare lines (« Fonde ta ville », mock-up barre.html): each stays whole
        final boolean nue = c.icone() == null && c.chapitre().isEmpty();
        int voulu = m.largeur(c.texte(), !c.attente()) + place1;
        for (final String each : new String[] {second, c.note()})
        {
            voulu = Math.max(voulu, each == null ? 0 : nue ? m.largeur(Dessin.insecables(each), false) : surDeuxLignes(m, each));
        }
        // Measured as written: the unbreakable space before « : » is not as wide as a plain one (« Cité impériale : boutiques,
        // arène. » broke for one pixel, finitions)
        for (final Pas each : idees)
        {
            voulu = Math.max(voulu, m.largeur(Dessin.insecables(each.texte()), false));
        }
        for (final Pas each : faits)
        {
            voulu = Math.max(voulu, m.largeur(Dessin.insecables(each.texte()), false));
        }
        if (ou != null)
        {
            voulu = Math.max(voulu, m.largeur(ou.texte(), false) + (ou.categorie() != null ? 11 : 0));
            // A reason barely longer than the place written under it stays whole (mock-up VUE-achete)
            final int entiere = second == null ? 0 : m.largeur(Dessin.insecables(second), false);
            voulu = entiere <= voulu + RAISON_ENTIERE ? Math.max(voulu, entiere) : voulu;
        }
        int w = Math.max(min, Math.min(max, 2 * PAD + col + voulu));
        // A word is never broken: the card widens for the longest one
        int mot = mot(m, c.texte(), !c.attente()) + place1;
        for (final String each : textes(c, second, faits, idees))
        {
            mot = Math.max(mot, mot(m, each, false) + (ou != null && each.equals(ou.texte()) && ou.categorie() != null ? 11 : 0));
        }
        w = Math.min(place.largeur() - 8, Math.max(w, 2 * PAD + col + mot));
        final int inner = w - 2 * PAD - col;

        final int x0 = 4;
        final int tx = x0 + PAD + col;
        final List<Bloc> blocs = new ArrayList<>();
        // Its rows are laid from 0, then the whole card steps under the boss bars if it reaches them
        int y = PAD;
        for (final Pas each : faits)
        {
            final List<String> lignes = envelopper(m, each.texte(), inner, false);
            blocs.add(new Bloc(Genre.FAIT, tx, y, lignes, inner, false, each.texte(), false));
            y += lignes.size() * LIGNE + 1;
        }
        final List<String> titre = envelopper(m, c.texte(), inner - place1, !c.attente());
        final int rang = Math.max(c.icone() != null ? ICONE : 0, titre.size() * LIGNE);
        final int ty = y + (rang - titre.size() * LIGNE) / 2 + 1;
        blocs.add(new Bloc(Genre.CONSIGNE, tx, ty, titre, inner - place1, !c.attente(), c.texte(), false));
        final int[] icone = c.icone() == null ? null : new int[] {x0 + PAD, y + (rang - ICONE) / 2};
        final int[] plaque = pilule == null ? null : new int[] {x0 + w - PAD - pw, ty - 2, x0 + w - PAD, ty - 2 + PILULE_H};
        y += rang + (idees.isEmpty() ? 2 : 3);
        if (second != null)
        {
            final boolean longue = relance && c.texteLong() != null;
            final List<String> lignes = envelopper(m, second, inner, false);
            blocs.add(new Bloc(longue ? Genre.LONG : Genre.RAISON, tx, y, lignes, inner, false, second, false));
            y += lignes.size() * LIGNE + 2;
        }
        for (final Pas each : idees)
        {
            final List<String> lignes = envelopper(m, each.texte(), inner, false);
            blocs.add(new Bloc(Genre.IDEE, tx, y, lignes, inner, false, each.texte(), false));
            y += lignes.size() * LIGNE + 1;
        }
        if (ou != null)
        {
            final int icon = ou.categorie() != null ? 11 : 0;
            final List<String> lignes = envelopper(m, ou.texte(), inner - icon, false);
            blocs.add(new Bloc(Genre.OU, tx + icon, y, lignes, inner - icon, false, ou.texte(), false));
            y += lignes.size() * LIGNE + 2;
        }
        if (c.note() != null)
        {
            final List<String> lignes = envelopper(m, c.note(), inner, false);
            blocs.add(new Bloc(Genre.NOTE, tx, y, lignes, inner, false, c.note(), false));
            y += lignes.size() * LIGNE + 2;
        }
        int[] filet = null;
        if (!c.chapitre().isEmpty())
        {
            y += 1;
            filet = new int[] {x0 + PAD, y, x0 + w - PAD};
            y += 4;
            blocs.add(new Bloc(Genre.PIED, x0 + PAD + dots, y, List.of(c.chapitre()), w - 2 * PAD - dots, false, c.chapitre(), false));
            y += 9;
        }
        final int h = y + PAD - 2;
        final boolean sousBarres = place.sousBarres() > 0 && x0 + w > place.largeur() / 2 - DEMI_BARRE - 4;
        final int y0 = sousBarres ? place.sousBarres() : 4;
        final int[] boite = {x0, y0, x0 + w, y0 + h};
        return new Mise(style, boite, decaler(blocs, y0), List.of(), boite, decaler(icone, y0), decaler4(plaque, y0), pilule,
          filet == null ? null : new int[] {filet[0], filet[1] + y0, filet[2]}, null);
    }

    // --- C: the plate of the top centre ---

    private static Mise bandeau(final Mesure m, final Consigne c, final Place place, final boolean relance)
    {
        final int centre = place.largeur() / 2;
        final int max = 2 * Math.min(centre - 8, place.droiteLibre() - 4 - centre);
        final int col = c.icone() != null ? COLONNE : 0;
        final String pilule = c.compteur() != null ? c.compteur().texte() : c.compteurDePas() != null ? c.compteurDePas().texte() : null;
        final int pw = pilule == null ? 0 : m.largeur(pilule, false) + 7;
        final int place1 = pilule == null ? 0 : pw + 5;
        final int pad = 6;
        final boolean dit = relance && c.texteLong() != null && c.ou() != null && c.texteLong().contains(c.ou().texte());
        final String vers = c.cible() != null ? c.cible().texte() : dit ? null : ou(c);
        final int marque = c.cible() != null ? 10 : c.ou() != null && c.ou().categorie() != null ? 11 : 0;
        final int versW = vers == null ? 0 : marque + m.largeur(vers, false);
        final List<String> suite = new ArrayList<>();
        if (relance && c.texteLong() != null)
        {
            suite.add(c.texteLong());
        }
        final List<Pas> idees = c.pas().stream().filter(p -> p.etat() == Etat.IDEE).toList();
        final int gauche = pad + col + m.largeur(c.texte(), !c.attente()) + place1;
        final boolean dedans = vers != null && gauche + 13 + versW + pad <= max;
        int w = Math.min(max, gauche + (dedans ? 13 + versW : 0) + pad);
        final int retrait = idees.isEmpty() ? 0 : 8;
        for (final String each : suite)
        {
            w = Math.max(w, Math.min(max, 2 * pad + col + m.largeur(each, false)));
        }
        for (final Pas each : idees)
        {
            w = Math.max(w, Math.min(max, 2 * pad + col + retrait + m.largeur(each.texte(), false)));
        }
        if (c.note() != null && !idees.isEmpty())
        {
            w = Math.max(w, Math.min(max, 2 * pad + col + m.largeur(c.note(), false)));
        }
        final int x0 = centre - w / 2;
        final int y0 = place.sousBarres() > 0 ? place.sousBarres() : 6;
        final int inner = w - 2 * pad - col;
        final int tx = x0 + pad + col;
        final List<Bloc> blocs = new ArrayList<>();
        final int titreW = inner - place1 - (dedans ? 13 + versW : 0);
        final List<String> titre = envelopper(m, c.texte(), titreW, !c.attente());
        final int rang = Math.max(c.icone() != null ? ICONE : LIGNE + 2, titre.size() * LIGNE);
        int y = y0 + 3;
        final int ty = y + (rang - titre.size() * LIGNE) / 2 + 1;
        blocs.add(new Bloc(Genre.CONSIGNE, tx, ty, titre, titreW, !c.attente(), c.texte(), false));
        final int[] icone = c.icone() == null ? null : new int[] {x0 + pad, y};
        final int fin = tx + m.largeur(titre.get(0), !c.attente());
        final int[] plaque = pilule == null ? null : new int[] {fin + 5, ty - 2, fin + 5 + pw, ty - 2 + PILULE_H};
        int[] separateur = null;
        if (dedans)
        {
            final int vx = x0 + w - pad - versW;
            separateur = new int[] {vx - 7, y + 2, y + rang - 2};
            blocs.add(new Bloc(c.cible() != null ? Genre.CIBLE : Genre.OU, vx + marque, ty, List.of(vers), versW - marque, false, vers, false));
        }
        y += rang + 1;
        for (final String each : suite)
        {
            final List<String> lignes = envelopper(m, each, inner, false);
            blocs.add(new Bloc(Genre.LONG, tx, y, lignes, inner, false, each, false));
            y += lignes.size() * LIGNE + 1;
        }
        for (final Pas each : idees)
        {
            final List<String> lignes = envelopper(m, each.texte(), inner - retrait, false);
            blocs.add(new Bloc(Genre.IDEE, tx + retrait, y, lignes, inner - retrait, false, each.texte(), false));
            y += lignes.size() * LIGNE + 1;
        }
        if (c.note() != null && !idees.isEmpty())
        {
            final List<String> lignes = envelopper(m, c.note(), inner, false);
            blocs.add(new Bloc(Genre.NOTE, tx, y + 1, lignes, inner, false, c.note(), false));
            y += lignes.size() * LIGNE + 2;
        }
        final int[] boite = {x0, y0, x0 + w, y + 3};

        // The tags hang under the plate: dots and chapter, then where to go when the plate had no room for it
        final List<int[]> onglets = new ArrayList<>();
        final int dots = points(c);
        final int piedW = !c.chapitre().isEmpty() ? 6 + dots + m.largeur(c.chapitre(), false) + 6 : 0;
        final int dehorsW = vers != null && !dedans ? 6 + versW + 6 : 0;
        final boolean pile = piedW + 3 + dehorsW > max;
        int oy = boite[3] - 1;
        final int total = pile ? Math.max(piedW, dehorsW) : piedW + (piedW > 0 && dehorsW > 0 ? 3 : 0) + dehorsW;
        int ox = centre - total / 2;
        int droite = boite[2];
        int bas = boite[3];
        if (piedW > 0)
        {
            final int px = pile ? centre - piedW / 2 : ox;
            onglets.add(new int[] {px, oy, px + piedW, oy + ONGLET_H});
            blocs.add(new Bloc(Genre.PIED, px + 6 + dots, oy + 2, List.of(c.chapitre()), piedW - 12 - dots, false, c.chapitre(), true));
            ox = px + piedW + 3;
            bas = oy + ONGLET_H;
            if (pile)
            {
                oy += ONGLET_H - 1;
            }
        }
        if (dehorsW > 0)
        {
            final int px = pile ? centre - dehorsW / 2 : ox;
            onglets.add(new int[] {px, oy, px + dehorsW, oy + ONGLET_H});
            blocs.add(new Bloc(c.cible() != null ? Genre.CIBLE : Genre.OU, px + 6 + marque, oy + 2, List.of(vers), versW - marque, false, vers, true));
            bas = oy + ONGLET_H;
        }
        int gaucheMin = boite[0];
        for (final int[] each : onglets)
        {
            gaucheMin = Math.min(gaucheMin, each[0]);
            droite = Math.max(droite, each[2]);
        }
        return new Mise(Style.C, boite, blocs, onglets, new int[] {gaucheMin, y0, droite, bas}, icone, plaque, pilule, null, separateur);
    }

    // --- Text ---

    @Nullable
    private static String ou(final Consigne c)
    {
        return c.ou() == null ? null : c.ou().texte();
    }

    private static List<String> textes(final Consigne c, @Nullable final String second, final List<Pas> faits, final List<Pas> idees)
    {
        final List<String> out = new ArrayList<>();
        faits.forEach(p -> out.add(p.texte()));
        idees.forEach(p -> out.add(p.texte()));
        if (second != null)
        {
            out.add(second);
        }
        if (c.ou() != null)
        {
            out.add(c.ou().texte());
        }
        if (c.note() != null)
        {
            out.add(c.note());
        }
        return out;
    }

    /** The narrowest room in which this text takes two lines at most. */
    static int surDeuxLignes(final Mesure m, final String texte)
    {
        final int entier = m.largeur(texte, false);
        int w = entier / 2;
        while (w < entier && envelopper(m, texte, w, false).size() > 2)
        {
            w += 2;
        }
        return w;
    }

    /** The widest word of a text: what a line must at least hold. */
    static int mot(final Mesure m, final String texte, final boolean gras)
    {
        int max = 0;
        for (final String each : Dessin.insecables(texte).split(" "))
        {
            max = Math.max(max, m.largeur(each, gras));
        }
        return max;
    }

    /**
     * The text on lines no wider than {@code largeur}, broken at spaces only (French punctuation stays on its word). A word
     * wider than the room keeps its own line, whole.
     */
    public static List<String> envelopper(final Mesure m, final String texte, final int largeur, final boolean gras)
    {
        final List<String> lignes = new ArrayList<>();
        String ligne = "";
        for (final String each : Dessin.insecables(texte).split(" "))
        {
            if (each.isEmpty())
            {
                continue;
            }
            final String essai = ligne.isEmpty() ? each : ligne + " " + each;
            if (ligne.isEmpty() || m.largeur(essai, gras) <= largeur)
            {
                ligne = essai;
            }
            else
            {
                lignes.add(ligne);
                ligne = each;
            }
        }
        lignes.add(ligne);
        return lignes;
    }

    private static List<Bloc> decaler(final List<Bloc> blocs, final int dy)
    {
        final List<Bloc> out = new ArrayList<>();
        for (final Bloc b : blocs)
        {
            out.add(new Bloc(b.genre(), b.x(), b.y() + dy, b.lignes(), b.largeur(), b.gras(), b.source(), b.surCuir()));
        }
        return out;
    }

    @Nullable
    private static int[] decaler(@Nullable final int[] point, final int dy)
    {
        return point == null ? null : new int[] {point[0], point[1] + dy};
    }

    @Nullable
    private static int[] decaler4(@Nullable final int[] box, final int dy)
    {
        return box == null ? null : new int[] {box[0], box[1] + dy, box[2], box[3] + dy};
    }

    // --- Checks, shared by the unit test and the in-game captures ---

    /**
     * What is wrong with this layout, one line each; empty when nothing is: everything on screen, every line inside its
     * room, every word of every text drawn, no more than {@code lignesMax} lines on the parchment.
     */
    public static List<String> controler(final Mesure m, final Mise mise, final Place place, final int lignesMax)
    {
        final List<String> out = new ArrayList<>();
        final int[] e = mise.englobante();
        if (e[0] < 0 || e[1] < 0 || e[2] > place.largeur() || e[3] > place.hauteur())
        {
            out.add("hors de l'écran : " + e[0] + "," + e[1] + " à " + e[2] + "," + e[3]);
        }
        if (mise.style() == Style.C && mise.boite()[2] > place.droiteLibre())
        {
            out.add("sur les compteurs : bord droit " + mise.boite()[2]);
        }
        for (final Bloc b : mise.blocs())
        {
            final int[] dans = b.surCuir() ? e : mise.boite();
            for (final String ligne : b.lignes())
            {
                final int w = m.largeur(ligne, b.gras());
                if (w > b.largeur())
                {
                    out.add("ligne plus large que sa place (" + w + " > " + b.largeur() + ") : " + ligne);
                }
                if (b.x() < dans[0] || b.x() + w > dans[2])
                {
                    out.add("ligne hors de la plaque : " + ligne);
                }
            }
            if (b.y() < dans[1] || b.y() + b.lignes().size() * LIGNE - 2 > dans[3])
            {
                out.add("texte hors de la plaque en hauteur : " + b.source());
            }
            final String ecrit = String.join(" ", b.lignes()).replace('\u00A0', ' ').replaceAll("\\s+", " ");
            if (!ecrit.equals(b.source().replace('\u00A0', ' ').replaceAll("\\s+", " ").trim()))
            {
                out.add("texte coupé : « " + ecrit + " » pour « " + b.source() + " »");
            }
            if (ecrit.contains("…") && !b.source().contains("…"))
            {
                out.add("texte tronqué : " + ecrit);
            }
        }
        if (mise.pilule() != null && mise.pilule()[2] > mise.boite()[2] - 2)
        {
            out.add("compteur hors de la plaque");
        }
        if (mise.lignes() > lignesMax)
        {
            out.add(mise.lignes() + " lignes, " + lignesMax + " au plus");
        }
        return out;
    }
}
