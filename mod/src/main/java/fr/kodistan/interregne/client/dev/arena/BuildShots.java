package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.arena.builds.BuildsDemo;
import fr.kodistan.interregne.client.arena.builds.EcranBuilds;
import fr.kodistan.interregne.client.arena.builds.EcranBuilds.Niveau;
import fr.kodistan.interregne.client.arena.parts.BuildClientParts;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildStatePayload.Resultat;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * UiShot captures of the builds' screen (docs/oneshot/arenes-combat-conception.md, 6.4), for a fire mage whose town has
 * 320 Influence. {@code arene-builds}: all of them.
 * <ul>
 * <li>{@code arene-builds-classes}; {@code arene-builds-builds}, his two builds, {@code -builds-equipe}, one worn;</li>
 * <li>{@code arene-builds-fiche}, Météore worn; {@code -fiche-apercu}, « Améliorer » hovered; {@code -fiche-amelioree}, level 2,
 * and {@code -fiche-amelioree-sort}, on a spell level 2 added something to;</li>
 * <li>{@code -classe-verrouillee}, {@code -fiche-verrouillee}; {@code -pauvre}, 32 Influence; {@code -sans-ville} and
 * {@code -sans-ville-classe};</li>
 * <li>{@code -sans-ville-ameliorer}, level 2 without a town; {@code -mon-equipement}, a build worn, « Retirer le kit » hovered;
 * {@code -frappe}, the same just hit: no way out yet; {@code -debloque}, the burst;</li>
 * <li>{@code -inventaire}, « Reprendre mon équipement ».</li>
 * </ul>
 * {@code arene-builds-tous}: the sheet of every line of every build at both levels, to read the texts.
 */
public final class BuildShots
{
    private static final String SPEC = "arene-builds";
    private static final int POSE = 4;

