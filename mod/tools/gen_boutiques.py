"""
Écrit les catalogues des vendeurs de la cité impériale (data/interregne/cite_shops/<vendeur>.json).

Les prix vivent ici, en un seul endroit : gammes de matériaux par classe, enchantements, potions, plats. Pour changer
l'équilibrage on retouche ce fichier puis on relance :

    python -I -X utf8 mod/tools/gen_boutiques.py

Les objets des mods du pack sont vérifiés contre mod/src/test/resources/objets_du_pack.txt (extrait des fichiers de
langue des jars, MineColonies par tools/extraire_objets_minecolonies.py) ; les objets vanilla sont vérifiés par
ShopCatalogTest. Les sacs à dos de Sophisticated Backpacks ne
sont pas dans la liste (leur jar n'est pas dans le dépôt) : leurs identifiants sont ceux de la version 3 du mod.
"""
import json
import os
import sys

ICI = os.path.dirname(os.path.abspath(__file__))
MOD = os.path.dirname(ICI)
SORTIE = os.path.join(MOD, "src", "main", "resources", "data", "interregne", "cite_shops")
PACK = set(open(os.path.join(MOD, "src", "test", "resources", "objets_du_pack.txt"), encoding="utf-8").read().split())
SOPHISTICATED = {"sophisticatedbackpacks:" + n for n in (
    "backpack", "copper_backpack", "iron_backpack", "gold_backpack", "diamond_backpack", "netherite_backpack",
    "upgrade_base", "pickup_upgrade", "magnet_upgrade", "feeding_upgrade", "crafting_upgrade", "stack_upgrade_tier_1",
    "jukebox_upgrade")}
ERREURS = []


def objet_connu(objet):
    ns = objet.split(":")[0]
    if ns in ("minecraft", "interregne"):
        return True
    return objet in PACK or objet in SOPHISTICATED


def o(objet, prix, cat, quantite=None, stock=None, reappro=None, composants=None):
    if not objet_connu(objet):
        ERREURS.append("objet inconnu du pack : " + objet)
    ligne = {"objet": objet}
    if quantite:
        ligne["quantite"] = quantite
    if composants:
        ligne["composants"] = composants
    ligne["prix"] = prix
    if stock is not None:
        ligne["stock"] = stock
        ligne["reappro_minutes"] = reappro or 60
    ligne["categorie"] = cat
    return ligne


def rare(objet, prix, cat, stock=1, reappro=240):
    """Une pièce de légende : une ou deux en rayon, qui reviennent des heures plus tard."""
    return o(objet, prix, cat, stock=stock, reappro=reappro)


def armure(prefixe, cat, prix, sorte="armor"):
    """Les quatre pièces d'une armure : prix = (casque, plastron, jambières, bottes)."""
    tete, torse, jambes, pieds = prix
    return [o(f"{prefixe}_{sorte}_head", tete, cat), o(f"{prefixe}_{sorte}_chest", torse, cat),
            o(f"{prefixe}_{sorte}_legs", jambes, cat), o(f"{prefixe}_{sorte}_feet", pieds, cat)]


def rachat(objet, quantite, prix):
    return {"objet": objet, "quantite": quantite, "prix": prix}


# Trois paliers d'armure, partout les mêmes : de quoi comparer les classes entre elles
T1 = (130, 220, 180, 110)
T2 = (720, 1180, 950, 580)
T3 = (2900, 4600, 3700, 2300)


# --------------------------------------------------------------------------------------------------------------------
# Les lignes vanilla reprises à la main dans les catalogues du sud (cebd0c04, catégories en d17d4f2d), en fin de liste pour
# ne pas décaler les stocks en cours : le générateur les réécrit telles quelles.
REPRISES = {
    "armurier": [
        {'objet': 'minecraft:iron_axe', 'prix': 100, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:shield', 'composants': {'minecraft:custom_name': '"Écu de la garde"'}, 'prix': 300, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:leather_helmet', 'prix': 40, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:leather_chestplate', 'prix': 70, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:leather_leggings', 'prix': 60, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:leather_boots', 'prix': 35, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:iron_helmet', 'prix': 100, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:iron_chestplate', 'prix': 160, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:iron_leggings', 'prix': 140, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:iron_boots', 'prix': 80, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:diamond_helmet', 'prix': 400, 'stock': 3, 'reappro_minutes': 60, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:diamond_chestplate', 'prix': 640, 'stock': 3, 'reappro_minutes': 60, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:diamond_leggings', 'prix': 560, 'stock': 3, 'reappro_minutes': 60, 'categorie': 'Guerrier'},
        {'objet': 'minecraft:diamond_boots', 'prix': 320, 'stock': 3, 'reappro_minutes': 60, 'categorie': 'Guerrier'},
        {'objet': 'interregne:mannequin_armure', 'prix': 180, 'categorie': 'Guerrier'},
        {'objet': 'interregne:cible_tir', 'prix': 80, 'categorie': 'Archer'},
    ],
    "mage": [
        {'objet': 'minecraft:amethyst_shard', 'quantite': 8, 'prix': 40, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:lapis_lazuli', 'quantite': 16, 'prix': 48, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:ender_pearl', 'quantite': 2, 'prix': 140, 'stock': 6, 'reappro_minutes': 30, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:glowstone_dust', 'quantite': 8, 'prix': 50, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:end_rod', 'quantite': 4, 'prix': 60, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:book', 'quantite': 3, 'prix': 36, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:spyglass', 'prix': 90, 'categorie': 'Divers'},
        {'objet': 'minecraft:purple_wool', 'quantite': 16, 'prix': 64, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:magenta_wool', 'quantite': 16, 'prix': 64, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:white_wool', 'quantite': 16, 'prix': 48, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:string', 'quantite': 16, 'prix': 24, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:purple_candle', 'quantite': 4, 'prix': 24, 'categorie': 'Matériaux'},
        {'objet': 'minecraft:shears', 'prix': 40, 'categorie': 'Divers'},
        {'objet': 'interregne:livre_flottant', 'prix': 220, 'categorie': 'Divers'},
    ],
    "joaillier": [
        {'objet': 'minecraft:gold_ingot', 'quantite': 4, 'prix': 40, 'categorie': 'Gemmes'},
        {'objet': 'minecraft:lapis_lazuli', 'quantite': 16, 'prix': 48, 'categorie': 'Gemmes'},
        {'objet': 'minecraft:quartz', 'quantite': 8, 'prix': 32, 'categorie': 'Gemmes'},
        {'objet': 'minecraft:amethyst_block', 'prix': 120, 'categorie': 'Gemmes'},
        {'objet': 'minecraft:spyglass', 'prix': 90, 'categorie': 'Atelier'},
        {'objet': 'interregne:gemme_geante', 'prix': 250, 'categorie': 'Divers'},
        {'objet': 'interregne:enseigne_gemme', 'prix': 60, 'categorie': 'Divers'},
    ],
}


