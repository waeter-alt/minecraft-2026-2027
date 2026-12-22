package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.warehouse.CircleIcon;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import java.util.function.BooleanSupplier;

/**
 * The tutorial's banners at the top of the HUD (conception tuto-refonte 3.4): « ✓ Loge tes habitants » and its reward,
 * the town founded, level 2, the end. They replace the chat lines. One queue: they follow each other, never overlap, and
 * wait for the screen to close and for whatever {@link #attendre} names (the XP banner of the {@code jouer} branch).
 */
public final class Bandeaux
{
    static final long PETIT_MS = 4000;
    static final long GRAND_MS = 5200;
    /** A banner with three sentences to read. */
    static final long RESEAU_MS = 13000;
    static final long ENTREE_MS = 260;
    static final long SORTIE_MS = 450;

    /**
     * @param coche the banner tells a thing done (« ✓ … », the tutorial finished): a green tick before its title
     */
    record Bandeau(String titre, String sousTitre, boolean grand, boolean coche)
    {
        boolean reseau()
        {
            return BandeauPayload.RESEAU.equals(titre);
        }

        long duree()
        {
            return grand ? GRAND_MS : reseau() ? RESEAU_MS : PETIT_MS;
        }
    }

    private static final Deque<Bandeau> FILE = new ArrayDeque<>();
    private static final List<BooleanSupplier> ATTENTES = new ArrayList<>();
    private static Bandeau courant;
    private static long debut;

    private Bandeaux()
    {
    }

    /**
     * A banner to show after those already waiting.
     *
     * @param grand a big title (founding, level 2)
     */
    public static void montrer(final String titre, final String sousTitre, final boolean grand)
    {
        // The small banner draws its own tick: the server's « ✓ » would show twice
        final String sansCoche = titre.startsWith("✓") ? titre.substring(1).strip() : titre;
        if (!grand && titre.startsWith("✓") && ClientTutorial.actif())
        {
            // An objective paid: no banner of its own any more, its success and reward open the change of task on the
            // central plate (tuto-interface P5); several at once make one sequence
            Parcours.Objectif paye = null;
            for (final Parcours.Objectif each : Parcours.objectifs())
            {
                if (each.titre().equals(sansCoche))
                {
                    paye = each;
                    break;
                }
            }
            CarteHud.reussite(paye == null ? "" : paye.id(), paye == null ? sansCoche : Cartes.reussite(paye), sousTitre == null ? "" : sousTitre);
            return;
        }
        FILE.add(new Bandeau(sansCoche, sousTitre == null ? "" : sousTitre, grand, titre.startsWith("✓") || titre.equals("Tutoriel terminé")));
    }

    /**
     * While this says true, no banner starts (another banner of the HUD is showing).
     */
    public static void attendre(final BooleanSupplier occupe)
    {
        ATTENTES.add(occupe);
    }

    /**
     * Whether a banner is on screen or waiting its turn: the town's entry sign waits for them (one queue, naif-4, 013).
     */
    public static boolean occupe()
    {
        // A change of task, playing or waiting, holds the top of the screen as a banner does (the visit of the counters and
        // the town's sign wait for it)
        return courant != null || !FILE.isEmpty() || CarteHud.annonce();
    }

    /** A banner is on screen or waits its turn: the change of task plays after them. */
    static boolean enCours()
    {
        return courant != null || !FILE.isEmpty();
    }

    /**
     * Whether a banner is on screen now (UiShot, tests).
     */
    public static boolean visible()
    {
        return courant != null;
    }

    /**
     * Whether a big banner (a new level) is on screen: the card steps aside for it.
     */
    /** Where the small banner was drawn last, {x0, y0, x1, y1}, or null. */
    @Nullable
    private static int[] boite;

    /**
     * The small banner on screen now, {x0, y0, x1, y1}, or null: the card steps aside when they would overlap.
     */
    @Nullable
    public static int[] boitePetit()
    {
        return courant != null && !courant.grand() ? boite : null;
    }

    /** The big banner's box, or null: the world arrow never passes under it (tour 2, 017). */
    @Nullable
    public static int[] boiteGrand()
    {
        return courant != null && courant.grand() ? boite : null;
    }

