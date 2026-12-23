package fr.kodistan.interregne.client.dev;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One gesture of {@link JoueurDirect}'s player, played frame after frame while the game runs: {@link #cadre} gets the
 * game time since the gesture began (ms) and answers whether it is over. Each one goes through the real input callbacks
 * and writes what it did in the referee's journal ({@link JoueurDirect#note}).
 */
abstract class Geste
{
    abstract boolean cadre(Minecraft mc, long t);

    // ------------------------------------------------------------------ reading an order

    /** The gesture of one order line, or null for « voir » (just a capture). */
    static Geste lire(final String ligne)
    {
        final String[] mots = ligne.trim().split("\\s+");
        final String verbe = sansAccent(mots[0].toLowerCase(Locale.ROOT));
        final List<String> args = new ArrayList<>(List.of(mots).subList(1, mots.length));
        switch (verbe)
        {
            case "voir", "regarder-ecran", "capture":
                return null;
            case "attendre", "pause":
                return new Attente(duree(seul(args, "attendre <secondes>"), 120));
            case "clic", "clique", "cliquer", "clicgauche", "clic-gauche", "clicdroit", "clic-droit", "droit", "double", "doubleclic", "double-clic":
            {
                int bouton = verbe.contains("droit") || verbe.equals("droit") ? 1 : 0;
                final int fois = verbe.startsWith("double") ? 2 : 1;
                if (!args.isEmpty() && (args.get(0).equalsIgnoreCase("droit") || args.get(0).equalsIgnoreCase("gauche")))
                {
                    bouton = args.remove(0).equalsIgnoreCase("droit") ? 1 : 0;
                }
                final List<Integer> mods = new ArrayList<>();
                while (!args.isEmpty() && modificateur(args.get(args.size() - 1)) > 0)
                {
                    mods.add(0, modificateur(args.remove(args.size() - 1)));
                }
                if (args.isEmpty())
                {
                    if (fois == 2)
                    {
                        throw new IllegalArgumentException("il faut la position : double X Y");
                    }
                    return new Clic(bouton, null, null, mods, fois);
                }
                if (args.size() != 2)
                {
                    throw new IllegalArgumentException("attendu : " + verbe + " X Y (pixels de l'image) ou " + verbe + " seul");
                }
                return new Clic(bouton, x(args.get(0)), y(args.get(1)), mods, fois);
            }
            case "survol", "survoler", "souris", "bouger":
                if (args.size() != 2)
                {
                    throw new IllegalArgumentException("attendu : survol X Y");
                }
                return new Survol(x(args.get(0)), y(args.get(1)));
            case "molette", "roulette":
            {
                Double x = null;
                Double y = null;
                if (args.size() >= 2 && estNombre(args.get(0)))
                {
                    x = x(args.remove(0));
                    y = y(args.remove(0));
                }
                if (args.isEmpty() || !(args.get(0).equalsIgnoreCase("haut") || args.get(0).equalsIgnoreCase("bas")))
                {
                    throw new IllegalArgumentException("attendu : molette haut|bas [crans] (ou molette X Y haut|bas [crans])");
                }
                final int sens = args.remove(0).equalsIgnoreCase("haut") ? 1 : -1;
                final int crans = args.isEmpty() ? 1 : (int) Math.max(1, Math.min(50, nombre(args.get(0))));
                return new Molette(x, y, sens, crans);
            }
            case "glisser", "glisse", "deplacer":
            {
                // « en S » : durée du glissé (0,5 s par défaut) ; « images N » : N captures pendant le geste, bouton tenu
                long ms = 500;
                int images = 0;
                final int en = indexOf(args, "en");
                if (en >= 0 && en + 1 < args.size())
                {
                    ms = Math.max(50, duree(args.get(en + 1), 30));
                    args.subList(en, en + 2).clear();
                }
                final int img = indexOf(args, "images");
                if (img >= 0 && img + 1 < args.size())
                {
                    images = (int) Math.max(0, Math.min(12, nombre(args.get(img + 1))));
                    args.subList(img, img + 2).clear();
                }
                final List<Integer> mods = new ArrayList<>();
                int bouton = 0;
                while (!args.isEmpty() && (args.get(args.size() - 1).equalsIgnoreCase("droit") || modificateur(args.get(args.size() - 1)) > 0))
                {
                    final String mot = args.remove(args.size() - 1);
                    if (mot.equalsIgnoreCase("droit"))
                    {
                        bouton = 1;
                    }
                    else
                    {
                        mods.add(0, modificateur(mot));
                    }
                }
                if (args.size() != 4)
                {
                    throw new IllegalArgumentException("attendu : glisser X1 Y1 X2 Y2 [droit] [maj|ctrl|alt] [en S] [images N]");
                }
                return new Glisser(x(args.get(0)), y(args.get(1)), x(args.get(2)), y(args.get(3)), bouton, mods, ms, images);
            }
            case "touche", "touches", "appuyer", "appuie":
            {
                long tenir = 120;
                final int pendant = indexOf(args, "pendant");
                if (pendant >= 0)
                {
                    if (pendant != args.size() - 2)
                    {
                        throw new IllegalArgumentException("attendu : touche NOM [NOM…] pendant <secondes>");
                    }
                    tenir = duree(args.get(pendant + 1), 30);
                    args.subList(pendant, args.size()).clear();
                }
                final List<Integer> keys = new ArrayList<>();
                final List<String> noms = new ArrayList<>();
                for (final String arg : args)
                {
                    for (final String nom : arg.split("\\+"))
                    {
                        if (nom.isEmpty())
                        {
                            continue;
                        }
                        final int key = JoueurDirect.toucheNommee(nom);
                        if (key == -2)
                        {
                            throw new IllegalArgumentException("la touche " + nom + " n'est pas disponible");
                        }
                        if (key < 0)
                        {
                            throw new IllegalArgumentException("touche inconnue : " + nom + " (voir joueur.sh aide)");
                        }
                        keys.add(key);
                        noms.add(nom.toUpperCase(Locale.ROOT));
                    }
                }
                if (keys.isEmpty())
                {
                    throw new IllegalArgumentException("attendu : touche NOM [NOM…] [pendant <secondes>]");
                }
                return new Touches(keys, noms, tenir);
            }
            case "ecrire", "taper", "texte":
            {
                final String texte = ligne.trim().substring(mots[0].length()).trim();
                if (texte.isEmpty())
                {
                    throw new IllegalArgumentException("attendu : ecrire <texte>");
                }
                return new Texte(texte);
            }
            case "regarder", "tourner", "tete":
            {
                if (args.size() != 2)
                {
                    throw new IllegalArgumentException("attendu : regarder DX DY (degrés, droite et bas positifs ; ou en % du champ de vision : 10% 0)");
                }
                return new Regarder(args.get(0), args.get(1));
            }
            case "viser", "vise":
                if (args.size() != 2)
                {
                    throw new IllegalArgumentException("attendu : viser X Y");
                }
                return new Viser(x(args.get(0)), y(args.get(1)));
            case "maintenir", "tenir":
            {
                int bouton = 0;
                if (!args.isEmpty() && (args.get(0).equalsIgnoreCase("droit") || args.get(0).equalsIgnoreCase("gauche")))
                {
                    bouton = args.remove(0).equalsIgnoreCase("droit") ? 1 : 0;
                }
                return new Maintenir(bouton, duree(seul(args, "maintenir [gauche|droit] <secondes>"), 30));
            }
            default:
                throw new IllegalArgumentException("geste inconnu (voir joueur.sh aide)");
        }
    }

