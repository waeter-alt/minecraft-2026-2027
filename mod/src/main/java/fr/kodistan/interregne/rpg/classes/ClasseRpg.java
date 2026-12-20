package fr.kodistan.interregne.rpg.classes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * The eight classes of the class screen (first press on K), shared by client and server. Data copied from the
 * validated mock-up's {@code build_classes.py}; the kit is the one free outfit each player receives once.
 */
public enum ClasseRpg
{
    ARCANE("arcane", "Mage arcanique", "Arcanes", "Voie des arcanes", 0xC86BFF,
      "Tu tires des salves d'énergie et tu te téléportes hors de danger.", List.of("À distance", "Dégâts"),
      "qr4fdarqqqm5ifoa", "arcane_root", "wizards:wizard_robe", "wizards:wand_arcane", 1, 0,
      new Sort("wizards:arcane_bolt", "Trait arcanique", "Un trait d'énergie."),
      List.of(new Sort("wizards:arcane_missile", "Projectiles arcaniques", "Un flux de projectiles qui transpercent."),
        new Sort("wizards:arcane_beam", "Rayon arcanique", "Un rayon continu."),
        new Sort("wizards:arcane_blink", "Transfert", "Te téléporte droit devant toi.")),
      List.of(new Tenue("wizards:wizard_robe", "wizards:wand_arcane"), new Tenue("wizards:arcane_robe", "wizards:staff_arcane"),
        new Tenue("wizards:netherite_arcane_robe", "wizards:staff_netherite_arcane"))),
    FEU("feu", "Mage de feu", "Feu", "Voie du feu", 0xFF7A2A,
      "Tu brûles tout de loin : boules de feu, météores, murs de flammes.", List.of("À distance", "Dégâts de zone"),
      "m1pc5vz73nx4b28c", "fire_root", "wizards:wizard_robe", "wizards:wand_fire", 1, 0,
      new Sort("wizards:fireball", "Boule de feu", "Frappe et enflamme la cible."),
      List.of(new Sort("wizards:fire_breath", "Souffle de feu", "Brûle tout devant toi."),
        new Sort("wizards:fire_meteor", "Météore", "Des météores s'écrasent sur la cible."),
        new Sort("wizards:fire_wall", "Mur de flammes", "Brûle ceux qui le traversent.")),
      List.of(new Tenue("wizards:wizard_robe", "wizards:wand_fire"), new Tenue("wizards:fire_robe", "wizards:staff_fire"),
        new Tenue("wizards:netherite_fire_robe", "wizards:staff_netherite_fire"))),
    GIVRE("givre", "Mage de givre", "Givre", "Voie du givre", 0x6FD3FF,
      "Tu ralentis, tu gèles, puis tu frappes ceux qui ne bougent plus.", List.of("À distance", "Contrôle"),
      "akyr8k2dv9xsy70c", "frost_root", "wizards:wizard_robe", "wizards:wand_frost", 1, 0,
      new Sort("wizards:frost_shard", "Éclat de givre", "Un éclat qui peut ricocher."),
      List.of(new Sort("wizards:frost_nova", "Nova de givre", "Gèle les ennemis autour de toi."),
        new Sort("wizards:frost_shield", "Bouclier de givre", "Arrête les coups, mais te ralentit."),
        new Sort("wizards:frost_blizzard", "Blizzard", "Une pluie d'éclats qui ralentit.")),
      List.of(new Tenue("wizards:wizard_robe", "wizards:wand_frost"), new Tenue("wizards:frost_robe", "wizards:staff_frost"),
        new Tenue("wizards:netherite_frost_robe", "wizards:staff_netherite_frost"))),
    ARCHER("archer", "Archer", "Archer", "Voie de l'archer", 0x6FCF4A,
      "Tu restes loin et tu enchaînes les flèches qui étourdissent.", List.of("À distance", "Dégâts"),
      "418rsvnd17egwkse", "archer_root", "archers:archer_armor", "archers:composite_longbow", 1, 64,
      null,
      List.of(new Sort("skill_tree_rpgs:archer_tier_1_passive_1", "Tir de concussion", "Une flèche peut étourdir la cible."),
        new Sort("def:weapon_bow_passive_2", "Flèche empoisonnée", "Un tir à l'arc peut empoisonner."),
        new Sort("skill_tree_rpgs:archer_tier_3_passive_1", "Surcharge", "Un tir plus lent qui fait 200 % de dégâts."),
        new Sort("skill_tree_rpgs:archer_tier_3_passive_2", "Déviation", "Sous la moitié de ta vie, tu pares.")),
      List.of(new Tenue("archers:archer_armor", "archers:composite_longbow"), new Tenue("archers:ranger_armor", "archers:royal_longbow"),
        new Tenue("archers:netherite_ranger_armor", "archers:netherite_longbow"))),
    PALADIN("paladin", "Paladin", "Paladin", "Voie du paladin", 0xFFD45A,
      "Tu encaisses devant, épée en main, et tu soignes tes alliés.", List.of("Au contact", "Protection"),
      "tdimeso8ajcwiygp", "paladin_root", "paladins:paladin_armor", "paladins:iron_claymore", 1, 0,
      new Sort("rpg_series:flurry", "Rafale", "Une série de coups de plus en plus vite."),
      List.of(new Sort("paladins:flash_heal", "Soin rapide", "Te soigne, ou soigne un allié."),
        new Sort("paladins:divine_protection", "Protection divine", "Arrête les prochaines attaques."),
        new Sort("paladins:battle_banner", "Bannière de combat", "Tes alliés proches frappent plus vite.")),
      List.of(new Tenue("paladins:paladin_armor", "paladins:iron_claymore"), new Tenue("paladins:crusader_armor", "paladins:diamond_claymore"),
        new Tenue("paladins:netherite_crusader_armor", "paladins:netherite_claymore"))),
    PRETRE("pretre", "Prêtre", "Prêtre", "Voie de la lumière", 0xFFE9A8,
      "Tu gardes tout le monde en vie, toi compris.", List.of("À distance", "Soins"),
      "ov6ag9tjdhsmldil", "priest_root", "paladins:priest_robe", "paladins:holy_wand", 1, 0,
      new Sort("paladins:heal", "Soin", "Te soigne, ou soigne un allié."),
      List.of(new Sort("paladins:holy_beam", "Lumière sacrée", "Soigne tes alliés, blesse tes ennemis."),
        new Sort("paladins:circle_of_healing", "Cercle de soin", "Soigne tout le monde autour de toi."),
        new Sort("paladins:barrier", "Barrière", "Un dôme qui protège ton groupe.")),
      List.of(new Tenue("paladins:priest_robe", "paladins:holy_wand"), new Tenue("paladins:prior_robe", "paladins:diamond_holy_staff"),
        new Tenue("paladins:netherite_prior_robe", "paladins:netherite_holy_staff"))),
    VOLEUR("voleur", "Voleur", "Voleur", "Voie du voleur", 0xE0527E,
      "Tu surgis dans le dos, tu frappes vite, tu disparais.", List.of("Au contact", "Dégâts"),
      "63gwys64onqg00ry", "rogue_root", "rogues:rogue_armor", "rogues:iron_dagger", 2, 0,
      new Sort("rpg_series:fan_of_knives", "Pluie de lames", "Des lames en éventail qui rebondissent."),
      List.of(new Sort("rogues:shock_powder", "Poudre de choc", "Étourdit les ennemis proches."),
        new Sort("rogues:shadow_step", "Pas de l'ombre", "Te place derrière ta cible."),
        new Sort("rogues:vanish", "Disparition", "Te rend furtif jusqu'à ta prochaine action.")),
      List.of(new Tenue("rogues:rogue_armor", "rogues:iron_dagger"), new Tenue("rogues:assassin_armor", "rogues:diamond_dagger"),
        new Tenue("rogues:netherite_assassin_armor", "rogues:netherite_dagger"))),
    GUERRIER("guerrier", "Guerrier", "Guerrier", "Voie du guerrier", 0xFF5A44,
      "Tu fonces dans le tas et tu tournoies.", List.of("Au contact", "Dégâts"),
      "e5ljj7jx6pmdjatf", "warrior_root", "rogues:warrior_armor", "rogues:iron_double_axe", 1, 0,
      new Sort("rpg_series:whirlwind", "Tourbillon", "Tourne et frappe tout autour de toi."),
      List.of(new Sort("rogues:throw", "Lancer fracassant", "Ton arme vole et abîme l'armure."),
        new Sort("rogues:charge", "Charge", "Plus rapide, et rien ne te freine."),
        new Sort("rogues:mortal_strike", "Frappe mortelle", "Une frappe aérienne qui fait saigner.")),
      List.of(new Tenue("rogues:warrior_armor", "rogues:iron_double_axe"), new Tenue("rogues:berserker_armor", "rogues:diamond_double_axe"),
        new Tenue("rogues:netherite_berserker_armor", "rogues:netherite_double_axe")));

