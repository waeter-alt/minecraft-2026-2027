package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.function.Consumer;

/**
 * Client side, without any client class: puts the pieces of a {@link FoulePayload} sending back together and hands the
 * result to whoever listens (the clients' crowd). A piece of an older sending is dropped.
 */
public final class FouleReception
{
    /** Called with each complete sending ({@link FoulePayload.Donnees#VIDES} for "no crowd here"). */
    public static Consumer<FoulePayload.Donnees> ecouteur = donnees -> {
    };

    /** Called when only the zones changed (a vendor moved by the NPC editor); the ways stay. */
    public static Consumer<FouleZones> ecouteurZones = zones -> {
    };

    private static int envoi = -1;
    @Nullable
    private static byte[][] morceaux;
    private static int recus;
    private static FoulePayload.Donnees derniere = FoulePayload.Donnees.VIDES;

    private FouleReception()
    {
    }

    public static synchronized void recevoir(final FoulePayload p)
    {
        if (p.morceaux() == 0)
        {
            livrer(FoulePayload.Donnees.VIDES);
            envoi = p.envoi();
            morceaux = null;
            return;
        }
        if (p.envoi() != envoi || morceaux == null || morceaux.length != p.morceaux())
        {
            envoi = p.envoi();
            morceaux = new byte[p.morceaux()][];
            recus = 0;
        }
        if (p.morceau() < 0 || p.morceau() >= morceaux.length || morceaux[p.morceau()] != null)
        {
            return;
        }
        morceaux[p.morceau()] = p.octets();
        if (++recus < morceaux.length)
        {
            return;
        }
        final ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (final byte[] m : morceaux)
        {
            all.writeBytes(m);
        }
        morceaux = null;
        try
        {
            livrer(FoulePayload.Donnees.lire(all.toByteArray()));
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.warn("Foule de la cité illisible, ignorée", e);
        }
    }

    /** New zones for the ways already received; nothing to do when there are none. */
    public static synchronized void recevoirZones(final FouleZones zones)
    {
        if (derniere.graphe().voies().isEmpty())
        {
            return;
        }
        derniere = new FoulePayload.Donnees(derniere.graphe(), zones);
        ecouteurZones.accept(zones);
    }

    private static void livrer(final FoulePayload.Donnees donnees)
    {
        derniere = donnees;
        ecouteur.accept(donnees);
    }

    /** The last complete sending, for a listener plugged in after it came. */
    public static synchronized FoulePayload.Donnees derniere()
    {
        return derniere;
    }

    /** Forgets everything (logout, another world). */
    public static synchronized void vider()
    {
        envoi = -1;
        morceaux = null;
        recus = 0;
        derniere = FoulePayload.Donnees.VIDES;
    }
}
