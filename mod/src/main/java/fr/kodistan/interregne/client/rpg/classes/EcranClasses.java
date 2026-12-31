package fr.kodistan.interregne.client.rpg.classes;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.ClasseChoisirPayload;
import fr.kodistan.interregne.network.ClassePlusTardPayload;
import fr.kodistan.interregne.network.ClasseReponsePayload;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The class screen (first press on K): gallery of the eight classes, a class's card (outfits, spells, kit), the
 * confirmation, then the outfit flying onto the player. A copy of the validated mock-up ({@code mod/docs/maquette-classes.html},
 * source {@code classes.js}): same texts, same layout breaks, same timings. The server decides the gift: the animation
 * only starts on its « ok »; a refusal shows in the card's banner.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class EcranClasses extends Screen
{
    public enum Depart
    {
        GALERIE
    }

    public enum Etat
    {
        GALERIE, FICHE, CONFIRME, CADEAU
    }

    private static final ClasseRpg[] C = ClasseRpg.values();
    private static final String[] PAS_DEF = {"Rien n'est définitif",
      "Dans ton arbre, tu peux mélanger les classes, et récupérer tes points est gratuit. Équipe-toi dans les donjons ou à la cité."};
    private static final String[] RAPPEL = {"Rien n'est définitif", "Essaie les autres plus tard."};
    private static final String[] NOMS_TENUES = {"Débutant", "Intermédiaire", "Avancé"};
    private static final String[] AIDE_TENUES = {"Ta tenue de départ.", "Une tenue à trouver en donjon ou à acheter.", "La tenue la plus forte de cette classe."};

    private static final int GOLD = Dessin.GOLD;
    private static final int GOLD_DARK = Dessin.GOLD_DARK;

    /** The gift's timings ({@code classes.js}): pieces from the feet up, then the weapon, then the blow. */
    private static final String[] ORDRE = {"feet", "legs", "chest", "head", "arme"};
    private static final double T0 = 0.55;
    private static final double PAS = 0.36;
    private static final double VOL = 0.42;
    private static final double COUP = T0 + PAS * 4 + VOL + 0.28;
    /** No answer from the server after this long: the card says so instead of waiting forever. */
    private static final long ATTENTE_MAX = 8000;

    /**
     * Prices at the imperial city ({@code data/interregne/cite_shops}, mage.json then armurier.json, as the mock-up
     * reads them): the client has no shop data, so they are copied here.
     */
    private static final Map<String, Integer> PRIX = Map.ofEntries(
      Map.entry("wizards:wizard_robe_head", 125), Map.entry("wizards:wizard_robe_chest", 210), Map.entry("wizards:wizard_robe_legs", 175),
      Map.entry("wizards:wizard_robe_feet", 105), Map.entry("wizards:wand_arcane", 420), Map.entry("wizards:wand_fire", 420), Map.entry("wizards:wand_frost", 420),
      Map.entry("archers:archer_armor_head", 125), Map.entry("archers:archer_armor_chest", 210), Map.entry("archers:archer_armor_legs", 175),
      Map.entry("archers:archer_armor_feet", 105), Map.entry("archers:composite_longbow", 320), Map.entry("minecraft:arrow", 30),
      Map.entry("paladins:paladin_armor_head", 140), Map.entry("paladins:paladin_armor_chest", 230), Map.entry("paladins:paladin_armor_legs", 190),
      Map.entry("paladins:paladin_armor_feet", 115), Map.entry("paladins:iron_claymore", 230),
      Map.entry("paladins:priest_robe_head", 130), Map.entry("paladins:priest_robe_chest", 220), Map.entry("paladins:priest_robe_legs", 180),
      Map.entry("paladins:priest_robe_feet", 110), Map.entry("paladins:holy_wand", 150),
      Map.entry("rogues:rogue_armor_head", 120), Map.entry("rogues:rogue_armor_chest", 200), Map.entry("rogues:rogue_armor_legs", 170),
      Map.entry("rogues:rogue_armor_feet", 100), Map.entry("rogues:iron_dagger", 150),
      Map.entry("rogues:warrior_armor_head", 130), Map.entry("rogues:warrior_armor_chest", 220), Map.entry("rogues:warrior_armor_legs", 180),
      Map.entry("rogues:warrior_armor_feet", 110), Map.entry("rogues:iron_double_axe", 190));

    /** One slot of the kit as the screen shows it: the rogue's two daggers are one slot « ×2 », the arrows one « 64 ». */
    private record Piece(ItemStack pile, String nom, int prix, String place, int q)
    {
    }

    private record Zone(int x, int y, int w, int h, @Nullable Runnable action)
    {
    }

    private static final Map<ClasseRpg, List<Piece>> KITS = new EnumMap<>(ClasseRpg.class);

    // ---------------------------------------------------------------- state

    private Etat etat = Etat.GALERIE;
    private int sel = 7;
    private int look;
    @Nullable
    private ClasseRpg recu;
    @Nullable
    private String refus;
    /** Waiting for the server's answer since (ms), 0 when not waiting. */
    private long attente;
    private long base = Util.getMillis();
    /** UiShot: the frozen time in ms, or null for real time. */
    @Nullable
    private Double fige;
    /** UiShot: a gallery card shown as hovered. */
    private int survolFige = -1;
    private int sons;

    private final Map<ClasseRpg, Mannequin> mannequins = new EnumMap<>(ClasseRpg.class);

    // Per frame
    private final List<Zone> zones = new ArrayList<>();
    @Nullable
    private int[] clip;
    private double mx;
    private double my;
    @Nullable
    private String tips;
    private int gw;
    private int gh;

    private EcranClasses()
    {
        super(Component.literal("Choisis ta classe"));
        recu = ClientClasses.recue();
        if (recu != null)
        {
            sel = recu.ordinal();
        }
    }

    /** The gift plays over the bare game, as in the mock-up: no hotbar nor HUD under it. */
    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Pre event)
    {
        if (Minecraft.getInstance().screen instanceof EcranClasses e && e.etat == Etat.CADEAU)
        {
            event.setCanceled(true);
        }
    }

    /** Opens the gallery (A's K hook, the « Équipement offert » button of the tree). */
    public static void ouvrir(final Depart depart)
    {
        Minecraft.getInstance().setScreen(new EcranClasses());
    }

    /**
     * UiShot: opens the screen in one state at one instant, with fake data, nothing sent to the server.
     *
     * @param survol a gallery card drawn hovered (-1: none)
     */
    public static void figer(final Etat etat, final ClasseRpg classe, @Nullable final ClasseRpg recue, final int look, final double secondes,
      @Nullable final String refus, final int survol)
    {
        final EcranClasses e = new EcranClasses();
        e.recu = recue;
        e.sel = classe.ordinal();
        e.look = look;
        e.refus = refus;
        e.etat = etat;
        e.fige = secondes * 1000;
        e.survolFige = survol;
        Minecraft.getInstance().setScreen(e);
    }

    @Override
    protected void init()
    {
        ClientClasses.surReponse(this::reponse);
    }

    @Override
    public void removed()
    {
        ClientClasses.surReponse(null);
    }

    @Override
    public boolean isPauseScreen()
    {
        // In single player a paused game would hold back the server's answer
        return false;
    }

    private void va(final Etat e)
    {
        etat = e;
        base = Util.getMillis();
        sons = 0;
        if (fige != null)
        {
            fige = 0.0;
        }
    }

    private double now()
    {
        return fige != null ? fige : Util.getMillis() - base;
    }

    // ---------------------------------------------------------------- server

    private void reponse(final ClasseReponsePayload p)
    {
        attente = 0;
        if (p.ok())
        {
            final ClasseRpg c = ClasseRpg.parId(p.classe());
            if (c != null)
            {
                sel = c.ordinal();
            }
            recu = C[sel];
            refus = null;
            va(Etat.CADEAU);
            return;
        }
        refus = p.refus().isEmpty() ? "Ce n'est pas possible pour l'instant." : p.refus();
        son(SoundEvents.VILLAGER_NO, 1, 0.6F);
        look = 0;
        va(Etat.FICHE);
    }

    private void choisir()
    {
        if (attente != 0)
        {
            return;
        }
        attente = Util.getMillis();
        refus = null;
        PacketDistributor.sendToServer(new ClasseChoisirPayload(C[sel].id));
    }

    /** « Plus tard »: remembered by the server, then the tree opens with its « Équipement offert » button. */
    private void plusTard()
    {
        clic();
        PacketDistributor.sendToServer(new ClassePlusTardPayload());
        arbre();
    }

    private void arbre()
    {
        if (RpgCompat.puffishSkills())
        {
            ClassesTouche.ouvrirArbre();
        }
        else
        {
            onClose();
        }
    }

    private void jouer()
    {
        clic();
        onClose();
        ArbreGuide.rappelK();
    }

    private void fermer()
    {
        if (recu == null)
        {
            plusTard();
        }
        else
        {
            clic();
            arbre();
        }
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button != 0 || fige != null)
        {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        for (int i = zones.size() - 1; i >= 0; i--)
        {
            final Zone z = zones.get(i);
            if (mouseX >= z.x && mouseX < z.x + z.w && mouseY >= z.y && mouseY < z.y + z.h)
            {
                if (z.action != null)
                {
                    z.action.run();
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(final int key, final int scanCode, final int modifiers)
    {
        // The inventory key goes back too, as on our other screens (FermerParInventaire)
        if (key == GLFW.GLFW_KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(key, scanCode))
        {
            switch (etat)
            {
                case CONFIRME ->
                {
                    if (attente == 0)
                    {
                        va(Etat.FICHE);
                    }
                }
                case FICHE -> va(Etat.GALERIE);
                case GALERIE -> onClose();
                case CADEAU -> jouer();
            }
            return true;
        }
        if (etat == Etat.FICHE && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT))
        {
            clic();
            sel = (sel + (key == GLFW.GLFW_KEY_LEFT ? 7 : 1)) % 8;
            look = 0;
            refus = null;
            va(Etat.FICHE);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    // ---------------------------------------------------------------- sounds (vanilla)

    private static void son(final net.minecraft.sounds.SoundEvent event, final float pitch, final float volume)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    private static void son(final net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> event, final float pitch, final float volume)
    {
        son(event.value(), pitch, volume);
    }

    private static void clic()
    {
        son(SoundEvents.UI_BUTTON_CLICK, 1, 0.5F);
    }

    private static void sonChoix()
    {
        son(SoundEvents.NOTE_BLOCK_CHIME, 1F, 0.5F);
        son(SoundEvents.NOTE_BLOCK_CHIME, 1.5F, 0.4F);
    }

    /** The gift's sounds, played as the clock passes each moment. */
    private void sonsCadeau(final double t)
    {
        if (fige != null)
        {
            return;
        }
        if ((sons & 1) == 0)
        {
            sons |= 1;
            son(SoundEvents.BEACON_ACTIVATE, 1.4F, 0.5F);
        }
        for (int i = 0; i < ORDRE.length; i++)
        {
            final int bit = 2 << i;
            if ((sons & bit) == 0 && t >= T0 + i * PAS + VOL)
            {
                sons |= bit;
                son(SoundEvents.ARMOR_EQUIP_NETHERITE, 0.9F + i * 0.08F, 1F);
                son(SoundEvents.NOTE_BLOCK_BELL, 1.2F + i * 0.15F, 0.35F);
            }
        }
        if ((sons & 128) == 0 && t >= COUP)
        {
            sons |= 128;
            son(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1F, 0.8F);
        }
    }

    // ---------------------------------------------------------------- drawing helpers (lib.js)

    private static Component gras(final String s)
    {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    private int larg(final String s)
    {
        return font.width(s);
    }

    private int larg(final String s, final boolean gras)
    {
        return gras ? font.width(gras(s)) : font.width(s);
    }

    private int texte(final GuiGraphics g, final String s, final double x, final double y, final int c, final boolean gras, final boolean ombre)
    {
        if (s.isEmpty())
        {
            return 0;
        }
        if (gras)
        {
            g.drawString(font, gras(s), (int) Math.round(x), (int) Math.round(y), c, ombre);
        }
        else
        {
            g.drawString(font, s, (int) Math.round(x), (int) Math.round(y), c, ombre);
        }
        return larg(s, gras);
    }

    private int texte(final GuiGraphics g, final String s, final double x, final double y, final int c)
    {
        return texte(g, s, x, y, c, false, false);
    }

    private void centre(final GuiGraphics g, final String s, final double x, final double y, final int c, final boolean gras, final boolean ombre)
    {
        texte(g, s, Math.round(x - larg(s, gras) / 2.0), y, c, gras, ombre);
    }

    private static String insec(final String s)
    {
        return Dessin.insecables(s);
    }

    private List<String> coupe(final String s, final double w, final boolean gras)
    {
        final List<String> out = new ArrayList<>();
        for (final String par : insec(s).split("\n", -1))
        {
            String l = "";
            for (final String m : par.split(" ", -1))
            {
                final String e = l.isEmpty() ? m : l + " " + m;
                if (larg(e, gras) <= w || l.isEmpty())
                {
                    l = e;
                }
                else
                {
                    out.add(l);
                    l = m;
                }
            }
            out.add(l);
        }
        return out;
    }

    private String ajuste(final String s, final double w, final boolean gras)
    {
        if (larg(s, gras) <= w)
        {
            return s;
        }
        String t = s;
        while (!t.isEmpty() && larg(t + "…", gras) > w)
        {
            t = t.substring(0, t.length() - 1);
        }
        final String shown = t.stripTrailing() + "…";
        LayoutProbe.cut(shown);
        return shown;
    }

    private double para(final GuiGraphics g, final String s, final double x, double y, final double w, final int c, final boolean gras, final boolean centre)
    {
        for (final String l : coupe(s, w, gras))
        {
            if (centre)
            {
                centre(g, l, x + w / 2, y, c, gras, false);
            }
            else
            {
                texte(g, l, x, y, c, gras, false);
            }
            y += 10;
        }
        return y;
    }

    private int hautPara(final String s, final double w, final boolean gras)
    {
        return coupe(s, w, gras).size() * 10;
    }

    private boolean dans(final double x, final double y, final double w, final double h)
    {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** A click zone (clipped to the current clip box); true when the mouse is on it. */
    private boolean zone(double x, double y, double w, double h, @Nullable final Runnable action)
    {
        if (clip != null)
        {
            final double x2 = Math.min(x + w, clip[2]);
            final double y2 = Math.min(y + h, clip[3]);
            x = Math.max(x, clip[0]);
            y = Math.max(y, clip[1]);
            w = x2 - x;
            h = y2 - y;
            if (w <= 0 || h <= 0)
            {
                return false;
            }
        }
        zones.add(new Zone((int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), action));
        return dans(x, y, w, h);
    }

    private void clip(final GuiGraphics g, final int x, final int y, final int w, final int h, final Runnable dessin)
    {
        final int[] old = clip;
        clip = new int[] {x, y, x + w, y + h};
        g.enableScissor(x, y, x + w, y + h);
        try
        {
            dessin.run();
        }
        finally
        {
            g.disableScissor();
            clip = old;
        }
    }

    private static void fill(final GuiGraphics g, final double x1, final double y1, final double x2, final double y2, final int c)
    {
        final int a = (int) Math.round(x1);
        final int b = (int) Math.round(y1);
        final int cx = (int) Math.round(x2);
        final int d = (int) Math.round(y2);
        if (cx > a && d > b)
        {
            g.fill(a, b, cx, d, c);
        }
    }

    private boolean bouton(final GuiGraphics g, final int x, final int y, final int w, final int h, final String s, final Ui.ButtonStyle style, final boolean on,
      final Runnable action)
    {
        final boolean sur = on ? zone(x, y, w, h, action) : dans(x, y, w, h);
        Ui.button(g, font, x, y, w, h, ajuste(s, w - 4, false), style, on, sur);
        return sur;
    }

    private int hautBandeau(final double w, final String t, final String s)
    {
        return s.isEmpty() || 13 + larg(t, true) + larg(" · " + s) <= w - 4 ? 14 : 14 + 10 * coupe(s, w - 17, false).size();
    }

    private int bandeau(final GuiGraphics g, final int x, final int y, final int w, final Ui.State etat, final String t, final String s)
    {
        return 14 + Ui.banner(g, font, x, y, w, etat, t, insec(s));
    }

    private int puceC(final GuiGraphics g, final int x, final int y, final String s, final int doux, final int encre)
    {
        Ui.chip(g, font, x, y, s, doux, encre, false, false);
        return larg(s) + 8;
    }

    private static void parchemin(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1)
    {
        Dessin.parchemin(g, x0, y0, x1, y1, false);
        g.fill(x0 + 3, y0 + 2, x1 - 3, y0 + 3, Effets.alpha(GOLD_DARK, 0.55));
    }

    private static String milliers(final int v)
    {
        return Integer.toString(v).replaceAll("(\\d)(?=(\\d{3})+$)", "$1 ");
    }

    private int prix(final GuiGraphics g, final int v, final int x, final int y, final int c)
    {
        Ui.coin(g, x, y - 1, 9);
        return 11 + texte(g, milliers(v), x + 11, y, c);
    }

    private int largPrix(final int v)
    {
        return 11 + larg(milliers(v));
    }

    private void slot(final GuiGraphics g, final int x, final int y, final Piece k, final boolean bonus)
    {
        final boolean s = dans(x, y, 20, 20);
        Effets.slot(g, font, x, y, k.pile, k.q, s);
        if (s)
        {
            tips = k.nom + (k.q > 1 ? " ×" + k.q : "") + (bonus ? "\n" + k.prix + " Couronnes à la cité" : "");
        }
    }

    /** A spell's icon: its Spell Engine texture, or the item a tree passive shows. */
    private static void icone(final GuiGraphics g, final ClasseRpg.Sort s, final int x, final int y)
    {
        if (s.icone().startsWith("def:"))
        {
            g.renderItem(new ItemStack(Items.BOW), x, y);
            return;
        }
        final ResourceLocation id = ResourceLocation.parse(s.icone());
        final ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/spell/" + id.getPath() + ".png");
        g.blit(tex, x, y, 16, 16, 0, 0, 1, 1, 1, 1);
    }

    private static List<Piece> kit(final ClasseRpg c)
    {
        return KITS.computeIfAbsent(c, k -> {
            final List<Piece> out = new ArrayList<>();
            final String[] places = {"head", "chest", "legs", "feet"};
            for (final String p : places)
            {
                final String id = k.armure + "_" + p;
                final ItemStack s = Mannequin.pile(id);
                out.add(new Piece(s, nom(s), PRIX.getOrDefault(id, 0), p, 1));
            }
            final ItemStack arme = Mannequin.pile(k.arme);
            out.add(new Piece(arme, nom(arme), PRIX.getOrDefault(k.arme, 0) * k.nbArmes, "arme", k.nbArmes));
            if (k.fleches > 0)
            {
                out.add(new Piece(new ItemStack(Items.ARROW), "Flèche", PRIX.get("minecraft:arrow") * 2, "sac", k.fleches));
            }
            return out;
        });
    }

    private static String nom(final ItemStack s)
    {
        return s.getHoverName().getString().replace('’', '\'');
    }

    private static int total(final ClasseRpg c)
    {
        int t = 0;
        for (final Piece p : kit(c))
        {
            t += p.prix;
        }
        return t;
    }

    @Nullable
    private Mannequin mannequin(final ClasseRpg c)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
        {
            return null;
        }
        Mannequin m = mannequins.get(c);
        if (m == null || m.level() != mc.level)
        {
            m = new Mannequin(mc.level);
            mannequins.put(c, m);
        }
        return m;
    }

    private static Mannequin.Pose poseMontre(final ClasseRpg c)
    {
        return c.nbArmes > 1 ? Mannequin.Pose.MONTRE_DEUX : c == ClasseRpg.ARCHER ? Mannequin.Pose.MONTRE_ARC : Mannequin.Pose.MONTRE;
    }

    private static Mannequin.Pose poseLeve(final ClasseRpg c)
    {
        return c.nbArmes > 1 ? Mannequin.Pose.LEVE_DOUBLE : Mannequin.Pose.LEVE;
    }

    /**
     * The mock-up's {@code Perso.dessine(o, x, y, w, h, hautPerso)}: the character in the box (x, y, w, h), feet
     * {@code pied} above its bottom, {@code haut} for two blocks.
     */
    private void perso(final GuiGraphics g, final ClasseRpg c, final int tenue, @Nullable final boolean[] pieces, final double yaw, final double pitch,
      final Mannequin.Pose pose, final double x, final double y, final double w, final double h, final double haut, final double pied, final double temps)
    {
        final Mannequin m = mannequin(c);
        if (m == null)
        {
            return;
        }
        final ClasseRpg.Tenue t = c.tenues.get(tenue);
        m.habiller(t.armure(), t.arme(), c.nbArmes > 1, pieces);
        m.dessiner(g, x + w / 2, y + h - pied, haut, yaw, pitch, pose, temps);
    }

    // ---------------------------------------------------------------- render

    @Override
    public void renderBackground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        // The mock-up dims the game itself, without the blur
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        zones.clear();
        tips = null;
        clip = null;
        gw = width;
        gh = height;
        mx = fige != null ? -999 : mouseX;
        my = fige != null ? -999 : mouseY;
        if (attente != 0 && Util.getMillis() - attente > ATTENTE_MAX)
        {
            attente = 0;
            refus = "Le serveur n'a pas répondu. Réessaie dans un instant.";
            va(Etat.FICHE);
        }
        switch (etat)
        {
            case GALERIE -> galerie(g);
            case FICHE -> fiche(g);
            case CONFIRME -> confirme(g);
            case CADEAU -> cadeau(g);
        }
        if (tips != null)
        {
            final List<FormattedCharSequence> lignes = new ArrayList<>();
            for (final String l : coupe(tips, Math.min(200, gw - 24), false))
            {
                lignes.add(Component.literal(l).getVisualOrderText());
            }
            g.renderTooltip(font, lignes, (int) mx, (int) my);
        }
    }

    /** The parchment window with its leather title bar, ‹ back and ✕; returns its corner. */
    private int[] fenetre(final GuiGraphics g, final int w, final int h, final String titre, @Nullable final Runnable retour, final Runnable fermer)
    {
        final int x = (gw - w) >> 1;
        final int y = (gh - h) >> 1;
        g.fill(0, 0, gw, gh, 0x88000000);
        Ui.plate(g, x, y, x + w, y + h, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        g.fill(x + 2, y + 2, x + w - 2, y + 19, Palette.LEATHER);
        g.fill(x + 2, y + 19, x + w - 2, y + 20, GOLD_DARK);
        int tx = x + 8;
        if (retour != null)
        {
            final boolean s = zone(x + 4, y + 3, 15, 15, () -> {
                clic();
                retour.run();
            });
            texte(g, "‹", x + 9, y + 7, s ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
            tx += 14;
        }
        texte(g, titre, tx, y + 7, Palette.GOLD_TEXT, true, true);
        final boolean s = zone(x + w - 18, y + 3, 15, 15, fermer);
        texte(g, "✕", x + w - 13, y + 7, s ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
        return new int[] {x, y};
    }

    // ---------------------------------------------------------------- 1. gallery

    private void galerie(final GuiGraphics g)
    {
        final double now = now();
        final int w = Math.min(gw - 12, 620);
        final int h = Math.min(gh - 12, 330);
        final int[] o = fenetre(g, w, h, recu == null ? "Choisis ta classe" : "Les classes", null, this::fermer);
        final int x = o[0];
        final int y = o[1];
        final int iw = w - 14;
        final int ix = x + 7;
        int cy = y + 24;
        cy += bandeau(g, ix, cy, iw, Ui.State.OK, PAS_DEF[0], PAS_DEF[1]) + 4;
        final int col = w >= 420 ? 8 : 4;
        final int rang = 8 / col;
        final int bas = y + h - 26;
        String longue = "";
        for (final ClasseRpg c : C)
        {
            if (larg(c.phrase) > larg(longue))
            {
                longue = c.phrase;
            }
        }
        final int ligne = hautPara(longue, iw - 8, false) + 2;
        final int hz = bas - ligne - 2 - cy;
        final int ch = (int) Math.floor((hz - 3.0 * (rang - 1)) / rang);
        final double cw = (iw - 3.0 * (col - 1)) / col;
        boolean grasCourt = true;
        for (final ClasseRpg c : C)
        {
            grasCourt &= larg(c.court, true) < cw - 4;
        }
        final boolean gras = grasCourt;
        int surv = -1;
        for (int i = 0; i < 8; i++)
        {
            final ClasseRpg c = C[i];
            final int px = (int) Math.round(ix + (i % col) * (cw + 3));
            final int py = cy + (i / col) * (ch + 3);
            final int pw = (int) Math.round(cw);
            final int idx = i;
            final boolean s = zone(px, py, pw, ch, () -> {
                sonChoix();
                sel = idx;
                look = 0;
                refus = null;
                va(Etat.FICHE);
            }) || i == survolFige;
            if (s)
            {
                surv = i;
            }
            final double e = Effets.doux((now - 60 * i) / 450);
            Effets.fondu(g, e, () -> {
                Ui.plate(g, px, py, px + pw, py + ch, 0xFF17110D, s ? GOLD : Palette.EDGE, 0xFF3A2A1E);
                Effets.scene(g, px + 2, py + 2, pw - 4, ch - 17, c.couleur, s ? 1 : 0);
            });
            // The character can't fade: it comes in once its card is mostly there
            if (e >= 0.5)
            {
                final boolean buste = ch < 120;
                final double hp = (buste ? (ch - 17) * 1.45 : Math.min(ch - 40, pw * 1.75)) * (s ? 1.06 : 1);
                final double yaw = s ? Math.sin(now / 500) * 0.35 : 0.32 - 0.08 * (i % 3);
                final double pied = buste ? ch - 22 - hp * 1.13 : 10;
                g.enableScissor(px + 2, py + 2, px + pw - 2, py + ch - 15);
                perso(g, c, 1, null, yaw, 0.08, s ? poseLeve(c) : poseMontre(c), px - 8, py + 2, pw + 16, ch - 17, hp, pied, now / 1000 + i * 1.7);
                g.disableScissor();
            }
            Effets.fondu(g, e, () -> {
                if (s)
                {
                    g.enableScissor(px + 2, py + 2, px + pw - 2, py + ch - 15);
                    Effets.braises(g, now / 1000, c.couleur, px + 4, px + pw - 4, py + ch - 22, ch * 0.7, 16, idx + 3);
                    g.disableScissor();
                }
                g.fill(px + 2, py + ch - 15, px + pw - 2, py + ch - 2, s ? Effets.mix(0xFF2A1D14, c.couleur, 0.45) : 0xFF2A1D14);
                centre(g, c.court, px + pw / 2.0, py + ch - 12, s ? Palette.WHITE : Effets.mix(c.couleur, 0xFFFFFFFF, 0.35), gras, true);
                if (c == recu)
                {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    final int tw = larg("Offert") + 8;
                    Ui.chip(g, font, px + ((pw - tw) >> 1), py + 5, "Offert", Ui.State.OK);
                    g.pose().popPose();
                }
            });
        }
        if (surv >= 0)
        {
            para(g, C[surv].phrase, ix + 4, bas - ligne, iw - 8, Palette.INK, false, true);
        }
        else
        {
            centre(g, "Passe sur une classe, clique pour la découvrir.", x + w / 2.0, bas - ligne + ((ligne - 10) >> 1), Palette.MUTED, false, false);
        }
        bouton(g, x + w - 7 - 80, y + h - 24, 80, 18, recu == null ? "Plus tard" : "Mon arbre", Ui.ButtonStyle.SECONDARY, true,
          recu == null ? this::plusTard : () -> {
              clic();
              arbre();
          });
        texte(g, recu == null ? "Un équipement offert." : "Équipement reçu.", ix, y + h - 19, Palette.MUTED);
    }

    // ---------------------------------------------------------------- 2. card

    private void fiche(final GuiGraphics g)
    {
        final double now = now();
        final ClasseRpg c = C[sel];
        final List<Piece> kit = kit(c);
        final int w = Math.min(gw - 12, 560);
        final int h = Math.min(gh - 12, 276);
        final boolean deja = recu != null;
        final boolean offert = recu == c;
        final int[] o = fenetre(g, w, h, c.nom, () -> {
            refus = null;
            va(Etat.GALERIE);
        }, this::fermer);
        final int x = o[0];
        final int y = o[1];

        // From one class to the next
        final int nx = x + w - 62;
        for (int k = 0; k < 2; k++)
        {
            final String s = k == 0 ? "‹" : "›";
            final int d = k == 0 ? -1 : 1;
            final int ox = k == 0 ? 0 : 22;
            final boolean u = zone(nx + ox, y + 3, 18, 15, () -> {
                clic();
                sel = (sel + d + 8) % 8;
                look = 0;
                refus = null;
                va(Etat.FICHE);
            });
            final int fond = u ? Palette.LEATHER_LIGHT : 0xFF3A2413;
            Ui.plate(g, nx + ox, y + 4, nx + ox + 18, y + 17, fond, GOLD_DARK, fond);
            texte(g, s, nx + ox + 7, y + 6, Palette.GOLD_TEXT);
        }

        final int bas = y + h - 26;
        int besoin = 8;
        for (final String n : NOMS_TENUES)
        {
            besoin += larg(n) + 5;
        }
        final boolean onglets = besoin <= w * 0.4;
        final int sw = (int) Math.round(onglets ? Math.max(w * 0.33, besoin) : Math.min(150, Math.max(larg(NOMS_TENUES[1]) + 40, w * 0.36)));
        final int sx = x + 6;
        final int sy = y + 24;
        final int sh = bas - sy - 2;
        Ui.plate(g, sx, sy, sx + sw, sy + sh, 0xFF17110D, Palette.EDGE, 0xFF3A2A1E);
        Effets.scene(g, sx + 2, sy + 2, sw - 4, sh - 20, c.couleur, 1);
        g.enableScissor(sx + 2, sy + 2, sx + sw - 2, sy + sh - 18);
        Effets.braises(g, now / 1000, c.couleur, sx + 6, sx + sw - 6, sy + sh - 26, sh * 0.7, 22, sel + 3);
        final double dx = mx < 0 ? Math.sin(now / 1400) * 40 : mx - (sx + sw / 2.0);
        final double dy = my < 0 ? 0 : my - (sy + sh * 0.35);
        perso(g, c, look, null, Math.atan(dx / 60) * 0.6, 0.06 + Math.atan(dy / 120) * 0.12, poseMontre(c), sx - 10, sy + 2, sw + 20, sh - 20,
          Math.min(sh - 62, sw * 1.35), 12, now / 1000 + sel * 1.7);
        g.disableScissor();

        // Outfits: tabs, or one name between arrows when they don't fit
        final int oy = sy + sh - 17;
        if (!onglets)
        {
            g.fill(sx + 3, oy, sx + sw - 3, oy + 14, Effets.mix(0xFF2A1D14, c.couleur, 0.5));
            g.fill(sx + 3, oy + 13, sx + sw - 3, oy + 14, c.couleur);
            centre(g, NOMS_TENUES[look], sx + sw / 2.0, oy + 3, Palette.WHITE, false, false);
            for (int k = 0; k < 2; k++)
            {
                final String f = k == 0 ? "‹" : "›";
                final int d = k == 0 ? 2 : 1;
                final int fx = k == 0 ? sx + 3 : sx + sw - 17;
                final boolean u = zone(fx, oy, 14, 14, () -> {
                    clic();
                    look = (look + d) % 3;
                });
                if (u)
                {
                    g.fill(fx, oy, fx + 14, oy + 13, 0xFF4A3424);
                }
                texte(g, f, fx + 5, oy + 3, Palette.GOLD_TEXT);
            }
        }
        else
        {
            final int[] lg = new int[3];
            int somme = 0;
            for (int i = 0; i < 3; i++)
            {
                lg[i] = larg(NOMS_TENUES[i]) + 4;
                somme += lg[i];
            }
            final double reste = (sw - 6 - somme) / 3.0;
            int ox = sx + 3;
            for (int i = 0; i < 3; i++)
            {
                final int b = (int) Math.floor(lg[i] + reste);
                final int idx = i;
                final boolean s = zone(ox, oy, b, 14, () -> {
                    clic();
                    look = idx;
                });
                final boolean on = look == i;
                g.fill(ox, oy, ox + b - 1, oy + 14, on ? Effets.mix(0xFF2A1D14, c.couleur, 0.5) : s ? 0xFF4A3424 : 0xFF2A1D14);
                if (on)
                {
                    g.fill(ox, oy + 13, ox + b - 1, oy + 14, c.couleur);
                }
                centre(g, NOMS_TENUES[i], ox + (b - 1) / 2.0, oy + 3, on ? Palette.WHITE : 0xFFC9A877, false, false);
                if (s)
                {
                    tips = AIDE_TENUES[i];
                }
                ox += b;
            }
        }

        // Right column
        final int rx = sx + sw + 8;
        final int rw = x + w - 8 - rx;
        double cy = sy + 1;
        cy = para(g, c.phrase, rx, cy, rw, Palette.INK, false, false) + 2;
        int tx = rx;
        for (final String t : c.tags)
        {
            tx += puceC(g, tx, (int) cy, t, Effets.mix(Palette.PAPER_LIGHT, c.couleur, 0.28), Palette.INK) + 4;
        }
        cy += 15;
        // What must fit: the foot, the gift and the reminder; the spells get the rest
        final boolean serre = rw < 200;
        final String bt;
        final String bs;
        final Ui.State be;
        if (refus != null)
        {
            bt = "Refusé";
            bs = refus;
            be = Ui.State.BAD;
        }
        else
        {
            bt = RAPPEL[0];
            bs = serre ? "" : RAPPEL[1];
            be = Ui.State.OK;
        }
        final int hb = hautBandeau(rw, bt, insec(bs));
        final int yb = bas - 2 - hb;
        final int yk = yb - 4 - 20 - 11;
        final double dispo = yk - 3 - cy;
        final List<String> titres = new ArrayList<>();
        final List<List<ClasseRpg.Sort>> listes = new ArrayList<>();
        if (c.natif != null)
        {
            titres.add("DÈS MAINTENANT");
            listes.add(List.of(c.natif));
        }
        titres.add(c.natif != null ? "À LIER À TON ARME" : serre ? "DANS TON ARBRE (K)" : "DANS TON ARBRE DE COMPÉTENCES");
        listes.add(c.sorts);
        int nb = 0;
        for (final List<ClasseRpg.Sort> l : listes)
        {
            nb += l.size();
        }
        final boolean grand = dispo >= titres.size() * 11 + nb * 21;
        final int hl = grand ? (int) Math.min(24, Math.floor((dispo - titres.size() * 11) / nb)) : 19;
        for (int b = 0; b < titres.size(); b++)
        {
            titre(g, titres.get(b), rx, (int) cy, rw);
            cy += 11;
            final List<ClasseRpg.Sort> l = listes.get(b);
            for (int i = 0; i < l.size(); i++)
            {
                final ClasseRpg.Sort s = l.get(i);
                final boolean seul = i == l.size() - 1 && i % 2 == 0;
                final boolean deuxCol = !grand && l.size() > 1;
                final double bw = deuxCol && !seul ? (rw - 4) / 2.0 : rw;
                final double bx = rx + (deuxCol ? (i % 2) * (bw + 4) : 0);
                final boolean sur = dans(bx, cy, bw, hl - 1);
                if (sur)
                {
                    fill(g, bx - 2, cy - 1, bx + bw, cy + 17, Effets.alpha(Palette.CARD_HOVER, 0.7));
                }
                icone(g, s, (int) Math.round(bx), (int) Math.round(cy));
                if (grand)
                {
                    texte(g, s.nom(), bx + 20, cy - 1, Palette.INK, true, false);
                    texte(g, ajuste(s.description(), bw - 20, false), bx + 20, cy + 9, Palette.MUTED);
                }
                else
                {
                    final List<String> n = coupe(s.nom(), bw - 19, false);
                    final int lignes = Math.min(2, n.size());
                    for (int j = 0; j < lignes; j++)
                    {
                        texte(g, n.get(j), bx + 19, cy + (lignes > 1 ? -1 + j * 9 : 4), Palette.INK);
                    }
                    if (sur)
                    {
                        tips = s.nom() + "\n" + s.description();
                    }
                }
                if (!deuxCol || i % 2 == 1 || i == l.size() - 1)
                {
                    cy += hl;
                }
            }
            cy += grand ? 0 : 1;
        }
        titre(g, offert ? "ÉQUIPEMENT REÇU" : deja ? serre ? "EN DONJON OU À LA CITÉ" : "À TROUVER EN DONJON, OU À LA CITÉ" : "OFFERT TOUT DE SUITE", rx, yk, rw);
        for (int i = 0; i < kit.size(); i++)
        {
            slot(g, rx + i * 22, yk + 10, kit.get(i), deja);
        }
        if (deja && !offert)
        {
            final int px = rx + kit.size() * 22 + 5;
            if (rw > kit.size() * 22 + 5 + largPrix(total(c)))
            {
                prix(g, total(c), px, yk + 16, Palette.INK);
            }
        }
        bandeau(g, rx, yb, rw, be, bt, bs);

        final int by = y + h - 24;
        final String choisir = "Choisir : " + c.nom;
        final int aw = larg(choisir) + 22;
        if (deja)
        {
            bouton(g, x + w - 7 - 90, by, 90, 18, "Mon arbre", Ui.ButtonStyle.PRIMARY, true, () -> {
                clic();
                arbre();
            });
            texte(g, offert ? "Ton équipement de départ." : "Déjà reçu : " + recu.nom + ".", x + 8, by + 5, Palette.MUTED);
        }
        else
        {
            bouton(g, x + w - 7 - aw, by, aw, 18, choisir, Ui.ButtonStyle.PRIMARY, true, () -> {
                sonChoix();
                refus = null;
                va(Etat.CONFIRME);
            });
            bouton(g, x + w - 12 - aw - 62, by, 62, 18, "Plus tard", Ui.ButtonStyle.SECONDARY, true, this::plusTard);
        }
    }

    private void titre(final GuiGraphics g, final String s, final int rx, final int yy, final int rw)
    {
        texte(g, s, rx, yy, Palette.MUTED);
        final int l = larg(s);
        g.fill(rx + l + 5, yy + 4, rx + rw, yy + 5, Palette.RULE);
    }

    // ---------------------------------------------------------------- 3. confirmation

    private void confirme(final GuiGraphics g)
    {
        final double vraiX = mx;
        final double vraiY = my;
        mx = -999;
        my = -999;
        fiche(g);
        mx = vraiX;
        my = vraiY;
        zones.clear();
        tips = null;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(0, 0, gw, gh, 0x99000000);
        final ClasseRpg c = C[sel];
        final List<Piece> kit = kit(c);
        final int w = Math.min(250, gw - 24);
        final String t1 = "Un seul équipement est offert par joueur.";
        final String t2 = "Les autres classes restent ouvertes : leurs objets se trouvent dans les donjons ou s'achètent à la cité impériale.";
        final String q = "Prendre " + (c == ClasseRpg.ARCHER ? "l'équipement de l'Archer" : "l'équipement du " + c.nom) + " ?";
        final int hq = hautPara(q, w - 20, true);
        final int h1 = hautPara(t1, w - 20, false);
        final int h2 = hautPara(t2, w - 20, false);
        final int h = 10 + hq + 4 + 24 + h1 + 4 + h2 + 8 + 18 + 8;
        final double e = Effets.rebond(now() / 260);
        final int x = (gw - w) >> 1;
        final int y = (gh - h) >> 1;
        zone(0, 0, gw, gh, null);
        final float k = (float) (0.85 + 0.15 * e);
        g.pose().translate(gw / 2.0, gh / 2.0, 0);
        g.pose().scale(k, k, 1);
        g.pose().translate(-gw / 2.0, -gh / 2.0, 0);
        parchemin(g, x, y, x + w, y + h);
        double cy = para(g, q, x + 10, y + 9, w - 20, Palette.INK, true, true) + 4;
        final int kw = kit.size() * 22 - 2;
        for (int i = 0; i < kit.size(); i++)
        {
            slot(g, x + ((w - kw) >> 1) + i * 22, (int) cy, kit.get(i), false);
        }
        cy += 25;
        cy = para(g, t1, x + 10, cy, w - 20, Palette.INK, false, true) + 4;
        para(g, t2, x + 10, cy, w - 20, Palette.MUTED, false, true);
        final int by = y + h - 26;
        final int bw = (w - 24) >> 1;
        bouton(g, x + 10, by, bw, 18, "Je le prends", Ui.ButtonStyle.PRIMARY, attente == 0, this::choisir);
        bouton(g, x + 14 + bw, by, bw, 18, "Retour", Ui.ButtonStyle.SECONDARY, attente == 0, () -> {
            clic();
            va(Etat.FICHE);
        });
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- 4. the gift

    private void cadeau(final GuiGraphics g)
    {
        final ClasseRpg c = C[sel];
        final List<Piece> kit = kit(c);
        final double t = now() / 1000;
        sonsCadeau(t);
        final double u = t - COUP;
        final double mxe = gw / 2.0;
        final double a = Effets.doux(t / 0.4);
        final String nom = c.nom.toUpperCase(java.util.Locale.ROOT);
        final int kt = Math.min(gw >= 420 ? 3 : 2, (int) Math.floor((gw - 20.0) / larg(nom, true)));
        final double sol = gh - 91;
        final double hp = Math.min((sol - 30 - 8 * kt) / 1.13, 230);
        final double cyp = sol - hp * 0.5;
        g.fill(0, 0, gw, gh, Effets.alpha(0xFF0B0705, 0.82 * a));
        Effets.halo(g, mxe, cyp, gh * 0.75, c.couleur, 0.28 * a + (u > 0 ? 0.25 * Math.exp(-u * 1.5) : 0));
        if (u > 0)
        {
            Effets.rayons(g, mxe, cyp, gh * 0.8 * Effets.doux(u / 0.5), c.couleur, t, 0.55 + 0.3 * Math.exp(-u));
        }
        Effets.braises(g, t, c.couleur, mxe - hp * 0.7, mxe + hp * 0.7, sol, hp * 1.1, 30, 5);
        Effets.ellipse(g, mxe, sol, hp * 0.42, hp * 0.06, Effets.alpha(c.couleur, 0.25 * a));

        final boolean[] pieces = new boolean[5];
        // Kit order is head, chest, legs, feet, weapon; ORDRE is feet, legs, chest, head, weapon
        final int[] versKit = {3, 2, 1, 0, 4};
        for (int i = 0; i < ORDRE.length; i++)
        {
            pieces[versKit[i]] = t - (T0 + i * PAS + VOL) >= 0;
        }
        final double secoue = u > 0 ? Math.sin(u * 60) * 2.4 * Math.exp(-u * 7) : 0;
        final double gonfle = u > 0 ? 1 + 0.1 * Math.exp(-u * 5) : 1;
        final double yaw = u > 0 ? Math.sin(u * 1.1) * 0.4 : (1 - Effets.doux(t / COUP)) * 5 - 0.1;
        perso(g, c, 0, pieces, yaw, 0.08, u > 0 ? poseLeve(c) : Mannequin.Pose.REPOS, mxe - hp + secoue, sol + 20 - hp * 1.75, hp * 2, hp * 1.75,
          hp * gonfle, 20, t + sel * 1.7);

        final double[] cible = {0.06, 0.25, 0.55, 0.88, 0.45};
        final double[][] dep = {{-0.46, 0.4}, {0.46, 0.42}, {-0.5, -0.3}, {0.48, -0.34}, {0, -0.62}};
        for (int i = 0; i < ORDRE.length; i++)
        {
            final double d = (t - T0 - i * PAS) / VOL;
            final Piece k = kit.get(versKit[i]);
            final double tx = mxe + (i == 4 ? -hp * 0.18 : 0);
            final double ty = sol - hp * cible[i];
            final double sx = mxe + dep[i][0] * Math.min(gw, gh * 1.6);
            final double sy = gh / 2.0 + dep[i][1] * gh;
            if (d < -0.8 || d > 1)
            {
                if (d > 1)
                {
                    Effets.gerbe(g, t - (T0 + i * PAS + VOL), tx, ty, c.couleur, 26, i + 4, 0.5);
                }
                continue;
            }
            final double q = d < 0 ? 0 : d * d * d;
            final double px = sx + (tx - sx) * q;
            final double py = sy + (ty - sy) * q;
            final double z = 32 * (d < 0 ? Effets.rebond((d + 0.8) / 0.5) : 1 - 0.35 * q);
            Effets.halo(g, px, py, z * 0.9, c.couleur, 0.55);
            for (int n = 1; n < 6 && d > 0; n++)
            {
                final double qq = Math.pow(Math.max(0, d - n * 0.05), 3);
                Effets.fondu(g, 0.3 - n * 0.05, () -> Effets.objet(g, k.pile, sx + (tx - sx) * qq - z / 2, sy + (ty - sy) * qq - z / 2, z));
            }
            Effets.objet(g, k.pile, px - z / 2, py - z / 2, z);
        }
        if (u < 0)
        {
            return;
        }
        Effets.gerbe(g, u, mxe, cyp, c.couleur, 120, 9, 1.25);
        g.fill(0, 0, gw, gh, Effets.alpha(0xFFFFFFFF, 0.75 * Math.exp(-u * 9)));

        // Title
        final double e = Effets.rebond(u / 0.4);
        Effets.fondu(g, u / 0.2, () -> {
            final double ty = Math.max(21, Math.round((sol - hp * 1.13 - 8 * kt) / 2));
            centre(g, "TA CLASSE", mxe, ty - 16, Effets.mix(c.couleur, 0xFFFFFFFF, 0.5), false, true);
            final float s = (float) ((1.7 - 0.7 * e) * kt);
            g.pose().pushPose();
            g.pose().translate(mxe, ty + 4 * kt, 0);
            g.pose().scale(s, s, 1);
            g.pose().translate(-mxe, -(ty + 4 * kt), 0);
            centre(g, nom, mxe, ty + 4 * kt - 4, Palette.GOLD_TEXT, true, true);
            g.pose().popPose();
            final double l = Effets.doux((u - 0.2) / 0.5) * Math.min(130, gw * 0.36);
            fill(g, mxe - l, ty + 8 * kt + 3, mxe + l, ty + 8 * kt + 4, GOLD);
        });
        final double v = u - 0.7;
        if (v < 0)
        {
            return;
        }
        Effets.fondu(g, v / 0.3, () -> {
            final int kw = kit.size() * 22 - 2;
            final String t1 = "Équipement reçu";
            final String t2 = "Les autres classes restent à essayer.";
            final int w = Math.min(gw - 12, Math.max(kw + 20, Math.min(300, larg(t2) + 20)));
            final List<String> lignes = coupe(t2, w - 16, false);
            final int h = 6 + 11 + 22 + lignes.size() * 10 + 6;
            final int x = (int) Math.round(mxe - w / 2.0);
            final int y = gh - 28 - h + (int) Math.round((1 - Effets.doux(v / 0.35)) * 14);
            parchemin(g, x, y, x + w, y + h);
            centre(g, t1, mxe, y + 6, Palette.INK, true, false);
            for (int i = 0; i < kit.size(); i++)
            {
                slot(g, (int) Math.round(mxe - kw / 2.0) + i * 22, y + 17, kit.get(i), false);
            }
            for (int i = 0; i < lignes.size(); i++)
            {
                centre(g, lignes.get(i), mxe, y + 41 + i * 10, Palette.MUTED, false, false);
            }
            final int m = (int) mxe;
            bouton(g, m - 92, gh - 24, 104, 18, "Voir mon arbre", Ui.ButtonStyle.PRIMARY, v > 0.25, () -> {
                clic();
                arbre();
            });
            bouton(g, m + 16, gh - 24, 76, 18, "Jouer", Ui.ButtonStyle.SECONDARY, v > 0.25, this::jouer);
        });
    }
}
