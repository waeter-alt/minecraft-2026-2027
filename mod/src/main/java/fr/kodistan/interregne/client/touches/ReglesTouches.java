package fr.kodistan.interregne.client.touches;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The pack's key rules, as plain data: what is left without a key, what moves, which actions never happen at the same time,
 * and which may share a key. {@link Touches} applies them in game; {@code ReglesTouchesTest} checks them against
 * {@code mod/env/touches.tsv}, the list of every key mapping of the pack.
 */
public final class ReglesTouches
{
    public static final String AUCUNE = "key.keyboard.unknown";

    /** When a key may be pressed: two actions of exclusive situations share it without ever answering together. */
    public enum Situation
    {
        A_PIED, EN_SELLE, EN_NAVIRE,
        /** Neither on a horse nor aboard a ship. */
        SANS_MONTURE,
        /** Not seated at a cannon set on the ground: F, which its mod never lists nor lets change, loads the player into the barrel. */
        SANS_CANON,
        /** A screen is open. */
        ECRAN
    }

    public record Touche(String nom, String touche, String modificateur)
    {
        public boolean libre()
        {
            return AUCUNE.equals(touche);
        }
    }

    /** Menus of settings, debug and shaders, reloads, and keys that rewrite a mod's settings: no key, the mods list opens them. */
    public static final Set<String> SANS_TOUCHE = Set.of(
      "key.atmospherics.open",
      "iris.keybind.shaderPackSelection", "iris.keybind.reload", "iris.keybind.toggleShaders", "iris.keybind.wireframe",
      "key.shouldersurfing.adjust_camera_left", "key.shouldersurfing.adjust_camera_right", "key.shouldersurfing.adjust_camera_in",
      "key.shouldersurfing.adjust_camera_out", "key.shouldersurfing.adjust_camera_up", "key.shouldersurfing.adjust_camera_down",
      // Voice chat's menu, groups and on/off switches: the mods list and the pause menu are enough
      "key.voice_chat", "key.voice_chat_group", "key.hide_icons", "key.disable_voice_chat",
      // Held with the roll's key
      "key.shouldersurfing.free_look",
      // The spells have keys of their own: nothing to bypass, and Alt is the roll's
      "keybindings.spell_engine.bypass_spell_hotbar",
      // Alt + a key: held for a roll, Alt would turn « drop » and the ballast cape into these
      "keybind.sophisticatedbackpacks.toggle_upgrade_1", "keybind.sophisticatedbackpacks.toggle_upgrade_2",
      // Our stables replace the horse mod's list; the whistle keeps P, the backpack keeps B
      "key.icys-better-horses.manage", "key.icys-better-horses.charge", "key.socialInteractions");

    /**
     * Diorama only paints the ground of our kingdom map: its own map, mini-map, waypoints and settings are closed to the
     * player ({@code client.carte.DioramaFerme}), so its keys are not even listed in the controls screen.
     */
    public static final String RETIREES = "key.diorama.";

    /**
     * Actions that lost a key to a more useful one and get a free one. The spells sit around the hand that walks (places of
     * a QWERTY keyboard: Q E R F are A E R F on an AZERTY one), so casting never leaves the movement keys; the digits only
     * choose the held item.
     */
    public static final Map<String, String> DEPLACEES = Map.ofEntries(
      // The bound spells, in the bar's order; the fifth and the seventh are for what else is worn (an arena
      // kit has six), the sixth is the weapon's own when a shield, food or a
      // bow takes the right click
      Map.entry("keybindings.spell_engine.spell_hotbar_1", "key.keyboard.q"),
      Map.entry("keybindings.spell_engine.spell_hotbar_2", "key.keyboard.e"),
      Map.entry("keybindings.spell_engine.spell_hotbar_3", "key.keyboard.r"),
      Map.entry("keybindings.spell_engine.spell_hotbar_4", "key.keyboard.f"),
      Map.entry("keybindings.spell_engine.spell_hotbar_5", "key.keyboard.world.2"),
      Map.entry("keybindings.spell_engine.spell_hotbar_6", "key.mouse.middle"),
      Map.entry("keybindings.spell_engine.spell_hotbar_7", "key.keyboard.n"),
      Map.entry("keybinds.combat_roll.roll", "key.keyboard.left.alt"),
      Map.entry("key.inventory", "key.keyboard.tab"),
      Map.entry("key.drop", "key.keyboard.z"),
      Map.entry("key.swapOffhand", "key.keyboard.c"),
      Map.entry("key.playerlist", "key.keyboard.grave.accent"),
      // What sat on Alt and C
      Map.entry("create.keyinfo.toolmenu", "key.keyboard.right.alt"),
      Map.entry("create.keyinfo.toolbelt", "key.keyboard.right.alt"),
      Map.entry("create.keyinfo.alt_modifier", "key.keyboard.right.alt"),
      Map.entry("key.saveToolbarActivator", "key.keyboard.right.control"),
      Map.entry("keybind.sophisticatedbackpacks.inventory_interaction", "key.keyboard.y"),
      Map.entry("key.plane_drop_payload.desc", "key.keyboard.y"),
      // Talking has the key everyone tries first; the ballast cape and the horse's gait, never used together, leave it
      Map.entry("key.push_to_talk", "key.keyboard.v"),
      Map.entry("key.donjon.lest", "key.keyboard.x"),
      Map.entry("key.icys-better-horses.gear", "key.keyboard.x"),
      Map.entry("key.mute_microphone", "key.keyboard.comma"),
      Map.entry("key.curios.open.desc", "key.keyboard.j"),
      Map.entry("key.icys-better-horses.cart_menu", "key.keyboard.i"));

