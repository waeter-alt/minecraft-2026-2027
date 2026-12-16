package fr.kodistan.interregne.client.rpg.niveau;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.network.MonteeNiveauPayload;
import fr.kodistan.interregne.rpg.RpgSons;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The level-up announcement (docs/rpg-niveau.md), drawn as a HUD layer over the hotbar, never a Screen: the game goes
 * on, the mouse stays free. It replays the approved mock-up (docs/maquette-montee-niveau.html) second by second: the
 * tree's bar fills, golden impact (flash, vignette, rising aura, turning rays, sparks from the same {@code rng(7)}),
 * banner « NIVEAU SUPÉRIEUR », plate « +N | [K] » that flies into the badge beside the hotbar, one chat line. The badge
 * stays while skill points are unspent.
 * <p>
 * Everything is in GUI units. Shapes go straight to the GPU as position-colour triangles so they land on real pixels
 * at every GUI scale and the sparks, rays and aura can be additive like the mock-up's {@code lighter}/{@code screen}.
 */
public final class MonteeNiveauHud
{
    private static final ResourceLocation ARBRE_9 = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/rpg/arbre_9.png");
    private static final ResourceLocation ETOILE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/rpg/etoile_point.png");
    private static final ResourceLocation ARBRE_16 = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_skilltree.png");
    private static final String TOUCHE_ARBRE = "key.puffish_skills.open";

    // Mock-up timeline, in seconds from the start of the announcement
    static final double T_IMPACT = 0.7;
    static final double T_BANNIERE = 0.78;
    static final double T_NOUVEAU_NIVEAU = 2.2;
    static final double T_PLAQUE = 1.7;
    static final double D_PLAQUE = 3.9;
    static final double T_BADGE = 5.3;
    /** A queued announcement may start once the plate is gone. */
    static final double T_SUIVANTE = 6.0;
    static final double T_FIN = 6.2;

    // Mock-up colours
    private static final int GOLD = 0xF4C24A;
    private static final int GOLD_HI = 0xFFF1B8;
    private static final int LEATHER = 0x5A3320;
    private static final int LEATHER_DK = 0x2E170C;
    private static final int PARCH = 0xEFE0BD;
    private static final int INK = 0x3B2412;
    private static final int TRIM = 0xA77B33;

    private static final Deque<MonteeNiveauPayload> FILE = new ArrayDeque<>();
    @Nullable
    private static MonteeNiveauPayload courante;
    private static long debut;
    private static boolean chatEnvoye;
    /** Unspent points as the server last said. */
    private static int points;

    // Badge appearance, in real time
    private static int dernierCompte;
    private static long badgeApparu;
    private static long badgeParti = Long.MIN_VALUE;
    private static int comptePartant;

    @Nullable
    private static Fige fige;

    @Nullable
    private static KeyMapping toucheArbre;
    private static boolean toucheCherchee;

    private MonteeNiveauHud()
    {
    }

    // ---------------------------------------------------------------- what the network and the client events call

    static void recevoir(final MonteeNiveauPayload annonce)
    {
        if (annonce.montees().isEmpty())
        {
            return;
        }
        FILE.add(annonce);
        points = annonce.pointsNonDepenses();
    }