def armurier():
    offres = []
    c = "Guerrier"
    offres += [o("minecraft:iron_sword", 120, c), o("minecraft:shield", 90, c), o("rogues:stone_double_axe", 60, c),
               o("rogues:iron_double_axe", 190, c), o("rogues:iron_glaive", 210, c), o("minecraft:diamond_sword", 800, c),
               o("rogues:diamond_double_axe", 980, c), o("rogues:diamond_glaive", 1050, c),
               o("rogues:netherite_double_axe", 3700, c), o("rogues:netherite_glaive", 3900, c)]
    offres += armure("rogues:warrior", c, T1) + armure("rogues:berserker", c, T2) + armure("rogues:netherite_berserker", c, T3)
    c = "Voleur"
    offres += [o("rogues:flint_dagger", 35, c), o("rogues:iron_dagger", 150, c), o("rogues:iron_sickle", 170, c),
               o("rogues:golden_dagger", 210, c), o("rogues:golden_sickle", 230, c), o("rogues:diamond_dagger", 860, c),
               o("rogues:diamond_sickle", 920, c), o("rogues:netherite_dagger", 3300, c), o("rogues:netherite_sickle", 3500, c)]
    offres += armure("rogues:rogue", c, (120, 200, 170, 100)) + armure("rogues:assassin", c, (680, 1100, 900, 540)) \
        + armure("rogues:netherite_assassin", c, (2800, 4400, 3500, 2200))
    c = "Paladin"
    offres += [o("paladins:stone_claymore", 80, c), o("paladins:iron_claymore", 230, c), o("paladins:iron_mace", 180, c),
               o("paladins:iron_great_hammer", 270, c), o("paladins:iron_kite_shield", 140, c),
               o("paladins:diamond_claymore", 1150, c), o("paladins:diamond_mace", 920, c), o("paladins:diamond_great_hammer", 1250, c),
               o("paladins:diamond_kite_shield", 760, c), o("paladins:ruby_claymore", 2000, c), o("paladins:ruby_mace", 1700, c),
               o("paladins:ruby_great_hammer", 2200, c), o("paladins:ruby_kite_shield", 1500, c),
               o("paladins:netherite_claymore", 4300, c), o("paladins:netherite_mace", 3600, c),
               o("paladins:netherite_great_hammer", 4700, c), o("paladins:netherite_kite_shield", 3100, c)]
    offres += armure("paladins:paladin", c, (140, 230, 190, 115)) + armure("paladins:crusader", c, (760, 1220, 1000, 610)) \
        + armure("paladins:netherite_crusader", c, (3000, 4800, 3900, 2400))
    c = "Archer"
    offres += [o("minecraft:bow", 60, c), o("minecraft:crossbow", 85, c), o("archers:flint_spear", 45, c), o("archers:iron_spear", 170, c),
               o("archers:golden_spear", 210, c), o("archers:composite_longbow", 320, c), o("archers:mechanic_shortbow", 420, c),
               o("archers:heavy_crossbow", 280, c), o("archers:rapid_crossbow", 250, c), o("archers:crystal_shortbow", 650, c),
               o("archers:crystal_longbow", 800, c), o("archers:diamond_spear", 950, c), o("archers:royal_longbow", 1200, c),
               o("archers:ruby_spear", 1500, c), o("archers:ruby_rapid_crossbow", 1600, c), o("archers:ruby_heavy_crossbow", 1700, c),
               o("archers:netherite_spear", 3700, c), o("archers:netherite_shortbow", 3600, c), o("archers:netherite_longbow", 4000, c),
               o("archers:netherite_rapid_crossbow", 3900, c), o("archers:netherite_heavy_crossbow", 4200, c),
               o("archers:small_quiver", 90, c), o("archers:medium_quiver", 260, c), o("archers:large_quiver", 650, c),
               o("archers:auto_fire_hook", 400, c)]
    offres += armure("archers:archer", c, (125, 210, 175, 105)) + armure("archers:ranger", c, (700, 1150, 950, 560)) \
        + armure("archers:netherite_ranger", c, (2800, 4400, 3600, 2200))
    c = "Munitions"
    offres += [o("minecraft:arrow", 30, c, quantite=32), o("minecraft:arrow", 90, c, quantite=64),
               o("minecraft:spectral_arrow", 60, c, quantite=16, stock=12, reappro=30),
               o("minecraft:firework_rocket", 40, c, quantite=16)]
    offres += REPRISES["armurier"]
    return {"nom": "Armurier", "offres": offres, "rachat": [
        rachat("minecraft:iron_ingot", 16, 48), rachat("minecraft:gold_ingot", 8, 80), rachat("minecraft:diamond", 2, 120),
        rachat("minecraft:leather", 8, 16), rachat("minecraft:coal", 16, 24), rachat("minecraft:flint", 16, 12),
        rachat("minecraft:bone", 16, 14), rachat("minecraft:string", 16, 14), rachat("minecraft:feather", 16, 10)]}


