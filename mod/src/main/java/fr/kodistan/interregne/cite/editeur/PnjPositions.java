package fr.kodistan.interregne.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.editeur.PnjEcarts.Ecart;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the NPC editor put each NPC of the city, by marker key: an offset from the marker's spot and a yaw.
 * <p>
 * Read when the city is generated ({@link fr.kodistan.interregne.cite.CiteSpawns#apply}), from three sources merged key by
 * key, the later winning: the file shipped in the jar (the repository's, shared through git), the server's own file
 * {@code <game folder>/interregne/cite-pnj-positions.json}, and this world's data. An edit is written to the world and to the
 * server's file, and in dev (system property {@code interregne.depot}, set by build.gradle) straight into the repository's
 * shipped file, so a city regenerated in another world keeps it. See mod/docs/editeur-pnj.md.
 */
public final class PnjPositions extends SavedData
{
    private static final String NAME = "interregne_cite_pnj_positions";
    public static final String LIVRE = "/interregne/cite_imperiale/pnj-positions.json";
    private static final String DEPOT_RELATIF = "src/main/resources/interregne/cite_imperiale/pnj-positions.json";
    private static final String NOTE = "Écarts des PNJ de la cité posés par l'éditeur de PNJ (touche F7), par clé de marqueur. Écrit par le jeu en dev : voir mod/docs/editeur-pnj.md";

    /**
     * Posted on the game bus after every save, reset or undo of the editor: whoever keeps something computed from the NPCs'
     * places (the crowd's safety zones) recomputes it.
     */
    public static final class Changed extends Event
    {
        private final ServerLevel level;
        private final String key;

        public Changed(final ServerLevel level, final String key)
        {
            this.level = level;
            this.key = key;
        }

        public ServerLevel level()
        {
            return level;
        }

        public String key()
        {
            return key;
        }
    }

    private final Map<String, Ecart> ecarts = new LinkedHashMap<>();

    // Tests point the three sources elsewhere, so a GameTest never writes into the repository nor the run folder
    @Nullable
    private static Path serveurOverride;
    @Nullable
    private static Path depotOverride;
    private static boolean depotCoupe;
    @Nullable
    private static Map<String, Ecart> livreOverride;

    @Nullable
    private static Map<String, Ecart> livre;
    @Nullable
    private static Map<String, Ecart> serveurCache;
    private static long serveurDate = Long.MIN_VALUE;

    public static PnjPositions get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(PnjPositions::new, PnjPositions::load, null), NAME);
    }

    /**
     * The offset the editor left for this key, all three sources merged; null when there is none, or when it was withdrawn.
     */
    @Nullable
    public static Ecart lookup(final MinecraftServer server, final String key)
    {
        final Ecart found = merged(server).get(key);
        return found == null || found.origine() ? null : found;
    }

    public static Map<String, Ecart> merged(final MinecraftServer server)
    {
        return PnjEcarts.fusion(List.of(livre(), serveur(), get(server).ecarts));
    }

    @Nullable
    public Ecart own(final String key)
    {
        return ecarts.get(key);
    }

    /**
     * Records an edit (or, with {@link Ecart#ORIGINE}, its withdrawal) in the world and in the files.
     */
    public void put(final String key, final Ecart ecart)
    {
        ecarts.put(key, ecart);
        setDirty();
        ecrireFichier(fichierServeur(), key, ecart, true);
        final Path depot = fichierDepot();
        if (depot != null)
        {
            // The shipped file is the base layer: a withdrawal there is just the line gone
            ecrireFichier(depot, key, ecart.origine() ? null : ecart, false);
        }
    }

    private static Map<String, Ecart> livre()
    {
        if (livreOverride != null)
        {
            return livreOverride;
        }
        if (livre == null)
        {
            try (InputStream in = PnjPositions.class.getResourceAsStream(LIVRE))
            {
                livre = in == null ? Map.of() : PnjEcarts.lire(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.warn("Éditeur de PNJ : fichier livré illisible ({})", e.toString());
                livre = Map.of();
            }
        }
        return livre;
    }

    private static Map<String, Ecart> serveur()
    {
        final Path file = fichierServeur();
        try
        {
            final long date = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : -1;
            if (serveurCache == null || date != serveurDate)
            {
                serveurCache = date < 0 ? Map.of() : PnjEcarts.lire(Files.readString(file, StandardCharsets.UTF_8));
                serveurDate = date;
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("Éditeur de PNJ : {} illisible ({})", file, e.toString());
            serveurCache = Map.of();
        }
        return serveurCache;
    }

    public static Path fichierServeur()
    {
        return serveurOverride != null ? serveurOverride : FMLPaths.GAMEDIR.get().resolve("interregne").resolve("cite-pnj-positions.json");
    }

    /**
     * The repository's shipped file, only in dev (a run started by Gradle); null in a real game.
     */
    @Nullable
    public static Path fichierDepot()
    {
        if (depotCoupe)
        {
            return depotOverride;
        }
        final String depot = System.getProperty("interregne.depot");
        return depot == null || depot.isBlank() ? null : Path.of(depot).resolve(DEPOT_RELATIF);
    }

    private static void ecrireFichier(final Path file, final String key, @Nullable final Ecart ecart, final boolean serveur)
    {
        try
        {
            final Map<String, Ecart> content = new LinkedHashMap<>(Files.exists(file) ? PnjEcarts.lire(Files.readString(file, StandardCharsets.UTF_8)) : Map.of());
            if (ecart == null)
            {
                content.remove(key);
            }
            else
            {
                content.put(key, ecart);
            }
            if (file.getParent() != null)
            {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, PnjEcarts.ecrire(content, NOTE), StandardCharsets.UTF_8);
            if (serveur)
            {
                serveurCache = null;
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("Éditeur de PNJ : impossible d'écrire {} ({})", file, e.toString());
        }
    }

    /**
     * For tests: the server and repository files elsewhere, the shipped file replaced; {@link #restaurer()} undoes it.
     */
    public static void rediriger(final Path serveur, @Nullable final Path depot, final Map<String, Ecart> livreFactice)
    {
        serveurOverride = serveur;
        depotOverride = depot;
        depotCoupe = true;
        livreOverride = livreFactice;
        serveurCache = null;
    }

    public static void restaurer()
    {
        serveurOverride = null;
        depotOverride = null;
        depotCoupe = false;
        livreOverride = null;
        serveurCache = null;
    }

    /**
     * For tests: forgets this world's edits, as in a fresh world.
     */
    public void oublier()
    {
        ecarts.clear();
        setDirty();
    }

    private static PnjPositions load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final PnjPositions positions = new PnjPositions();
        for (final String key : tag.getAllKeys())
        {
            final CompoundTag e = tag.getCompound(key);
            positions.ecarts.put(key, e.getBoolean("origine") ? Ecart.ORIGINE
              : Ecart.of(e.getDouble("dx"), e.getDouble("dy"), e.getDouble("dz"), e.getFloat("lacet")));
        }
        return positions;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        ecarts.forEach((key, e) -> {
            final CompoundTag t = new CompoundTag();
            if (e.origine())
            {
                t.putBoolean("origine", true);
            }
            else
            {
                t.putDouble("dx", e.dx());
                t.putDouble("dy", e.dy());
                t.putDouble("dz", e.dz());
                t.putFloat("lacet", e.lacet());
            }
            tag.put(key, t);
        });
        return tag;
    }
}
