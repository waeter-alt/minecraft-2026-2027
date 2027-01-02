package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.parts.BuildClientParts;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.rpg.classes.Effets;
import fr.kodistan.interregne.client.rpg.classes.Mannequin;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.ArenaBuildActionPayload;
import fr.kodistan.interregne.network.ArenaBuildActionPayload.Action;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The builds lent at the counter of an arena: the classes, a class's two builds, a build's sheet. A copy of the
 * validated mock-up (kits.modele.html), same measures in GUI pixels. The character on the left wears what is looked at,
 * otherwise what the player has on.
 * <p>
 * The server decides everything: a button only asks, and the burst, the padlock that goes and the outfit that changes
 * wait for its {@link ArenaBuildStatePayload}. Unlocking is offered on the card and on the sheet; equipping and
 * upgrading on the sheet only, where the player reads what it is.
 */
public final class EcranBuilds extends Screen
{
    public enum Niveau
    {
        CLASSES, BUILDS, FICHE
    }

    private static final ClasseRpg[] C = ClasseRpg.values();
    private static final int NUIT = 0xFF17110D;
    private static final int BRUN = 0xFF2A1D14;
    private static final int VIOLET = 0xFF6338A8;
    private static final int VIOLET_CLAIR = 0xFF9A6BE0;
    private static final int VIOLET_SURVOL = 0xFF7B49C9;
    private static final int BOUTON = 18;
    /** The header of the sheet's panel: an icon of 24, or of 16 where the panel is short. */
    private static final int H_TITRE = 38;
    private static final int H_TITRE_COURT = 28;
    private static final int PANNEAU_COURT = 200;
    /** The named list and its panel need this much room; with less, the list is icons only and the text takes the rest. */
    private static final int LISTE_L = 285;
    private static final int LISTE_H = 170;
    private static final int VIOLET_NIVEAU_2 = 0xFF6A3FB5;
    private static final double ANNONCE = 1.6;
    private static final long REFUS_MS = 4000;
    /** A request the server left unanswered: the buttons work again after this long. */
    private static final long ATTENTE_MS = 3000;
    private static final EquipmentSlot[] PORTE = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
      EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private record Zone(int x, int y, int w, int h, Runnable action)
    {
    }

    /** UiShot: nothing sent, the time stands still, one zone drawn as if the mouse were on it. */
    public record Pose(double ms, String survol, @Nullable ArenaBuildStatePayload.Resultat annonce)
    {
    }

    private static final Map<String, ArenaBuildItems.Tenue> TENUES = new HashMap<>();

    private List<ArenaBuildsPayload.Build> builds;
    private ArenaBuildStatePayload etat;
    private long etatRecu = Util.getMillis();
    @Nullable
    private final Pose pose;

    private Niveau niveau = Niveau.CLASSES;
    private ClasseRpg classe = ClasseRpg.ARCANE;
    private int rang;
    private int ligne;
    private double defile;
    private double defileMax;
    /** UiShot: the width the panel's texts were last checked at. */
    private int verifie;

    private long attente;
    private long debloqueA = Long.MIN_VALUE / 2;
    private long amelioreA = Long.MIN_VALUE / 2;
    private long changeA = Long.MIN_VALUE / 2;
    private long refusA = Long.MIN_VALUE / 2;
    private String vu = "";

    private final Map<ClasseRpg, Mannequin> vitrines = new HashMap<>();
    @Nullable
    private Mannequin perso;

    // Per frame
    private final List<Zone> zones = new ArrayList<>();
    private double mx;
    private double my;
    @Nullable
    private ArenaBuildsPayload.Build survol;
    private boolean apercu;
    private boolean reprise;
    @Nullable
    private String infobulle;

    private EcranBuilds(final List<ArenaBuildsPayload.Build> builds, final ArenaBuildStatePayload etat, @Nullable final Pose pose)
    {
        super(Component.translatable("interregne.arena.builds.title"));
        this.builds = builds;
        this.etat = etat;
        this.pose = pose;
    }

    /** The counter opens it, or sends the sheets again while it is open. */
    public static void ouvrir(final ArenaBuildsPayload payload)
    {
        if (Minecraft.getInstance().screen instanceof EcranBuilds ecran && ecran.pose == null)
        {
            ecran.builds = payload.builds();
            ecran.recevoir(payload.etat());
            return;
        }
        Minecraft.getInstance().setScreen(new EcranBuilds(payload.builds(), payload.etat(), null));
    }

    /** UiShot and its demo data: opened at one place, nothing sent to the server. */
    public static void figer(final ArenaBuildsPayload payload, final Niveau niveau, final ClasseRpg classe, final int rang, final int ligne, final Pose pose)
    {
        final EcranBuilds ecran = new EcranBuilds(payload.builds(), payload.etat(), pose);
        ecran.niveau = niveau;
        ecran.classe = classe;
        ecran.rang = rang;
        ecran.ligne = ligne;
        Minecraft.getInstance().setScreen(ecran);
    }

    /** The server's answer. */
    public void recevoir(final ArenaBuildStatePayload recu)
    {
        if (pose != null)
        {
            return;
        }
        etat = recu;
        attente = 0;
        final long t = Util.getMillis();
        etatRecu = t;
        switch (recu.resultat())
        {
            case DEBLOQUE ->
            {
                debloqueA = t;
                son(SoundEvents.PLAYER_LEVELUP, 1, 0.6F);
            }
            case AMELIORE ->
            {
                amelioreA = t;
                son(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2F, 0.6F);
            }
            case EQUIPE ->
            {
                changeA = t;
                son(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1, 1);
            }
            case RETIRE ->
            {
                changeA = t;
                son(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 1);
            }
            case REFUS ->
            {
                refusA = t;
                son(SoundEvents.VILLAGER_NO, 1, 0.6F);
            }
            case AUCUN ->
            {
            }
        }
    }

    // ---------------------------------------------------------------- state

    private double ms()
    {
        return pose != null ? pose.ms : Util.getMillis();
    }

    private double depuis(final long instant)
    {
        return pose != null ? 1e9 : Util.getMillis() - instant;
    }