    private static String sansAccent(final String s)
    {
        return s.replace('é', 'e').replace('è', 'e').replace('ê', 'e');
    }

    private static int indexOf(final List<String> args, final String mot)
    {
        for (int i = 0; i < args.size(); i++)
        {
            if (args.get(i).equalsIgnoreCase(mot))
            {
                return i;
            }
        }
        return -1;
    }

    private static String seul(final List<String> args, final String usage)
    {
        if (args.size() != 1)
        {
            throw new IllegalArgumentException("attendu : " + usage);
        }
        return args.get(0);
    }

    private static int modificateur(final String mot)
    {
        return switch (mot.toLowerCase(Locale.ROOT))
        {
            case "maj", "shift" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "ctrl" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "alt" -> GLFW.GLFW_KEY_LEFT_ALT;
            default -> -1;
        };
    }

    private static boolean estNombre(final String s)
    {
        try
        {
            nombre(s);
            return true;
        }
        catch (final IllegalArgumentException e)
        {
            return false;
        }
    }

    private static double nombre(final String s)
    {
        try
        {
            return Double.parseDouble(s.replace(',', '.').replace("s", ""));
        }
        catch (final NumberFormatException e)
        {
            throw new IllegalArgumentException("nombre attendu : " + s);
        }
    }

    private static long duree(final String s, final int max)
    {
        final double secondes = nombre(s);
        if (secondes < 0 || secondes > max)
        {
            throw new IllegalArgumentException("durée entre 0 et " + max + " secondes");
        }
        return Math.round(secondes * 1000);
    }