    public static boolean grandVisible()
    {
        return courant != null && courant.grand();
    }

    /**
     * Whether another banner named by {@link #attendre} is on screen or about to be (the level-up's « NIVEAU SUPÉRIEUR »).
     */
    public static boolean autreVisible()
    {
        for (final BooleanSupplier attente : ATTENTES)
        {
            if (attente.getAsBoolean())
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Drops the banners shown and waiting (UiShot, between two captures).
     */
    public static void vider()
    {
        FILE.clear();
        courant = null;
    }

    private static boolean libre(final Minecraft minecraft)
    {
        if (minecraft.screen != null || minecraft.player == null || LimiteHud.message() || fr.kodistan.interregne.client.hud.ColonyBanner.enCours()
              || fr.kodistan.interregne.client.zone.PanneauZone.enCours() || CarteHud.enSequence())
        {
            return false;
        }
        for (final BooleanSupplier attente : ATTENTES)
        {
            if (attente.getAsBoolean())
            {
                return false;
            }
        }
        return true;
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui)
        {
            return;
        }
        final long now = Util.getMillis();
        if (courant == null)
        {
            if (FILE.isEmpty() || !libre(minecraft))
            {
                return;
            }
            courant = FILE.poll();
            debut = now;
            son(courant.grand());
        }
        final long duree = courant.duree();
        final long t = now - debut;
        if (t >= duree)
        {
            courant = null;
            return;
        }
        if (minecraft.screen != null)
        {
            // A screen opened meanwhile: the banner waits under it, its clock too
            debut = now - Math.min(t, ENTREE_MS);
            return;
        }
        final float entree = Dessin.doux(t / (float) ENTREE_MS);
        final float sortie = t > duree - SORTIE_MS ? (duree - t) / (float) SORTIE_MS : 1f;
        final float alpha = Math.max(0.05f, Math.min(entree, sortie));
        dessiner(g, minecraft.font, g.guiWidth(), sousLaCarte(g.guiWidth(), haut(minecraft), courant), courant, alpha, (1 - entree) * -10, t);
    }

    /**
     * Nothing covers the quest card (P9): a banner whose column reaches it starts under it.
     */
    private static int sousLaCarte(final int width, final int top, final Bandeau b)
    {
        final int large = Math.min(b.grand() ? 340 : b.reseau() ? 310 : 260, width - 16);
        final int gauche = (width - large) / 2;
        int y = top;
        for (final int[] each : CarteHud.boites())
        {
            if (gauche < each[2] + 4 && each[1] < y + 50)
            {
                y = Math.max(y, each[3] + 4);
            }
        }
        return y;
    }

    /**
     * Below the boss bars (a site's bar is there while it builds).
     */
    static int haut(final Minecraft minecraft)
    {
        int bars = 0;
        try
        {
            bars = ((BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).interregne$events().size();
        }
        catch (final RuntimeException e)
        {
            // Unknown overlay: the top
        }
        // As BossHealthOverlay: from y 12, 19 per bar, until a bar starts past a third of the screen
        int y = 12;
        final int stop = minecraft.getWindow().getGuiScaledHeight() / 3;
        for (int i = 0; i < bars && y < stop; i++)
        {
            y += 19;
        }
        return bars == 0 ? 6 : y - 4;
    }

    static void dessiner(final GuiGraphics g, final Font font, final int width, final int top, final Bandeau b, final float alpha, final float slide,
      final long t)
    {
        g.pose().pushPose();
        g.pose().translate(0, slide, 0);
        if (b.grand())
        {
            grand(g, font, width, top, b, alpha, t);
        }
        else if (b.reseau())
        {
            reseau(g, font, width, top, b, alpha, t);
        }
        else
        {
            petit(g, font, width, top, b, alpha, t);
        }
        g.pose().popPose();
    }

    private static void petit(final GuiGraphics g, final Font font, final int width, final int top, final Bandeau b, final float alpha, final long t)
    {
        final int max = Math.min(260, width - 16);
        final Component title = Component.literal(b.titre()).withStyle(ChatFormatting.BOLD);
        // Only what is done is ticked: « ⟨X⟩ est malade » or « +5 Couronnes » say something else
        final boolean fait = b.coche();
        final int tick = fait ? 12 : 0;
        final List<FormattedCharSequence> titleLines = font.split(title, max - 16 - tick);
        final boolean coin = b.sousTitre().contains("Couronne");
        final List<FormattedCharSequence> subLines = b.sousTitre().isEmpty() ? List.of() : font.split(Component.literal(b.sousTitre()), max - 16 - (coin ? 12 : 0));
        int inner = 0;
        for (final FormattedCharSequence line : titleLines)
        {
            inner = Math.max(inner, font.width(line) + tick);
        }
        for (final FormattedCharSequence line : subLines)
        {
            inner = Math.max(inner, font.width(line) + (coin ? 12 : 0));
        }
        final int w = inner + 16;
        final int h = 8 + titleLines.size() * 10 + (subLines.isEmpty() ? 0 : 2 + subLines.size() * 10) + 4;
        final int x = (width - w) / 2;
        final int y = top;
        boite = new int[] {x, y, x + w, y + h};
        g.fill(x + 2, y + h, x + w + 1, y + h + 2, Dessin.alpha(0x40000000, alpha));
        InterregneHud.roundedPlate(g, x, y, x + w, y + h, Dessin.alpha(Palette.PAPER, alpha), Dessin.alpha(Palette.EDGE, alpha),
          Dessin.alpha(Palette.PAPER_LIGHT, alpha));
        g.fill(x + 3, y + 2, x + w - 3, y + 3, Dessin.alpha(Dessin.GOLD_DARK, alpha * 0.6f));
        // The tick lands: big then settled, over 300 ms
        final float land = Dessin.doux(Math.min(1f, Math.max(0, (t - 120) / 300f)));
        if (fait)
        {
            Dessin.coche(g, x + 8 + 3.5f, y + 6 + 4, 1.7f - 0.7f * land, Dessin.alpha(Palette.GREEN, Math.max(0.05f, alpha * land)));
        }
        int ly = y + 6;
        for (final FormattedCharSequence line : titleLines)
        {
            g.drawString(font, line, x + 8 + tick, ly, Dessin.alpha(Palette.INK, alpha), false);
            ly += 10;
        }
        if (!subLines.isEmpty())
        {
            ly += 2;
            if (coin)
            {
                Ui.coin(g, x + 8, ly - 1, 9);
            }
            for (final FormattedCharSequence line : subLines)
            {
                g.drawString(font, line, x + 8 + (coin ? 12 : 0), ly, Dessin.alpha(Palette.AMBER_TEXT, alpha), false);
                ly += 10;
            }
        }
    }

    /** The magic network told once: a circle in the town's color, turning, and what it is for. */
    private static void reseau(final GuiGraphics g, final Font font, final int width, final int top, final Bandeau b, final float alpha, final long t)
    {
        final int cote = 64;
        // Clear of the gold and Influence plates, top right: 82 wide, smaller above GUI scale 2 as InterregneHud draws them
        final double echelle = Math.max(2, Minecraft.getInstance().getWindow().getGuiScale());
        final int w = Math.min(310, width - 2 * (int) Math.ceil(82 * 2 / echelle + 5));
        final int tx = 10 + cote + 10;
        final List<FormattedCharSequence> titre = font.split(Component.literal(b.titre()).withStyle(ChatFormatting.BOLD), w - tx - 8);
        final List<FormattedCharSequence> texte = font.split(Component.literal(b.sousTitre()), w - tx - 8);
        final int hTexte = (titre.size() + texte.size()) * 10 + 3;
        final int h = Math.max(cote + 12, hTexte + 14);
        final int x = (width - w) / 2;
        boite = new int[] {x, top, x + w, top + h};
        g.fill(x + 2, top + h, x + w + 1, top + h + 2, Dessin.alpha(0x40000000, alpha));
        InterregneHud.roundedPlate(g, x, top, x + w, top + h, Dessin.alpha(Palette.PAPER, alpha), Dessin.alpha(Palette.EDGE, alpha),
          Dessin.alpha(Palette.PAPER_LIGHT, alpha));
        g.fill(x + 3, top + 2, x + w - 3, top + 3, Dessin.alpha(Dessin.GOLD_DARK, alpha * 0.6f));
        CircleIcon.draw(g, x + 10 + cote / 2f, top + h / 2f, cote, t / 1000f, alpha);
        int ly = top + (h - hTexte) / 2 + 1;
        for (final FormattedCharSequence line : titre)
        {
            g.drawString(font, line, x + tx, ly, Dessin.alpha(Palette.INK, alpha), false);
            ly += 10;
        }
        ly += 3;
        for (final FormattedCharSequence line : texte)
        {
            g.drawString(font, line, x + tx, ly, Dessin.alpha(Palette.INK, alpha), false);
            ly += 10;
        }
    }

    private static void grand(final GuiGraphics g, final Font font, final int width, final int top, final Bandeau b, final float alpha, final long t)
    {
        final int max = Math.min(340, width - 16);
        // The title at twice the size, wrapped at half the room
        final Component title = Component.literal(b.titre()).withStyle(ChatFormatting.BOLD);
        final List<FormattedCharSequence> titleLines = font.split(title, (max - 24) / 2);
        final List<FormattedCharSequence> subLines = b.sousTitre().isEmpty() ? List.of() : font.split(Component.literal(b.sousTitre()), max - 24);
        int inner = 0;
        for (final FormattedCharSequence line : titleLines)
        {
            inner = Math.max(inner, 2 * font.width(line));
        }
        for (final FormattedCharSequence line : subLines)
        {
            inner = Math.max(inner, font.width(line));
        }
        final int w = Math.max(120, inner + 24);
        final int h = 10 + titleLines.size() * 18 + (subLines.isEmpty() ? 0 : 4 + subLines.size() * 10) + 8;
        final int x = (width - w) / 2;
        final int y = top;
        boite = new int[] {x, y, x + w, y + h + 2};
        g.fill(x + 2, y + h, x + w + 1, y + h + 2, Dessin.alpha(0x50000000, alpha));
        InterregneHud.roundedPlate(g, x, y, x + w, y + h, Dessin.alpha(Palette.LEATHER, alpha), Dessin.alpha(Palette.EDGE, alpha),
          Dessin.alpha(Palette.LEATHER_LIGHT, alpha));
        // Gold threads above and below, which draw out from the centre
        final float open = Dessin.doux(Math.min(1f, t / 500f));
        final int half = Math.round((w / 2f - 6) * open);
        g.fill(x + w / 2 - half, y + 3, x + w / 2 + half, y + 4, Dessin.alpha(Dessin.GOLD, alpha));
        g.fill(x + w / 2 - half, y + h - 4, x + w / 2 + half, y + h - 3, Dessin.alpha(Dessin.GOLD, alpha));
        int ly = y + 10;
        for (final FormattedCharSequence line : titleLines)
        {
            g.pose().pushPose();
            g.pose().translate(x + (w - 2 * font.width(line)) / 2f, ly, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, line, 0, 0, Dessin.alpha(Palette.GOLD_TEXT, alpha), true);
            g.pose().popPose();
            ly += 18;
        }
        if (!subLines.isEmpty())
        {
            ly += 4;
            for (final FormattedCharSequence line : subLines)
            {
                g.drawString(font, line, x + (w - font.width(line)) / 2, ly, Dessin.alpha(0xFFF3E6C4, alpha), false);
                ly += 10;
            }
        }
    }

    private static void son(final boolean grand)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() == null)
        {
            return;
        }
        minecraft.getSoundManager().play(grand ? SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.35f)
          : SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, 0.45f));
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Calque
    {
        private Calque()
        {
        }

        @SubscribeEvent
        public static void onRegisterLayers(final RegisterGuiLayersEvent event)
        {
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tuto_bandeaux"), Bandeaux::render);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Session
    {
        private Session()
        {
        }

        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            FILE.clear();
            courant = null;
            CarteHud.oublier();
        }
    }
}
