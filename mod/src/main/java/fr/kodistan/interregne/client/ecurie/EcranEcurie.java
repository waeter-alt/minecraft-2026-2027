package fr.kodistan.interregne.client.ecurie;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.BankShare;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the two windows of the stables share, ported from Duncan's approved mock-ups (mod/docs/maquette-achat-cheval.html and
 * maquette-box.html): a window is drawn whole on every frame, and each button declares its own click zone as it is drawn.
 */
abstract class EcranEcurie extends Screen
{
    static final int OR       = 0xFFFFC940;
    static final int OR_BORD  = 0xFF6B4A00;
    static final int OR_FONCE = 0xFFB07A10;
    static final int PAILLE   = 0xFFC9A877;

    /** Armed at each change of page: the next page's button sits where the clicked one was. */
    final fr.kodistan.interregne.client.ui.Repit repit = new fr.kodistan.interregne.client.ui.Repit();

    static final String[] TAPIS = {"red:rouge", "orange:orange", "yellow:jaune", "lime:vert clair", "green:vert", "cyan:turquoise", "light_blue:bleu clair", "blue:bleu",
      "purple:violet", "magenta:magenta", "pink:rose", "brown:marron", "white:blanc", "light_gray:gris clair", "gray:gris", "black:noir"};

    private static final Map<String, String> NOMS_ARMURE =
      Map.of("", "Sans armure", "leather", "Armure en cuir", "iron", "Armure en fer", "gold", "Armure en or", "diamond", "Armure en diamant");

    private static final String[] NOMS = {"Tempête", "Réglisse", "Caramel", "Flocon", "Orage", "Cannelle", "Éclair", "Noisette", "Brume", "Tonnerre", "Praline", "Comète"};

    private static final String ICY = "icys-better-horses:textures/";

    /** Capacity icons, by breed. */
    private static final Map<Race, String> CAPACITES = Map.of(Race.ISLANDAIS, "hardy_northern", Race.QUARTER, "standstill_burst", Race.ARABE, "endurance", Race.ANDALOU, "second_chance",
      Race.PURSANG, "top_end", Race.FRISON, "friesian_presence");

    private static final String[] MEDAILLES = {"bronze", "silver", "gold"};
    private static final String[] QUAND     = {"Dès l'achat", "Lien 40", "Lien 100"};

    private record Zone(int x, int y, int w, int h, @Nullable Runnable action)
    {
    }

    protected EcurieStatePayload etat;

    protected GuiGraphics g;
    private   int         sx;
    private   int         sy;
    private   List<Zone>  zones     = new ArrayList<>();
    private   List<Zone>  zonesVues = List.of();
    @Nullable
    private   String      bulle;
    private   float       alpha     = 1;
    @Nullable
    private   int[]       coupe;

    /** Seconds since the current page opened; held still for a capture. */
    private   long        depart    = Util.getMillis();
    private   float       fige      = -1;
    private   float       eclat     = -99;
    private   float       tour;
    private   boolean     glisse;
    protected Onglet      onglet    = Onglet.ROBE;

    enum Onglet
    {
        ROBE("Robe"), TAPIS("Tapis"), PARURE("Parure"), NOM("Nom");

        final String nom;

        Onglet(final String nom)
        {
            this.nom = nom;
        }
    }

    EcranEcurie(final String titre, final EcurieStatePayload etat)
    {
        super(Component.literal(titre));
        this.etat = etat;
    }

    /** New state from the server for this window. */
    abstract void maj(EcurieStatePayload neuf);

    /** The page itself, the mouse already known. */
    abstract void dessiner();

    /** Escape: back one page; false when there is none left. */
    abstract boolean retour();

    /** The look being written with the keyboard, when the name tab is open. */
    @Nullable
    abstract Style saisie();

    abstract void saisir(Style style);

    // ------------------------------------------------------------------------------------------------ Time

    protected final float depuis()
    {
        return fige >= 0 ? fige : (Util.getMillis() - depart) / 1000F;
    }

    /** A clock that no change of page resets: what moves by itself. */
    protected final float horloge()
    {
        return fige >= 0 ? fige : (Util.getMillis() % 1_000_000L) / 1000F;
    }

    protected final void page()
    {
        depart = Util.getMillis();
        eclat = -99;
        glisse = false;
    }

    protected final void sansTour()
    {
        tour = 0;
    }

    protected final void eclater()
    {
        eclat = depuis();
    }

    /** For UiShot: every size of a capture shows the same instant. */
    public final void figer(final float secondes)
    {
        fige = secondes;
    }

