package fr.kodistan.interregne.client.touches;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglesTouchesTest
{
    /** The pack's mappings with their mods' defaults, written by {@code ./gradlew runClient -PreleveTouches}. */
    private static List<ReglesTouches.Touche> releve() throws IOException
    {
        Path dossier = Path.of("").toAbsolutePath();
        while (!Files.exists(dossier.resolve("env/touches.tsv")))
        {
            dossier = dossier.getParent();
        }
        final List<ReglesTouches.Touche> touches = new ArrayList<>();
        for (final String ligne : Files.readAllLines(dossier.resolve("env/touches.tsv"), StandardCharsets.UTF_8))
        {
            if (!ligne.startsWith("#") && !ligne.isBlank())
            {
                final String[] c = ligne.split("\t");
                touches.add(new ReglesTouches.Touche(c[0], c[1], c[2]));
            }
        }
        return touches;
    }

    @Test
    void noSettingsMenuHasAKeyAndNoUndeclaredConflict() throws IOException
    {
        assertEquals(List.of(), ReglesTouches.problemes(ReglesTouches.appliquer(releve())));
    }

    @Test
    void talkingIsAloneOnV() throws IOException
    {
        final List<ReglesTouches.Touche> touches = ReglesTouches.appliquer(releve());
        assertEquals(List.of("key.push_to_talk"), surTouche(touches, "key.keyboard.v"));
        assertTrue(surTouche(touches, "key.keyboard.x").containsAll(List.of("key.donjon.lest", "key.icys-better-horses.gear")));
        assertEquals(Set.of("key.drop", "key.icys-better-horses.gear_down"), Set.copyOf(surTouche(touches, "key.keyboard.z")));
    }

    private static List<String> surTouche(final List<ReglesTouches.Touche> touches, final String touche)
    {
        return touches.stream().filter(t -> t.touche().equals(touche) && t.modificateur().equals("NONE")).map(ReglesTouches.Touche::nom).toList();
    }

    @Test
    void theHandOnTheMovementKeysCasts() throws IOException
    {
        final List<ReglesTouches.Touche> touches = ReglesTouches.appliquer(releve());
        assertEquals("key.keyboard.q", de(touches, "keybindings.spell_engine.spell_hotbar_1"));
        assertEquals("key.keyboard.e", de(touches, "keybindings.spell_engine.spell_hotbar_2"));
        assertEquals("key.keyboard.r", de(touches, "keybindings.spell_engine.spell_hotbar_3"));
        assertEquals("key.keyboard.f", de(touches, "keybindings.spell_engine.spell_hotbar_4"));
        // The weapon's own spell when a shield takes the right click: the thumb and the fingers on the movement keys stay there
        assertEquals("key.mouse.middle", de(touches, "keybindings.spell_engine.spell_hotbar_6"));
        // The arena kits carry six class spells
        assertEquals("key.keyboard.world.2", de(touches, "keybindings.spell_engine.spell_hotbar_5"));
        assertEquals("key.keyboard.n", de(touches, "keybindings.spell_engine.spell_hotbar_7"));
        assertEquals("key.keyboard.tab", de(touches, "key.inventory"));
        assertEquals("key.keyboard.z", de(touches, "key.drop"));
        assertEquals("key.keyboard.c", de(touches, "key.swapOffhand"));
        assertEquals("key.keyboard.grave.accent", de(touches, "key.playerlist"));
        assertEquals(List.of("keybinds.combat_roll.roll"), surTouche(touches, "key.keyboard.left.alt"));
        for (int i = 1; i <= 9; i++)
        {
            assertEquals(List.of("key.hotbar." + i), surTouche(touches, "key.keyboard." + i));
        }
    }

    /** Whatever two actions of the rules share, except a pair the game itself separates, belongs to exclusive situations. */
    @Test
    void theHorseMenuTheSailAndTheThirdSpellNeverAnswerTogether()
    {
        final List<String> surR = List.of("keybindings.spell_engine.spell_hotbar_3", "key.icys-better-horses.radial", "key.smallships.ship_sail");
        for (final String a : surR)
        {
            for (final String b : surR)
            {
                assertEquals(!a.equals(b), ReglesTouches.exclusives(ReglesTouches.SITUATIONS.get(a), ReglesTouches.SITUATIONS.get(b)), a + " / " + b);
            }
        }
        assertTrue(ReglesTouches.exclusives(ReglesTouches.SITUATIONS.get("key.drop"), ReglesTouches.SITUATIONS.get("key.icys-better-horses.gear_down")));
    }

    private static String de(final List<ReglesTouches.Touche> touches, final String nom)
    {
        return touches.stream().filter(t -> t.nom().equals(nom)).findFirst().orElseThrow().touche();
    }

    private static ReglesTouches.Etat etat(final ReglesTouches.Touche defaut, final String actuelle, final boolean faite)
    {
        return new ReglesTouches.Etat(defaut, new ReglesTouches.Touche(defaut.nom(), actuelle, "NONE"), faite);
    }

    /** The whole pack on its mods' own keys, as a new player or an old {@code options.txt} has it, but for these choices. */
    private static Map<String, ReglesTouches.Touche> migrer(final Map<String, String> choix, final Set<String> faites) throws IOException
    {
        return ReglesTouches.migrer(releve().stream().filter(t -> !t.nom().startsWith(ReglesTouches.RETIREES))
          .map(t -> choix.containsKey(t.nom()) ? etat(t, choix.get(t.nom()), faites.contains(t.nom())) : new ReglesTouches.Etat(t, t, faites.contains(t.nom())))
          .toList());
    }

    @Test
    void aPlayerWhoChangedNothingGetsEveryNewKey() throws IOException
    {
        final Map<String, ReglesTouches.Touche> changements = migrer(Map.of(), Set.of());
        for (final ReglesTouches.Touche touche : releve())
        {
            assertEquals(ReglesTouches.regle(touche.nom()), changements.get(touche.nom()), touche.nom());
        }
    }

    @Test
    void aChosenKeyIsKept() throws IOException
    {
        final Map<String, ReglesTouches.Touche> changements = migrer(Map.of("key.inventory", "key.keyboard.i"), Set.of());
        assertTrue(!changements.containsKey("key.inventory"));
        assertEquals("key.keyboard.e", changements.get("keybindings.spell_engine.spell_hotbar_2").touche());
        assertEquals("key.keyboard.grave.accent", changements.get("key.playerlist").touche());
    }

    /** He threw items with F: F stays his, the fourth spell has no key, and the off hand still leaves F. */
    @Test
    void aNewKeyNeverTakesOneThePlayerGaveAway() throws IOException
    {
        final Map<String, ReglesTouches.Touche> changements = migrer(Map.of("key.drop", "key.keyboard.f"), Set.of());
        assertTrue(!changements.containsKey("key.drop"));
        assertTrue(!changements.containsKey("keybindings.spell_engine.spell_hotbar_4"));
        assertEquals("key.keyboard.c", changements.get("key.swapOffhand").touche());
        assertEquals("key.keyboard.q", changements.get("keybindings.spell_engine.spell_hotbar_1").touche());
    }

    /** He jumps with Tab: the inventory stays on E, so the second spell does not land on it. */
    @Test
    void whatStaysKeepsItsKeyFromTheOthers() throws IOException
    {
        final Map<String, ReglesTouches.Touche> changements = migrer(Map.of("key.jump", "key.keyboard.tab"), Set.of());
        assertTrue(!changements.containsKey("key.inventory"));
        assertTrue(!changements.containsKey("keybindings.spell_engine.spell_hotbar_2"));
    }

    /** He put the inventory back on E after a first start: the next start leaves it there. */
    @Test
    void theRulesGoThroughOnce() throws IOException
    {
        assertTrue(!migrer(Map.of(), Set.of("key.inventory")).containsKey("key.inventory"));
    }

    /** A player of pack 1.0.3: its rules left the cart menu on N, which the sixth spell of an arena kit now wants. */
    @Test
    void aPlayerOfThePreviousPackGetsEverySpellKey() throws IOException
    {
        final Map<String, String> avant = Map.of("key.push_to_talk", "key.keyboard.v", "key.donjon.lest", "key.keyboard.x",
          "key.icys-better-horses.gear", "key.keyboard.x", "key.mute_microphone", "key.keyboard.comma", "key.curios.open.desc", "key.keyboard.j",
          "key.icys-better-horses.cart_menu", "key.keyboard.n");
        final Set<String> faites = new HashSet<>(avant.keySet());
        final Map<String, ReglesTouches.Touche> changements = demarrer(avant, faites);
        assertEquals("key.keyboard.i", changements.get("key.icys-better-horses.cart_menu").touche());
        for (final Map.Entry<String, String> regle : ReglesTouches.DEPLACEES.entrySet())
        {
            assertTrue(avant.containsKey(regle.getKey()) || changements.containsKey(regle.getKey()), regle.getKey());
        }
        // Back on N by his own hand later on: it stays
        faites.add("key.icys-better-horses.cart_menu");
        assertTrue(!demarrer(avant, faites).containsKey("key.icys-better-horses.cart_menu"));
    }

    /** As {@code Touches} does it at a start. */
    private static Map<String, ReglesTouches.Touche> demarrer(final Map<String, String> touches, final Set<String> faites) throws IOException
    {
        final List<ReglesTouches.Etat> etats = new ArrayList<>();
        for (final ReglesTouches.Touche defaut : releve())
        {
            if (defaut.nom().startsWith(ReglesTouches.RETIREES))
            {
                continue;
            }
            final ReglesTouches.Touche actuelle = touches.containsKey(defaut.nom()) ? new ReglesTouches.Touche(defaut.nom(), touches.get(defaut.nom()), "NONE") : defaut;
            etats.add(new ReglesTouches.Etat(ReglesTouches.reprendre(actuelle, faites) ? actuelle : defaut, actuelle, faites.contains(defaut.nom())));
        }
        return ReglesTouches.migrer(etats);
    }

    @Test
    void aNewModIsCaught() throws IOException
    {
        final List<ReglesTouches.Touche> touches = new ArrayList<>(ReglesTouches.appliquer(releve()));
        touches.add(new ReglesTouches.Touche("key.nouveau.open", "key.keyboard.y", "NONE"));
        touches.add(new ReglesTouches.Touche("key.nouveau.saut", "key.keyboard.space", "NONE"));
        final List<String> problemes = ReglesTouches.problemes(touches);
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("menu de réglages") && p.contains("key.nouveau.open")), problemes.toString());
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("conflit") && p.contains("key.nouveau.saut")), problemes.toString());
    }

    /** What each key prints on a French AZERTY keyboard, where it differs from QWERTY (glfwGetKeyName). */
    private static final Map<String, String> AZERTY = Map.of(
      "key.keyboard.q", "a", "key.keyboard.a", "q", "key.keyboard.w", "z", "key.keyboard.z", "w",
      "key.keyboard.semicolon", "m", "key.keyboard.m", ",", "key.keyboard.comma", ";", "key.keyboard.period", ":");

    private static String imprime(final Map<String, String> clavier, final String touche)
    {
        return clavier.getOrDefault(touche, touche.substring("key.keyboard.".length()));
    }

    @Test
    void theMapFollowsTheLetterMOnAzerty()
    {
        assertEquals("key.keyboard.semicolon", ReglesTouches.toucheDeLettre('m', t -> imprime(AZERTY, t)));
    }

    @Test
    void theMapStaysOnMOnQwerty()
    {
        assertEquals("key.keyboard.m", ReglesTouches.toucheDeLettre('m', t -> imprime(Map.of(), t)));
    }

    @Test
    void noNameKeepsTheQwertyPlace()
    {
        assertEquals("key.keyboard.m", ReglesTouches.toucheDeLettre('m', t -> null));
    }

    @Test
    void theMapIsNamedByItsLetter()
    {
        assertEquals('m', ReglesTouches.PAR_LETTRE.get("key.interregne.carte"));
    }
}
