// Genere par atelier/scripts/bbmodel_vers_java.py depuis art/donjon_tuto/precepteur.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class PrecepteurSquelette {
    private PrecepteurSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("jambe_g", "racine", -5.0F, -24.0F, 0.0F),
            new Squelette.Os("jambe_d", "racine", 5.0F, -24.0F, 0.0F),
            new Squelette.Os("corps", "racine", 0.0F, -26.0F, 0.0F),
            new Squelette.Os("voile", "corps", 0.0F, -18.0F, 6.0F),
            new Squelette.Os("tete", "corps", 0.0F, -20.0F, 0.0F),
            new Squelette.Os("bras_g", "corps", -12.0F, -18.0F, 0.0F),
            new Squelette.Os("bras_d", "corps", 12.0F, -18.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("marcher", new Squelette.Anim(1.2F, true, List.of(
                    new Squelette.Canal("jambe_g", true, new float[] {0.0F, 0.15F, 0.3F, 0.45F, 0.6F, 0.75F, 0.9F, 1.05F, 1.2F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-12.728F, 0.0F, 0.0F}, {-18.0F, 0.0F, 0.0F}, {-12.728F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {12.728F, 0.0F, 0.0F}, {18.0F, 0.0F, 0.0F}, {12.728F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("jambe_d", true, new float[] {0.0F, 0.15F, 0.3F, 0.45F, 0.6F, 0.75F, 0.9F, 1.05F, 1.2F}, new float[][] {{0.0F, 0.0F, 0.0F}, {12.728F, 0.0F, 0.0F}, {18.0F, 0.0F, 0.0F}, {12.728F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {-12.728F, 0.0F, 0.0F}, {-18.0F, 0.0F, 0.0F}, {-12.728F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.15F, 0.3F, 0.45F, 0.6F, 0.75F, 0.9F, 1.05F, 1.2F}, new float[][] {{0.0F, 0.0F, 0.0F}, {7.071F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {7.071F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {-7.071F, 0.0F, 0.0F}, {-10.0F, 0.0F, 0.0F}, {-7.071F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.15F, 0.3F, 0.45F, 0.6F, 0.75F, 0.9F, 1.05F, 1.2F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-7.071F, 0.0F, 0.0F}, {-10.0F, 0.0F, 0.0F}, {-7.071F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {7.071F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {7.071F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.075F, 0.15F, 0.225F, 0.3F, 0.375F, 0.45F, 0.525F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 1.414F}, {0.0F, 0.0F, 2.0F}, {0.0F, 0.0F, 1.414F}, {0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -1.414F}, {0.0F, 0.0F, -2.0F}, {0.0F, 0.0F, -1.414F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true})))),
            Map.entry("repos", new Squelette.Anim(3.0F, true, List.of(
                    new Squelette.Canal("voile", true, new float[] {0.0F, 0.375F, 0.75F, 1.125F, 1.5F, 1.875F, 2.25F, 2.625F, 3.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-4.243F, 0.0F, 0.0F}, {-6.0F, 0.0F, 0.0F}, {-4.243F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {4.243F, 0.0F, 0.0F}, {6.0F, 0.0F, 0.0F}, {4.243F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 0.375F, 0.75F, 1.125F, 1.5F, 1.875F, 2.25F, 2.625F, 3.0F}, new float[][] {{0.0F, -3.587F, 0.0F}, {0.0F, -4.999F, 0.0F}, {0.0F, -3.484F, 0.0F}, {0.0F, 0.073F, 0.0F}, {0.0F, 3.587F, 0.0F}, {0.0F, 4.999F, 0.0F}, {0.0F, 3.484F, 0.0F}, {0.0F, -0.073F, 0.0F}, {0.0F, -3.587F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.375F, 0.75F, 1.125F, 1.5F, 1.875F, 2.25F, 2.625F, 3.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 3.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, -3.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.375F, 0.75F, 1.125F, 1.5F, 1.875F, 2.25F, 2.625F, 3.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, -3.0F}, {0.0F, 0.0F, -2.121F}, {0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 3.0F}, {0.0F, 0.0F, 2.121F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.375F, 0.75F, 1.125F, 1.5F, 1.875F, 2.25F, 2.625F, 3.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-1.061F, 0.0F, 0.0F}, {-1.5F, 0.0F, 0.0F}, {-1.061F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}, {1.061F, 0.0F, 0.0F}, {1.5F, 0.0F, 0.0F}, {1.061F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true, true, true})))),
            Map.entry("frapper", new Squelette.Anim(1.0F, false, List.of(
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.4F, 0.55F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {160.0F, 0.0F, 15.0F}, {-20.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 0.4F, 0.55F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {160.0F, 0.0F, -15.0F}, {-20.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.4F, 0.55F, 1.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {12.0F, 0.0F, 0.0F}, {-18.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true})))),
            Map.entry("lancer", new Squelette.Anim(0.8F, false, List.of(
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 0.3F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {60.0F, 30.0F, 0.0F}, {95.0F, -10.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("voile", true, new float[] {0.0F, 0.3F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {20.0F, 0.0F, 0.0F}, {-25.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 0.45F, 0.8F}, new float[][] {{0.0F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true})))),
            Map.entry("reveil", new Squelette.Anim(3.0F, false, List.of(
                    new Squelette.Canal("corps", true, new float[] {0.0F, 1.2F, 2.0F, 3.0F}, new float[][] {{-40.0F, 0.0F, 0.0F}, {-35.0F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 1.6F, 2.2F, 3.0F}, new float[][] {{-30.0F, 0.0F, 0.0F}, {-25.0F, 0.0F, 0.0F}, {20.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("voile", true, new float[] {0.0F, 1.8F, 2.4F, 3.0F}, new float[][] {{-50.0F, 0.0F, 0.0F}, {-50.0F, 0.0F, 0.0F}, {15.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("bras_g", true, new float[] {0.0F, 2.0F, 3.0F}, new float[][] {{-20.0F, 0.0F, 0.0F}, {120.0F, 0.0F, 20.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("bras_d", true, new float[] {0.0F, 2.0F, 3.0F}, new float[][] {{-20.0F, 0.0F, 0.0F}, {120.0F, 0.0F, -20.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}))))));
}
