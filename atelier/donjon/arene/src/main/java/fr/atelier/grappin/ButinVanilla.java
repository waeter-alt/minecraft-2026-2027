// [claude-build] Le butin vanilla qui s'ajoute aux objets Wizard RPG (demandes de Luca, 2026-12-18 : « rajoute aussi des minerais », « du stuff
// vanilla mais enchante (les enchantements aleatoires, systeme de rarete) », « rajoute aussi les outils »). Dans chaque rarete, le tirage choisit
// d'abord une famille (PART_RPG / PART_EQUIPEMENT / PART_MINERAIS), puis l'objet : l'equipement est enchante au hasard a chaque tirage, d'une
// force qui suit la rarete ; les minerais sortent par lots. Chances par rarete inchangees (ButinLogique, 60/25/12/3).
// La rarete d'un objet vanilla ne se lit pas a l'objet (une epee en fer peut etre commune ou rare) : les copies montrees par la roue portent
// la marque custom_data « donjon_rarete » (marquer) ; l'objet donne au joueur ne la porte pas, pour s'empiler avec les autres.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import fr.atelier.grappin.ButinLogique.Rarete;

public final class ButinVanilla {
    /** Sur 100, dans une rarete : objet Wizard RPG, equipement vanilla enchante, lot de minerais. */
    static final int PART_RPG = 50, PART_EQUIPEMENT = 30, PART_MINERAIS = 20;

    public record Lot(Item objet, int min, int max) {
    }

    /** Force d'enchantement (niveaux de table) et nombre minimal d'enchantements, par rarete. */
    record Force(int min, int max, int enchantements) {
    }

    static final Map<Rarete, Force> FORCES = Map.of(
            Rarete.COMMUN, new Force(5, 10, 1),
            Rarete.RARE, new Force(15, 20, 1),
            Rarete.EPIQUE, new Force(25, 30, 2),
            Rarete.LEGENDAIRE, new Force(35, 45, 3));

    static final Map<Rarete, List<Lot>> MINERAIS = Map.of(
            Rarete.COMMUN, List.of(new Lot(Items.COAL, 8, 16), new Lot(Items.RAW_IRON, 8, 16), new Lot(Items.RAW_COPPER, 8, 16)),
            Rarete.RARE, List.of(new Lot(Items.RAW_GOLD, 6, 12), new Lot(Items.LAPIS_LAZULI, 6, 12), new Lot(Items.REDSTONE, 6, 12)),
            Rarete.EPIQUE, List.of(new Lot(Items.DIAMOND, 2, 4), new Lot(Items.EMERALD, 2, 4)),
            Rarete.LEGENDAIRE, List.of(new Lot(Items.ANCIENT_DEBRIS, 1, 2)));

    private static List<Item> panoplie(Item... objets) {
        return List.of(objets);
    }

