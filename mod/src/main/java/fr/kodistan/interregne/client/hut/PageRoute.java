package fr.kodistan.interregne.client.hut;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * The Relais' Empire tab while the imperial road is being built, then « Route ouverte ! » once: the road appears block by
 * block on a still picture, by the server's count. Drawn from the validated mockup (relais-code.html): the scene keeps its
 * coordinates, 716 x 300, and is scaled to the column.
 */
public final class PageRoute
{
    /** Tutorial target: « Envoyer une caravane » of the « Route ouverte ! » page, which leads to the counter. */
    public static final String ANCHOR_OUVERTE = Anchors.PREFIX_RELAIS + "ouverte";

    private static final ResourceLocation SOL = texture("sol");
    private static final ResourceLocation ROUTE = texture("route");
    private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/alex.png");
    private static final ResourceLocation PELLE = ResourceLocation.withDefaultNamespace("textures/item/iron_shovel.png");
    private static final ResourceLocation PIOCHE = ResourceLocation.withDefaultNamespace("textures/item/iron_pickaxe.png");

    /** The scene's size in the mockup's pixels. */
    private static final int L = 716;
    private static final int H = 300;
    /** Under the scene: counter, bar and time, or the title and its button. */
    private static final int BAS = 54;
    private static final int LARGEUR_MIN = 120;

    /** How long the last blocks take to fall once the server says the road is open. */
    private static final long RATTRAPAGE_MS = 600;
    private static final double LUMIERE = 1.1;
    static final int CONFETTIS = 150;
    private static final int PAS = 60;
    private static final int[] COULEURS = {0xF2B430, 0xC8322B, 0x3A96FF, 0x7FCF4A, 0xFFF3CF};

    // --- State of the window ---

    private static final Avancee AVANCEE = new Avancee();
    /** The town and destination {@link #AVANCEE} counts for. */
    private static String chantier = "";
    /** When « Route ouverte ! » starts, 0 while it is not up. */
    private static long finA;
    private static double partAvantFin;
    private static boolean fanfare;
    private static String vue = "";
    private static long coup;

    /** UiShot: a frozen moment, {@code fin} seconds after the opening, negative while the road is being built. */
    private record Apercu(double fin)
    {
    }

    @Nullable
    private static Apercu attente;
    @Nullable
    private static Apercu apercu;

    private PageRoute()
    {
    }

    private static ResourceLocation texture(final String nom)
    {
        return ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/relais/" + nom + ".png");
    }

    /**
     * Under which name a player has seen « Route ouverte ! » for a town. The server only takes {@code [a-z0-9_.:-]{1,64}} and
     * drops the rest without a word; the centre tells a town from the one founded again later under the same number.
     */
    public static String vuId(final int ville, final BlockPos centre)
    {
        return "relais.ouverte." + ville + "." + centre.getX() + "_" + centre.getY() + "_" + centre.getZ();
    }

    /**
     * The blocks laid, between two answers of the server: it slides to the last count received, never past it, never back.
     */
    static final class Avancee
    {
        private static final long PERIODE_MIN = 250;
        private static final long PERIODE_MAX = 1_500;

        private int total;
        private double depart;
        private double vise;
        private int secondes;
        private long recuA;
        private long periode = PERIODE_MIN;

        void oublier()
        {
            total = 0;
            depart = 0;
            vise = 0;
        }

        void recu(final int poses, final int longueur, final int restantes, final long maintenant)
        {
            if (longueur <= 0)
            {
                oublier();
                return;
            }
            final int borne = Math.clamp(poses, 0, longueur);
            if (longueur != total)
            {
                total = longueur;
                depart = borne;
                vise = borne;
                secondes = restantes;
            }
            else
            {
                depart = blocs(maintenant);
                vise = Math.max(depart, borne);
                periode = Math.clamp(maintenant - recuA, PERIODE_MIN, PERIODE_MAX);
                secondes = Math.min(secondes, restantes);
            }
            recuA = maintenant;
        }

        int total()
        {
            return total;
        }

        double blocs(final long maintenant)
        {
            return depart + (vise - depart) * Math.clamp((maintenant - recuA) / (double) periode, 0.0, 1.0);
        }

