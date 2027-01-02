package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.AlertesHud;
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
    /** The shortest a small banner stays; the time to read it otherwise ({@link #LECTURE_MS} a word). */
    static final long PETIT_MS = 2500;
    static final long GRAND_MS = 4000;
    /** The shortest the network's panel stays (naif-1b, 101-102: 13 s with no way to close it). */
    static final long RESEAU_MS = 4000;
    static final long LECTURE_MS = 350;
    /** A small banner seen this long leaves at once when a change of task waits for the top of the screen. */
    static final long VU_MS = 1500;
    /** On the network's panel: the key that closes it, the one that validates everywhere else in the mod. */
    static final String FERMER = "Entrée : fermer";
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
            return grand ? GRAND_MS : Math.max(reseau() ? RESEAU_MS : PETIT_MS, lecture(titre + " " + sousTitre)) + ENTREE_MS + SORTIE_MS;
        }
    }

    /** The time to read these words, {@link #LECTURE_MS} each. */
    static long lecture(final String texte)
    {
        final String t = texte.strip();
        return t.isEmpty() ? 0 : LECTURE_MS * t.split("\\s+").length;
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
        return courant != null || prochain() != null || CarteHud.annonce() || AlertesHud.visible();
    }

    /**
     * What the change of task waits for: the banner on screen and the big titles (founding, level 2, the end). The small
     * banners and the network's panel wait for it instead: the new task is written first (naif-1b, 094-104: « Luella est
     * malade », then the network's panel for 13 s, then the success, and only then what to do).
     */
    static boolean retient()
    {
        return courant != null || prochainGrand() != null || AlertesHud.visible();
    }

    /** The next banner: a big one first; the network's panel waits for a pause, never over a task to do (G8). */
    @Nullable
    private static Bandeau prochain()
    {
        final Bandeau grand = prochainGrand();
        if (grand != null)
        {
            return grand;
        }
        for (final Bandeau each : FILE)
        {
            if (!each.reseau() || !CarteHud.aFaire())
            {
                return each;
            }
        }
        return null;
    }

    @Nullable
    private static Bandeau prochainGrand()
    {
        for (final Bandeau each : FILE)
        {
            if (each.grand())
            {
                return each;
            }
        }
        return null;
    }

    /** The network's panel on screen is closed by the player (its key): it leaves now. */
    static boolean fermerReseau()
    {
        if (courant == null || !courant.reseau())
        {
            return false;
        }
        sortir(Util.getMillis());
        return true;
    }

    private static void sortir(final long now)
    {
        debut = Math.min(debut, now - (courant.duree() - SORTIE_MS));
    }

    /**
     * Whether a banner is on screen now, the Intendance's included.
     */
    public static boolean visible()
    {
        return courant != null || AlertesHud.visible();
    }

    /** Nothing holds the top of the screen nor is about to: the Intendance's banner may start. */
    public static boolean hautLibre()
    {
        return !occupe() && !LimiteHud.message() && !fr.kodistan.interregne.client.hud.ColonyBanner.enCours()
                 && !fr.kodistan.interregne.client.zone.PanneauZone.enCours() && !fr.kodistan.interregne.client.war.BandeauGuerre.visible();
    }

    /**
     * Whether a big banner (a new level) is on screen: the card steps aside for it.
     */
    /** Where the small banner was drawn last, {x0, y0, x1, y1}, or null. */
    @Nullable
    private static int[] boite;

    /**
     * The small banner on screen now, or the Intendance's, {x0, y0, x1, y1}, or null: the arrows and markers keep off it.
     */
    @Nullable
    public static int[] boitePetit()
    {
        return courant == null ? AlertesHud.boite() : courant.grand() ? null : boite;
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

    private static boolean libre(final Minecraft minecraft, final boolean grand)
    {
        // A big title before the change of task; the rest after it, the new task once written
        if (minecraft.screen != null || minecraft.player == null || AlertesHud.visible() || LimiteHud.message() || fr.kodistan.interregne.client.hud.ColonyBanner.enCours()
              || fr.kodistan.interregne.client.zone.PanneauZone.enCours() || (grand ? CarteHud.enSequence() : CarteHud.annonce()))
        {
            return false;
        }
        if (fr.kodistan.interregne.client.war.BandeauGuerre.visible())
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
            if (FILE.isEmpty())
            {
                return;
            }
            final Bandeau prochain = prochain();
            if (prochain == null || !libre(minecraft, prochain.grand()))
            {
                return;
            }
            FILE.remove(prochain);
            courant = prochain;
            debut = now;
            son(courant.grand());
        }
        final long duree = courant.duree();
        if (!courant.grand() && !courant.reseau() && CarteHud.annonce() && now - debut >= VU_MS)
        {
            // An objective was paid meanwhile: this one was seen, the success and the new task do not wait for its end
            sortir(now);
        }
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
     * Nothing covers the quest card (P9): a banner whose column reaches it starts under it. A big one keeps off the counters too.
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
        for (final InterregneHud.Compteur each : b.grand() ? InterregneHud.Compteur.values() : new InterregneHud.Compteur[0])
        {
            final int[] zone = InterregneHud.zone(each);
            if (zone != null && zone[2] > 0 && gauche + large > zone[0] - 4 && zone[1] < y + 50)
            {
                y = Math.max(y, zone[1] + zone[3] + 4);
            }
        }
        return y;
    }

    /** What a sign hung at the top centre keeps off: the tutorial's card and plate, and the boss bars. */
    public static java.util.List<int[]> sousQuoiPendre(final Minecraft minecraft)
    {
        final java.util.List<int[]> out = CarteHud.boites();
        final int bas = sousLesBarres(minecraft);
        if (bas > 0)
        {
            final int milieu = minecraft.getWindow().getGuiScaledWidth() / 2;
            out.add(new int[] {milieu - 91, 0, milieu + 91, bas});
        }
        return out;
    }

    /** The first free row under the boss bars, 0 without any. */
    public static int sousLesBarres(final Minecraft minecraft)
    {
        final int haut = haut(minecraft);
        return haut == 6 ? 0 : haut;
    }

    /**
     * Below the boss bars (a site's bar is there while it builds).
     */
    public static int haut(final Minecraft minecraft)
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
        // Only what is done is ticked: « Récompense » says something else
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
        final int h = Math.max(cote + 12, hTexte + 14) + 11;
        final int x = (width - w) / 2;
        boite = new int[] {x, top, x + w, top + h};
        g.fill(x + 2, top + h, x + w + 1, top + h + 2, Dessin.alpha(0x40000000, alpha));
        InterregneHud.roundedPlate(g, x, top, x + w, top + h, Dessin.alpha(Palette.PAPER, alpha), Dessin.alpha(Palette.EDGE, alpha),
          Dessin.alpha(Palette.PAPER_LIGHT, alpha));
        g.fill(x + 3, top + 2, x + w - 3, top + 3, Dessin.alpha(Dessin.GOLD_DARK, alpha * 0.6f));
        CircleIcon.draw(g, x + 10 + cote / 2f, top + (h - 11) / 2f, cote, t / 1000f, alpha);
        // How to close it, bottom right, pale
        g.drawString(font, FERMER, x + w - 8 - font.width(FERMER), top + h - 13, Dessin.alpha(Palette.MUTED, alpha), false);
        int ly = top + (h - 11 - hTexte) / 2 + 1;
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

        /** Entrée, in the world: closes the network's panel. No key of its own: nothing to bind, nothing taken from the game. */
        @SubscribeEvent
        public static void onKey(final net.neoforged.neoforge.client.event.InputEvent.Key event)
        {
            if (event.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS && Minecraft.getInstance().screen == null
                  && (event.getKey() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.getKey() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER))
            {
                fermerReseau();
            }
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
