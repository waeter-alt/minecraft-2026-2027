package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.StylesJoueurs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * The style chosen belongs to the world it was chosen in (R28): saved with it, read back with it, unknown to any other.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class StylesJoueursTests
{
    private StylesJoueursTests()
    {
    }

    @GameTest(template = "empty", batch = "styles")
    public static void styleRetenuParLeMondeSeulement(final GameTestHelper helper)
    {
        final var registres = helper.getLevel().registryAccess();
        final UUID joueur = UUID.randomUUID();
        final StylesJoueurs monde = new StylesJoueurs();
        helper.assertTrue(monde.de(joueur).isEmpty(), "un monde neuf ne connaît aucun choix");
        monde.choisir(joueur, "Pagoda");
        helper.assertTrue(monde.isDirty(), "choix pas marqué à enregistrer");
        final StylesJoueurs relu = StylesJoueurs.load(monde.save(new CompoundTag(), registres), registres);
        helper.assertTrue("Pagoda".equals(relu.de(joueur)), "choix perdu au redémarrage : " + relu.de(joueur));
        helper.assertTrue(relu.de(UUID.randomUUID()).isEmpty(), "le choix d'un joueur passe à un autre");
        relu.choisir(joueur, " ");
        helper.assertTrue("Pagoda".equals(relu.de(joueur)), "un nom vide efface le choix");
        relu.choisir(joueur, "Shire");
        helper.assertTrue("Shire".equals(relu.de(joueur)), "nouveau choix ignoré");
        helper.assertTrue(new StylesJoueurs().de(joueur).isEmpty(), "un autre monde garde le choix du premier");
        // The world's own copy, as the packet and the login read it
        final StylesJoueurs ici = StylesJoueurs.get(helper.getLevel().getServer());
        helper.assertTrue(ici.de(joueur).isEmpty(), "joueur neuf déjà connu ici");
        ici.choisir(joueur, "Pagoda");
        helper.assertTrue("Pagoda".equals(StylesJoueurs.get(helper.getLevel().getServer()).de(joueur)), "choix pas gardé par le monde");
        helper.succeed();
    }
}
