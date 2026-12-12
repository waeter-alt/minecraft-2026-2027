package fr.kodistan.interregne.rpg.liaison;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellChoice;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Wands, staves and the rogue, warrior and paladin melee weapons that take bound spells at the Spell Binding table,
 * and how many slots each quality gets (docs/rpg-liaison.md, « Emplacements »). Only wired when Spell Engine is loaded (RpgCompat).
 * <p>
 * The table is static because item tags are not loaded yet when default components are modified. The pure part
 * (table, {@link #emplacements}, {@link #natifs}) names no Spell Engine type, so JUnit reads it without the mod; the
 * component patch lives in {@link Branchement}, only loaded from {@link #register}.
 */
public final class ArmesLiees
{
    /**
     * The four qualities of the brief, with their slot count (bound spells on top of the weapon's own spell). Melee
     * weapons follow the same 1/2/3/4 ladder by material: stone, flint or wood 1, iron or gold 2, diamond 3.
     */
    public enum Qualite
    {
        BAGUETTE_NOVICE(1),
        BAGUETTE_ECOLE(2),
        BATON(3),
        MELEE_COMMUNE(1),
        MELEE_FER(2),
        MELEE_DIAMANT(3),
        SUPERIEURE(4);

        public final int emplacements;

        Qualite(final int emplacements)
        {
            this.emplacements = emplacements;
        }
    }

    /**
     * One bindable weapon.
     *
     * @param id      item id
     * @param vivier  our spell tag, interregne:liaison/{vivier}
     * @param baton   staff (true) or wand (false)
     * @param rang    rpg_series loot tier (0 to 5)
     * @param qualite quality of the brief, checked against {@link #emplacements(boolean, int)} by the tests
     * @param natif   the weapon's own spell, null for a weapon whose spell is chosen in hand (SPELL_CHOICE); only used
     *                to rebuild the container if the item has none
     * @param melee   rogue, warrior or paladin melee weapon: its fixed weapon skill stays on top of the slots
     */
    public record Arme(String id, String vivier, boolean baton, int rang, Qualite qualite, String natif, boolean melee)
    {
        public boolean choix()
        {
            return !melee && natif == null;
        }

        public int emplacements()
        {
            return melee ? ArmesLiees.emplacementsMelee(rang) : ArmesLiees.emplacements(baton, rang);
        }

        public ResourceLocation tag()
        {
            return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "liaison/" + vivier);
        }
    }

    public static final String ARCANE = "arcane";
    public static final String FIRE = "fire";
    public static final String FROST = "frost";
    public static final String AQUA = "aqua";
    public static final String TERRA = "terra";
    public static final String WIND = "wind";
    public static final String PRIEST = "priest";
    public static final String ARCANE_FIRE_FROST = "arcane_fire_frost";
    public static final String AQUA_TERRA_WIND = "aqua_terra_wind";
    public static final String ARCANE_FIRE = "arcane_fire";
    public static final String ARCANE_FROST = "arcane_frost";
    public static final String FIRE_FROST = "fire_frost";
    public static final String ARCANE_PRIEST = "arcane_priest";
    public static final String ROGUE = "rogue";
    public static final String WARRIOR = "warrior";
    public static final String PALADIN = "paladin";

    private static final Map<String, Arme> ARMES = new LinkedHashMap<>();

    static
    {
        // Novice wands (tier 0)
        wand("wizards:wand_novice", FIRE, 0, Qualite.BAGUETTE_NOVICE, "wizards:fire_scorch");
        wand("elemental_wizards_rpg:wand_kelp", AQUA, 0, Qualite.BAGUETTE_NOVICE, "elemental_wizards_rpg:aqua_splash");
        wand("elemental_wizards_rpg:wand_clay", TERRA, 0, Qualite.BAGUETTE_NOVICE, "elemental_wizards_rpg:terra_stone_throw");
        wand("elemental_wizards_rpg:wand_feather", WIND, 0, Qualite.BAGUETTE_NOVICE, "elemental_wizards_rpg:wind_gust");
        wand("paladins:acolyte_wand", PRIEST, 0, Qualite.BAGUETTE_NOVICE, "paladins:heal");

        // School wands (tiers 1-2)
        wand("wizards:wand_arcane", ARCANE, 2, Qualite.BAGUETTE_ECOLE, "wizards:arcane_bolt");
        wand("wizards:wand_fire", FIRE, 2, Qualite.BAGUETTE_ECOLE, "wizards:fireball");
        wand("wizards:wand_frost", FROST, 2, Qualite.BAGUETTE_ECOLE, "wizards:frost_shard");
        wand("elemental_wizards_rpg:wand_aqua", AQUA, 2, Qualite.BAGUETTE_ECOLE, "elemental_wizards_rpg:aqua_splash");
        wand("elemental_wizards_rpg:wand_terra", TERRA, 2, Qualite.BAGUETTE_ECOLE, "elemental_wizards_rpg:terra_stone_throw");
        wand("elemental_wizards_rpg:wand_wind", WIND, 2, Qualite.BAGUETTE_ECOLE, "elemental_wizards_rpg:wind_gust");
        wand("paladins:holy_wand", PRIEST, 1, Qualite.BAGUETTE_ECOLE, "paladins:heal");
        wand("paladins:diamond_holy_wand", PRIEST, 2, Qualite.BAGUETTE_ECOLE, "paladins:heal");

        // Staves (tiers 1-2)
        staff("wizards:staff_wizard", ARCANE_FIRE_FROST, 1, Qualite.BATON, null);
        staff("wizards:staff_arcane", ARCANE, 2, Qualite.BATON, "wizards:arcane_blast");
        staff("wizards:staff_fire", FIRE, 2, Qualite.BATON, "wizards:fire_blast");
        staff("wizards:staff_frost", FROST, 2, Qualite.BATON, "wizards:frostbolt");
        staff("elemental_wizards_rpg:staff_elemental", AQUA_TERRA_WIND, 1, Qualite.BATON, null);
        staff("elemental_wizards_rpg:staff_aqua", AQUA, 2, Qualite.BATON, "elemental_wizards_rpg:aqua_water_whip");
        staff("elemental_wizards_rpg:staff_terra", TERRA, 2, Qualite.BATON, "elemental_wizards_rpg:terra_stone_spear");
        staff("elemental_wizards_rpg:staff_wind", WIND, 2, Qualite.BATON, "elemental_wizards_rpg:wind_air_cutter");
        staff("paladins:holy_staff", PRIEST, 1, Qualite.BATON, "paladins:holy_shock");
        staff("paladins:diamond_holy_staff", PRIEST, 2, Qualite.BATON, "paladins:holy_shock");

        // Netherite (tier 3)
        wand("wizards:wand_netherite_arcane", ARCANE, 3, Qualite.SUPERIEURE, "wizards:arcane_bolt");
        wand("wizards:wand_netherite_fire", FIRE, 3, Qualite.SUPERIEURE, "wizards:fireball");
        wand("wizards:wand_netherite_frost", FROST, 3, Qualite.SUPERIEURE, "wizards:frost_shard");
        wand("elemental_wizards_rpg:wand_netherite_aqua", AQUA, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:aqua_splash");
        wand("elemental_wizards_rpg:wand_netherite_terra", TERRA, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:terra_stone_throw");
        wand("elemental_wizards_rpg:wand_netherite_wind", WIND, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:wind_gust");
        wand("paladins:netherite_holy_wand", PRIEST, 3, Qualite.SUPERIEURE, "paladins:heal");
        staff("wizards:staff_netherite_arcane", ARCANE, 3, Qualite.SUPERIEURE, "wizards:arcane_blast");
        staff("wizards:staff_netherite_fire", FIRE, 3, Qualite.SUPERIEURE, "wizards:fire_blast");
        staff("wizards:staff_netherite_frost", FROST, 3, Qualite.SUPERIEURE, "wizards:frostbolt");
        staff("elemental_wizards_rpg:staff_netherite_aqua", AQUA, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:aqua_water_whip");
        staff("elemental_wizards_rpg:staff_netherite_terra", TERRA, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:terra_stone_spear");
        staff("elemental_wizards_rpg:staff_netherite_wind", WIND, 3, Qualite.SUPERIEURE, "elemental_wizards_rpg:wind_air_cutter");
        staff("paladins:netherite_holy_staff", PRIEST, 3, Qualite.SUPERIEURE, "paladins:holy_shock");

        // Crystal and the other tier 4 gems, aether (only registered with the Aether mod or its tweak)
        staff("wizards:staff_crystal_arcane", ARCANE, 4, Qualite.SUPERIEURE, "wizards:arcane_blast");
        staff("wizards:staff_ruby_fire", FIRE, 4, Qualite.SUPERIEURE, "wizards:fire_blast");
        staff("wizards:staff_smaragdant_frost", FROST, 4, Qualite.SUPERIEURE, "wizards:frostbolt");
        staff("wizards:aether_wizard_staff", ARCANE_FIRE_FROST, 4, Qualite.SUPERIEURE, null);
        staff("elemental_wizards_rpg:staff_crystal_aqua", AQUA, 4, Qualite.SUPERIEURE, "elemental_wizards_rpg:aqua_water_whip");
        staff("elemental_wizards_rpg:staff_ruby_terra", TERRA, 4, Qualite.SUPERIEURE, "elemental_wizards_rpg:terra_stone_spear");
        staff("elemental_wizards_rpg:staff_aeternium_wind", WIND, 4, Qualite.SUPERIEURE, "elemental_wizards_rpg:wind_air_cutter");
        staff("elemental_wizards_rpg:staff_aether", AQUA_TERRA_WIND, 4, Qualite.SUPERIEURE, null);
        staff("paladins:ruby_holy_staff", PRIEST, 4, Qualite.SUPERIEURE, "paladins:holy_shock");
        staff("paladins:aether_holy_staff", PRIEST, 4, Qualite.SUPERIEURE, "paladins:holy_shock");

        // Uniques (tier 5): their arsenal:weapon/staff_* spell choice gives their schools
        staff("elemental_wizards_rpg:unique_staff_1", AQUA_TERRA_WIND, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_1", ARCANE_FROST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_2", ARCANE_FIRE, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_3", ARCANE_FIRE, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_4", FIRE_FROST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_5", ARCANE_FROST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_6", ARCANE_FROST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_damage_sw", ARCANE_FIRE_FROST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_heal_1", ARCANE_PRIEST, 5, Qualite.SUPERIEURE, null);
        staff("arsenal:unique_staff_heal_2", PRIEST, 5, Qualite.SUPERIEURE, "paladins:holy_shock");
        staff("arsenal:unique_staff_heal_sw", PRIEST, 5, Qualite.SUPERIEURE, "paladins:holy_shock");

        // Melee weapons: the class of each weapon type, as Rogues & Warriors and Paladins share them out. Golden is
        // outside the loot tiers: it counts as iron. Aether only exists with the Aether mod. Spears and the longsword
        // (archer / generic weapons) take no class spells.
        meleeMateriaux("rogues", "dagger", ROGUE, "flint", "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("rogues", "sickle", ROGUE, "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("rogues", "double_axe", WARRIOR, "stone", "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("rogues", "glaive", WARRIOR, "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("paladins", "claymore", PALADIN, "stone", "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("paladins", "great_hammer", PALADIN, "wooden", "stone", "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeMateriaux("paladins", "mace", PALADIN, "iron", "golden", "diamond", "netherite", "aeternium", "ruby", "aether");
        meleeUniques("dagger", ROGUE);
        meleeUniques("sickle", ROGUE);
        meleeUniques("double_axe", WARRIOR);
        meleeUniques("glaive", WARRIOR);
        meleeUniques("claymore", PALADIN);
        meleeUniques("hammer", PALADIN);
        meleeUniques("mace", PALADIN);
    }

    private ArmesLiees()
    {
    }

    private static void wand(final String id, final String vivier, final int rang, final Qualite qualite, final String natif)
    {
        ARMES.put(id, new Arme(id, vivier, false, rang, qualite, natif, false));
    }

    private static void staff(final String id, final String vivier, final int rang, final Qualite qualite, final String natif)
    {
        ARMES.put(id, new Arme(id, vivier, true, rang, qualite, natif, false));
    }

    private static void meleeMateriaux(final String mod, final String type, final String vivier, final String... materiaux)
    {
        for (final String materiau : materiaux)
        {
            melee(mod + ":" + materiau + "_" + type, vivier, rangMateriau(materiau));
        }
    }

    private static void meleeUniques(final String type, final String vivier)
    {
        for (final String suffixe : List.of("1", "2", "sw"))
        {
            melee("arsenal:unique_" + type + "_" + suffixe, vivier, 5);
        }
    }

    private static void melee(final String id, final String vivier, final int rang)
    {
        ARMES.put(id, new Arme(id, vivier, false, rang, qualiteMelee(rang), null, true));
    }

    /**
     * rpg_series loot tier of a melee material (tags rpg_series:loot_tier/tier_N_weapons); golden has none: as iron.
     */
    public static int rangMateriau(final String materiau)
    {
        return switch (materiau)
        {
            case "flint", "stone", "wooden" -> 0;
            case "iron", "golden" -> 1;
            case "diamond" -> 2;
            case "netherite" -> 3;
            case "aeternium", "ruby", "aether" -> 4;
            default -> throw new IllegalArgumentException("matériau inconnu : " + materiau);
        };
    }

    /**
     * Slots of a melee weapon, the wand and staff ladder by material: tier 0 1, tier 1 2, tier 2 3, tier 3 and up 4.
     */
    public static int emplacementsMelee(final int rang)
    {
        return Math.min(4, Math.max(0, rang) + 1);
    }

    private static Qualite qualiteMelee(final int rang)
    {
        return switch (emplacementsMelee(rang))
        {
            case 1 -> Qualite.MELEE_COMMUNE;
            case 2 -> Qualite.MELEE_FER;
            case 3 -> Qualite.MELEE_DIAMANT;
            default -> Qualite.SUPERIEURE;
        };
    }

    /**
     * Slots for bound spells: novice wand (tier 0) 1, school wand (tiers 1-2) 2, staff up to tier 2: 3, anything from
     * tier 3 (netherite, crystal and the other gems, uniques) 4.
     */
    public static int emplacements(final boolean baton, final int rang)
    {
        if (rang >= 3)
        {
            return 4;
        }
        if (baton)
        {
            return 3;
        }
        return rang <= 0 ? 1 : 2;
    }

    /**
     * Spells that already take a place in the container: the ones in it, plus the one still to be chosen in hand
     * (SPELL_CHOICE), which Spell Engine adds to the container once picked.
     */
    public static int natifs(final int spellIds, final boolean choix)
    {
        return spellIds + (choix ? 1 : 0);
    }

    /**
     * Extra spells of a same tier allowed on top of the first: the pools only have three tiers (2, 3, 4), so a weapon
     * with 4 slots needs a second spell of one tier to fill them.
     */
    public static int extraTierBinding(final int emplacements)
    {
        return emplacements >= 4 ? 1 : 0;
    }

    public static Map<String, Arme> armes()
    {
        return Collections.unmodifiableMap(ARMES);
    }

    public static Optional<Arme> arme(final ResourceLocation item)
    {
        return Optional.ofNullable(ARMES.get(item.toString()));
    }

    public static List<String> viviers()
    {
        return ARMES.values().stream().map(Arme::vivier).distinct().sorted().toList();
    }

    public static void register(final IEventBus modBus)
    {
        Branchement.register(modBus);
    }

    /**
     * Names Spell Engine types: only loaded from {@link #register}, itself only called when Spell Engine is there.
     */
    private static final class Branchement
    {
        private Branchement()
        {
        }

        static void register(final IEventBus modBus)
        {
            // LOWEST: rpg_series and Spell Engine patch these items too; reading the current container only makes sense
            // after them, and nothing patched later can overwrite our pool or slot count
            modBus.addListener(EventPriority.LOWEST, ModifyDefaultComponentsEvent.class, Branchement::modifier);
        }

        private static void modifier(final ModifyDefaultComponentsEvent event)
        {
            int liees = 0;
            int absentes = 0;
            int reconstruites = 0;
            for (final Arme arme : ARMES.values())
            {
                final Optional<Item> trouve = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(arme.id()));
                if (trouve.isEmpty())
                {
                    absentes++;
                    continue;
                }
                final Item item = trouve.get();
                SpellContainer actuel = item.components().get(SpellDataComponents.SPELL_CONTAINER);
                final SpellChoice choix = item.components().get(SpellDataComponents.SPELL_CHOICE);
                boolean aChoix = choix != null && !choix.isEmpty();
                if (actuel == null)
                {
                    // Fallback: the item has no container (another version, or a patch removed it): rebuild the one its
                    // mod declares, from the table
                    actuel = arme.melee() ? SpellContainers.forMeleeWeapon() : SpellContainers.forMagicWeapon();
                    if (arme.natif() != null)
                    {
                        actuel = actuel.withSpellId(ResourceLocation.parse(arme.natif()));
                    }
                    aChoix = aChoix || arme.choix();
                    reconstruites++;
                }
                if (aChoix != arme.choix())
                {
                    InterregneMod.LOGGER.warn("L'Interregne RPG: {} {} de choix de sort, la table dit l'inverse", arme.id(), aChoix ? "porte" : "n'a pas");
                }
                final SpellContainer lie = lier(actuel, arme, aChoix);
                event.modify(item, builder -> builder.set(SpellDataComponents.SPELL_CONTAINER, lie));
                liees++;
            }
            InterregneMod.LOGGER.info("L'Interregne RPG: {} armes liables ({} absentes du jeu, {} conteneurs reconstruits)", liees, absentes, reconstruites);
        }

        private static SpellContainer lier(final SpellContainer actuel, final Arme arme, final boolean choix)
        {
            final int dejaLa = actuel.spell_ids() == null ? 0 : actuel.spell_ids().size();
            final int emplacements = arme.emplacements();
            final SpellContainer avecVivier = actuel.withBindingPool(arme.tag()).withMaxSpellCount(natifs(dejaLa, choix) + emplacements);
            final int extra = Math.max(avecVivier.extra_tier_binding(), extraTierBinding(emplacements));
            return new SpellContainer(avecVivier.access(), avecVivier.access_param(), avecVivier.pool(), avecVivier.slot(),
              avecVivier.max_spell_count(), avecVivier.spell_ids(), extra);
        }
    }
}