def mage():
    offres = []
    c = "Mage"
    offres += [o("wizards:wand_novice", 70, c), o("wizards:staff_wizard", 240, c)]
    for ecole in ("arcane", "fire", "frost"):
        offres += [o(f"wizards:wand_{ecole}", 420, c), o(f"wizards:staff_{ecole}", 650, c)]
    offres += [o("wizards:staff_crystal_arcane", 1500, c), o("wizards:staff_ruby_fire", 1700, c), o("wizards:staff_smaragdant_frost", 1700, c)]
    for ecole in ("arcane", "fire", "frost"):
        offres += [o(f"wizards:wand_netherite_{ecole}", 3300, c), o(f"wizards:staff_netherite_{ecole}", 4200, c)]
    offres += armure("wizards:wizard", c, (125, 210, 175, 105), "robe")
    for ecole in ("arcane", "fire", "frost"):
        offres += armure(f"wizards:{ecole}", c, T2, "robe")
    for ecole in ("arcane", "fire", "frost"):
        offres += armure(f"wizards:netherite_{ecole}", c, T3, "robe")
    c = "Élémentaliste"
    offres += [o("elemental_wizards_rpg:wand_clay", 80, c), o("elemental_wizards_rpg:wand_feather", 120, c), o("elemental_wizards_rpg:wand_kelp", 140, c)]
    for el in ("wind", "aqua", "terra"):
        offres += [o(f"elemental_wizards_rpg:wand_{el}", 430, c), o(f"elemental_wizards_rpg:staff_{el}", 680, c)]
    offres += [o("elemental_wizards_rpg:staff_elemental", 1100, c),
               o("elemental_wizards_rpg:staff_crystal_aqua", 1550, c), o("elemental_wizards_rpg:staff_ruby_terra", 1750, c)]
    for el in ("wind", "aqua", "terra"):
        offres += [o(f"elemental_wizards_rpg:wand_netherite_{el}", 3400, c), o(f"elemental_wizards_rpg:staff_netherite_{el}", 4300, c)]
    offres += [o(f"elemental_wizards_rpg:kelp_{p}", x, c) for p, x in zip(("head", "chest", "legs", "feet"), T1)]
    for jeu in ("hurricane", "mountain", "ocean"):
        offres += armure(f"elemental_wizards_rpg:{jeu}", c, T2, "robe")
    for jeu in ("wind", "kelp", "dripstone"):
        offres += [o(f"elemental_wizards_rpg:netherite_{jeu}_{p}", x, c) for p, x in zip(("head", "chest", "legs", "feet"), T3)]
    c = "Prêtre"
    offres += [o("paladins:acolyte_wand", 90, c), o("paladins:holy_wand", 150, c), o("paladins:holy_staff", 260, c),
               o("paladins:diamond_holy_wand", 950, c), o("paladins:diamond_holy_staff", 1050, c), o("paladins:ruby_holy_staff", 1800, c),
               o("paladins:netherite_holy_wand", 3500, c), o("paladins:netherite_holy_staff", 3900, c)]
    offres += armure("paladins:priest", c, T1, "robe") + armure("paladins:prior", c, T2, "robe") + armure("paladins:netherite_prior", c, T3, "robe")
    c = "Runes"
    offres += [o("runes:arcane_stone", 60, c, quantite=16), o("runes:fire_stone", 90, c, quantite=16), o("runes:frost_stone", 90, c, quantite=16),
               o("runes:lightning_stone", 90, c, quantite=16), o("runes:healing_stone", 80, c, quantite=16), o("runes:soul_stone", 140, c, quantite=16),
               o("runes:small_rune_pouch", 160, c), o("runes:medium_rune_pouch", 520, c), o("runes:large_rune_pouch", 1400, c),
               o("runes:crafting_altar", 800, c)]
    c = "Oblivion"
    offres += [o("skill_tree_rpgs:orb_of_oblivion", 2500, c), o("minecraft:experience_bottle", 140, c, quantite=8)]
    offres += REPRISES["mage"]
    return {"nom": "Mage", "offres": offres, "rachat": [
        rachat("minecraft:amethyst_shard", 8, 24), rachat("minecraft:lapis_lazuli", 16, 40), rachat("minecraft:glowstone_dust", 16, 24),
        rachat("minecraft:redstone", 16, 18), rachat("minecraft:ender_pearl", 2, 60), rachat("minecraft:blaze_rod", 2, 40),
        rachat("minecraft:quartz", 16, 32)]}