    @Nullable
    private ArenaBuildsPayload.Build build(final ClasseRpg c, final int r)
    {
        return builds.stream().filter(b -> b.classe().equals(c.id) && b.rang() == r).findFirst().orElse(null);
    }

    @Nullable
    private ArenaBuildsPayload.Build porte()
    {
        return builds.stream().filter(b -> b.id().equals(etat.porte())).findFirst().orElse(null);
    }

    private boolean libre(final ClasseRpg c)
    {
        return builds.stream().anyMatch(b -> b.classe().equals(c.id) && etat.niveau(b.id()) > 0);
    }

    private static ClasseRpg classe(final ArenaBuildsPayload.Build b)
    {
        return Objects.requireNonNullElse(ClasseRpg.parId(b.classe()), ClasseRpg.ARCANE);
    }

    private int sortie()
    {
        return pose != null ? etat.sortieTicks() : (int) Math.max(0, etat.sortieTicks() - (Util.getMillis() - etatRecu) / 50);
    }

    private void va(final Niveau n)
    {
        niveau = n;
        ligne = 0;
        defile = 0;
    }

    private void demander(final Action action, final String build)
    {
        if (pose != null || Util.getMillis() - attente < ATTENTE_MS)
        {
            return;
        }
        attente = Util.getMillis();
        PacketDistributor.sendToServer(new ArenaBuildActionPayload(action, build));
    }

    private void quitter()
    {
        clic();
        if (pose == null)
        {
            // The server says in the chat if it refuses after all (a hit in between)
            PacketDistributor.sendToServer(new ArenaLeavePayload());
            onClose();
        }
    }

    private void retour()
    {
        clic();
        va(niveau == Niveau.FICHE ? Niveau.BUILDS : Niveau.CLASSES);
    }