    /**
     * Where an earlier version of these rules put an action that has since moved again: found there, it was never the
     * player's choice, and it would keep its key from the spell that now wants it (pack 1.0.3).
     */
    public static final Map<String, String> ANCIENNES = Map.of("key.icys-better-horses.cart_menu", "key.keyboard.n");

    /**
     * Whether the rules go through this action once more, because an earlier version of them left it there. Asked once per
     * player: {@code faites} remembers it, so the same key chosen later on is his.
     */
    public static boolean reprendre(final Touche actuelle, final Set<String> faites)
    {
        final String ancienne = ANCIENNES.get(actuelle.nom());
        return ancienne != null && faites.add("reprise " + actuelle.nom()) && faites.contains(actuelle.nom())
          && actuelle.touche().equals(ancienne) && "NONE".equals(actuelle.modificateur()) && faites.remove(actuelle.nom());
    }

    /**
     * Actions whose key is the letter printed on the player's keyboard, not the place it has on a QWERTY one: the
     * interface names them by their letter. Minecraft binds a place: on an AZERTY keyboard « M » is the QWERTY « ; », and
     * the map key stayed on the key printed « , » (playtest 2026-12-20: « La carte (touche ;) ne fonctionne pas »).
     */
    public static final Map<String, Character> PAR_LETTRE = Map.of("key.interregne.carte", 'm');

    /** Every printable key a letter may sit on, whatever the layout. */
    private static final List<String> TOUCHES_IMPRIMABLES;

    static
    {
        final List<String> touches = new ArrayList<>();
        for (char c = 'a'; c <= 'z'; c++)
        {
            touches.add("key.keyboard." + c);
        }
        touches.addAll(List.of("key.keyboard.semicolon", "key.keyboard.comma", "key.keyboard.period", "key.keyboard.slash", "key.keyboard.apostrophe",
          "key.keyboard.left.bracket", "key.keyboard.right.bracket", "key.keyboard.backslash", "key.keyboard.grave.accent", "key.keyboard.minus",
          "key.keyboard.equal", "key.keyboard.world.1", "key.keyboard.world.2"));
        TOUCHES_IMPRIMABLES = List.copyOf(touches);
    }

    /**
     * The key that prints this letter on the player's keyboard, given what each key prints ({@code glfwGetKeyName}); the
     * QWERTY place of the letter when no key says it (a layout without it, or no name at all).
     */
    public static String toucheDeLettre(final char lettre, final Function<String, String> imprime)
    {
        final String voulue = String.valueOf(lettre).toLowerCase(Locale.ROOT);
        for (final String touche : TOUCHES_IMPRIMABLES)
        {
            final String nom = imprime.apply(touche);
            if (nom != null && nom.toLowerCase(Locale.ROOT).equals(voulue))
            {
                return touche;
            }
        }
        return "key.keyboard." + voulue;
    }

    /** Whether these two actions are declared to share a key. */
    public static boolean partagent(final String a, final String b)
    {
        return partage(a, b);
    }

