package fr.kodistan.interregne.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The money is always called « couronnes »: « or » is kept for the ore, the ingots and what is made of the metal (playtest:
 * « Ramasse l'or dans ta mine » read as gold ore). A new text about the real metal goes into {@link #METAL} or {@link #PERMIS}.
 */
class OrEtCouronnesTest
{
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** « l'or », « ton or », or « Or » opening a text or a clause; not the conjunction « Or, », nor the English « or ». */
    private static final Pattern OR = Pattern.compile(
      "(?:(?<!\\p{L})(?:[ld]['’]|(?:en|mon|ton|son|notre|votre|leur|cet|quel|assez|sans) )|(?:^|[\\n:—·.!?(«]) *)or(?![\\p{L}\\p{N}_,:/-])", FLAGS);
    private static final Pattern GOLD = Pattern.compile("\\bgold\\b", FLAGS);

    /** The metal, whatever the text. */
    private static final Pattern METAL = Pattern.compile("(?:minerais?|lingots?|pépites?|blocs?|pommes?|carottes?|armures?|piédestal|épées?|outils?) (?:d['’]|en )or(?!\\p{L})", FLAGS);
    /** The metal or the colour again, word for word. */
    private static final List<String> PERMIS = List.of(
      // The ore, in the Mine's help
      "L'or, la redstone et le diamant sont en profondeur.",
      // The colour of a legendary item's frame
      "et l'or, légendaire",
      // Blocks of the city, made of gold
      "Cible de tir d'or", "Pièce d'or géante", "Gold Shooting Target", "Giant Gold Coin",
      // MineColonies' spies are paid in gold ingots
      "ils exigent de l'or en guise de paiement. Mets l'or dans l'inventaire de la caserne");
    /** Whole strings of the code: a file, its text. */
    private static final List<String> PERMIS_DU_CODE = List.of(
      // The ore to look for, the golden target, the id of an objective
      "mines/OreTarget.java : Or", "cite/jeux/ArcheryGame.java : OR", "tutorial/Parcours.java : or");
    /** Test tools, whose texts go to a report, and the comments of the configuration file, in English. */
    private static final List<String> HORS_JEU = List.of("dev/", "client/dev/", "Config.java");
    /** The server's log, never a player's text. */
    private static final Pattern JOURNAL = Pattern.compile("LOGGER\\s*\\.\\s*\\w+\\s*\\(\\s*$");

    /** Comments first, so that a quote inside one opens no string. */
    private static final Pattern JAVA = Pattern.compile("//[^\\n]*|/\\*.*?\\*/|'(?:\\\\.|[^'\\\\\\n])+'|\"\"\"(.*?)\"\"\"|\"((?:\\\\.|[^\"\\\\\\n])*)\"", Pattern.DOTALL);

    @Test
    void leCodeNAppellePasLaMonnaieOr() throws IOException
    {
        final Path racine = module().resolve("src/main/java/fr/kodistan/interregne");
        final List<String> fautes = new ArrayList<>();
        int lus = 0;
        for (final Path fichier : fichiers(racine))
        {
            final String nom = racine.relativize(fichier).toString().replace('\\', '/');
            if (!nom.endsWith(".java") || HORS_JEU.stream().anyMatch(nom::startsWith))
            {
                continue;
            }
            lus++;
            final String source = Files.readString(fichier, StandardCharsets.UTF_8);
            final Matcher m = JAVA.matcher(source);
            while (m.find())
            {
                final String brut = m.group(1) != null ? m.group(1) : m.group(2);
                if (brut != null && fautif(brut) && !PERMIS_DU_CODE.contains(nom + " : " + brut)
                      && !JOURNAL.matcher(source.substring(Math.max(0, m.start() - 60), m.start())).find())
                {
                    fautes.add(nom + " : " + brut);
                }
            }
        }
        assertTrue(lus > 500, "sources introuvables : " + lus);
        assertEquals(List.of(), fautes);
    }

    @Test
    void nosFichiersNonPlus() throws IOException
    {
        final Path racine = module().resolve("src/main/resources");
        final List<String> fautes = new ArrayList<>();
        int lus = 0;
        for (final Path fichier : fichiers(racine))
        {
            final String nom = racine.relativize(fichier).toString().replace('\\', '/');
            final boolean anglais = nom.equals("assets/interregne/lang/en_us.json");
            // What a player reads: the languages, our names and descriptions, the people of the city, its shops
            final boolean lu = anglais || nom.endsWith("/lang/fr_fr.json") || nom.matches("assets/interregne/[^/]+\\.json")
              || nom.equals("interregne/cite_imperiale/dialogues.json") || nom.matches("data/interregne/cite_(shops|services)/.*\\.json");
            if (!lu && !nom.endsWith(".mcfunction"))
            {
                continue;
            }
            lus++;
            final String contenu = Files.readString(fichier, StandardCharsets.UTF_8);
            final List<String> textes = new ArrayList<>();
            if (lu)
            {
                textes(JsonParser.parseString(contenu), textes);
            }
            else
            {
                contenu.lines().filter(l -> !l.startsWith("#")).forEach(textes::add);
            }
            for (final String texte : textes)
            {
                if (anglais ? GOLD.matcher(sansLeMetal(texte)).find() : fautif(texte))
                {
                    fautes.add(nom + " : " + texte);
                }
            }
        }
        assertTrue(lus > 10, "ressources introuvables : " + lus);
        assertEquals(List.of(), fautes);
    }

    @Test
    void laMonnaieEstReconnueEtLeMetalLaisse()
    {
        for (final String faux : List.of("Ramasse l'or de ta mine.", "Pas assez d'or", "Or porté", "OR DANS LA MINE", "Approche-toi pour ramasser son or.",
          "Sans ville.\\nOr : ", " — or de la mine pillé : ", "§6Ton or", "L\\u0027or sur toi", "Tout l’or resté dedans"))
        {
            assertTrue(fautif(faux), faux);
        }
        for (final String juste : List.of("Ramasse les couronnes de ta mine.", "Pomme d'or enchantée", "8 lingots d'or", "Minerai d'or", "Armure en or", "Pierre noire et or",
          "Fer au niveau 2, or au 3", "Or, la ville dort.", "Son ordre", "Trésor : 12", "d'origine", "loaded or generated", "interregne:cible_tir_or", "Bordure dorée"))
        {
            assertFalse(fautif(juste), juste);
        }
    }

    private static boolean fautif(final String brut)
    {
        return OR.matcher(sansLeMetal(lisible(brut))).find();
    }

    private static String sansLeMetal(final String texte)
    {
        String reste = texte;
        for (final String permis : PERMIS)
        {
            reste = reste.replace(permis, "");
        }
        return METAL.matcher(reste).replaceAll("");
    }

    /** As the player sees it: escapes read, colour codes out. */
    private static String lisible(final String brut)
    {
        return Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(brut).replaceAll(m -> Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))))
          .replace("\\n", "\n").replaceAll("§.", "").replace('\u00A0', ' ');
    }

    private static void textes(final JsonElement element, final List<String> out)
    {
        if (element.isJsonObject())
        {
            // « _comment » and « _doc »: for us
            element.getAsJsonObject().entrySet().stream().filter(e -> !e.getKey().startsWith("_")).forEach(e -> textes(e.getValue(), out));
        }
        else if (element.isJsonArray())
        {
            element.getAsJsonArray().forEach(e -> textes(e, out));
        }
        else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString())
        {
            out.add(element.getAsString());
        }
    }

    private static List<Path> fichiers(final Path racine) throws IOException
    {
        assertTrue(Files.isDirectory(racine), "dossier absent : " + racine);
        try (Stream<Path> walk = Files.walk(racine))
        {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    /** The tests run from build/: the sources are next to that folder. */
    private static Path module()
    {
        File build = new File(URLDecoder.decode(OrEtCouronnesTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return build.getParentFile().toPath();
    }
}
