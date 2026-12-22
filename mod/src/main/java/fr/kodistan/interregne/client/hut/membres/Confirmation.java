package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The confirmation drawn over the members' page before a move that cannot be taken back (leaving, sending away, the
 * last member's abandon): a parchment in steps, « Rester » always on the left, « Continuer » to go on, and on the last
 * step a red bar the player holds down for 1.6 s, which falls back in 0.4 s when let go.
 */
public final class Confirmation
{
    private static final ResourceLocation REGION = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_region.png");
    private static final ResourceLocation COIN = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_coin.png");
    private static final ResourceLocation INFLUENCE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");
    private static final long REMPLIR_MS = 1600;
    private static final long RETOMBER_MS = 400;

    public record Ligne(Icon icone, String texte)
    {
    }

    /**
     * @param tenir the label of the bar to hold down on the last step, null on the others
     */
    public record Etape(String titre, List<Ligne> lignes, @Nullable String tenir)
    {
    }

    private final List<Etape> etapes;
    private final Runnable fin;
    private int etape;
    private float tenu;
    private long dernier;
    private long ouverte = Util.getMillis();
    private boolean presse;
    private boolean fermee;
    /** UiShot: the step and the bar frozen; null = live. */
    @Nullable
    private Float tenuFixe;
    private boolean figee;

    // Where the buttons were drawn this frame
    private int bx, by, bRester, bAutre;

    public Confirmation(final List<Etape> etapes, final Runnable fin)
    {
        this.etapes = etapes;
        this.fin = fin;
    }

    // --- The three confirmations of the town hall, texts of the validated mock-up ---

    public static Confirmation quitter(final String ville, final String reste, final Runnable fin)
    {
        return new Confirmation(List.of(
          new Etape("Quitter " + ville + " ?", List.of(
            new Ligne(Icon.texture(REGION, 16), reste + " garde la ville, ses bâtiments et son trésor."),
            new Ligne(Icon.of(Items.CLOCK), "Tu attendras 24 h avant de rejoindre ou de fonder une ville.")), null),
          new Etape("Tu pars vraiment ?", List.of(
            new Ligne(Icon.of(Items.BELL), reste + " reçoit la nouvelle tout de suite. Pour revenir, il te faudra une nouvelle invitation.")),
            "Maintiens pour quitter")), fin);
    }

    public static Confirmation renvoi(final String autre, final Runnable fin)
    {
        return new Confirmation(List.of(
          new Etape("Renvoyer " + autre + " ?", List.of(
            new Ligne(Icon.of(Items.BELL), autre + " reçoit un préavis de 24 h tout de suite."),
            new Ligne(Icon.module("family"), "Ensuite, " + autre + " pourra rejoindre une autre ville sans attendre.")), null),
          new Etape("Tu confirmes le renvoi ?", List.of(
            new Ligne(Icon.of(Items.CLOCK), "Dans 24 h, " + autre + " ne fera plus partie de ta ville.")),
            "Maintiens pour renvoyer")), fin);
    }

    public static Confirmation dernier(final String ville, final ItemStack banniere, final Runnable fin)
    {
        final Icon ban = Icon.of(banniere);
        return new Confirmation(List.of(
          new Etape("Tu es le dernier membre", List.of(
            new Ligne(ban, "Si tu pars, " + ville + " sera abandonnée."),
            new Ligne(Icon.of(Items.CLOCK), "Tu attendras 24 h avant de rejoindre ou de fonder une ville.")), null),
          new Etape("Ce que tu perds", List.of(
            new Ligne(Icon.texture(COIN, 16), "Tout le monde pourra piller la ville, trésor compris."),
            new Ligne(Icon.of(Items.IRON_SWORD), "Les habitants restent, mais les gardes ne défendent plus."),
            new Ligne(Icon.texture(INFLUENCE, 16), "L'Influence de la ville est perdue. Guerres, alliances et contrats prennent fin."),
            new Ligne(Icon.texture(REGION, 16), "Un joueur sans ville pourra la revendiquer.")), null),
          new Etape("Abandonner " + ville + " ?", List.of(
            new Ligne(ban, "Tu ne pourras pas revenir en arrière.")),
            "Maintiens pour abandonner")), fin);
    }

    /** UiShot: shows this step, the hold bar filled this much, the pop-in finished. */
    public Confirmation figer(final int etape, final float tenu)
    {
        this.etape = Math.max(0, Math.min(etapes.size() - 1, etape));
        this.tenuFixe = tenu;
        this.figee = true;
        return this;
    }

    public boolean fermee()
    {
        return fermee;
    }

    public void fermer()
    {
        fermee = true;
    }

    /** The pop-in of the mock-up (rebond over 240 ms). */
    private static double rebond(double t)
    {
        t = Math.max(0, Math.min(1, t));
        final double c = 1.9;
        return 1 + (c + 1) * Math.pow(t - 1, 3) + c * Math.pow(t - 1, 2);
    }

