// Genere par atelier/scripts/bbmodel_vers_java.py depuis modeles/roc/roc.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import java.util.List;
import java.util.Map;

public final class RocSquelette {
    private RocSquelette() {
    }

    public static final Squelette SQUELETTE = new Squelette(
        List.of(
            new Squelette.Os("corps", null, 0.0F, 12.0F, 0.0F),
            new Squelette.Os("cou", "corps", 0.0F, -3.0F, -13.0F),
            new Squelette.Os("tete", "cou", 0.0F, -2.0F, -8.0F),
            new Squelette.Os("bec", "tete", 0.0F, 0.0F, -10.0F),
            new Squelette.Os("crete", "tete", 0.0F, -6.5F, -6.0F),
            new Squelette.Os("queue", "corps", 0.0F, 0.0F, 18.0F),
            new Squelette.Os("patte_g", "corps", 4.0F, 6.0F, 2.0F),
            new Squelette.Os("patte_d", "corps", -4.0F, 6.0F, 2.0F),
            new Squelette.Os("aile_g_bras", "corps", 8.0F, -1.5F, -2.0F),
            new Squelette.Os("aile_g_avant", "aile_g_bras", 20.0F, 0.0F, 0.0F),
            new Squelette.Os("aile_g_main", "aile_g_avant", 18.0F, 0.0F, 0.0F),
            new Squelette.Os("aile_d_bras", "corps", -8.0F, -1.5F, -2.0F),
            new Squelette.Os("aile_d_avant", "aile_d_bras", -20.0F, 0.0F, 0.0F),
            new Squelette.Os("aile_d_main", "aile_d_avant", -18.0F, 0.0F, 0.0F)),
        Map.ofEntries(
            Map.entry("vol", new Squelette.Anim(1.2F, true, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, -35.0F}, {0.0F, 0.0F, -5.0F}, {0.0F, 0.0F, 25.0F}, {0.0F, -8.0F, 0.0F}, {0.0F, 0.0F, -35.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, 35.0F}, {0.0F, 0.0F, 5.0F}, {0.0F, 0.0F, -25.0F}, {0.0F, 8.0F, 0.0F}, {0.0F, 0.0F, 35.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, -10.0F}, {0.0F, 0.0F, -15.0F}, {0.0F, 0.0F, 10.0F}, {0.0F, -15.0F, 15.0F}, {0.0F, 0.0F, -10.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, 10.0F}, {0.0F, 0.0F, 15.0F}, {0.0F, 0.0F, -10.0F}, {0.0F, 15.0F, -15.0F}, {0.0F, 0.0F, 10.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_g_main", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, -5.0F}, {0.0F, 0.0F, -10.0F}, {0.0F, 0.0F, 10.0F}, {0.0F, -10.0F, 5.0F}, {0.0F, 0.0F, -5.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_d_main", true, new float[] {0.0F, 0.3F, 0.6F, 0.9F, 1.2F}, new float[][] {{0.0F, 0.0F, 5.0F}, {0.0F, 0.0F, 10.0F}, {0.0F, 0.0F, -10.0F}, {0.0F, 10.0F, -5.0F}, {0.0F, 0.0F, 5.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("corps", false, new float[] {0.0F, 0.6F, 1.2F}, new float[][] {{0.0F, 1.0F, 0.0F}, {0.0F, -1.0F, 0.0F}, {0.0F, 1.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("cou", true, new float[] {0.0F, 0.6F, 1.2F}, new float[][] {{-2.0F, 0.0F, 0.0F}, {2.0F, 0.0F, 0.0F}, {-2.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("queue", true, new float[] {0.0F, 0.6F, 1.2F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-4.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 1.2F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 1.2F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true})))),
            Map.entry("plane", new Squelette.Anim(4.0F, true, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, -6.0F}, {0.0F, 0.0F, -9.0F}, {0.0F, 0.0F, -6.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 6.0F}, {0.0F, 0.0F, 9.0F}, {0.0F, 0.0F, 6.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 2.0F}, {0.0F, 0.0F, 4.0F}, {0.0F, 0.0F, 2.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, -2.0F}, {0.0F, 0.0F, -4.0F}, {0.0F, 0.0F, -2.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("aile_g_main", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, -4.0F}, {0.0F, 0.0F, -7.0F}, {0.0F, 0.0F, -4.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("aile_d_main", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 4.0F}, {0.0F, 0.0F, 7.0F}, {0.0F, 0.0F, 4.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 1.0F, 3.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 3.0F}, {0.0F, 0.0F, -3.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("queue", true, new float[] {0.0F, 1.0F, 3.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -5.0F, 0.0F}, {0.0F, 5.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("cou", true, new float[] {0.0F, 1.5F, 2.5F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -10.0F, 0.0F}, {0.0F, 10.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 4.0F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 4.0F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true})))),
            Map.entry("pique", new Squelette.Anim(0.5F, false, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -45.0F, -12.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 45.0F, 12.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -40.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 40.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_main", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -15.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_main", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 15.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("cou", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {8.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("queue", true, new float[] {0.0F, 0.35F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-6.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 0.35F}, new float[][] {{88.0F, 0.0F, 0.0F}, {-30.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 0.35F}, new float[][] {{88.0F, 0.0F, 0.0F}, {-30.0F, 0.0F, 0.0F}}, new boolean[] {true, true})))),
            Map.entry("rafale", new Squelette.Anim(1.3F, false, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 0.5F, 0.75F, 1.0F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 10.0F, -70.0F}, {0.0F, 20.0F, 35.0F}, {0.0F, 0.0F, 20.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 0.5F, 0.75F, 1.0F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -10.0F, 70.0F}, {0.0F, -20.0F, -35.0F}, {0.0F, 0.0F, -20.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 0.5F, 0.75F, 1.0F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -20.0F}, {0.0F, 0.0F, 15.0F}, {0.0F, 0.0F, 10.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 0.5F, 0.75F, 1.0F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 20.0F}, {0.0F, 0.0F, -15.0F}, {0.0F, 0.0F, -10.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("aile_g_main", true, new float[] {0.0F, 0.5F, 0.75F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -10.0F}, {0.0F, 0.0F, 15.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("aile_d_main", true, new float[] {0.0F, 0.5F, 0.75F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 10.0F}, {0.0F, 0.0F, -15.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 0.5F, 0.75F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-15.0F, 0.0F, 0.0F}, {5.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 0.5F, 0.75F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {-15.0F, 0.0F, 0.0F}, {5.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("queue", true, new float[] {0.0F, 0.5F, 0.75F, 1.3F}, new float[][] {{0.0F, 0.0F, 0.0F}, {10.0F, 0.0F, 0.0F}, {-8.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 1.3F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 1.3F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true})))),
            Map.entry("perche", new Squelette.Anim(4.0F, true, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 4.0F}, new float[][] {{20.0F, -80.0F, 0.0F}, {20.0F, -80.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_bras", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 2.0F, 0.0F}, {0.0F, 2.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 4.0F}, new float[][] {{20.0F, 80.0F, 0.0F}, {20.0F, 80.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_bras", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 2.0F, 0.0F}, {0.0F, 2.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 0.0F, -180.0F}, {0.0F, 0.0F, -180.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_avant", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, -3.25F, 0.0F}, {0.0F, -3.25F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 180.0F}, {0.0F, 0.0F, 180.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_avant", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, -3.25F, 0.0F}, {0.0F, -3.25F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_main", true, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, -12.0F, -180.0F}, {0.0F, -12.0F, -180.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_g_main", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 3.25F, 0.0F}, {0.0F, 3.25F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_main", true, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 12.0F, 180.0F}, {0.0F, 12.0F, 180.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("aile_d_main", false, new float[] {0.0F, 4.0F}, new float[][] {{0.0F, 3.25F, 0.0F}, {0.0F, 3.25F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("corps", true, new float[] {0.0F, 4.0F}, new float[][] {{-12.0F, 0.0F, 0.0F}, {-12.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("corps", false, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -0.4F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("tete", true, new float[] {0.0F, 1.0F, 2.0F, 3.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -25.0F, 0.0F}, {0.0F, -25.0F, 0.0F}, {0.0F, 20.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true, true}),
                    new Squelette.Canal("crete", true, new float[] {0.0F, 2.0F, 4.0F}, new float[][] {{0.0F, 0.0F, 0.0F}, {6.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("queue", true, new float[] {0.0F, 4.0F}, new float[][] {{12.0F, 0.0F, 0.0F}, {12.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 4.0F}, new float[][] {{12.0F, 0.0F, 0.0F}, {12.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 4.0F}, new float[][] {{12.0F, 0.0F, 0.0F}, {12.0F, 0.0F, 0.0F}}, new boolean[] {true, true})))),
            Map.entry("battement", new Squelette.Anim(0.6F, false, List.of(
                    new Squelette.Canal("aile_g_bras", true, new float[] {0.0F, 0.2F, 0.4F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -45.0F}, {0.0F, 0.0F, 30.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("aile_d_bras", true, new float[] {0.0F, 0.2F, 0.4F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 45.0F}, {0.0F, 0.0F, -30.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("aile_g_avant", true, new float[] {0.0F, 0.2F, 0.4F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, -15.0F}, {0.0F, 0.0F, 15.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("aile_d_avant", true, new float[] {0.0F, 0.2F, 0.4F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, 0.0F, 15.0F}, {0.0F, 0.0F, -15.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true, true}),
                    new Squelette.Canal("corps", false, new float[] {0.0F, 0.4F, 0.6F}, new float[][] {{0.0F, 0.0F, 0.0F}, {0.0F, -1.5F, 0.0F}, {0.0F, 0.0F, 0.0F}}, new boolean[] {true, true, true}),
                    new Squelette.Canal("patte_g", true, new float[] {0.0F, 0.6F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true}),
                    new Squelette.Canal("patte_d", true, new float[] {0.0F, 0.6F}, new float[][] {{88.0F, 0.0F, 0.0F}, {88.0F, 0.0F, 0.0F}}, new boolean[] {true, true}))))));
}
