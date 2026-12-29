package fr.kodistan.interregne.client.walls;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.ColonyBanner;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.zone.PanneauZone;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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

import java.util.List;

/**
 * « Tes portes se ferment ! », at the top of the screen when a war shuts the town's gates. It takes its turn with the
 * tutorial's banners: never two at once.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class HerseBandeau
{
    static final String TITRE = "Tes portes se ferment !";
    private static final long DUREE_MS = 5500;
    private static final long ENTREE_MS = 260;
    private static final long SORTIE_MS = 450;
    /** Kept waiting longer than this, it is no longer news. */
    private static final long PERIME_MS = 30_000;
    private static final int LISERE = 0xFFC03A2A;
    private static final int ICONE = 24;
    /** Lower than this part of the screen it would sit on the crosshair. */
    private static final float LIMITE = 0.45f;

    @Nullable
    private static String ennemi;
    private static long recu;
    /** When it came on screen, 0 while it waits. */
    private static long debut;
    /** Its top row: under the boss bars. The tutorial's arrows and card give way to it (ZonesReservees). */
    private static int bas;
    @Nullable
    private static int[] boite;

    private HerseBandeau()
    {
    }

    public static void montrer(final String nom)
    {
        ennemi = nom;
        recu = Util.getMillis();
        debut = 0;
    }

    static boolean visible()
    {
        return ennemi != null && debut != 0;
    }

    /** {left, top, right, bottom} while it is on screen, null otherwise. */
    @Nullable
    public static int[] boite()
    {
        return visible() ? boite : null;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        ennemi = null;
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (ennemi == null || minecraft.player == null || minecraft.options.hideGui)
        {
            return;
        }
        final long now = Util.getMillis();
        if (debut == 0)
        {
            if (now - recu > PERIME_MS)
            {
                ennemi = null;
                return;
            }
            if (minecraft.screen != null || Bandeaux.occupe() || Bandeaux.autreVisible() || ColonyBanner.enCours() || PanneauZone.enCours())
            {
                return;
            }
            debut = now;
            bas = 6;
            boite = null;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 0.8f, 0.6f));
        }
        final long t = now - debut;
        if (t >= DUREE_MS)
        {
            ennemi = null;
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
        dessiner(g, minecraft, ennemi + " est en guerre contre toi.", Math.max(0.05f, Math.min(entree, sortie)), (1 - entree) * -10);
    }

    private static void dessiner(final GuiGraphics g, final Minecraft minecraft, final String ligne, final float alpha, final float glisse)
    {
        final Font font = minecraft.font;
        final Component titre = Component.literal(TITRE).withStyle(ChatFormatting.BOLD);
        final int max = Math.min(280, g.guiWidth() - 16) - ICONE - 22;
        final List<FormattedCharSequence> lignes = font.split(Component.literal(ligne), max);
        int texte = font.width(titre);
        for (final FormattedCharSequence each : lignes)
        {
            texte = Math.max(texte, font.width(each));
        }
        final int w = 6 + ICONE + 6 + texte + 10;
        final int h = 24 + lignes.size() * 11;
        final int x = (g.guiWidth() - w) / 2;
        final List<int[]> zones = ZonesReservees.occupees(minecraft, g.guiWidth(), g.guiHeight());
        // Its card gives way to the banner, and would leave it hanging in the middle of the screen
        zones.removeAll(CarteHud.boites());
        zones.remove(boite);
        for (boolean libre = false; !libre;)
        {
            libre = true;
            for (final int[] each : zones)
            {
                if (x < each[2] + 4 && each[0] - 4 < x + w && bas < each[3] + 4 && each[1] - 4 < bas + h && each[3] + 4 + h < g.guiHeight() * LIMITE)
                {
                    bas = each[3] + 4;
                    libre = false;
                }
            }
        }
        final int y = bas;
        boite = new int[] {x, y, x + w, y + h};
        g.pose().pushPose();
        g.pose().translate(0, glisse, 0);
        g.fill(x + 2, y + h, x + w + 1, y + h + 2, Dessin.alpha(0x40000000, alpha));
        InterregneHud.roundedPlate(g, x, y, x + w, y + h, Dessin.alpha(Palette.PAPER, alpha), Dessin.alpha(Palette.EDGE, alpha), Dessin.alpha(Palette.PAPER_LIGHT, alpha));
        g.fill(x + 3, y + 2, x + w - 3, y + 3, Dessin.alpha(LISERE, alpha));
        if (alpha > 0.3f)
        {
            // An item has no transparency: it comes with the plate and leaves a little before it
            g.pose().pushPose();
            g.pose().translate(x + 6, y + (h - ICONE) / 2f, 0);
            g.pose().scale(ICONE / 16f, ICONE / 16f, 1);
            g.renderItem(new ItemStack(Items.IRON_SWORD), 0, 0);
            g.pose().popPose();
        }
        final int tx = x + 6 + ICONE + 6;
        g.drawString(font, titre, tx, y + 8, Dessin.alpha(Palette.INK, alpha), false);
        int ly = y + 21;
        for (final FormattedCharSequence each : lignes)
        {
            g.drawString(font, each, tx, ly, Dessin.alpha(Palette.RED, alpha), false);
            ly += 11;
        }
        g.pose().popPose();
    }
}
