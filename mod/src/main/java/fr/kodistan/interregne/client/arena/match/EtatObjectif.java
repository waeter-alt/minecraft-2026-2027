package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ZoneStyle;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * What an objective asks of this player now (docs/oneshot/arenes-combat-conception.md, 8.2, « Panneau, par état »): the
 * panel's order, and the one colour shared by its frame, the circle on the ground and the marker.
 */
public enum EtatObjectif
{
    /** Between two places, or the door still closed. */
    ATTENTE(ZoneStyle.State.WAITING, false),
    /** The Flame does not exist before the first blackout. */
    PREMIERE_PANNE(ZoneStyle.State.WAITING, false),
    /** The event running, or about to, kills whoever stands there: nothing sends anyone to it. */
    MENACE(ZoneStyle.State.WAITING, false),
    LIBRE(ZoneStyle.State.FREE, false),
    PORTE_OUVERTE(ZoneStyle.State.FREE, false),
    PRENDS(ZoneStyle.State.MINE, true),
    /** Alone in the circle while the bar is still the enemy's: it empties. */
    REPRENDS(ZoneStyle.State.MINE, true),
    AIDE(ZoneStyle.State.MINE, true),
    PORTEUR_MOI(ZoneStyle.State.MINE, true),
    PORTEUR_ALLIE(ZoneStyle.State.MINE, true),
    ENNEMI(ZoneStyle.State.ENEMY, true),
    PORTEUR_ENNEMI(ZoneStyle.State.ENEMY, true),
    CONTESTE_DEDANS(ZoneStyle.State.CONTESTED, true),
    CONTESTE_DEHORS(ZoneStyle.State.CONTESTED, false);

    private static final String CLE = "interregne.arena.match.";

    private final ZoneStyle.State style;
    private final boolean barre;

    EtatObjectif(final ZoneStyle.State style, final boolean barre)
    {
        this.style = style;
        this.barre = barre;
    }

    public ZoneStyle.State style()
    {
        return style;
    }

    public int couleur()
    {
        return 0xFF000000 | style.rgb();
    }

    /** Whether the panel shows a bar. */
    public boolean barre()
    {
        return barre;
    }

    public boolean gris()
    {
        return style == ZoneStyle.State.WAITING;
    }

    /**
     * @param type       the objective's type ({@link ArenaObjectives#ZONE}, {@code CARRIER}, {@code DOOR})
     * @param attente    not open yet
     * @param conteste   two sides in the circle
     * @param tenu       someone holds the bar, or carries it
     * @param aMoi       that one is of this player's side
     * @param dedans     this player stands in the circle
     * @param camps      how many sides stand in it, -1 when the server did not say
     * @param campDedans this player's side is one of them
     * @param porteurMoi this player carries it
     * @param menace     the event running, or about to, makes its place deadly
     */
    public record Situation(String type, boolean attente, boolean conteste, boolean tenu, boolean aMoi, boolean dedans, int camps,
                            boolean campDedans, boolean porteurMoi, boolean menace)
    {
    }

    public static EtatObjectif de(final Situation s)
    {
        if (s.attente())
        {
            return ATTENTE;
        }
        // Only a free one turns into a warning: whoever takes a deadly one still takes it, and the others must see it
        final EtatObjectif etat = sansMenace(s);
        return s.menace() && etat == LIBRE ? MENACE : etat;
    }

    private static EtatObjectif sansMenace(final Situation s)
    {
        if (ArenaObjectives.DOOR.equals(s.type()))
        {
            return PORTE_OUVERTE;
        }
        if (ArenaObjectives.CARRIER.equals(s.type()))
        {
            return s.porteurMoi() ? PORTEUR_MOI : !s.tenu() ? LIBRE : s.aMoi() ? PORTEUR_ALLIE : PORTEUR_ENNEMI;
        }
        if (s.conteste())
        {
            return s.dedans() ? CONTESTE_DEDANS : CONTESTE_DEHORS;
        }
        if (s.dedans())
        {
            return s.tenu() && !s.aMoi() ? REPRENDS : PRENDS;
        }
        // Outside: whoever stands in it decides; a bar left by everyone only goes down, the objective is free to take
        if (s.camps() == 0 || s.camps() < 0 && !s.tenu())
        {
            return LIBRE;
        }
        return (s.camps() < 0 ? s.aMoi() : s.campDedans()) ? AIDE : ENNEMI;
    }