    @Override
    public void tick()
    {
        if (pose == null && (!ClientArena.inArena() || ClientArena.isDead()))
        {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            for (int i = zones.size() - 1; i >= 0; i--)
            {
                final Zone z = zones.get(i);
                if (Ui.inside(mouseX, mouseY, z.x, z.y, z.w, z.h))
                {
                    z.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        defile = Mth.clamp(defile - scrollY * 10, 0, defileMax);
        return true;
    }

    @Override
    public boolean keyPressed(final int key, final int scanCode, final int modifiers)
    {
        // The inventory key goes back too, as on our other screens (FermerParInventaire)
        if (key == GLFW.GLFW_KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(key, scanCode))
        {
            if (niveau == Niveau.CLASSES)
            {
                onClose();
            }
            else
            {
                retour();
            }
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private static void son(final SoundEvent event, final float pitch, final float volume)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    private static void clic()
    {
        son(SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.5F);
    }

    private static void sonChoix()
    {
        son(SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 0.5F);
        son(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5F, 0.4F);
    }

    // ---------------------------------------------------------------- drawing helpers

    private static String t(final String cle, final Object... args)
    {
        return Component.translatable("interregne.arena.builds." + cle, args).getString();
    }

    private static Component gras(final String s)
    {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    private int larg(final String s, final boolean gras)
    {
        return gras ? font.width(gras(s)) : font.width(s);
    }

    private int larg(final String s)
    {
        return font.width(s);
    }

    private void texte(final GuiGraphics g, final String s, final int x, final int y, final int c, final boolean gras, final boolean ombre)
    {
        g.drawString(font, gras ? gras(s) : Component.literal(s), x, y, c, ombre);
    }

    private void texte(final GuiGraphics g, final String s, final int x, final int y, final int c)
    {
        texte(g, s, x, y, c, false, false);
    }

    private void centre(final GuiGraphics g, final String s, final int x, final int y, final int c, final boolean gras)
    {
        texte(g, s, Math.round(x - larg(s, gras) / 2F), y, c, gras, true);
    }

    /** By words, never cut. */
    private List<String> coupe(final String s, final int w, final boolean gras)
    {
        final List<String> lignes = new ArrayList<>();
        String l = "";
        for (final String mot : TexteRiche.insecables(s).split(" "))
        {
            final String e = l.isEmpty() ? mot : l + " " + mot;
            if (l.isEmpty() || larg(e, gras) <= w)
            {
                l = e;
            }
            else
            {
                lignes.add(l);
                l = mot;
            }
        }
        lignes.add(l);
        return lignes;
    }

    /**
     * A place to click, known to the test driver by its name.
     *
     * @return whether the mouse is on it
     */
    private boolean zone(final int x, final int y, final int w, final int h, final String nom, final boolean vue, final Runnable action)
    {
        zones.add(new Zone(x, y, w, h, action));
        if (vue)
        {
            PlayDriver.seen(nom, x, y, w, h, true);
        }
        return pose != null ? nom.equals(pose.survol) : Ui.inside(mx, my, x, y, w, h);
    }

    private boolean bouton(final GuiGraphics g, final int x, final int y, final int w, final String s, final Ui.ButtonStyle style, final boolean actif,
      final Runnable action)
    {
        final boolean sur = zone(x, y, w, BOUTON, s, false, actif ? action : () -> son(SoundEvents.VILLAGER_NO, 1, 0.4F));
        Ui.button(g, font, x, y, w, BOUTON, s, style, actif, sur);
        return sur;
    }

    /** The price in the button: purple when it can be paid, grey with « 32/50 » in red otherwise; without a town, what is missing. */
    private void achat(final GuiGraphics g, final int x, final int y, final int w, final String verbe, final int prix, final Action action,
      final String build)
    {
        final boolean gratuit = prix <= 0;
        if (!gratuit && !etat.ville())
        {
            bouton(g, x, y, w, t("join"), Ui.ButtonStyle.SECONDARY, false, () -> {
            });
            return;
        }
        final boolean payable = gratuit || etat.influence() >= prix;
        final String montant = gratuit ? "" : payable ? Integer.toString(prix) : etat.influence() + "/" + prix;
        final int lm = gratuit ? 0 : 11 + larg(montant);
        final boolean court = !gratuit && larg(verbe) + 6 + lm > w - 6;
        final int l = (court ? 0 : larg(verbe) + (gratuit ? 0 : 6)) + lm;
        final boolean sur = zone(x, y, w, BOUTON, verbe + " " + build, false, () -> {
            if (payable)
            {
                clic();
                demander(action, build);
            }
            else
            {
                son(SoundEvents.VILLAGER_NO, 1, 0.4F);
            }
        });
        PlayDriver.seen(verbe + " " + montant, x, y, w, BOUTON, payable);
        if (payable)
        {
            Ui.plate(g, x, y, x + w, y + BOUTON, sur ? VIOLET_SURVOL : VIOLET, Palette.EDGE, VIOLET_CLAIR);
        }
        else
        {
            Ui.plate(g, x, y, x + w, y + BOUTON, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        int tx = x + (w - l) / 2;
        final int ty = y + 5;
        if (!court)
        {
            texte(g, verbe, tx, ty, payable ? Palette.WHITE : Palette.MUTED, false, payable);
            tx += larg(verbe) + 6;
        }
        if (!gratuit)
        {
            Ui.influence(g, tx, ty - 1, 10);
            texte(g, montant, tx + 11, ty, payable ? Palette.WHITE : Palette.RED, false, payable);
        }
    }

    private static void etoiles(final GuiGraphics g, final int x, final int y, final int n)
    {
        for (int i = 0; i < ArenaBuild.NIVEAU_MAX; i++)
        {
            final int c = i < n ? Dessin.GOLD : 0xFF6B5A48;
            final int q = x + i * 9;
            g.fill(q + 3, y, q + 4, y + 7, c);
            g.fill(q, y + 3, q + 7, y + 4, c);
            g.fill(q + 2, y + 1, q + 5, y + 6, c);
            g.fill(q + 1, y + 2, q + 6, y + 5, c);
        }
    }

    /** The mock-up's big padlock, 10 by 13 before its scale. */
    private static void cadenas(final GuiGraphics g, final float x, final float y, final float k)
    {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.renderOutline(1, -1, 8, 7, BRUN);
        g.renderOutline(3, 1, 4, 5, BRUN);
        g.renderOutline(2, 0, 6, 6, 0xFFF4EFE4);
        g.fill(0, 4, 10, 12, BRUN);
        g.fill(1, 5, 9, 11, Dessin.GOLD);
        g.fill(4, 7, 6, 9, BRUN);
        g.pose().popPose();
    }

    static void icone(final GuiGraphics g, final String sort, final int x, final int y, final int taille)
    {
        // Our copies of a bonus of the skill tree (arene/<its path>_n1 or _n2) have no picture of their own
        final ResourceLocation id = ResourceLocation.parse(sort.replaceFirst("^interregne:arene/(.+)_n\\d$", "skill_tree_rpgs:$1"));
        g.blit(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/spell/" + id.getPath() + ".png"), x, y, taille, taille, 0, 0, 1, 1, 1, 1);
    }

    private static ArenaBuildItems.Tenue tenue(final ClasseRpg c, final int niveau)
    {
        return TENUES.computeIfAbsent(c.id + niveau, k -> ArenaBuildItems.apparence(c, niveau));
    }

    private static Mannequin.Pose geste(final ClasseRpg c)
    {
        return c.nbArmes > 1 ? Mannequin.Pose.MONTRE_DEUX : c == ClasseRpg.ARCHER ? Mannequin.Pose.MONTRE_ARC : Mannequin.Pose.MONTRE;
    }

    @Nullable
    private Mannequin vitrine(final ClasseRpg c)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : vitrines.computeIfAbsent(c, k -> new Mannequin(mc.level));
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
        survol = null;
        apercu = false;
        reprise = false;
        infobulle = null;
        mx = mouseX;
        my = mouseY;
        final ArenaBuildsPayload.Build ouvert = build(classe, rang);
        final Niveau n = niveau == Niveau.FICHE && ouvert == null ? Niveau.BUILDS : niveau;
        final boolean fiche = n == Niveau.FICHE;

        g.fill(0, 0, width, height, 0x88000000);
        final int w = Math.min(width - 12, 560);
        final int h = Math.min(height - 12, 286);
        final int x = (width - w) >> 1;
        final int y = (height - h) >> 1;
        final String titre = n == Niveau.CLASSES ? t("title") : fiche ? t("title.build", classe.nom, TextesFiche.nom(ouvert)) : classe.nom;
        fenetre(g, x, y, w, h, titre, n != Niveau.CLASSES);

        final boolean kit = !etat.porte().isEmpty();
        // On the sheet the character gives way to the named list and its text
        final int sw = !fiche ? (int) Math.round(Mth.clamp(w * 0.29, 104, 150)) : w < 400 ? 70 : (int) Mth.clamp(Math.min(Math.round(w * 0.29), w - 332), 96, 150);
        final int sx = x + 6;
        final int sy = y + 24;
        final int bas = y + h - 6;
        final int rx = sx + sw + 7;
        final int rw = x + w - 7 - rx;
        final boolean sortie = n == Niveau.CLASSES;
        final int sh = bas - sy - (kit ? BOUTON + 3 : 0) - (sortie ? BOUTON + 3 : 0);

        switch (n)
        {
            case CLASSES -> classes(g, rx, sy, rw, bas - sy);
            case BUILDS -> builds(g, rx, sy, rw, bas - sy);
            case FICHE -> fiche(g, ouvert, rx, sy, rw, bas - sy - BOUTON - 6);
        }
        int by = bas - BOUTON;
        Runnable boutons = () -> {
        };
        if (sortie)
        {
            final int ly = by;
            by -= BOUTON + 3;
            boutons = () -> {
                final int attend = sortie();
                if (bouton(g, sx, ly, sw, attend == 0 ? t("leave") : t("leave.wait", (attend + 19) / 20), Ui.ButtonStyle.SECONDARY, attend == 0, this::quitter) && attend > 0)
                {
                    infobulle = ArenaLeavePayload.leaveLocked((attend + 19) / 20);
                }
            };
        }
        if (kit)
        {
            reprise = bouton(g, sx, by, sw, t(larg(t("remove")) > sw - 6 ? "remove.short" : "remove"), Ui.ButtonStyle.SECONDARY, true,
              () -> demander(Action.RETIRER, ""));
        }
        boutons.run();

        // Known before the buttons are drawn: « Améliorer » under the mouse dresses the character for level 2
        if (fiche && etat.niveau(ouvert.id()) == 1)
        {
            final int bw = Math.min(118, (rw - 6) >> 1);
            apercu = pose != null ? (t("upgrade") + " " + ouvert.id()).equals(pose.survol)
              : Ui.inside(mx, my, rx + rw - 2 * bw - 6, bas - BOUTON, bw, BOUTON);
        }
        personnage(g, n, ouvert, sx, sy, sw, sh);
        if (fiche)
        {
            if (etat.niveau(ouvert.id()) == 0)
            {
                Terne.terne(g, x + 2, y + 20, w - 4, h - 22, 0.82, 0.2);
                cadenas(g, sx + sw / 2F - 15, sy + (sh >> 1) - 18, 3);
            }
            actions(g, ouvert, rx, bas - BOUTON, rw);
        }

        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        refus(g, rx, sy, rw);
        annonces(g, rx + rw / 2, sy);
        g.pose().popPose();
        if (infobulle != null)
        {
            g.renderTooltip(font, font.split(Component.literal(infobulle), 200), mouseX, mouseY);
        }
    }

    private void fenetre(final GuiGraphics g, final int x, final int y, final int w, final int h, final String titre, final boolean retour)
    {
        Ui.plate(g, x, y, x + w, y + h, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        g.fill(x + 2, y + 2, x + w - 2, y + 19, Palette.LEATHER);
        g.fill(x + 2, y + 19, x + w - 2, y + 20, Dessin.GOLD_DARK);
        int tx = x + 8;
        if (retour)
        {
            final boolean s = zone(x + 4, y + 3, 15, 15, "‹", true, this::retour);
            texte(g, "‹", x + 9, y + 7, s ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
            tx += 14;
        }
        texte(g, titre, tx, y + 7, Palette.GOLD_TEXT, true, true);
        final boolean s = zone(x + w - 18, y + 3, 15, 15, "✕", true, () -> {
            clic();
            onClose();
        });
        texte(g, "✕", x + w - 13, y + 7, s ? Palette.WHITE : Palette.GOLD_TEXT, false, true);
        // Without a town there is no Influence to show: the buttons say so
        if (etat.ville())
        {
            final String v = Long.toString(etat.influence());
            final int vx = x + w - 26 - larg(v);
            texte(g, v, vx, y + 7, Palette.WHITE, false, true);
            Ui.influence(g, vx - 12, y + 6, 10);
        }
    }

    private void refus(final GuiGraphics g, final int x, final int y, final int w)
    {
        if (etat.refus().isPresent() && depuis(refusA) < REFUS_MS)
        {
            final String s = etat.refus().get().getString();
            final int l = Math.min(w, larg(s) + 8);
            Ui.notice(g, font, x + (w - l) / 2, y + 4, l, s, Ui.State.BAD);
        }
    }

    private void annonces(final GuiGraphics g, final int m, final int sy)
    {
        final boolean fige = pose != null && pose.annonce != null;
        annonce(g, fige && pose.annonce == ArenaBuildStatePayload.Resultat.DEBLOQUE ? 0.5 : depuis(debloqueA) / 1000, t("burst.unlocked"), classe.couleur, m, sy);
        annonce(g, fige && pose.annonce == ArenaBuildStatePayload.Resultat.AMELIORE ? 0.5 : depuis(amelioreA) / 1000, t("burst.level2"), Dessin.GOLD, m, sy);
    }

    private void annonce(final GuiGraphics g, final double q, final String mot, final int couleur, final int m, final int sy)
    {
        if (q < 0 || q >= ANNONCE)
        {
            return;
        }
        Effets.gerbe(g, q, m, sy + 90, couleur, 120, 9, 1.2);
        g.fill(0, 0, width, height, Effets.alpha(0xFFFFFFFF, 0.5 * Math.exp(-q * 9)));
        Effets.fondu(g, q < 1.1 ? 1 : (ANNONCE - q) / 0.5, () -> {
            final float k = (float) ((1.6 - 0.6 * Effets.rebond(q / 0.35)) * 3);
            g.pose().pushPose();
            g.pose().translate(m, sy + 84, 0);
            g.pose().scale(k, k, 1);
            centre(g, mot, 0, -4, Dessin.GOLD, true);
            g.pose().popPose();
        });
    }

    // ---------------------------------------------------------------- the character

    private List<ItemStack> mesPiles()
    {
        if (!etat.perso().isEmpty())
        {
            return etat.perso();
        }
        final LocalPlayer moi = Minecraft.getInstance().player;
        final List<ItemStack> piles = new ArrayList<>();
        // Under a build, what the player wears is the build: an empty list says he has nothing of his own
        for (final EquipmentSlot slot : PORTE)
        {
            piles.add(moi == null || !etat.porte().isEmpty() ? ItemStack.EMPTY : moi.getItemBySlot(slot));
        }
        return piles;
    }

    private void personnage(final GuiGraphics g, final Niveau n, @Nullable final ArenaBuildsPayload.Build ouvert, final int sx, final int sy, final int sw,
      final int sh)
    {
        final boolean fiche = n == Niveau.FICHE;
        final ArenaBuildsPayload.Build porte = porte();
        ArenaBuildsPayload.Build v = fiche ? ouvert : survol;
        if (v == null)
        {
            v = n == Niveau.BUILDS && (porte == null || classe(porte) != classe) ? build(classe, 0) : porte;
        }
        if (reprise)
        {
            v = null;
        }
        final int nv = v == null ? 0 : etat.niveau(v.id());
        final boolean ferme = v != null && nv == 0;
        final int couleur = v == null ? Dessin.GOLD_DARK : classe(v).couleur;
        final int vetu = fiche && apercu ? 2 : Math.max(1, nv);

        final Minecraft mc = Minecraft.getInstance();
        if (perso == null && mc.level != null)
        {
            perso = new Mannequin(mc.level);
        }
        final String id = v == null ? "" : v.classe() + vetu;
        if (!id.equals(vu))
        {
            vu = id;
            changeA = Math.max(changeA, Util.getMillis() - 400);
        }
        final double eclat = Math.max(1 - Effets.doux(depuis(changeA) / 700), 1 - Effets.doux(depuis(amelioreA) / 900));

        Ui.plate(g, sx, sy, sx + sw, sy + sh, NUIT, Palette.EDGE, 0xFF3A2A1E);
        Effets.scene(g, sx + 2, sy + 2, sw - 4, sh - 18, couleur, 1);
        g.enableScissor(sx + 2, sy + 2, sx + sw - 2, sy + sh - 16);
        if (!ferme)
        {
            Effets.braises(g, ms() / 1000, couleur, sx + 6, sx + sw - 6, sy + sh - 24, sh * 0.7, 20, 4);
        }
        if (perso != null)
        {
            final Mannequin.Pose geste;
            if (v == null)
            {
                final List<ItemStack> piles = mesPiles();
                perso.habiller(piles.subList(0, 4), piles.get(4), piles.get(5));
                geste = piles.get(4).isEmpty() ? Mannequin.Pose.REPOS : Mannequin.Pose.MONTRE;
            }
            else
            {
                final ArenaBuildItems.Tenue tenue = tenue(classe(v), vetu);
                perso.habiller(tenue.armure(), tenue.main(), tenue.gauche());
                geste = geste(classe(v));
            }
            final double dx = pose != null ? -25 : mx - (sx + sw / 2.0);
            perso.eclairer(eclat);
            perso.dessiner(g, sx + sw / 2.0, sy + sh - 28, Math.min(sh - 56, sw * 1.3), Math.atan(dx / 90) * 0.55, 0.06, geste, ms() / 1000 % 3600);
            perso.eclairer(0);
        }
        g.disableScissor();
        // « Améliorer » under the mouse: the outfit shown is level 2's, and so is its name
        final boolean futur = fiche && apercu;
        g.fill(sx + 2, sy + sh - 16, sx + sw - 2, sy + sh - 2, futur ? VIOLET_NIVEAU_2 : Effets.mix(BRUN, couleur, 0.4));
        if (ferme && !fiche)
        {
            Terne.terne(g, sx + 1, sy + 1, sw - 2, sh - 2, 1, 0.32);
            cadenas(g, sx + sw / 2F - 15, sy + (sh >> 1) - 18, 3);
        }
        final String nom = v == null ? t("own") : !fiche ? classe(v).court + " " + TextesFiche.nom(v).toLowerCase(java.util.Locale.ROOT)
          : nv > 0 ? t("level", vetu) : t("locked");
        // The longest names leave no room for the stars: the stars go, the name stays whole
        final boolean etoile = nv > 0 && larg(nom) + 20 <= sw - 6;
        centre(g, nom, sx + sw / 2 - (etoile ? 10 : 0), sy + sh - 13, ferme ? 0xFFB5AEA4 : Palette.WHITE, false);
        if (etoile)
        {
            etoiles(g, Math.round(sx + sw / 2F + larg(nom) / 2F - 5), sy + sh - 13, fiche ? vetu : nv);
        }
    }

    // ---------------------------------------------------------------- 1. the classes

    private void classes(final GuiGraphics g, final int x, final int y, final int w, final int h)
    {
        final int ecart = 4;
        final double cw = (w - 3.0 * ecart) / 4;
        final int ch = (h - ecart) / 2;
        final ArenaBuildsPayload.Build porte = porte();
        for (int i = 0; i < C.length; i++)
        {
            final ClasseRpg c = C[i];
            final int px = (int) Math.round(x + (i % 4) * (cw + ecart));
            final int py = y + (i / 4) * (ch + ecart);
            final int pw = (int) Math.round(cw);
            final boolean ok = libre(c);
            final boolean s = zone(px, py, pw, ch, c.court, true, () -> {
                sonChoix();
                classe = c;
                rang = 0;
                va(Niveau.BUILDS);
            });
            if (s)
            {
                final ArenaBuildsPayload.Build un = build(c, 0);
                survol = un != null && ok && etat.niveau(un.id()) == 0 ? build(c, 1) : un;
            }
            Ui.plate(g, px, py, px + pw, py + ch, NUIT, s ? Dessin.GOLD : Palette.EDGE, 0xFF3A2A1E);
            Effets.scene(g, px + 2, py + 2, pw - 4, ch - 17, c.couleur, s || ok ? 1 : 0);
            final Mannequin m = vitrine(c);
            if (m != null)
            {
                final double hp = (ch - 17) * 1.35;
                final ArenaBuildsPayload.Build premier = build(c, 0);
                final ArenaBuildItems.Tenue tenue = tenue(c, premier == null ? 1 : Math.max(1, etat.niveau(premier.id())));
                m.habiller(tenue.armure(), tenue.main(), tenue.gauche());
                g.enableScissor(px + 2, py + 2, px + pw - 2, py + ch - 15);
                m.dessiner(g, px + pw / 2.0, py + 5 + hp * 1.13, hp * (s ? 1.05 : 1), s ? Math.sin(ms() / 500) * 0.35 : 0.3 - 0.08 * (i % 3), 0.06, geste(c),
                  ms() / 1000 % 3600 + i * 1.7);
                g.disableScissor();
            }
            g.fill(px + 2, py + ch - 15, px + pw - 2, py + ch - 2, ok ? Effets.mix(BRUN, c.couleur, 0.45) : BRUN);
            if (!ok)
            {
                Terne.terne(g, px + 1, py + 1, pw - 2, ch - 2, 1, s ? 0.3 : 0.52);
                cadenas(g, px + pw / 2F - 10, py + (ch - 17) / 2F - 10, 2);
            }
            centre(g, c.court, px + pw / 2, py + ch - 12, ok ? Palette.WHITE : s ? 0xFFD8D2C8 : 0xFF9A938A, larg(c.court, true) < pw - 6);
            if (porte != null && classe(porte) == c)
            {
                Ui.chip(g, font, px + 4, py + 4, t("equipped"), Ui.State.OK);
            }
        }
    }

    // ---------------------------------------------------------------- 2. a class's builds

    private static String fort(final ArenaBuildsPayload.Build b)
    {
        return "{H:" + t("strong") + "} : " + TextesFiche.fort(b);
    }

    private static String faible(final ArenaBuildsPayload.Build b)
    {
        return "{D:" + t("weak") + "} : " + TextesFiche.faible(b);
    }

    private void builds(final GuiGraphics g, final int x, final int y, final int w, final int h)
    {
        final List<ArenaBuildsPayload.Build> deux = new ArrayList<>();
        for (int r = 0; r < 2; r++)
        {
            final ArenaBuildsPayload.Build b = build(classe, r);
            if (b != null)
            {
                deux.add(b);
            }
        }
        final int ecart = 6;
        final int cw = (w - ecart) / 2;
        final int lt = cw - 14;
        final int pied = deux.stream().anyMatch(b -> etat.niveau(b.id()) == 0) ? BOUTON + 4
          : deux.stream().anyMatch(b -> b.id().equals(etat.porte())) ? 14 : 0;
        // Both cards keep their lines level: each block is as tall as the taller of the two
        int hTags = 0;
        int hFort = 0;
        int hFaible = 0;
        for (final ArenaBuildsPayload.Build b : deux)
        {
            hTags = Math.max(hTags, 10 * coupe(TextesFiche.etiquettes(b), lt, false).size());
            hFort = Math.max(hFort, TexteRiche.hauteur(font, fort(b), lt));
            hFaible = Math.max(hFaible, TexteRiche.hauteur(font, faible(b), lt));
        }
        final int yTags = y + 31;
        final int yFort = yTags + hTags + 3;
        final int yFaible = yFort + hFort + 3;
        final int ySorts = yFaible + hFaible + 6;
        int pas = 21;
        boolean serre = lt < 110;
        for (final ArenaBuildsPayload.Build b : deux)
        {
            pas = Math.min(pas, (y + h - 6 - pied - ySorts) / Math.max(1, sorts(b).size()));
        }
        int ti = Math.min(16, pas - 2);
        // Lines too close for a name on two rows: the icons shrink first, and only then the names go
        if (pas < 18)
        {
            for (final ArenaBuildsPayload.Build b : deux)
            {
                for (final Entree e : sorts(b))
                {
                    ti = Math.min(ti, lt - 6 - larg(TextesFiche.nom(e)));
                }
            }
            serre |= pas < 11 || ti < 8;
        }
        for (int i = 0; i < deux.size(); i++)
        {
            final ArenaBuildsPayload.Build b = deux.get(i);
            final int px = x + i * (cw + ecart);
            final int n = etat.niveau(b.id());
            final boolean porte = b.id().equals(etat.porte());
            final String nom = TextesFiche.nom(b);
            final boolean s = zone(px, y, cw, h, nom, true, () -> {
                sonChoix();
                rang = b.rang();
                va(Niveau.FICHE);
            });
            if (s)
            {
                survol = b;
            }
            Ui.card(g, px, y, cw, h, porte, s, false);
            g.fill(px + 2, y + 2, px + cw - 2, y + 24, Effets.mix(BRUN, classe.couleur, 0.42));
            g.fill(px + 2, y + 24, px + cw - 2, y + 25, classe.couleur);
            int ty = yTags;
            for (final String l : coupe(TextesFiche.etiquettes(b), lt, false))
            {
                texte(g, l, px + 7, ty, Palette.MUTED);
                ty += 10;
            }
            TexteRiche.dessiner(g, font, fort(b), px + 7, yFort, lt, Palette.INK);
            TexteRiche.dessiner(g, font, faible(b), px + 7, yFaible, lt, Palette.INK);
            final List<Entree> sorts = sorts(b);
            for (int j = 0; j < sorts.size(); j++)
            {
                if (serre)
                {
                    icone(g, sorts.get(j).sort(), px + 7 + j * 19, ySorts, 16);
                    continue;
                }
                final int ly = ySorts + j * pas;
                icone(g, sorts.get(j).sort(), px + 7, ly, ti);
                final List<String> lignes = coupe(TextesFiche.nom(sorts.get(j)), lt - ti - 6, false);
                for (int k = 0; k < lignes.size(); k++)
                {
                    texte(g, lignes.get(k), px + 12 + ti, ly + (lignes.size() == 1 ? (ti - 8) >> 1 : -1 + k * 9), Palette.INK);
                }
            }
            if (n == 0)
            {
                Terne.terne(g, px + 1, y + 1, cw - 2, h - 2, 1, s ? 0.22 : 0.42);
                cadenas(g, px + cw - 21, y + 4, 1.5F);
                if (s)
                {
                    g.renderOutline(px + 1, y + 1, cw - 2, h - 2, Dessin.GOLD);
                }
            }
            centre(g, nom, px + cw / 2 - (n > 0 ? 10 : 0), y + 9, n > 0 ? Palette.WHITE : 0xFFC9C2B8, true);
            if (n > 0)
            {
                etoiles(g, Math.round(px + cw / 2F + larg(nom, true) / 2F - 5), y + 9, n);
            }
            else
            {
                achat(g, px + 6, y + h - 6 - BOUTON, cw - 12, t("unlock"), etat.prixDebloquer(), Action.DEBLOQUER, b.id());
            }
            if (porte)
            {
                final int l = larg(t("equipped")) + 8;
                Ui.chip(g, font, px + cw - l - 6, y + h - 17, t("equipped"), Ui.State.OK);
            }
        }
    }

    private static List<Entree> sorts(final ArenaBuildsPayload.Build b)
    {
        return b.entrees().stream().filter(e -> e.genre() == Genre.SORT).toList();
    }

    // ---------------------------------------------------------------- 3. the sheet

    private void fiche(final GuiGraphics g, final ArenaBuildsPayload.Build b, final int x, final int y, final int w, final int h)
    {
        final boolean ameliore = etat.niveau(b.id()) >= 2;
        final List<Entree> entrees = b.entrees();
        if (entrees.isEmpty())
        {
            return;
        }
        final boolean large = w >= LISTE_L && h >= LISTE_H;
        final int lw = !large ? 22 : w >= 310 ? 124 : w >= 295 ? 105 : 100;
        final int pas = Math.min(23, (h - (large ? 26 : 8)) / entrees.size());
        int cy = y;
        for (int i = 0; i < entrees.size(); i++)
        {
            final Entree e = entrees.get(i);
            final boolean sort = e.genre() == Genre.SORT;
            if (i == 0 || sort != (entrees.get(i - 1).genre() == Genre.SORT))
            {
                cy += i == 0 ? 0 : large ? 2 : 8;
                if (large)
                {
                    final String titre = t(sort ? "spells" : "bonuses");
                    texte(g, titre, x + 1, cy + 1, Palette.MUTED);
                    g.fill(x + larg(titre) + 6, cy + 5, x + lw, cy + 6, Palette.RULE);
                    cy += 12;
                }
            }
            final int index = i;
            final boolean s = zone(x, cy, lw, pas - 1, TextesFiche.nom(e), true, () -> choisir(index));
            if (s && ligne != i)
            {
                ligne = i;
                defile = 0;
            }
            if (ligne == i)
            {
                Ui.plate(g, x, cy, x + lw, cy + pas - 1, Palette.CARD_HOVER, Dessin.GOLD_DARK, Palette.CARD_HOVER);
            }
            final int ti = Math.min(16, pas - 4);
            final int iy = cy + ((pas - 1 - ti) >> 1);
            final boolean gris = e.genre() == Genre.BONUS_AJOUTE && !ameliore;
            icone(g, e.sort(), x + 3, iy, ti);
            if (gris)
            {
                Terne.terne(g, x + 3, iy, ti, ti, 1, 0.35);
            }
            if (large)
            {
                final List<String> lignes = coupe(TextesFiche.nom(e), lw - ti - 9, false);
                final int m = cy + ((pas - 1) >> 1);
                for (int j = 0; j < lignes.size(); j++)
                {
                    texte(g, lignes.get(j), x + ti + 7, m - (lignes.size() > 1 ? 8 : 4) + j * 8, gris ? Palette.MUTED : Palette.INK);
                }
            }
            cy += pas;
        }
        final Entree e = entrees.get(Math.min(ligne, entrees.size() - 1));
        if (pose != null && verifie != width)
        {
            verifie = width;
            verifier(w - lw - 6, h);
        }
        panneau(g, b, e, ameliore, x + lw + 6, y, w - lw - 6, h);
    }

    private void choisir(final int i)
    {
        sonChoix();
        ligne = i;
        defile = 0;
    }

    /** What the panel says of a line, and the height it takes. */
    private record Contenu(int hTitre, List<String[]> stats, String corps, List<TextesFiche.Gain> gains, String plus, int hCadre, int total)
    {
    }

    private Contenu contenu(final ArenaBuildsPayload.Build b, final Entree e, final boolean ameliore, final int pw, final int h)
    {
        final int hTitre = h < PANNEAU_COURT ? H_TITRE_COURT : H_TITRE;
        final int lt = pw - 16;
        final boolean ajoute = e.genre() == Genre.BONUS_AJOUTE;
        final int niveauTexte = ameliore || ajoute ? 2 : 1;
        final List<TextesFiche.Gain> gains = ameliore || ajoute ? List.of() : TextesFiche.gains(e);
        final String plus = ajoute ? ameliore ? "" : t("improvement.bonus") : TextesFiche.amelioration(e);
        final String corps = TextesFiche.texte(b, e, niveauTexte);
        final List<String[]> stats = TextesFiche.bandeau(e, niveauTexte);
        int hStats = 0;
        int tx = 0;
        for (final String[] s : stats)
        {
            final int l = larg(s[0]) + 4 + larg(s[1]);
            if (hStats == 0 || tx + l > lt)
            {
                hStats += 11;
                tx = 0;
            }
            tx += l + 12;
        }
        final int hCorps = (stats.isEmpty() ? 0 : hStats + 2) + 6 + TexteRiche.hauteur(font, corps, lt);
        final int hCadre = gains.isEmpty() && plus.isEmpty() ? 0
          : 19 + gains.size() * 12 + (plus.isEmpty() ? 0 : TexteRiche.hauteur(font, plus, pw - 24) + 1);
        return new Contenu(hTitre, stats, corps, gains, plus, hCadre, hTitre + hCorps + (hCadre == 0 ? 4 : hCadre + 9));
    }

    /** UiShot: one capture shows one line; the log says which of the others would have to scroll at this size. */
    private void verifier(final int pw, final int h)
    {
        int trop = 0;
        for (final ArenaBuildsPayload.Build b : builds)
        {
            for (final Entree e : b.entrees())
            {
                for (final boolean ameliore : new boolean[] {false, true})
                {
                    final int total = contenu(b, e, ameliore, pw, h).total;
                    if (total > h)
                    {
                        trop++;
                        InterregneMod.LOGGER.warn("[builds] {} {} niveau {} : {} px dans un panneau de {} x {}", b.id(), TextesFiche.nom(e), ameliore ? 2 : 1, total,
                          pw, h);
                    }
                }
            }
        }
        InterregneMod.LOGGER.info("[builds] écran {}x{}, panneau {}x{} : {} textes à faire défiler sur {}", width, height, pw, h, trop,
          builds.stream().mapToInt(b -> b.entrees().size() * 2).sum());
    }

    /** The chosen spell: its header, what it does, and what level 2 adds, apart, purple like the button that buys it. */
    private void panneau(final GuiGraphics g, final ArenaBuildsPayload.Build b, final Entree e, final boolean ameliore, final int px, final int y, final int pw,
      final int h)
    {
        final int lt = pw - 16;
        final Contenu c = contenu(b, e, ameliore, pw, h);
        final boolean ajoute = e.genre() == Genre.BONUS_AJOUTE;
        final int total = c.total;
        defileMax = Math.max(0, total - h);
        defile = Mth.clamp(defile, 0, defileMax);

        Ui.plate(g, px, y, px + pw, y + h, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        g.enableScissor(px + 1, y + 1, px + pw - 1, y + h - 1);
        final int y0 = y - (int) Math.round(defile);
        final int ti = c.hTitre == H_TITRE ? 24 : 16;
        final int iy = y0 + (c.hTitre - ti) / 2 + (ti == 24 ? 1 : -1);
        icone(g, e.sort(), px + 8, iy, ti);
        if (ajoute && !ameliore && defile == 0)
        {
            Terne.terne(g, px + 8, iy, ti, ti, 1, 0.3);
        }
        final List<String> nom = coupe(TextesFiche.nom(e), lt - ti - 7, true);
        for (int i = 0; i < nom.size(); i++)
        {
            texte(g, nom.get(i), px + 15 + ti, iy + ti / 2 - (nom.size() > 1 ? 11 : 5) + i * 11, Palette.INK, true, false);
        }
        int ty = y0 + c.hTitre;
        int tx = 0;
        boolean premier = true;
        for (final String[] s : c.stats)
        {
            final int l = larg(s[0]) + 4 + larg(s[1]);
            if (!premier && tx + l > lt)
            {
                tx = 0;
                ty += 11;
            }
            premier = false;
            texte(g, s[0], px + 8 + tx, ty, Palette.MUTED);
            texte(g, s[1], px + 8 + tx + larg(s[0]) + 4, ty, Palette.INK);
            tx += l + 12;
        }
        ty += c.stats.isEmpty() ? 0 : 13;
        g.fill(px + 8, ty, px + pw - 8, ty + 1, Palette.RULE);
        ty = TexteRiche.dessiner(g, font, c.corps, px + 8, ty + 6, lt, Palette.INK);
        if (c.hCadre > 0)
        {
            cadre(g, c.gains, c.plus, ameliore, px + 5, Math.max(ty + 4, y0 + Math.max(h, total) - 5 - c.hCadre), pw - 10, c.hCadre);
        }
        g.disableScissor();
        if (defileMax > 0)
        {
            final int barre = Math.max(12, h * h / total);
            final int by = y + 2 + (int) Math.round((h - 4 - barre) * defile / defileMax);
            g.fill(px + pw - 4, by, px + pw - 2, by + barre, Palette.RULE);
        }
    }

    private void cadre(final GuiGraphics g, final List<TextesFiche.Gain> gains, final String plus, final boolean acquis, final int x, final int y, final int w,
      final int h)
    {
        final int fort = acquis ? TexteRiche.VALEUR : VIOLET;
        final int doux = acquis ? 0xFFFBEBC0 : 0xFFE6DAF5;
        final int titre = acquis ? Dessin.GOLD : Palette.WHITE;
        Ui.plate(g, x, y, x + w, y + h, doux, fort, doux);
        g.fill(x + 1, y + 1, x + w - 1, y + 13, fort);
        if (acquis)
        {
            Dessin.coche(g, x + 10, y + 7, 1, titre);
        }
        else
        {
            g.fill(x + 10, y + 3, x + 11, y + 10, titre);
            g.fill(x + 9, y + 4, x + 12, y + 5, titre);
            g.fill(x + 8, y + 5, x + 13, y + 6, titre);
        }
        texte(g, t(acquis ? "improved" : "improvement"), x + 18, y + 3, titre, true, true);
        int ly = y + 17;
        for (final TextesFiche.Gain gain : gains)
        {
            int tx = x + 7;
            texte(g, gain.libelle(), tx, ly, Palette.INK);
            tx += larg(gain.libelle()) + 5;
            texte(g, gain.avant(), tx, ly, Palette.MUTED);
            tx += larg(gain.avant()) + 5;
            g.fill(tx, ly + 3, tx + 7, ly + 4, fort);
            g.fill(tx + 4, ly + 1, tx + 5, ly + 6, fort);
            g.fill(tx + 5, ly + 2, tx + 6, ly + 5, fort);
            texte(g, gain.apres(), tx + 12, ly, fort, true, false);
            ly += 12;
        }
        if (!plus.isEmpty())
        {
            TexteRiche.dessiner(g, font, plus, x + 7, ly, w - 14, Palette.INK);
        }
    }

    private void actions(final GuiGraphics g, final ArenaBuildsPayload.Build b, final int x, final int y, final int w)
    {
        final int n = etat.niveau(b.id());
        final int bw = Math.min(118, (w - 6) >> 1);
        final int x2 = x + w - bw;
        if (n == 0)
        {
            achat(g, x2, y, bw, t("unlock"), etat.prixDebloquer(), Action.DEBLOQUER, b.id());
            return;
        }
        if (n < ArenaBuild.NIVEAU_MAX)
        {
            achat(g, x2 - bw - 6, y, bw, t("upgrade"), etat.prixAmeliorer(), Action.AMELIORER, b.id());
        }
        if (b.id().equals(etat.porte()))
        {
            final String s = t("equipped");
            final int l = larg(s) + 12;
            Ui.plate(g, x2, y, x2 + bw, y + BOUTON, Palette.GREEN_SOFT, Palette.GREEN, Palette.GREEN_SOFT);
            Dessin.coche(g, x2 + (bw - l) / 2F + 1, y + 9, 1, Palette.GREEN);
            texte(g, s, x2 + (bw - l) / 2 + 12, y + 5, Palette.GREEN);
            return;
        }
        bouton(g, x2, y, bw, t("equip"), Ui.ButtonStyle.PRIMARY, true, () -> {
            clic();
            demander(Action.EQUIPER, b.id());
        });
    }

    /** Whether the client is under a build, for what shows out of this screen. */
    static boolean sousBuild()
    {
        return !BuildClientParts.etat().porte().isEmpty();
    }
}
