package fr.kodistan.interregne.terrain;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * De combien de blocs la hutte d'un plan est au-dessus de son sol, chez le client comme chez le serveur.
 *
 * <p>Le repère « groundlevel » du plan le dit ; sans lui, Structurize suppose un bloc. Beaucoup de plans de MineColonies ont
 * leur hutte sur un perron et pas de repère : posés un bloc trop bas (ou cinq, pour les maisons dans les arbres), ils
 * creusaient un fossé autour d'eux. {@code interregne/ancres_sol.txt}, écrit par {@code tools/ancres_sol.py}, donne leur
 * vraie hauteur, une seule par bâtiment pour que l'améliorer ne déplace pas son sol.
 */
public final class AncreSol
{
    private static final String FICHIER = "/interregne/ancres_sol.txt";
    private static final Map<String, Integer> CORRIGEES = lire();

    private AncreSol()
    {
    }

    public static int decalage(final Blueprint plan)
    {
        final String cle = cle(plan.getPackName(), plan.getFilePath(), plan.getFileName());
        final Integer corrige = cle == null ? null : CORRIGEES.get(cle);
        return corrige != null ? corrige : BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
    }

    /** {@code Medieval Spruce|fundamentals/townhall} : le style, le dossier du plan, son nom sans le niveau. */
    @Nullable
    static String cle(@Nullable final String style, @Nullable final Path dossier, @Nullable final String nom)
    {
        if (style == null || dossier == null || dossier.getFileName() == null || nom == null)
        {
            return null;
        }
        return style + "|" + dossier.getFileName().toString().replace("/", "") + "/" + nom.replaceFirst("\\.blueprint$", "").replaceFirst("[1-5]$", "");
    }

    static Map<String, Integer> lire()
    {
        final Map<String, Integer> lues = new HashMap<>();
        try (InputStream in = AncreSol.class.getResourceAsStream(FICHIER))
        {
            if (in == null)
            {
                throw new IOException("absent du jar");
            }
            final BufferedReader lignes = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String ligne = lignes.readLine(); ligne != null; ligne = lignes.readLine())
            {
                final int tab = ligne.indexOf('\t');
                if (tab > 0)
                {
                    lues.put(ligne.substring(0, tab), Integer.parseInt(ligne.substring(tab + 1).trim()));
                }
            }
        }
        catch (final IOException e)
        {
            LogUtils.getLogger().error("Hauteurs de sol des plans illisibles ({}) : des bâtiments creuseront un fossé autour d'eux", FICHIER, e);
        }
        return lues;
    }
}