# (enchantement, [(niveau, prix)]) par rayon
ENCHANTEMENTS = {
    "Armes": [("sharpness", [(3, 320), (4, 700), (5, 1500)]), ("smite", [(3, 200), (5, 900)]), ("bane_of_arthropods", [(3, 180), (5, 800)]),
              ("fire_aspect", [(1, 180), (2, 420)]), ("knockback", [(1, 90), (2, 240)]), ("looting", [(1, 250), (2, 550), (3, 1100)]),
              ("sweeping_edge", [(1, 100), (2, 240), (3, 520)])],
    "Armures": [("protection", [(2, 260), (3, 480), (4, 950)]), ("fire_protection", [(3, 300), (4, 600)]), ("blast_protection", [(3, 300), (4, 600)]),
                ("projectile_protection", [(3, 300), (4, 600)]), ("feather_falling", [(3, 350), (4, 650)]), ("thorns", [(2, 300), (3, 600)]),
                ("respiration", [(2, 250), (3, 480)]), ("aqua_affinity", [(1, 300)]), ("depth_strider", [(2, 300), (3, 600)]),
                ("frost_walker", [(1, 350), (2, 700)]), ("soul_speed", [(2, 500), (3, 1000)]), ("swift_sneak", [(2, 600), (3, 1200)])],
    "Outils": [("efficiency", [(3, 300), (4, 650), (5, 1400)]), ("fortune", [(1, 300), (2, 700), (3, 1500)]), ("silk_touch", [(1, 900)]),
               ("unbreaking", [(1, 150), (2, 350), (3, 800)]), ("mending", [(1, 2200)]), ("luck_of_the_sea", [(3, 700)]), ("lure", [(3, 500)])],
    "Distance": [("power", [(3, 300), (4, 650), (5, 1400)]), ("punch", [(1, 120), (2, 320)]), ("flame", [(1, 350)]), ("infinity", [(1, 1800)]),
                 ("multishot", [(1, 700)]), ("piercing", [(2, 300), (4, 700)]), ("quick_charge", [(2, 300), (3, 650)]), ("loyalty", [(3, 500)]),
                 ("riptide", [(3, 700)]), ("impaling", [(5, 800)]), ("channeling", [(1, 600)])],
}


def enchanteur():
    offres = []
    for rayon, liste in ENCHANTEMENTS.items():
        for nom, niveaux in liste:
            for niveau, prix in niveaux:
                offres.append(o("minecraft:enchanted_book", prix, rayon,
                                composants={"minecraft:stored_enchantments": {"levels": {"minecraft:" + nom: niveau}}}))
    c = "Matériel"
    offres += [o("minecraft:enchanting_table", 500, c), o("minecraft:bookshelf", 120, c, quantite=4), o("minecraft:lapis_lazuli", 40, c, quantite=16),
               o("minecraft:experience_bottle", 140, c, quantite=8), o("minecraft:book", 40, c, quantite=4), o("minecraft:anvil", 180, c),
               o("minecraft:grindstone", 90, c), o("minecraft:name_tag", 90, c)]
    return {"nom": "Enchanteur", "offres": offres, "rachat": [
        rachat("minecraft:lapis_lazuli", 16, 25), rachat("minecraft:book", 8, 30), rachat("minecraft:paper", 16, 20), rachat("minecraft:leather", 8, 16)]}


def potion(objet, nom, prix, cat, stock=None, reappro=None):
    return o(objet, prix, cat, composants={"minecraft:potion_contents": {"potion": "minecraft:" + nom}}, stock=stock, reappro=reappro)


def apothicaire():
    offres = []
    c = "Potions"
    for nom, prix in (("healing", 70), ("strong_healing", 160), ("regeneration", 90), ("long_regeneration", 150), ("strong_regeneration", 190),
                      ("swiftness", 60), ("long_swiftness", 100), ("strong_swiftness", 110), ("strength", 110), ("long_strength", 180),
                      ("strong_strength", 220), ("fire_resistance", 90), ("long_fire_resistance", 140), ("night_vision", 50),
                      ("water_breathing", 70), ("leaping", 50), ("slow_falling", 80), ("invisibility", 120)):
        offres.append(potion("minecraft:potion", nom, prix, c))
    c = "Lancer"
    for nom, prix in (("healing", 100), ("strong_healing", 210), ("regeneration", 120), ("harming", 90), ("strong_harming", 190),
                      ("poison", 80), ("strong_poison", 160), ("slowness", 80), ("weakness", 80)):
        offres.append(potion("minecraft:splash_potion", nom, prix, c))
    offres += [potion("minecraft:lingering_potion", "healing", 220, c, stock=4, reappro=60), potion("minecraft:lingering_potion", "harming", 200, c, stock=4, reappro=60)]
    c = "Ingrédients"
    offres += [o("minecraft:nether_wart", 40, c, quantite=8), o("minecraft:blaze_powder", 56, c, quantite=8), o("minecraft:glistering_melon_slice", 32, c, quantite=4),
               o("minecraft:fermented_spider_eye", 32, c, quantite=4), o("minecraft:spider_eye", 40, c, quantite=8), o("minecraft:sugar", 30, c, quantite=16),
               o("minecraft:golden_carrot", 70, c, quantite=4), o("minecraft:magma_cream", 60, c, quantite=4), o("minecraft:glowstone_dust", 55, c, quantite=16),
               o("minecraft:redstone", 30, c, quantite=16), o("minecraft:gunpowder", 56, c, quantite=8), o("minecraft:rabbit_foot", 90, c),
               o("minecraft:phantom_membrane", 90, c, quantite=2), o("minecraft:pufferfish", 60, c, quantite=2), o("minecraft:turtle_scute", 120, c, quantite=2),
               o("minecraft:ghast_tear", 140, c, stock=3, reappro=90), o("minecraft:dragon_breath", 400, c, stock=2, reappro=180)]
    c = "Herbes"
    offres += [o("minecraft:red_mushroom", 20, c, quantite=8), o("minecraft:brown_mushroom", 20, c, quantite=8), o("minecraft:fern", 16, c, quantite=8),
               o("minecraft:sweet_berries", 40, c, quantite=16), o("minecraft:lily_of_the_valley", 14, c, quantite=4), o("minecraft:cornflower", 14, c, quantite=4),
               o("minecraft:azure_bluet", 14, c, quantite=4), o("minecraft:honey_bottle", 36, c, quantite=2)]
    c = "Alambic"
    offres += [o("minecraft:brewing_stand", 120, c), o("minecraft:cauldron", 60, c), o("minecraft:glass_bottle", 20, c, quantite=8),
               o("minecraft:potion", 6, c, composants={"minecraft:potion_contents": {"potion": "minecraft:water"}})]
    return {"nom": "Apothicaire", "offres": offres, "rachat": [
        rachat("minecraft:nether_wart", 16, 40), rachat("minecraft:spider_eye", 8, 16), rachat("minecraft:red_mushroom", 16, 20),
        rachat("minecraft:brown_mushroom", 16, 20), rachat("minecraft:sugar_cane", 16, 12), rachat("minecraft:bone", 16, 14),
        rachat("minecraft:slime_ball", 8, 24)]}


