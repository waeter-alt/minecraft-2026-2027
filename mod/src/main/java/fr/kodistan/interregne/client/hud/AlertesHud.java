package fr.kodistan.interregne.client.hud;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.client.hut.membres.Avis;
import fr.kodistan.interregne.client.rpg.classes.Effets;
import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.colony.AlerteGenre;
import fr.kodistan.interregne.network.AlertesPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * « Un habitant est malade ! »: the Intendance's banner comes down at the top of the screen, stays 4.5 s, then flies to the tab
 * of the G key and leaves its figure there ({@link InterregneHud} draws the tab and the badge). Never in the chat.
 */
public final class AlertesHud
{
    private static final int HAUTEUR = 32;
    private static final int TEXTE_X = 34;
    private static final int HAUT = 8;
    private static final int AMBRE = 0xFF96600E;
    private static final int OR = 0xFFF2B430;
    private static final int MARGE = 4;
    private static final ResourceLocation TETE = ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");

    private static final AlertesFile FILE = new AlertesFile();
    @Nullable
    private static int[] boite;
    @Nullable
    private static Fige fige;

    /** UiShot: this banner at {@code t} milliseconds (none when genre is null), or this figure on the badge (-1: the real one). */
    private record Fige(@Nullable AlerteGenre genre, int nombre, long t, int pastille)
    {
    }

    private AlertesHud()
    {
    }

    public static void recevoir(final AlertesPayload payload)
    {
        FILE.recevoir(payload, Util.getMillis());
    }

    /** A banner is on screen: the others wait for it. False while it only waits for its turn. */
    public static boolean visible()
    {
        return FILE.visible(Util.getMillis());
    }

    /** Where the banner was drawn last, {x0, y0, x1, y1}, or null. */
    @Nullable
    public static int[] boite()
    {
        return fige != null || visible() ? boite : null;
    }

    /** Something waits at the Intendance of this town: the G key opens it. */
    public static boolean demande(final IColony ville)
    {
        return ville.getDimension() == Level.OVERWORLD && FILE.total(ville.getID()) > 0;
    }

    /** The G key opened the Intendance. */
    public static void vue()
    {
        FILE.vue();
    }

    static int pastille(final IColony ville)
    {
        if (fige != null && fige.pastille() >= 0)
        {
            return fige.pastille();
        }
        return ville.getDimension() == Level.OVERWORLD ? FILE.pastille(ville.getID(), Util.getMillis()) : 0;
    }

    /** Seconds since a banner landed on the tab, negative when none just did. */
    static float depuisArrivee()
    {
        return FILE.depuisArrivee(Util.getMillis()) / 1000f;
    }

    public static void figer(final AlerteGenre genre, final int nombre, final long t)
    {
        fige = new Fige(genre, nombre, t, -1);
    }

    public static void figerPastille(final int nombre)
    {
        fige = new Fige(null, 0, 0, nombre);
    }

    public static void defiger()
    {
        fige = null;
        boite = null;
    }

