package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Valeur;
import net.minecraft.locale.Language;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The texts of the builds' screen: the language files say the words, the server's sheets the figures.
 * <ul>
 * <li>A build: {@code interregne.arena.build.<id>.nom}, {@code .etiquettes}, {@code .fort}, {@code .faible}.</li>
 * <li>A spell or a bonus, by the path of its id: {@code interregne.arena.build.sort.<path>.nom}, {@code .texte} (and
 * {@code .texte_2} when the sentence itself changes at level 2), {@code .amelioration} (what level 2 adds that is not a
 * figure). {@code .texte.<build>} instead, for a bonus that two builds of a class use differently.</li>
 * <li>A token in a text, <code>{d:0}</code>, is a {@link Valeur#jeton()} between braces. It may end with a unit,
 * <code>{n:chance|%}</code>, <code>|s</code> or <code>|blocs</code>: written after the figure, which the server sends in
 * that unit (20, not 0.2).</li>
 * <li>The label of a figure that level 2 changes: {@code …sort.<path>.gain.<token without its unit>}, otherwise
 * {@code interregne.arena.build.gain.<what is before the token's first colon>} ({@code d}, {@code h}, {@code recharge}…).</li>
 * </ul>
 */
final class TextesFiche
{
    /** Instead of {@link ArenaBuildsPayload#INCANTATION}, for a spell held or charged. */
    static final String CANALISATION = "canalisation";
    static final String CHARGE = "charge";
    /** What level 2 changes by less than this is the outfit's haste: nobody plays on it, the sheet says nothing of it. */
    private static final double GAIN_MIN = 0.05;
    /** A bonus waits this long or less between two effects: an inner limit of the engine, not a cooldown to play with. */
    private static final double RECHARGE_MIN = 2;
    /** Distances, in blocks: half a block counts, whatever the distance. */
    private static final Set<String> DISTANCES = Set.of(ArenaBuildsPayload.PORTEE, "rayon", "zone", "allonge", "saut");

    private static final String BUILD = "interregne.arena.build.";
    private static final Pattern JETON = Pattern.compile("\\{([^{}]+)}");
    private static final Set<String> SIGNALES = new HashSet<>();

    /** One line of the « Amélioration » frame, its unit written once, at the end. */
    record Gain(String libelle, String avant, String apres)
    {
    }

    private TextesFiche()
    {
    }

    static String nom(final ArenaBuildsPayload.Build b)
    {
        return lire(BUILD + b.id() + ".nom");
    }

    static String etiquettes(final ArenaBuildsPayload.Build b)
    {
        return lire(BUILD + b.id() + ".etiquettes");
    }

    static String fort(final ArenaBuildsPayload.Build b)
    {
        return lire(BUILD + b.id() + ".fort");
    }

    static String faible(final ArenaBuildsPayload.Build b)
    {
        return lire(BUILD + b.id() + ".faible");
    }

    static String nom(final Entree e)
    {
        return lire(cle(e) + ".nom");
    }

    /** Ready for {@link TexteRiche}. */
    static String texte(final ArenaBuildsPayload.Build b, final Entree e, final int niveau)
    {
        final String propre = cle(e) + ".texte." + b.id();
        if (Language.getInstance().has(propre))
        {
            return remplir(e, lire(propre), niveau);
        }
        final String deux = cle(e) + ".texte_2";
        return remplir(e, niveau >= 2 && Language.getInstance().has(deux) ? lire(deux) : lire(cle(e) + ".texte"), niveau);
    }

    /** What level 2 adds besides the figures, empty when the figures say it all. */
    static String amelioration(final Entree e)
    {
        final String cle = cle(e) + ".amelioration";
        return e.ameliore() && Language.getInstance().has(cle) ? remplir(e, lire(cle), 2) : "";
    }

    private static String cle(final Entree e)
    {
        return BUILD + "sort." + e.sort().substring(e.sort().indexOf(':') + 1);
    }

    private static String lire(final String cle)
    {
        return Language.getInstance().getOrDefault(cle, cle);
    }

    private static String remplir(final Entree e, final String texte, final int niveau)
    {
        return JETON.matcher(texte).replaceAll(m -> Matcher.quoteReplacement(valeur(e, m.group(1), niveau)));
    }

    private static String valeur(final Entree e, final String jeton, final int niveau)
    {
        for (final Valeur v : e.valeurs())
        {
            if (v.jeton().equals(jeton))
            {
                final String nombre = nombre(jeton, v.a(niveau));
                final String unite = unite(jeton);
                return switch (jeton.charAt(0))
                {
                    case 'd' -> "{D:" + nombre + "}" + unite;
                    case 'h' -> "{H:" + nombre + "}" + unite;
                    default -> change(v) ? "{V:" + nombre + "}" + unite : nombre + unite;
                };
            }
        }
        signaler(e.sort() + " : le serveur n'a pas envoyé la valeur de « " + jeton + " »");
        return "?";
    }

    static boolean change(final Valeur v)
    {
        // The same bonus weighs a little less on a stronger outfit: nothing that level 2 gives
        final boolean dilue = v.jeton().startsWith("effet:") && v.niveau2() < v.niveau1();
        final boolean infime = v.niveau1() > 0 && Math.abs(v.niveau2() - v.niveau1()) < GAIN_MIN * v.niveau1();
        return !dilue && !infime && !nombre(v.jeton(), v.niveau1()).equals(nombre(v.jeton(), v.niveau2()));
    }

    private static String unite(final String jeton)
    {
        final int barre = jeton.indexOf('|');
        return barre < 0 ? "" : "\u00A0" + jeton.substring(barre + 1);
    }

    /**
     * Damage, healing and the share of an effect to the nearest point from 2 up; the rest with one decimal under 10 and
     * none above, except the distances.
     */
    static String nombre(final String jeton, final double v)
    {
        final boolean points = jeton.startsWith("d:") || jeton.startsWith("h:") || jeton.startsWith("effet:");
        if (v >= (points ? 2 : 10) && !distance(jeton))
        {
            return Long.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v).replaceAll("\\.0$", "").replace('.', ',');
    }

    private static boolean distance(final String jeton)
    {
        return DISTANCES.contains(jeton.split("[:|]", 2)[0]);
    }

    static List<Gain> gains(final Entree e)
    {
        final List<Gain> gains = new ArrayList<>();
        for (final Valeur v : e.valeurs())
        {
            if (!change(v))
            {
                continue;
            }
            final String libelle = libelle(e, v.jeton());
            if (libelle == null)
            {
                signaler(e.sort() + " : pas de libellé pour « " + v.jeton() + " », qui change au niveau 2");
                continue;
            }
            final Gain gain = new Gain(libelle, nombre(v.jeton(), v.niveau1()), nombre(v.jeton(), v.niveau2()) + mesure(v.jeton()));
            // Two impacts of the same spell often have the same figure
            if (!gains.contains(gain))
            {
                gains.add(gain);
            }
        }
        return gains;
    }

    private static String mesure(final String jeton)
    {
        return switch (jeton)
        {
            case ArenaBuildsPayload.RECHARGE, ArenaBuildsPayload.INCANTATION, CANALISATION, CHARGE -> "\u00A0s";
            default -> distance(jeton) ? lireEcran("blocks").replace("%s", "").replace(' ', '\u00A0') : unite(jeton);
        };
    }

    private static String libelle(final Entree e, final String jeton)
    {
        final int barre = jeton.indexOf('|');
        final String nu = barre < 0 ? jeton : jeton.substring(0, barre);
        final int deuxPoints = nu.indexOf(':');
        for (final String cle : List.of(cle(e) + ".gain." + nu, BUILD + "gain." + (deuxPoints < 0 ? nu : nu.substring(0, deuxPoints))))
        {
            if (Language.getInstance().has(cle))
            {
                return lire(cle);
            }
        }
        return null;
    }

    /** « Recharge 10 s », « Portée 32 blocs », « Incantation 1 s »: pairs of a label and its value. */
    static List<String[]> bandeau(final Entree e, final int niveau)
    {
        final List<String[]> bandeau = new ArrayList<>();
        for (final String[] champ : new String[][] {{ArenaBuildsPayload.RECHARGE, "cooldown", "seconds"}, {ArenaBuildsPayload.PORTEE, "range", "blocks"},
          {ArenaBuildsPayload.INCANTATION, "cast", "seconds"}, {CANALISATION, "channel", "seconds"}, {CHARGE, "charge", "seconds"}})
        {
            for (final Valeur v : e.valeurs())
            {
                if (!v.jeton().equals(champ[0]))
                {
                    continue;
                }
                final double valeur = v.a(niveau);
                final boolean recharge = champ[0].equals(ArenaBuildsPayload.RECHARGE);
                if (recharge && e.genre() != Genre.SORT && valeur < RECHARGE_MIN)
                {
                    continue;
                }
                // A spell without a cooldown is told so: it is the one to repeat. No range and no cast are no information
                if (valeur > 0)
                {
                    bandeau.add(new String[] {lireEcran(champ[1]), lireEcran(champ[2]).replace("%s", nombre(champ[0], valeur))});
                }
                else if (recharge)
                {
                    bandeau.add(new String[] {lireEcran(champ[1]), lireEcran("none")});
                }
            }
        }
        return bandeau;
    }

    private static String lireEcran(final String cle)
    {
        return lire("interregne.arena.builds." + cle);
    }

    private static void signaler(final String quoi)
    {
        if (SIGNALES.add(quoi))
        {
            InterregneMod.LOGGER.warn("[builds] {}", quoi);
        }
    }
}
