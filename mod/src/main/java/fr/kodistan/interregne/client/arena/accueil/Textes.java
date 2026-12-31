package fr.kodistan.interregne.client.arena.accueil;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;

/** What the welcome says in each arena, and when its loops ring. */
final class Textes
{
    private Textes()
    {
    }

    /** The page's sentence. An objective without a circle keeps the first half and says its own rule. */
    static String phrase(final int plan, final String type, final String id)
    {
        return switch (plan)
        {
            case Plans.DUEL -> "Ta ville gagne de l'Influence à chaque fois.";
            case Plans.OBJECTIF -> "Il change à chaque arène. " + switch (type)
            {
                case ArenaObjectives.CARRIER -> id.equals("flamme") ? "Garde la Flamme !" : "Garde la Relique !";
                case ArenaObjectives.DOOR -> "Passe la porte en premier !";
                default -> "Reste dans son cercle !";
            };
            case Plans.SOCLE -> "Marche sur un socle : il te soigne ou te renforce.";
            case Plans.DEPART -> "Tu ne perds rien en mourant : fonce !";
            default -> "";
        };
    }

    /** What the capture's panel says under the objective's name. */
    static String etat(final String type, final String id, final boolean prise)
    {
        if (prise)
        {
            return id.equals("feu_tour") || id.equals("noyau") || id.equals("coeur") ? "Capturé !" : "Capturée !";
        }
        return switch (type)
        {
            case ArenaObjectives.CARRIER -> "Garde-la";
            case ArenaObjectives.DOOR -> "Ouverte";
            default -> "Reste dans le cercle";
        };
    }

    /** Whether {@code instant} of a loop was crossed between two moments. */
    static boolean passe(final double avant, final double t, final double instant, final double boucle)
    {
        return Math.floor((t - instant) / boucle) > Math.floor((avant - instant) / boucle) && t >= instant;
    }
}
