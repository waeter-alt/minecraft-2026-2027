package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.dev.TutoShots;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The visit of the counters top right ({@link Visite}): one tutorial bubble at a time with its arrow on the real counter, all
 * the rest darkened. The game goes on behind: a blow closes it, and it comes back later at the same bubble.
 */
public final class VisiteScreen extends Screen
{
    private static final int VOILE = 0xB0000000;
    /** Room for the arrow between the bubble and the counters. */
    private static final int PLACE_FLECHE = 30;
    /** A click already on its way when the visit opens is not an answer to it. */
    private static final long SOURD_MS = 350;
    private static final String PASSER = "Passer la visite";
    private static final String SUIVANT = "Suivant";

    private static final Visite VISITE = new Visite();
    private static float sante = -1;
    private static int coup = Integer.MIN_VALUE / 2;

    /** What to go back to: the hub's « Tutoriel » page, or the game. */
    @Nullable
    private final Screen parent;
    private final long ouverte = net.minecraft.Util.getMillis();
    private long depuis = ouverte;
    private Bulle.Rendu rendu = Bulle.Rendu.RIEN;

    private VisiteScreen(@Nullable final Screen parent)
    {
        super(Component.literal("Visite des couronnes et de l'Influence"));
        this.parent = parent;
    }

    /** « Revoir la visite », from the town hall. */
    static void revoir(@Nullable final Screen parent)
    {
        VISITE.recommencer();
        Minecraft.getInstance().setScreen(new VisiteScreen(parent));
    }

    /** UiShot: the visit at this bubble, from 0. */
    public static void montrer(final int etape)
    {
        VISITE.recommencer();
        for (int i = 0; i < etape; i++)
        {
            VISITE.suivant();
        }
        Minecraft.getInstance().setScreen(new VisiteScreen(null));
    }

