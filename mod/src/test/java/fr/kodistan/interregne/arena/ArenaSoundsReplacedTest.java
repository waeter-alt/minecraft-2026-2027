package fr.kodistan.interregne.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every {@code arene.*} event of {@code sounds.json} is in exactly one of four lists, after Duncan chose by ear
 * (2026-12-15): the material sounds, which are Minecraft's own; the ones he kept as Minecraft's; the ones for which
 * nothing suited him yet; and the ones that play a file of ours. A new key fails here until someone says which it is
 * ({@code mod/tools/controle_sons.py} holds the same lists).
 */
class ArenaSoundsReplacedTest
{
    private static final Set<String> MATERIAL = keys("""
      rage.pas
      piege.trappe piege.marteaux piege.flechettes piege.ressort piege.gaz
      presse.monte presse.frappe
      renforts.plante renforts.atterrit renforts.fumee
      feu.lave batte.impact
      objet.grenade objet.grenade_grave objet.grenade_queue objet.fumigene objet.foudre objet.perle
      """);

    /** He keeps the sound heard before. */
    private static final Set<String> KEPT = keys("""
      tremplin zone.ejection zone.tictac objectif.capture eclat cristal touche kill
      socle.courant socle.rare socle.epique rage.debut rage.pop batte.tictac
      ramassage.bonus ramassage.grand_bonus ramassage.objet ramassage.relique
      largage.descente largage.ouvre roue.tic
      ko.coup ko.eclat ko.scintillement
      piege.signal piege.alarme piege.arc piege.pret piege.transfert noyau.surcharge
      piege.surtension_preavis piege.surtension_debut piege.surtension_foudre piege.surtension_fin
      glace.blizzard jungle.orage portes.passage portes.doree
      feu.eruption feu.forge_ardente feu.grondement feu.fin_eruption
      feu.cheminee_entree feu.cheminee_sortie feu.bombe_depart feu.bombe_impact
      feu.forge_prise feu.lame_enclume feu.lame_fin feu.forge_tiedit feu.forge_cloche
      tenebres.panne tenebres.bruit tenebres.preavis tenebres.vacille tenebres.sanctuaire tenebres.flamme tenebres.retour
      abysses.maelstrom abysses.maelstrom_grondement abysses.pulsation
      bonus.effet frenesie.preavis
      """);

    /** Nothing suited him: the sound heard before (the golden heart keeps its Minecraft one) until another is found. */
    private static final Set<String> TO_FIND = keys("""
      foule.kill foule.grand coeur_or largage.annonce roue.verrou
      """);

    private static final Set<String> OURS = keys("""
      ko.fusee ko.explosion serie.recompense prime influence.gain evenement.preavis frenesie
      socle.legendaire socle.dore coeur ramassage.dore hate bond bouclier.absorbe bouclier.brise objet.totem
      coffre.fissure coffre.sortie roue.recompense objectif.conteste zone.repousse batte.charge batte.homerun
      jungle.benediction glace.feu glace.feu_souffle portes.brouillage portes.doree_gain feu.lame abysses.capture
      """);

    private static Set<String> keys(final String list)
    {
        final Set<String> keys = new TreeSet<>();
        for (final String name : list.strip().split("\\s+"))
        {
            keys.add("arene." + name);
        }
        return keys;
    }

    private static Map<String, JsonObject> arenaSounds() throws IOException
    {
        try (InputStream in = ArenaSoundsReplacedTest.class.getResourceAsStream("/assets/interregne/sounds.json"))
        {
            assertNotNull(in, "sounds.json absent");
            final Map<String, JsonObject> arena = new LinkedHashMap<>();
            for (final Map.Entry<String, JsonElement> entry : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject().entrySet())
            {
                if (entry.getKey().startsWith("arene."))
                {
                    arena.put(entry.getKey(), entry.getValue().getAsJsonObject());
                }
            }
            return arena;
        }
    }

    /** The names of the files of the mod an event plays; a reference to another event is skipped. */
    private static List<String> ownFiles(final JsonObject event)
    {
        final List<String> files = new ArrayList<>();
        for (final JsonElement sound : event.getAsJsonArray("sounds"))
        {
            final boolean plain = sound.isJsonPrimitive();
            if (!plain && sound.getAsJsonObject().has("type") && "event".equals(sound.getAsJsonObject().get("type").getAsString()))
            {
                continue;
            }
            final String name = plain ? sound.getAsString() : sound.getAsJsonObject().get("name").getAsString();
            if (name.startsWith("interregne:"))
            {
                files.add(name.substring("interregne:".length()));
            }
        }
        return files;
    }

    @Test
    void everyArenaKeyIsInExactlyOneList() throws IOException
    {
        final List<String> listed = new ArrayList<>();
        List.of(MATERIAL, KEPT, TO_FIND, OURS).forEach(listed::addAll);
        final Set<String> once = new TreeSet<>(listed);
        assertEquals(once.size(), listed.size(), "une clé est dans deux listes");
        assertEquals(once, new TreeSet<>(arenaSounds().keySet()), "les listes et sounds.json ne disent pas la même chose");
    }

    @Test
    void everyFileOfOursThatAnEventNamesIsThere() throws IOException
    {
        final List<String> missing = new ArrayList<>();
        arenaSounds().forEach((key, event) -> ownFiles(event).forEach(file -> {
            if (ArenaSoundsReplacedTest.class.getResource("/assets/interregne/sounds/" + file + ".ogg") == null)
            {
                missing.add(key + " : " + file);
            }
        }));
        assertTrue(missing.isEmpty(), "fichiers absents : " + String.join(", ", missing));
    }

    @Test
    void ourFilesArePlayedByTheChosenKeysAndNoOther() throws IOException
    {
        final Set<String> ours = new TreeSet<>();
        final List<String> mixed = new ArrayList<>();
        arenaSounds().forEach((key, event) -> {
            final int files = ownFiles(event).size();
            if (files > 0)
            {
                ours.add(key);
                if (files != event.getAsJsonArray("sounds").size())
                {
                    mixed.add(key);
                }
            }
        });
        assertEquals(OURS, ours, "les clés qui jouent un de nos fichiers ne sont pas celles choisies");
        assertEquals(List.of(), mixed, "clés qui mêlent notre fichier et un son du jeu");
    }
}