    public static final Map<String, Situation> SITUATIONS = Map.ofEntries(
      Map.entry("keybind.sophisticatedbackpacks.open_backpack", Situation.A_PIED),
      Map.entry("accessories.key.open_accessories_screen", Situation.A_PIED),
      Map.entry("key.donjon.lest", Situation.A_PIED),
      Map.entry("key.drop", Situation.A_PIED),
      Map.entry("key.interregne.coffre_cheval", Situation.EN_SELLE),
      Map.entry("key.icys-better-horses.gear", Situation.EN_SELLE),
      Map.entry("key.icys-better-horses.gear_down", Situation.EN_SELLE),
      Map.entry("key.icys-better-horses.rear", Situation.EN_SELLE),
      Map.entry("key.icys-better-horses.radial", Situation.EN_SELLE),
      Map.entry("key.smallships.ship_sail", Situation.EN_NAVIRE),
      Map.entry("keybindings.spell_engine.spell_hotbar_3", Situation.SANS_MONTURE),
      Map.entry("keybindings.spell_engine.spell_hotbar_4", Situation.SANS_CANON),
      // Ctrl + E, read by the inventory only: in the world it would take the second spell from a sprinting player
      Map.entry("key.icys-better-horses.rider_panel", Situation.ECRAN));

    /** Whether two situations can never be true together. */
    public static boolean exclusives(final Situation a, final Situation b)
    {
        return a != b && EXCLUSIVES.contains(Set.of(a, b));
    }

    private static final Set<Set<Situation>> EXCLUSIVES = Set.of(
      Set.of(Situation.A_PIED, Situation.EN_SELLE),
      Set.of(Situation.EN_SELLE, Situation.EN_NAVIRE),
      Set.of(Situation.SANS_MONTURE, Situation.EN_SELLE),
      Set.of(Situation.SANS_MONTURE, Situation.EN_NAVIRE));

    /** Actions allowed on one key: on foot / mounted / flying / building / editing, or held modifiers of different items. */
    private static final List<Set<String>> PARTAGES = List.of(
      Set.of("key.jump", "key.move_heli_up.desc", "key.donjon.lacher", "key.donjon.paravoile"),
      Set.of("key.forward", "key.plane_pitch_up.desc", "key.ponder.ponder"),
      Set.of("key.back", "key.plane_pitch_down.desc"),
      Set.of("key.sneak", "create.keyinfo.shift_modifier"),
      Set.of("key.sprint", "create.keyinfo.ctrl_modifier", "key.icys-better-horses.free_look"),
      Set.of("create.keyinfo.toolmenu", "create.keyinfo.toolbelt", "create.keyinfo.alt_modifier"),
      Set.of("key.attack", "key.donjon.dash"),
      // The backpack sorts inside a screen only; choosing a block gives way to the spell (BarreSorts.ClicMolette)
      Set.of("key.pickItem", "keybind.sophisticatedcore.sort", "keybindings.spell_engine.spell_hotbar_6"),
      Set.of("keybind.sophisticatedbackpacks.inventory_interaction", "key.plane_drop_payload.desc"),
      Set.of("key.loadToolbarActivator", "key.plane_inventory_open.desc", "key.donjon.lest", "key.icys-better-horses.gear"),
      Set.of("keybind.sophisticatedbackpacks.open_backpack", "key.interregne.coffre_cheval"),
      Set.of("key.smallships.ship_sail", "key.icys-better-horses.radial", "keybindings.spell_engine.spell_hotbar_3"),
      Set.of("key.drop", "key.icys-better-horses.gear_down"),
      Set.of("accessories.key.open_accessories_screen", "key.icys-better-horses.rear"),
      Set.of("key.structurize.mirror", "key.interregne.carte"),
      Set.of("key.structurize.move_forward", "key.plane_throttle_up.desc", "key.interregne.pnj.avant"),
      Set.of("key.structurize.move_back", "key.plane_throttle_down.desc", "key.interregne.pnj.arriere"),
      Set.of("key.structurize.move_left", "key.plane_yaw_left.desc", "key.interregne.pnj.gauche"),
      Set.of("key.structurize.move_right", "key.plane_yaw_right.desc", "key.interregne.pnj.droite"),
      Set.of("key.structurize.place", "key.interregne.pnj.enregistrer"));