    private static final List<Item> FER = panoplie(Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE,
            Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
    private static final List<Item> OR = panoplie(Items.GOLDEN_SWORD, Items.GOLDEN_AXE, Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE,
            Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS);
    private static final List<Item> DIAMANT = panoplie(Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL,
            Items.DIAMOND_HOE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
    private static final List<Item> NETHERITE = panoplie(Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.NETHERITE_PICKAXE,
            Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS,
            Items.NETHERITE_BOOTS);
    /** Sans matiere : arc, arbalete, trident, masse, canne a peche, cisailles, bouclier. */
    private static final List<Item> DIVERS = panoplie(Items.BOW, Items.CROSSBOW, Items.TRIDENT, Items.MACE, Items.FISHING_ROD, Items.SHEARS,
            Items.SHIELD);

    static final Map<Rarete, List<Item>> EQUIPEMENT = Map.of(
            Rarete.COMMUN, concat(FER, OR, DIVERS),
            Rarete.RARE, concat(FER, DIAMANT, DIVERS),
            Rarete.EPIQUE, concat(DIAMANT, DIVERS),
            Rarete.LEGENDAIRE, concat(NETHERITE, DIVERS));

    @SafeVarargs
    private static List<Item> concat(List<Item>... listes) {
        List<Item> l = new ArrayList<>();
        for (List<Item> x : listes) {
            l.addAll(x);
        }
        return List.copyOf(l);
    }

    private ButinVanilla() {
    }

    /** Un lot de minerais de cette rarete (quantite au hasard dans le lot). */
    static ItemStack minerai(Rarete r, RandomSource hasard) {
        List<Lot> lots = MINERAIS.get(r);
        Lot l = lots.get(hasard.nextInt(lots.size()));
        return new ItemStack(l.objet, l.min + hasard.nextInt(l.max - l.min + 1));
    }

    /** Une piece d'equipement de cette rarete, enchantee au hasard (jamais deux fois la meme chose). */
    static ItemStack equipement(Rarete r, RandomSource hasard, RegistryAccess registres) {
        List<Item> liste = EQUIPEMENT.get(r);
        return enchanter(new ItemStack(liste.get(hasard.nextInt(liste.size()))), r, hasard, registres);
    }

    /** Comme la table d'enchantement, a la force de la rarete ; on garde le meilleur de quelques essais pour atteindre le nombre voulu. */
    static ItemStack enchanter(ItemStack base, Rarete r, RandomSource hasard, RegistryAccess registres) {
        Force f = FORCES.get(r);
        ItemStack meilleur = base;
        for (int essai = 0; essai < 12; essai++) {
            int niveau = f.min + hasard.nextInt(f.max - f.min + 1);
            ItemStack e = EnchantmentHelper.enchantItem(hasard, base.copy(), niveau, registres, Optional.empty());
            if (nombre(e) > nombre(meilleur)) {
                meilleur = e;
            }
            if (nombre(meilleur) >= f.enchantements) {
                break;
            }
        }
        if (nombre(meilleur) == 0) {
            meilleur = auHasard(base, r, hasard, registres);       // cisailles, bouclier : la table ne les enchante pas
        }
        return meilleur;
    }

    /** Comme enchant_randomly : des enchantements compatibles avec l'objet, au hasard, plus forts aux raretes hautes. */
    private static ItemStack auHasard(ItemStack base, Rarete r, RandomSource hasard, RegistryAccess registres) {
        ItemStack e = base.copy();
        List<Holder<Enchantment>> possibles = new ArrayList<>();
        registres.registryOrThrow(Registries.ENCHANTMENT).holders().forEach(h -> {
            if (h.value().canEnchant(e) && !h.is(net.minecraft.tags.EnchantmentTags.CURSE)) {
                possibles.add(h);
            }
        });
        int voulu = FORCES.get(r).enchantements;
        for (int k = 0; k < voulu && !possibles.isEmpty(); k++) {
            Holder<Enchantment> h = possibles.remove(hasard.nextInt(possibles.size()));
            int max = h.value().getMaxLevel();
            int niveau = r == Rarete.LEGENDAIRE ? max : 1 + hasard.nextInt(Math.max(1, Math.min(max, 1 + r.ordinal())));
            e.enchant(h, Math.min(max, niveau));
        }
        return e;
    }

    static int nombre(ItemStack o) {
        return o.getEnchantments().size();
    }

    /** Copie pour la roue, marquee de sa rarete (lue par Butin.rarete). */
    static ItemStack marquer(ItemStack o, Rarete r) {
        ItemStack m = o.copy();
        CompoundTag t = new CompoundTag();
        t.putString("donjon_rarete", r.nom);
        CustomData.update(DataComponents.CUSTOM_DATA, m, d -> d.merge(t));
        return m;
    }

    static Rarete marque(ItemStack o) {
        CustomData d = o.get(DataComponents.CUSTOM_DATA);
        if (d == null) {
            return null;
        }
        String nom = d.copyTag().getString("donjon_rarete");
        for (Rarete r : ButinLogique.RARETES) {
            if (r.nom.equals(nom)) {
                return r;
            }
        }
        return null;
    }
}
