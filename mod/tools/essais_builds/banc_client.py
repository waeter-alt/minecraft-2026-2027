"""Banc des builds dans un vrai client : bonus de roulade, barre de sorts, enchaînements d'armes (Better Combat).

  cd mod && ONESHOT_TIMEOUT=3600 bash ~/.claude/skills/oneshot/heavy.sh <étiquette> -- bash tools/essais_builds/client.sh [parties]

client.sh appelle « preparer » (copie du monde « Arene Hub » avec un relevé des dégâts, ordres PlayDriver), joue les ordres, puis
efface la copie. Parties : barre, armes, direct, roulade (défaut : toutes). « roulade:frost_2_2,priest_2_2 »
ne joue que ces bonus. « lire <outbox> » résume les relevés. La Frénésie de l'arène (toutes les dix minutes environ) supprime les recharges :
la comparer au journal (« Frénésie ») avant de juger une recharge.
"""
import json
import re
import shutil
import sys
from pathlib import Path

MOD = Path(__file__).resolve().parents[2]
MONDE, COPIE = "Arene Hub", "Essai_builds"
TOUCHES = (None, 81, 69, 82)  # clic droit, puis A E R (places QWERTY)
Y = 104

# build : (arme, ticks entre deux coups)
ARMES = {"arcane_mobile": 20, "feu_brasier": 20, "givre_controle": 20, "pretre_chatiment": 20, "archer_precision": 0,
         "guerrier_berserker": 26, "paladin_gardien": 26, "voleur_assassin": 9}
BUILDS = ("arcane_artillerie arcane_mobile archer_meute archer_precision feu_brasier feu_meteore givre_controle givre_ricochet "
          "guerrier_berserker guerrier_gladiateur paladin_gardien paladin_justicier pretre_chatiment pretre_soigneur voleur_assassin voleur_piegeur").split()