def bazar():
    offres = []
    c = "Sacs à dos"
    offres += [o("sophisticatedbackpacks:backpack", 350, c), o("sophisticatedbackpacks:copper_backpack", 800, c), o("sophisticatedbackpacks:iron_backpack", 1800, c),
               o("sophisticatedbackpacks:gold_backpack", 4000, c), o("sophisticatedbackpacks:diamond_backpack", 9000, c),
               o("sophisticatedbackpacks:netherite_backpack", 22000, c, stock=2, reappro=360), o("sophisticatedbackpacks:upgrade_base", 120, c),
               o("sophisticatedbackpacks:pickup_upgrade", 350, c), o("sophisticatedbackpacks:magnet_upgrade", 800, c), o("sophisticatedbackpacks:feeding_upgrade", 350, c),
               o("sophisticatedbackpacks:crafting_upgrade", 300, c), o("sophisticatedbackpacks:stack_upgrade_tier_1", 400, c),
               o("sophisticatedbackpacks:jukebox_upgrade", 250, c)]
    c = "Établis"
    offres += [o("rogues:arms_workbench", 400, c), o("archers:archers_workbench", 400, c), o("paladins:monk_workbench", 400, c),
               o("runes:crafting_altar", 800, c), o("spell_engine:spell_binding", 900, c), o("jewelry:jewelers_kit", 600, c)]
    c = "Voyage"
    offres += [o("minecraft:compass", 80, c), o("minecraft:clock", 80, c), o("minecraft:spyglass", 120, c), o("minecraft:lead", 30, c, quantite=2),
               o("minecraft:saddle", 150, c), o("minecraft:fishing_rod", 50, c), o("minecraft:shears", 60, c), o("minecraft:flint_and_steel", 40, c),
               o("minecraft:bucket", 60, c), o("minecraft:ender_chest", 600, c), o("minecraft:torch", 12, c, quantite=32), o("minecraft:ladder", 24, c, quantite=16),
               o("minecraft:oak_boat", 40, c), o("minecraft:name_tag", 90, c)]
    c = "Outils"
    offres += [o("minecraft:iron_pickaxe", 110, c), o("minecraft:iron_axe", 100, c), o("minecraft:iron_shovel", 60, c), o("minecraft:iron_hoe", 70, c),
               o("minecraft:diamond_pickaxe", 700, c), o("minecraft:diamond_axe", 680, c), o("minecraft:diamond_shovel", 420, c), o("minecraft:diamond_hoe", 450, c)]
    c = "Maison"
    offres += [o("minecraft:chest", 30, c), o("minecraft:barrel", 30, c), o("minecraft:red_bed", 90, c), o("minecraft:item_frame", 20, c, quantite=4),
               o("minecraft:painting", 30, c), o("minecraft:flower_pot", 12, c, quantite=4), o("minecraft:armor_stand", 80, c), o("minecraft:lantern", 20, c),
               o("minecraft:candle", 14, c, quantite=4), o("minecraft:white_banner", 30, c), o("minecraft:red_carpet", 16, c, quantite=8), o("minecraft:lectern", 70, c),
               o("minecraft:loom", 60, c)]
    return {"nom": "Marchand du bazar", "offres": offres, "rachat": [
        rachat("minecraft:string", 16, 14), rachat("minecraft:leather", 8, 16), rachat("minecraft:feather", 16, 10), rachat("minecraft:paper", 16, 20),
        rachat("minecraft:white_wool", 16, 24), rachat("minecraft:oak_log", 32, 24), rachat("minecraft:cobblestone", 64, 20)]}


