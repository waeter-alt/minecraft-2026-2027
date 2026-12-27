package fr.kodistan.interregne.client.build;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Annuler / rétablir ce qui n'est pas encore validé dans une vue aérienne. {@code T} est un état complet et immuable de la vue,
 * avec un {@code equals} de valeur (un record). La vue garde elle-même l'état présent et le donne à chaque appel.
 */
public final class Historique<T>
{
    /** Au-delà, le plus ancien état est oublié. */
    public static final int MAX = 50;

    private final Deque<T> passes = new ArrayDeque<>();
    private final Deque<T> annules = new ArrayDeque<>();

    /** À appeler juste avant un geste, avec l'état qu'il va changer. Ce qui était annulé ne peut plus être rétabli. */
    public void noter(final T avant)
    {
        annules.clear();
        empiler(avant);
    }

    /** L'état à remettre à la place de {@code present}, ou null s'il n'y a rien à annuler. */
    @Nullable
    public T annuler(final T present)
    {
        // Un geste noté qui n'a rien changé (glissé revenu à sa place) ne doit pas coûter un Ctrl+Z sans effet
        while (!passes.isEmpty() && passes.peek().equals(present))
        {
            passes.pop();
        }
        if (passes.isEmpty())
        {
            return null;
        }
        annules.push(present);
        return passes.pop();
    }

    /** Ce que ferait {@link #annuler}, sans le faire. */
    public boolean annulable(final T present)
    {
        return passes.stream().anyMatch(etat -> !etat.equals(present));
    }

    public boolean retablissable()
    {
        return !annules.isEmpty();
    }

    /** L'état à remettre à la place de {@code present}, ou null s'il n'y a rien à rétablir. */
    @Nullable
    public T retablir(final T present)
    {
        if (annules.isEmpty())
        {
            return null;
        }
        empiler(present);
        return annules.pop();
    }

    /** À la validation, à l'ouverture et à la fermeture : Ctrl+Z ne revient jamais sur ce qui est parti au serveur. */
    public void vider()
    {
        passes.clear();
        annules.clear();
    }

    private void empiler(final T etat)
    {
        passes.push(etat);
        if (passes.size() > MAX)
        {
            passes.removeLast();
        }
    }
}
