// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du jeune rodeur, la meute du Rodeur des Racines qui arrive par vagues
// avant lui : plus petit et plus faible que le chef, avec ses propres reglages, et presque muet (ils arrivent par dizaines).
package fr.atelier.grappin;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class JeuneRodeurGameTests {
    private JeuneRodeurGameTests() {
    }

    @GameTest(template = "vide")
    public static void reglagesPropres(GameTestHelper aide) {
        JeuneRodeur j = aide.spawnWithNoFreeWill(Grappin.JEUNE_RODEUR.get(), 1, 2, 1);
        aide.assertTrue(j.getMaxHealth() == Reglages.JEUNE_RODEUR_VIE.get().floatValue(), "vie : " + j.getMaxHealth());
        aide.assertTrue(j.getHealth() == j.getMaxHealth(), "il n'apparait pas avec toute sa vie");
        aide.assertTrue(j.getAttributeValue(Attributes.ATTACK_DAMAGE) == Reglages.JEUNE_RODEUR_MORSURE.get(), "morsure");
        aide.assertTrue(j.degatsCharge() == Reglages.JEUNE_RODEUR_MORSURE.get().floatValue(), "sa charge fait les degats du chef");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void plusPetitQueLeChef(GameTestHelper aide) {
        JeuneRodeur j = aide.spawnWithNoFreeWill(Grappin.JEUNE_RODEUR.get(), 1, 2, 1);
        Rodeur chef = aide.spawnWithNoFreeWill(Grappin.RODEUR.get(), 3, 2, 1);
        aide.assertTrue(j.getBbWidth() < chef.getBbWidth() && j.getBbHeight() < chef.getBbHeight(), "pas plus petit que le chef");
        aide.assertTrue(j.getMaxHealth() < chef.getMaxHealth(), "pas plus faible que le chef");
        aide.assertTrue(j.volumeCri() < chef.volumeCri(), "il crie aussi fort que le chef");
        aide.assertTrue(!j.getTags().contains("suspendu_ss1m"), "il porte l'etiquette du chef");
        aide.succeed();
    }
}
