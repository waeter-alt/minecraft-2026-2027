# [claude-build] Donjon Suspendu : le Rodeur des Racines est presente comme un boss de Zelda Ocarina of Time (demande de Luca, 2026-12-12, commune aux 3 donjons) :
# en approchant, la camera passe en gros plan sur lui pendant qu'il se reveille et rugit (son animation de reveil, au premier pas de son IA),
# puis une carte de nom : un surnom en petit, son NOM en grand. Pendant la scene les joueurs sont en spectateur : il ne peut pas les attaquer ;
# le combat commence quand ils sont rendus. Si une autre cinematique joue, on attend qu'elle finisse. L'ancien titre « Vainquez le Rodeur » (et l'indice
# du coffre) s'en va. Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_rodeur_presentation.py "<monde>/datapacks/atelier"
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

ID = 45
NOM = "RÔDEUR DES RACINES"
SURNOM = "Fauve tapi sous la mousse"
CARTE = 30                               # tick de la carte de nom (2,5 s d'affichage, avant la fin de la scene)
RODEUR = (-29.5, -26.0, -29.5)
VISE = (RODEUR[0], RODEUR[1] + 1.6, RODEUR[2])            # sa tete (il fait 2,4 de haut)
DIRECTION = 150.0                        # depuis le Rodeur vers la camera (degres, 0 = sud) : verifie dans l'air du monde de Luca
DEPART = (VISE[0] + 9.0 * math.sin(math.radians(DIRECTION)), RODEUR[1] + 1.1, VISE[2] + 9.0 * math.cos(math.radians(DIRECTION)))
CLES = cine.travelling(VISE, DEPART, [(1, 1.0), (30, 0.7), (70, 0.55), (cine.DUREE, 0.5)])    # un peu en contre-plongee, qui s'approche
IMAGES = cine.images(*CLES)

SUMMON = 'summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"],PersistenceRequired:1b,CustomName:\'{"text":"Rôdeur des Racines","color":"red"}\',CustomNameVisible:1b}'


def fonctions():
    x, y, z, yaw, pitch = IMAGES[0]
    debut = "\n".join([
        "# [claude-build] Lance la cinematique « rodeur » (sa presentation) : la camera, puis les joueurs de la salle (en spectateur).",
        f"scoreboard players set #id cine {ID}",
        "scoreboard players set #t cine 1",
        "scoreboard players set #nb cine 0",
        cine.invocation(cine.PORTE_ARMURE, x, y, z, yaw, pitch),
        "execute positioned -30 -26 -30 as @a[distance=..40,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur"]) + "\n"
    evenements = {
        CARTE: ["title @a[tag=cine] times 5 50 15",
                f'title @a[tag=cine] subtitle {{"text":"{SURNOM}","color":"gray","italic":true}}',
                f'title @a[tag=cine] title {{"text":"{NOM}","color":"red","bold":true}}',
                "execute as @a[tag=cine] at @s run playsound minecraft:block.bell.resonate master @s ~ ~ ~ 1 0.6"],
    }
    return {"suspendu_cine_debut_rodeur": debut, "suspendu_cine_rodeur": cine._cadres("rodeur", CLES, evenements, (0, 0, 0))}


DEBUT = "\n".join([
    "# [claude-build] Un joueur s'approche du mini-boss de la grande salle : le Rodeur des Racines sort de la mousse et une cinematique le presente "
    "(gros plan, carte de nom) ; si une autre cinematique joue, on attend qu'elle finisse. Une seule fois. Sa vie et ses degats : config du mod donjon (rodeur*).",
    "execute unless score #t cine matches 0 run return 0",
    "scoreboard players set #s4 suspendu 1",
    SUMMON,
    "function atelier:suspendu_cine_debut_rodeur"]) + "\n"


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    debut = dossier / "suspendu_ss1_boss_debut.mcfunction"
    assert SUMMON in debut.read_text(encoding="utf-8"), "suspendu_ss1_boss_debut ne ressemble pas a ce qu'on attend"
    debut.write_text(DEBUT, encoding="utf-8")
    cadre = dossier / "suspendu_cine_cadre.mcfunction"
    ligne = f"execute if score #id cine matches {ID} run function atelier:suspendu_cine_rodeur\n"
    t = cadre.read_text(encoding="utf-8")
    if ligne not in t:
        apres = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
        assert apres in t, "suspendu_cine_cadre ne ressemble pas a ce qu'on attend"
        cadre.write_text(t.replace(apres, apres + ligne, 1), encoding="utf-8")
    print("presentation du Rodeur des Racines ajoutee")


if __name__ == "__main__":
    main()
