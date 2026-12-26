package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.client.camera.OrientationVue.Vue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** R32 : ce qui est gardé sur le PC se relit tel quel ; un fichier abîmé ne donne rien, donc le nord. */
class OrientationVueTest
{
    @Test
    void ceQuiEstEcritSeRelit()
    {
        for (final Vue vue : List.of(new Vue(-135.5f, 42.25f), new Vue(180, 88), new Vue(-180, 35), new Vue(0, 58)))
        {
            assertEquals(vue, OrientationVue.lire(OrientationVue.ecrire(vue)));
        }
    }

    @Test
    void laVirguleDuFrancaisNeChangeRien()
    {
        final Locale avant = Locale.getDefault();
        try
        {
            Locale.setDefault(Locale.FRANCE);
            assertEquals("12.50 60.00", OrientationVue.ecrire(new Vue(12.5f, 60)));
        }
        finally
        {
            Locale.setDefault(avant);
        }
    }

    @Test
    void unFichierAbimeOuHorsLimitesNeDonneRien()
    {
        for (final String texte : List.of("", "   ", "90", "90 60 3", "nord 60", "90 bas", "NaN 60", "90 NaN", "Infinity 60", "181 60", "-900 60", "90 34.9",
          "90 88.1", "90 -60", "\u0000\u0000\u0000"))
        {
            assertNull(OrientationVue.lire(texte), "« " + texte + " »");
        }
    }
}
