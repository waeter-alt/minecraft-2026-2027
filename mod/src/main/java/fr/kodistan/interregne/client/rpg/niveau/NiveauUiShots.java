package fr.kodistan.interregne.client.rpg.niveau;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.MonteeNiveauPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * UiShot targets whose name starts with {@code niveau} (docs/rpg-niveau.md), delegated from UiScenarios. Each freezes
 * the level-up layer at one instant with a fake announcement; nothing is sent to the server.
 * <ul>
 * <li>{@code niveau}: the five instants below; {@code niveau-all}: every target.</li>
 * <li>{@code niveau-<seconds>} (0.4, 0.9, 1.8, 3.0, 5.6 or any other): class tree 6 to 7, +1 point.</li>
 * <li>{@code niveau-plus3}: weapon tree 4 to 7, +3 points, at 1.8 s.</li>
 * <li>{@code niveau-double}: class and weapon up together, one merged announcement, at 1.8 s.</li>
 * <li>{@code niveau-badge}: the badge alone with 12 points (two-digit counter).</li>
 * <li>{@code niveau-gaucher}: left-handed player holding a shield, off-hand slot on the right, at 5.6 s.</li>
 * </ul>
 */
public final class NiveauUiShots
{
    private static final ResourceLocation CLASSE = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills");
    private static final ResourceLocation ARME = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "weapon_skills");
    private static final String[] INSTANTS = {"0.4", "0.9", "1.8", "3.0", "5.6"};

    private NiveauUiShots()
    {
    }

    /**
     * @param spec the whole spec as typed, lower case ({@code niveau}, {@code niveau-...}, {@code niveau:...})
     */
    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
        final String arg = spec.length() > "niveau".length() ? spec.substring("niveau".length() + 1) : "";
        if (arg.isEmpty() || arg.equals("all"))
        {
            for (final String instant : INSTANTS)
            {
                instant(targets, instant);
            }
            if (arg.isEmpty())
            {
                return;
            }
        }
        if (arg.equals("plus3") || arg.equals("all"))
        {
            targets.add(cible("niveau-plus3", 1.8, List.of(new MonteeNiveauPayload.Montee(ARME, 4, 7)), 3, 3, false));
        }
        if (arg.equals("double") || arg.equals("all"))
        {
            targets.add(cible("niveau-double", 1.8, List.of(new MonteeNiveauPayload.Montee(CLASSE, 6, 7), new MonteeNiveauPayload.Montee(ARME, 4, 5)), 2, 2, false));
        }
        if (arg.equals("badge") || arg.equals("all"))
        {
            targets.add(cible("niveau-badge", 0, List.of(), 0, 12, false));
        }
        if (arg.equals("gaucher") || arg.equals("all"))
        {
            targets.add(cible("niveau-gaucher", 5.6, List.of(new MonteeNiveauPayload.Montee(CLASSE, 6, 7)), 1, 1, true));
        }
        if (!arg.equals("all") && !arg.isEmpty() && Character.isDigit(arg.charAt(0)))
        {
            instant(targets, arg);
        }
    }

    private static void instant(final List<UiScenarios.Target> targets, final String secondes)
    {
        final double t;
        try
        {
            t = Double.parseDouble(secondes);
        }
        catch (final NumberFormatException e)
        {
            return;
        }
        targets.add(cible("niveau-" + secondes, t, List.of(new MonteeNiveauPayload.Montee(CLASSE, 6, 7)), 1, 1, false));
    }

    private static UiScenarios.Target cible(final String nom, final double t, final List<MonteeNiveauPayload.Montee> montees, final int gain, final int nonDepenses,
      final boolean gaucher)
    {
        return new UiScenarios.Target(nom, 0, () -> {
            Minecraft.getInstance().setScreen(null);
            exigerHudLibre(nom);
            MonteeNiveauHud.figer(t, montees, gain, nonDepenses, gaucher);
        });
    }

    /**
     * Fails a HUD target whose scene can't show: UiShot logs the exception as an {@code ERROR at <target>} line and
     * takes no picture. Without it a dead player's death screen (vanilla reopens it on {@code setScreen(null)}) or a menu
     * was captured instead, with no layout problem to report.
     */
    public static void exigerHudLibre(final String cible)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
        {
            throw new IllegalStateException("UiShot " + cible + " : aucun joueur en jeu");
        }
        if (mc.player.isDeadOrDying())
        {
            throw new IllegalStateException("UiShot " + cible + " : joueur mort, le monde de test le fait mourir");
        }
        if (mc.screen != null)
        {
            throw new IllegalStateException("UiShot " + cible + " : écran inattendu " + mc.screen.getClass().getSimpleName() + " au lieu du HUD");
        }
        if (mc.options.hideGui)
        {
            throw new IllegalStateException("UiShot " + cible + " : HUD masqué (F1)");
        }
    }
}
