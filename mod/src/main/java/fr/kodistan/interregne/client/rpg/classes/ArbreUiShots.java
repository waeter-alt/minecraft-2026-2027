package fr.kodistan.interregne.client.rpg.classes;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.rpg.niveau.NiveauUiShots;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.client.Minecraft;
import net.puffish.skillsmod.client.gui.SkillsScreen;

import java.util.List;

/**
 * UiShot targets of the guide over Puffish's tree and of the K reminder, delegated from UiScenarios by the spec
 * {@code arbreclasses} (the {@code classes} prefix belongs to the gallery's ClassesUiShots). The real tree opens behind,
 * the class state is frozen ({@link ArbreGuide#figer}): nothing is sent to the server.
 * <ul>
 * <li>{@code arbreclasses}: the four below; {@code arbreclasses:<class id>} the same for that class (warrior otherwise).</li>
 * <li>{@code classes-arbre}: outfit received, frame + « Clique sur ce livre… ».</li>
 * <li>{@code classes-arbre-ouverte}: « Ta voie est ouverte… » + « Jouer » (the tree behind keeps its root untaken).</li>
 * <li>{@code classes-recuperer}: « Récupérer mes points » with points spent; {@code classes-recuperer-confirme}: its
 * confirmation. The targets above show the button grey.</li>
 * <li>{@code classes-deux-voies}: the warrior's and the fire paths really taken on the integrated server (13 points),
 * the tree zoomed out on both. Last: it leaves the player's tree that way.</li>
 * <li>{@code classes-tard}: « Équipement offert » + its bubble.</li>
 * <li>{@code classes-rappel-k}: back in game, the K reminder over the hotbar.</li>
 * </ul>
 */
public final class ArbreUiShots
{
    public static final String PREFIXE = "arbreclasses";

    private ArbreUiShots()
    {
    }

    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
        final int colon = spec.indexOf(':');
        final ClasseRpg parId = colon < 0 ? null : ClasseRpg.parId(spec.substring(colon + 1));
        final ClasseRpg classe = parId == null ? ClasseRpg.GUERRIER : parId;
        targets.add(arbre("classes-arbre", ArbreGuide.Fige.ARBRE, classe));
        targets.add(arbre("classes-arbre-ouverte", ArbreGuide.Fige.OUVERTE, classe));
        targets.add(arbre("classes-tard", ArbreGuide.Fige.TARD, null));
        targets.add(points("classes-recuperer", classe, false));
        targets.add(points("classes-recuperer-confirme", classe, true));
        targets.add(new UiScenarios.Target("classes-rappel-k", 0, () -> {
            ArbreGuide.figer(null, null, false);
            Minecraft.getInstance().setScreen(null);
            NiveauUiShots.exigerHudLibre("classes-rappel-k");
            ArbreGuide.figer(null, null, true);
        }, java.util.Objects::isNull));
        targets.add(deuxVoies());
    }

    /** Warrior's seven nearest nodes and fire's six: 13 points over two paths (node ids of Skill Tree RPG's skills.json). */
    private static final List<String> DEUX_VOIES = List.of(
      "e5ljj7jx6pmdjatf", "jo7zae6quimtvale", "fcdh1w77xh6xcy21", "zt7gapibsbn7uaum", "xj4cmdbhh1lnqc1u", "0ahpirvac4whfl6b", "1int91be6gixqqnq",
      "m1pc5vz73nx4b28c", "5finy8ushehch66n", "2ied8j8jkna9q3sb", "lwmfdsnzvemm492u", "nejd72tr8e37suu6", "jf9g15hlqy81pt15");

    private static UiScenarios.Target deuxVoies()
    {
        return new UiScenarios.Target("classes-deux-voies", 30, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            ArbreGuide.figer(ArbreGuide.Fige.ARBRE, ClasseRpg.GUERRIER, false);
            ArbreGuide.figerPoints(DEUX_VOIES.size(), false);
            final var serveur = mc.getSingleplayerServer();
            final var uuid = mc.player.getUUID();
            serveur.submit(() -> {
                final var player = serveur.getPlayerList().getPlayer(uuid);
                final var categorie = net.puffish.skillsmod.api.SkillsAPI.getCategory(ClassesTouche.CLASSES).orElseThrow();
                categorie.unlock(player);
                categorie.resetSkills(player);
                categorie.addPoints(player, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("interregne", "uishot"), DEUX_VOIES.size());
                DEUX_VOIES.forEach(id -> categorie.getSkill(id).orElseThrow().unlock(player));
            }).join();
            ClassesTouche.ouvrirArbre();
            ArbreGuide.cadrer(mc.screen, 0.35f);
        }, screen -> screen instanceof SkillsScreen);
    }

    private static UiScenarios.Target points(final String nom, final ClasseRpg classe, final boolean confirme)
    {
        return new UiScenarios.Target(nom, 20, () -> {
            Minecraft.getInstance().setScreen(null);
            ArbreGuide.figer(ArbreGuide.Fige.ARBRE, classe, false);
            ArbreGuide.figerPoints(13, confirme);
            ClassesTouche.ouvrirArbre();
        }, screen -> screen instanceof SkillsScreen);
    }

    private static UiScenarios.Target arbre(final String nom, final ArbreGuide.Fige etat, final ClasseRpg classe)
    {
        return new UiScenarios.Target(nom, 20, () -> {
            Minecraft.getInstance().setScreen(null);
            ArbreGuide.figer(etat, classe, false);
            ClassesTouche.ouvrirArbre();
        }, screen -> screen instanceof SkillsScreen);
    }
}
