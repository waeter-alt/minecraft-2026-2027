package fr.kodistan.interregne.client.hut.guerre;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.hut.ClientDiplomacy;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** What the two war windows share: one town facing another, a leather header with a way back to the list of towns. */
abstract class EcranGuerre extends ParchmentScreen
{
    private static final int RETOUR_W = 14;
    private static final int NOM_LIGNES = 3;

    record Zone(int x, int y, int w, int h, Runnable action)
    {
    }

    final IColonyView ville;
    final int autre;
    final List<Zone> zones = new ArrayList<>();
    @Nullable
    private String bulle;

    EcranGuerre(final IColonyView ville, final int autre, final Component titre, @Nullable final Screen parent)
    {
        super(titre, parent);
        this.ville = ville;
        this.autre = autre;
    }

    @Nullable
    final DiplomacySyncPayload sync()
    {
        return ClientDiplomacy.of(ville.getID());
    }

    /** The other town as the server last told it, null once it is gone. */
    @Nullable
    final DiplomacySyncPayload.Entry entree()
    {
        return ClientDiplomacy.entree(ville.getID(), autre);
    }

    /** The tutorial's rival: nothing is lost against it. */
    static boolean rivale(final DiplomacySyncPayload.Entry entree)
    {
        return ClientTutorial.estRivale(entree);
    }

    /** The title when the window is too narrow for the one with the town's name: the name stands under its banner anyway. */
    abstract String titreCourt();

    /** Drawn by {@link #renderFrame} instead, past the back button. */
    @Override
    protected Component shownTitle()
    {
        return Component.empty();
    }

    @Override
    protected Integer headerFill()
    {
        return Palette.LEATHER;
    }

    @Override
    protected int headerText()
    {
        return Palette.GOLD_TEXT;
    }

    void bulle(final String texte)
    {
        bulle = texte;
    }

    final void quitter()
    {
        minecraft.setScreen(parent);
    }

    private void liste()
    {
        if (parent instanceof ColonyHubScreen)
        {
            minecraft.setScreen(parent);
        }
        else if (ville.getTownHall() != null)
        {
            ColonyHubScreen.openOn(ville.getTownHall(), ColonyHubScreen.Page.DIPLOMACY);
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        zones.clear();
        bulle = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (bulle != null)
        {
            graphics.renderTooltip(font, font.split(Component.literal(bulle), 220), mouseX, mouseY);
        }
    }

    @Override
    protected void renderFrame(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        super.renderFrame(graphics, mouseX, mouseY);
        bouton(graphics, mouseX, mouseY, x0 + 6, y0 + 4, RETOUR_W, 13, "<", Ui.ButtonStyle.SECONDARY, true, this::liste);
        final String titre = title.getString();
        graphics.drawString(font, font.width(titre) <= w - 130 ? titre : titreCourt(), x0 + 26, y0 + 7, headerText(), false);
    }

    void bouton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w, final int h, final String texte, final Ui.ButtonStyle style,
      final boolean actif, final Runnable action)
    {
        Ui.button(graphics, font, x, y, w, h, texte, style, actif, Ui.inside(mouseX, mouseY, x, y, w, h));
        if (actif)
        {
            zones.add(new Zone(x, y, w, h, action));
        }
    }

    /** A town's name in bold on three lines at most, cut at its spaces and hyphens. */
    List<Component> nom(final String texte, final int largeur)
    {
        final List<Component> lignes = new ArrayList<>();
        String ligne = "";
        for (final String mot : texte.split("(?<=[ -])"))
        {
            if (!ligne.isEmpty() && font.width(gras((ligne + mot).strip())) > largeur && lignes.size() < NOM_LIGNES - 1)
            {
                lignes.add(gras(Ui.fitBold(font, ligne.strip(), largeur)));
                ligne = "";
            }
            ligne += mot;
        }
        lignes.add(gras(Ui.fitBold(font, ligne.strip(), largeur)));
        return lignes;
    }

    void nom(final GuiGraphics graphics, final List<Component> lignes, final int cx, int y)
    {
        for (final Component ligne : lignes)
        {
            graphics.drawString(font, ligne, cx - font.width(ligne) / 2, y, Palette.INK, false);
            y += 10;
        }
    }

    /** Centred text, wrapped; returns the y under it. */
    int centre(final GuiGraphics graphics, final Component texte, final int cx, int y, final int largeur, final int couleur)
    {
        for (final FormattedCharSequence ligne : font.split(texte, largeur))
        {
            graphics.drawString(font, ligne, cx - font.width(ligne) / 2, y, couleur, false);
            y += 10;
        }
        return y;
    }

    static Component gras(final String texte)
    {
        return Component.literal(texte).withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        for (final Zone zone : List.copyOf(zones))
        {
            if (Ui.inside(mouseX, mouseY, zone.x(), zone.y(), zone.w(), zone.h()))
            {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
                zone.action().run();
                return true;
            }
        }
        return false;
    }
}
