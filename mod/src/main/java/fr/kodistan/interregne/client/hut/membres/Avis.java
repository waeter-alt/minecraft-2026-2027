package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.rpg.classes.Effets;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.network.MembresAvisPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;

/**
 * The town members' notices (mock-up {@code notification}): a parchment toast at the top of the screen with a head or an
 * icon, the title in bold and the detail in amber, a gold burst when the news is good. One at a time, 4.5 s each, in the
 * order they came; never in the chat. Shown in game and over the town hall. A notice waits for the tutorial's banner,
 * the town's entry sign or a level-up on screen, and for the letter or the celebration to close; at the top it steps
 * right of the tutorial's card, or under the screen's middle when there is no room beside it.
 */
public final class Avis
{
    static final double VIE = 4.5;
    private static final double ENTREE = 0.35;
    private static final double SORTIE = 0.4;
    /** The same notice twice in this window (the server's and ours) shows once. */
    private static final long DOUBLON_MS = 8000;

    @Nullable
    private static MembresAvisPayload courant;
    private static long debut;
    @Nullable
    private static String dernierTitre;
    private static long dernierA;
    @Nullable
    private static Fige fige;

    private record Fige(MembresAvisPayload avis, double t, int bord)
    {
    }

    private Avis()
    {
    }

    /** True while a notice is on screen. */
    public static boolean enCours()
    {
        return courant != null;
    }

    /** UiShot: this notice at {@code t} seconds, beside a card whose right edge is {@code bord} (0: no card). */
    public static void figer(final MembresAvisPayload avis, final double t, final int bord)
    {
        fige = new Fige(avis, t, bord);
        sondeVue = false;
    }

    static void vider()
    {
        courant = null;
        fige = null;
        dernierTitre = null;
    }

    // ---- clock ----

