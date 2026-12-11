package fr.kodistan.interregne.client.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The NPC editor's overlay: a compact panel near the top-left corner (what is selected, its pending offset and yaw, the keys
 * that work right now, the server's last answer). Follows the GUI scale: when the help does not fit in one column above the
 * hotbar it goes to two, and narrower than 360 GUI pixels it shows icons instead of words. The NPC aimed at is labelled in
 * the world, above its head ({@link PnjGhostRenderer}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PnjEditorHud
{
    private static final int MARGE = 4;
    private static final int PAD = 4;
    private static final int LIGNE = 10;
    private static final int COMPACT = 360;
    /**
     * Below the top-left corner, where another overlay already writes a line.
     */
    private static final int HAUT = 22;
    private static final int GOUTTIERE = 10;

    private record Aide(String touche, String action, String icone)
    {
    }

    private PnjEditorHud()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "pnj_editeur"), PnjEditorHud::render);
    }

    private static String touche(final KeyMapping key, final String court)
    {
        return key.isDefault() ? court : key.getTranslatedKeyMessage().getString();
    }

    private static String fleches()
    {
        final boolean defaut = PnjEditorKeys.AVANT.isDefault() && PnjEditorKeys.ARRIERE.isDefault() && PnjEditorKeys.GAUCHE.isDefault() && PnjEditorKeys.DROITE.isDefault();
        return defaut ? "↑↓←→" : PnjEditorKeys.AVANT.getTranslatedKeyMessage().getString() + "…";
    }

    private static List<Aide> aides(final boolean selection)
    {
        final List<Aide> rows = new ArrayList<>();
        if (selection)
        {
            rows.add(new Aide(fleches(), "déplacer (½ bloc)", "✥"));
            rows.add(new Aide(PnjEditorKeys.MONTER.isDefault() && PnjEditorKeys.DESCENDRE.isDefault() ? "PgHaut/Bas" : touche(PnjEditorKeys.MONTER, ""), "monter, descendre", "⇕"));
            rows.add(new Aide("Molette", "tourner (15°)", "⟲"));
            rows.add(new Aide("Maj", "pas fin (1/16, 1°)", "◦"));
            rows.add(new Aide(touche(PnjEditorKeys.RETICULE, "Fin"), "au réticule", "⌖"));
            rows.add(new Aide(touche(PnjEditorKeys.ORIGINE, "Origine"), "place d'origine", "⌂"));
            rows.add(new Aide(touche(PnjEditorKeys.ENREGISTRER, "Entrée"), "enregistrer", "✔"));
        }
        else
        {
            rows.add(new Aide("Clic G", "choisir le PNJ visé", "⌖"));
        }
        rows.add(new Aide(touche(PnjEditorKeys.ANNULER, "Ctrl+Z"), "annuler", "↶"));
        rows.add(new Aide(touche(PnjEditorKeys.LISTE, "Inser"), "liste des PNJ", "☰"));
        if (selection)
        {
            rows.add(new Aide("Clic D", "lâcher", "⊘"));
        }
        rows.add(new Aide(touche(PnjEditorKeys.BASCULE, "F7"), "quitter l'éditeur", "✕"));
        return rows;
    }

    static String nombre(final double v)
    {
        final String s = String.format(Locale.FRANCE, "%.2f", Math.abs(v));
        return (v < -1e-9 ? "−" : v > 1e-9 ? "+" : "") + s;
    }

    public static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        final PnjEditorMode.Vue vue = PnjEditorMode.vue();
        if (!vue.actif() || mc.options.hideGui || mc.player == null)
        {
            return;
        }
        final Font font = mc.font;
        final int screenW = graphics.guiWidth();
        final boolean sel = vue.selection() != null;
        final List<Aide> aides = aides(sel);
        final String titre = "Éditeur de PNJ";
        final int maxW = screenW - 2 * MARGE - 2 * PAD;
        // Below the hearts and the hotbar's top, whatever the width: the panel never reaches them
        final int limite = graphics.guiHeight() - 42;

        // Words in one column first; then two columns, then icons (first of all when narrower than 360): the first that fits
        final boolean[][] essais = screenW < COMPACT ? new boolean[][] {{true, false}, {true, true}} : new boolean[][] {{false, false}, {false, true}, {true, false}, {true, true}};
        Plan plan = null;
        for (final boolean[] essai : essais)
        {
            plan = plan(font, vue, aides, titre, essai[0], essai[1] ? 2 : 1, maxW);
            if (plan.helpBlockW() <= maxW && HAUT + plan.h() <= limite)
            {
                break;
            }
        }
        final int x = MARGE;
        final int y = HAUT;
        final int innerW = plan.innerW();
        Ui.plate(graphics, x, y, x + innerW + 2 * PAD, y + plan.h(), Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        int ty = y + PAD;
        final int tx = x + PAD;
        graphics.drawString(font, titre, tx, ty, Palette.INK, false);
        ty += LIGNE + 2;
        for (int i = 0; i < plan.etat().size(); i++)
        {
            graphics.drawString(font, plan.etat().get(i), tx, ty, i < plan.lignesNom() ? Palette.INK : Palette.MUTED, false);
            ty += LIGNE;
        }
        for (final FormattedCharSequence line : plan.attente())
        {
            graphics.drawString(font, line, tx, ty, Palette.AMBER_TEXT, false);
            ty += LIGNE;
        }
        graphics.fill(tx, ty, tx + innerW, ty + 1, Palette.RULE);
        ty += 3;
        final int rows = (aides.size() + plan.cols() - 1) / plan.cols();
        for (int i = 0; i < aides.size(); i++)
        {
            final Aide a = aides.get(i);
            final int col = i / rows;
            final int cx = tx + col * (plan.helpW() + GOUTTIERE);
            final int cy = ty + (i % rows) * LIGNE;
            graphics.drawString(font, a.touche(), cx, cy, Palette.LEATHER, false);
            graphics.drawString(font, plan.icones() ? a.icone() : a.action(), cx + plan.keyW() + 6, cy, Palette.INK, false);
        }
        ty += rows * LIGNE;
        if (!plan.msg().isEmpty())
        {
            ty += 1;
            graphics.fill(tx, ty, tx + innerW, ty + 1, Palette.RULE);
            ty += 3;
            for (final FormattedCharSequence line : plan.msg())
            {
                graphics.drawString(font, line, tx, ty, vue.messageOk() ? Palette.GREEN : Palette.RED, false);
                ty += LIGNE;
            }
        }
    }

    private record Plan(boolean icones, int cols, int keyW, int helpW, int helpBlockW, int innerW, List<FormattedCharSequence> etat, int lignesNom,
                        List<FormattedCharSequence> attente, List<FormattedCharSequence> msg, int h)
    {
    }

    private static Plan plan(final Font font, final PnjEditorMode.Vue vue, final List<Aide> aides, final String titre, final boolean icones, final int cols, final int maxW)
    {
        int keyW = 0;
        int actW = 0;
        for (final Aide a : aides)
        {
            keyW = Math.max(keyW, font.width(a.touche()));
            actW = Math.max(actW, font.width(icones ? a.icone() : a.action()));
        }
        final int helpW = keyW + 6 + actW;
        final int helpBlockW = cols * helpW + (cols - 1) * GOUTTIERE;
        final int innerW = Math.min(Math.max(Math.max(helpBlockW, font.width(titre)), 150), maxW);
        final boolean sel = vue.selection() != null;
        // The state lines wrap rather than cut: a long NPC name is read whole
        final List<FormattedCharSequence> etat = new ArrayList<>(font.split(Component.literal(sel ? vue.selection() : "Aucun PNJ choisi"), innerW));
        final int lignesNom = etat.size();
        etat.addAll(font.split(Component.literal(sel ? vue.cle() + (vue.modifie() ? " · modifié" : "") : "Visez-en un, puis clic gauche."), innerW));
        if (sel)
        {
            etat.addAll(font.split(Component.literal("x " + nombre(vue.dx()) + "  y " + nombre(vue.dy()) + "  z " + nombre(vue.dz()) + "  " + Math.round(vue.lacet()) + "°"), innerW));
        }
        final List<FormattedCharSequence> attente = sel && vue.enAttente() ? font.split(Component.literal("Non enregistré (Entrée)"), innerW) : List.of();
        final List<FormattedCharSequence> msg = vue.message() != null ? font.split(Component.literal(vue.message()), innerW) : List.of();
        final int rows = (aides.size() + cols - 1) / cols;
        final int h = PAD + LIGNE + 2 + etat.size() * LIGNE + attente.size() * LIGNE + 3 + rows * LIGNE + (msg.isEmpty() ? 0 : 4 + msg.size() * LIGNE) + PAD - 2;
        return new Plan(icones, cols, keyW, helpW, helpBlockW, innerW, etat, lignesNom, attente, msg, h);
    }
}
