package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The style the player chose, kept per world or server ({@link StyleChoix} holds the rules). Without a choice of his own,
 * a member of a town gets his town's style; a player without either sees the gallery first ({@link #doitChoisir}).
 * <p>
 * Structurize draws its selection at random at each start and may load its packs again later: {@link #appliquer} puts the
 * right one back, from {@link StylePacks#ensureOfferedSelection}, which runs before the catalogue, the gallery and the
 * build mode read the selection.
 */
public final class ChoixStyle
{
    private static final String FICHIER = "interregne-styles.txt";

    private ChoixStyle()
    {
    }

    /**
     * The pack the player chose for this world or server, or null.
     */
    @Nullable
    public static String choisi()
    {
        final String cle = cle();
        return cle == null ? null : lire().get(cle);
    }

    /**
     * The player picks this style: remembered for this world, and selected at once.
     */
    public static void choisir(final StructurePackMeta pack)
    {
        final String cle = cle();
        if (cle != null)
        {
            final Map<String, String> choix = lire();
            choix.put(cle, pack.getName());
            try
            {
                Files.writeString(fichier(), StyleChoix.ecrire(choix), StandardCharsets.UTF_8);
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("Style choisi non enregistré ({}) : il sera redemandé au prochain lancement", e.toString());
            }
        }
        StructurePacks.switchSelectedPack(pack);
    }

    /**
     * Whether the gallery must come before the catalogue: no choice here, no town.
     */
    public static boolean doitChoisir()
    {
        return StyleChoix.doitChoisir(choisi(), VilleJoueur.aUneVille());
    }

    /**
     * Selects the style the player must see (his choice, else his town's), when the packs know it.
     */
    public static void appliquer()
    {
        final StructurePackMeta selectionne = StructurePacks.getSelectedPack();
        final List<String> offerts = StructurePacks.getPackMetas().stream().filter(StylePacks::isOffered).map(StructurePackMeta::getName).toList();
        final String pack = StyleChoix.aAppliquer(choisi(), VilleJoueur.style(), selectionne == null ? null : selectionne.getName(), offerts);
        if (pack != null)
        {
            StructurePacks.switchSelectedPack(pack);
        }
    }

    /**
     * The pack the founding window sends: the one chosen, else the selected one.
     */
    @Nullable
    public static String packDeFondation()
    {
        appliquer();
        final String choisi = choisi();
        if (choisi != null && StructurePacks.hasPack(choisi))
        {
            return choisi;
        }
        final StructurePackMeta selectionne = StructurePacks.getSelectedPack();
        return selectionne == null ? null : selectionne.getName();
    }

    @Nullable
    private static String cle()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        String solo = null;
        final IntegratedServer server = minecraft.getSingleplayerServer();
        if (server != null)
        {
            final Path racine = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            solo = racine.getFileName() == null ? null : racine.getFileName().toString();
        }
        final String adresse = minecraft.getCurrentServer() == null ? null : minecraft.getCurrentServer().ip;
        return StyleChoix.cle(solo, server == null ? adresse : null);
    }

    private static Path fichier()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(FICHIER);
    }

    private static Map<String, String> lire()
    {
        try
        {
            final Path fichier = fichier();
            return StyleChoix.lire(Files.exists(fichier) ? Files.readString(fichier, StandardCharsets.UTF_8) : "");
        }
        catch (final Exception e)
        {
            return StyleChoix.lire("");
        }
    }
}
