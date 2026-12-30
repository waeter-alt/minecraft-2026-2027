package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

/**
 * What the key of the town (G) opens: the Intendance while something waits there, save a war or a proposal to deal with; else
 * the page the tutorial's task is done on, else the diplomacy, unless there is nobody to
 * deal with (G12: « 0 allié », « Aucune autre ville »). Pure: {@code PageToucheTest}.
 */
enum PageTouche
{
    MEMBRES, INTENDANCE, DIPLOMATIE, BATIMENT, ENSEMBLE;

    /**
     * @param suivi the objective the tutorial follows, null without the tutorial
     * @param tache its task of the moment
     * @param aOuvrir the building type its card sends to, or null
     * @param attendu a war, or a proposal to answer: the chat says « touche G », whatever the tutorial asks
     * @param demande something waits at the Intendance: its banner says « Appuie sur G »
     * @param autreVille there is a town besides the tutorial's rival
     */
    static PageTouche de(@Nullable final Parcours.Objectif suivi, @Nullable final Parcours.Tache tache, @Nullable final String aOuvrir, final boolean attendu,
      final boolean demande, final boolean autreVille)
    {
        if (attendu)
        {
            return DIPLOMATIE;
        }
        // The tutorial's war keeps its own pages (recruit, strike back)
        if (demande && (suivi == null || suivi.acte() != Parcours.Acte.GUERRE))
        {
            return INTENDANCE;
        }
        // Soldiers, crates, the mine's gold: in the building's own window, the hub says nothing of them
        if (suivi != null && aOuvrir != null && !aOuvrir.equals("townhall") && !aOuvrir.equals(Cartes.RIVALE) && !aOuvrir.equals(Cartes.MESSAGER))
        {
            return BATIMENT;
        }
        if (suivi == null || suivi.facultatif() || suivi.id().equals(Parcours.FIN))
        {
            return autreVille ? DIPLOMATIE : ENSEMBLE;
        }
        if (suivi.acte() == Parcours.Acte.GUERRE)
        {
            return DIPLOMATIE;
        }
        final String action = tache != null && tache.type() == Parcours.Tache.Type.ACTION ? tache.cle() : "";
        return action.equals(Parcours.INVITATION) ? MEMBRES : action.equals(Parcours.SOIN) ? INTENDANCE : ENSEMBLE;
    }
}