    /** A name like these opens or reloads settings: it must have no key, unless it is listed below. */
    private static final Pattern REGLAGES = Pattern.compile("(?i)config|option|setting|reload|debug|shader|wireframe|overlay|menu|gui|\\.open(\\.desc)?$");
    /** Names matching the pattern that are screens of the game itself, not settings. */
    private static final Set<String> ECRANS_DE_JEU = Set.of(
      "key.curios.open.desc", "key.puffish_skills.open", "key.icys-better-horses.cart_menu", "create.keyinfo.toolmenu");
    /** JEI's keys only answer inside its own screens, and it shares them with the game on purpose. */
    private static final String JEI = "key.jei.";

    private ReglesTouches()
    {
    }

    /**
     * One mapping of a client that starts.
     *
     * @param defaut the key its mod gave it
     * @param faite  the rules already went through it on an earlier start
     */
    public record Etat(Touche defaut, Touche actuelle, boolean faite)
    {
        String nom()
        {
            return defaut.nom();
        }

        boolean intacte()
        {
            return actuelle.equals(defaut);
        }
    }

    /** What the rules give this action, or null when they leave it alone. */
    public static Touche regle(final String nom)
    {
        final String touche = SANS_TOUCHE.contains(nom) ? AUCUNE : DEPLACEES.get(nom);
        return touche == null ? null : new Touche(nom, touche, "NONE");
    }

    /**
     * The keys to change for this player, by action. Only actions still on their mod's own key move. One whose new key the
     * player already gave to something else stays where it is, and so does, in turn, whatever wanted the key it keeps: he
     * never loses an action he had, at worst a new spell key is left for him to choose.
     */
    public static Map<String, Touche> migrer(final List<Etat> etats)
    {
        final Map<String, Touche> changements = new LinkedHashMap<>();
        final List<Touche> gardees = new ArrayList<>();
        for (final Etat etat : etats)
        {
            final Touche regle = regle(etat.nom());
            if (regle != null && !etat.faite() && etat.intacte())
            {
                changements.put(etat.nom(), regle);
            }
            else if (!etat.intacte() && !etat.actuelle().libre() && !etat.nom().startsWith(JEI) && !etat.actuelle().equals(regle))
            {
                gardees.add(etat.actuelle());
            }
        }
        boolean encore = true;
        while (encore)
        {
            encore = false;
            for (final Etat etat : etats)
            {
                final Touche voulue = changements.get(etat.nom());
                if (voulue != null && !voulue.libre() && gardees.stream().anyMatch(g -> memeTouche(g, voulue) && !partage(g.nom(), voulue.nom())))
                {
                    changements.remove(etat.nom());
                    if (!etat.actuelle().libre())
                    {
                        gardees.add(etat.actuelle());
                    }
                    encore = true;
                }
            }
        }
        return changements;
    }

    private static boolean memeTouche(final Touche a, final Touche b)
    {
        return a.touche().equals(b.touche()) && a.modificateur().equals(b.modificateur());
    }

    /** The list as the pack leaves it for a player who changed nothing. */
    public static List<Touche> appliquer(final List<Touche> defauts)
    {
        return defauts.stream().filter(t -> !t.nom().startsWith(RETIREES)).map(t ->
        {
            final Touche regle = regle(t.nom());
            return regle == null ? t : regle;
        }).toList();
    }

    public static List<String> problemes(final List<Touche> touches)
    {
        final List<String> problemes = new ArrayList<>();
        for (int i = 0; i < touches.size(); i++)
        {
            final Touche a = touches.get(i);
            if (a.libre() || a.nom().startsWith(JEI))
            {
                continue;
            }
            if (REGLAGES.matcher(a.nom()).find() && !ECRANS_DE_JEU.contains(a.nom()))
            {
                problemes.add("menu de réglages sur " + a.touche() + " : " + a.nom());
            }
            for (int j = i + 1; j < touches.size(); j++)
            {
                final Touche b = touches.get(j);
                if (!b.nom().startsWith(JEI) && a.touche().equals(b.touche()) && a.modificateur().equals(b.modificateur()) && !partage(a.nom(), b.nom()))
                {
                    problemes.add("conflit non déclaré sur " + a.touche() + " : " + a.nom() + " et " + b.nom());
                }
            }
        }
        return problemes;
    }

    private static boolean partage(final String a, final String b)
    {
        return PARTAGES.stream().anyMatch(groupe -> groupe.contains(a) && groupe.contains(b));
    }
}
