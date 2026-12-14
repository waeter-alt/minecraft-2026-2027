# « Niv. 2 » vu deux fois : preuve exécutée (tâche E4, chantier tutoriel-1b)

Lecture seule de `feature/rpg-sorts-xp` (`00cb7f92`) et de `test/banc-2026-12-12` (`5d0f5eca`) par `git show`, du jar Puffish Skills 0.19.2 (`mod/run/client/mods/puffish_skills-0.19.2-1.21-neoforge.jar`) par `javap -c -p`, et du jar Skill Tree RPGs 1.6.1 (`skill_tree-neoforge-1.6.1+1.21.1.jar`). Rien n'a été écrit sur une autre branche.

## 1. Ce que dit le bytecode de Puffish (indice de départ)

- `ExperienceCurve.create(function, levelLimit)` : `requiredTotalCache.add(getRequired(0))`. Le premier seuil cumulé est donc `f(0)`.
- `ExperienceCurve.getRequired(int i)` : remplit `requiredCache` par `function.apply(requiredCache.size())` jusqu'à l'indice `i`, puis rend `requiredCache.get(i)`. **L'indice de départ est 0** : le passage du niveau k au niveau k+1 coûte `f(k)`, et le premier coûte `f(0) = 100` pour les deux arbres.
- `CurveConfig.lambda$parseExpression$5` : la variable `level` de l'expression reçoit cet indice tel quel (`Map.entry("level", (double) i)`), le résultat passe par `Math.round`.
- `ExperienceCurve.getProgress(xp)` : recherche dichotomique dans `requiredTotalCache` ; `currentLevel` = nombre de seuils cumulés `<= xp`. Avec 0 XP, niveau **0**.
- `ExperienceImpl.getLevel(player)` → `SkillsMod.getExperienceLevel` → `getProgress(categoryData.getExperience()).currentLevel()`.

## 2. Ce que montre l'écran (`feature/rpg-sorts-xp`)

- `rpg/niveau/MonteeNiveauServeur.java` l. 202-210 (`lire`) : `xp.getLevel(player)` pour chaque catégorie débloquée ; l. 184-189 : `avant`/`apres` envoyés tels quels.
- `client/rpg/niveau/MonteeNiveauHud.java` l. 565-566 : le grand chiffre de la bannière est `Integer.toString(premiere.apres())`, sans décalage ; l. 500 : la barre affiche `"Niv. " + avant` puis `apres`. `premiere` = première montée de la liste triée par id (`class_skills` avant `weapon_skills`). Sous la règle : le nom de l'arbre seul (« Compétences d'arme ») s'il n'y en a qu'un, une ligne par arbre sinon (`lignesBanniere`, l. 887-900).
- `rpg/niveau/MonteesEnAttente.java` l. 89-116 : une seule annonce pour tout ce qui monte dans la même fenêtre (même tick de `NewPoint`, ou relevé toutes les 20 ticks).
- `rpg/xp/XpPuffish.donner` : la même XP va à **chaque** catégorie débloquée (`class_skills` et `weapon_skills`), dans le même tick.
- `rpg/xp/XpColonie.montant` l. 60-70 et `Config.java` l. 698-712 : bâtiment niveau N = 30 × N ; hôtel de ville niveau N ≥ 2 = 250 × N (niveau 1 : 0) ; Relais niveau 1 = 200. Chantier gratuit (joueur en créatif, ou sans joueur) : aucune XP (`ChantiersGratuits`, `InstantBuilder` l. 135 et 193).
- Courbes, identiques sur les trois branches (`data/skill_tree_rpgs/puffish_skills/categories/*/experience.json`) : classe `min((level*12)^1.6+100, 20000)`, arme `min((level*10)^1.6+100, 20000)`.

## 3. Le calcul exécuté

Script (`python -I`, scratchpad de la tâche) :

