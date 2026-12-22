package fr.kodistan.interregne.client.hut.membres;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.rpg.classes.Effets;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.MembresEtatPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The celebration at the one who accepts (mock-up {@code fete}): « TU REJOINS / TOWN » lands at the top, the two players
 * slide in arms raised on each side of the town's banner, sparks burst, then « Tu diriges la ville avec X. » and « Voir
 * la ville », which opens the town hall on its members.
 */
public final class Fete extends Screen
{
    private static final int NUIT = 0xFF0B0705;

    private final String ville;
    private final String par;
    private final UUID parUuid;
    private final String texValeur;
    private final String texSignature;
    private final ItemStack banniere;
    private final long debut;
    @Nullable
    private final Double fige;
    private int[] bouton = new int[4];

    Fete(final String ville, final String par, final UUID parUuid, final String texValeur, final String texSignature, final ItemStack banniere,
         @Nullable final Double fige)
    {
        super(Component.literal("Tu rejoins " + ville));
        this.ville = ville;
        this.par = par;
        this.parUuid = parUuid;
        this.texValeur = texValeur;
        this.texSignature = texSignature;
        this.banniere = banniere;
        this.fige = fige;
        this.debut = Util.getMillis();
        if (fige == null)
        {
            LettreInvitation.jouer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
        }
    }

    /** UiShot: frozen at {@code t} seconds. */
    public static Fete figee(final String ville, final String par, final UUID parUuid, final ItemStack banniere, final double t)
    {
        return new Fete(ville, par, parUuid, "", "", banniere, t);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
    }

    private double temps()
    {
        return fige != null ? fige : (Util.getMillis() - debut) / 1000.0;
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        final double t = temps();
        final int gw = width;
        final int gh = height;
        final double mx = gw / 2.0;
        final double sol = gh - 74;
        final double hp = Math.min((sol - 66) / 1.12, 190);
        final double my = sol - hp * 0.5;
        final double e = Effets.rebond(t / 0.45);
        g.fill(0, 0, gw, gh, Effets.alpha(NUIT, 0.76));
        Effets.halo(g, mx, my, gh * 0.8, Dessin.GOLD, 0.3);
        Effets.rayons(g, mx, my, gh * 0.85 * Effets.doux(t / 0.5), Dessin.GOLD, t, 0.55 + 0.4 * Math.exp(-t));
        Effets.braises(g, t, Dessin.GOLD, mx - hp, mx + hp, sol, hp * 1.2, 34, 5);

        // The banner drops in, bouncing
        final double bh = hp * 1.02;
        final double by = sol - hp * 1.08 - (1 - e) * 60;
        Effets.objet(g, banniere, mx - bh / 2, by, bh);
        Effets.ellipse(g, mx, sol, hp * 0.8, hp * 0.06, Effets.alpha(Dessin.GOLD, 0.25));

        // The two of them slide in from the sides
        final double ec = hp * 0.44;
        final double gl = (1 - Effets.doux(t / 0.5)) * gw * 0.5;
        Personnage.dessiner(g, peauInviteur(), mx - ec - gl, sol, hp * 0.92, 0.35, 0.08, Personnage.Pose.LEVE, t);
        final PlayerSkin moi = minecraft.player != null ? minecraft.player.getSkin() : Tetes.peau(UUID.randomUUID(), "", "", "");
        Personnage.dessiner(g, moi, mx + ec + gl, sol, hp * 0.92, -0.35, 0.08, Personnage.Pose.LEVE_G, t);
        Effets.gerbe(g, t - 0.35, mx, my, Dessin.GOLD, 120, 9, 1.2);
        g.fill(0, 0, gw, gh, Effets.alpha(0xFFFFFFFF, 0.7 * Math.exp(-t * 8)));

        // « TU REJOINS » and the town's name, landing big then settling
        final Component nom = Component.literal(ville.toUpperCase(Locale.FRENCH)).withStyle(ChatFormatting.BOLD);
        final int k = Math.max(1, Math.min(gw >= 420 ? 3 : 2, (gw - 16) / Math.max(1, font.width(nom))));
        Effets.fondu(g, t / 0.2, () -> {
            final int ty = 25;
            g.drawCenteredString(font, "TU REJOINS", (int) Math.round(mx), ty - 20, 0xFFFFF1B8);
            final float s = (float) ((1.6 - 0.6 * e) * k);
            g.pose().pushPose();
            g.pose().translate(mx, ty + 4 * k, 0);
            g.pose().scale(s, s, 1);
            g.drawString(font, nom, -font.width(nom) / 2, -4, Palette.GOLD_TEXT, true);
            g.pose().popPose();
            final int l = (int) Math.round(Effets.doux((t - 0.2) / 0.5) * Math.min(130, gw * 0.36));
            g.fill((int) Math.round(mx) - l, ty + 8 * k + 4, (int) Math.round(mx) + l, ty + 8 * k + 5, Dessin.GOLD);
        });

        final double v = t - 0.8;
        if (v < 0)
        {
            return;
        }
        Effets.fondu(g, v / 0.3, () -> {
            final Component a = Component.literal(Avis.insec("Tu diriges la ville avec " + par + ".")).withStyle(ChatFormatting.BOLD);
            final int w = Math.min(gw - 12, font.width(a) + 24);
            final int x = (int) (mx - w / 2.0);
            final int y = gh - 62 + (int) Math.round((1 - Effets.doux(v / 0.35)) * 12);
            final List<FormattedCharSequence> lignes = font.split(a, w - 12);
            Avis.parchemin(g, x, y, x + w, y + 12 + lignes.size() * 10);
            for (int i = 0; i < lignes.size(); i++)
            {
                g.drawString(font, lignes.get(i), (int) Math.round(mx - font.width(lignes.get(i)) / 2.0), y + 7 + i * 10, Palette.INK, false);
            }
            final String b = "Voir la ville";
            final int q = font.width(b) + 24;
            bouton = new int[] {(int) (mx - q / 2.0), gh - 26, q, 18};
            final boolean sur = fige == null && mouseX >= bouton[0] && mouseX < bouton[0] + q && mouseY >= bouton[1] && mouseY < bouton[1] + 18;
            Ui.button(g, font, bouton[0], bouton[1], q, 18, b, Ui.ButtonStyle.PRIMARY, true, sur);
        });
    }

    private PlayerSkin peauInviteur()
    {
        for (final MembresEtatPayload.Membre m : ClientMembres.etat().membres())
        {
            if (m.uuid().equals(parUuid))
            {
                return Tetes.peau(m.uuid(), m.nom(), m.texValeur(), m.texSignature());
            }
        }
        return Tetes.peau(parUuid, par, texValeur, texSignature);
    }

    @Override
    public boolean mouseClicked(final double x, final double y, final int button)
    {
        if (button == 0 && temps() > 0.8 && x >= bouton[0] && x < bouton[0] + bouton[2] && y >= bouton[1] && y < bouton[1] + bouton[3])
        {
            LettreInvitation.jouer(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f);
            voirLaVille();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    /** The town hall on its members' page, when the town's view already reached this client; else back to the game. */
    private void voirLaVille()
    {
        final Minecraft mc = Minecraft.getInstance();
        final int id = ClientMembres.etat().villeId();
        final IColonyView view = id < 0 || mc.level == null ? null : IColonyManager.getInstance().getColonyView(id, mc.level.dimension());
        if (view == null || view.getTownHall() == null)
        {
            mc.setScreen(null);
            return;
        }
        ColonyHubScreen.open(view.getTownHall());
        MembresScreen.open(view.getTownHall(), mc.screen);
    }
}