    static void points(final int nonDepenses)
    {
        if (points > 0 && nonDepenses == 0 && courante == null && FILE.isEmpty() && !retenu())
        {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(RpgSons.BADGE.get(), 1.0F));
        }
        points = Math.max(0, nonDepenses);
    }

    /** Leaving a world or a server: nothing of it must show in the next one. */
    static void vider()
    {
        FILE.clear();
        courante = null;
        points = 0;
        dernierCompte = 0;
        badgeParti = Long.MIN_VALUE;
    }

    static void tick()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
        {
            return;
        }
        if (courante != null)
        {
            final double t = (Util.getMillis() - debut) / 1000.0;
            if (!chatEnvoye && t >= T_BADGE)
            {
                chatEnvoye = true;
                // While the tutorial leads to level 2, the badge is enough: the chat line would pull the player off his goal
                if (!fr.kodistan.interregne.client.tutorial.ClientTutorial.versLeNiveau2())
                {
                    minecraft.gui.getChat().addMessage(ligneChat(courante.montees(), courante.pointsNonDepenses(), touche()));
                }
            }
            if (t >= T_FIN || t >= T_SUIVANTE && !FILE.isEmpty())
            {
                courante = null;
            }
        }
        // Started only where it can be seen whole: no open window (end-of-build MineColonies window, inventory, chat), no F1,
        // no tutorial banner (the two never show together; the tutorial's wait for this one, see enCours). Held back while
        // the tutorial runs, then everything that came meanwhile shows once.
        if (courante == null && !FILE.isEmpty() && minecraft.screen == null && !minecraft.options.hideGui
              && !fr.kodistan.interregne.client.tutorial.Bandeaux.visible() && !retenu())
        {
            final List<MonteeNiveauPayload> retenues = new ArrayList<>(FILE);
            FILE.clear();
            courante = MonteesRetenues.fusionner(retenues);
            debut = Util.getMillis();
            chatEnvoye = false;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(RpgSons.MONTEE_NIVEAU.get(), 1.0F));
        }
    }

    /**
     * True while an announcement shows or waits to: the tutorial's banners wait for it (Bandeaux.attendre).
     */
    public static boolean enCours()
    {
        return courante != null || !FILE.isEmpty() && !retenu();
    }

    /**
     * While the tutorial runs (not finished, not skipped) the level-ups wait: banner, chat line and badge.
     */
    public static boolean retenu()
    {
        final fr.kodistan.interregne.network.TutorialSyncPayload tuto = fr.kodistan.interregne.client.tutorial.ClientTutorial.state();
        return tuto != null && tuto.actif() && !tuto.passe() && !tuto.fini();
    }

    /**
     * True while the badge is on screen: the HUD's own Skill Tree key tab then hides, so K is never shown twice.
     */
    public static boolean badgeVisible()
    {
        final Fige f = fige;
        if (f != null)
        {
            return f.compteBadge() > 0;
        }
        return compteBadge() > 0;
    }

    // ---------------------------------------------------------------- UiShot

    /**
     * Freezes the layer at {@code t} seconds of this announcement (UiShot, docs/rpg-niveau.md); {@code montees} empty
     * shows the badge alone. Undone by itself once the capture that follows is taken.
     */
    public static void figer(final double t, final List<MonteeNiveauPayload.Montee> montees, final int gain, final int nonDepenses, final boolean gaucher)
    {
        relacher();
        final Minecraft minecraft = Minecraft.getInstance();
        final MonteeNiveauPayload annonce = montees.isEmpty() ? null : new MonteeNiveauPayload(montees, gain, nonDepenses);
        final Fige f = new Fige(t, annonce, nonDepenses);
        final LocalPlayer player = minecraft.player;
        if (gaucher && player != null)
        {
            f.brasAvant = player.getMainArm();
            f.mainSecondeAvant = player.getInventory().offhand.get(0).copy();
            player.setMainArm(HumanoidArm.LEFT);
            player.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
            f.gaucher = true;
        }
        // A clean chat: only our line shows, and none of it stays for the next capture
        minecraft.gui.getChat().clearMessages(false);
        if (annonce != null && t >= T_BADGE)
        {
            minecraft.gui.getChat().addMessage(ligneChat(montees, nonDepenses, touche()));
        }
        fige = f;
    }

    private static void relacher()
    {
        final Fige f = fige;
        if (f == null)
        {
            return;
        }
        fige = null;
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (f.gaucher && player != null)
        {
            player.setMainArm(f.brasAvant);
            player.getInventory().offhand.set(0, f.mainSecondeAvant);
        }
        minecraft.gui.getChat().clearMessages(false);
    }

    private static final class Fige
    {
        final double t;
        @Nullable
        final MonteeNiveauPayload annonce;
        final int nonDepenses;
        boolean gaucher;
        HumanoidArm brasAvant = HumanoidArm.RIGHT;
        ItemStack mainSecondeAvant = ItemStack.EMPTY;
        /** UiShot starts its layout probe just before the capture and stops it right after: then this frame is done. */
        boolean sondeVue;

        Fige(final double t, @Nullable final MonteeNiveauPayload annonce, final int nonDepenses)
        {
            this.t = t;
            this.annonce = annonce;
            this.nonDepenses = nonDepenses;
        }

        int compteBadge()
        {
            if (annonce != null && t < T_BADGE)
            {
                return avant(annonce);
            }
            return nonDepenses;
        }

        /** Seconds since the badge popped; the badge alone is shown at the top of its gold pulse. */
        double ageBadge()
        {
            return annonce == null ? 0.5 + 3 * 2.4 + 0.35 * 2.4 : t - T_BADGE;
        }
    }

    // ---------------------------------------------------------------- drawing

    static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Fige f = fige;
        if (f != null)
        {
            if (LayoutProbe.active())
            {
                f.sondeVue = true;
            }
            else if (f.sondeVue)
            {
                relacher();
                return;
            }
        }
        if (minecraft.player == null || minecraft.options.hideGui)
        {
            return;
        }

        final double t;
        final MonteeNiveauPayload annonce;
        final int compte;
        final double ageBadge;
        if (f != null)
        {
            t = f.t;
            annonce = f.annonce;
            compte = f.compteBadge();
            ageBadge = f.ageBadge();
        }
        else
        {
            annonce = courante;
            t = annonce == null ? 0 : (Util.getMillis() - debut) / 1000.0;
            compte = compteBadge();
            final long now = Util.getMillis();
            if (compte > 0 && dernierCompte == 0)
            {
                badgeApparu = now;
            }
            else if (compte == 0 && dernierCompte > 0)
            {
                badgeParti = now;
                comptePartant = dernierCompte;
            }
            dernierCompte = compte;
            ageBadge = (now - badgeApparu) / 1000.0;
        }

        final Font font = minecraft.font;
        final int w = graphics.guiWidth();
        final int h = graphics.guiHeight();
        final LocalPlayer player = minecraft.player;
        final boolean gaucher = player.getMainArm() == HumanoidArm.LEFT && !player.getOffhandItem().isEmpty();
        final String touche = touche();
        final List<String> lignes = annonce == null ? List.of() : lignesBanniere(annonce.montees());
        final MonteeNiveauPayload.Montee premiere = annonce == null ? null : annonce.montees().get(0);
        final Mise mise = Mise.calculer(w, h, hautStatut(minecraft, h), gaucher, font::width,
          premiere == null ? 0 : premiere.avant(), premiere == null ? 0 : premiere.apres(), lignes,
          annonce == null ? 1 : annonce.pointsGagnes(), touche, Math.max(1, compte));

        final Pinceau p = new Pinceau(graphics);
        if (annonce != null && premiere != null)
        {
            effets(p, w, h, t);
            barre(graphics, p, font, mise, premiere, t);
            banniere(graphics, p, font, mise, annonce, premiere, t);
            plaque(graphics, p, font, mise, annonce, touche, t);
        }
        if (compte > 0)
        {
            badge(graphics, p, font, mise, touche, compte, ageBadge, 1);
        }
        else if (f == null && badgeParti != Long.MIN_VALUE)
        {
            final double u = (Util.getMillis() - badgeParti) / 250.0;
            if (u < 1)
            {
                // Points spent: the badge swells and fades
                badge(graphics, p, font, mise, touche, comptePartant, 10, 1 - u);
            }
        }
    }

    /** What the badge shows: the count from before an announcement until that announcement drops into it. */
    private static int compteBadge()
    {
        if (courante == null && retenu())
        {
            return 0;
        }
        final MonteeNiveauPayload c = courante;
        if (c != null && (Util.getMillis() - debut) / 1000.0 < T_BADGE)
        {
            return avant(c);
        }
        final MonteeNiveauPayload suivante = FILE.peek();
        if (suivante != null)
        {
            return avant(suivante);
        }
        return points;
    }

    private static int avant(final MonteeNiveauPayload annonce)
    {
        return Math.max(0, annonce.pointsNonDepenses() - annonce.pointsGagnes());
    }

    /**
     * Top of the highest status row the vanilla HUD shows over the hotbar (hearts, armour, food or mount hearts, air),
     * as Gui lays them. Worked out here because this layer draws before them, so Gui's leftHeight/rightHeight aren't set.
     */
    private static int hautStatut(final Minecraft minecraft, final int h)
    {
        final LocalPlayer player = minecraft.player;
        // A mount's hearts take the food row's place and pile up in rows of 10, even in creative
        final int rangsMonture = player.getVehicle() instanceof LivingEntity monture && monture.showVehicleHealth()
          ? Mth.ceil(Math.min(30, (int) (monture.getMaxHealth() + 0.5F) / 2) / 10.0) : 0;
        if (minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer())
        {
            // Creative: only the XP bar, and the mount's hearts
            return rangsMonture > 0 ? h - 39 - (rangsMonture - 1) * 10 : h - 29;
        }
        final float vie = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH), player.getHealth());
        final int absorption = Mth.ceil(player.getAbsorptionAmount());
        final int rangs = Mth.ceil((vie + absorption) / 2.0F / 10.0F);
        final int pas = Math.max(10 - (rangs - 2), 3);
        int gauche = h - 39 - (rangs - 1) * pas;
        if (player.getArmorValue() > 0)
        {
            gauche -= 10;
        }
        int droite = h - 39 - Math.max(0, rangsMonture - 1) * 10;
        if (player.getAirSupply() < player.getMaxAirSupply() || player.isEyeInFluid(FluidTags.WATER))
        {
            droite -= 10;
        }
        return Math.min(gauche, droite);
    }

    // ---------------------------------------------------------------- full-screen effects

    private static void effets(final Pinceau p, final int w, final int h, final double t)
    {
        final double cx = w / 2.0;
        final double cy = h * 0.4;

        // Golden vignette on the edges (0.7 s, 4.6 s)
        final double vign = Anim.kf(t, T_IMPACT, 4.6, Anim.EASE_OUT, 0, 0, 0.08, 1, 0.70, 0.55, 1, 0);
        if (vign > 0)
        {
            final double rx = w / 2.0 * Math.sqrt(2);
            final double ry = h / 2.0 * Math.sqrt(2);
            p.debut(false);
            p.anneau(cx, h / 2.0, rx * 0.55, ry * 0.55, rgba(0xE8A52A, 0), rx * 0.85, ry * 0.85, rgba(0xE8A52A, 0x55 / 255.0 * vign), 0, Math.PI * 2, 48);
            p.anneau(cx, h / 2.0, rx * 0.85, ry * 0.85, rgba(0xE8A52A, 0x55 / 255.0 * vign), rx, ry, rgba(0xA8650F, 0x88 / 255.0 * vign), 0, Math.PI * 2, 48);
            p.fin();
        }

        p.debut(true);
        // Aura rising from the bottom (0.66 s, 2.6 s)
        final double pilier = Anim.kf(t, 0.66, 2.6, Anim.PILIER, 0, 0, 0.15, 1, 1, 0);
        final double hauteur = Anim.kf(t, 0.66, 2.6, Anim.PILIER, 0, 0, 0.35, 0.75, 1, 0.6) * h;
        if (pilier > 0 && hauteur > 1)
        {
            final double rx = w * 0.7;
            final double[] r = {0, 0.3, 0.6, 0.8};
            final int[] c = {rgba(0xFFF3C4, pilier), rgba(0xFFCF5A, 0.8 * pilier), rgba(0xF0A32A, 0x55 / 255.0 * pilier), rgba(0xF0A32A, 0)};
            for (int i = 0; i + 1 < r.length; i++)
            {
                p.anneau(cx, h, rx * r[i], hauteur * r[i], c[i], rx * r[i + 1], hauteur * r[i + 1], c[i + 1], Math.PI, Math.PI * 2, 32);
            }
        }

        // Turning rays (0.8 s, 4.4 s; one turn in 14 s)
        final double rayons = Anim.kf(t, 0.8, 4.4, Anim.EASE_OUT, 0, 0, 0.15, 1, 0.75, 0.7, 1, 0);
        if (rayons > 0)
        {
            final double echelle = Anim.kf(t, 0.8, 4.4, Anim.EASE_OUT, 0, 0.5, 0.15, 1, 1, 1.15);
            final double tour = Math.max(0, t - 0.8) / 14.0 * Math.PI * 2;
            final double r1 = 17 * echelle;
            final double r2 = 110 * echelle;
            final int plein = rgba(0xFFE7A0, 0x33 / 255.0 * rayons);
            final int vide = rgba(0xFFE7A0, 0);
            for (int i = 0; i < 20; i++)
            {
                final double a0 = tour + Math.toRadians(i * 18 - 90);
                final double a1 = a0 + Math.toRadians(6);
                p.tri(cx, cy, plein, cx + Math.cos(a0) * r1, cy + Math.sin(a0) * r1, plein, cx + Math.cos(a1) * r1, cy + Math.sin(a1) * r1, plein);
                p.quad(cx + Math.cos(a0) * r1, cy + Math.sin(a0) * r1, plein, cx + Math.cos(a1) * r1, cy + Math.sin(a1) * r1, plein,
                  cx + Math.cos(a1) * r2, cy + Math.sin(a1) * r2, vide, cx + Math.cos(a0) * r2, cy + Math.sin(a0) * r2, vide);
            }
        }

        // Sparks and embers, square like Minecraft particles
        if (t >= 0.72 && t < 6)
        {
            Etincelles.dessiner(p, w, h, t);
        }
        p.fin();

        // White-gold flash (0.7 s, 0.9 s)
        final double eclair = Anim.kf(t, T_IMPACT, 0.9, Anim.EASE_OUT, 0, 0, 0.12, 0.95, 1, 0);
        if (eclair > 0)
        {
            final double fy = h * 0.46;
            final double rayon = Math.sqrt(cx * cx + Math.pow(Math.max(fy, h - fy), 2));
            p.debut(false);
            p.anneau(cx, fy, 0, 0, rgba(0xFFF8E0, eclair), rayon * 0.7, rayon * 0.7, rgba(0xFFE39A, 0), 0, Math.PI * 2, 48);
            p.fin();
        }
    }

    // ---------------------------------------------------------------- the tree's bar over the hearts

    private static void barre(final GuiGraphics graphics, final Pinceau p, final Font font, final Mise mise, final MonteeNiveauPayload.Montee m, final double t)
    {
        // Shows in 0.3 s, fades when the chat line comes (the chat sits on the same row, docs/rpg-niveau.md)
        final double alpha = Mth.clamp(t / 0.3, 0, 1) * (1 - Mth.clamp((t - T_BADGE) / 0.3, 0, 1));
        if (alpha <= 0.02)
        {
            return;
        }
        final Boite b = mise.barre();
        final double remplie;
        if (t < T_IMPACT)
        {
            remplie = 0.82 + 0.18 * Anim.FILL.at(Math.min(1, t / T_IMPACT / 0.92));
        }
        else
        {
            // The mock-up empties the bar when the new level shows (its CSS fill animation hid it, the intent is plain)
            remplie = t < T_NOUVEAU_NIVEAU ? 1 : 0.04;
        }
        final String label = "Niv. " + (t < T_NOUVEAU_NIVEAU ? m.avant() : m.apres());
        final int y = (int) b.y();
        int x = (int) b.x();
        icone(graphics, ARBRE_9, x, y, 9, alpha);
        x += 11;
        texte(graphics, font, label, x, y + 1, GOLD_HI, alpha, true);
        x += Mise.largeurNiv(font::width, m.avant(), m.apres()) + 2;

        // 60×4 bar in a 1 px black frame, in a 1 px bronze ring
        final double bx = x + 1;
        final double by = y + 1.5;
        p.debut(false);
        p.rect(bx - 2, by - 2, 66, 8, rgba(0x8A6427, alpha));
        p.rect(bx - 1, by - 1, 64, 6, rgba(0x000000, alpha));
        p.rect(bx, by, 62, 4, rgba(0x1C120B, alpha));
        p.degrade(bx, by, 62 * remplie, 4, rgba(0xFFE48A, alpha), rgba(0xD9961F, alpha));
        // Sheen crossing the bar once (0.55 s, 0.5 s)
        if (t >= 0.55 && t <= 1.05)
        {
            final double u = Anim.EASE_OUT.at((t - 0.55) / 0.5);
            final double gauche = bx - 62 + u * 124;
            final int blanc = rgba(0xFFFFFF, 0x88 / 255.0 * alpha);
            final int rien = rgba(0xFFFFFF, 0);
            p.bandeH(gauche, gauche + 31, by, 4, rien, blanc, bx, bx + 62 * remplie);
            p.bandeH(gauche + 31, gauche + 62, by, 4, blanc, rien, bx, bx + 62 * remplie);
        }
        p.fin();
    }

    // ---------------------------------------------------------------- banner

    private static void banniere(final GuiGraphics graphics, final Pinceau p, final Font font, final Mise mise, final MonteeNiveauPayload annonce,
      final MonteeNiveauPayload.Montee premiere, final double t)
    {
        final double opacite = Anim.kf(t, T_BANNIERE, 4.6, Anim.EASE, 0, 0, 0.04, 1, 0.84, 1, 1, 0);
        if (opacite <= 0.02)
        {
            return;
        }
        final double fin = Anim.kf(t, T_BANNIERE, 4.6, Anim.EASE, 0, 0, 0.84, 0, 1, 1);
        final double bw = mise.banniereL();
        final double bh = mise.banniereH();
        final double s = mise.echelleBanniere() * (1 - 0.08 * fin);
        graphics.pose().pushPose();
        graphics.pose().translate(mise.banniere().x() + mise.banniere().w() / 2, mise.banniere().y() + mise.banniere().h() / 2 - 0.06 * bh * fin, 0);
        graphics.pose().scale((float) s, (float) s, 1);
        graphics.pose().translate(-bw / 2, -bh / 2, 0);

        // The level, stamped: 2.4× and bright, down to 1× gold (0.78 s, 0.9 s)
        final double u = (t - T_BANNIERE) / 0.9;
        final double frappe = u >= 1 ? 1 : 2.4 - 1.4 * Anim.FRAPPE.at(Math.max(0, u));

        // « NIVEAU SUPÉRIEUR », letter-spaced; it waits for the stamped figure to shrink under it (about 0.2 s), so the
        // two never cross
        final double kickerA = opacite * Mth.clamp((1.15 - frappe) / 0.1, 0, 1);
        final String kicker = Mise.KICKER;
        double x = Math.floor((bw - Mise.largeurKicker(font::width)) / 2);
        for (int i = 0; i < kicker.length(); i++)
        {
            final String c = String.valueOf(kicker.charAt(i));
            texte(graphics, font, c, x, Mise.Y_KICKER, GOLD_HI, kickerA, true);
            x += font.width(c) + Mise.ESPACE_KICKER;
        }
        final double numA = opacite * Anim.kf(t, T_BANNIERE, 0.9, Anim.FRAPPE_OPACITE, 0, 0, 0.55, 1, 1, 1);
        final double eclat = Anim.kf(t, T_BANNIERE, 0.9, Anim.FRAPPE_OPACITE, 0, 1, 0.55, 0.3, 1, 0);
        final String niv = "Niv.";
        final String nombre = Integer.toString(premiere.apres());
        final double petitL = font.width(niv) * Mise.ECHELLE_NIV;
        final double grandL = font.width(nombre) * Mise.ECHELLE_NOMBRE;
        final double numL = petitL + 2 + grandL;
        final double numCx = bw / 2;
        final double numCy = Mise.Y_NOMBRE + Mise.HAUT_NOMBRE / 2.0;
        if (numA > 0.02)
        {
            // Warm glow behind the figure
            p.debut(true);
            p.anneau(numCx, numCy, 0, 0, rgba(0xFFB630, 0.45 * numA), numL * 0.75 * frappe, Mise.HAUT_NOMBRE * 0.9 * frappe, rgba(0xFFB630, 0), 0, Math.PI * 2, 32);
            p.fin();
            graphics.pose().pushPose();
            if (frappe == 1)
            {
                // Landed: whole pixels, or the small scales lose glyph rows
                graphics.pose().translate(Math.floor(numCx - numL / 2), Mise.Y_NOMBRE, 0);
            }
            else
            {
                graphics.pose().translate(numCx, numCy, 0);
                graphics.pose().scale((float) frappe, (float) frappe, 1);
                graphics.pose().translate(-numL / 2, -Mise.HAUT_NOMBRE / 2.0, 0);
            }
            final int or = melange(0xFFD75E, 0xFFFFFF, eclat);
            final int orPetit = melange(0xFFE38A, 0xFFFFFF, eclat);
            texteGrand(graphics, font, niv, 0, 2, Mise.ECHELLE_NIV, orPetit, numA);
            texteGrand(graphics, font, nombre, petitL + 2, 0, Mise.ECHELLE_NOMBRE, or, numA);
            graphics.pose().popPose();
        }

        // Ornate rule drawn out from the centre (1.15 s, 0.6 s)
        final double filet = Anim.kf(t, 1.15, 0.6, Anim.FILET, 0, 0, 1, 1);
        if (filet > 0)
        {
            final double ry = Mise.Y_FILET + 2;
            final double demi = 60 * filet;
            p.debut(false);
            final int transparent = rgba(GOLD, 0);
            final int or = rgba(GOLD, opacite);
            final int clair = rgba(GOLD_HI, opacite);
            p.bandeH(bw / 2 - demi, bw / 2 - demi * 0.6, ry, 1, transparent, or, -1e9, 1e9);
            p.bandeH(bw / 2 - demi * 0.6, bw / 2, ry, 1, or, clair, -1e9, 1e9);
            p.bandeH(bw / 2, bw / 2 + demi * 0.6, ry, 1, clair, or, -1e9, 1e9);
            p.bandeH(bw / 2 + demi * 0.6, bw / 2 + demi, ry, 1, or, transparent, -1e9, 1e9);
            final double d = 2.83 * filet;
            p.quad(bw / 2, ry + 0.5 - d, clair, bw / 2 + d, ry + 0.5, clair, bw / 2, ry + 0.5 + d, clair, bw / 2 - d, ry + 0.5, clair);
            p.fin();
        }

        // Tree name(s), fading up (1.35 s, 0.5 s)
        final double cat = Anim.kf(t, 1.35, 0.5, Anim.EASE_OUT, 0, 0, 1, 1);
        if (cat > 0.02)
        {
            final List<String> lignes = lignesBanniere(annonce.montees());
            double y = Mise.Y_LIGNES + 2 * (1 - cat);
            for (final String ligne : lignes)
            {
                final Component c = Component.literal(ligne).withStyle(ChatFormatting.ITALIC);
                final int a = alpha(opacite * cat);
                if (a >= 4)
                {
                    graphics.drawString(font, c.getVisualOrderText(), (float) Math.floor((bw - font.width(c)) / 2), (float) Math.round(y), a << 24 | 0xFFF3D0, true);
                }
                y += Mise.PAS_LIGNE;
            }
        }
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------- reward plate

    private static void plaque(final GuiGraphics graphics, final Pinceau p, final Font font, final Mise mise, final MonteeNiveauPayload annonce, final String touche,
      final double t)
    {
        final double u = (t - T_PLAQUE) / D_PLAQUE;
        if (u < 0 || u >= 1)
        {
            return;
        }
        final double opacite = Anim.kf(t, T_PLAQUE, D_PLAQUE, Anim.EASE, 0, 0, 0.09, 1, 0.78, 1, 1, 0);
        final double monte = Anim.kf(t, T_PLAQUE, D_PLAQUE, Anim.EASE, 0, 3, 0.09, 0, 1, 0);
        final double vol = Anim.kf(t, T_PLAQUE, D_PLAQUE, Anim.EASE, 0, 0, 0.78, 0, 1, 1);
        if (opacite <= 0.02)
        {
            return;
        }
        final Boite repos = mise.plaque();
        final Boite cible = mise.badge();
        final double cx = Mth.lerp(vol, repos.x() + repos.w() / 2, cible.x() + cible.w() / 2);
        final double cy = Mth.lerp(vol, repos.y() + repos.h() / 2, cible.y() + cible.h() / 2) + monte;
        final double s = mise.echellePlaque() * Mth.lerp(vol, 1, 0.3);
        final double pw = mise.plaqueL();
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().scale((float) s, (float) s, 1);
        graphics.pose().translate(-pw / 2, -Mise.HAUT_PLAQUE / 2.0, 0);

        p.debut(false);
        p.plaqueCuir(0, 0, pw, Mise.HAUT_PLAQUE, opacite, 0);
        p.fin();
        double x = 4;
        icone(graphics, ETOILE, (int) x, 3, 9, opacite);
        x += 11;
        final String gain = Mise.texteGain(annonce.pointsGagnes());
        texte(graphics, font, gain, x, 4, GOLD_HI, opacite, true);
        x += font.width(gain) + 4;
        p.debut(false);
        p.rect(x, 2, 1, Mise.HAUT_PLAQUE - 4, rgba(TRIM, 0.6 * opacite));
        p.fin();
        x += 5;
        final int kw = Mise.largeurTouche(font::width, touche);
        toucheParchemin(graphics, p, font, x, 3, kw, touche, opacite);
        x += kw + 3;
        texte(graphics, font, Mise.ARBRE, x, 4, PARCH, opacite, true);
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------- badge

    private static void badge(final GuiGraphics graphics, final Pinceau p, final Font font, final Mise mise, final String touche, final int compte,
      final double age, final double partant)
    {
        final double opacite;
        final double s;
        if (partant < 1)
        {
            opacite = partant;
            s = 1 + 0.3 * (1 - partant);
        }
        else
        {
            opacite = Mth.clamp(age / 0.2, 0, 1);
            s = age >= 0.45 ? 1 : 0.4 + 0.6 * Anim.POP.at(Math.max(0, age) / 0.45);
        }
        if (opacite <= 0.02)
        {
            return;
        }
        // Gold pulse while points wait (period 2.4 s, from 0.5 s after it popped)
        double pouls = 0;
        if (partant >= 1 && age > 0.5)
        {
            final double phase = (age - 0.5) % 2.4 / 2.4;
            pouls = phase < 0.35 ? Anim.EASE_IN_OUT.at(phase / 0.35) : phase < 0.7 ? 1 - Anim.EASE_IN_OUT.at((phase - 0.35) / 0.35) : 0;
        }
        final Boite b = mise.badge();
        graphics.pose().pushPose();
        graphics.pose().translate(b.x() + b.w() / 2, b.y() + b.h() / 2, 0);
        graphics.pose().scale((float) s, (float) s, 1);
        graphics.pose().translate(-b.w() / 2, -b.h() / 2, 0);
        if (pouls > 0)
        {
            p.debut(true);
            for (int i = 1; i <= 3; i++)
            {
                p.cadre(-i, -i, b.w() + 2 * i, b.h() + 2 * i, rgba(GOLD, 0.67 * pouls * opacite * (4 - i) / 4));
            }
            p.fin();
        }
        p.debut(false);
        p.plaqueCuir(0, 0, b.w(), b.h(), opacite, pouls);
        p.fin();
        icone(graphics, ARBRE_16, 3, 3, 16, opacite);
        toucheParchemin(graphics, p, font, 21, 6, Mise.largeurTouche(font::width, touche), touche, opacite);

        // Red counter on the top-left corner
        final String n = Integer.toString(compte);
        final Boite pastille = mise.pastille();
        final double px = pastille.x() - b.x();
        final double py = pastille.y() - b.y();
        p.debut(false);
        p.rect(px + 1, py - 1, pastille.w() - 2, pastille.h() + 2, rgba(0x000000, opacite));
        p.rect(px, py, pastille.w(), pastille.h(), rgba(0x000000, opacite));
        p.rect(px + 1, py, pastille.w() - 2, pastille.h(), rgba(0xC0281E, opacite));
        p.rect(px, py + 1, pastille.w(), pastille.h() - 2, rgba(0xC0281E, opacite));
        p.fin();
        texte(graphics, font, n, px + Math.floor((pastille.w() - font.width(n) + 1) / 2), py + 1, 0xFFFFFF, opacite, false);
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------- small pieces

    /** Parchment keycap of the mock-up: light gradient, brown lip, ink letter. */
    private static void toucheParchemin(final GuiGraphics graphics, final Pinceau p, final Font font, final double x, final double y, final int w, final String touche,
      final double opacite)
    {
        p.debut(false);
        p.rect(x + 1, y + Mise.HAUT_TOUCHE - 1, w - 2, 1, rgba(0x6B4B22, opacite));
        p.degrade(x + 1, y, w - 2, Mise.HAUT_TOUCHE - 1, rgba(0xF6EAD0, opacite), rgba(0xCDB183, opacite));
        p.degrade(x, y + 1, w, Mise.HAUT_TOUCHE - 3, rgba(0xF6EAD0, opacite), rgba(0xCDB183, opacite));
        p.fin();
        texte(graphics, font, touche, x + Math.floor((w - font.width(touche) + 1) / 2.0), y + 1, INK, opacite, false);
    }

    private static void icone(final GuiGraphics graphics, final ResourceLocation texture, final int x, final double y, final int taille, final double opacite)
    {
        final int texSize = texture == ARBRE_16 ? 16 : 9;
        graphics.pose().pushPose();
        graphics.pose().translate(0, y - Math.floor(y), 0);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, (float) opacite);
        graphics.blit(texture, x, (int) Math.floor(y), taille, taille, 0, 0, texSize, texSize, texSize, texSize);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }

    private static void texte(final GuiGraphics graphics, final Font font, final String s, final double x, final double y, final int rgb, final double opacite,
      final boolean ombre)
    {
        final int a = alpha(opacite);
        if (a >= 4)
        {
            graphics.drawString(font, s, (float) x, (float) y, a << 24 | rgb & 0xFFFFFF, ombre);
        }
    }

    /** Big gold figures: dark outline, deep drop shadow, then the gold. */
    private static void texteGrand(final GuiGraphics graphics, final Font font, final String s, final double x, final double y, final double echelle, final int rgb,
      final double opacite)
    {
        final int a = alpha(opacite);
        if (a < 4)
        {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale((float) echelle, (float) echelle, 1);
        final float o = (float) (1 / echelle);
        graphics.drawString(font, s, 0, (float) (1.5 / echelle), a << 24 | 0x2B1500, false);
        graphics.drawString(font, s, -o, 0, a << 24 | 0x5A3407, false);
        graphics.drawString(font, s, o, 0, a << 24 | 0x5A3407, false);
        graphics.drawString(font, s, 0, -o, a << 24 | 0x5A3407, false);
        graphics.drawString(font, s, 0, o, a << 24 | 0x5A3407, false);
        graphics.drawString(font, s, 0, 0, a << 24 | rgb & 0xFFFFFF, false);
        graphics.pose().popPose();
    }

    private static int alpha(final double opacite)
    {
        return (int) Math.round(Mth.clamp(opacite, 0, 1) * 255);
    }

    static int rgba(final int rgb, final double opacite)
    {
        return alpha(opacite) << 24 | rgb & 0xFFFFFF;
    }

    private static int melange(final int a, final int b, final double u)
    {
        final double v = Mth.clamp(u, 0, 1);
        final int r = (int) Math.round(Mth.lerp(v, a >> 16 & 0xFF, b >> 16 & 0xFF));
        final int g = (int) Math.round(Mth.lerp(v, a >> 8 & 0xFF, b >> 8 & 0xFF));
        final int bl = (int) Math.round(Mth.lerp(v, a & 0xFF, b & 0xFF));
        return r << 16 | g << 8 | bl;
    }

    /** The player's Skill Tree key (Puffish), looked up by name so a rebind follows. */
    static String touche()
    {
        if (!toucheCherchee)
        {
            toucheCherchee = true;
            for (final KeyMapping mapping : Minecraft.getInstance().options.keyMappings)
            {
                if (TOUCHE_ARBRE.equals(mapping.getName()))
                {
                    toucheArbre = mapping;
                    break;
                }
            }
        }
        final KeyMapping k = toucheArbre;
        if (k == null)
        {
            return "K";
        }
        if (k.isUnbound())
        {
            return "-";
        }
        final String nom = k.getTranslatedKeyMessage().getString();
        return nom.length() > 6 ? nom.substring(0, 6) : nom;
    }

    // ---------------------------------------------------------------- texts (pure)

    /** « Compétences de classe » for the two Skill Tree categories, the id's path for any other. */
    private static final String PERSONNAGE = "Ton personnage";

    static String nomArbre(final ResourceLocation categorie)
    {
        return switch (categorie.getPath())
        {
            case "class_skills" -> "Compétences de classe";
            case "weapon_skills" -> "Compétences d'arme";
            default -> categorie.getPath();
        };
    }

    static String nomCourt(final ResourceLocation categorie)
    {
        return switch (categorie.getPath())
        {
            case "class_skills" -> "classe";
            case "weapon_skills" -> "arme";
            default -> categorie.getPath();
        };
    }

    /** The categories in a stable order (class before weapon). */
    static List<MonteeNiveauPayload.Montee> triees(final List<MonteeNiveauPayload.Montee> montees)
    {
        final List<MonteeNiveauPayload.Montee> out = new ArrayList<>(montees);
        out.sort(Comparator.comparing(m -> m.categorie().toString()));
        return out;
    }

    /**
     * Under the rule: the tree's name alone when one tree went up (the mock-up), one line per tree with its level when
     * several did.
     */
    public static List<String> lignesBanniere(final List<MonteeNiveauPayload.Montee> montees)
    {
        final List<MonteeNiveauPayload.Montee> t = triees(montees);
        if (t.size() == 1)
        {
            return List.of(PERSONNAGE + " : " + nomArbre(t.get(0).categorie()).toLowerCase(java.util.Locale.ROOT));
        }
        // These are the player's own trees, fed by the colony's XP: unsaid, « Niv. 2 » read as the colony's level
        final List<String> out = new ArrayList<>(List.of(PERSONNAGE));
        for (final MonteeNiveauPayload.Montee m : t)
        {
            out.add(nomArbre(m.categorie()) + " — Niv. " + m.apres());
        }
        return out;
    }

    /** The single chat line: « ✦ Niveau 7 (classe) — 1 point de compétence à dépenser : touche [K] ». */
    public static Component ligneChat(final List<MonteeNiveauPayload.Montee> montees, final int nonDepenses, final String touche)
    {
        final List<MonteeNiveauPayload.Montee> t = triees(montees);
        final MutableComponent ligne = Component.empty();
        if (t.size() == 1)
        {
            ligne.append(Component.literal("✦ Niveau " + t.get(0).apres()).withStyle(s -> s.withColor(TextColor.fromRgb(0xFFD34D))));
            ligne.append(" ");
            ligne.append(Component.literal("(" + nomCourt(t.get(0).categorie()) + ")").withStyle(s -> s.withColor(TextColor.fromRgb(0xFFF17A))));
        }
        else
        {
            final StringBuilder sb = new StringBuilder("✦ ");
            for (int i = 0; i < t.size(); i++)
            {
                final String nom = nomCourt(t.get(i).categorie());
                sb.append(i == 0 ? Character.toUpperCase(nom.charAt(0)) + nom.substring(1) : nom).append(" niv. ").append(t.get(i).apres());
                if (i + 1 < t.size())
                {
                    sb.append(", ");
                }
            }
            ligne.append(Component.literal(sb.toString()).withStyle(s -> s.withColor(TextColor.fromRgb(0xFFD34D))));
        }
        if (nonDepenses > 0)
        {
            ligne.append(" — " + nonDepenses + (nonDepenses > 1 ? " points" : " point") + " de compétence à dépenser : touche ");
            ligne.append(Component.literal("[" + touche + "]").withStyle(s -> s.withColor(TextColor.fromRgb(0x8FE0FF))));
        }
        return ligne;
    }

    // ---------------------------------------------------------------- layout (pure: tested by MonteeNiveauLayoutTest)

    /** A box in GUI units. */
    public record Boite(double x, double y, double w, double h)
    {
        public double droite()
        {
            return x + w;
        }

        public double bas()
        {
            return y + h;
        }

        public boolean coupe(final Boite o)
        {
            return x < o.droite() && o.x < droite() && y < o.bas() && o.y < bas();
        }

        public boolean dans(final double largeur, final double hauteur)
        {
            return x >= 0 && y >= 0 && droite() <= largeur && bas() <= hauteur;
        }
    }

    /**
     * Where each piece goes on a {@code w}×{@code h} GUI screen, from the text widths alone, so a test can check every
     * screen size with a worst-case font.
     *
     * @param barre    the tree's bar over the status rows
     * @param banniere the banner as drawn (scaled down to the screen if it would not fit)
     * @param plaque   the reward plate at rest
     * @param badge    the badge beside the hotbar (past the off-hand slot when that is on the right)
     * @param pastille the red counter on the badge's corner
     */
    public record Mise(Boite barre, Boite banniere, double banniereL, double banniereH, double echelleBanniere, Boite plaque, double plaqueL,
                       double echellePlaque, Boite badge, Boite pastille)
    {
        public static final String KICKER = "NIVEAU SUPÉRIEUR";
        public static final String ARBRE = "Arbre de compétences";
        static final int ESPACE_KICKER = 3;
        static final double ECHELLE_NOMBRE = 4;
        static final double ECHELLE_NIV = 2;
        static final int Y_KICKER = 0;
        static final int Y_NOMBRE = 11;
        /** A figure's glyph is 7 px tall, plus the shadow. */
        static final int HAUT_NOMBRE = 30;
        static final int Y_FILET = Y_NOMBRE + HAUT_NOMBRE + 2;
        static final int Y_LIGNES = Y_FILET + 5 + 3;
        static final int PAS_LIGNE = 10;
        static final int LARGEUR_FILET = 120;
        static final int HAUT_PLAQUE = 16;
        static final int HAUT_TOUCHE = 10;
        static final int HAUT_BARRE = 9;
        static final int HAUT_BADGE = 22;
        /** Half the hotbar, and the off-hand slot when it is drawn on the right. */
        static final int DEMI_HOTBAR = 91;
        static final int MAIN_SECONDE = 29;
        static final int MARGE = 4;

        public static Mise calculer(final int w, final int h, final int hautStatut, final boolean mainSecondeADroite, final ToIntFunction<String> largeur,
          final int avant, final int apres, final List<String> lignes, final int gain, final String touche, final int compteBadge)
        {
            // Banner
            final double nombreL = largeur.applyAsInt("Niv.") * ECHELLE_NIV + 2 + largeur.applyAsInt(Integer.toString(apres)) * ECHELLE_NOMBRE;
            double bw = Math.max(LARGEUR_FILET, Math.max(largeurKicker(largeur), nombreL));
            for (final String l : lignes)
            {
                bw = Math.max(bw, largeur.applyAsInt(l));
            }
            final double bh = Y_LIGNES + PAS_LIGNE * Math.max(1, lignes.size()) - 2;
            final double sb = Math.min(1, (w - 2.0 * MARGE) / bw);
            final double cy = Math.round(h * 0.4);
            final Boite banniere = new Boite(Math.floor(w / 2.0 - bw * sb / 2), Math.floor(cy - bh * sb / 2), bw * sb, bh * sb);

            // Plate
            final double pw = 4 + 9 + 2 + largeur.applyAsInt(texteGain(gain)) + 4 + 1 + 4 + largeurTouche(largeur, touche) + 3 + largeur.applyAsInt(ARBRE) + 6;
            final double sp = Math.min(1, (w - 2.0 * MARGE) / pw);
            final double py = Math.max(cy + 40, banniere.bas() + 4);
            final Boite plaque = new Boite(Math.floor(w / 2.0 - pw * sp / 2), Math.ceil(py), pw * sp, HAUT_PLAQUE * sp);

            // Bar over the status rows
            final double barreL = 9 + 2 + largeurNiv(largeur, avant, apres) + 2 + 66;
            final Boite barre = new Boite(Math.floor(w / 2.0 - barreL / 2), hautStatut - 3 - HAUT_BARRE, barreL, HAUT_BARRE);

            // Badge right of the hotbar
            final double badgeL = 3 + 16 + 2 + largeurTouche(largeur, touche) + 3;
            final double bx = Math.floor(w / 2.0) + DEMI_HOTBAR + 6 + (mainSecondeADroite ? MAIN_SECONDE : 0);
            final Boite badge = new Boite(bx, h - HAUT_BADGE, badgeL, HAUT_BADGE);
            final double pastL = Math.max(9, largeur.applyAsInt(Integer.toString(compteBadge)) + 4);
            final Boite pastille = new Boite(bx - 3, h - HAUT_BADGE - 3, pastL, 9);
            return new Mise(barre, banniere, bw, bh, sb, plaque, pw, sp, badge, pastille);
        }

        static int largeurKicker(final ToIntFunction<String> largeur)
        {
            int l = 0;
            for (int i = 0; i < KICKER.length(); i++)
            {
                l += largeur.applyAsInt(String.valueOf(KICKER.charAt(i)));
            }
            return l + ESPACE_KICKER * (KICKER.length() - 1);
        }

        static int largeurNiv(final ToIntFunction<String> largeur, final int avant, final int apres)
        {
            return Math.max(largeur.applyAsInt("Niv. " + avant), largeur.applyAsInt("Niv. " + apres));
        }

        static int largeurTouche(final ToIntFunction<String> largeur, final String touche)
        {
            return Math.max(10, largeur.applyAsInt(touche) + 4);
        }

        public static String texteGain(final int gain)
        {
            return gain > 1 ? "+" + gain + " points de compétence" : "+1 point de compétence";
        }
    }

    // ---------------------------------------------------------------- timing

    /** CSS timing functions and keyframes, as the mock-up's animations use them. */
    static final class Anim
    {
        static final Bezier EASE = new Bezier(0.25, 0.1, 0.25, 1);
        static final Bezier EASE_OUT = new Bezier(0, 0, 0.58, 1);
        static final Bezier EASE_IN_OUT = new Bezier(0.42, 0, 0.58, 1);
        static final Bezier FILL = new Bezier(0.4, 0, 0.6, 1);
        static final Bezier PILIER = new Bezier(0.2, 0.8, 0.3, 1);
        static final Bezier FRAPPE = new Bezier(0.2, 1.5, 0.35, 1);
        static final Bezier FRAPPE_OPACITE = FRAPPE;
        static final Bezier FILET = new Bezier(0.3, 0.9, 0.3, 1);
        static final Bezier POP = new Bezier(0.2, 1.6, 0.4, 1);

        private Anim()
        {
        }

        /**
         * A property's value at time {@code t} of an animation starting at {@code start} and lasting {@code duration},
         * from keyframes (offset, value, offset, value…), the timing function applied within each interval; held at
         * the first value before and the last after ({@code both}).
         */
        static double kf(final double t, final double start, final double duration, final Bezier timing, final double... kf)
        {
            final double u = (t - start) / duration;
            if (u <= kf[0])
            {
                return kf[1];
            }
            for (int i = 0; i + 3 < kf.length; i += 2)
            {
                if (u <= kf[i + 2])
                {
                    final double local = (u - kf[i]) / (kf[i + 2] - kf[i]);
                    return Mth.lerp(timing.at(local), kf[i + 1], kf[i + 3]);
                }
            }
            return kf[kf.length - 1];
        }
    }

    record Bezier(double x1, double y1, double x2, double y2)
    {
        double at(final double p)
        {
            if (p <= 0)
            {
                return 0;
            }
            if (p >= 1)
            {
                return 1;
            }
            double lo = 0;
            double hi = 1;
            double u = p;
            for (int i = 0; i < 30; i++)
            {
                u = (lo + hi) / 2;
                final double x = curve(u, x1, x2);
                if (x < p)
                {
                    lo = u;
                }
                else
                {
                    hi = u;
                }
            }
            return curve(u, y1, y2);
        }

        private static double curve(final double u, final double a, final double b)
        {
            final double v = 1 - u;
            return 3 * v * v * u * a + 3 * v * u * u * b + u * u * u;
        }
    }

    // ---------------------------------------------------------------- sparks (same generator as the mock-up)

    static final class Etincelles
    {
        private record Etincelle(boolean gerbe, double t0, double x, double y, double vx, double vy, double vie, double taille, double wob)
        {
        }

        private static final List<Etincelle> LISTE = creer();

        private Etincelles()
        {
        }

        /** The mock-up's {@code rng(7)}: Park–Miller, same draws in the same order. */
        private static List<Etincelle> creer()
        {
            final long[] seed = {7};
            final java.util.function.DoubleSupplier r = () -> {
                seed[0] = seed[0] * 16807 % 2147483647L;
                return seed[0] / 2147483647.0;
            };
            final List<Etincelle> out = new ArrayList<>();
            // Positions are fractions of the screen or GUI units (the mock-up's pixels over its GUI scale)
            for (int i = 0; i < 90; i++)
            {
                final double ang = r.getAsDouble() * Math.PI * 2;
                final double sp = 140 + r.getAsDouble() * 320;
                final double vie = 0.7 + r.getAsDouble() * 0.8;
                final double taille = (1 + r.getAsDouble() * 2.5) * 2 / 3;
                out.add(new Etincelle(true, 0.72, 0.5, 0.4, Math.cos(ang) * sp * 2 / 3, (Math.sin(ang) * sp - 60) * 2 / 3, vie, taille, 0));
            }
            for (int i = 0; i < 70; i++)
            {
                final double t0 = 0.75 + r.getAsDouble() * 2.6;
                final double x = 0.5 + (r.getAsDouble() - 0.5) * 0.35;
                final double vx = (r.getAsDouble() - 0.5) * 40 / 3;
                final double vy = -(140 + r.getAsDouble() * 240) / 3;
                final double vie = 2 + r.getAsDouble() * 1.8;
                final double taille = (1.5 + r.getAsDouble() * 2) * 2 / 3;
                final double wob = r.getAsDouble() * 6;
                out.add(new Etincelle(false, t0, x, 1, vx, vy, vie, taille, wob));
            }
            return out;
        }

        static void dessiner(final Pinceau p, final int w, final int h, final double t)
        {
            for (final Etincelle e : LISTE)
            {
                final double u = t - e.t0();
                if (u < 0 || u > e.vie())
                {
                    continue;
                }
                final double k = u / e.vie();
                final double x;
                final double y;
                if (e.gerbe())
                {
                    final double d = (1 - Math.exp(-2.2 * u)) / 2.2;
                    x = e.x() * w + e.vx() * d;
                    y = e.y() * h + e.vy() * d + 40 * u * u;
                }
                else
                {
                    x = e.x() * w + e.vx() * u + Math.sin(u * 3 + e.wob()) * 16 / 3;
                    y = h + 3 + e.vy() * u;
                }
                final double a = (1 - k) * (k < 0.1 ? k * 10 : 1);
                final double s = e.taille() * (1 - k * 0.5);
                final int g = (int) (200 + 40 * (1 - k));
                final int b = (int) (110 * (1 - k));
                p.rect(x - s, y - s, s * 2, s * 2, rgba(0xFF0000 | g << 8 | b, a));
                p.rect(x - s * 2, y - s * 2, s * 4, s * 4, rgba(0xFFF0C8, a * 0.25));
            }
        }
    }

    // ---------------------------------------------------------------- immediate position-colour drawing

    /**
     * Triangles straight to the GPU, under the current pose, with per-vertex colours (gradients, radial rings) and,
     * when asked, additive blending (the mock-up's {@code lighter} and {@code screen}). No depth test: painter's order,
     * like the rest of the HUD.
     */
    static final class Pinceau
    {
        private final GuiGraphics graphics;
        @Nullable
        private BufferBuilder bb;
        private Matrix4f m = new Matrix4f();
        private boolean additif;

        Pinceau(final GuiGraphics graphics)
        {
            this.graphics = graphics;
        }

        void debut(final boolean additive)
        {
            graphics.flush();
            bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            m = new Matrix4f(graphics.pose().last().pose());
            additif = additive;
        }

        void fin()
        {
            final BufferBuilder b = bb;
            bb = null;
            if (b == null)
            {
                return;
            }
            final MeshData mesh = b.build();
            if (mesh == null)
            {
                return;
            }
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.enableBlend();
            if (additif)
            {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            }
            else
            {
                RenderSystem.defaultBlendFunc();
            }
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            BufferUploader.drawWithShader(mesh);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }

        private void v(final double x, final double y, final int c)
        {
            bb.addVertex(m, (float) x, (float) y, 0).setColor(c);
        }

        void tri(final double ax, final double ay, final int ca, final double bx, final double by, final int cb, final double cx, final double cy, final int cc)
        {
            if ((ca | cb | cc) >>> 24 == 0)
            {
                return;
            }
            v(ax, ay, ca);
            v(bx, by, cb);
            v(cx, cy, cc);
        }

        void quad(final double ax, final double ay, final int ca, final double bx, final double by, final int cb, final double cx, final double cy, final int cc,
          final double dx, final double dy, final int cd)
        {
            tri(ax, ay, ca, bx, by, cb, cx, cy, cc);
            tri(ax, ay, ca, cx, cy, cc, dx, dy, cd);
        }

        void rect(final double x, final double y, final double w, final double h, final int c)
        {
            if (w > 0 && h > 0)
            {
                quad(x, y, c, x + w, y, c, x + w, y + h, c, x, y + h, c);
            }
        }

        void degrade(final double x, final double y, final double w, final double h, final int haut, final int bas)
        {
            if (w > 0 && h > 0)
            {
                quad(x, y, haut, x + w, y, haut, x + w, y + h, bas, x, y + h, bas);
            }
        }

        /** A horizontal gradient from x0 to x1, clipped to [clip0, clip1] (colours interpolated at the cut). */
        void bandeH(final double x0, final double x1, final double y, final double h, final int c0, final int c1, final double clip0, final double clip1)
        {
            final double a = Math.max(x0, clip0);
            final double b = Math.min(x1, clip1);
            if (b <= a || x1 <= x0)
            {
                return;
            }
            final int ca = lerpCouleur(c0, c1, (a - x0) / (x1 - x0));
            final int cb = lerpCouleur(c0, c1, (b - x0) / (x1 - x0));
            quad(a, y, ca, b, y, cb, b, y + h, cb, a, y + h, ca);
        }

        /** A 1-unit outline. */
        void cadre(final double x, final double y, final double w, final double h, final int c)
        {
            rect(x, y, w, 1, c);
            rect(x, y + h - 1, w, 1, c);
            rect(x, y + 1, 1, h - 2, c);
            rect(x + w - 1, y + 1, 1, h - 2, c);
        }

        /**
         * The band between two ellipses around (cx, cy), from angle a0 to a1, inner colour to outer colour: radial
         * gradients are built from these.
         */
        void anneau(final double cx, final double cy, final double rx0, final double ry0, final int c0, final double rx1, final double ry1, final int c1,
          final double a0, final double a1, final int segments)
        {
            for (int i = 0; i < segments; i++)
            {
                final double u0 = a0 + (a1 - a0) * i / segments;
                final double u1 = a0 + (a1 - a0) * (i + 1) / segments;
                final double c0x = Math.cos(u0);
                final double s0 = Math.sin(u0);
                final double c1x = Math.cos(u1);
                final double s1 = Math.sin(u1);
                quad(cx + c0x * rx0, cy + s0 * ry0, c0, cx + c1x * rx0, cy + s1 * ry0, c0, cx + c1x * rx1, cy + s1 * ry1, c1, cx + c0x * rx1, cy + s0 * ry1, c1);
            }
        }

        /** Leather plate of the mock-up: black outline, bronze inner line (gold while pulsing), dark leather gradient. */
        void plaqueCuir(final double x, final double y, final double w, final double h, final double opacite, final double pouls)
        {
            final int noir = rgba(0x000000, opacite);
            rect(x + 1, y, w - 2, h, noir);
            rect(x, y + 1, w, h - 2, noir);
            final int lisere = rgba(lerpCouleur(0xFF000000 | TRIM, 0xFF000000 | 0xFFD979, pouls), opacite);
            rect(x + 1, y + 1, w - 2, h - 2, lisere);
            degrade(x + 2, y + 2, w - 4, h - 4, rgba(LEATHER, opacite), rgba(LEATHER_DK, opacite));
        }

        static int lerpCouleur(final int a, final int b, final double u)
        {
            final double v = Mth.clamp(u, 0, 1);
            int out = 0;
            for (int shift = 0; shift <= 24; shift += 8)
            {
                final int ca = a >>> shift & 0xFF;
                final int cb = b >>> shift & 0xFF;
                out |= (int) Math.round(Mth.lerp(v, ca, cb)) << shift;
            }
            return out;
        }
    }
}
