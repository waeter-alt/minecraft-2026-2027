package fr.kodistan.interregne.war;

import fr.kodistan.interregne.war.Camps.Camp;
import fr.kodistan.interregne.war.Camps.Etendard;
import fr.kodistan.interregne.war.Camps.Vue;
import org.junit.jupiter.api.Test;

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
}
