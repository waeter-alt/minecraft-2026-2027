// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/cloche_racine.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class ClocheSquelette {
    private ClocheSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("racine", null, 0.0F, 24.0F, 0.0F),
            new Squelette.Os("socle", "racine", 0.0F, 0.0F, 0.0F),
            new Squelette.Os("cloche", "socle", 0.0F, -21.0F, 0.0F),
            new Squelette.Os("battant", "cloche", 0.0F, 5.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("sonner", new Squelette.Anim(1.6F, false, List.of(
                    new Squelette.Canal("cloche", true, new float[] {0.0F, 0.15F, 0.45F, 0.75F, 1.05F, 1.35F, 1.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-28.0F, 0.0F, 0.0F}, {22.0F, 0.0F, 0.0F}, {-15.0F, 0.0F, 0.0F}, {8.0F, 0.0F, 0.0F}, {-3.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true, true}),
                    new Squelette.Canal("battant", true, new float[] {0.0F, 0.15F, 0.45F, 0.75F, 1.05F, 1.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {18.0F, 0.0F, 0.0F}, {-16.0F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {-5.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true, true}))))));
}
