package fr.kodistan.interregne.war;

import fr.kodistan.interregne.network.CampsPayload;
import fr.kodistan.interregne.war.Camps.Camp;
import fr.kodistan.interregne.war.Camps.Etendard;
import fr.kodistan.interregne.war.Camps.Vue;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CampsTest
{
    @Test
    void chacunVoitLesSiensEnAlliesEtLesAutresEnEnnemis()
    {
        assertEquals(Vue.ALLIE, Camps.vue(Camp.ATTAQUE, Camp.ATTAQUE));
        assertEquals(Vue.ENNEMI, Camps.vue(Camp.ATTAQUE, Camp.DEFENSE));
        assertEquals(Vue.ENNEMI, Camps.vue(Camp.DEFENSE, Camp.ATTAQUE));
        assertEquals(Vue.ALLIE, Camps.vue(Camp.DEFENSE, Camp.DEFENSE));
        for (final Camp camp : Camp.values())
        {
            assertEquals(Vue.RIEN, Camps.vue(Camp.AUCUN, camp), "un neutre ne voit ni bleu ni rouge");
            assertEquals(Vue.RIEN, Camps.vue(camp, Camp.AUCUN), "un neutre n'est ni bleu ni rouge");
        }
    }

    @Test
    void leCampDUnJoueur()
    {
        assertEquals(Camp.ATTAQUE, Camps.camp(true, false, false, false));
        assertEquals(Camp.DEFENSE, Camps.camp(false, true, false, false));
        assertEquals(Camp.ATTAQUE, Camps.camp(false, false, true, false), "l'allié de l'attaquant");
        assertEquals(Camp.DEFENSE, Camps.camp(false, false, false, true), "l'allié du défenseur");
        assertEquals(Camp.AUCUN, Camps.camp(false, false, true, true), "allié des deux villes");
        assertEquals(Camp.AUCUN, Camps.camp(false, false, false, false));
        assertEquals(Camp.ATTAQUE, Camps.camp(true, false, false, true), "sa ville passe avant ses alliances");
        assertEquals(Camp.DEFENSE, Camps.camp(true, true, false, false), "une ville qui s'attaque elle-même : les troupes sont ennemies");
    }

    @Test
    void lEtendard()
    {
        assertEquals(Etendard.TIEN, Camps.etendard(Camp.ATTAQUE, true));
        assertEquals("Ton étendard", Etendard.TIEN.nom);
        assertEquals(Camps.ALLIE, Etendard.TIEN.couleur);
        assertEquals(Etendard.ALLIE, Camps.etendard(Camp.ATTAQUE, false));
        assertNull(Etendard.ALLIE.nom, "un allié ne revient pas à cet étendard");
        assertEquals(Camps.ALLIE, Etendard.ALLIE.couleur);
        assertEquals(Etendard.ENNEMI, Camps.etendard(Camp.DEFENSE, false));
        assertEquals("Étendard ennemi", Etendard.ENNEMI.nom);
        assertEquals(Camps.ENNEMI, Etendard.ENNEMI.couleur);
        assertNull(Camps.etendard(Camp.AUCUN, false), "un neutre garde la couleur de l'attaquant");
    }

    @Test
    void celuiQuiTombeGardeSaCouleur()
    {
        try
        {
            CampsVus.recevoir(new CampsPayload(IntSet.of(1, 2), IntSet.of(3), Map.of()));
            CampsVus.recevoir(new CampsPayload(IntSet.of(2), IntSet.of(), Map.of()));
            assertEquals(Vue.ALLIE, CampsVus.vue(1, true), "un allié abattu ne prend pas la couleur de sa ville en tombant");
            assertEquals(Vue.ENNEMI, CampsVus.vue(3, true));
            assertEquals(Vue.RIEN, CampsVus.vue(1, false), "sorti de l'assaut vivant : plus de couleur");
            CampsVus.recevoir(CampsPayload.VIDE);
            assertEquals(Vue.ALLIE, CampsVus.vue(2, true), "le dernier soldat, dont la mort finit l'assaut");
            assertEquals(Vue.RIEN, CampsVus.vue(2, false));
            CampsVus.recevoir(new CampsPayload(IntSet.of(4), IntSet.of(), Map.of()));
            assertEquals(Vue.RIEN, CampsVus.vue(1, true), "un nouvel assaut repart de zéro");
        }
        finally
        {
            CampsVus.vider();
        }
    }
}