    private static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui)
        {
            return;
        }
        if (fige != null)
        {
            if (fige.genre() != null)
            {
                dessiner(g, mc, fige.genre(), fige.nombre(), fige.t());
            }
            return;
        }
        final long now = Util.getMillis();
        if (mc.screen != null || ClientArena.inArena())
        {
            FILE.interrompre(now);
            return;
        }
        if (FILE.rien())
        {
            return;
        }
        final IColony ville = DiplomacyKey.playerColony(mc);
        final int id = ville != null && ville.getDimension() == Level.OVERWORLD ? ville.getID() : -1;
        if (FILE.avancer(now, id, libre(mc)))
        {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f, 0.5f));
        }
        final AlertesFile.Alerte a = FILE.courante();
        if (a != null)
        {
            dessiner(g, mc, a.genre(), a.nombre(), FILE.age(now));
        }
    }

    private static boolean libre(final Minecraft mc)
    {
        // The captures and benches suspend the tutorial: nothing of the test world's town may show over them either
        return !ClientTutorial.suspended() && !mc.getDebugOverlay().showDebugScreen() && Bandeaux.hautLibre() && !MonteeNiveauHud.enCours() && !Avis.enCours();
    }

    private static void dessiner(final GuiGraphics g, final Minecraft mc, final AlerteGenre genre, final int nombre, final long t)
    {
        final Font font = mc.font;
        final Component titre = Component.literal(AlertesTextes.titre(genre, nombre)).withStyle(ChatFormatting.BOLD);
        final boolean touche = !DiplomacyKey.MAPPING.isUnbound() && (fige != null || DiplomacyKey.ouvreIntendance(mc));
        final String avant = touche ? AlertesTextes.AVANT_TOUCHE : AlertesTextes.SANS_TOUCHE;
        final String apres = AlertesTextes.apresTouche(genre, nombre);
        final String label = touche ? InterregneHud.keyLabel(font, DiplomacyKey.MAPPING) : "";
        final float echelle = InterregneHud.echelle(mc);
        final int toucheW = Math.max(11, font.width(label) + 5);
        final int toucheX = TEXTE_X + font.width(avant) + 3;
        final int apresX = touche ? toucheX + (int) Math.ceil(toucheW * echelle) + 4 : toucheX + 1;
        final int w = Math.max(TEXTE_X + font.width(titre), apresX + font.width(apres)) + 14;

        final int[] p = place(g.guiWidth(), w, HAUTEUR, Math.max(HAUT, Bandeaux.haut(mc)), zones());
        final float s = t / 1000f;
        final float vie = AlertesFile.VIE_MS / 1000f;
        float cx = p[0] + w / 2f;
        float cy = p[1] + HAUTEUR / 2f;
        float zoom = 1;
        float alpha = 1;
        if (s < vie)
        {
            boite = new int[] {p[0], p[1], p[0] + w, p[1] + HAUTEUR + 2};
            cy -= (1 - Dessin.doux(s / 0.35f)) * (p[1] + HAUTEUR + 4);
        }
        else
        {
            boite = null;
            final float k = (float) Math.pow(Math.min(1, (s - vie) / (AlertesFile.VOL_MS / 1000f)), 1.6);
            final int[] onglet = InterregneHud.ongletG();
            if (onglet != null)
            {
                cx += ((onglet[0] + onglet[2]) / 2f - cx) * k;
                cy += ((onglet[1] + onglet[3]) / 2f - cy) * k;
            }
            zoom = Math.max(0.06f, 1 - k);
            alpha = 1 - k * 0.5f;
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(zoom, zoom, 1);
        g.pose().translate(-w / 2f, -HAUTEUR / 2f, 0);
        if (s > 0.3f && s < 1.2f)
        {
            final int r = Math.round((s - 0.3f) * 12);
            cadre(g, -r, -r, w + r, HAUTEUR + r, Dessin.alpha(OR, (1.2f - s) * 0.9f));
        }
        Effets.fondu(g, alpha, () -> {
            g.fill(2, HAUTEUR, w + 2, HAUTEUR + 2, 0x70140C04);
            g.fill(w, 2, w + 2, HAUTEUR, 0x70140C04);
            InterregneHud.roundedPlate(g, 0, 0, w, HAUTEUR, Palette.PAPER, Palette.EDGE, Palette.PAPER);
            g.fill(3, 2, w - 3, 3, 0xFFC49646);
            if (genre == AlerteGenre.MALADE)
            {
                PlayerFaceRenderer.draw(g, TETE, 9, 8, 18);
            }
            else
            {
                Effets.objet(g, new ItemStack(genre == AlerteGenre.FAIM ? Items.BREAD : Items.IRON_PICKAXE), 9, 8, 18);
            }
            g.drawString(font, titre, TEXTE_X, 7, Palette.INK, false);
            g.drawString(font, avant, TEXTE_X, 19, AMBRE, false);
            if (touche)
            {
                g.pose().pushPose();
                g.pose().translate(toucheX, 23 - 6 * echelle, 0);
                g.pose().scale(echelle, echelle, 1);
                InterregneHud.keycap(g, font, 0, 0, toucheW, label);
                g.pose().popPose();
            }
            g.drawString(font, apres, apresX, 19, AMBRE, false);
        });
        g.pose().popPose();
    }

    static void cadre(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1, final int couleur)
    {
        g.fill(x0 - 2, y0 - 2, x1 + 2, y0, couleur);
        g.fill(x0 - 2, y1, x1 + 2, y1 + 2, couleur);
        g.fill(x0 - 2, y0, x0, y1, couleur);
        g.fill(x1, y0, x1 + 2, y1, couleur);
    }

    /** What the banner must leave readable: the tutorial's card and the counters. */
    private static List<int[]> zones()
    {
        final List<int[]> out = new ArrayList<>(CarteHud.boites());
        for (final InterregneHud.Compteur each : InterregneHud.Compteur.values())
        {
            final int[] z = InterregneHud.zone(each);
            if (z != null && z[2] > 0)
            {
                out.add(new int[] {z[0], z[1], z[0] + z[2], z[1] + z[3]});
            }
        }
        return out;
    }

    /** {x, y} of the banner: centred at {@code haut}, else under whatever its column meets there. */
    static int[] place(final int largeur, final int w, final int h, final int haut, final List<int[]> zones)
    {
        final int x = (largeur - w) / 2;
        int y = haut;
        for (int tour = 0; tour <= zones.size(); tour++)
        {
            int bas = y;
            for (final int[] z : zones)
            {
                if (x < z[2] + MARGE && x + w > z[0] - MARGE && y < z[3] + MARGE && y + h > z[1] - MARGE)
                {
                    bas = Math.max(bas, z[3] + MARGE);
                }
            }
            if (bas == y)
            {
                break;
            }
            y = bas;
        }
        return new int[] {x, y};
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
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "alertes"), AlertesHud::render);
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
            FILE.vider();
        }
    }
}
