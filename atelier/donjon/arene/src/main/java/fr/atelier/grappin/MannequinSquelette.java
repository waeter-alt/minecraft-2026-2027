// Genere par atelier/scripts/bbmodel_vers_java.py depuis art/donjon_tuto/mannequin_armes.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class MannequinSquelette {
    private MannequinSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("pieu", "racine", 0.0F, 0.0F, 0.0F),
            new Squelette.Os("corps", "racine", 0.0F, -14.0F, 0.0F),
            new Squelette.Os("tete", "corps", 0.0F, -12.0F, 0.0F),
            new Squelette.Os("bras_g", "corps", -6.0F, -11.0F, 0.0F),
            new Squelette.Os("epee", "bras_g", -0.5F, 9.0F, -1.0F),
            new Squelette.Os("bras_d", "corps", 6.0F, -11.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("marcher", new Squelette.Anim(0.5F, true, List.of(
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.12F, 0.25F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-10.0F, 0.0F, 0.0F}, {4.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.0625F, 0.125F, 0.1875F, 0.25F, 0.3125F, 0.375F, 0.4375F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-9.899F, 0.0F, 0.0F}, {-14.0F, 0.0F, 0.0F}, {-9.899F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {9.899F, 0.0F, 0.0F}, {14.0F, 0.0F, 0.0F}, {9.899F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.0625F, 0.125F, 0.1875F, 0.25F, 0.3125F, 0.375F, 0.4375F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {9.899F, 0.0F, 0.0F}, {14.0F, 0.0F, 0.0F}, {9.899F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {-9.899F, 0.0F, 0.0F}, {-14.0F, 0.0F, 0.0F}, {-9.899F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 0.12F, 0.5F}, new float[][] {{0.0F, 0.0F, 0.0F}, {6.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true})))),
            Map.entry("repos", new Squelette.Anim(2.0F, true, List.of(
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.25F, 0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 3.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, -3.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 0.25F, 0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F}, new float[][] {{0.0F, -3.366F, 0.0F}, {0.0F, -3.908F, 0.0F}, {0.0F, -2.161F, 0.0F}, {0.0F, 0.852F, 0.0F}, {0.0F, 3.366F, 0.0F}, {0.0F, 3.908F, 0.0F}, {0.0F, 2.161F, 0.0F}, {0.0F, -0.852F, 0.0F}, {0.0F, -3.366F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.25F, 0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-2.828F, 0.0F, 0.0F}, {-4.0F, 0.0F, 0.0F}, {-2.828F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {2.828F, 0.0F, 0.0F}, {4.0F, 0.0F, 0.0F}, {2.828F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.25F, 0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {2.828F, 0.0F, 0.0F}, {4.0F, 0.0F, 0.0F}, {2.828F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {-2.828F, 0.0F, 0.0F}, {-4.0F, 0.0F, 0.0F}, {-2.828F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true})))),
            Map.entry("frapper", new Squelette.Anim(0.6F, false, List.of(
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.2F, 0.35F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {110.0F, 0.0F, -20.0F}, {-30.0F, 0.0F, 10.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("epee", true, new float[] {0.0F, 0.2F, 0.35F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {20.0F, 0.0F, 0.0F}, {-20.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.2F, 0.35F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -20.0F, 0.0F}, {-8.0F, 25.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true})))),
            Map.entry("bondir", new Squelette.Anim(0.8F, false, List.of(
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.3F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-25.0F, 0.0F, 0.0F}, {20.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.3F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-40.0F, 0.0F, 0.0F}, {150.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.3F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-40.0F, 0.0F, 0.0F}, {150.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}))))));
}