    // --- Drawing ---

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float delta)
    {
        // The game stays sharp: the veil is drawn around the counter
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float delta)
    {
        final long now = net.minecraft.Util.getMillis();
        final List<Visite.Etape> etapes = Visite.etapes(Config.WITHDRAWAL_FEE.get());
        final Visite.Etape etape = etapes.get(VISITE.etape());
        final List<Box> compteurs = new ArrayList<>();
        for (final InterregneHud.Compteur c : InterregneHud.Compteur.values())
        {
            final int[] z = InterregneHud.zone(c);
            if (z != null)
            {
                compteurs.add(Box.of(z));
                Anchors.mark(Anchors.PREFIX_COMPTEUR + c.name(), z[0], z[1], z[2], z[3]);
            }
        }
        final int[] z = InterregneHud.zone(etape.compteur());
        final int shade = Dessin.alpha(VOILE, Dessin.doux((now - ouverte) / 250f));
        if (z == null)
        {
            g.fill(0, 0, width, height, shade);
        }
        else
        {
            final int x1 = Math.min(width, z[0] + z[2]);
            final int y1 = Math.min(height, z[1] + z[3]);
            g.fill(0, 0, width, z[1], shade);
            g.fill(0, y1, width, height, shade);
            g.fill(0, z[1], z[0], y1, shade);
            g.fill(x1, z[1], width, y1, shade);
        }
        final boolean derniere = VISITE.etape() == etapes.size() - 1;
        final Conseil conseil = new Conseil(Visite.ID, Conseil.Zone.ancre(Anchors.PREFIX_COMPTEUR + etape.compteur().name()), etape.texte(), null, false, false)
          .avecChoix(new Conseil.Choix(etape.titre() + " · " + (VISITE.etape() + 1) + "/" + etapes.size(), derniere ? "" : PASSER, "", derniere ? Bulle.COMPRIS : SUIVANT, ""));
        // Always at the same place, left of the counters: the eye goes from the arrow to the text and back, and no counter is covered
        final int gauche = compteurs.stream().mapToInt(Box::x).min().orElse(width);
        final int w = Math.min(BubblePlacement.WIDTHS[0], gauche - PLACE_FLECHE - BubblePlacement.MARGIN);
        // As tall as the longest of the six: « Suivant » stays under the pointer from the first bubble to the last (naif-1b,
        // 077: the bubble shrank with its text, the second click fell beside the button)
        int h = 0;
        for (int i = 0; i < etapes.size(); i++)
        {
            final boolean fin = i == etapes.size() - 1;
            final Conseil.Choix choix = new Conseil.Choix(etapes.get(i).titre() + " · " + (i + 1) + "/" + etapes.size(), fin ? "" : PASSER, "",
              fin ? Bulle.COMPRIS : SUIVANT, "");
            h = Math.max(h, Bulle.hauteur(Bulle.mesure(font, etapes.get(i).texte(), null, true, choix, w)));
        }
        // The papers side by side are pointed at from below, the first one and the plates from the left
        final boolean dessous = etape.compteur() == InterregneHud.Compteur.REGIONALE || etape.compteur() == InterregneHud.Compteur.BOURSE;
        rendu = Bulle.dessiner(g, font, width, height, conseil, null, compteurs, null, false, false, now - depuis, now,
          z == null ? null : new BubblePlacement.Placement(gauche - PLACE_FLECHE - w, 8, w, h, 1, BubblePlacement.Way.ANYWHERE, false), dessous ? 2 : 1);
        vu(derniere ? Bulle.COMPRIS : SUIVANT, rendu.bouton());
        if (!derniere)
        {
            vu(PASSER, rendu.lien());
        }
    }

    private static void vu(final String label, @Nullable final Box b)
    {
        if (b != null)
        {
            PlayDriver.seen(label, b.x(), b.y(), b.width(), b.height(), true);
        }
    }

    // --- Answers ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button != 0 || net.minecraft.Util.getMillis() - ouverte < SOURD_MS)
        {
            return true;
        }
        if (dans(rendu.bouton(), mouseX, mouseY))
        {
            avancer();
        }
        else if (dans(rendu.croix(), mouseX, mouseY) || VISITE.etape() < Visite.NOMBRE - 1 && dans(rendu.lien(), mouseX, mouseY))
        {
            finir();
        }
        return true;
    }

    private static boolean dans(@Nullable final Box b, final double x, final double y)
    {
        return b != null && x >= b.x() && x < b.right() && y >= b.y() && y < b.bottom();
    }

    @Override
    public boolean keyPressed(final int key, final int scan, final int modifiers)
    {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)
        {
            avancer();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void avancer()
    {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
        if (VISITE.suivant())
        {
            depuis = net.minecraft.Util.getMillis();
        }
        else
        {
            finir();
        }
    }

    /** Read to the end or passed: it never comes by itself again. */
    private void finir()
    {
        ClientTutorial.marquerVu(Visite.ID);
        VISITE.recommencer();
        Explication.fermee(Visite.ID, net.minecraft.Util.getMillis());
        minecraft.setScreen(parent);
    }

    /** Escape passes it. */
    @Override
    public void onClose()
    {
        finir();
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    // --- The moment ---

    /**
     * The moment for one of the tutorial's pauses, read the same way for all of them.
     *
     * @param due     what it explains has happened
     * @param visible what it points at is on screen
     * @param assaut  an assault runs that closes it
     * @param attente the tutorial holds it back ({@link Visite#attend}, {@link Explication#retenue})
     */
    static Visite.Moment moment(final Minecraft mc, final LocalPlayer player, final String id, final boolean due, final boolean visible, final boolean assaut,
      final boolean attente)
    {
        final boolean combat = player.tickCount - coup < Visite.COMBAT
          || player.getLastHurtMob() != null && player.tickCount - player.getLastHurtMobTimestamp() < Visite.COMBAT;
        return new Visite.Moment(ClientTutorial.actif() && !TutoShots.enCours(), ClientTutorial.vu(id), due,
          !mc.options.hideGui && visible, mc.screen != null, Bandeaux.occupe(), ClientArena.inArena(),
          assaut, combat,
          player.isDeadOrDying() || player.isSpectator() || player.isFallFlying() || player.fallDistance > 2 || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown(),
          attente);
    }

    /** Nothing on screen nor under way: a screen may open by itself, tutorial or not. */
    public static boolean calme(final Minecraft mc, final LocalPlayer player)
    {
        return moment(mc, player, Visite.ID, true, true, assaut(mc, ""), false).calme();
    }

    private static boolean ennemi(final LocalPlayer player)
    {
        return !player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(16),
          mob -> mob.isAlive() && (mob.isAggressive() || mob instanceof Enemy && mob.distanceToSqr(player) < 36)).isEmpty();
    }

    /**
     * The assault's clock ({@code WarAssaults}) is on the bars of both towns' members, wherever they are.
     *
     * @param sauf the assault on this town does not count; empty for none
     */
    static boolean assaut(final Minecraft mc, final String sauf)
    {
        return barre(mc, nom -> Visite.assaut(nom) && !Visite.assautSur(nom, sauf));
    }

    private static boolean barre(final Minecraft mc, final java.util.function.Predicate<String> quoi)
    {
        for (final LerpingBossEvent bar : ((BossHealthOverlayAccessor) mc.gui.getBossOverlay()).interregne$events().values())
        {
            if (quoi.test(bar.getName().getString()))
            {
                return true;
            }
        }
        return false;
    }

    /** The assault on the rival was seen running, and the ticks since its clock left the bars. */
    private static boolean assautRivale;
    private static int depuisAssaut;
    /** Ticks without its clock before the assault counts as over: the bars may blink on a death or a change of dimension. */
    private static final int ASSAUT_FINI = 100;

    /**
     * The pauses the war overtakes are given up, seen without having opened: nothing comes out late, in the middle of a fight
     * or after it. The war's own is, once the rival is taken or the assault on it over.
     */
    private static void abandonner(final Minecraft mc)
    {
        final String rivale = ClientTutorial.nomRivale();
        if (barre(mc, nom -> Visite.assautSur(nom, rivale)))
        {
            assautRivale = true;
            depuisAssaut = 0;
        }
        else if (assautRivale && ++depuisAssaut >= ASSAUT_FINI)
        {
            assautRivale = false;
            ClientTutorial.marquerVu(Explication.GUERRE.id());
        }
        final Parcours.Etat etat = ClientTutorial.etat();
        final boolean guerre = Visite.guerre(ClientTutorial.suivi()) || assaut(mc, "");
        for (final Explication each : Explication.values())
        {
            if (each.abandonnee(etat, ClientTutorial.region(), guerre))
            {
                ClientTutorial.marquerVu(each.id());
            }
        }
        if (guerre && etat.payes().contains(Parcours.OR))
        {
            ClientTutorial.marquerVu(Visite.ID);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Horloge
    {
        private Horloge()
        {
        }

        @SubscribeEvent
        public static void onTick(final ClientTickEvent.Post event)
        {
            final Minecraft mc = Minecraft.getInstance();
            final LocalPlayer player = mc.player;
            if (player == null || mc.level == null)
            {
                return;
            }
            if (player.tickCount < coup)
            {
                // A new body (respawn, other dimension) counts its ticks from zero
                coup = Integer.MIN_VALUE / 2;
            }
            if (player.getHealth() < sante || player.hurtTime > 0)
            {
                coup = player.tickCount;
            }
            sante = player.getHealth();
            if (player.tickCount % 20 == 0)
            {
                ClientTutorial.suivreCuisines();
            }
            final boolean ouverte = mc.screen instanceof VisiteScreen;
            if (!ouverte && !(mc.screen instanceof ExplicationScreen) && (!ClientTutorial.actif() || ClientTutorial.vu(Visite.ID) && !Explication.reste()))
            {
                return;
            }
            if (player.tickCount % 10 == 0 && ennemi(player))
            {
                coup = player.tickCount;
            }
            if (ClientTutorial.actif() && !TutoShots.enCours())
            {
                abandonner(mc);
            }
            ExplicationScreen.tick(mc, player);
            final Visite.Moment moment = moment(mc, player, Visite.ID, ClientTutorial.etat().payes().contains(Parcours.OR),
              InterregneHud.zone(InterregneHud.Compteur.OR) != null, assaut(mc, ""),
              Visite.attend(CarteHud.aFaire(), ClientTutorial.suivi()) || Explication.tropTot(Visite.ID, net.minecraft.Util.getMillis()));
            if (ouverte)
            {
                if (moment.danger() && !TutoShots.enCours())
                {
                    Explication.fermee(Visite.ID, net.minecraft.Util.getMillis());
                    mc.setScreen(null);
                }
            }
            else if (VISITE.tick(moment))
            {
                mc.setScreen(new VisiteScreen(null));
            }
        }

        @SubscribeEvent
        public static void onLogin(final ClientPlayerNetworkEvent.LoggingIn event)
        {
            // The one read just before he left still counts
            Explication.fermee("", net.minecraft.Util.getMillis());
        }

        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            VISITE.recommencer();
            Explication.oublier();
            assautRivale = false;
            depuisAssaut = 0;
            sante = -1;
            coup = Integer.MIN_VALUE / 2;
        }
    }
}
