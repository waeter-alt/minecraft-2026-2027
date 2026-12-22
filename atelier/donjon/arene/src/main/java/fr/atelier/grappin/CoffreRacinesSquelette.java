// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/coffre_racines.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class CoffreRacinesSquelette {
    private CoffreRacinesSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("caisse", "racine", 0.0F, 0.0F, 0.0F),
            new Squelette.Os("couvercle", "caisse", 0.0F, -10.0F, -7.0F)),
        Map.ofEntries(
            Map.entry("ouvrir", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("couvercle", true, new float[] {0.0F, 0.28F, 0.4F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {104.0F, 0.0F, 0.0F}, {92.0F, 0.0F, 0.0F}, {96.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true})))),
            Map.entry("fermer", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("couvercle", true, new float[] {0.0F, 0.3F, 0.4F, 0.5F}, new float[][] {{96.0F, 0.0F, 0.0F}, {-3.0F, 0.0F, 0.0F}, {2.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}))))));
}
