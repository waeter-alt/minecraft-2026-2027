package fr.kodistan.interregne.client.dev;

import java.util.function.Supplier;

/**
 * What the referee's journal of {@link JoueurDirect} writes as « étape du tuto ». The tutorial plugs its own description
 * in ({@link #brancher}); this class knows nothing of the tutorial's classes, so a rewritten tutorial only has to call
 * {@code brancher} again. Null or nothing plugged in: the journal says « ? ».
 */
public final class ArbitreTuto
{
    private static volatile Supplier<String> source = () -> null;

    private ArbitreTuto()
    {
    }

    public static void brancher(final Supplier<String> description)
    {
        source = description;
    }

    static String etape()
    {
        try
        {
            final String etape = source.get();
            return etape == null ? "?" : etape;
        }
        catch (final RuntimeException e)
        {
            return "? (" + e.getClass().getSimpleName() + ")";
        }
    }
}
