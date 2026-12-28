package fr.kodistan.interregne.war;

import org.jetbrains.annotations.Nullable;

/**
 * Who is whose friend in an assault, and the two colours that say it: allies always blue, enemies always red, in every war,
 * attacking or defending (Duncan, 2026-12-28, R47). Only what a player SEES: targets and damage keep their own rules in
 * {@link WarAssaults}. Pure: {@code CampsTest}.
 */
public final class Camps
{
    public static final int ALLIE = 0x3A96FF;
    public static final int ENNEMI = 0xF0342E;
    public static final int NOM_ALLIE = 0x96C8FF;
    public static final int NOM_ENNEMI = 0xFF6058;

    /** A side of one assault. */
    public enum Camp
    {
        AUCUN, ATTAQUE, DEFENSE
    }

    /** What an entity is to the one who looks at it. */
    public enum Vue
    {
        RIEN, ALLIE, ENNEMI
    }

    /** The attacker's banner for the one who looks at it: his own town's, his ally's, or the enemy's. */
    public enum Etendard
    {
        TIEN(Camps.ALLIE, 0x96C8FF, "Ton étendard"),
        /** No name: « Ton étendard » would promise a respawn its foot only gives to the attacking town's members. */
        ALLIE(Camps.ALLIE, 0x96C8FF, null),
        ENNEMI(Camps.ENNEMI, 0xFF8C84, "Étendard ennemi");

        public final int couleur;
        public final int couleurNom;
        @Nullable
        public final String nom;

        Etendard(final int couleur, final int couleurNom, @Nullable final String nom)
        {
            this.couleur = couleur;
            this.couleurNom = couleurNom;
            this.nom = nom;
        }
    }

    private Camps()
    {
    }

    /**
     * The side of a player. A member of the attacked town defends it, even when it also attacks (the dev slice assaults a town
     * with itself: its troops are enemies). An ally of both towns takes no side.
     */
    public static Camp camp(final boolean membreAttaque, final boolean membreDefense, final boolean allieAttaque, final boolean allieDefense)
    {
        if (membreDefense)
        {
            return Camp.DEFENSE;
        }
        if (membreAttaque)
        {
            return Camp.ATTAQUE;
        }
        return allieAttaque == allieDefense ? Camp.AUCUN : allieAttaque ? Camp.ATTAQUE : Camp.DEFENSE;
    }

    public static Vue vue(final Camp regard, final Camp entite)
    {
        return regard == Camp.AUCUN || entite == Camp.AUCUN ? Vue.RIEN : regard == entite ? Vue.ALLIE : Vue.ENNEMI;
    }

    /** The attacker's banner seen from this side, or null for someone out of the war (it keeps the attacker's own colour). */
    @Nullable
    public static Etendard etendard(final Camp regard, final boolean membreAttaque)
    {
        return switch (regard)
        {
            case AUCUN -> null;
            case ATTAQUE -> membreAttaque ? Etendard.TIEN : Etendard.ALLIE;
            case DEFENSE -> Etendard.ENNEMI;
        };
    }
}
