package fr.kodistan.interregne.client.hut.guerre;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.client.hut.ClientDiplomacy;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Repit;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * A war from its departure to its end, for either side: the attacker on the left, its troops walking to the town on the right,
 * the time before they arrive, and « Se rendre ». It closes by itself once the war is over.
 */
public final class MarcheScreen extends EcranGuerre
{
    private static final int SOLDATS = 5;
    private static final int TICKS_ENTRE_DEUX_NOUVELLES = 100;

    private final Repit confirmation = new Repit();
    private final Troupe[] soldats = new Troupe[2];
    private boolean confirmer;
    private int ticks;

    private MarcheScreen(final IColonyView ville, final DiplomacySyncPayload.Entry guerre, @Nullable final Screen parent)
    {
        super(ville, guerre.id(), Component.literal(guerre.attaquante() ? "En guerre contre " + guerre.name() : guerre.name() + " t'attaque !"), parent);
    }

    /** @param parent where Escape goes back to, null for the game */
    public static void ouvrir(final IColonyView ville, final DiplomacySyncPayload.Entry guerre, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new MarcheScreen(ville, guerre, parent));
    }

    @Override
    String titreCourt()
    {
        final DiplomacySyncPayload.Entry guerre = entree();
        return guerre == null || guerre.attaquante() ? "En guerre" : "On t'attaque !";
    }

    @Override
    protected void init()
    {
        super.init();
        final DiplomacySyncPayload.Entry guerre = entree();
        if (soldats[0] == null && guerre != null)
        {
            for (int i = 0; i < 2; i++)
            {
                // The enemy's schools are not known here
                soldats[i] = Troupe.de(i == 1, guerre.attaquante() ? Troupe.niveau(ville, i == 1) : 1, true);
            }
        }
    }

    @Override
    public void tick()
    {
        final DiplomacySyncPayload.Entry guerre = entree();
        if (guerre == null || !guerre.etat().guerre())
        {
            quitter();
            return;
        }
        // The soldiers still standing, and the end of a war nobody is told about here
        if (++ticks % TICKS_ENTRE_DEUX_NOUVELLES == 0)
        {
            ClientDiplomacy.refresh(ville.getID());
        }
        for (final Troupe soldat : soldats)
        {
            if (soldat != null)
            {
                soldat.tick();
            }
        }
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final DiplomacySyncPayload.Entry guerre = entree();
        if (guerre == null)
        {
            return;
        }
        final boolean attaque = guerre.attaquante();
        final int colonne = Math.min(120, w / 5 + 4);
        final int drapeau = Math.min(colonne - 20, (h - 120) / 2);
        // Centred between the header and « Se rendre » with its warning
        final int haut = y0 + 22 + Math.max(4, (h - 70 - Math.max(100, 2 * drapeau + 28)) / 2);
        final int gauche = x0 + 4 + colonne / 2;
        final int droite = x0 + w - 4 - colonne / 2;
        final String moi = ville.getName();
        Drapeau.grand(graphics, ClientDiplomacy.drapeau(attaque ? ville.getID() : autre), gauche, haut, drapeau);
        Drapeau.grand(graphics, ClientDiplomacy.drapeau(attaque ? autre : ville.getID()), droite, haut, drapeau);
        nom(graphics, nom(attaque ? moi : guerre.name(), colonne), gauche, haut + 2 * drapeau + 8);
        nom(graphics, nom(attaque ? guerre.name() : moi, colonne), droite, haut + 2 * drapeau + 8);

        final int cx = x0 + w / 2;
        final int largeur = w - 2 * colonne - 16;
        final int texteW = largeur + 12;
        final int reste = ClientDiplomacy.avantArrivee(ville.getID(), guerre);
        final boolean bataille = guerre.etat() == DiplomacySyncPayload.Etat.BATAILLE;
        final boolean attend = !bataille && guerre.arrivee() == DiplomacySyncPayload.ATTEND_LE_JOUEUR;
        final int barreY = haut + 74;
        if (bataille)
        {
            centre(graphics, gras("La bataille a commencé !"), cx, haut + 4, texteW, Palette.INK);
            final int n = guerre.troupes();
            centre(graphics, Component.literal(attaque ? n + (n > 1 ? " soldats debout" : " soldat debout") : n + (n > 1 ? " assaillants debout" : " assaillant debout")), cx,
              haut + 26, texteW, attaque ? Palette.INK : Palette.RED);
        }
        else if (attend)
        {
            centre(graphics, Component.literal(attaque ? "Tes troupes sont devant la ville" : "Ses troupes approchent"), cx, haut + 4, texteW, Palette.INK);
        }
        else
        {
            centre(graphics, Component.literal(attaque ? "Tes troupes arrivent dans" : "Ses troupes arrivent dans"), cx, haut, texteW, Palette.INK);
            // At 0:00 the ground is still loading: the clock stays there, half a minute at most
            final Component horloge = gras(reste / 60 + ":" + String.format("%02d", reste % 60));
            graphics.pose().pushPose();
            graphics.pose().translate(cx, haut + 22, 0);
            graphics.pose().scale(2, 2, 1);
            graphics.drawString(font, horloge, -font.width(horloge) / 2, 0, Palette.RED, false);
            graphics.pose().popPose();
        }

        final float avance = bataille ? 1 : attend ? 0.9F : 1 - Mth.clamp(reste / (float) Math.max(1, Config.WAR_MARCH_SECONDS.get()), 0, 1);
        final int barreX = cx - largeur / 2;
        Ui.progressBar(graphics, barreX, barreY, largeur, 7, avance, Palette.RED, Palette.EDGE);
        final int front = barreX + Math.round(largeur * avance);
        for (int i = 0; i < Math.min(SOLDATS, guerre.troupes() == 0 ? SOLDATS : guerre.troupes()); i++)
        {
            final Troupe soldat = soldats[i % 2];
            final int x = front - 8 - i * 14;
            if (soldat != null && x > barreX - 2)
            {
                soldat.dessiner(graphics, x, barreY - 1, 24, Troupe.PROFIL);
            }
        }
        centre(graphics, gras(!attaque ? "Protège ton hôtel de ville !" : attend ? "Rejoins-les !" : "Prends son hôtel de ville !"), cx, barreY + 16, texteW, Palette.INK);
        rendre(graphics, mouseX, mouseY, guerre, cx);
    }

    private void rendre(final GuiGraphics graphics, final int mouseX, final int mouseY, final DiplomacySyncPayload.Entry guerre, final int cx)
    {
        final boolean rivale = rivale(guerre);
        // The rival takes no surrender
        if (!Membership.isMember(ville, minecraft.player) || rivale && !guerre.attaquante())
        {
            return;
        }
        final int y = actionY();
        final int bw = 84;
        if (!confirmer)
        {
            bouton(graphics, mouseX, mouseY, cx - bw / 2, y, bw, Ui.BUTTON_H, "Se rendre", Ui.ButtonStyle.SECONDARY, true, () -> {
                confirmer = true;
                confirmation.armer();
            });
            return;
        }
        final Component perte = gras(rivale ? "Tes couronnes et ta ville restent intactes, et tu pourras l'attaquer de nouveau."
          : "Tu perds la guerre" + (guerre.tributSiPerdu() > 0 ? " et " + Wallet.couronnes(guerre.tributSiPerdu(), null) : "") + ".");
        centre(graphics, perte, cx, y - 4 - 10 * font.split(perte, w - 16).size(), w - 16, rivale ? Palette.INK : Palette.RED);
        bouton(graphics, mouseX, mouseY, cx - bw - 3, y, bw, Ui.BUTTON_H, "Confirmer", Ui.ButtonStyle.DANGER, true, () -> {
            if (!confirmation.retient())
            {
                confirmer = false;
                ClientDiplomacy.act(ville.getID(), DiplomacyActionPayload.SE_RENDRE, autre);
            }
        });
        bouton(graphics, mouseX, mouseY, cx + 3, y, bw, Ui.BUTTON_H, "Continuer", Ui.ButtonStyle.SECONDARY, true, () -> confirmer = false);
    }

    /** Dev captures: « Se rendre » already clicked. */
    public void devConfirmer()
    {
        confirmer = true;
    }
}