def datapack(racine):
    f = racine / "data/t10/function"
    f.mkdir(parents=True)
    (racine / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": 48, "description": "Essai des builds"}}), encoding="utf8")
    tags = racine / "data/minecraft/tags/function"
    tags.mkdir(parents=True)
    (tags / "tick.json").write_text('{"values":["t10:tick"]}', encoding="utf8")
    (tags / "load.json").write_text('{"values":["t10:load"]}', encoding="utf8")
    (f / "load.mcfunction").write_text("scoreboard objectives add t10 dummy\nscoreboard objectives add t10avant dummy\n", encoding="utf8")
    (f / "tick.mcfunction").write_text(
        "execute store result score #t t10 run time query gametime\n"
        "execute as @a store result score @s t10 run data get entity @s Health 100\n"
        "execute as @e[tag=t10] store result score @s t10 run data get entity @s Health 100\n"
        "execute as @a unless score @s t10 = @s t10avant run function t10:note\n"
        "execute as @e[tag=t10] unless score @s t10 = @s t10avant run function t10:note\n", encoding="utf8")
    (f / "note.mcfunction").write_text(
        'tellraw @a ["T10 vie ",{"score":{"name":"#t","objective":"t10"}}," ",{"selector":"@s"}," ",{"score":{"name":"@s","objective":"t10avant"}}," ",{"score":{"name":"@s","objective":"t10"}}]\n'
        "scoreboard players operation @s t10avant = @s t10\n", encoding="utf8")
    (f / "etat.mcfunction").write_text(
        'tellraw @a ["T10 etat ",{"score":{"name":"#t","objective":"t10"}}," ",{"nbt":"active_effects","entity":"@s"}]\n'
        'tellraw @a ["T10 cible ",{"score":{"name":"#t","objective":"t10"}}," ",{"nbt":"active_effects","entity":"@e[tag=t10,limit=1]"}]\n'
        'execute as @e[type=!player,tag=!t10,distance=..14] run tellraw @a ["T10 pose ",{"score":{"name":"#t","objective":"t10"}}," ",{"selector":"@s"}," ",{"nbt":"Pos","entity":"@s"}]\n', encoding="utf8")


class Ordres(list):
    def dit(self, *commandes):
        self.extend("say /" + c for c in commandes)

    def note(self, texte):
        self.append("log === " + texte)

    def attend(self, n):
        self.append(f"wait {n}")

    def place(self, z=0.5):
        """Regarde vers le sud (+z)."""
        self.dit(f"tp @s 0.5 {Y} {z} 0 0")

    def cible(self, z, vie=1000, type="husk"):
        self.dit("kill @e[tag=t10]", f'summon minecraft:{type} 0.5 {Y} {z} {{NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:["t10"],Rotation:[180f,0f],Health:{vie}f,'
                 f'attributes:[{{id:"minecraft:generic.max_health",base:{vie}}},{{id:"minecraft:generic.armor",base:0}}]}}')

    def build(self, nom, niveau, hasard=True):
        self.dit(f"arene dev build {nom} {niveau}", "effect clear @s", "effect give @s minecraft:saturation 1 5",
                 f"attribute @s critical_strike:chance base set {100 if hasard else 1}", "attribute @s combat_roll:recharge base set 100")
        self.attend(12)

    def roule(self):
        self.append("tape 342")
        self.attend(4)
        self.dit("function t10:etat")


def barre(o):
    for nom in BUILDS:
        for niveau in (1, 2):
            o.note(f"BARRE {nom} {niveau}")
            o.build(nom, niveau)
            o.append("sorts")
            if niveau == 1:
                o.append(f"shot barre-{nom}")


def coups(o, pas, n):
    for _ in range(n):
        o.append("press key.attack")
        o.attend(max(1, pas - 4))
    o.attend(20)


def armes(o):
    for nom, pas in ARMES.items():
        for niveau in (1, 2):
            o.note(f"ARME {nom} {niveau}")
            o.cible(2.5 if pas else 8.5)
            o.build(nom, niveau, hasard=False)
            o.place()
            o.attend(10)
            if pas:
                coups(o, pas, 9)
            else:
                for _ in range(5):
                    o.extend(["clicdroit on", "wait 60", "clicdroit off", "wait 20"])


def direct(o):
    for attaquant, porteur in (("guerrier_berserker", "givre_controle"), ("voleur_assassin", "paladin_gardien")):
        o.note(f"DIRECT {attaquant} {porteur}")
        o.cible(2.5, 20)
        o.build(porteur, 1)
        o.dit(*(f"item replace entity @e[tag=t10,limit=1] armor.{p} from entity @s armor.{p}" for p in ("head", "chest", "legs", "feet")))
        o.dit("attribute @e[tag=t10,limit=1] minecraft:generic.armor get", "attribute @e[tag=t10,limit=1] minecraft:generic.armor_toughness get",
              "attribute @e[tag=t10,limit=1] spell_engine:evasion_chance base set 1")
        o.build(attaquant, 1, hasard=False)
        o.place()
        o.attend(10)
        coups(o, ARMES[attaquant], 18)


def roulade(o):
    def debut(bonus, build, niveau, z_cible=-9.5, type="husk"):
        o.note(f"ROULADE {bonus} {build} {niveau}")
        o.cible(z_cible, type=type)
        o.build(build, niveau)

    def serie(n, avant=(), apres=(), pause=14):
        for _ in range(n):
            o.extend(avant)
            o.place()
            o.attend(6)
            o.roule()
            o.extend(apres)
            o.attend(pause)

    def frappe(z=6.5):
        return [f"say /tp @s 0.5 {Y} {z} 0 0", "wait 4", "press key.attack", "wait 14"]

    def sort(i, duree=3):
        appui = [f"tape {TOUCHES[i]} {duree}"] if i else ["clicdroit on", f"wait {duree}", "clicdroit off"]
        return appui + ["wait 3", "sorts"]

    def pieges(bonus, build, niveau):
        """Le piège reste là où la roulade commence : la cible y entre une fois le joueur parti."""
        debut(bonus, build, niveau, -9.5)
        for _ in range(3):
            o.dit(f"tp @e[tag=t10] 0.5 {Y} -9.5")
            o.place()
            o.attend(6)
            o.roule()
            o.attend(6)
            o.dit(f"tp @e[tag=t10] 0.5 {Y} 0.5")
            o.attend(12)
            o.dit("function t10:etat")
            o.attend(150)

    pieges("arcane_2_1", "arcane_mobile", 2)
    pieges("fire_2_1", "feu_brasier", 2)
    for n in (1, 2):
        pieges("frost_2_1", "givre_controle", n)
    for n in (1, 2):
        debut("arcane_2_2", "arcane_mobile", n)
        serie(8, apres=["say /damage @s 4 minecraft:mob_attack", "wait 2", "say /effect give @s minecraft:instant_health 1 3"], pause=16)
    debut("fire_2_2", "feu_meteore", 2)
    serie(24)
    for n in (1, 2):
        debut("frost_2_2", "givre_ricochet", n, 12.5)
        serie(36, apres=sort(0), pause=20)
    debut("archer_2_1", "archer_precision", 2)
    serie(12)
    debut("archer_2_2", "archer_meute", 2)
    o.dit("attribute @s combat_roll:recharge base set 50")  # plafonné à 200
    serie(30, apres=["say /attribute @s combat_roll:recharge get"])
    debut("paladin_2_1", "paladin_gardien", 2)
    serie(20, avant=["say /damage @s 2 minecraft:generic"] + sort(1, 30), pause=10)
    debut("paladin_2_1", "paladin_justicier", 2)
    serie(20, avant=sort(1, 4), apres=["sorts"], pause=10)
    for n in (1, 2):
        debut("paladin_2_2", "paladin_gardien", n)
        serie(12, avant=["say /effect give @s minecraft:slowness 30 1", "say /effect give @s minecraft:weakness 30 0"], pause=20)
    for n in (1, 2):
        debut("priest_2_2", "pretre_chatiment", n, 12.5, "pillager")  # le sacré fait plus mal aux morts-vivants
        serie(36, apres=sort(0, 30), pause=12)
    debut("rogue_2_1", "voleur_assassin", 2)
    o.dit("attribute @s spell_engine:evasion_chance get")
    serie(7, apres=["say /attribute @s spell_engine:evasion_chance get"])
    for _ in range(4):
        o.dit("damage @s 2 minecraft:mob_attack by @e[tag=t10,limit=1]")
        o.attend(4)
        o.dit("function t10:etat")
        o.attend(20)
    for n in (1, 2):
        debut("rogue_2_2", "voleur_assassin", n, 8.5)
        o.extend(frappe() * 3)
        serie(24, apres=frappe(), pause=8)
    debut("warrior_2_1", "guerrier_berserker", 2, 14.5)
    serie(30, avant=sort(2, 4) + ["wait 20"], apres=["sorts"], pause=8)
    for n in (1, 2):
        debut("warrior_2_2", "guerrier_gladiateur", n)
        serie(20, avant=["say /effect give @s minecraft:instant_health 1 3", "wait 2", "say /damage @s 6 minecraft:generic"], pause=22)


PARTIES = {"barre": barre, "armes": armes, "direct": direct, "roulade": roulade}


def preparer(noms):
    source, copie = MOD / "run/client/saves" / MONDE, MOD / "run/client/saves" / COPIE
    if not (source / "level.dat").exists():
        sys.exit(f"ÉCHEC : {source} absent (./gradlew syncEnv)")
    shutil.rmtree(copie, ignore_errors=True)
    shutil.copytree(source, copie)
    datapack(copie / "datapacks/essai_builds")
    o = Ordres()
    o.attend(40)
    o.append("tuto off")
    # Posé sur un bloc : on n'entre pas en pleine chute
    # En paisible, les cibles disparaissent
    o.dit("difficulty normal", "gamerule doMobSpawning false", "gamerule naturalRegeneration false", "gamerule sendCommandFeedback true",
          "gamemode creative", "execute in minecraft:overworld run tp @s 0.5 200 0.5")
    o.attend(20)
    o.dit("fill -2 199 -2 2 199 2 minecraft:stone", "tp @s 0.5 200 0.5")
    o.attend(20)
    o.dit("essai arene portes")
    o.extend(["waitchat 1200 à l'abri", "waitscreen 100 AccueilScreen", "key 256", "wait 20", "state"])
    o.dit("gamemode creative", f"tp @s 0.5 {Y} 0.5 0 0", f"fill -12 {Y - 1} -12 12 {Y - 1} 30 minecraft:stone", f"tp @s 0.5 {Y} 0.5 0 0", "gamemode survival",
          "effect give @s minecraft:instant_health 1 5")
    o.attend(40)
    for nom in noms or PARTIES:
        nom, _, voulus = nom.partition(":")
        if voulus:
            tout = Ordres()
            PARTIES[nom](tout)
            garde = False
            for ordre in tout:
                if ordre.startswith("log === "):
                    garde = ordre.split()[3] in voulus.split(",")
                if garde:
                    o.append(ordre)
        else:
            PARTIES[nom](o)
    o.append("quit")
    sortie = MOD / "run/essais_builds"
    sortie.mkdir(parents=True, exist_ok=True)
    (sortie / "ordres.txt").write_text("\n".join(o) + "\n", encoding="utf8", newline="\n")
    print(f"{len(o)} ordres, environ {sum(int(x.split()[1]) for x in o if x.startswith('wait ')) // 20} s d'attente")


def lire(chemin):
    """Par partie : les pertes de vie de la cible et du joueur, les effets relevés après chaque roulade, les sorts."""
    for ligne in Path(chemin).read_text(encoding="utf8", errors="replace").splitlines():
        if "===" in ligne:
            print("\n" + ligne[ligne.index("==="):])
        elif m := re.search(r"T10 vie (\d+) (.+?) (-?\d*) ?(-?\d+)$", ligne):
            avant = int(m[3]) if m[3] else 0
            print(f"  {m[1]} {m[2]} {(int(m[4]) - avant) / 100:+.2f} -> {int(m[4]) / 100}")
        elif m := re.search(r"T10 (etat|cible) (\d+) ?(.*)$", ligne):
            effets = [f"{e}" for e in re.findall(r'\{[^{}]*\}', m[3])]
            noms = []
            for e in effets:
                i, d, a = re.search(r'id: ?"([^"]+)"', e), re.search(r"duration: ?(-?\d+)", e), re.search(r"amplifier: ?(\d+)", e)
                noms.append(f"{i[1] if i else '?'}x{int(a[1]) + 1 if a else 1}/{d[1] if d else '?'}")
            print(f"  {m[2]} {m[1]}: {' '.join(noms)}")
        elif m := re.search(r"T10 pose (.*)$", ligne):
            print("   ", "posé", m[1])
        elif re.search(r"ERREUR|recharge|[Aa]ttribut|=\S*:\w+", ligne) and "say /" not in ligne:
            print("   ", ligne[:400])


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf8")
    if sys.argv[1] == "preparer":
        preparer(sys.argv[2:])
    else:
        lire(sys.argv[2])