    /** @param menace its place is deadly now: nobody is told to go or to stay there, whatever happens in the circle */
    public Component consigne(final String id, final boolean menace)
    {
        return menace && this != ATTENTE ? texte("menace." + id) : consigne(id);
    }

    public Component consigne(final String id)
    {
        return switch (this)
        {
            case ATTENTE, PREMIERE_PANNE -> texte("next");
            case MENACE -> texte("menace." + id);
            case LIBRE -> texte("take", nom(id));
            case PORTE_OUVERTE -> texte("door");
            case PRENDS, REPRENDS -> texte("stay");
            case AIDE -> texte("help");
            case PORTEUR_MOI -> texte("keep", nom(id));
            case PORTEUR_ALLIE -> texte("protect");
            case PORTEUR_ENNEMI -> texte("kill_carrier");
            case ENNEMI -> texte("block");
            case CONTESTE_DEDANS -> texte("chase");
            case CONTESTE_DEHORS -> texte("enter");
        };
    }

    /**
     * @param secondes before it opens, closes, or the carrier has held it long enough; 0 when nobody knows
     * @param porteur  who carries it
     * @param sansGain taking it now would pay nothing
     */
    public Component precision(final String id, final int secondes, final String porteur, final boolean sansGain)
    {
        return switch (this)
        {
            case ATTENTE -> texte("in", secondes);
            case PREMIERE_PANNE -> secondes > 0 ? texte("in", secondes) : texte("first_blackout");
            case MENACE -> texte("menace." + id + ".under");
            case LIBRE -> sansGain ? Component.translatable("interregne.arena.objective.no_gain") : effet(id);
            case PORTE_OUVERTE -> texte("closes", secondes);
            case PRENDS -> texte("taking", nom(id));
            case REPRENDS -> texte("retaking", nom(id));
            case AIDE, ENNEMI -> texte("other_taking", nom(id));
            case PORTEUR_MOI -> texte("clock.seconds", secondes);
            case PORTEUR_ALLIE, PORTEUR_ENNEMI -> Component.literal(porteur);
            case CONTESTE_DEDANS, CONTESTE_DEHORS -> texte("contested");
        };
    }

    /** What taking it does for the one who takes it. */
    static Component effet(final String id)
    {
        return Component.translatableWithFallback("interregne.arena.objective." + id + ".effect", "");
    }

    static Component nom(final String id)
    {
        return Component.translatableWithFallback(CLE + "name." + id, id);
    }

    static Component texte(final String cle, final Object... valeurs)
    {
        return Component.translatable(CLE + cle, valeurs);
    }

    /** The place to follow when there are several: where one stands, else what one carries, else the nearest open one. */
    static int suivi(final java.util.List<Candidat> candidats, final int dernier)
    {
        int choisi = -1;
        double meilleur = Double.MAX_VALUE;
        for (int i = 0; i < candidats.size(); i++)
        {
            final Candidat c = candidats.get(i);
            // The one followed keeps a margin: halfway between two hills the panel does not flicker
            final double note = (c.dedans() ? 0 : c.attente() ? 2_000_000 : 1_000_000) + c.distance() * (i == dernier ? 0.8 : 1);
            if (note < meilleur)
            {
                meilleur = note;
                choisi = i;
            }
        }
        return choisi;
    }

    /** @param dedans this player stands in it, or carries it */
    record Candidat(boolean dedans, boolean attente, double distance)
    {
    }

    @Nullable
    static EtatObjectif enAttente(final String arene, final boolean flammeConnue)
    {
        return "tenebres".equals(arene) && !flammeConnue ? PREMIERE_PANNE : null;
    }
}
