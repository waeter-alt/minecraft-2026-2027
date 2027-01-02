package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.ColonyBanner;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.zone.PanneauZone;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.war.Camps;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * The war's banner at the top of the screen: « Tes portes se ferment ! » when a war shuts the town's gates, and the two calls
 * of a town's guards ({@link SignalDefenseFx}). It takes its turn with the tutorial's banners: never two at once.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BandeauGuerre
{
    private static final long DUREE_MS = 5500;
    private static final long ENTREE_MS = 260;
    private static final long SORTIE_MS = 450;
    /** Kept waiting longer than this, it is no longer news. */
    private static final long PERIME_MS = 30_000;
    private static final long PERIME_SIGNAL_MS = 15_000;
    private static final int LISERE = 0xFFC03A2A;
    private static final int ICONE = 24;

    /** @param signal a call of the guards: the newest drives out the one before, which is no longer true */
    record Annonce(boolean signal, String titre, String ligne, ItemStack icone, int lisere, long recue)
    {
    }

    private static final Deque<Annonce> FILE = new ArrayDeque<>();
    @Nullable
    private static Annonce courante;
    /** UiShot: this one, at rest. */
    @Nullable
    private static Annonce figee;
    private static long debut;
    /** No free place on this screen: the tutorial's card steps aside until the banner has gone. */
    private static boolean carteCede;
    @Nullable
    private static int[] boite;

    private BandeauGuerre()
    {
    }

    public static void portes(final String ennemi)
    {
        FILE.removeIf(each -> !each.signal());
        FILE.add(new Annonce(false, "Tes portes se ferment !", ennemi + " est en guerre contre toi.", new ItemStack(Items.IRON_SWORD), LISERE, Util.getMillis()));
    }

    static void signal(final SignalDefensePayload signal)
    {
        FILE.removeIf(Annonce::signal);
        if (courante != null && courante.signal())
        {
            courante = null;
        }
        FILE.addFirst(annonce(signal));
    }

    private static Annonce annonce(final SignalDefensePayload signal)
    {
        return new Annonce(true, titre(signal), "", new ItemStack(signal.genre() == SignalDefensePayload.Genre.REPLI ? Items.GOAT_HORN : Items.SHIELD),
          0xFF000000 | SignalDefenseFx.couleur(signal), Util.getMillis());
    }

    /** True for the one who reads it: an attacker never reads that his own troops fall back. */
    static String titre(final SignalDefensePayload signal)
    {
        final boolean repli = signal.genre() == SignalDefensePayload.Genre.REPLI;
        final boolean seul = signal.gardes().size() == 1;
        if (repli && signal.camp() != SignalDefensePayload.Camp.ENNEMI)
        {
            return "Repli des troupes en défense de l'hôtel de ville";
        }
        if (signal.camp() == SignalDefensePayload.Camp.SIEN)
        {
            return seul ? "Ton garde prend position" : "Tes gardes se mettent en formation";
        }
        final String qui = (seul ? "Le garde " : "Les gardes ") + (signal.camp() == SignalDefensePayload.Camp.ALLIE ? "allié" : "ennemi") + (seul ? "" : "s");
        return repli ? qui + (seul ? " se replie sur l'hôtel de ville" : " se replient sur l'hôtel de ville") : qui + (seul ? " est en position" : " sont en formation");
    }

    public static boolean visible()
    {
        return courante != null || figee != null;
    }

    public static boolean carteCede()
    {
        return carteCede && visible();
    }

    /** {left, top, right, bottom} while it is on screen, null otherwise. */
    @Nullable
    public static int[] boite()
    {
        return visible() ? boite : null;
    }

    /** UiShot: this call at rest, or nothing any more. */
    public static void figer(@Nullable final SignalDefensePayload signal)
    {
        figee = signal == null ? null : annonce(signal);
        carteCede = false;
        boite = null;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        FILE.clear();
        courante = null;
    }

    public static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui)
        {
            return;
        }
        if (figee != null)
        {
            dessiner(g, minecraft, figee, 1, 0);
            return;
        }
        final long now = Util.getMillis();
        if (courante == null)
        {
            FILE.removeIf(each -> now - each.recue() > (each.signal() ? PERIME_SIGNAL_MS : PERIME_MS));
            if (FILE.isEmpty() || minecraft.screen != null || Bandeaux.occupe() || Bandeaux.autreVisible() || ColonyBanner.enCours() || PanneauZone.enCours())
            {
                return;
            }
            courante = FILE.poll();
            debut = now;
            carteCede = false;
            boite = null;
            if (!courante.signal())
            {
                // A call was heard when it came: its horn does not wait for the banner's turn
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 0.8f, 0.6f));
            }
        }
        final long t = now - debut;
        if (t >= DUREE_MS)
        {
            courante = null;
            return;
        }
        if (minecraft.screen != null)
        {
            // A screen opened meanwhile: the banner waits under it, its clock too
            debut = now - Math.min(t, ENTREE_MS);
            return;
        }
        final float entree = Dessin.doux(Math.min(1f, t / (float) ENTREE_MS));
        final float sortie = t > DUREE_MS - SORTIE_MS ? (DUREE_MS - t) / (float) SORTIE_MS : 1f;
        dessiner(g, minecraft, courante, Math.max(0.05f, Math.min(entree, sortie)), (1 - entree) * -10);
    }

    /** The tutorial's card, and the boss bars with their titles, often wider than them. */
    private static List<int[]> sousQuoi(final Minecraft minecraft, final int largeur)
    {
        final List<int[]> out = CarteHud.boites();
        int demi = 0;
        for (final LerpingBossEvent each : ((BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).interregne$events().values())
        {
            demi = Math.max(demi, Math.max(91, minecraft.font.width(each.getName()) / 2));
        }
        if (demi > 0)
        {
            out.add(new int[] {largeur / 2 - demi, 0, largeur / 2 + demi, Bandeaux.sousLesBarres(minecraft)});
        }
        return out;
    }

    /** Off the counters top right, wider than usual on a rich player's small window: a step to the left, or under them when something stands there. */
    static int[] horsCompteurs(@Nullable final int[] compteurs, final List<int[]> autres, final int x, final int y, final int w, final int h)
    {
        if (compteurs == null || x + w + 4 <= compteurs[0] || y >= compteurs[3] + 2 || y + h <= compteurs[1])
        {
            return new int[] {x, y};
        }
        final int gauche = compteurs[0] - 4 - w;
        final boolean pris = autres.stream().anyMatch(b -> gauche < b[2] + 2 && b[0] - 2 < gauche + w && y < b[3] + 1 && b[1] - 2 < y + h);
        return gauche >= 4 && !pris ? new int[] {gauche, y} : new int[] {x, compteurs[3] + 4};
    }

    private static void dessiner(final GuiGraphics g, final Minecraft minecraft, final Annonce annonce, final float alpha, final float glisse)
    {
        final Font font = minecraft.font;
        final int max = Math.min(280, g.guiWidth() - 16) - ICONE - 22;
        final List<FormattedCharSequence> titre = font.split(Component.literal(annonce.titre()).withStyle(ChatFormatting.BOLD), max);
        final List<FormattedCharSequence> lignes = annonce.ligne().isEmpty() ? List.of() : font.split(Component.literal(annonce.ligne()), max);
        int texte = 0;
        for (final List<FormattedCharSequence> bloc : List.of(titre, lignes))
        {
            for (final FormattedCharSequence each : bloc)
            {
                texte = Math.max(texte, font.width(each));
            }
        }
        final int w = 6 + ICONE + 6 + texte + 10;
        final int contenu = (titre.size() + lignes.size()) * 11 + (lignes.isEmpty() ? 0 : 2);
        final int h = Math.max(ICONE + 8, contenu + 11);
        final int x0 = (g.guiWidth() - w) / 2;
        // Beside or under the tutorial's card, which steps aside only when neither holds; never over the boss bars
        final List<int[]> dessous = sousQuoi(minecraft, g.guiWidth());
        final int[] libre = carteCede ? null : ConsigneMise.degager(dessous, x0, w, h + 6, CarteHud.droiteLibre(), g.guiHeight());
        carteCede = libre == null;
        final int haut = Bandeaux.haut(minecraft);
        final int[] place = horsCompteurs(InterregneHud.compteurs(), libre == null ? List.of() : dessous, libre == null ? x0 : libre[0],
          libre == null ? Math.max(haut - 8, Math.min(haut, g.guiHeight() / 2 - 9 - h)) : Math.max(6, libre[1] + 1), w, h);
        final int x = place[0];
        final int y = place[1];
        boite = new int[] {x, y, x + w, y + h};
        g.pose().pushPose();
        g.pose().translate(0, glisse, 0);
        g.fill(x + 2, y + h, x + w + 1, y + h + 2, Dessin.alpha(0x40000000, alpha));
        InterregneHud.roundedPlate(g, x, y, x + w, y + h, Dessin.alpha(Palette.PAPER, alpha), Dessin.alpha(Palette.EDGE, alpha), Dessin.alpha(Palette.PAPER_LIGHT, alpha));
        g.fill(x + 3, y + 2, x + w - 3, y + 3, Dessin.alpha(annonce.lisere(), alpha));
        if (alpha > 0.3f)
        {
            // An item has no transparency: it comes with the plate and leaves a little before it
            g.pose().pushPose();
            g.pose().translate(x + 6, y + (h - ICONE) / 2f, 0);
            g.pose().scale(ICONE / 16f, ICONE / 16f, 1);
            g.renderItem(annonce.icone(), 0, 0);
            g.pose().popPose();
        }
        final int tx = x + 6 + ICONE + 6;
        int ly = y + 3 + (h - 3 - contenu + 2) / 2;
        for (final FormattedCharSequence each : titre)
        {
            g.drawString(font, each, tx, ly, Dessin.alpha(Palette.INK, alpha), false);
            ly += 11;
        }
        ly += 2;
        for (final FormattedCharSequence each : lignes)
        {
            g.drawString(font, each, tx, ly, Dessin.alpha(Palette.RED, alpha), false);
            ly += 11;
        }
        g.pose().popPose();
    }
}
