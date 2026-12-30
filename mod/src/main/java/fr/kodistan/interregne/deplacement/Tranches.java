package fr.kodistan.interregne.deplacement;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.fml.util.thread.SidedThreadGroups;

import java.lang.reflect.Field;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Un long calcul découpé en morceaux de quelques millisecondes, un par tick, sans le réécrire (conception sans arrêt, § 2). Il a son
 * propre fil, mais un seul des deux tourne à la fois : {@link #avancer} lui passe la main et attend, {@link #souffler} la rend.
 * Il peut donc lire le monde comme le fil du serveur, et ne doit rien y laisser à moitié fait en soufflant.
 */
public final class Tranches<T>
{
    private static final ThreadLocal<Tranches<?>> ICI = new ThreadLocal<>();
    private static final Field FIL_MONDE = ObfuscationReflectionHelper.findField(Level.class, "thread");
    private static final Field FIL_CHUNKS = ObfuscationReflectionHelper.findField(ServerChunkCache.class, "mainThread");
    private static final Field FIL_SERVEUR = ObfuscationReflectionHelper.findField(MinecraftServer.class, "serverThread");

    /** Le calcul n'intéresse plus personne : il se déroule jusqu'au bout sans rien attraper. */
    private static final class Abandon extends Error
    {
        Abandon()
        {
            super("calcul abandonné", null, false, false);
        }
    }

    private final MinecraftServer server;
    private final Thread fil;
    private final Semaphore aller = new Semaphore(0);
    private final Semaphore retour = new Semaphore(0);
    private long limite;
    private boolean abandonne;
    private boolean fini;
    private T resultat;
    private Throwable echec;

    public Tranches(final MinecraftServer server, final Supplier<T> calcul)
    {
        this.server = server;
        // MineColonies reconnaît le fil du serveur à son nom
        fil = new Thread(SidedThreadGroups.SERVER, () -> {
            aller.acquireUninterruptibly();
            ICI.set(this);
            try
            {
                if (!abandonne)
                {
                    resultat = calcul.get();
                }
            }
            catch (final Throwable e)
            {
                echec = e;
            }
            finally
            {
                fini = true;
                retour.release();
            }
        }, "Server thread (déplacement)");
        fil.setDaemon(true);
        // Le serveur l'attend : à une priorité plus basse que la sienne, une machine chargée ferait attendre tout le monde
        fil.setPriority(server.getRunningThread().getPriority());
        fil.start();
    }

    /** À appeler dans les longues boucles ; sans effet hors d'un calcul découpé. */
    public static void souffler()
    {
        final Tranches<?> ici = ICI.get();
        if (ici == null || System.nanoTime() < ici.limite)
        {
            return;
        }
        ici.retour.release();
        ici.aller.acquireUninterruptibly();
        if (ici.abandonne)
        {
            throw new Abandon();
        }
    }

    /** Laisse le calcul avancer. @return vrai s'il est fini */
    public boolean avancer(final long budgetNs)
    {
        if (fini)
        {
            return true;
        }
        limite = System.nanoTime() + budgetNs;
        final Thread serveur = Thread.currentThread();
        donner(fil);
        try
        {
            aller.release();
            retour.acquireUninterruptibly();
        }
        finally
        {
            donner(serveur);
        }
        return fini;
    }

    /** @throws RuntimeException ce que le calcul a levé */
    public T resultat()
    {
        if (!fini)
        {
            throw new IllegalStateException("calcul en cours");
        }
        if (echec instanceof RuntimeException e)
        {
            throw e;
        }
        if (echec != null)
        {
            throw new IllegalStateException(echec);
        }
        return resultat;
    }

    public void abandonner()
    {
        abandonne = true;
        avancer(Long.MAX_VALUE / 4);
    }

    /** Minecraft refuse de lire le monde depuis un autre fil que le sien. */
    private void donner(final Thread a)
    {
        try
        {
            FIL_SERVEUR.set(server, a);
            for (final ServerLevel level : server.getAllLevels())
            {
                FIL_MONDE.set(level, a);
                FIL_CHUNKS.set(level.getChunkSource(), a);
            }
        }
        catch (final IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
