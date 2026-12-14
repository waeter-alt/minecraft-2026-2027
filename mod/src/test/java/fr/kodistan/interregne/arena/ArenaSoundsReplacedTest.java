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
 * Every {@code arene.*} event of {@code sounds.json} is in exactly one of two lists: the material sounds, which may stay
 * Minecraft's own, and all the others, which must play a sound of ours. A new key fails here until someone says which it
 * is: the material list is not widened by accident ({@code mod/tools/controle_sons.py} holds the same one).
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

    private static final Set<String> TO_REPLACE = keys("""
      tremplin zone.repousse zone.ejection zone.tictac
      objectif.capture objectif.conteste prime serie.recompense eclat touche kill
      evenement.preavis frenesie foule.kill foule.grand
      socle.courant socle.rare socle.epique socle.legendaire socle.dore
      cristal hate bond rage.debut rage.pop bouclier.absorbe bouclier.brise
      batte.charge batte.tictac batte.homerun objet.totem influence.gain
      largage.annonce largage.descente largage.ouvre
      coeur coeur_or
      ramassage.bonus ramassage.grand_bonus ramassage.objet ramassage.dore ramassage.relique
      coffre.fissure coffre.sortie
      roue.tic roue.verrou roue.recompense
      ko.coup ko.fusee ko.eclat ko.explosion ko.scintillement
      piege.signal piege.alarme piege.arc piege.pret piege.transfert noyau.surcharge
      piege.surtension_preavis piege.surtension_debut piege.surtension_foudre piege.surtension_fin
      glace.blizzard glace.feu glace.feu_souffle
      jungle.orage jungle.benediction
      portes.passage portes.brouillage portes.doree portes.doree_gain
      feu.eruption feu.forge_ardente feu.grondement feu.fin_eruption
      feu.cheminee_entree feu.cheminee_sortie feu.bombe_depart feu.bombe_impact
      feu.forge_prise feu.lame feu.lame_enclume feu.lame_fin feu.forge_tiedit feu.forge_cloche
      tenebres.panne tenebres.bruit tenebres.preavis tenebres.vacille tenebres.sanctuaire tenebres.flamme tenebres.retour
      abysses.maelstrom abysses.maelstrom_grondement abysses.pulsation abysses.capture
      """);

    /**
     * To be replaced, still on Minecraft's sound for want of a file (see {@code mod/docs/arenes-retours-3/sons.md}).
     * This list only shrinks.
     */
    private static final Set<String> AWAITED = keys("""
      tremplin bond hate rage.pop
      socle.courant socle.dore cristal coeur eclat ramassage.objet ramassage.relique
      kill bouclier.absorbe ko.coup ko.fusee ko.eclat
      objectif.conteste frenesie largage.annonce largage.ouvre coffre.fissure roue.verrou
      piege.arc piege.transfert noyau.surcharge
      piege.surtension_preavis piege.surtension_debut piege.surtension_fin
      feu.eruption feu.grondement feu.fin_eruption feu.forge_tiedit
      tenebres.panne tenebres.preavis tenebres.vacille tenebres.retour
      abysses.maelstrom abysses.maelstrom_grondement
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
        final Set<String> both = new TreeSet<>(MATERIAL);
        both.retainAll(TO_REPLACE);
        assertEquals(Set.of(), both, "clés dans les deux listes");
        final Set<String> listed = new TreeSet<>(MATERIAL);
        listed.addAll(TO_REPLACE);
        assertEquals(listed, new TreeSet<>(arenaSounds().keySet()), "les deux listes et sounds.json ne disent pas la même chose");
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
    void everyKeyToReplacePlaysOurOwnFilesOnlyOrIsStillAwaited() throws IOException
    {
        final Set<String> vanilla = new TreeSet<>();
        arenaSounds().forEach((key, event) -> {
            if (TO_REPLACE.contains(key) && ownFiles(event).size() != event.getAsJsonArray("sounds").size())
            {
                vanilla.add(key);
            }
        });
        assertEquals(AWAITED, vanilla, "clés sur un son du jeu : une clé posée se retire de la liste en attente, aucune ne s'y ajoute");
    }
}
