package fr.kodistan.interregne.client.arena.accueil;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The welcome's words and button, over the film. Everything is placed in the mock-up's 1280 by 720 frame, then scaled to
 * the window in real pixels: the same picture at every GUI scale. The letters take the whole size just below, so they
 * stay sharp and never run wider than planned.
 */
final class AccueilScreen extends Screen
{
    private static final int OR = 0xFFC940;
    private static final int ROUGE = 0xFF5A48;
    private static final int VERT = 0x6FE05A;
    private static final int ROSE = 0xFF7FB0;
    private static final int BLANC = 0xFFF6E6;
    private static final int NOIR = 0x080503;

    private static final String BIENVENUE = "Bienvenue dans l'arène !";
    private static final String[] TITRES = {"", "Élimine tes adversaires", "Capture l'objectif", "Ramasse les bonus", "À toi de jouer !"};
    private static final int[] COULEURS = {OR, ROUGE, VERT, ROSE, OR};
    private static final String SUIVANT = "Suivant";
    private static final String CHOISIR = "Choisir mon kit";

    /** The button of the first page comes once its words are there. */
    private static final double BOUTON_APRES = 2;
    /** A shot waits in the dark for its blocks, no longer than this; the first one, for the arena to come from the server. */
    private static final long NOIR_MAX_MS = 1500;
    private static final long PREMIER_NOIR_MAX_MS = 5000;

    private final Plans plans;
    private int plan;
    private int images;
    private long ouvertAt = Util.getMillis();
    /** When the shot's own time began, 0 while it waits in the dark. */
    private long debutAt;
    /** When « Choisir mon kit » was clicked, 0 before. */
    private long finAt;
    private double sonJusqua = -1;
    private double figeA = -1;
    private boolean fige;

    // The frame's scale, real pixels per unit, and the window in units
    private double echelle;
    private double largeur;
    private double hauteur;

    AccueilScreen(final Plans plans)
    {
        super(GameNarrator.NO_TITLE);
        this.plans = plans;
    }

    Plans plans()
    {
        return plans;
    }

    boolean fige()
    {
        return fige;
    }

    /** For the captures: this shot stopped at this instant (6: the plunge). */
    void figer(final int numero, final int centiemes)
    {
        fige = true;
        aller(Math.min(numero, 5) - 1);
        figeA = centiemes / 100.0;
        finAt = numero == 6 ? 1 : 0;
    }

    private void aller(final int suivant)
    {
        plan = suivant;
        images = 0;
        ouvertAt = Util.getMillis();
        debutAt = 0;
        finAt = 0;
        sonJusqua = -1;
    }

    double temps()
    {
        if (fige)
        {
            return finAt != 0 ? 0 : figeA;
        }
        return debutAt == 0 ? 0 : (Util.getMillis() - debutAt) / 1000.0;
    }

    private double plongee()
    {
        return finAt == 0 ? -1 : fige ? figeA : (Util.getMillis() - finAt) / 1000.0;
    }

    /** Once per frame, before the world is drawn. */
    CameraArene.Vue image()
    {
        images++;
        // The blocks of the new place are only asked for once the camera is there
        if (debutAt == 0 && (images > 4 && plans.charge(plan) && minecraft.levelRenderer.hasRenderedAllSections()
              || Util.getMillis() - ouvertAt > (plan == Plans.SURVOL ? PREMIER_NOIR_MAX_MS : NOIR_MAX_MS)))
        {
            debutAt = Util.getMillis();
        }
        if (!fige && plongee() >= Plans.PLONGEE)
        {
            // From the tick: the camera is being placed right now
            minecraft.tell(() -> Accueil.finir(true));
        }
        return plans.image(plan, temps(), plongee());
    }