        double part(final long maintenant)
        {
            return total <= 0 ? 0 : blocs(maintenant) / total;
        }

        int secondes()
        {
            return Math.max(1, secondes);
        }
    }

    // --- What the Relais tells the page ---

    /** The server's word on the road the tab shows. */
    static void recu(final int ville, final RelaisStatePayload.Dock dock, final long maintenant)
    {
        final String cle = ville + "|" + dock.pos();
        if (dock.state() == RelaisStatePayload.Dock.BUILDING)
        {
            if (!cle.equals(chantier))
            {
                AVANCEE.oublier();
                chantier = cle;
            }
            finA = 0;
            AVANCEE.recu(dock.poses(), dock.total(), dock.secondesRestantes(), maintenant);
        }
        else if (dock.state() != RelaisStatePayload.Dock.OPEN && cle.equals(chantier))
        {
            chantier = "";
            AVANCEE.oublier();
        }
        if (dock.state() != RelaisStatePayload.Dock.OPEN)
        {
            // « Route ouverte ! » shown on the state of another world or an earlier town: not seen for this road
            vue = "";
            finA = 0;
        }
    }

    /**
     * Whether « Route ouverte ! » comes before the counter: once per player and per town.
     */
    static boolean ouverteAMontrer(final int ville, final BlockPos centre, final RelaisStatePayload.Dock dock, final boolean live)
    {
        if (!live)
        {
            return apercu != null && apercu.fin >= 0;
        }
        // Without the tutorial's state nobody knows whether it was seen: only for who just watched the works
        return !ClientTutorial.vu(vuId(ville, centre)) && (ClientTutorial.state() != null || (ville + "|" + dock.pos()).equals(chantier));
    }

    /**
     * UiShot: the next fake state shows the page frozen, {@code fin} seconds after the road opened (negative: still building).
     */
    public static void preview(final double fin)
    {
        attente = new Apercu(fin);
    }

    /** A fake state comes in: it takes the moment asked by {@link #preview}, or none. */
    static void previewRecu()
    {
        apercu = attente;
        attente = null;
        oublier();
    }

    static void live()
    {
        apercu = null;
        attente = null;
        oublier();
    }

    private static void oublier()
    {
        chantier = "";
        AVANCEE.oublier();
        finA = 0;
        vue = "";
    }

    /** The window closes or leaves the tab: the page, once it was up, is seen. */
    static void fermee()
    {
        if (!vue.isEmpty())
        {
            ClientTutorial.marquerVu(vue);
        }
        vue = "";
        finA = 0;
    }

    // --- The two pages ---

    /** Where everything goes, for the room there is: the mockup's places at 1280 x 720, scale 3. */
    private record Cadre(int x, int scene, int largeur, int hauteur, float k)
    {
        static Cadre de(final int x, final int y, final int width, final int visible)
        {
            final int place = Math.max(0, visible - BAS - 6);
            final int largeur = Math.min(width - 2, Math.max(LARGEUR_MIN, (place - 14) * L / H));
            final int hauteur = Math.round(largeur * H / (float) L);
            return new Cadre(x + (width - largeur) / 2, y + Math.clamp(place - hauteur, 14, 25), largeur, hauteur, largeur / (float) L);
        }

        int bas()
        {
            return scene + hauteur;
        }

        int milieu()
        {
            return x + largeur / 2;
        }
    }

    private static Cadre cadre(final BodyKit kit, final GuiGraphics graphics, final RelaisStatePayload.Dock dock, final int x, final int y, final int width, final int pris)
    {
        if (dock.porteSud())
        {
            Ui.label(graphics, kit.font(), kit.fit("PORTE SUD DE LA CITÉ IMPÉRIALE", width), x, y);
        }
        return Cadre.de(x, y, width, kit.visible() - pris);
    }

