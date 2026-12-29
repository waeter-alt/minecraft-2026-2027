package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.core.colony.Colony;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Les journaux dont il ne reste qu'à attendre l'enregistrement de la ville et des données du mod, et la fin, au démarrage, de ceux
 * qu'une coupure a interrompus (conception sans arrêt, § 7).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RetraitJournal
{
    /** Relire la ville coûte au fil du disque, pas au serveur ; l'enregistrement automatique ne passe que toutes les 5 min. */
    private static final long PERIODE_MS = 15_000;

    private static final List<Journal.Contenu> ATTENTE = new ArrayList<>();
    @Nullable
    private static Journal.Reprise reprise;
    @Nullable
    private static CompletableFuture<List<Journal.Contenu>> relecture;
    private static long prochaine;

    private RetraitJournal()
    {
    }

    static void attendre(final Journal.Contenu court)
    {
        ATTENTE.add(court);
    }

    /** Pour les tests. */
    public static int enAttente()
    {
        return ATTENTE.size();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerAboutToStart(final ServerAboutToStartEvent event)
    {
        ATTENTE.clear();
        relecture = null;
        reprise = Journal.auDemarrage(racine(event.getServer()));
    }

    /** Avant tout tick et avant les autres écouteurs, qui liraient la ville à l'ancienne place. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerStarted(final ServerStartedEvent event)
    {
        if (reprise != null)
        {
            finir(event.getServer(), reprise);
            reprise = null;
        }
    }

    static void finir(final MinecraftServer server, final Journal.Reprise reprise)
    {
        final Path monde = racine(server);
        final DeplacementsData donnees = DeplacementsData.get(server);
        for (final Journal.Contenu c : reprise.courts())
        {
            final ServerLevel level = server.getLevel(c.dimension());
            final Colony ville = level == null ? null : (Colony) IColonyManager.getInstance().getColonyByWorld(c.ville(), level);
            if (ville != null)
            {
                if (reprise.villes().get(c.numero()) < c.numero())
                {
                    RemappageColonie.appliquer(ville, c.transformation());
                }
                for (final RemappageMod.Fichier f : RemappageMod.Fichier.values())
                {
                    if (reprise.marques().getOrDefault(Journal.donnees(monde, f.dimension(c.dimension()), f.nom), 0) < c.numero())
                    {
                        f.appliquer(level, ville, c.transformation(), c.huttes());
                    }
                }
                RemappageMod.salir(level);
            }
            donnees.refaire(c);
            ATTENTE.add(c);
        }
        donnees.reprendre(reprise.annules(), reprise.plusHaut());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        ATTENTE.clear();
        relecture = null;
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (relecture != null)
        {
            if (relecture.isDone())
            {
                ATTENTE.removeAll(relecture.join());
                relecture = null;
                prochaine = Util.getMillis() + PERIODE_MS;
            }
            return;
        }
        if (!ATTENTE.isEmpty() && Util.getMillis() >= prochaine)
        {
            final Path monde = racine(event.getServer());
            final List<Journal.Contenu> tous = List.copyOf(ATTENTE);
            final CompletableFuture<List<Journal.Contenu>> finis = new CompletableFuture<>();
            relecture = finis;
            // Dans la file des écritures : Windows refuse de remplacer un fichier qu'on est en train de lire, et il resterait ancien
            IOUtilities.withIOWorker(() -> {
                try
                {
                    finis.complete(conclure(monde, tous));
                }
                catch (final Throwable e)
                {
                    // Une erreur qui sortirait d'ici bloquerait toutes les écritures suivantes
                    InterregneMod.LOGGER.error("Journaux de déplacement gardés", e);
                    finis.complete(List.of());
                }
            });
        }
    }

    /** @return ceux qui n'ont plus rien à attendre */
    static List<Journal.Contenu> conclure(final Path monde, final List<Journal.Contenu> tous)
    {
        final List<Journal.Contenu> finis = new ArrayList<>();
        for (final Journal.Contenu c : tous)
        {
            try
            {
                if (!Journal.conclure(monde, c))
                {
                    break;
                }
                finis.add(c);
            }
            catch (final IOException | RuntimeException e)
            {
                // Un fichier en cours de remplacement : la prochaine fois
                InterregneMod.LOGGER.warn("Déplacement {} : journal gardé, un fichier ne se relit pas ({})", c.numero(), e.toString());
                break;
            }
        }
        return finis;
    }

    /** Pour les scénarios : sans attendre le prochain passage, sur ce fil. */
    public static void conclureMaintenant(final MinecraftServer server)
    {
        ATTENTE.removeAll(conclure(racine(server), List.copyOf(ATTENTE)));
    }

    private static Path racine(final MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).normalize();
    }
}