    private static double x(final String s)
    {
        final double v = nombre(s);
        final int w = Minecraft.getInstance().getWindow().getWidth();
        if (v < 0 || v >= w)
        {
            throw new IllegalArgumentException("X hors de l'image (0 à " + (w - 1) + ")");
        }
        return v;
    }

    private static double y(final String s)
    {
        final double v = nombre(s);
        final int h = Minecraft.getInstance().getWindow().getHeight();
        if (v < 0 || v >= h)
        {
            throw new IllegalArgumentException("Y hors de l'image (0 à " + (h - 1) + ")");
        }
        return v;
    }

    private static String px(final double x, final double y)
    {
        return String.format(Locale.ROOT, "(%d,%d)", Math.round(x), Math.round(y));
    }

    // ------------------------------------------------------------------ gestures

    static final class Attente extends Geste
    {
        private final long ms;

        Attente(final long ms)
        {
            this.ms = ms;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (t == 0)
            {
                JoueurDirect.note(String.format(Locale.ROOT, "attendre %.1f s", ms / 1000.0));
            }
            return t >= ms;
        }
    }

    /** The cursor of a menu travels to a pixel of the capture, a few positions per frame like a hand. */
    static final class Trajet extends Geste
    {
        private final double x;
        private final double y;
        private final long ms;
        private double x0 = Double.NaN;
        private double y0;

        Trajet(final double x, final double y, final long ms)
        {
            this.x = x;
            this.y = y;
            this.ms = ms;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (Double.isNaN(x0))
            {
                x0 = JoueurDirect.sourisImageX(mc);
                y0 = JoueurDirect.sourisImageY(mc);
            }
            final double f = ms <= 0 ? 1 : Math.min(1, (double) t / ms);
            JoueurDirect.bouger(mc, x0 + (x - x0) * f, y0 + (y - y0) * f);
            return f >= 1;
        }
    }

    /** A grabbed mouse moved by so many screen pixels: the head turns, as the game computes it from a real mouse. */
    static final class Tour extends Geste
    {
        private double px;
        private double py;
        private final long ms;
        private boolean pret;
        private double faitX;
        private double faitY;