    /**
     * The road being built; without a count while its way is still studied.
     *
     * @param pris height already taken above {@code y} on the page
     */
    static int chantier(final BodyKit kit, final GuiGraphics graphics, final RelaisStatePayload.Dock dock, final int x, final int y, final int width, final int pris)
    {
        final long now = Util.getMillis();
        final Cadre c = cadre(kit, graphics, dock, x, y, width, pris);
        final double t = apercu != null ? 1.2 : now / 1000.0;
        scene(graphics, c, AVANCEE.part(now), t, true, -1);
        if (apercu == null)
        {
            coups(t);
        }
        if (AVANCEE.total() > 0)
        {
            compteur(kit.font(), graphics, c, AVANCEE.blocs(now));
        }
        else
        {
            // Where the counter comes, its bar empty: nothing moves when the first count arrives
            centre(graphics, kit.font(), Component.literal("Étude du tracé…"), c.milieu(), c.bas() + 8, 5 / 3F, Palette.INK);
            final int by = c.bas() + 27;
            graphics.fill(c.x, by, c.x + c.largeur, by + 7, Palette.EDGE);
            graphics.fill(c.x + 1, by + 1, c.x + c.largeur - 1, by + 6, Palette.RULE);
        }
        return c.bas() + BAS;
    }

    /**
     * « Route ouverte ! »: the light runs along the road, confetti, and the button to the counter ({@code versComptoir}).
     */
    static int ouverte(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int ville, final BlockPos centre,
      final RelaisStatePayload.Dock dock, final int x, final int y, final int width, final int pris, final Runnable versComptoir)
    {
        final long now = Util.getMillis();
        final Font font = kit.font();
        final Cadre c = cadre(kit, graphics, dock, x, y, width, pris);
        if (apercu == null && finA == 0)
        {
            final boolean suivi = (ville + "|" + dock.pos()).equals(chantier);
            partAvantFin = suivi ? AVANCEE.part(now) : 1;
            finA = now + (suivi ? RATTRAPAGE_MS : 0);
            fanfare = false;
        }
        final double fin = apercu != null ? apercu.fin : (now - finA) / 1000.0;
        if (fin < 0)
        {
            final double part = partAvantFin + (1 - partAvantFin) * (1 + fin * 1000 / RATTRAPAGE_MS);
            scene(graphics, c, part, now / 1000.0, true, -1);
            if (AVANCEE.total() > 0)
            {
                compteur(font, graphics, c, part * AVANCEE.total());
            }
            return c.bas() + BAS;
        }
        if (apercu == null)
        {
            vue = vuId(ville, centre);
            if (!fanfare)
            {
                fanfare = true;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1));
            }
        }
        scene(graphics, c, 1, 0, false, fin);

        final Component titre = Component.literal("Route ouverte !").withStyle(ChatFormatting.BOLD);
        // It lands from above, never wider than the column that cuts it
        final float saut = Math.max(1, Math.min(1 + (float) Math.max(0, 0.6 * (1 - fin * 3)), width / (2F * font.width(titre) + 4)));
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(c.milieu(), c.bas() + 14, 0);
        pose.scale(saut, saut, 1);
        centre(graphics, font, titre, 0, -7, 2, Palette.INK);
        pose.popPose();

        final Component texte = Component.literal("Envoyer une caravane").withStyle(ChatFormatting.BOLD);
        final int bw = Math.min(width, Math.max(font.width(texte) + 16, c.largeur * 600 / L));
        final int bx = x + (width - bw) / 2;
        final int by = c.bas() + 34;
        final boolean over = Ui.inside(mouseX, mouseY, bx, by, bw, 18);
        Ui.plate(graphics, bx, by, bx + bw, by + 18, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        graphics.drawString(font, texte, bx + (bw - font.width(texte)) / 2, by + 5, Palette.WHITE, false);
        PlayDriver.seen("Envoyer une caravane", bx, by, bw, 18, true);
        kit.anchor(ANCHOR_OUVERTE, bx, by, bw, 18);
        kit.hit(bx, by, bw, 18, () -> {
            fermee();
            versComptoir.run();
        });
        confettis(graphics, c, fin);
        return c.bas() + BAS;
    }

    private static void compteur(final Font font, final GuiGraphics graphics, final Cadre c, final double blocs)
    {
        final int total = AVANCEE.total();
        centre(graphics, font, Component.literal((int) Math.floor(blocs + 1.0E-6) + " / " + total + " blocs"), c.milieu(), c.bas() + 8, 5 / 3F, Palette.INK);
        final int y = c.bas() + 27;
        final int plein = (int) Math.round((c.largeur - 2) * Math.clamp(blocs / total, 0.0, 1.0));
        graphics.fill(c.x, y, c.x + c.largeur, y + 7, Palette.EDGE);
        graphics.fill(c.x + 1, y + 1, c.x + c.largeur - 1, y + 6, Palette.RULE);
        graphics.fill(c.x + 1, y + 1, c.x + 1 + plein, y + 6, 0xFF3B8A1A);
        graphics.fill(c.x + 1, y + 1, c.x + 1 + plein, y + 2, 0xFF7FCF4A);
        centre(graphics, font, Component.literal("Encore " + AVANCEE.secondes() + " s"), c.milieu(), y + 14, 1, Palette.MUTED);
    }

    /** Text centred on {@code x}, its size rounded to whole screen pixels so that the letters stay even. */
    private static void centre(final GuiGraphics graphics, final Font font, final Component texte, final int x, final int y, final float taille, final int couleur)
    {
        final double gui = Minecraft.getInstance().getWindow().getGuiScale();
        final float s = (float) (Math.max(1, Math.round(taille * gui)) / gui);
        graphics.pose().pushPose();
        graphics.pose().translate(x - font.width(texte) * s / 2, y, 0);
        graphics.pose().scale(s, s, 1);
        graphics.drawString(font, texte, 0, 0, couleur, false);
        graphics.pose().popPose();
    }

    // --- The scene, in the mockup's pixels ---

    private static final double HORIZON = 347;
    private static final double KK = 0.5063;
    private static final double Z0 = 2.19;
    private static final double S = 716 / 1600.0;

    /** A spot of the ground on the picture: the same edges as the real blocks of the capture. */
    private static float[] proj(final double x, final double z)
    {
        final double y = HORIZON + 395 * Z0 / z;
        return new float[] {(float) ((800 + x * KK * (y - HORIZON)) * S), (float) ((y - 150) * S * 300 / (670 * S))};
    }

    private static double alea(final int n)
    {
        final double s = Math.sin(n * 127.1) * 43758.5;
        return s - Math.floor(s);
    }

    /** One block of the road: its corners on the picture (cut to it), x then y. */
    private record Bloc(double ordre, float[] coins)
    {
    }

    private static final List<Bloc> BLOCS = blocs();
    /** The part of the works done once each block is laid: a near block, big on the picture, takes longer than a far one, so that the last blocks still show. */
    private static final double[] PARTS = parts();

    private static double[] parts()
    {
        final double[] parts = new double[BLOCS.size()];
        double total = 0;
        for (int i = 0; i < parts.length; i++)
        {
            // Cut out of the picture, it takes no time
            total += BLOCS.get(i).coins.length < 6 ? 1.0E-9 : Math.pow(Math.max(1.2, Z0 + BLOCS.get(i).ordre), -0.8);
            parts[i] = total;
        }
        for (int i = 0; i < parts.length; i++)
        {
            parts[i] /= total;
        }
        return parts;
    }

    /** How many blocks of the picture are laid for this part of the works; never back, all of them at the end. */
    static double poses(final double part)
    {
        if (part >= 1)
        {
            return BLOCS.size();
        }
        int i = 0;
        while (PARTS[i] < part)
        {
            i++;
        }
        final double avant = i == 0 ? 0 : PARTS[i - 1];
        return i + Math.max(0, part - avant) / (PARTS[i] - avant);
    }

    private static List<Bloc> blocs()
    {
        final List<Bloc> out = new ArrayList<>();
        for (int k = -1; k < 8; k++)
        {
            for (int i = -6; i < 8; i++)
            {
                final double x = i - 0.5;
                final double z = Z0 + k;
                final double pres = Math.max(1.2, z);
                // Half a pixel wider than the block: no grass line between two of them
                final float[] a = proj(x, z + 1);
                final float[] b = proj(x + 1, z + 1);
                final float[] c = proj(x + 1, pres);
                final float[] d = proj(x, pres);
                final float[] quad = {a[0] - 0.6F, a[1] - 0.6F, b[0] + 0.6F, b[1] - 0.6F, c[0] + 0.6F, c[1] + 0.6F, d[0] - 0.6F, d[1] + 0.6F};
                out.add(new Bloc(k + alea(i * 7 + k * 31) * 0.9, couper(couper(couper(couper(quad, 0, 0, 1), 0, L, -1), 1, 0, 1), 1, H, -1)));
            }
        }
        out.sort(Comparator.comparingDouble(Bloc::ordre));
        return List.copyOf(out);
    }

    /** The part of a convex shape on one side of a line: {@code sens * (coordinate - limite) >= 0} on this axis. */
    private static float[] couper(final float[] forme, final int axe, final float limite, final int sens)
    {
        final List<Float> out = new ArrayList<>();
        final int n = forme.length / 2;
        for (int i = 0; i < n; i++)
        {
            final int j = (i + 1) % n;
            final float a = sens * (forme[2 * i + axe] - limite);
            final float b = sens * (forme[2 * j + axe] - limite);
            if (a >= 0)
            {
                out.add(forme[2 * i]);
                out.add(forme[2 * i + 1]);
            }
            if (a >= 0 != b >= 0)
            {
                final float t = a / (a - b);
                out.add(forme[2 * i] + (forme[2 * j] - forme[2 * i]) * t);
                out.add(forme[2 * i + 1] + (forme[2 * j + 1] - forme[2 * i + 1]) * t);
            }
        }
        final float[] rendu = new float[out.size()];
        for (int i = 0; i < rendu.length; i++)
        {
            rendu[i] = out.get(i);
        }
        return rendu;
    }

    /**
     * @param part     how much of the road is there, 0 to 1
     * @param t        seconds, for the workers
     * @param ouvriers the works are on
     * @param fin      seconds since the opening, for the light, or negative
     */
    private static void scene(final GuiGraphics graphics, final Cadre c, final double part, final double t, final boolean ouvriers, final double fin)
    {
        graphics.fill(c.x - 1, c.scene - 1, c.x + c.largeur + 1, c.bas() + 1, Palette.EDGE);
        graphics.enableScissor(c.x, c.scene, c.x + c.largeur, c.bas());
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(c.x, c.scene, 0);
        pose.scale(c.k, c.hauteur / (float) H, 1);
        RenderSystem.enableBlend();
        graphics.blit(SOL, 0, 0, L, H, 0, 0, 1074, 450, 1074, 450);
        final double poses = poses(part);
        route(graphics, poses);
        if (ouvriers)
        {
            final double z = Math.clamp(Z0 + BLOCS.get(Math.min(BLOCS.size() - 1, (int) poses)).ordre, 3.3, 7.6);
            final float[] a = ouvrier(graphics, STEVE, PELLE, -1.35, z + 0.25, t, 0, false);
            final float[] b = ouvrier(graphics, ALEX, PIOCHE, 1.5, z - 0.1, t, 1.7, true);
            poussiere(graphics, a, b);
        }
        if (fin >= 0 && fin < LUMIERE)
        {
            final double z = 1.6 + fin / LUMIERE * 8;
            final float[] o = proj(0, z);
            final float r = (float) (KK * 395 * Z0 / z * S * 4);
            disque(graphics, o[0], o[1], r, r, 0xF2FFF0AA, 0x00FFC83C);
        }
        pose.popPose();
        graphics.disableScissor();
    }

    /** The road's picture through the blocks laid; the last ones still falling, in a yellow flash. */
    private static void route(final GuiGraphics graphics, final double n)
    {
        graphics.flush();
        final Matrix4f m = graphics.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        final BufferBuilder image = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < BLOCS.size() && i < n; i++)
        {
            final float a = (float) Math.min(1, (n - i) / 3);
            final float[] p = BLOCS.get(i).coins;
            final float chute = (1 - a) * 18;
            for (int j = 2; j < p.length / 2; j++)
            {
                sommet(image, m, p, 0, chute, a);
                sommet(image, m, p, j - 1, chute, a);
                sommet(image, m, p, j, chute, a);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, ROUTE);
        dessiner(image);

        final BufferBuilder eclair = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = Math.max(0, (int) Math.floor(n - 3)); i < BLOCS.size() && i < n; i++)
        {
            final float a = (float) Math.min(1, (n - i) / 3);
            final float[] p = BLOCS.get(i).coins;
            final float chute = (1 - a) * 18;
            final int couleur = (int) ((1 - a) * 0.7F * 255) << 24 | 0xFFE9A8;
            for (int j = 2; j < p.length / 2; j++)
            {
                eclair.addVertex(m, p[0], p[1] - chute, 0).setColor(couleur);
                eclair.addVertex(m, p[2 * j - 2], p[2 * j - 1] - chute, 0).setColor(couleur);
                eclair.addVertex(m, p[2 * j], p[2 * j + 1] - chute, 0).setColor(couleur);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        dessiner(eclair);
        RenderSystem.enableCull();
    }

    private static void sommet(final BufferBuilder buffer, final Matrix4f m, final float[] p, final int j, final float chute, final float a)
    {
        buffer.addVertex(m, p[2 * j], p[2 * j + 1] - chute, 0).setUv(p[2 * j] / L, p[2 * j + 1] / H).setColor(1, 1, 1, a);
    }

    private static void dessiner(final BufferBuilder buffer)
    {
        final MeshData mesh = buffer.build();
        if (mesh != null)
        {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** An ellipse fading from its centre's colour to its edge's. */
    private static void disque(final GuiGraphics graphics, final float x, final float y, final float rx, final float ry, final int centre, final int bord)
    {
        graphics.flush();
        final Matrix4f m = graphics.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        final BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        final int n = 32;
        for (int i = 0; i < n; i++)
        {
            final double a = 2 * Math.PI * i / n;
            final double b = 2 * Math.PI * (i + 1) / n;
            buffer.addVertex(m, x, y, 0).setColor(centre);
            buffer.addVertex(m, x + (float) Math.cos(a) * rx, y + (float) Math.sin(a) * ry, 0).setColor(bord);
            buffer.addVertex(m, x + (float) Math.cos(b) * rx, y + (float) Math.sin(b) * ry, 0).setColor(bord);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        dessiner(buffer);
        RenderSystem.enableCull();
    }

    /** A worker from the front, his tool swinging, in his skin's pixels; returns where his feet are. */
    private static float[] ouvrier(final GuiGraphics graphics, final ResourceLocation peau, final ResourceLocation outil, final double x, final double z, final double t,
      final double decalage, final boolean miroir)
    {
        final float[] pieds = proj(x, z);
        final float u = (float) (KK * 395 * Z0 / z * S * 1.75 / 32);
        final float saut = (float) Math.abs(Math.sin(t * 5 + decalage)) * 0.8F;
        final float angle = (float) (0.5 + Math.max(0, Math.sin(t * 7 + decalage)) * 1.7);
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(pieds[0], pieds[1], 0);
        pose.scale(miroir ? -u : u, u, 1);
        disque(graphics, 0, 0, 7, 2, 0x590A1908, 0x590A1908);
        // A mirrored picture is wound the other way: culled otherwise
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        pose.translate(0, -saut * 0.4F, 0);
        peau(graphics, peau, -4, -12, 4, 12, 4, 20);
        peau(graphics, peau, 0, -12, 4, 12, 20, 52);
        peau(graphics, peau, -4, -24, 8, 12, 20, 20);
        peau(graphics, peau, 4, -24, 4, 12, 36, 52);
        pose.pushPose();
        pose.translate(0, -saut * 0.3F, 0);
        peau(graphics, peau, -4, -32, 8, 8, 8, 8);
        peau(graphics, peau, -4, -32, 8, 8, 40, 8);
        pose.popPose();
        pose.translate(-6, -23, 0);
        pose.mulPose(Axis.ZP.rotation(angle));
        peau(graphics, peau, -2, -1, 4, 12, 44, 20);
        pose.translate(0, 10, 0);
        pose.mulPose(Axis.ZP.rotation(2.4F));
        graphics.blit(outil, -2, -13, 15, 15, 0, 0, 16, 16, 16, 16);
        pose.popPose();
        RenderSystem.enableCull();
        return pieds;
    }

    private static void peau(final GuiGraphics graphics, final ResourceLocation peau, final int x, final int y, final int w, final int h, final int u, final int v)
    {
        graphics.blit(peau, x, y, w, h, u, v, w, h, 64, 64);
    }

    /** The pickaxe is heard each time it comes down. */
    private static void coups(final double t)
    {
        final long n = (long) Math.floor((t * 7 + 1.7 - Math.PI) / (2 * Math.PI));
        if (n != coup)
        {
            coup = n;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.STONE_HIT, 0.9F + (float) Math.random() * 0.2F, 0.5F));
        }
    }

    // --- Dust and confetti, moved sixty times a second whatever the frame rate ---

    private static final class Grain
    {
        private double x;
        private double y;
        private double vx;
        private double vy;
        private double r;
        private double v = 1;
        private int couleur;
    }

    private static final List<Grain> POUSSIERE = new ArrayList<>();
    private static final Random HASARD = new Random();
    private static long poussierePas;

    private static void poussiere(final GuiGraphics graphics, final float[] a, final float[] b)
    {
        final long pas = Util.getMillis() * PAS / 1000;
        if (pas - poussierePas > PAS)
        {
            // The page just opened: as if it had been working for a while
            POUSSIERE.clear();
            poussierePas = pas - PAS / 2;
        }
        for (; poussierePas < pas; poussierePas++)
        {
            if (HASARD.nextBoolean())
            {
                final float[] o = HASARD.nextBoolean() ? a : b;
                final Grain g = new Grain();
                g.x = o[0] + (HASARD.nextDouble() - 0.5) * 36;
                g.y = o[1];
                g.vx = (HASARD.nextDouble() - 0.5) * 1.4;
                g.vy = -1 - HASARD.nextDouble() * 1.4;
                g.couleur = HASARD.nextBoolean() ? 0xC8923E : 0x8A5A3A;
                POUSSIERE.add(g);
            }
            POUSSIERE.removeIf(g -> {
                g.x += g.vx;
                g.y += g.vy;
                g.vy += 0.09;
                g.v -= 0.035;
                return g.v <= 0;
            });
        }
        for (final Grain g : POUSSIERE)
        {
            graphics.fill((int) g.x, (int) g.y, (int) g.x + 5, (int) g.y + 5, (int) (g.v * 255) << 24 | g.couleur);
        }
    }

    private static final Grain[] CONFETTI = new Grain[CONFETTIS];
    private static int confettiPas = -1;

    private static void confettis(final GuiGraphics graphics, final Cadre c, final double fin)
    {
        final int pas = (int) (Math.min(fin, 10) * PAS);
        if (confettiPas < 0 || pas < confettiPas)
        {
            confettiPas = 0;
            for (int i = 0; i < CONFETTIS; i++)
            {
                final Grain g = new Grain();
                final boolean droite = i % 2 == 0;
                g.x = droite ? L : 0;
                g.y = 290;
                g.vx = (droite ? -1 : 1) * (2 + HASARD.nextDouble() * 9);
                g.vy = -6 - HASARD.nextDouble() * 10;
                g.r = HASARD.nextDouble() * 6;
                g.couleur = COULEURS[i % COULEURS.length];
                CONFETTI[i] = g;
            }
        }
        for (; confettiPas < pas; confettiPas++)
        {
            for (final Grain g : CONFETTI)
            {
                g.x += g.vx;
                g.y += g.vy;
                g.vy += 0.26;
                g.vx *= 0.985;
                g.r += 0.2;
                g.v -= confettiPas > 2 * PAS ? 0.015 : 0;
            }
        }
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(c.x, c.scene, 0);
        pose.scale(c.k, c.k, 1);
        final int sol = H + (int) ((BAS + 16) / c.k);
        for (final Grain g : CONFETTI)
        {
            if (g.v > 0 && g.y < sol)
            {
                graphics.fill((int) g.x, (int) g.y, (int) g.x + 9, (int) (g.y + 3 + Math.abs(Math.sin(g.r)) * 7), (int) (g.v * 255) << 24 | g.couleur);
            }
        }
        pose.popPose();
    }
}