def joaillier():
    offres = []
    c = "Gemmes"
    offres += [o("minecraft:amethyst_shard", 60, c, quantite=4), o("minecraft:emerald", 400, c), o("minecraft:diamond", 1000, c)]
    offres += [o(f"jewelry:{g}", p, c) for g, p in (("citrine", 220), ("jade", 220), ("topaz", 260), ("ruby", 320), ("sapphire", 320), ("tanzanite", 380))]
    c = "Anneaux"
    offres += [o("jewelry:copper_ring", 70, c), o("jewelry:iron_ring", 130, c), o("jewelry:gold_ring", 280, c)]
    offres += [o(f"jewelry:{g}_ring", p, c) for g, p in (("citrine", 900), ("jade", 900), ("topaz", 1000), ("ruby", 1100), ("sapphire", 1100), ("tanzanite", 1250), ("diamond", 1500))]
    offres += [o(f"jewelry:netherite_{g}_ring", p, c) for g, p in (("citrine", 4200), ("jade", 4200), ("topaz", 4400), ("ruby", 4800), ("sapphire", 4800), ("tanzanite", 5000))]
    c = "Colliers"
    offres += [o(f"jewelry:{g}_necklace", p, c) for g, p in (("citrine", 1300), ("jade", 1300), ("topaz", 1450), ("ruby", 1600), ("sapphire", 1600), ("tanzanite", 1800),
                                                        ("emerald", 1700), ("diamond", 2000))]
    offres += [o(f"jewelry:netherite_{g}_necklace", p, c) for g, p in (("citrine", 6000), ("jade", 6000), ("topaz", 6200), ("ruby", 6600), ("sapphire", 6600), ("tanzanite", 6900))]
    c = "Atelier"
    offres += [o("jewelry:jewelers_kit", 600, c), o("jewelry:socket_mount", 240, c)]
    offres += REPRISES["joaillier"]
    return {"nom": "Joaillier", "offres": offres, "rachat": [
        rachat("minecraft:diamond", 2, 120), rachat("minecraft:emerald", 4, 100), rachat("minecraft:gold_ingot", 8, 80), rachat("minecraft:lapis_lazuli", 16, 25),
        rachat("minecraft:amethyst_shard", 8, 24), rachat("minecraft:quartz", 16, 32), rachat("minecraft:copper_ingot", 16, 24)]}


def gras(texte, couleur="gold"):
    # Le codec des composants lit un texte JSON enfermé dans une chaîne (comme pour custom_name dans la doc)
    return json.dumps({"text": texte, "color": couleur, "italic": False}, ensure_ascii=False)


def plat(objet, prix, nutrition, satiete, effets, lignes, quantite=None):
    """Un plat de l'auberge : un objet de nourriture MineColonies, sous son propre nom. Les effets et l'infobulle sont dans
    l'objet lui-même, et le composant food le rend mangeable quelle que soit sa nourriture d'origine."""
    possibles = [{"effect": {"id": "minecraft:" + e, "duration": duree * 20, "amplifier": niveau - 1}, "probability": 1.0} for e, niveau, duree in effets]
    composants = {
        "minecraft:lore": [gras(ligne, "gray") for ligne in lignes],
        "minecraft:food": {"nutrition": nutrition, "saturation": satiete, "can_always_eat": True, "eat_seconds": 1.6, "effects": possibles},
    }
    return o(objet, prix, "Plats", quantite=quantite, composants=composants)


def aubergiste():
    """Rien que de la cuisine MineColonies (retour de Duncan du 2026-12-08) : les effets des anciens plats et boissons vanilla
    passent chacun sur un plat qui lui va. MineColonies n'a pas d'alcool : les boissons deviennent un thé et trois soupes,
    rangées avec les plats (ShopCatalogTest attend des potions sous « Boissons »). Les grandes bouteilles de lait sont
    écartées : leur clic droit est propre à MineColonies et ne lance pas toujours la consommation."""
    offres = []
    c = "Chambre"
    # La nuitée est un service (Aubergiste.rest, rien n'est donné) : l'enseigne de la taverne du kit lui sert d'icône
    offres.append(o("interregne:enseigne_chope", 60, c, composants={
        "minecraft:custom_name": gras("Nuitée à l'auberge"),
        "minecraft:lore": [gras("Réapparition à l'auberge", "gray"), gras("Soins complets, repas, repos réparateur.", "gray")],
        "minecraft:custom_data": {"service": "nuitee"}}))
    m = "minecolonies:"
    offres += [
        plat(m + "lamb_stew", 55, 10, 12.0, [("regeneration", 1, 15), ("resistance", 1, 60)], ["Régénération I (0:15)", "Résistance I (1:00)"]),
        plat(m + "schnitzel", 60, 9, 12.0, [("strength", 1, 90)], ["Force I (1:30)"]),
        plat(m + "spicy_grilled_chicken", 48, 8, 10.0, [("speed", 1, 120)], ["Vitesse I (2:00)"]),
        plat(m + "fish_dinner", 45, 7, 9.0, [("water_breathing", 1, 180), ("dolphins_grace", 1, 60)],
             ["Respiration aquatique (3:00)", "Grâce du dauphin (1:00)"]),
        plat(m + "hand_pie", 52, 8, 8.0, [("absorption", 2, 120)], ["Absorption II (2:00)"]),
        plat(m + "stew_trencher", 58, 8, 10.0, [("haste", 2, 120), ("night_vision", 1, 180)], ["Célérité II (2:00)", "Vision nocturne (3:00)"]),
        plat(m + "spicy_eggplant", 34, 6, 8.0, [("fire_resistance", 1, 240)], ["Résistance au feu (4:00)"]),
        plat(m + "kebab", 40, 8, 10.0, [("luck", 1, 300)], ["Chance I (5:00)"]),
        plat(m + "muffin", 22, 3, 3.0, [("regeneration", 1, 8)], ["Régénération I (0:08)"], quantite=4),
        plat(m + "steak_dinner", 180, 12, 16.0, [("strength", 1, 180), ("resistance", 1, 180), ("regeneration", 1, 20)],
             ["Force I (3:00)", "Résistance I (3:00)", "Régénération I (0:20)"]),
        # Les quatre anciennes boissons, mêmes prix et mêmes effets
        plat(m + "mint_tea", 25, 2, 2.0, [("regeneration", 1, 30), ("speed", 1, 60)], ["Régénération I (0:30)", "Vitesse I (1:00)"]),
        plat(m + "squash_soup", 18, 6, 7.0, [("jump_boost", 2, 120), ("slow_falling", 1, 30)], ["Saut II (2:00)", "Chute lente (0:30)"]),
        plat(m + "pea_soup", 22, 6, 7.0, [("resistance", 1, 120), ("nausea", 1, 8)], ["Résistance I (2:00)", "Nausée (0:08)"]),
        plat(m + "corn_chowder", 30, 6, 7.0, [("fire_resistance", 1, 180)], ["Résistance au feu (3:00)"]),
    ]
    c = "Provisions"
    offres += [o(m + "manchet_bread", 14, c, quantite=4), o(m + "flatbread", 12, c, quantite=4), o(m + "cheddar_cheese", 24, c, quantite=4),
               o(m + "cooked_rice", 14, c, quantite=4), o(m + "rice_ball", 20, c, quantite=4), o(m + "pottage", 26, c, quantite=4),
               o(m + "baked_salmon", 24, c, quantite=4)]
    # Les produits crus vanilla se revendent aux marchands du marché ; l'auberge rachète les ingrédients de sa cuisine
    ingredients = ("tomato", "onion", "rice", "corn", "garlic", "cabbage", "butternut_squash", "durum")
    return {"nom": "Aubergiste", "offres": offres, "rachat": [rachat(m + i, 16, 10) for i in ingredients]}


