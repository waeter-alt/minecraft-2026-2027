package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Valeur;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The sheets of the sixteen builds with the real RPG mods: every token of their texts has a figure, and the right one. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildFichesTests
{
    private ArenaBuildFichesTests()
    {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "arene_builds_fiches")
    public static void everyTokenOfTheThirtyTwoSheetsHasAFigure(final GameTestHelper helper) throws IOException
    {
        final List<ArenaBuildsPayload.Build> fiches = ArenaBuildFiches.fiches(helper.getLevel().getServer());
        helper.assertTrue(fiches.size() == 16 && ArenaBuilds.all().size() == 16, fiches.size() + " fiches au lieu de 16");
        final JsonObject fr;
        try (InputStream in = ArenaBuildFichesTests.class.getResourceAsStream("/assets/interregne/lang/fr_fr.json"))
        {
            fr = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        final List<String> fautes = new ArrayList<>();
        for (final ArenaBuildsPayload.Build fiche : fiches)
        {
            final ArenaBuild build = ArenaBuilds.get(fiche.id());
            if (fiche.entrees().size() != build.sorts().size() + build.bonus().size() + 1)
            {
                fautes.add(fiche.id() + " : " + fiche.entrees().size() + " entrées");
            }
            for (final Entree e : fiche.entrees())
            {
                final String quoi = fiche.id() + " " + e.sort();
                InterregneMod.LOGGER.info("[fiches] {} {} {}", quoi, e.genre(), e.valeurs().stream()
                  .map(v -> String.format(Locale.ROOT, "%s=%.2f/%.2f", v.jeton(), v.niveau1(), v.niveau2())).toList());
                for (final String jeton : ArenaBuildFiches.jetons(e.sort()))
                {
                    final Valeur v = trouver(e, jeton);
                    if (v == null || !(v.niveau1() > 0 || e.ameliore()) || !(v.niveau2() > 0))
                    {
                        fautes.add(quoi + " : « " + jeton + " » vaut " + v);
                    }
                }
                final boolean bandeau = trouver(e, ArenaBuildsPayload.RECHARGE) != null && trouver(e, ArenaBuildsPayload.PORTEE) != null
                  && (e.genre() != Genre.SORT || trouver(e, ArenaBuildsPayload.INCANTATION) != null || trouver(e, "canalisation") != null || trouver(e, "charge") != null);
                if (!bandeau)
                {
                    fautes.add(quoi + " : bandeau incomplet");
                }
                changements(fautes, quoi, e, fr);
            }
        }
        helper.assertTrue(fautes.isEmpty(), String.join("\n", fautes));
        helper.assertTrue(ArenaBuildFiches.fiches(helper.getLevel().getServer()) == fiches, "fiches recalculées sans rechargement");
        ArenaBuildFiches.oublier();
        helper.assertTrue(ArenaBuildFiches.fiches(helper.getLevel().getServer()).equals(fiches), "fiches différentes après un rechargement");
        helper.succeed();
    }

    /** Level 2 always brings something the sheet can say, and each figure it changes has its label. */
    private static void changements(final List<String> fautes, final String quoi, final Entree e, final JsonObject fr)
    {
        final String cle = "interregne.arena.build.sort." + e.sort().substring(e.sort().indexOf(':') + 1);
        boolean dit = fr.has(cle + ".amelioration");
        for (final Valeur v : e.valeurs())
        {
            if (Math.abs(v.niveau1() - v.niveau2()) < 0.01)
            {
                continue;
            }
            dit = true;
            final String nu = v.jeton().contains("|") ? v.jeton().substring(0, v.jeton().indexOf('|')) : v.jeton();
            if (!fr.has(cle + ".gain." + nu) && !fr.has("interregne.arena.build.gain." + nu.split(":")[0]))
            {
                fautes.add(quoi + " : pas de libellé pour « " + nu + " »");
            }
        }
        if (e.ameliore() && !dit)
        {
            fautes.add(quoi + " : le niveau 2 n'y change rien");
        }
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "arene_builds_fiches")
    public static void theFiguresAreThoseOfTheEngine(final GameTestHelper helper)
    {
        final List<String> fautes = new ArrayList<>();
        // Rogue: a dagger of 4 then 4.7 over the bare hand, 0.8 of it per blade; both daggers for Mutilate
        attendre(helper, fautes, "voleur_assassin", "fan_of_knives", "d:0", 5 * 0.8, 5.7 * 0.8);
        attendre(helper, fautes, "voleur_piegeur", "mutilate", "d:coup", 10, 11.4);
        attendre(helper, fautes, "feu_meteore", "fire_meteor", "d:0", 14, 17.6);
        attendre(helper, fautes, "feu_meteore", "fire_meteor", "tirs", 3, 4);
        attendre(helper, fautes, "archer_precision", "power_shot", "cumuls:reserve", 3, 4);
        attendre(helper, fautes, "paladin_gardien", "divine_protection", "cumuls:0", 3, 4);
        // 12 then 8 seconds in the spell, shortened by the haste of the arcane robes
        attendre(helper, fautes, "arcane_mobile", "arcane_blink", "recharge", 12 / 1.08, 8 / 1.12);
        attendre(helper, fautes, "arcane_artillerie", "arcane_tier_1_passive_1", "chance|%", 20, 30);
        // A bolt of a held spell is not its damage per second
        attendre(helper, fautes, "pretre_chatiment", "penance", "d:0:tir", 14 * 0.55 * 0.5, 17.6 * 0.55 * 0.5);
        // Per second: the haste of the robes fits more shots in a second, and strengthens those that heal
        attendre(helper, fautes, "arcane_mobile", "arcane_beam", "d:0", 14 * 1.08, 17.6 * 1.12);
        attendre(helper, fautes, "arcane_artillerie", "arcane_missile", "d:0", 11.2 * 1.08, 14.08 * 1.12);
        attendre(helper, fautes, "pretre_chatiment", "holy_beam", "d:1", 11.2 * 1.12, 15.488 * 1.16);
        attendre(helper, fautes, "pretre_chatiment", "holy_beam", "h:0", 5.6 * 1.12 * 1.12, 7.744 * 1.16 * 1.16);
        // No haste in those robes; blessings are spent by blows, not by the second
        attendre(helper, fautes, "feu_brasier", "fire_breath", "d:0", 12.6, 15.84);
        attendre(helper, fautes, "paladin_justicier", "blessed_strikes", "h:m.0", 1.72, 1.72);
        helper.assertTrue(fautes.isEmpty(), String.join("\n", fautes));
        helper.succeed();
    }

    private static void attendre(final GameTestHelper helper, final List<String> fautes, final String build, final String chemin, final String jeton,
      final double niveau1, final double niveau2)
    {
        final Valeur v = ArenaBuildFiches.fiches(helper.getLevel().getServer()).stream().filter(b -> b.id().equals(build)).flatMap(b -> b.entrees().stream())
          .filter(e -> e.sort().endsWith(":" + chemin)).map(e -> trouver(e, jeton)).findFirst().orElse(null);
        if (v == null || Math.abs(v.niveau1() - niveau1) > 0.01 || Math.abs(v.niveau2() - niveau2) > 0.01)
        {
            fautes.add(build + " " + chemin + " : " + v + " au lieu de " + niveau1 + " puis " + niveau2);
        }
    }

    private static Valeur trouver(final Entree e, final String jeton)
    {
        return e.valeurs().stream().filter(v -> v.jeton().equals(jeton)).findFirst().orElse(null);
    }
}