        Tour(final double px, final double py, final long ms)
        {
            this.px = px;
            this.py = py;
            this.ms = ms;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (!pret)
            {
                pret = true;
                // The first move after a grab only sets the position (MouseHandler.ignoreFirstMove)
                JoueurDirect.bougerDe(mc, 0, 0);
            }
            final double f = ms <= 0 ? 1 : Math.min(1, (double) t / ms);
            final double dx = px * f - faitX;
            final double dy = py * f - faitY;
            if (dx != 0 || dy != 0)
            {
                JoueurDirect.bougerDe(mc, dx, dy);
                faitX += dx;
                faitY += dy;
            }
            return f >= 1;
        }
    }

    static final class Survol extends Geste
    {
        private final double x;
        private final double y;
        private Geste mouvement;

        Survol(final double x, final double y)
        {
            this.x = x;
            this.y = y;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (mouvement == null)
            {
                if (mc.screen == null)
                {
                    mouvement = new Viser(x, y);
                }
                else
                {
                    mouvement = new Trajet(x, y, 150);
                }
            }
            if (!mouvement.cadre(mc, t))
            {
                return false;
            }
            if (mc.screen != null)
            {
                JoueurDirect.note("survol " + px(x, y) + " : " + JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, x), JoueurDirect.guiY(mc, y)));
            }
            return true;
        }
    }

    /** Turn the head so that a pixel of the capture comes under the crosshair; over a menu, only the cursor moves. */
    static final class Viser extends Geste
    {
        private final double x;
        private final double y;
        private Geste mouvement;
        private boolean menu;

        Viser(final double x, final double y)
        {
            this.x = x;
            this.y = y;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (mouvement == null)
            {
                menu = mc.screen != null || mc.player == null;
                if (menu)
                {
                    mouvement = new Trajet(x, y, 150);
                }
                else
                {
                    final double[] deg = JoueurDirect.versPixel(mc, x, y);
                    final double parPixel = JoueurDirect.degresParPixel(mc);
                    mouvement = new Tour(deg[0] / parPixel, deg[1] / parPixel, 250);
                }
            }
            if (!mouvement.cadre(mc, t))
            {
                return false;
            }
            if (menu)
            {
                JoueurDirect.note("viser " + px(x, y) + " avec un menu ouvert : seul le curseur bouge");
            }
            else
            {
                JoueurDirect.note(String.format(Locale.ROOT, "viser %s : regard %.1f/%.1f, visé : %s", px(x, y), net.minecraft.util.Mth.wrapDegrees(JoueurDirect.camYaw(mc)),
                  JoueurDirect.camPitch(mc), JoueurDirect.cible(mc)));
            }
            return true;
        }
    }

    static final class Regarder extends Geste
    {
        private final String dx;
        private final String dy;
        private Tour tour;

        Regarder(final String dx, final String dy)
        {
            this.dx = dx;
            this.dy = dy;
            degres(dx, true, null);
            degres(dy, false, null);
        }

        /** Degrees of an argument: plain degrees, or a percentage of the field of view (horizontal for dx, vertical for dy). */
        private static double degres(final String arg, final boolean horizontal, final Minecraft mc)
        {
            final boolean pct = arg.endsWith("%");
            final double v = nombre(pct ? arg.substring(0, arg.length() - 1) : arg);
            if (!pct || mc == null)
            {
                return v;
            }
            final double vertical = JoueurDirect.champVertical(mc);
            final double champ = horizontal
                                 ? Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(vertical) / 2) * mc.getWindow().getWidth() / mc.getWindow().getHeight()))
                                 : vertical;
            return v / 100 * champ;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (tour == null)
            {
                final double ddx = degres(dx, true, mc);
                final double ddy = degres(dy, false, mc);
                final double parPixel = JoueurDirect.degresParPixel(mc);
                final long ms = (long) Math.max(150, Math.min(600, Math.hypot(ddx, ddy) * 4));
                tour = new Tour(ddx / parPixel, ddy / parPixel, ms);
                if (mc.screen != null)
                {
                    JoueurDirect.note("regarder " + dx + " " + dy + " avec un menu ouvert : seul le curseur bouge");
                }
            }
            if (!tour.cadre(mc, t))
            {
                return false;
            }
            if (mc.screen == null && mc.player != null)
            {
                JoueurDirect.note(String.format(Locale.ROOT, "regarder %s %s : regard %.1f/%.1f, visé : %s", dx, dy, net.minecraft.util.Mth.wrapDegrees(JoueurDirect.camYaw(mc)),
                  JoueurDirect.camPitch(mc), JoueurDirect.cible(mc)));
            }
            return true;
        }
    }

    /**
     * A click (or double click): move there, press, release, then judge it. Over a menu: the event's fate (canceled =
     * intercepted, typically by the tutorial; handled or not by the screen) and the image around the click before and
     * 0.45 s after. In the world (no menu): the block or entity at the crosshair.
     */
    static final class Clic extends Geste
    {
        private final int bouton;
        private final Double x;
        private final Double y;
        private final List<Integer> mods;
        private final int fois;
        private int phase;
        private long debut;
        private Geste approche;
        private int faits;
        private boolean surEcran;
        private Screen ecranAvant;
        private NativeImage imageAvant;
        private double cx;
        private double cy;
        private String ligne;
        private boolean annule;
        private Boolean consomme;

        Clic(final int bouton, final Double x, final Double y, final List<Integer> mods, final int fois)
        {
            this.bouton = bouton;
            this.x = x;
            this.y = y;
            this.mods = mods;
            this.fois = fois;
        }

        private String nom()
        {
            return (fois == 2 ? "double-clic" : bouton == 1 ? "clic droit" : "clic gauche") + (mods.isEmpty() ? "" : " + " + mods.size() + " touche(s) tenue(s)");
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            switch (phase)
            {
                case 0 -> {
                    if (x != null)
                    {
                        approche = mc.screen != null ? new Trajet(x, y, 120) : new Viser(x, y);
                    }
                    phase = 1;
                    return cadre(mc, t);
                }
                case 1 -> {
                    if (approche != null && !approche.cadre(mc, t))
                    {
                        return false;
                    }
                    phase = 2;
                    debut = t;
                    return false;
                }
                case 2 -> {
                    // A hand rests a moment on its target before pressing: the hover state and its tooltip are drawn, so
                    // the « before » image already has them and only the click's own effect counts
                    if (t - debut < (approche == null ? 60 : 350))
                    {
                        return false;
                    }
                    for (final int key : mods)
                    {
                        JoueurDirect.touche(mc, key, GLFW.GLFW_PRESS);
                    }
                    surEcran = mc.screen != null;
                    ecranAvant = mc.screen;
                    cx = JoueurDirect.sourisImageX(mc);
                    cy = JoueurDirect.sourisImageY(mc);
                    if (surEcran)
                    {
                        imageAvant = JoueurDirect.image(mc);
                        ligne = nom() + " " + px(cx, cy) + " sur " + JoueurDirect.ecran(mc.screen) + ", sous le curseur : "
                                + JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, cx), JoueurDirect.guiY(mc, cy));
                    }
                    else
                    {
                        ligne = nom() + " dans le monde, visé : " + JoueurDirect.cible(mc);
                    }
                    JoueurDirect.note(ligne);
                    presser(mc);
                    phase = 3;
                    debut = t;
                    return false;
                }
                case 3 -> {
                    if (t - debut < 80)
                    {
                        return false;
                    }
                    JoueurDirect.bouton(mc, bouton, GLFW.GLFW_RELEASE);
                    faits++;
                    if (faits < fois)
                    {
                        phase = 5;
                        debut = t;
                        return false;
                    }
                    for (int i = mods.size() - 1; i >= 0; i--)
                    {
                        JoueurDirect.touche(mc, mods.get(i), GLFW.GLFW_RELEASE);
                    }
                    phase = 4;
                    debut = t;
                    if (!surEcran)
                    {
                        if (annule)
                        {
                            JoueurDirect.note("   -> ANNULÉ (événement de souris annulé)");
                        }
                        return true;
                    }
                    return false;
                }
                case 5 -> {
                    if (t - debut < 90)
                    {
                        return false;
                    }
                    presser(mc);
                    phase = 3;
                    debut = t;
                    return false;
                }
                default -> {
                    if (t - debut < 450)
                    {
                        return false;
                    }
                    juger(mc);
                    return true;
                }
            }
        }

        private void presser(final Minecraft mc)
        {
            final JoueurDirect.Temoin temoin = JoueurDirect.bouton(mc, bouton, GLFW.GLFW_PRESS);
            annule |= temoin.annule || temoin.mondeAnnule;
            if (temoin.consomme != null)
            {
                consomme = consomme == null ? temoin.consomme : consomme || temoin.consomme;
            }
        }

        private void juger(final Minecraft mc)
        {
            final NativeImage apres = JoueurDirect.image(mc);
            final double local = JoueurDirect.difference(imageAvant, apres, (int) cx, (int) cy, 40);
            final double global = JoueurDirect.difference(imageAvant, apres, -1, -1, -1);
            imageAvant.close();
            apres.close();
            final boolean memeEcran = mc.screen == ecranAvant;
            final String effet = String.format(Locale.ROOT, "autour du clic %s, image entière %s%s", JoueurDirect.pourcent(local), JoueurDirect.pourcent(global),
              memeEcran ? "" : ", écran devenu " + JoueurDirect.ecran(mc.screen));
            final String verdict;
            if (annule)
            {
                verdict = local == 0 && memeEcran ? "événement ANNULÉ et rien n'a changé -> REFUSÉ" : "événement ANNULÉ (intercepté, par ex. « Suivant » du tuto), mais l'écran a changé";
            }
            else if (memeEcran && local == 0 && global == 0)
            {
                verdict = Boolean.TRUE.equals(consomme) ? "consommé par l'écran mais rien de visible -> SANS EFFET VISIBLE" : "non consommé, image identique -> SANS EFFET";
            }
            else if (memeEcran && local == 0 && !Boolean.TRUE.equals(consomme))
            {
                verdict = "non consommé, rien n'a changé autour du clic (ailleurs : animation ?) -> SANS EFFET probable";
            }
            else
            {
                verdict = Boolean.TRUE.equals(consomme) ? "consommé, effet visible" : "effet visible";
            }
            JoueurDirect.note("   -> " + verdict + " (" + effet + ")");
        }
    }

    static final class Molette extends Geste
    {
        private final Double x;
        private final Double y;
        private final int sens;
        private final int crans;
        private Geste approche;
        private boolean pret;
        private long debut;
        private int faits;

        Molette(final Double x, final Double y, final int sens, final int crans)
        {
            this.x = x;
            this.y = y;
            this.sens = sens;
            this.crans = crans;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (!pret)
            {
                if (approche == null && x != null)
                {
                    approche = mc.screen != null ? new Trajet(x, y, 120) : new Viser(x, y);
                }
                if (approche != null && !approche.cadre(mc, t))
                {
                    return false;
                }
                pret = true;
                debut = t;
                final double cx = JoueurDirect.sourisImageX(mc);
                final double cy = JoueurDirect.sourisImageY(mc);
                JoueurDirect.note("molette " + (sens > 0 ? "haut" : "bas") + " × " + crans + " " + (mc.screen == null ? "en jeu (barre d'objets)"
                  : px(cx, cy) + ", sous le curseur : " + JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, cx), JoueurDirect.guiY(mc, cy))));
            }
            while (faits < crans && t - debut >= faits * 70L)
            {
                JoueurDirect.molette(mc, sens);
                faits++;
            }
            return faits >= crans && t - debut >= crans * 70L;
        }
    }

    static final class Glisser extends Geste
    {
        private final double x1;
        private final double y1;
        private final double x2;
        private final double y2;
        private final int bouton;
        private final List<Integer> mods;
        private final long ms;
        private final int images;
        private int prises;
        private int phase;
        private long debut;
        private Geste mouvement;
        private String depart;

        Glisser(final double x1, final double y1, final double x2, final double y2, final int bouton, final List<Integer> mods, final long ms,
                final int images)
        {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.bouton = bouton;
            this.mods = mods;
            this.ms = ms;
            this.images = images;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            switch (phase)
            {
                case 0 -> {
                    if (mouvement == null)
                    {
                        mouvement = mc.screen != null ? new Trajet(x1, y1, 120) : new Viser(x1, y1);
                    }
                    if (!mouvement.cadre(mc, t))
                    {
                        return false;
                    }
                    depart = mc.screen == null ? JoueurDirect.cible(mc) : JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, x1), JoueurDirect.guiY(mc, y1));
                    for (final int key : mods)
                    {
                        JoueurDirect.touche(mc, key, GLFW.GLFW_PRESS);
                    }
                    final JoueurDirect.Temoin temoin = JoueurDirect.bouton(mc, bouton, GLFW.GLFW_PRESS);
                    if (temoin.annule)
                    {
                        depart += " (appui ANNULÉ)";
                    }
                    phase = 1;
                    debut = t;
                    mouvement = null;
                    return false;
                }
                case 1 -> {
                    if (mouvement == null)
                    {
                        mouvement = mc.screen != null ? new Trajet(x2, y2, ms) : new Viser(x2, y2);
                    }
                    final boolean arrive = mouvement.cadre(mc, t - debut);
                    // La k-ième image tombe à k/N du glissé (la dernière juste avant de relâcher), une par image du jeu au plus
                    if (prises < images && (arrive || t - debut >= ms * (prises + 1) / images))
                    {
                        prises++;
                        JoueurDirect.captureIntermediaire(mc, prises);
                    }
                    if (!arrive || prises < images)
                    {
                        return false;
                    }
                    JoueurDirect.bouton(mc, bouton, GLFW.GLFW_RELEASE);
                    for (int i = mods.size() - 1; i >= 0; i--)
                    {
                        JoueurDirect.touche(mc, mods.get(i), GLFW.GLFW_RELEASE);
                    }
                    JoueurDirect.note("glisser " + (mods.isEmpty() ? "" : "(" + mods.size() + " touche(s) tenue(s)) ") + px(x1, y1) + " -> " + px(x2, y2) + " ; départ : " + depart + " ; arrivée : "
                                      + (mc.screen == null ? JoueurDirect.cible(mc) : JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, x2), JoueurDirect.guiY(mc, y2))));
                    return true;
                }
                default -> {
                    return true;
                }
            }
        }
    }

    /** Keys pressed together (in order), held, released together: tap, Shift+E, forward + jump for 2 s. */
    static final class Touches extends Geste
    {
        private final List<Integer> keys;
        private final List<String> noms;
        private final long tenir;
        private boolean presse;
        private long repetitions;

        Touches(final List<Integer> keys, final List<String> noms, final long tenir)
        {
            this.keys = keys;
            this.noms = noms;
            this.tenir = tenir;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (!presse)
            {
                presse = true;
                final StringBuilder sb = new StringBuilder("touche" + (keys.size() > 1 ? "s " : " ") + String.join("+", noms)
                  + String.format(Locale.ROOT, " (%.1f s) sur %s", tenir / 1000.0, JoueurDirect.ecran(mc.screen)));
                for (int i = 0; i < keys.size(); i++)
                {
                    final JoueurDirect.Temoin temoin = JoueurDirect.touche(mc, keys.get(i), GLFW.GLFW_PRESS);
                    final int c = JoueurDirect.caractereDeLaTouche(keys.get(i));
                    // As GLFW: no character while Ctrl or Alt is held (Ctrl+A is a shortcut, not an « a »)
                    if (c > 0 && mc.screen != null && (JoueurDirect.modificateurs() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == 0)
                    {
                        JoueurDirect.caractere(mc, c);
                    }
                    if (temoin.toucheAnnulee)
                    {
                        sb.append(" ; ").append(noms.get(i)).append(" REFUSÉE (événement annulé)");
                    }
                }
                JoueurDirect.note(sb.toString());
            }
            if (t < tenir)
            {
                // The OS repeats a held key after half a second, about 30 times a second (erasing a word with Retour held)
                if (t >= 500 && (t - 500) / 33 >= repetitions)
                {
                    repetitions++;
                    final int key = keys.get(keys.size() - 1);
                    JoueurDirect.touche(mc, key, GLFW.GLFW_REPEAT);
                    final int c = JoueurDirect.caractereDeLaTouche(key);
                    if (c > 0 && mc.screen != null && (JoueurDirect.modificateurs() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == 0)
                    {
                        JoueurDirect.caractere(mc, c);
                    }
                }
                return false;
            }
            for (int i = keys.size() - 1; i >= 0; i--)
            {
                JoueurDirect.touche(mc, keys.get(i), GLFW.GLFW_RELEASE);
            }
            return true;
        }
    }

    static final class Texte extends Geste
    {
        private final int[] points;
        private final String texte;
        private int faits;

        Texte(final String texte)
        {
            this.texte = texte;
            this.points = texte.codePoints().toArray();
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (faits == 0 && t == 0)
            {
                JoueurDirect.note("écrire « " + texte + " » sur " + JoueurDirect.ecran(mc.screen));
            }
            while (faits < points.length && t >= faits * 45L)
            {
                final int c = points[faits++];
                final int[] key = JoueurDirect.toucheDuCaractere(c);
                if (key == null)
                {
                    JoueurDirect.caractere(mc, c);
                    continue;
                }
                if (key[1] == 1)
                {
                    JoueurDirect.touche(mc, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_PRESS);
                }
                JoueurDirect.touche(mc, key[0], GLFW.GLFW_PRESS);
                JoueurDirect.caractere(mc, c);
                JoueurDirect.touche(mc, key[0], GLFW.GLFW_RELEASE);
                if (key[1] == 1)
                {
                    JoueurDirect.touche(mc, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_RELEASE);
                }
            }
            return faits >= points.length;
        }
    }

    /** A mouse button held down where the player looks (mining) or where the cursor is. */
    static final class Maintenir extends Geste
    {
        private final int bouton;
        private final long ms;
        private boolean presse;

        Maintenir(final int bouton, final long ms)
        {
            this.bouton = bouton;
            this.ms = ms;
        }

        @Override
        boolean cadre(final Minecraft mc, final long t)
        {
            if (!presse)
            {
                presse = true;
                final String ou = mc.screen == null ? "visé : " + JoueurDirect.cible(mc)
                  : "sous le curseur : " + JoueurDirect.sousCurseur(mc, JoueurDirect.guiX(mc, JoueurDirect.sourisImageX(mc)), JoueurDirect.guiY(mc, JoueurDirect.sourisImageY(mc)));
                final JoueurDirect.Temoin temoin = JoueurDirect.bouton(mc, bouton, GLFW.GLFW_PRESS);
                JoueurDirect.note(String.format(Locale.ROOT, "maintenir le bouton %s %.1f s, %s%s", bouton == 1 ? "droit" : "gauche", ms / 1000.0, ou,
                  temoin.annule || temoin.mondeAnnule ? " (appui ANNULÉ)" : ""));
            }
            if (t < ms)
            {
                return false;
            }
            JoueurDirect.bouton(mc, bouton, GLFW.GLFW_RELEASE);
            if (mc.screen == null)
            {
                JoueurDirect.note("bouton relâché, visé : " + JoueurDirect.cible(mc));
            }
            return true;
        }
    }
}
