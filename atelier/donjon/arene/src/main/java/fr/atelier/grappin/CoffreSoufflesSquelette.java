// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/souffles/coffre_souffles.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class CoffreSoufflesSquelette {
    private CoffreSoufflesSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("caisse", "racine", 0.0F, 0.0F, 0.0F),
            new Squelette.Os("couvercle", "racine", 0.0F, -10.0F, -7.5F),
            new Squelette.Os("fermoir", "couvercle", 0.0F, -1.5F, 15.0F)),
        Map.ofEntries(
            Map.entry("ouvrir", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("couvercle", true, new float[] {0.0F, 0.28F, 0.4F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {98.0F, 0.0F, 0.0F}, {86.0F, 0.0F, 0.0F}, {90.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("fermoir", true, new float[] {0.0F, 0.28F, 0.4F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {30.0F, 0.0F, 0.0F}, {-12.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true})))),
            Map.entry("fermer", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("couvercle", true, new float[] {0.0F, 0.3F, 0.4F, 0.5F}, new float[][] {{90.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {4.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("fermoir", true, new float[] {0.0F, 0.3F, 0.4F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {-14.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}))))));
}
