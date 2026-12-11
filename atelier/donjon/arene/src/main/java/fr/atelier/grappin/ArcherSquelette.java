// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/archer_ecorce.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class ArcherSquelette {
    private ArcherSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("corps", "racine", 0.0F, -12.0F, 0.0F),
            new Squelette.Os("tete", "corps", 0.0F, -12.0F, 0.0F),
            new Squelette.Os("bras_g", "corps", 4.5F, -10.0F, 0.0F),
            new Squelette.Os("arc", "bras_g", 0.0F, 11.0F, -2.5F),
            new Squelette.Os("bras_d", "corps", -4.5F, -10.0F, 0.0F),
            new Squelette.Os("jambe_g", "racine", 1.75F, -12.0F, 0.0F),
            new Squelette.Os("jambe_d", "racine", -1.75F, -12.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("marcher", new Squelette.Anim(1.0F, true, List.of(
                    new Squelette.Canal("jambe_g", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{-18.0F, 0.0F, 0.0F}, {18.0F, 0.0F, 0.0F}, {-18.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("jambe_d", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{18.0F, 0.0F, 0.0F}, {-18.0F, 0.0F, 0.0F}, {18.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{14.4F, 0.0F, 0.0F}, {-14.4F, 0.0F, 0.0F}, {14.4F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{-14.4F, 0.0F, 0.0F}, {14.4F, 0.0F, 0.0F}, {-14.4F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.5F, 1.0F}, new float[][] {{0.0F, -4.0F, 0.0F}, {0.0F, 4.0F, 0.0F}, {0.0F, -4.0F, 0.0F}}, new boolean[] {true, true, true})))),
            Map.entry("tirer", new Squelette.Anim(1.0F, false, List.of(
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.25F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-90.0F, 10.0F, 0.0F}, {-90.0F, 10.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.25F, 0.8F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-90.0F, -25.0F, 0.0F}, {-85.0F, -40.0F, 0.0F}, {-85.0F, -40.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.25F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 10.0F, 0.0F}, {0.0F, 10.0F, 0.0F}}, new boolean[] {true, true, true}))))));
}