```python
# Rejoue l'XP de colonie du parcours dans les deux arbres Puffish (lecture seule, aucune dépendance).

# Courbe : ExperienceCurve (Puffish 0.19.2, javap) : requiredCache[i] = round(f(i)) pour i = 0, 1, 2…

#   (CurveConfig.lambda$parseExpression$5 : variable "level" = indice, Math.round) ;

#   requiredTotalCache[0] = getRequired(0) (create) ; total[k] = total[k-1] + getRequired(k) ;

#   getProgress(xp).currentLevel = nombre de total[k] <= xp (recherche dichotomique) : niveau 0 au départ.

# getLevel(player) = getProgress(experience).currentLevel (SkillsMod.getExperienceLevel) : affiché tel quel par

#   MonteeNiveauHud (« Niv. » + apres).

import math

COURBES = {"class_skills": 12, "weapon_skills": 10}

HDV, BAT, RELAIS = 250, 30, 200   # Config.java de feature/rpg-sorts-xp, l. 698-712



def f(k, m):

    return math.floor(min((k * m) ** 1.6 + 100, 20000) + 0.5)   # Math.round de Java (demi vers le haut)



def niveau(xp, m):

    total, k = f(0, m), 0

    while total <= xp:

        k += 1

        total += f(k, m)

    return k



def montant(b, lvl):

    if b == "townhall":

        return HDV * lvl if lvl >= 2 else 0

    if b == "relais_commercial" and lvl == 1:

        return RELAIS

    return BAT * lvl



N1 = [("hotel_de_ville", "townhall", 1), ("entrepot", "warehouse", 1), ("depot", "depot_regional", 1),

      ("banque", "banque_regionale", 1), ("mine", "mine_couronnes", 1), ("residence", "residence", 1),

      ("restaurant", "cook", 1), ("ferme", "farmer", 1), ("bucheron", "lumberjack", 1),

      ("poulailler", "chickenherder", 1), ("hotel_de_ville_2", "townhall", 2)]

N1B = (N1[:5] + [("residence %d/5" % i, "residence", 1) for i in range(1, 6)] + N1[6:]

       + [("taverne", "tavern", 1), ("relais", "relais_commercial", 1), ("caserne", "barracks", 1),

          ("tour_de_garde", "guardtower", 1), ("academie", "combatacademy", 1)])



def rejoue(nom, parcours):

    print("== " + nom)

    print("seuils cumulés (XP totale pour atteindre Niv. 1..5) :")

    for c, m in COURBES.items():

        t, s = 0, []

        for k in range(5):

            t += f(k, m)

            s.append(t)

        print("  %-14s f(0..4) = %s  cumul = %s" % (c, [f(k, m) for k in range(5)], s))

    xp, annonces = 0, 0

    for etape, b, lvl in parcours:

        gain = montant(b, lvl)

        avant = {c: niveau(xp, m) for c, m in COURBES.items()}

        xp += gain

        apres = {c: niveau(xp, m) for c, m in COURBES.items()}

        montes = [c for c in COURBES if apres[c] > avant[c]]

        ligne = "  %-17s +%3d  XP %4d  classe Niv.%d  arme Niv.%d" % (etape, gain, xp, apres["class_skills"], apres["weapon_skills"])

        if montes:

            annonces += 1

            # MonteesEnAttente.annonce : une annonce par fenêtre, arbres triés (class avant weapon), bannière = 1er arbre

            detail = ", ".join("%s %d->%d" % (c, avant[c], apres[c]) for c in montes)

            ligne += "   ANNONCE n°%d (%s) ; grand chiffre « Niv. %d »" % (annonces, detail, apres[montes[0]])

        print(ligne)

    print("  => %d annonces sur le parcours" % annonces)



rejoue("Parcours n°1 (test/banc-2026-12-12, joué par Duncan)", N1)

rejoue("Parcours 1b (cette branche, 21 étapes)", N1B)

```

Sortie :