    @Override
    public void tick()
    {
        if (fige || debutAt == 0)
        {
            return;
        }
        final double t = temps();
        sons(sonJusqua, t);
        sonJusqua = t;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The controls

    private boolean boutonLa()
    {
        return finAt == 0 && (plan > 0 || temps() > BOUTON_APRES || fige);
    }

    private void suite()
    {
        if (!boutonLa())
        {
            return;
        }
        fige = false;
        figeA = -1;
        if (plan < Plans.DEPART)
        {
            aller(plan + 1);
            note(1.06F, 0.5F);
            note(1.59F, 0.5F);
            return;
        }
        finAt = Util.getMillis();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2F, 0.5F));
    }

    private boolean sur(final double sourisX, final double sourisY)
    {
        final double gui = minecraft.getWindow().getGuiScale();
        mesurer();
        final double x = sourisX * gui / echelle - (largeur - 1280);
        final double y = sourisY * gui / echelle - (hauteur - 720);
        return x >= 984 && x <= 984 + 248 && y >= 628 && y <= 628 + 54;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == InputConstants.MOUSE_BUTTON_LEFT && sur(mouseX, mouseY))
        {
            suite();
        }
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
        {
            suite();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Escape: out at once, whatever the shot. */
    @Override
    public void onClose()
    {
        Accueil.finir(false);
    }

    @Override
    public void removed()
    {
        Accueil.ferme(this);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The picture

    private void mesurer()
    {
        final int w = minecraft.getWindow().getWidth();
        final int h = minecraft.getWindow().getHeight();
        echelle = Math.max(0.05, Math.min(w / 1280.0, h / 720.0));
        largeur = w / echelle;
        hauteur = h / echelle;
    }

    /** No blur, no dark sheet: the world is the picture. */
    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        mesurer();
        final double t = temps();
        final double plongee = plongee();
        final float gui = (float) (1 / minecraft.getWindow().getGuiScale());
        graphics.pose().pushPose();
        // From here on, one unit is one real pixel of the window
        graphics.pose().scale(gui, gui, 1);
        final double fondu = plongee < 0 ? 1 : 1 - Mth.clamp(plongee / 0.3, 0, 1);
        if (fondu > 0)
        {
            if (plan == Plans.SURVOL)
            {
                bienvenue(graphics, t, fondu);
            }
            else
            {
                page(graphics, t, fondu);
            }
            for (int i = 0; i < 5; i++)
            {
                rect(graphics, largeur / 2 - 70 + i * 30, hauteur - 22, 20, 6, argb(i == plan ? OR : i < plan ? 0x8A7440 : 0x4A453C, fondu));
            }
            if (boutonLa() || plongee >= 0)
            {
                bouton(graphics, t, sur(mouseX, mouseY), fondu);
            }
        }
        // Dark until the blocks are there, and when the view goes into the player's eyes
        double noir = debutAt == 0 ? 1 : fige ? 0 : 1 - Cadrages.doux(0, 0.35, t);
        if (plongee >= 0)
        {
            noir = 1 - Mth.clamp(Math.abs(plongee / Plans.PLONGEE - Plans.BASCULE) / 0.12, 0, 1);
        }
        if (noir > 0)
        {
            graphics.fill(0, 0, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), argb(NOIR, noir));
        }
        graphics.pose().popPose();
    }

    private void bienvenue(final GuiGraphics g, final double t, final double fondu)
    {
        final double cx = largeur / 2;
        final double y = hauteur / 2 - 360;
        voile(g, cx, y + 330, fondu);
        final double bande = 64 * Cadrages.doux(0, 0.5, t);
        rect(g, 0, 0, largeur, bande, argb(0x080604, fondu));
        rect(g, 0, hauteur - bande - 40, largeur, bande + 40, argb(0x080604, fondu));

        final double k = Cadrages.doux(0.3, 0.8, t);
        if (k > 0)
        {
            final float zoom = (float) (2.2 - 1.2 * k);
            final int pixel = Math.max(1, (int) Math.round(8 * echelle));
            g.pose().pushPose();
            g.pose().translate(px(cx), px(y + 196), 0);
            g.pose().scale(zoom, zoom, 1);
            Icones.dessiner(g, Icones.EPEES, -6 * pixel, -6 * pixel, pixel, argb(OR, k * fondu));
            g.pose().popPose();
        }
        final Component titre = gras(BIENVENUE);
        final double demi = Cadrages.doux(0.7, 1.3, t) * font.width(titre) * taille(7) / echelle * 0.53;
        rect(g, cx - demi, y + 296, demi * 2, 3, argb(OR, fondu));
        rect(g, cx - demi, y + 430, demi * 2, 3, argb(OR, fondu));
        centre(g, titre, cx, y + 336, 7, OR, Cadrages.doux(1, 1.5, t) * fondu);
        final double phrase = Cadrages.doux(1.8, 2.3, t) * fondu;
        centre(g, Component.literal("Affronte les autres villes et rapporte"), cx, y + 462, 3, BLANC, phrase);
        centre(g, Component.literal("de l'Influence à la tienne."), cx, y + 496, 3, BLANC, phrase);
    }

    private void page(final GuiGraphics g, final double t, final double fondu)
    {
        if (plan != Plans.OBJECTIF)
        {
            rect(g, 0, 0, largeur, 64 * Cadrages.doux(0, 0.5, t), argb(0x080604, fondu));
        }
        final int bas = argb(0x080604, 0.94 * fondu);
        g.fillGradient(0, px(hauteur - 180), px(largeur) + 1, px(hauteur - 120), argb(0x080604, 0), bas);
        g.fill(0, px(hauteur - 120), px(largeur) + 1, minecraft.getWindow().getHeight(), bas);

        if (plan == Plans.DUEL)
        {
            ville(g, (t % Plans.DUEL_BOUCLE - 3.85) / 0.35, fondu);
            etoile(g, (t % Plans.DUEL_BOUCLE - 2.7) / 1.2, 1);
        }
        else if (plan == Plans.OBJECTIF)
        {
            ville(g, (t % Plans.OBJECTIF_BOUCLE - 6.75) / 0.35, fondu);
            panneau(g, t % Plans.OBJECTIF_BOUCLE, fondu);
            etoile(g, (t % Plans.OBJECTIF_BOUCLE - Plans.CAPTURE_FIN) / 1.2, 2);
        }
        else if (plan == Plans.SOCLE)
        {
            coeurs(g, t % Plans.SOCLE_BOUCLE, fondu);
        }

        final double k = Cadrages.doux(0.1, 0.5, t);
        final double x = 48 - (1 - k) * 60;
        final double y = hauteur - 720;
        final int couleur = COULEURS[plan];
        rect(g, x, y + 604, 5, 78, argb(couleur, k * fondu));
        final String[] icone = plan == Plans.OBJECTIF ? Icones.objectif(plans.objectif.id()) : plan == Plans.SOCLE ? Icones.COEUR : Icones.EPEES;
        Icones.dessiner(g, icone, px(x + 20), px(y + 612), Math.max(1, (int) Math.round(5 * echelle)), argb(couleur, k * fondu));
        texte(g, gras(TITRES[plan]), x + 98, y + 606, 5, couleur, k * fondu);
        texte(g, Component.literal(Textes.phrase(plan, plans.objectif.type(), plans.objectif.id())), x + 98, y + 654, 3, BLANC, k * fondu);
    }

    private void panneau(final GuiGraphics g, final double u, final double fondu)
    {
        final boolean porte = plans.objectif.type().equals(ArenaObjectives.DOOR);
        final float avancee = porte ? u >= Plans.CAPTURE_DEBUT ? 1 : 0 : Plans.avancee(u);
        final int couleur = u > 0.75 && !porte || avancee >= 1 ? VERT : OR;
        final double x = largeur / 2 - 260;
        plaque(g, x, 14, 520, 82, couleur, fondu);
        rect(g, x + 3, 17, 69, 76, argb(couleur, 0.2 * fondu));
        Icones.dessiner(g, Icones.objectif(plans.objectif.id()), px(x + 14), px(30), Math.max(1, (int) Math.round(4 * echelle)), argb(couleur, fondu));
        texte(g, Component.literal(I18n.get("interregne.arena.objective." + plans.objectif.id())), x + 84, 25, 3, BLANC, fondu);
        texte(g, Component.literal(Textes.etat(plans.objectif.type(), plans.objectif.id(), avancee >= 1)), x + 84, 54, 2, couleur, fondu);
        rect(g, x + 84, 76, 422, 10, argb(0, fondu));
        rect(g, x + 86, 78, 418 * avancee, 6, argb(couleur, fondu));
    }

    private void coeurs(final GuiGraphics g, final double u, final double fondu)
    {
        final int pleins = u < Plans.RAMASSAGE ? Plans.COEURS_AVANT
          : Math.min(Plans.COEURS_AVANT + Plans.COEURS_RENDUS, Plans.COEURS_AVANT + (int) ((u - Plans.RAMASSAGE) * 9));
        final double x = largeur / 2 - 150;
        final double y = hauteur - 226;
        plaque(g, x - 14, y, 328, 54, ROUGE, fondu);
        if (fondu < 1)
        {
            return;
        }
        for (int i = 0; i < 10; i++)
        {
            final int taille = px(27);
            g.blitSprite(ResourceLocation.withDefaultNamespace("hud/heart/container"), px(x + i * 30), px(y + 14), taille, taille);
            if (i < pleins)
            {
                g.blitSprite(ResourceLocation.withDefaultNamespace("hud/heart/full"), px(x + i * 30), px(y + 14), taille, taille);
            }
        }
    }

    /** « Ta ville » in the corner: it beats when an Influence star gets there. */
    private void ville(final GuiGraphics g, final double arrivee, final double fondu)
    {
        final double x = largeur - 190;
        plaque(g, x, 92, 134, 52, OR, fondu);
        texte(g, Component.literal("Ta ville"), x + 34, 110, 2, BLANC, fondu);
        final double cote = 24 * (1 + 0.25 * Math.sin(Mth.clamp(arrivee, 0, 1) * Math.PI));
        if (fondu >= 1)
        {
            Ui.influence(g, px(x + 18 - cote / 2), px(118 - cote / 2), px(cote));
        }
    }

    /** The Influence won, from where it was won to the town. */
    private void etoile(final GuiGraphics g, final double k, final int nombre)
    {
        final double[] depart = plans.etoiles == null || k <= 0 || k >= 1 ? null : WorldArrows.ecran(plans.etoiles);
        if (depart == null)
        {
            return;
        }
        final double q = Cadrages.doux(0.35, 1, k);
        final double x0 = depart[0] * largeur;
        final double y0 = depart[1] * hauteur - 60 * Math.min(1, k * 3);
        final double x = x0 + (largeur - 172 - x0) * q;
        final double y = y0 + (118 - y0) * q;
        final double cote = (44 - 14 * q) * Math.min(1, k * 6);
        for (int i = 0; i < nombre; i++)
        {
            Ui.influence(g, px(x - cote / 2 + (i - (nombre - 1) / 2.0) * cote * 0.9), px(y - cote / 2), px(cote));
        }
    }

    private void bouton(final GuiGraphics g, final double t, final boolean survol, final double fondu)
    {
        final boolean dernier = plan == Plans.DEPART;
        final float battement = dernier ? (float) (1 + 0.02 * Math.sin(t * 4)) : 1;
        final int fond = dernier ? survol ? 0x54AD29 : 0x3F8A1C : survol ? 0x4A4234 : 0x2F2A22;
        g.pose().pushPose();
        g.pose().translate(px(largeur - 296 + 124), px(hauteur - 92 + 27), 0);
        g.pose().scale(battement, battement, 1);
        rect(g, -127, -30, 254, 60, argb(0x0B0806, fondu));
        rect(g, -124, -27, 248, 54, argb(fond, fondu));
        rect(g, -124, -27, 248, 3, argb(dernier ? 0x7FD24E : OR, fondu));
        centre(g, Component.literal(dernier ? CHOISIR : SUIVANT), 0, -11, 3, BLANC, fondu);
        g.pose().popPose();
    }

    private void plaque(final GuiGraphics g, final double x, final double y, final double w, final double h, final int bord, final double fondu)
    {
        rect(g, x, y, w, h, argb(0x0C0907, 0.84 * fondu));
        final int couleur = argb(bord, fondu);
        rect(g, x, y, w, 3, couleur);
        rect(g, x, y + h - 3, w, 3, couleur);
        rect(g, x, y + 3, 3, h - 6, couleur);
        rect(g, x + w - 3, y + 3, 3, h - 6, couleur);
    }

    /** Darker toward the edges, as in the mock-up: from 0.42 at the middle to 0.82. */
    private void voile(final GuiGraphics g, final double cx, final double cy, final double fondu)
    {
        final Matrix4f m = g.pose().last().pose();
        final VertexConsumer out = g.bufferSource().getBuffer(RenderType.gui());
        final int clair = argb(NOIR, 0.42 * fondu);
        final int sombre = argb(NOIR, 0.82 * fondu);
        anneau(out, m, cx, cy, 0, 120, clair, clair);
        anneau(out, m, cx, cy, 120, 760, clair, sombre);
        anneau(out, m, cx, cy, 760, 760 + largeur, sombre, sombre);
        g.flush();
    }

    private void anneau(final VertexConsumer out, final Matrix4f m, final double cx, final double cy, final double dedans, final double dehors, final int a,
      final int b)
    {
        final int cotes = 64;
        for (int i = 0; i < cotes; i++)
        {
            final double u = Math.PI * 2 * i / cotes;
            final double v = Math.PI * 2 * (i + 1) / cotes;
            sommet(out, m, cx + Math.cos(u) * dedans, cy + Math.sin(u) * dedans, a);
            sommet(out, m, cx + Math.cos(v) * dedans, cy + Math.sin(v) * dedans, a);
            sommet(out, m, cx + Math.cos(v) * dehors, cy + Math.sin(v) * dehors, b);
            sommet(out, m, cx + Math.cos(u) * dehors, cy + Math.sin(u) * dehors, b);
        }
    }

    private void sommet(final VertexConsumer out, final Matrix4f m, final double x, final double y, final int argb)
    {
        out.addVertex(m, (float) (x * echelle), (float) (y * echelle), 0).setColor(argb);
    }

    private int px(final double v)
    {
        return (int) Math.round(v * echelle);
    }

    private void rect(final GuiGraphics g, final double x, final double y, final double w, final double h, final int argb)
    {
        if (w > 0 && h > 0)
        {
            g.fill(px(x), px(y), Math.max(px(x) + 1, px(x + w)), Math.max(px(y) + 1, px(y + h)), argb);
        }
    }

    /** Real pixels per pixel of the font, for a size of the mock-up. */
    private int taille(final double voulue)
    {
        return Math.max(1, (int) Math.floor(voulue * echelle + 0.001));
    }

    private static Component gras(final String texte)
    {
        return Component.literal(texte).withStyle(Style.EMPTY.withBold(true));
    }

    private void centre(final GuiGraphics g, final Component texte, final double cx, final double y, final int taille, final int rgb, final double alpha)
    {
        texte(g, texte, cx - font.width(texte) * taille(taille) / echelle / 2, y, taille, rgb, alpha);
    }

    private void texte(final GuiGraphics g, final Component texte, final double x, final double y, final int taille, final int rgb, final double alpha)
    {
        // Under 4 of 255 the font draws opaque
        if (alpha < 0.03)
        {
            return;
        }
        final int n = taille(taille);
        // Centred in the height the mock-up gives it, when the whole size is a little under
        final double reste = 7 * (taille * echelle - n) / 2;
        g.pose().pushPose();
        g.pose().translate(px(x), Math.round(y * echelle + Math.max(0, reste)), 0);
        g.pose().scale(n, n, 1);
        g.drawString(font, texte, 0, 0, argb(rgb, alpha), true);
        g.pose().popPose();
    }

    private static int argb(final int rgb, final double alpha)
    {
        return (int) Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The sounds

    private void sons(final double avant, final double t)
    {
        switch (plan)
        {
            case Plans.SURVOL ->
            {
                final float[] fanfare = {0.71F, 1.06F, 1.41F, 2F};
                for (int i = 0; i < fanfare.length; i++)
                {
                    if (Textes.passe(avant, t, 0.35 + i * 0.16, 1e9))
                    {
                        note(fanfare[i], 0.7F);
                    }
                }
            }
            case Plans.DUEL ->
            {
                for (final double coup : new double[] {0.35, 1.05, 1.75})
                {
                    if (Textes.passe(avant, t, coup, Plans.DUEL_BOUCLE))
                    {
                        son(SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.6F);
                    }
                }
                if (Textes.passe(avant, t, Plans.KO, Plans.DUEL_BOUCLE))
                {
                    son(SoundEvents.PLAYER_ATTACK_CRIT, 0.8F, 0.7F);
                }
                gain(avant, t, 3.85, Plans.DUEL_BOUCLE);
            }
            case Plans.OBJECTIF ->
            {
                gain(avant, t, plans.objectif.type().equals(ArenaObjectives.DOOR) ? Plans.CAPTURE_DEBUT : Plans.CAPTURE_FIN, Plans.OBJECTIF_BOUCLE);
                gain(avant, t, 6.75, Plans.OBJECTIF_BOUCLE);
            }
            case Plans.SOCLE ->
            {
                gain(avant, t, Plans.RAMASSAGE, Plans.SOCLE_BOUCLE);
                if (Textes.passe(avant, t, Plans.RAMASSAGE, Plans.SOCLE_BOUCLE) && plans.charge(Plans.SOCLE))
                {
                    plans.soin();
                }
            }
            default ->
            {
            }
        }
    }

    private void gain(final double avant, final double t, final double instant, final double boucle)
    {
        if (Textes.passe(avant, t, instant, boucle))
        {
            son(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F, 0.4F);
        }
    }

    private void note(final float hauteur, final float volume)
    {
        final Holder<SoundEvent> harpe = SoundEvents.NOTE_BLOCK_HARP;
        son(harpe.value(), hauteur, volume);
    }

    private void son(final SoundEvent son, final float hauteur, final float volume)
    {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(son, hauteur, volume));
    }
}