# --------------------------------------------------------------------------------------------------------------------
# Le marché de la fontaine (place/Etals.java) : des produits de base, au lot, sur l'échelle des Provisions de l'aubergiste
# (pain à 10 les 4, pomme à 8 les 4). Le cru coûte moins que le cuit de l'auberge, et chaque objet se vend plus cher à
# l'unité que tout ce qu'on en rachète dans la cité (règle anti-boucle, vérifiée plus bas et par ShopCatalogTest).
LEGUMES_MINECOLONIES = ("tomato", "onion", "garlic", "corn", "rice", "eggplant", "bell_pepper", "cabbage", "chickpea", "durum",
                        "soybean", "peas", "mint", "nether_pepper", "butternut_squash")


def fruitier():
    c = "Fruits"
    offres = [o("minecraft:apple", 8, c, quantite=4), o("minecraft:sweet_berries", 24, c, quantite=16), o("minecraft:glow_berries", 32, c, quantite=16),
              o("minecraft:melon_slice", 12, c, quantite=8), o("minecraft:melon", 10, c), o("minecraft:pumpkin", 16, c, quantite=4),
              rare("minecraft:golden_apple", 90, c, stock=2)]
    return {"nom": "Fruitier", "offres": offres, "rachat": [
        rachat("minecraft:apple", 16, 12), rachat("minecraft:sweet_berries", 16, 12), rachat("minecraft:pumpkin", 8, 12)]}


def poissonnier():
    c = "Poissons"
    offres = [o("minecraft:cod", 24, c, quantite=8), o("minecraft:salmon", 28, c, quantite=8), o("minecraft:tropical_fish", 16, c, quantite=4),
              o("minecraft:ink_sac", 24, c, quantite=8), o("minecraft:dried_kelp", 20, c, quantite=16)]
    return {"nom": "Poissonnier", "offres": offres, "rachat": [rachat("minecraft:cod", 8, 12), rachat("minecraft:salmon", 8, 14)]}


def boucher():
    c = "Viandes"
    offres = [o("minecraft:beef", 28, c, quantite=8), o("minecraft:porkchop", 26, c, quantite=8), o("minecraft:mutton", 24, c, quantite=8),
              o("minecraft:rabbit", 14, c, quantite=4), o("minecraft:leather", 24, c, quantite=8)]
    return {"nom": "Boucher", "offres": offres, "rachat": [
        rachat("minecraft:beef", 8, 20), rachat("minecraft:porkchop", 8, 18), rachat("minecraft:mutton", 8, 16)]}


def fromager():
    c = "Fromages"
    offres = [o("minecolonies:cheddar_cheese", 24, c, quantite=4), o("minecolonies:feta_cheese", 24, c, quantite=4),
              o("minecolonies:creamcheese", 20, c, quantite=4), o("minecolonies:butter", 16, c, quantite=4),
              o("minecraft:milk_bucket", 12, c), o("minecolonies:large_milk_bottle", 10, c)]
    return {"nom": "Fromager", "offres": offres, "rachat": [rachat("minecraft:milk_bucket", 1, 4)]}


def boulanger():
    c = "Pains et grains"
    offres = [o("minecraft:wheat", 20, c, quantite=16), o("minecolonies:durum", 24, c, quantite=16), o("minecraft:bread", 10, c, quantite=4),
              o("minecolonies:manchet_bread", 14, c, quantite=4), o("minecolonies:flatbread", 12, c, quantite=4),
              o("minecolonies:cornmeal", 16, c, quantite=8)]
    return {"nom": "Boulanger", "offres": offres, "rachat": [rachat("minecraft:wheat", 16, 8)]}


def maraicher():
    offres = [o("minecolonies:" + legume, 12, "Légumes", quantite=8) for legume in LEGUMES_MINECOLONIES]
    c = "Racines"
    offres += [o("minecraft:potato", 20, c, quantite=16), o("minecraft:carrot", 20, c, quantite=16), o("minecraft:beetroot", 20, c, quantite=16)]
    return {"nom": "Maraîcher", "offres": offres, "rachat": [rachat("minecraft:potato", 16, 10), rachat("minecraft:carrot", 16, 10)]}