```
== Parcours n°1 (test/banc-2026-12-12, joué par Duncan)

seuils cumulés (XP totale pour atteindre Niv. 1..5) :

  class_skills   f(0..4) = [100, 153, 262, 409, 590]  cumul = [100, 253, 515, 924, 1514]

  weapon_skills  f(0..4) = [100, 140, 221, 331, 466]  cumul = [100, 240, 461, 792, 1258]

  hotel_de_ville    +  0  XP    0  classe Niv.0  arme Niv.0

  entrepot          + 30  XP   30  classe Niv.0  arme Niv.0

  depot             + 30  XP   60  classe Niv.0  arme Niv.0

  banque            + 30  XP   90  classe Niv.0  arme Niv.0

  mine              + 30  XP  120  classe Niv.1  arme Niv.1   ANNONCE n°1 (class_skills 0->1, weapon_skills 0->1) ; grand chiffre « Niv. 1 »

  residence         + 30  XP  150  classe Niv.1  arme Niv.1

  restaurant        + 30  XP  180  classe Niv.1  arme Niv.1

  ferme             + 30  XP  210  classe Niv.1  arme Niv.1

  bucheron          + 30  XP  240  classe Niv.1  arme Niv.2   ANNONCE n°2 (weapon_skills 1->2) ; grand chiffre « Niv. 2 »

  poulailler        + 30  XP  270  classe Niv.2  arme Niv.2   ANNONCE n°3 (class_skills 1->2) ; grand chiffre « Niv. 2 »

  hotel_de_ville_2  +500  XP  770  classe Niv.3  arme Niv.3   ANNONCE n°4 (class_skills 2->3, weapon_skills 2->3) ; grand chiffre « Niv. 3 »

  => 4 annonces sur le parcours

== Parcours 1b (cette branche, 21 étapes)

seuils cumulés (XP totale pour atteindre Niv. 1..5) :

  class_skills   f(0..4) = [100, 153, 262, 409, 590]  cumul = [100, 253, 515, 924, 1514]

  weapon_skills  f(0..4) = [100, 140, 221, 331, 466]  cumul = [100, 240, 461, 792, 1258]

  hotel_de_ville    +  0  XP    0  classe Niv.0  arme Niv.0

  entrepot          + 30  XP   30  classe Niv.0  arme Niv.0

  depot             + 30  XP   60  classe Niv.0  arme Niv.0

  banque            + 30  XP   90  classe Niv.0  arme Niv.0

  mine              + 30  XP  120  classe Niv.1  arme Niv.1   ANNONCE n°1 (class_skills 0->1, weapon_skills 0->1) ; grand chiffre « Niv. 1 »

  residence 1/5     + 30  XP  150  classe Niv.1  arme Niv.1

  residence 2/5     + 30  XP  180  classe Niv.1  arme Niv.1

  residence 3/5     + 30  XP  210  classe Niv.1  arme Niv.1

  residence 4/5     + 30  XP  240  classe Niv.1  arme Niv.2   ANNONCE n°2 (weapon_skills 1->2) ; grand chiffre « Niv. 2 »

  residence 5/5     + 30  XP  270  classe Niv.2  arme Niv.2   ANNONCE n°3 (class_skills 1->2) ; grand chiffre « Niv. 2 »

  restaurant        + 30  XP  300  classe Niv.2  arme Niv.2

  ferme             + 30  XP  330  classe Niv.2  arme Niv.2

  bucheron          + 30  XP  360  classe Niv.2  arme Niv.2

  poulailler        + 30  XP  390  classe Niv.2  arme Niv.2

  hotel_de_ville_2  +500  XP  890  classe Niv.3  arme Niv.4   ANNONCE n°4 (class_skills 2->3, weapon_skills 2->4) ; grand chiffre « Niv. 3 »

  taverne           + 30  XP  920  classe Niv.3  arme Niv.4

  relais            +200  XP 1120  classe Niv.4  arme Niv.4   ANNONCE n°5 (class_skills 3->4) ; grand chiffre « Niv. 4 »

  caserne           + 30  XP 1150  classe Niv.4  arme Niv.4

  tour_de_garde     + 30  XP 1180  classe Niv.4  arme Niv.4

  academie          + 30  XP 1210  classe Niv.4  arme Niv.4

  => 5 annonces sur le parcours

```