    private static boolean libre(final Minecraft mc)
    {
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof LettreInvitation || mc.screen instanceof Fete)
        {
            return false;
        }
        return !Bandeaux.visible() && !fr.kodistan.interregne.client.hud.ColonyBanner.enCours() && !fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud.enCours();
    }

    private static void avancer(final Minecraft mc)
    {
        final long now = Util.getMillis();
        if (courant != null && (now - debut) / 1000.0 > VIE + SORTIE)
        {
            courant = null;
        }
        while (courant == null && !ClientMembres.avis().isEmpty() && libre(mc))
        {
            final MembresAvisPayload a = ClientMembres.avis().poll();
            if (a == null || a.titre().equals(dernierTitre) && now - dernierA < DOUBLON_MS)
            {
                continue;
            }
            courant = a;
            debut = now;
            dernierTitre = a.titre();
            dernierA = now;
            son(a);
        }
    }

    private static void son(final MembresAvisPayload a)
    {
        final SoundEvent son;
        float hauteur = 1f;
        switch (a.genre())
        {
            case MembresAvisPayload.T_REJOINT, MembresAvisPayload.T_PARTI -> son = SoundEvents.NOTE_BLOCK_BELL.value();
            case MembresAvisPayload.T_GARDEE -> son = SoundEvents.BOOK_PAGE_TURN;
            // The player who invited chose a name in the list: the list already rang
            case MembresAvisPayload.T_ENVOYEE -> son = null;
            default -> {
                son = SoundEvents.NOTE_BLOCK_BASS.value();
                hauteur = 0.8f;
            }
        }
        if (son != null)
        {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(son, hauteur, 0.6f));
        }
    }

    // ---- drawing ----

    private static boolean sondeVue;

    /** HUD layer: in game, no screen open. */
    static void hud(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null)
        {
            return;
        }
        dessiner(g, mc);
    }

    /** Over any screen (the town hall above all), above its items. */
    static void ecran(final ScreenEvent.Render.Post event)
    {
        final GuiGraphics g = event.getGuiGraphics();
        g.pose().pushPose();
        g.pose().translate(0, 0, 450);
        dessiner(g, Minecraft.getInstance());
        g.pose().popPose();
    }

    private static void dessiner(final GuiGraphics g, final Minecraft mc)
    {
        final Fige f = fige;
        if (f != null)
        {
            // Released once UiShot's capture of it is taken (its layout probe ran around that frame)
            if (LayoutProbe.active())
            {
                sondeVue = true;
            }
            else if (sondeVue)
            {
                fige = null;
                return;
            }
            dessiner(g, mc.font, g.guiWidth(), g.guiHeight(), f.avis(), f.t(), f.bord());
            return;
        }
        avancer(mc);
        final MembresAvisPayload a = courant;
        if (a == null || mc.options.hideGui)
        {
            return;
        }
        dessiner(g, mc.font, g.guiWidth(), g.guiHeight(), a, (Util.getMillis() - debut) / 1000.0, mc.screen == null ? bordCarte() : 0);
    }

    /**
     * The tutorial card's right edge while it shows at the top left, 0 otherwise. Read from the card's last box
     * (CarteHud keeps it private and is not ours to change).
     */
    private static int bordCarte()
    {
        if (!ClientTutorial.actif())
        {
            return 0;
        }
        try
        {
            if (champCarte == null)
            {
                champCarte = Class.forName("fr.kodistan.interregne.client.tutorial.CarteHud").getDeclaredField("derniere");
                champCarte.setAccessible(true);
            }
            final int[] box = (int[]) champCarte.get(null);
            return box == null ? 0 : box[2];
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            // Its usual width: a third of the screen, 4 from the edge
            return 4 + Math.min(150, Math.max(104, Minecraft.getInstance().getWindow().getGuiScaledWidth() / 3));
        }
    }

    @Nullable
    private static Field champCarte;

    /** Where the toast goes: {x, y, w, h} once in, before its slide. Pure, for the layout's tests. */
    static int[] place(final int gw, final int gh, final int w, final int h, final int bord)
    {
        int x = (gw - w) / 2;
        int y = 8;
        if (bord > 0 && x < bord + 4)
        {
            if (bord + 4 + w <= gw - 4)
            {
                x = bord + 4;
            }
            else
            {
                y = gh - 72 - h;
            }
        }
        return new int[] {x, y, w, h};
    }

    static void dessiner(final GuiGraphics g, final Font font, final int gw, final int gh, final MembresAvisPayload a, final double t, final int bord)
    {
        if (t > VIE + SORTIE)
        {
            return;
        }
        final double s = Effets.doux(t / ENTREE) * (1 - Effets.doux((t - VIE) / SORTIE));
        final Component titre = Component.literal(insec(a.titre())).withStyle(ChatFormatting.BOLD);
        final Component detail = Component.literal(insec(a.detail()));
        final int max = Math.min(230, gw - 24);
        final int w = Math.min(max, Math.max(font.width(titre), Math.min(170, font.width(detail))) + 40);
        final List<FormattedCharSequence> lignesA = font.split(titre, w - 38);
        final List<FormattedCharSequence> lignesB = a.detail().isEmpty() ? List.of() : font.split(detail, w - 38);
        final int h = 10 + (lignesA.size() + lignesB.size()) * 10;
        final int[] p = place(gw, gh, w, h, bord);
        final int x = p[0];
        final int y = (int) Math.round(p[1] - (1 - s) * (h + 14));
        Effets.fondu(g, s, () -> {
            parchemin(g, x, y, x + w, y + h);
            icone(g, a, x, y, h);
            int cy = y + 6;
            for (final FormattedCharSequence l : lignesA)
            {
                g.drawString(font, l, x + 32, cy, Palette.INK, false);
                cy += 10;
            }
            for (final FormattedCharSequence l : lignesB)
            {
                g.drawString(font, l, x + 32, cy, Palette.AMBER_TEXT, false);
                cy += 10;
            }
        });
        if (a.bon() && t < 1.6)
        {
            Effets.gerbe(g, t - 0.1, x + 17, y + h / 2.0, Dessin.GOLD, 30, 4, 0.4);
        }
    }

    /** The mock-up's {@code parchemin}: shadow, rounded paper plate, a thin gold line under its top edge. */
    static void parchemin(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1)
    {
        Dessin.parchemin(g, x0, y0, x1, y1, false);
        g.fill(x0 + 3, y0 + 2, x1 - 3, y0 + 3, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));
    }

    private static void icone(final GuiGraphics g, final MembresAvisPayload a, final int x, final int y, final int h)
    {
        switch (a.genre())
        {
            case MembresAvisPayload.T_QUITTE_BIENTOT -> item(g, new ItemStack(Items.CLOCK), x + 8, y + (h - 18) / 2, 18);
            case MembresAvisPayload.T_QUITTE, MembresAvisPayload.T_RENVOYE -> item(g, Banniere.de(""), x + 7, y + (h - 20) / 2, 20);
            default -> {
                if (a.sujet() != null)
                {
                    Tetes.dessine(g, a.sujet(), a.sujetNom(), a.texValeur(), a.texSignature(), x + 8, y + (h - 18) / 2, 18, false);
                }
                else
                {
                    item(g, new ItemStack(Items.WRITABLE_BOOK), x + 8, y + (h - 18) / 2, 18);
                }
            }
        }
    }

    static void item(final GuiGraphics g, final ItemStack stack, final int x, final int y, final int size)
    {
        Effets.objet(g, stack, x, y, size);
    }

    /** French no-break spaces: before « : ? ! ; », and in « 24 h », « 23 h 59 », kept on one line. */
    static String insec(final String s)
    {
        return Dessin.insecables(Objects.requireNonNullElse(s, "")).replaceAll("(\\d) h\\b", "$1\u00a0h").replaceAll("\u00a0h (\\d)", "\u00a0h\u00a0$1");
    }
}