    private BuildShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!spec.equals(SPEC) && !spec.startsWith(SPEC + "-"))
        {
            return false;
        }
        if (spec.equals(SPEC + "-tous"))
        {
            tous(targets);
            return true;
        }
        final Map<String, Integer> rien = Map.of();
        final ArenaBuildStatePayload neuf = BuildsDemo.etat(rien, "", true, 320, 0);
        final ArenaBuildStatePayload porte = BuildsDemo.etat(rien, "feu_meteore", true, 320, 0);
        final ArenaBuildStatePayload ameliore = BuildsDemo.etat(Map.of("feu_meteore", 2), "feu_meteore", true, 320, 0);
        final ArenaBuildStatePayload sansVille = BuildsDemo.etat(rien, "", false, 0, 0);
        final List<UiScenarios.Target> toutes = new ArrayList<>();
        toutes.add(cible("classes", neuf, Niveau.CLASSES, ClasseRpg.FEU, 0, ""));
        toutes.add(cible("builds", neuf, Niveau.BUILDS, ClasseRpg.FEU, 0, ""));
        toutes.add(cible("builds-equipe", porte, Niveau.BUILDS, ClasseRpg.FEU, 0, ""));
        toutes.add(cible("fiche", porte, Niveau.FICHE, ClasseRpg.FEU, 2, ""));
        toutes.add(cible("fiche-apercu", porte, Niveau.FICHE, ClasseRpg.FEU, 2, "Améliorer feu_meteore"));
        toutes.add(cible("fiche-amelioree", ameliore, Niveau.FICHE, ClasseRpg.FEU, 2, ""));
        toutes.add(cible("fiche-amelioree-sort", ameliore, Niveau.FICHE, ClasseRpg.FEU, 1, ""));
        toutes.add(cible("classe-verrouillee", neuf, Niveau.BUILDS, ClasseRpg.VOLEUR, 0, ""));
        toutes.add(cible("fiche-verrouillee", neuf, Niveau.FICHE, ClasseRpg.VOLEUR, 2, ""));
        toutes.add(cible("pauvre", BuildsDemo.etat(rien, "", true, 32, 0), Niveau.FICHE, ClasseRpg.VOLEUR, 0, ""));
        toutes.add(cible("sans-ville", sansVille, Niveau.FICHE, ClasseRpg.VOLEUR, 0, ""));
        toutes.add(cible("sans-ville-classe", sansVille, Niveau.BUILDS, ClasseRpg.VOLEUR, 0, ""));
        toutes.add(cible("sans-ville-ameliorer", BuildsDemo.etat(rien, "feu_meteore", false, 0, 0), Niveau.FICHE, ClasseRpg.FEU, 2, ""));
        toutes.add(cible("mon-equipement", porte, Niveau.CLASSES, ClasseRpg.FEU, 0, "Retirer le kit"));
        toutes.add(cible("frappe", BuildsDemo.etat(rien, "feu_meteore", true, 320, 7 * 20), Niveau.CLASSES, ClasseRpg.FEU, 0, ""));
        toutes.add(cible("debloque", BuildsDemo.etat(Map.of("voleur_assassin", 1), "", true, 270, 0), Niveau.FICHE, ClasseRpg.VOLEUR, 2, "", Resultat.DEBLOQUE));
        toutes.add(new UiScenarios.Target(SPEC + "-inventaire", 10, () -> inventaire(porte), InventoryScreen.class::isInstance));
        for (final UiScenarios.Target cible : toutes)
        {
            if (spec.equals(SPEC) || spec.equals(cible.name()))
            {
                targets.add(cible);
            }
        }
        return true;
    }

    private static UiScenarios.Target cible(final String nom, final ArenaBuildStatePayload etat, final Niveau niveau, final ClasseRpg classe, final int ligne,
      final String survol)
    {
        return cible(nom, etat, niveau, classe, ligne, survol, null);
    }

    private static UiScenarios.Target cible(final String nom, final ArenaBuildStatePayload etat, final Niveau niveau, final ClasseRpg classe, final int ligne,
      final String survol, final Resultat annonce)
    {
        return new UiScenarios.Target(SPEC + "-" + nom, POSE, () -> figer(etat, niveau, classe, 0, ligne, new EcranBuilds.Pose(4200, survol, annonce)),
          EcranBuilds.class::isInstance);
    }

    /** The town's counters go: an arena never shows them (InterregneHud), the captures' world would. */
    private static void figer(final ArenaBuildStatePayload etat, final Niveau niveau, final ClasseRpg classe, final int rang, final int ligne,
      final EcranBuilds.Pose pose)
    {
        // Again at each view: the survival switch of the inventory view, or a respawn, drops the invulnerability
        UiScenarios.protectPlayer();
        Minecraft.getInstance().options.hideGui = true;
        EcranBuilds.figer(new ArenaBuildsPayload(BuildsDemo.builds(), etat), niveau, classe, rang, ligne, pose);
    }

    private static void tous(final List<UiScenarios.Target> targets)
    {
        for (final ArenaBuildsPayload.Build b : BuildsDemo.builds())
        {
            for (int niveau = 1; niveau <= 2; niveau++)
            {
                final ArenaBuildStatePayload etat = BuildsDemo.etat(Map.of(b.id(), niveau), b.id(), true, 320, 0);
                for (int i = 0; i < b.entrees().size(); i++)
                {
                    final int ligne = i;
                    targets.add(new UiScenarios.Target(SPEC + "-tous-" + b.id() + "-" + niveau + "-" + (i + 1), 0,
                      () -> figer(etat, Niveau.FICHE, ClasseRpg.parId(b.classe()), b.rang(), ligne, new EcranBuilds.Pose(4200, "", null)),
                      EcranBuilds.class::isInstance));
                }
            }
        }
    }

    /** In survival on both sides: in creative the inventory turns into the creative one. */
    private static void inventaire(final ArenaBuildStatePayload etat)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null)
        {
            final java.util.UUID id = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayer(id).setGameMode(GameType.SURVIVAL));
        }
        mc.gameMode.setLocalMode(GameType.SURVIVAL);
        UiScenarios.protectPlayer();
        BuildClientParts.demo(etat);
        mc.setScreen(new InventoryScreen(mc.player));
    }

    /** What a target froze for its capture, back to rest before the next one. */
    static void reset()
    {
        BuildClientParts.demo(ArenaBuildStatePayload.VIDE);
        Minecraft.getInstance().options.hideGui = false;
    }
}