    /** A spell shown on the class card: {@code icone} is the spell id (or {@code def:<definition>} for a tree passive). */
    public record Sort(String icone, String nom, String description)
    {
    }

    /** One of the three looks (Débutant, Intermédiaire, Avancé): armour prefix (add {@code _head}…) and weapon id. */
    public record Tenue(String armure, String arme)
    {
    }

    /** Armour piece suffixes, in kit order. */
    public static final List<String> PIECES = List.of("head", "chest", "legs", "feet");

    public final String id;
    public final String nom;
    public final String court;
    public final String voie;
    /** ARGB, opaque. */
    public final int couleur;
    public final String phrase;
    public final List<String> tags;
    /** Puffish skill id of this class's root in {@code skill_tree_rpgs:class_skills}. */
    public final String racine;
    /** Puffish definition of that root ("arcane_root"…). */
    public final String definitionRacine;
    /** Armour id prefix, e.g. "wizards:wizard_robe". */
    public final String armure;
    public final String arme;
    public final int nbArmes;
    public final int fleches;
    public final Sort natif;
    public final List<Sort> sorts;
    public final List<Tenue> tenues;

    ClasseRpg(final String id, final String nom, final String court, final String voie, final int rgb, final String phrase, final List<String> tags,
      final String racine, final String definitionRacine, final String armure, final String arme, final int nbArmes, final int fleches,
      final Sort natif, final List<Sort> sorts, final List<Tenue> tenues)
    {
        this.id = id;
        this.nom = nom;
        this.court = court;
        this.voie = voie;
        this.couleur = rgb | 0xFF000000;
        this.phrase = phrase;
        this.tags = tags;
        this.racine = racine;
        this.definitionRacine = definitionRacine;
        this.armure = armure;
        this.arme = arme;
        this.nbArmes = nbArmes;
        this.fleches = fleches;
        this.natif = natif;
        this.sorts = sorts;
        this.tenues = tenues;
    }