    public void render(final GuiGraphics g, final Font font, final int gw, final int gh, final int mouseX, final int mouseY)
    {
        final Etape e = etapes.get(etape);
        final int w = Math.min(246, gw - 24);
        final int[] hl = new int[e.lignes().size()];
        @SuppressWarnings("unchecked") final List<FormattedCharSequence>[] ll = new List[hl.length];
        int somme = 0;
        for (int i = 0; i < hl.length; i++)
        {
            ll[i] = font.split(Component.literal(e.lignes().get(i).texte()), w - 46);
            hl[i] = Math.max(20, ll[i].size() * 10 + 4);
            somme += hl[i];
        }
        final Component titre = Component.literal(e.titre()).withStyle(ChatFormatting.BOLD);
        final List<FormattedCharSequence> lt = font.split(titre, w - 24);
        final int h = 9 + 10 + lt.size() * 10 + 4 + somme + 6 + 18 + 8;
        final int x = (gw - w) >> 1;
        final int y = (gh - h) >> 1;
        final double k = figee ? 1 : rebond((Util.getMillis() - ouverte) / 240.0);

        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, gw, gh, 0x99000000);
        final float s = (float) (0.88 + 0.12 * k);
        g.pose().translate(gw / 2F, gh / 2F, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-gw / 2F, -gh / 2F, 0);

        Dessin.parchemin(g, x, y, x + w, y + h, false);
        g.fill(x + 3, y + 2, x + w - 3, y + 4, Palette.RED);
        final int n = etapes.size();
        for (int i = 0; i < n; i++)
        {
            final int px = x + w / 2 - n * 8 + i * 16 + 1;
            g.fill(px, y + 10, px + 14, y + 12, i <= etape ? Palette.RED : Palette.RULE);
        }
        int cy = y + 18;
        for (final FormattedCharSequence l : lt)
        {
            g.drawString(font, l, x + 12 + (w - 24 - font.width(l)) / 2, cy, Palette.INK, false);
            cy += 10;
        }
        cy += 4;
        for (int i = 0; i < hl.length; i++)
        {
            e.lignes().get(i).icone().draw(g, x + 14, cy + (hl[i] - 16) / 2, 16);
            int ty = cy + (hl[i] - ll[i].size() * 10) / 2 + 1;
            for (final FormattedCharSequence l : ll[i])
            {
                g.drawString(font, l, x + 36, ty, Palette.INK, false);
                ty += 10;
            }
            cy += hl[i];
        }

        // Mouse in the scaled frame's coordinates
        final double mx = gw / 2.0 + (mouseX - gw / 2.0) / s;
        final double my = gh / 2.0 + (mouseY - gh / 2.0) / s;
        by = y + h - 26;
        final boolean dernierPas = e.tenir() != null;
        final int bd = dernierPas ? Math.max(font.width(e.tenir()) + 12, w - 20 - 62) : (w - 24) >> 1;
        final int br = w - 24 - bd;
        bx = x + 10;
        bRester = br;
        bAutre = bd;
        Ui.button(g, font, bx, by, br, 18, "Rester", Ui.ButtonStyle.PRIMARY, true, Ui.inside(mx, my, bx, by, br, 18));
        final int ax = x + 14 + br;
        if (!dernierPas)
        {
            Ui.button(g, font, ax, by, bd, 18, "Continuer", Ui.ButtonStyle.DANGER, true, Ui.inside(mx, my, ax, by, bd, 18));
        }
        else
        {
            final boolean sur = Ui.inside(mx, my, ax, by, bd, 18);
            final long now = Util.getMillis();
            final long dt = dernier == 0 ? 0 : Math.min(60, now - dernier);
            dernier = now;
            if (tenuFixe == null)
            {
                if (sur && presse)
                {
                    final float avant = tenu;
                    tenu = Math.min(1, tenu + dt / (float) REMPLIR_MS);
                    if ((int) (avant * 6) != (int) (tenu * 6))
                    {
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F + tenu * 0.8F, 0.5F));
                    }
                }
                else
                {
                    tenu = Math.max(0, tenu - dt / (float) RETOMBER_MS);
                }
            }
            final float v = tenuFixe != null ? tenuFixe : tenu;
            Ui.plate(g, ax, by, ax + bd, by + 18, Palette.RED_SOFT, Palette.RED, Palette.RED_SOFT);
            g.fill(ax + 1, by + 2, ax + 1 + Math.round((bd - 2) * v), by + 16, Palette.RED);
            g.drawString(font, e.tenir(), ax + (bd - font.width(e.tenir())) / 2, by + 5, v > 0.5F ? Palette.WHITE : Palette.RED, false);
            if (tenuFixe == null && tenu >= 1)
            {
                tenu = 0;
                presse = false;
                fermee = true;
                fin.run();
            }
        }
        g.pose().popPose();
        lastScale = s;
        lastGw = gw;
        lastGh = gh;
    }

    private float lastScale = 1;
    private int lastGw;
    private int lastGh;

    private double mx(final double mouseX)
    {
        return lastGw / 2.0 + (mouseX - lastGw / 2.0) / lastScale;
    }

    private double my(final double mouseY)
    {
        return lastGh / 2.0 + (mouseY - lastGh / 2.0) / lastScale;
    }

    /** A click anywhere goes to the confirmation: nothing under it can be clicked. */
    public void mouseClicked(final double mouseX, final double mouseY)
    {
        final double x = mx(mouseX);
        final double y = my(mouseY);
        if (Ui.inside(x, y, bx, by, bRester, 18))
        {
            clic();
            fermee = true;
            return;
        }
        final int ax = bx + 4 + bRester;
        if (Ui.inside(x, y, ax, by, bAutre, 18))
        {
            if (etapes.get(etape).tenir() == null)
            {
                clic();
                etape++;
                tenu = 0;
                ouverte = Util.getMillis();
            }
            else
            {
                presse = true;
            }
        }
    }

    public void mouseReleased()
    {
        presse = false;
    }

    private static void clic()
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
