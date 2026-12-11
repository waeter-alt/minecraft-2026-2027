// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/sentinelle_racines.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class SentinelleSquelette {
    private SentinelleSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("corps", "racine", 0.0F, -12.0F, 0.0F),
            new Squelette.Os("tete", "corps", 0.0F, -12.0F, 0.0F),
            new Squelette.Os("bras_g", "corps", 5.0F, -10.0F, 0.0F),
            new Squelette.Os("bras_d", "corps", -5.0F, -10.0F, 0.0F),
            new Squelette.Os("jambe_g", "racine", 2.0F, -12.0F, 0.0F),
            new Squelette.Os("jambe_d", "racine", -2.0F, -12.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("marcher", new Squelette.Anim(1.0F, true, List.of(
                    new Squelette.Canal("jambe_g", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{-22.0F, 0.0F, 0.0F}, {22.0F, 0.0F, 0.0F}, {-22.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("jambe_d", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{22.0F, 0.0F, 0.0F}, {-22.0F, 0.0F, 0.0F}, {22.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{17.6F, 0.0F, 0.0F}, {-17.6F, 0.0F, 0.0F}, {17.6F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{-17.6F, 0.0F, 0.0F}, {17.6F, 0.0F, 0.0F}, {-17.6F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{0.0F, -4.0F, 0.0F}, {0.0F, 4.0F, 0.0F}, {0.0F, -4.0F, 0.0F}}, new boolean[] {true, true, true})))),
            Map.entry("frapper", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.15F, 0.3F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-115.0F, 0.0F, 0.0F}, {-35.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.15F, 0.3F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-115.0F, 0.0F, 0.0F}, {-35.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.15F, 0.3F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {6.0F, 0.0F, 0.0F}, {-12.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}))))));
}