    /** Null when unknown (a forged packet, an empty string). */
    public static ClasseRpg parId(final String id)
    {
        for (final ClasseRpg c : values())
        {
            if (c.id.equals(id))
            {
                return c;
            }
        }
        return null;
    }

    /**
     * Item ids of the kit in order head, chest, legs, feet, weapon(s), arrows. The rogue's two daggers are two entries
     * (daggers don't stack), the archer's arrows one entry of 64 (see {@link #kit()}).
     */
    public List<String> kitIds()
    {
        final List<String> ids = new ArrayList<>();
        for (final String piece : PIECES)
        {
            ids.add(armure + "_" + piece);
        }
        for (int i = 0; i < nbArmes; i++)
        {
            ids.add(arme);
        }
        if (fleches > 0)
        {
            ids.add("minecraft:arrow");
        }
        return ids;
    }

    /**
     * Fresh stacks: 5 (armour + weapon), 6 for the rogue (two daggers) and the archer (bow + 64 arrows). An item whose
     * mod is missing comes back empty.
     */
    public List<ItemStack> kit()
    {
        final List<ItemStack> piles = new ArrayList<>();
        for (final String id : kitIds())
        {
            final Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR);
            piles.add(new ItemStack(item, id.equals("minecraft:arrow") ? fleches : 1));
        }
        return piles;
    }
}