def volailler():
    c = "Volailles"
    offres = [o("minecraft:chicken", 20, c, quantite=8), o("minecraft:egg", 20, c, quantite=16), o("minecraft:feather", 20, c, quantite=16)]
    return {"nom": "Volailler", "offres": offres, "rachat": [rachat("minecraft:chicken", 8, 16), rachat("minecraft:egg", 16, 12)]}


def epicier():
    c = "Épices"
    offres = [o("minecraft:sugar", 24, c, quantite=16), o("minecraft:honey_bottle", 30, c, quantite=2), o("minecraft:cocoa_beans", 24, c, quantite=16),
              o("minecolonies:soysauce", 16, c, quantite=4), o("minecolonies:nether_pepper", 12, c, quantite=8), o("minecolonies:mint", 12, c, quantite=8)]
    return {"nom": "Épicier", "offres": offres, "rachat": [rachat("minecraft:cocoa_beans", 16, 8)]}


MARCHE = {"fruitier": fruitier, "poissonnier": poissonnier, "boucher": boucher, "fromager": fromager, "boulanger": boulanger,
          "maraicher": maraicher, "volailler": volailler, "epicier": epicier}


def croupier():
    """Le changeur du casino : les tables de Kirri's Casino ne prennent que des jetons (interregne:jeton, kirriscasino.json).
    Il les vend au pair et les rachète un par un au pair : aucune Couronne n'est créée ni perdue, et l'onglet de rachat
    en encaisse autant qu'on veut par la quantité ou « Tout vendre »."""
    jeton = "interregne:jeton"
    offres = [o(jeton, n, "Jetons", quantite=n) for n in (5, 10, 25, 50, 64)]
    return {"nom": "Changeur du casino", "offres": offres, "rachat": [rachat(jeton, 1, 1)]}


def ecrire(vendeur, catalogue):
    os.makedirs(SORTIE, exist_ok=True)
    chemin = os.path.join(SORTIE, vendeur + ".json")
    lignes = ["{", '  "nom": ' + json.dumps(catalogue["nom"], ensure_ascii=False) + ",", '  "offres": [']
    lignes += ["    " + json.dumps(x, ensure_ascii=False) + ("," if i < len(catalogue["offres"]) - 1 else "") for i, x in enumerate(catalogue["offres"])]
    lignes.append("  ],")
    lignes.append('  "rachat": [')
    lignes += ["    " + json.dumps(x, ensure_ascii=False) + ("," if i < len(catalogue["rachat"]) - 1 else "") for i, x in enumerate(catalogue["rachat"])]
    lignes += ["  ]", "}", ""]
    with open(chemin, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lignes))
    print(f"{vendeur}: {len(catalogue['offres'])} offres, {len(catalogue['rachat'])} rachats")


def rachat_imperial():
    """Ce que l'Empire paie à l'unité (cite_services/rachat.json, comme services/Appraisal) : prix listé, sinon le défaut ;
    rien pour un objet refusé. Les objets à durabilité et les étiquettes sont laissés de côté (le marché n'en vend pas)."""
    with open(os.path.join(MOD, "src", "main", "resources", "data", "interregne", "cite_services", "rachat.json"), encoding="utf-8") as f:
        t = json.load(f)
    refuses = set(t.get("refuses", []))
    return lambda objet: 0 if objet in refuses else t.get("prix", {}).get(objet, t.get("defaut", 0))


def boucles_d_argent(catalogues):
    """La règle anti-boucle : pour chaque objet vendu sans composant par un marchand du marché, le prix à l'unité est
    strictement au-dessus de tout rachat à l'unité, chez n'importe quel vendeur de la cité (les catalogues écrits ici et
    ceux de cite_shops écrits à la main) comme au rachat impérial de l'Hôtel des Ventes. Rend la liste des fautes."""
    tous = dict(catalogues)
    for nom in os.listdir(SORTIE):
        vendeur = nom[:-5]
        if nom.endswith(".json") and vendeur not in tous:
            with open(os.path.join(SORTIE, nom), encoding="utf-8") as f:
                tous[vendeur] = json.load(f)
    rachats = {}
    for vendeur, cat in tous.items():
        for ligne in cat.get("rachat", []):
            if "composants" not in ligne:
                unite = ligne["prix"] / ligne.get("quantite", 1)
                if unite > rachats.get(ligne["objet"], (0, ""))[0]:
                    rachats[ligne["objet"]] = (unite, vendeur)
    imperial = rachat_imperial()
    fautes = []
    for vendeur in MARCHE:
        for ligne in tous[vendeur]["offres"]:
            if "composants" in ligne:
                continue
            objet = ligne["objet"]
            vente = ligne["prix"] / ligne.get("quantite", 1)
            haut, qui = rachats.get(objet, (0, ""))
            if imperial(objet) > haut:
                haut, qui = imperial(objet), "rachat impérial"
            if vente <= haut:
                fautes.append(f"boucle d'argent : {vendeur} vend {objet} {vente:.2f} l'unité, {qui} le rachète {haut:.2f}")
    return fautes


if __name__ == "__main__":
    ecrire("armurier", armurier())
    ecrire("mage", mage())
    ecrire("enchanteur", enchanteur())
    ecrire("apothicaire", apothicaire())
    ecrire("marchand_bazar", bazar())
    ecrire("joaillier", joaillier())
    ecrire("aubergiste", aubergiste())
    ecrire("croupier", croupier())
    marche = {vendeur: fabrique() for vendeur, fabrique in MARCHE.items()}
    for vendeur, catalogue in marche.items():
        ecrire(vendeur, catalogue)
    ERREURS += boucles_d_argent(marche)
    if ERREURS:
        print("\n".join(sorted(set(ERREURS))))
        sys.exit(1)