## 4. Cause

**Cause prouvée par le calcul et concordante avec la lecture, pas encore par un journal de partie** (le journal « XP de colonie » du banc n'est pas lisible depuis ce worktree) :

- Ce n'est **pas** la même montée affichée deux fois. Ce sont **deux arbres** (`class_skills`, `weapon_skills`), nourris par la même XP de colonie, avec deux courbes différentes. Leur 1er niveau tombe ensemble (seuil 100 pour les deux, indice de départ 0) : une annonce fusionnée « Niv. 1 » à la Mine. Leur 2e niveau tombe à deux bâtiments d'écart : arme à 240 XP, classe à 253 XP.
- Sur le parcours n°1 joué par Duncan : **« Niv. 2 » de l'arbre d'arme au Bûcheron, puis « Niv. 2 » de l'arbre de classe au Poulailler**, deux bannières « NIVEAU SUPÉRIEUR / Niv. 2 » à un bâtiment d'écart. Seule la petite ligne sous la règle (« Compétences d'arme », « Compétences de classe ») les distingue, et rien ne dit « ton personnage ». Pendant un parcours qui ne parle que de colonie et d'hôtel de ville, le joueur les prend pour le niveau de la colonie.
- Puis l'hôtel de ville niveau 2 (+500 XP) donne une annonce fusionnée « Niv. 3 » des deux arbres.
- Sur le parcours 1b (5 habitations, 5 bâtiments de plus) : 5 annonces. Les deux « Niv. 2 » tombent aux 4e et 5e habitations ; l'hôtel de ville 2 fait sauter l'arbre d'arme de 2 niveaux (2→4) ; le Relais (+200) ajoute une annonce « Niv. 4 » de classe.
- Hypothèses du calcul : joueur en survie (sinon aucune XP), une seule habitation sur le n°1, aucune créature tuée pendant le parcours (la source `kill_entity` ajouterait de l'XP et avancerait les annonces), aucun bâtiment hors parcours.

## 5. Correction minimale proposée (sur `feature/rpg-sorts-xp`, à appliquer par la session principale)

Ce n'est pas un défaut de double envoi ni d'XP inattendue : l'XP de colonie est voulue (docs/rpg-xp.md). Selon la valeur par défaut de la fiche (« sinon, la bannière nomme l'arbre concerné »), la correction minimale est dans `client/rpg/niveau/MonteeNiveauHud.java` :

- `lignesBanniere` : une seule montée → « Ton personnage : compétences d'arme » au lieu de « Compétences d'arme » ; plusieurs → « Ton personnage : classe Niv. 3, arme Niv. 4 » ;
- en option, le kicker au-dessus du grand chiffre « NIVEAU SUPÉRIEUR » devient « TON PERSONNAGE » ou est suivi du nom court de l'arbre (`nomCourt`).

Diff proposé (non appliqué ; `lignesBanniere` est pure, son test JUnit existant est à mettre à jour) :

```diff
--- a/mod/src/main/java/fr/kodistan/interregne/client/rpg/niveau/MonteeNiveauHud.java
+++ b/mod/src/main/java/fr/kodistan/interregne/client/rpg/niveau/MonteeNiveauHud.java
@@ public static List<String> lignesBanniere(final List<MonteeNiveauPayload.Montee> montees)
         if (t.size() == 1)
         {
-            return List.of(nomArbre(t.get(0).categorie()));
+            return List.of("Ton personnage : " + nomArbre(t.get(0).categorie()).toLowerCase(java.util.Locale.ROOT));
         }
-        final List<String> out = new ArrayList<>();
+        final List<String> out = new ArrayList<>(List.of("Ton personnage"));
```

La largeur de la bannière est calculée par `Mise.calculer` à partir de ces lignes : à revérifier en UiShot aux échelles 2 à 4.

Côté tutoriel, le walkthrough de l'arbre K (cette tâche) dit que les niveaux de l'arbre sont ceux du personnage, pas ceux de la colonie ni de l'hôtel de ville, et que chaque arbre a son propre niveau.