    static float doux(final float t)
    {
        final float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    static float rebond(final float t)
    {
        final float k = Mth.clamp(t, 0, 1) - 1;
        return 1 + 2.9F * k * k * k + 1.9F * k * k;
    }

    // ------------------------------------------------------------------------------------------------ The screen

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        g = graphics;
        sx = mouseX;
        sy = mouseY;
        zones = new ArrayList<>();
        bulle = null;
        alpha = 1;
        coupe = null;
        dessiner();
        zonesVues = zones;
        if (bulle != null)
        {
            devant();
            g.renderTooltip(font, font.split(Component.literal(bulle), Math.min(200, width - 24)), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button != 0)
        {
            return false;
        }
        if (repit.retient())
        {
            return true;
        }
        for (int i = zonesVues.size() - 1; i >= 0; i--)
        {
            final Zone z = zonesVues.get(i);
            if (mouseX >= z.x && mouseX < z.x + z.w && mouseY >= z.y && mouseY < z.y + z.h)
            {
                if (z.action != null)
                {
                    z.action.run();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (glisse)
        {
            tour += (float) dragX / 45;
        }
        return glisse;
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        glisse = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(final int key, final int scan, final int modifiers)
    {
        // The inventory key goes back too, except where a name is typed (FermerParInventaire)
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
              || saisie() == null && net.minecraft.client.Minecraft.getInstance().options.keyInventory.matches(key, scan))
        {
            if (!retour())
            {
                onClose();
            }
            return true;
        }
        final Style style = saisie();
        if (style != null && key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE)
        {
            if (!style.nom().isEmpty())
            {
                saisir(style.nom(style.nom().substring(0, style.nom().offsetByCodePoints(style.nom().length(), -1))));
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(final char c, final int modifiers)
    {
        final Style style = saisie();
        if (style == null || !net.minecraft.util.StringUtil.isAllowedChatCharacter(c) || style.nom().length() >= Style.NOM_MAX || c == ' ' && style.nom().isEmpty())
        {
            return false;
        }
        saisir(style.nom(style.nom() + c));
        return true;
    }

    @Override
    public void removed()
    {
        super.removed();
        Chevaux.vider();
    }

    // ------------------------------------------------------------------------------------------------ Drawing

    protected final boolean dans(final float x, final float y, final float w, final float h)
    {
        return sx >= x && sx < x + w && sy >= y && sy < y + h;
    }

    /** Declares a click zone; true when the mouse is on it. */
    protected final boolean zone(int x, int y, int w, int h, @Nullable final Runnable action)
    {
        if (coupe != null)
        {
            final int x2 = Math.min(x + w, coupe[2]);
            final int y2 = Math.min(y + h, coupe[3]);
            x = Math.max(x, coupe[0]);
            y = Math.max(y, coupe[1]);
            w = x2 - x;
            h = y2 - y;
            if (w <= 0 || h <= 0)
            {
                return false;
            }
        }
        zones.add(new Zone(x, y, w, h, action));
        return dans(x, y, w, h);
    }

    /** The page drawn so far becomes a picture: the mouse does not reach it, and what follows is drawn over it. */
    protected final void souris(final boolean active, final int x, final int y)
    {
        sx = active ? x : -999;
        sy = active ? y : -999;
    }

    protected final void dessus(final int x, final int y)
    {
        souris(true, x, y);
        zones.clear();
        bulle = null;
        devant();
        fond(0, 0, width, height, 0x99000000);
        zone(0, 0, width, height, null);
    }

    protected final int[] ouEstLaSouris()
    {
        return new int[] {sx, sy};
    }

    /** Horses and items are solid: what is drawn next must not be hidden by them. */
    protected final void devant()
    {
        g.flush();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
    }

    protected final void infobulle(final String texte)
    {
        bulle = texte;
    }

    protected final void fond(final float x1, final float y1, final float x2, final float y2, final int couleur)
    {
        if (x2 > x1 && y2 > y1)
        {
            quad(x1, y1, x2, y1, x2, y2, x1, y2, couleur, couleur);
        }
    }

    protected final void degrade(final float x1, final float y1, final float x2, final float y2, final int haut, final int bas)
    {
        quad(x1, y1, x2, y1, x2, y2, x1, y2, haut, bas);
    }

    /** Any four-sided shape, clockwise from the top left, its first two corners in one colour and its last two in the other. */
    protected final void quad(final float ax, final float ay, final float bx, final float by, final float cx, final float cy, final float dx, final float dy, final int haut,
      final int bas)
    {
        final Matrix4f m = g.pose().last().pose();
        final VertexConsumer v = g.bufferSource().getBuffer(RenderType.gui());
        v.addVertex(m, ax, ay, 0).setColor(haut);
        v.addVertex(m, dx, dy, 0).setColor(bas);
        v.addVertex(m, cx, cy, 0).setColor(bas);
        v.addVertex(m, bx, by, 0).setColor(haut);
        g.flush();
    }

    protected final void contour(final int x, final int y, final int w, final int h, final int couleur)
    {
        g.renderOutline(x, y, w, h, couleur);
    }

    protected final void plaque(final int x1, final int y1, final int x2, final int y2, final int fond, final int bord, final int clair)
    {
        Ui.plate(g, x1, y1, x2, y2, fond, bord, clair);
    }

    protected final void decouper(final int x, final int y, final int w, final int h, final Runnable dessin)
    {
        final int[] avant = coupe;
        g.enableScissor(x, y, x + w, y + h);
        coupe = avant == null ? new int[] {x, y, x + w, y + h}
                  : new int[] {Math.max(x, avant[0]), Math.max(y, avant[1]), Math.min(x + w, avant[2]), Math.min(y + h, avant[3])};
        dessin.run();
        g.disableScissor();
        coupe = avant;
    }

    protected final void fondu(final float part, final Runnable dessin)
    {
        final float avant = alpha;
        alpha = avant * Mth.clamp(part, 0, 1);
        if (alpha > 0.01F)
        {
            g.setColor(1, 1, 1, alpha);
            dessin.run();
            g.setColor(1, 1, 1, avant);
        }
        alpha = avant;
    }

    protected final void agrandir(final float x, final float y, final float k, final Runnable dessin)
    {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.pose().translate(-x, -y, 0);
        dessin.run();
        g.pose().popPose();
    }

    static int melange(final int a, final int b, final float t)
    {
        return net.minecraft.util.FastColor.ARGB32.lerp(Mth.clamp(t, 0, 1), a, b);
    }

    static int voile(final int couleur, final float a)
    {
        return Math.round(Mth.clamp(a, 0, 1) * 255) << 24 | couleur & 0xFFFFFF;
    }

    // ------------------------------------------------------------------------------------------------ Text

    private static Component mot(final String s, final boolean gras)
    {
        final MutableComponent c = Component.literal(s.replace('\u00A0', ' '));
        return gras ? c.withStyle(ChatFormatting.BOLD) : c;
    }

    protected final int larg(final String s)
    {
        return larg(s, false);
    }

    protected final int larg(final String s, final boolean gras)
    {
        return font.width(mot(s, gras));
    }

    protected final int texte(final String s, final int x, final int y, final int couleur)
    {
        return texte(s, x, y, couleur, false, false);
    }

    protected final int texte(final String s, final int x, final int y, final int couleur, final boolean gras, final boolean ombre)
    {
        g.drawString(font, mot(s, gras), x, y, couleur, ombre);
        return larg(s, gras);
    }

    protected final void centre(final String s, final float x, final int y, final int couleur)
    {
        centre(s, x, y, couleur, false, false);
    }

    protected final void centre(final String s, final float x, final int y, final int couleur, final boolean gras, final boolean ombre)
    {
        texte(s, Math.round(x - larg(s, gras) / 2F), y, couleur, gras, ombre);
    }

    /** French typography: no line begins with the sign that belongs to the word before. */
    protected final List<String> lignes(final String s, final int w)
    {
        final List<String> lignes = new ArrayList<>();
        String ligne = "";
        for (final String m : s.replaceAll(" ([:?!;»])", "\u00A0$1").replaceAll("(\\d) ([%sh])(?!\\p{L})", "$1\u00A0$2").split(" "))
        {
            final String essai = ligne.isEmpty() ? m : ligne + " " + m;
            if (ligne.isEmpty() || larg(essai) <= w)
            {
                ligne = essai;
            }
            else
            {
                lignes.add(ligne);
                ligne = m;
            }
        }
        lignes.add(ligne);
        return lignes;
    }

    protected final int para(final String s, final int x, int y, final int w, final int couleur)
    {
        for (final String ligne : lignes(s, w))
        {
            texte(ligne, x, y, couleur);
            y += 10;
        }
        return y;
    }

    // ------------------------------------------------------------------------------------------------ Icons

    protected final void image(final String chemin, final float x, final float y, final float w, final float h)
    {
        final ResourceLocation rl = ResourceLocation.parse(chemin);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / 16F, h / 16F, 1);
        g.blit(rl, 0, 0, 16, 16, 0, 0, 16, 16, 16, 16);
        g.pose().popPose();
    }

    protected final void objet(final ItemStack stack, final float x, final float y, final float taille)
    {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(taille / 16F, taille / 16F, taille / 16F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        devant();
    }

    /** The mock-ups' icons, by the same names. */
    protected final void icone(final String nom, final float x, final float y, final float t)
    {
        switch (nom)
        {
            case "piece" -> image("interregne:textures/gui/hud_coin.png", x, y, t, t);
            case "vitesse" -> image("textures/mob_effect/speed.png", x, y, t, t);
            case "saut" -> image("textures/mob_effect/jump_boost.png", x, y, t, t);
            case "coeur" -> {
                image("textures/gui/sprites/hud/heart/vehicle_container.png", x, y, t, t);
                image("textures/gui/sprites/hud/heart/vehicle_full.png", x, y, t, t);
            }
            case "coffre" -> objet(new ItemStack(Items.CHEST), x, y, t);
            case "horloge" -> image("textures/item/clock_32.png", x, y, t, t);
            case "cadenas" -> image("textures/gui/sprites/container/cartography_table/locked.png", x, y, t, t);
            // The horse's head is taller than wide: 16 × 21
            case "tete" -> image(ICY + "gui/switcher/horse.png", x + t * 5 / 42, y, t * 16 / 21, t);
            case "fer" -> image(ICY + "item/horseshoe.png", x, y, t, t);
            case "route" -> image(ICY + "gui/hud/icon_road.png", x, y, t, t);
            case "etiquette" -> image("textures/item/name_tag.png", x, y, t, t);
            case "armure" -> image("textures/item/iron_horse_armor.png", x, y, t, t);
            case "selle" -> image("textures/item/saddle.png", x, y, t, t);
            default -> image("textures/block/" + nom + ".png", x, y, t, t);
        }
    }

    protected final void medaille(final int rang, final float x, final float y, final float t)
    {
        image(ICY + "gui/bond/" + MEDAILLES[rang] + ".png", x, y, t, t);
    }

    protected final void iconeCapacite(final Race race, final float x, final float y, final float t)
    {
        if (race == Race.APPALOOSA)
        {
            image("textures/mob_effect/night_vision.png", x, y, t, t);
        }
        else if (race == Race.BELGE)
        {
            icone("coffre", x, y, t);
        }
        else
        {
            image(ICY + "gui/hud/icon_" + CAPACITES.get(race) + ".png", x, y, t, t);
        }
    }

    /** A block's face, tiled and darkened. */
    protected final void tuile(final String bloc, final float x, final float y, final float w, final float h, final int k, final float nuit)
    {
        if (w <= 0 || h <= 0)
        {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        final int lw = Math.max(1, Math.round(w / k));
        final int lh = Math.max(1, Math.round(h / k));
        g.blit(ResourceLocation.withDefaultNamespace("textures/block/" + bloc + ".png"), 0, 0, 0, 0, lw, lh, 16, 16);
        g.pose().popPose();
        if (nuit > 0)
        {
            fond(x, y, x + w, y + h, voile(0x0C0704, nuit));
        }
    }

    /** A soft round light (or, in black, a shadow). */
    protected final void halo(final float x, final float y, final float rx, final float ry, final int couleur, final float a, final boolean lumiere)
    {
        g.flush();
        RenderSystem.enableBlend();
        if (lumiere)
        {
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        }
        g.setColor((couleur >> 16 & 255) / 255F, (couleur >> 8 & 255) / 255F, (couleur & 255) / 255F, a * alpha);
        g.pose().pushPose();
        g.pose().translate(x - rx, y - ry, 0);
        g.pose().scale(rx / 32F, ry / 32F, 1);
        g.blit(Chevaux.halo(), 0, 0, 0, 0, 64, 64, 64, 64);
        g.pose().popPose();
        g.setColor(1, 1, 1, alpha);
        RenderSystem.defaultBlendFunc();
    }

    protected final void ombreSol(final float x, final float y, final float r)
    {
        halo(x, y, r * 1.25F, r * 0.25F, 0, 0.75F, false);
    }

    // ------------------------------------------------------------------------------------------------ Effects

    private static float hasard(final int graine, final int i, final int j)
    {
        final double v = Math.sin(graine * 91.7 + i * 127.1 + j * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    protected final void gerbe(final float t, final float x, final float y, final int couleur, final int n, final int graine, final float force)
    {
        if (t < 0 || t > 1.6F)
        {
            return;
        }
        for (int i = 0; i < n; i++)
        {
            final double a = hasard(graine, i, 0) * 6.283;
            final float v = (60 + hasard(graine, i, 1) * 150) * force;
            final float vie = 0.6F + hasard(graine, i, 2) * 0.9F;
            final float z = 0.6F + hasard(graine, i, 3) * 1.4F;
            if (t < vie)
            {
                final float d = (float) (1 - Math.exp(-2.4 * t)) / 2.4F;
                final float px = x + (float) Math.cos(a) * v * d;
                final float py = y + (float) Math.sin(a) * v * d * 0.9F + 34 * t * t;
                fond(px - z, py - z, px + z, py + z, voile(i % 3 != 0 ? couleur : 0xFFF1B8, 1 - t / vie));
            }
        }
    }

    protected final void rayons(final float x, final float y, final float r, final int couleur, final float t, final float a)
    {
        for (int i = 0; i < 12; i++)
        {
            final float b = i * Mth.PI / 6 + t * 0.25F;
            quad(x, y, x, y, x + Mth.cos(b - 0.11F) * r, y + Mth.sin(b - 0.11F) * r, x + Mth.cos(b + 0.11F) * r, y + Mth.sin(b + 0.11F) * r, voile(couleur, 0.5F * a),
              voile(couleur, 0));
        }
    }

    protected final void braises(final float t, final int couleur, final float x0, final float x1, final float y1, final float haut, final int n, final int graine)
    {
        for (int i = 0; i < n; i++)
        {
            final float d = 2.2F + hasard(graine, i, 0) * 2.4F;
            final float u = (t + hasard(graine, i, 1) * d) % d / d;
            final float z = 0.5F + hasard(graine, i, 3) * 0.8F;
            final float px = x0 + hasard(graine, i, 2) * (x1 - x0) + Mth.sin(u * 5 + hasard(graine, i, 4) * 6) * 4;
            final float py = y1 - u * haut;
            fond(px - z, py - z, px + z, py + z, voile(i % 4 != 0 ? couleur : 0xFFF1B8, Mth.sin(u * Mth.PI) * 0.8F));
        }
    }

    /** It sleeps: « z » that rise. */
    protected final void dort(final float t, final float x, final float y)
    {
        for (int i = 0; i < 3; i++)
        {
            final float u = (t * 0.35F + i / 3F) % 1;
            final float px = x - u * 12 + Mth.sin(u * 6) * 2;
            final float py = y - u * 20;
            fondu(Mth.sin(u * Mth.PI) * 0.9F, () -> agrandir(px, py, 0.8F + u * 0.7F, () -> texte("z", Math.round(px), Math.round(py), 0xFFC7D4FF, false, true)));
        }
    }

    // ------------------------------------------------------------------------------------------------ Sounds

    protected final void son(final String nom, final float volume)
    {
        if (fige < 0 && minecraft != null)
        {
            final SoundEvent son = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("icys-better-horses", nom));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(son, 1, volume));
        }
    }

    protected final void clic()
    {
        if (fige < 0 && minecraft != null)
        {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        }
    }

    // ------------------------------------------------------------------------------------------------ Window parts

    /** The window's frame; returns its left, its top and the right end of what its title bar leaves free. */
    protected final int[] fenetre(final int w, final int h, final String titre, final int reserve, @Nullable final Runnable retour)
    {
        final int x = (width - w) / 2;
        final int y = (height - h) / 2;
        fond(0, 0, width, height, 0x88000000);
        zone(0, 0, width, height, null);
        plaque(x, y, x + w, y + h, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        fond(x + 2, y + 2, x + w - 2, y + 19, Palette.LEATHER);
        fond(x + 2, y + 19, x + w - 2, y + 20, OR_FONCE);
        int tx = x + 8;
        if (retour != null)
        {
            final boolean sur = zone(x + 3, y + 3, 16, 16, () -> {
                clic();
                retour.run();
            });
            texte("‹", x + 9, y + 7, sur ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
            tx += 14;
        }
        if (!etat.contexte().ville())
        {
            fond(tx - 1, y + 5, tx + 11, y + 17, 0xFF2A1A0E);
            final ResourceLocation peau = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/vendeur/" + gardien() + ".png");
            final int cote = Chevaux.largeur(peau) / 64;
            g.blit(peau, tx, y + 6, 10, 10, 8 * cote, 8 * cote, 8 * cote, 8 * cote, 64 * cote, 64 * cote);
            g.blit(peau, tx, y + 6, 10, 10, 40 * cote, 8 * cote, 8 * cote, 8 * cote, 64 * cote, 64 * cote);
            tx += 16;
        }
        int rx = x + w - 20;
        final boolean sur = zone(x + w - 19, y + 3, 16, 16, this::onClose);
        texte("✕", x + w - 14, y + 7, sur ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
        rx -= largPrix(bourse().total()) + 4;
        prix(bourse().total(), rx, y + 7, Palette.GOLD_TEXT, true);
        texte(Ui.fitBold(font, titre, rx - tx - 6 - reserve), tx, y + 7, Palette.GOLD_TEXT, true, true);
        PlayDriver.seen("fermer", x + w - 19, y + 3, 16, 16, true);
        return new int[] {x, y, rx};
    }

    /** The skin of the vendor whose window this is. */
    abstract String gardien();

    /** The two arrows of a sheet's title bar. */
    protected final void fleches(final int bx, final int y, final java.util.function.IntConsumer va)
    {
        for (int i = 0; i < 2; i++)
        {
            final int sens = i == 0 ? -1 : 1;
            final int x = bx - (i == 0 ? 46 : 25);
            final boolean sur = zone(x, y + 3, 18, 15, () -> {
                clic();
                va.accept(sens);
            });
            final int f = sur ? Palette.LEATHER_LIGHT : 0xFF3A2413;
            plaque(x, y + 4, x + 18, y + 17, f, OR_FONCE, f);
            texte(i == 0 ? "‹" : "›", x + 7, y + 6, Palette.GOLD_TEXT);
        }
    }

    protected final CitePurse bourse()
    {
        return InterregneHud.citePurse();
    }

    /** The room a price button needs under it for the bank's part: the button goes up by as much. */
    protected final int partBanque(final long cout)
    {
        return BankShare.height(bourse(), cout);
    }

    protected final int prix(final long v, final int x, final int y, final int couleur, final boolean ombre)
    {
        icone("piece", x, y - 1, 9);
        return 11 + texte(Wallet.format(v), x + 11, y, couleur, false, ombre);
    }

    protected final int largPrix(final long v)
    {
        return 11 + larg(Wallet.format(v));
    }

    protected final void bouton(final int x, final int y, final int w, final int h, final String s, final boolean principal, @Nullable final String pourquoi, final Runnable action)
    {
        final int ty = y + (h - 8) / 2;
        PlayDriver.seen(s, x, y, w, h, pourquoi == null);
        if (pourquoi != null)
        {
            plaque(x, y, x + w, y + h, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
            centre(Ui.fit(font, s, w - 4), x + w / 2F, ty, Palette.MUTED);
            if (dans(x, y, w, h) && !pourquoi.isEmpty())
            {
                infobulle(pourquoi);
            }
            return;
        }
        final boolean sur = zone(x, y, w, h, action);
        if (principal)
        {
            plaque(x, y, x + w, y + h, sur ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            centre(Ui.fit(font, s, w - 4), x + w / 2F, ty, Palette.GREEN_TEXT, false, true);
        }
        else
        {
            final int f = sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
            plaque(x, y, x + w, y + h, f, Palette.RULE, f);
            centre(Ui.fit(font, s, w - 4), x + w / 2F, ty, Palette.INK);
        }
    }

    /** The price lives in the button: green when it can be paid, else grey with « have/cost » in red. The
     * bank's part, when it completes, is written under it ({@link #partBanque}). */
    protected final void boutonPrix(final int x, final int y, final int w, final int h, final String s, final long cout, final Runnable action)
    {
        if (cout == 0)
        {
            bouton(x, y, w, h, s, true, null, action);
            return;
        }
        final CitePurse avoir = bourse();
        final boolean ok = avoir.canPay(cout);
        PlayDriver.seen(s, x, y, w, h, ok);
        final String t = ok ? Wallet.format(cout) : montants(avoir.total(), avoir.shown(cout));
        final boolean avec = larg(s) + 17 + larg(t) <= w - 10;
        final int ty = y + (h - 8) / 2;
        int tx = Math.round(x + (w - (avec ? larg(s) + 6 : 0) - 11 - larg(t)) / 2F);
        final boolean sur = ok ? zone(x, y, w, h, action) : dans(x, y, w, h);
        plaque(x, y, x + w, y + h, ok ? sur ? Palette.GREEN_HOVER : Palette.GREEN : Palette.PAPER_DARK, Palette.EDGE, ok ? Palette.GREEN_LIGHT : Palette.PAPER_DARK);
        if (avec)
        {
            texte(s, tx, ty, ok ? Palette.GREEN_TEXT : Palette.MUTED, false, ok);
            tx += larg(s) + 6;
        }
        icone("piece", tx, ty - 1, 9);
        texte(t, tx + 11, ty, ok ? Palette.GREEN_TEXT : Palette.RED, false, ok);
        if (sur && !ok)
        {
            infobulle(avoir.refusal(cout));
        }
        else if (sur && !avec)
        {
            infobulle(s);
        }
        BankShare.draw(g, font, x, y + h + 2, w, avoir, cout, Palette.MUTED);
    }

    /** « 1,2k/3,5k », in full when both would read the same (the bank's fee alone is missing). */
    private static String montants(final long avoir, final long cout)
    {
        final String a = InterregneHud.compact(avoir);
        final String b = InterregneHud.compact(cout);
        return a.equals(b) ? Wallet.format(avoir) + "/" + Wallet.format(cout) : a + "/" + b;
    }

    protected final int puce(final int x, final int y, final String s, final int fond, final int encre)
    {
        final int w = larg(s) + 8;
        plaque(x, y, x + w, y + 11, fond, fond, fond);
        texte(s, x + 4, y + 2, encre);
        return w;
    }

    protected final void oublierRefus()
    {
        final EcurieStatePayload.Contexte c = etat.contexte();
        etat = new EcurieStatePayload(etat.ecran(), etat.entity(), new EcurieStatePayload.Contexte(c.cadeau(), c.niveau(), c.ville(), c.armes(), ""), etat.active(), etat.cible(),
          etat.montures());
    }

    protected final void ecriteau(final String s, final float x, final int y, final int couleur)
    {
        final int w = larg(s, true) + 20;
        final int l = Math.round(x - w / 2F);
        plaque(l, y, l + w, y + 15, Palette.LEATHER, OR_FONCE, Palette.LEATHER_LIGHT);
        texte(s, l + 10, y + 4, couleur, true, true);
        fond(l + 4, y + 6, l + 6, y + 8, OR);
        fond(l + w - 6, y + 6, l + w - 4, y + 8, OR);
    }

    protected final void parchemin(final int x0, final int y0, final int x1, final int y1)
    {
        fond(x0 + 2, y1, x1 + 1, y1 + 2, 0x40000000);
        fond(x1, y0 + 2, x1 + 2, y1, 0x40000000);
        plaque(x0, y0, x1, y1, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        fond(x0 + 3, y0 + 2, x1 - 3, y0 + 3, voile(OR_FONCE, 0.55F));
    }

    /** Why the last action did nothing, along the bottom of the window. */
    protected final void refus(final int x, final int bas, final int w)
    {
        final String refus = etat.contexte().refus();
        if (!refus.isEmpty())
        {
            final int l = Math.min(w, larg(refus) + 16);
            final int px = x + (w - l) / 2;
            plaque(px, bas - 15, px + l, bas, Palette.RED_SOFT, Palette.RED, Palette.RED_SOFT);
            centre(Ui.fit(font, refus, l - 8), px + l / 2F, bas - 11, Palette.RED);
        }
    }

    // ------------------------------------------------------------------------------------------------ Horses

    /** A stall: boards, posts, straw, and the horse's own light. */
    protected final void stalle(final int x, final int y, final int w, final int h, final int couleur, final float fort, final float sombre)
    {
        decouper(x, y, w, h, () -> {
            final int sol = Math.round(y + h - Math.max(9, h * 0.14F));
            tuile("spruce_planks", x, y, w, sol - y, 1, 0.56F - fort * 0.12F + sombre);
            final int n = Math.max(1, Math.round(w / 90F));
            for (int i = 0; i <= n; i++)
            {
                tuile("stripped_spruce_log", Math.round(x + i * w / (float) n - 3), y, 6, sol - y, 1, 0.42F + sombre);
            }
            tuile("hay_block_top", x, sol, w, y + h - sol, 1, 0.28F + sombre);
            fond(x, sol, x + w, sol + 1, 0x70000000);
            final float r = Math.max(w, h) * 0.62F;
            halo(x + w / 2F, y + h * 0.5F, r, r, couleur, 0.16F + fort * 0.26F, true);
            for (int i = 0; i < 3; i++)
            {
                final float a = x + w * (0.1F + 0.3F * i);
                final int c = voile(0xFFE0A0, 0.035F + 0.05F * fort);
                quad(a, y, a + w * 0.1F, y, a + w * 0.32F, y + h, a + w * 0.12F, y + h, c, c);
            }
            degrade(x, y, x + w, y + h * 0.3F, 0x70000000, 0);
        });
    }

    /** How a horse is posed in a frame: the straw under it, the widest and tallest it may look (in model pixels), its turn. */
    protected record Pose(int pied, float large, float haut, float lacet, boolean trot, boolean selle)
    {
        static Pose de(final int pied, final float large, final float haut, final float lacet)
        {
            return new Pose(pied, large, haut, lacet, false, true);
        }

        Pose trot(final boolean oui)
        {
            return new Pose(pied, large, haut, lacet, oui, selle);
        }

        Pose nu()
        {
            return new Pose(pied, large, haut, lacet, trot, false);
        }
    }

    protected static float haut(final Style style)
    {
        return style.banniere() && !style.armure().isEmpty() ? 56 : 41;
    }

    private static final float BELGE_HAUT = 47;

    /** Draws the horse standing in the frame; returns how many screen pixels one model pixel takes. */
    protected final float cheval(final String cle, final Race race, final Style style, final int x, final int y, final int w, final int h, final Pose pose)
    {
        // The Belgian stands taller than the others: its ears were cut in the boxes
        final float haut = race == Race.BELGE ? Math.max(BELGE_HAUT, pose.haut) : pose.haut;
        final float k = Math.min((w - 4) / pose.large, (h - pose.pied - 3) / haut);
        ombreSol(x + w / 2F, y + h - pose.pied, k * 15);
        chevalLibre(cle, race, style, x + w / 2F, y + h - pose.pied, k, pose.lacet, pose.trot ? 0.6F : 0, 0, pose.selle, 0.12F);
        return k;
    }

    protected final void chevalLibre(final String cle, final Race race, final Style style, final float x, final float sol, final float k, final float lacet, final float allure,
      final float cabre, final boolean selle, final float plongee)
    {
        devant();
        Chevaux.dessiner(g, cle, race, style, etat.contexte().armes().orElse(null), x, sol, k, lacet, horloge(), allure, cabre, selle, plongee);
        g.setColor(1, 1, 1, alpha);
        devant();
    }

    /** The great scene: a lit horse the player turns by dragging; returns its scale and the y of its hooves. */
    protected final float[] scene(final String cle, final Race race, final Style style, final int x, final int y, final int w, final int h, final int surcroit, final boolean repos)
    {
        final float t = horloge();
        final int pied = Math.round(Math.max(12, h * 0.09F)) + surcroit;
        final float[] k = {0};
        plaque(x, y, x + w, y + h, 0xFF17110D, Palette.EDGE, 0xFF3A2A1E);
        stalle(x + 2, y + 2, w - 4, h - 4, race.couleur, 0.8F, repos ? 0.14F : 0);
        decouper(x + 2, y + 2, w - 4, h - 4, () -> {
            halo(x + w / 2F, y + h - pied, w * 0.4F, 10, race.couleur, 0.4F, true);
            k[0] = cheval(cle, race, style, x + 2, y + 2, w - 4, h - 4, Pose.de(pied, 48, haut(style) + 5, -0.85F + tour + Mth.sin(t * 0.35F) * (repos ? 0.1F : 0.45F)));
            final float e = Math.max(1 - doux(depuis() / 0.38F), 1 - doux((depuis() - eclat) / 0.42F));
            if (e > 0.01F)
            {
                halo(x + w / 2F, y + h * 0.55F, w * 0.5F, h * 0.5F, race.couleur, e * 0.8F, true);
            }
            if (!repos)
            {
                braises(t, race.couleur, x + 6, x + w - 6, y + h - 12, h * 0.7F, 20, race.coeurs);
            }
        });
        zone(x, y, w, h, () -> glisse = true);
        return new float[] {k[0], y + h - 2 - pied};
    }

    // ------------------------------------------------------------------------------------------------ The sheet's facts

    static String virgule(final double v)
    {
        return (v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v)).replace('.', ',');
    }

    protected final int stats(final Race r, final int x, final int y, final int w, final int pas)
    {
        final String[] icones = {"vitesse", "saut", "coeur", "coffre"};
        final double[] valeurs = {r.vitesse, r.saut, r.coeurs, r.coffre};
        final double[] max = {14.2, 5.4, 25, 54};
        final String[] textes = {virgule(r.vitesse) + " b/s", virgule(r.saut) + " blocs", r.coeurs + " cœurs", r.coffre + " cases"};
        final String[] aides = {"Vitesse au galop, en blocs par seconde", "Hauteur de saut", "Vie", "Place dans ses sacoches"};
        int vw = 50;
        for (final String t : textes)
        {
            vw = Math.max(vw, larg(t));
        }
        for (int i = 0; i < 4; i++)
        {
            final int cy = y + i * pas;
            final int b = w - 14 - vw - 4;
            icone(icones[i], x, cy - 1, 9);
            fond(x + 14, cy + 1, x + 14 + b, cy + 6, Palette.RULE);
            final float l = (float) ((b - 2) * valeurs[i] / max[i]) * doux(depuis() * 1.6F - i * 0.15F);
            fond(x + 15, cy + 2, x + 15 + Math.round(l), cy + 5, valeurs[i] >= max[i] ? Palette.AMBER : Palette.GREEN_LIGHT);
            texte(textes[i], x + w - larg(textes[i]), cy, Palette.INK);
            if (dans(x, cy - 2, w, pas))
            {
                infobulle(aides[i]);
            }
        }
        return y + 4 * pas;
    }

    /** The breed's gift and what the bond brings: spelled out when it fits, else medals to hover. */
    protected final int capacite(final Race r, final int x, final int y, final int w, final int hmax)
    {
        iconeCapacite(r, x, y - 1, 14);
        texte(r.capacite, x + 18, y + 2, Palette.INK, true, false);
        int cy = y + 16;
        final int n = r.lien.size();
        int tout = 0;
        for (final String l : r.lien)
        {
            tout += lignes(l, w - 14).size() * 10 + 2;
        }
        if (16 + tout <= hmax)
        {
            for (int i = 0; i < n; i++)
            {
                medaille(i, x, cy - 1, 10);
                final int bas = para(r.lien.get(i), x + 14, cy, w - 14, i == 0 ? Palette.INK : Palette.MUTED) + 2;
                if (dans(x, cy - 2, w, bas - cy))
                {
                    infobulle(i == 0 ? QUAND[0] : QUAND[i] + " : plus tu montes ce cheval, plus votre lien grandit.");
                }
                cy = bas;
            }
            return cy;
        }
        final boolean apres = n > 1 && 18 + larg(r.capacite, true) + 6 + 12 * n <= w;
        if (apres)
        {
            medailles(r, x + w - 12 * n, y);
        }
        if (16 + lignes(r.lien.get(0), w).size() * 10 <= hmax)
        {
            cy = para(r.lien.get(0), x, cy, w, Palette.INK);
            if (n > 1 && !apres && cy + 12 - y <= hmax)
            {
                medailles(r, x, cy + 1);
                cy += 12;
            }
        }
        else if (dans(x, y - 2, w - 12 * n, 14))
        {
            infobulle(r.lien.get(0));
        }
        return cy;
    }

    private void medailles(final Race r, final int x, final int y)
    {
        for (int i = 0; i < r.lien.size(); i++)
        {
            medaille(i, x + 12 * i, y, 10);
            if (dans(x + 12 * i - 1, y - 2, 12, 14))
            {
                infobulle(QUAND[i] + " : " + r.lien.get(i));
            }
        }
    }

    protected final int lien(final EcurieStatePayload.Vue vue, final int x, int y, final int w)
    {
        final Race r = vue.race();
        iconeCapacite(r, x, y, 12);
        texte(r.capacite, x + 17, y + 2, Palette.INK, larg(r.capacite, true) + 17 <= w, false);
        final int[] seuils = {0, 40, 100};
        if (dans(x, y, w, 12))
        {
            for (int i = 0; i < r.lien.size(); i++)
            {
                if (vue.lien() >= seuils[i])
                {
                    infobulle(r.lien.get(i));
                }
            }
        }
        y += 16;
        final int b = w - 8;
        fond(x, y + 4, x + b, y + 8, Palette.RULE);
        fond(x + 1, y + 5, x + 1 + (b - 2) * vue.lien() / 100F * doux(depuis() * 1.4F), y + 7, Palette.AMBER);
        for (int i = 0; i < r.lien.size(); i++)
        {
            final int mx = Math.round(x + b * seuils[i] / 100F) - (i == 0 ? 0 : 5);
            final int rang = i;
            final int yy = y;
            fondu(vue.lien() >= seuils[i] ? 1 : 0.35F, () -> medaille(rang, mx, yy + 1, 10));
            if (dans(mx - 2, y - 1, 14, 14))
            {
                infobulle((i == 0 ? QUAND[0] : QUAND[i] + " (vous en êtes à " + vue.lien() + ")") + " : " + r.lien.get(i));
            }
        }
        return y + 14;
    }

    // ------------------------------------------------------------------------------------------------ The looks

    static String nomArmure(final String id)
    {
        return NOMS_ARMURE.get(id);
    }

    /** The widest and tallest a bare horse of this breed looks, in model pixels. */
    private static int[] cadre(final Race race)
    {
        return switch (race)
        {
            case ISLANDAIS -> new int[] {34, 31};
            case ARABE -> new int[] {35, 35};
            case BELGE -> new int[] {38, 41};
            case FRISON -> new int[] {37, 40};
            default -> new int[] {37, 37};
        };
    }

    /** The grid that makes the horses the biggest in the room there is. */
    protected final void grilleRobes(final Race r, final Style c, final int x, final int y, final int w, final int h, final java.util.function.Consumer<Style> choisir)
    {
        final int[] cadre = cadre(r);
        final int n = r.robes.size();
        int q = 1;
        float meilleur = -1;
        float cw = w;
        int ch = h;
        for (int essai = 1; essai <= n; essai++)
        {
            final int rangs = (n + essai - 1) / essai;
            final float lw = (w - 3F * (essai - 1)) / essai;
            final int lh = (h - 3 * (rangs - 1)) / rangs;
            final float k = Math.min((lw - 4) / cadre[0], (lh - 5F) / cadre[1]) - (rangs * essai - n) * 0.004F;
            if (k > meilleur)
            {
                meilleur = k;
                q = essai;
                cw = lw;
                ch = Math.min(lh, Math.round(lw * 1.25F));
            }
        }
        if (meilleur <= 0)
        {
            return;
        }
        for (int i = 0; i < n; i++)
        {
            final int px = Math.round(x + i % q * (cw + 3));
            final int pw = Math.round(x + i % q * (cw + 3) + cw) - px;
            vignette(r, c, r.robes.get(i), px, y + i / q * (ch + 3), pw, ch, cadre, choisir);
        }
    }

    private void vignette(final Race r, final Style c, final Race.Robe robe, final int px, final int py, final int pw, final int ch, final int[] cadre,
      final java.util.function.Consumer<Style> choisir)
    {
        final boolean cachee = c.palmiche(r);
        final boolean on = c.robe().equals(robe.id()) && !cachee;
        final boolean sur = zone(px, py, pw, ch, () -> {
            clic();
            eclater();
            choisir.accept((cachee ? c.nom("") : c).robe(robe.id()));
        });
        PlayDriver.seen(robe.nom(), px, py, pw, ch, true);
        plaque(px, py, px + pw, py + ch, 0xFFB08C58, on ? OR_BORD : sur ? Palette.SELECTED : Palette.RULE, 0xFFD8BE8C);
        decouper(px + 1, py + 1, pw - 2, ch - 2, () -> {
            degrade(px + 1, py + 1, px + pw - 1, py + ch - 1, on || sur ? 0xFFE6CC92 : 0xFFCDB280, on || sur ? 0xFFBE9450 : 0xFFA5824F);
            cheval("robe-" + robe.id(), r, new Style(robe.id(), "", "", false, false, ""), px, py, pw, ch, Pose.de(2, cadre[0], cadre[1], -0.8F).nu());
        });
        if (on)
        {
            contour(px + 1, py + 1, pw - 2, ch - 2, OR);
            contour(px + 2, py + 2, pw - 4, ch - 4, OR);
        }
        if (sur)
        {
            infobulle(robe.nom());
        }
    }

    protected final int onglets(final int x, final int y, final int w)
    {
        final Onglet[] tous = Onglet.values();
        final float l = (w - 3F * (tous.length - 1)) / tous.length;
        boolean ecrit = true;
        for (final Onglet o : tous)
        {
            ecrit &= larg(o.nom) + 15 <= l - 5;
        }
        for (final Onglet o : tous)
        {
            final int ox = Math.round(x + o.ordinal() * (l + 3));
            final int ow = Math.round(l);
            final boolean on = onglet == o;
            final boolean sur = zone(ox, y, ow, 18, () -> {
                clic();
                onglet = o;
            });
            PlayDriver.seen(o.nom, ox, y, ow, 18, true);
            plaque(ox, y, ox + ow, y + 18, on ? Palette.LEATHER : sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, on ? Palette.SELECTED : Palette.RULE,
              on ? Palette.LEATHER : Palette.PAPER_LIGHT);
            final int tx = Math.round(ox + (ow - (ecrit ? 15 + larg(o.nom) : 12)) / 2F);
            icone(switch (o)
            {
                case ROBE -> "tete";
                case TAPIS -> "red_wool";
                case PARURE -> "armure";
                case NOM -> "etiquette";
            }, tx, y + 3, 12);
            if (ecrit)
            {
                texte(o.nom, tx + 15, y + 5, on ? Palette.GOLD_TEXT : Palette.INK);
            }
            else if (sur)
            {
                infobulle(o.nom);
            }
        }
        return y + 23;
    }

    /** The open tab's content. {@code deja}: the armour the horse already owns, null at a purchase. */
    protected final void panneau(final Race r, final Style c, final int x, final int y, final int w, final int h, @Nullable final String deja,
      final java.util.function.Consumer<Style> choisir)
    {
        final java.util.function.Consumer<Style> dit = s -> {
            clic();
            eclater();
            choisir.accept(s);
        };
        switch (onglet)
        {
            case ROBE -> {
                texte(c.nomRobe(r), x, y, Palette.INK, true, false);
                grilleRobes(r, c, x, y + 12, w, h - 12, choisir);
            }
            case TAPIS -> tapis(c, x, y, w, h, dit);
            case PARURE -> parure(c, x, y, w, deja, dit);
            case NOM -> nom(c, x, y, w, h, choisir);
        }
    }

    private void tapis(final Style c, final int x, final int y, final int w, final int h, final java.util.function.Consumer<Style> dit)
    {
        String titre = "Sans tapis";
        for (final String t : TAPIS)
        {
            if (t.startsWith(c.tapis() + ":"))
            {
                titre = "Tapis " + t.substring(t.indexOf(':') + 1);
            }
        }
        texte(titre, x, y, Palette.INK, true, false);
        int q = 4;
        int t = 0;
        for (int essai = 4; essai <= 9; essai++)
        {
            final int s = Math.min(44, Math.min((w + 3) / essai - 3, (h - 9) / ((17 + essai - 1) / essai) - 3));
            if (s >= t)
            {
                t = s;
                q = essai;
            }
        }
        for (int i = 0; i < 17; i++)
        {
            final String id = i == 0 ? "" : TAPIS[i - 1].substring(0, TAPIS[i - 1].indexOf(':'));
            final String nom = i == 0 ? "Sans tapis" : TAPIS[i - 1].substring(TAPIS[i - 1].indexOf(':') + 1);
            final int px = x + i % q * (t + 3);
            final int py = y + 12 + i / q * (t + 3);
            final boolean on = c.tapis().equals(id);
            final boolean sur = zone(px, py, t, t, () -> dit.accept(c.tapis(id)));
            PlayDriver.seen(nom, px, py, t, t, true);
            plaque(px, py, px + t, py + t, Palette.PAPER_LIGHT, on || sur ? Palette.SELECTED : Palette.RULE, Palette.PAPER_LIGHT);
            if (i == 0)
            {
                icone("selle", px + (t - 16) / 2F, py + (t - 16) / 2F, 16);
            }
            else
            {
                icone(id + "_wool", px + 3, py + 3, t - 6);
            }
            if (on)
            {
                contour(px + 1, py + 1, t - 2, t - 2, Palette.SELECTED);
            }
            if (sur)
            {
                infobulle(nom.substring(0, 1).toUpperCase(Locale.ROOT) + nom.substring(1));
            }
        }
    }

    private void parure(final Style c, final int x, final int y, final int w, @Nullable final String deja, final java.util.function.Consumer<Style> dit)
    {
        final String nom = nomArmure(c.armure());
        final int cout = Ecuries.ARMURES.get(c.armure());
        texte(nom, x, y, Palette.INK, larg(nom, true) + 50 < w, false);
        if (cout > 0 && c.armure().equals(deja))
        {
            texte("À toi", x + w - larg("À toi"), y, Palette.GREEN);
        }
        else if (cout > 0)
        {
            prix(cout, x + w - largPrix(cout), y, Palette.INK, false);
        }
        final int t = Math.min(44, (w - 12) / 5);
        final int io = t >= 36 ? 32 : 16;
        int i = 0;
        for (final String id : Ecuries.ARMURES.keySet())
        {
            final int px = x + i * (t + 3);
            final boolean on = c.armure().equals(id);
            final boolean sur = zone(px, y + 12, t, t, () -> dit.accept(c.armure(id)));
            PlayDriver.seen(nomArmure(id), px, y + 12, t, t, true);
            plaque(px, y + 12, px + t, y + 12 + t, Palette.PAPER_LIGHT, on || sur ? Palette.SELECTED : Palette.RULE, Palette.PAPER_LIGHT);
            if (id.isEmpty())
            {
                texte("✕", px + t / 2 - 3, y + 12 + t / 2 - 4, Palette.MUTED);
            }
            else
            {
                objet(Chevaux.armure(id), px + (t - io) / 2F, y + 12 + (t - io) / 2F, io);
            }
            if (on)
            {
                contour(px + 1, y + 13, t - 2, t - 2, Palette.SELECTED);
            }
            if (sur)
            {
                infobulle(nomArmure(id) + (id.isEmpty() || id.equals(deja) ? "" : " : " + Wallet.format(Ecuries.ARMURES.get(id)) + " Couronnes"));
            }
            i++;
        }
        final int cy = y + 12 + t + 7;
        interrupteur(x, cy, w, "coffre", "Sacoches", c.sacoches(), null, () -> dit.accept(c.sacoches(!c.sacoches())));
        interrupteur(x, cy + 23, w, "red_wool", "Bannière", c.banniere(), etat.contexte().armes().isEmpty() ? "Il te faut une ville pour porter sa bannière."
          : c.armure().isEmpty() ? "La bannière se fixe sur une armure." : null, () -> dit.accept(c.banniere(!c.banniere())));
    }

    private void interrupteur(final int x, final int y, final int w, final String icone, final String nom, final boolean on, @Nullable final String pourquoi, final Runnable action)
    {
        final boolean ok = pourquoi == null;
        final boolean sur = ok ? zone(x, y, w, 20, action) : dans(x, y, w, 20);
        PlayDriver.seen(nom, x, y, w, 20, ok);
        plaque(x, y, x + w, y + 20, !ok ? Palette.PAPER_DARK : sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, on ? Palette.SELECTED : Palette.RULE,
          ok ? Palette.PAPER_LIGHT : Palette.PAPER_DARK);
        icone(icone, x + 4, y + 3, 14);
        texte(nom, x + 22, y + 6, ok ? Palette.INK : Palette.MUTED);
        final int bx = x + w - 23;
        if (ok)
        {
            plaque(bx, y + 5, bx + 18, y + 15, on ? Palette.GREEN : Palette.RULE, Palette.EDGE, on ? Palette.GREEN_LIGHT : Palette.RULE);
            fond(on ? bx + 10 : bx + 2, y + 7, on ? bx + 16 : bx + 8, y + 13, Palette.PAPER_LIGHT);
        }
        else
        {
            icone("cadenas", bx + 4, y + 4, 12);
            if (sur)
            {
                infobulle(pourquoi);
            }
        }
    }

    private void nom(final Style c, final int x, final int y, final int w, final int h, final java.util.function.Consumer<Style> choisir)
    {
        plaque(x, y, x + w, y + 18, 0xFF2A1D14, OR_FONCE, 0xFF2A1D14);
        texte(c.nom().isEmpty() ? "Écris son nom" : c.nom(), x + 6, y + 5, c.nom().isEmpty() ? 0xFF9C8565 : Palette.WHITE);
        if (horloge() % 1 < 0.5F)
        {
            final int q = c.nom().isEmpty() ? x + 3 : x + 6 + larg(c.nom());
            fond(q, y + 4, q + 1, y + 14, Palette.GOLD_TEXT);
        }
        int px = x;
        int py = y + 24;
        for (final String n : NOMS)
        {
            final int l = larg(n) + 10;
            if (px + l > x + w)
            {
                px = x;
                py += 17;
            }
            if (py + 14 > y + h)
            {
                break;
            }
            final boolean on = c.nom().equals(n);
            final boolean sur = zone(px, py, l, 14, () -> {
                clic();
                choisir.accept(c.nom(n));
            });
            PlayDriver.seen(n, px, py, l, 14, true);
            final int f = on ? Palette.GREEN_SOFT : sur ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
            plaque(px, py, px + l, py + 14, f, on ? Palette.GREEN : Palette.RULE, on ? Palette.GREEN_SOFT : Palette.PAPER_LIGHT);
            texte(n, px + 5, py + 3, Palette.INK);
            px += l + 3;
        }
    }
}
