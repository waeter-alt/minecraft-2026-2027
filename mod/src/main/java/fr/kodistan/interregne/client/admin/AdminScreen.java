package fr.kodistan.interregne.client.admin;

import com.minecolonies.api.blocks.ModBlocks;
import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentField;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * « Intendance du serveur », the operators' window opened by {@code /admin}: eight pages in a left column (a rail of
 * icons when narrow), each in its own class, a scrolling body, and at the bottom the server's answer to the last action
 * for a few seconds. Every irreversible button asks a second click ({@link ConfirmButton}). Nothing here is trusted by
 * the server, which checks the operator again for each request and action.
 */
public final class AdminScreen extends ParchmentScreen
{
    static final int BH = 14;
    static final int GAP = 4;

    public enum Page
    {
        TESTS("Tests", Icon.of(Items.COMMAND_BLOCK), AdminRequestPayload.TESTS),
        ARENE("Arène", Icon.of(Items.IRON_SWORD), AdminRequestPayload.ARENE),
        GUERRES("Guerres", Icon.of(Items.RED_BANNER), AdminRequestPayload.GUERRES),
        DONJONS("Donjons", Icon.of(Items.END_PORTAL_FRAME), AdminRequestPayload.DONJONS),
        VILLES("Villes", Icon.of(ModBlocks.blockHutTownHall), AdminRequestPayload.VILLES),
        JOUEURS("Joueurs", Icon.of(Items.PLAYER_HEAD), AdminRequestPayload.JOUEURS),
        ECONOMIE("Économie", Icon.of(Items.GOLD_INGOT), AdminRequestPayload.ECONOMIE),
        JOURNAL("Journal", Icon.of(Items.WRITABLE_BOOK), AdminRequestPayload.JOURNAL),
        SERVEUR("Serveur", Icon.of(Items.BELL), AdminRequestPayload.SERVEUR);

        final String label;
        final Icon icon;
        final byte request;

        Page(final String label, final Icon icon, final byte request)
        {
            this.label = label;
            this.icon = icon;
            this.request = request;
        }
    }

    /** Something drawn 9 pixels wide inside a button, before its figure (a coin, the Influence star, a crate). */
    interface Glyph
    {
        void draw(GuiGraphics graphics, int x, int y);
    }

    static final Glyph COIN = (g, x, y) -> Ui.coinTight(g, x, y, 9);
    static final Glyph STAR = (g, x, y) -> Ui.influence(g, x, y, 9);

    private record Hit(int x, int y, int width, int height, Runnable action)
    {
    }

    /**
     * A second click on the same button sooner than this is the other half of a double click, not a decision: ignored,
     * or a double click would arm and confirm an irreversible button at once, and give twice (ADM-02).
     */
    static final long DOUBLE_CLICK_MS = 400;

    Page page = Page.TESTS;
    final ConfirmButton confirm = new ConfirmButton();
    private final List<Hit> hits = new ArrayList<>();
    @Nullable
    String hint;
    private int scroll;
    private int contentHeight;
    int viewTop;
    int viewBottom;
    private int refresh;
    @Nullable
    private Hit lastHit;
    private long lastHitAt;
    /** The town list of the shared picker is unfolded. */
    boolean pickerOpen;
    /** The key of the other picker unfolded ({@link #picker}), "" for none. */
    String openPicker = "";

    final AdminTestsPage tests = new AdminTestsPage(this);
    final AdminArenePage arene = new AdminArenePage(this);
    final AdminGuerresPage guerres = new AdminGuerresPage(this);
    final AdminDonjonsPage donjons = new AdminDonjonsPage(this);
    final AdminVillesPage villes = new AdminVillesPage(this);
    final AdminJoueursPage joueurs = new AdminJoueursPage(this);
    final AdminEconomiePage economie = new AdminEconomiePage(this);
    final AdminJournalPage journal = new AdminJournalPage(this);
    final AdminServeurPage serveur = new AdminServeurPage(this);

    /** The page's text fields, made once and kept across resizes; a page shows those it places this frame. */
    EditBox amount;
    EditBox annonceTitre;
    EditBox annonceTexte;
    private final List<EditBox> fields = new ArrayList<>();

    public AdminScreen()
    {
        super(Component.literal("Intendance du serveur"), null);
    }

    /** Captures only: opens on a page with whatever {@link ClientAdmin} holds. */
    static AdminScreen on(final Page page)
    {
        final AdminScreen screen = new AdminScreen();
        screen.page = page;
        return screen;
    }

    @Override
    protected void init()
    {
        super.init();
        final String typedAmount = amount == null ? "500" : amount.getValue();
        final String typedTitre = annonceTitre == null ? "" : annonceTitre.getValue();
        final String typedTexte = annonceTexte == null ? "" : annonceTexte.getValue();
        fields.clear();
        amount = field("Montant", 7, typedAmount);
        amount.setFilter(s -> s.chars().allMatch(Character::isDigit));
        annonceTitre = field("Titre (60 lettres au plus)", 60, typedTitre);
        annonceTexte = field("Texte (facultatif)", 180, typedTexte);
        if (refresh == 0)
        {
            requestPage();
        }
    }

    private EditBox field(final String placeholder, final int max, final String value)
    {
        final EditBox box = new ParchmentField(font, 0, 0, 60, 12, Component.literal(placeholder));
        box.setMaxLength(max);
        box.setValue(value);
        box.visible = false;
        addWidget(box);
        fields.add(box);
        return box;
    }

    @Override
    public void tick()
    {
        // The pages hold timers and players moving: asked again every 5 s while the window is open
        if (++refresh % 100 == 0)
        {
            requestPage();
        }
    }

    void requestPage()
    {
        switch (page)
        {
            case TESTS -> tests.request();
            case ARENE -> ClientAdmin.request(AdminRequestPayload.ARENE, "", 0, (byte) 0);
            case GUERRES ->
            {
                ClientAdmin.request(AdminRequestPayload.GUERRES, "", 0, (byte) 0);
                ClientAdmin.request(AdminRequestPayload.VILLES, "", 0, (byte) 0);
            }
            case DONJONS -> ClientAdmin.request(AdminRequestPayload.DONJONS, "", 0, (byte) 0);
            case VILLES -> ClientAdmin.request(AdminRequestPayload.VILLES, "", 0, (byte) 0);
            case JOUEURS ->
            {
                ClientAdmin.request(AdminRequestPayload.JOUEURS, "", 0, (byte) 0);
                ClientAdmin.request(AdminRequestPayload.VILLES, "", 0, (byte) 0);
            }
            case ECONOMIE -> ClientAdmin.request(AdminRequestPayload.ECONOMIE, "", 0, (byte) 0);
            case JOURNAL -> journal.request();
            case SERVEUR ->
            {
                ClientAdmin.request(AdminRequestPayload.SERVEUR, "", 0, (byte) 0);
                ClientAdmin.request(AdminRequestPayload.GUERRES, "", 0, (byte) 0);
            }
        }
    }

    void show(final Page target)
    {
        page = target;
        scroll = 0;
        pickerOpen = false;
        openPicker = "";
        confirm.disarm();
        setFocused(null);
        requestPage();
    }

    // --- Frame ---

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        hint = null;
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected boolean showWallet()
    {
        return false;
    }

    private static final String PAUSE_CHIP = "En pause";

    @Override
    protected int headerReserve()
    {
        return (ClientAdmin.paused() ? font.width(PAUSE_CHIP) + 14 : 0) + buttonW(citeLabel()) + 6;
    }

    @Override
    protected void renderFrame(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        super.renderFrame(graphics, mouseX, mouseY);
        if (ClientAdmin.paused())
        {
            final int x = titleRight + 6;
            Ui.plate(graphics, x, y0 + 4, x + font.width(PAUSE_CHIP) + 8, y0 + 16, Palette.AMBER_SOFT, Palette.AMBER, Palette.AMBER_SOFT);
            graphics.drawString(font, PAUSE_CHIP, x + 4, y0 + 6, Palette.AMBER_TEXT, false);
            if (Ui.inside(mouseX, mouseY, x, y0 + 5, font.width(PAUSE_CHIP) + 8, 11))
            {
                final String by = ClientAdmin.header == null || ClientAdmin.header.pausedBy().isEmpty() ? "" : " par " + ClientAdmin.header.pausedBy();
                hint = "Jeu mis en pause" + by + ". Les échéances sont gelées ; la reprise est dans l'onglet Serveur.";
            }
        }
    }

    private static final String CITE = "Cité impériale";

    /** The city's button, shortened where the title and the pause would no longer fit beside it. */
    private String citeLabel()
    {
        final int libre = w - 30 - font.width(title) - (ClientAdmin.paused() ? font.width(PAUSE_CHIP) + 14 : 0);
        return buttonW(CITE) + 6 <= libre ? CITE : "Cité";
    }

    /** In the header, on every page: it was one button among others at the bottom of « Tests », and Duncan did not find it (S28). */
    private void renderCite(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final String label = citeLabel();
        final int x = x0 + w - 21 - buttonW(label);
        final Runnable go = () -> ClientAdmin.act(AdminAction.TP_CITE);
        final int width = button(graphics, mouseX, mouseY, x, y0 + 3, label, Ui.ButtonStyle.PRIMARY, true,
          ClientAdmin.header != null && ClientAdmin.header.arriveeCite() ? "T'emmène à l'arrivée réglée dans l'onglet Serveur."
            : "T'emmène au point d'apparition du monde : aucune arrivée n'est réglée dans l'onglet Serveur.", go);
        // addHit keeps only what shows in the body: up here the button would draw and never answer
        hits.add(new Hit(x, y0 + 3, width, BH, go));
    }

    int navW()
    {
        return Ui.navWidth(w);
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        hits.clear();
        renderCite(graphics, mouseX, mouseY);
        renderNav(graphics, mouseX, mouseY);

        final int x = x0 + navW() + 7;
        final int width = w - navW() - 16;
        final int top = y0 + HEADER + 5;
        final AdminResultPayload result = ClientAdmin.shownResult();
        final List<FormattedCharSequence> lines = result == null ? List.of() : font.split(Component.literal(result.message()), width - 17);
        final int strip = result == null ? 0 : 7 + 10 * lines.size() + 3;
        final int bottom = y0 + h - 5 - strip;
        if (contentHeight > 0)
        {
            scroll = Math.max(0, Math.min(scroll, contentHeight - (bottom - top)));
        }
        viewTop = top;
        viewBottom = bottom;
        for (final EditBox field : fields)
        {
            field.visible = false;
        }
        final int my = Ui.inside(mouseX, mouseY, x, top, width, bottom - top) ? mouseY : Integer.MIN_VALUE;
        graphics.enableScissor(x, top, x + width, bottom);
        final int y = top - scroll;
        final int end = switch (page)
        {
            case TESTS -> tests.render(graphics, mouseX, my, x, y, width);
            case ARENE -> arene.render(graphics, mouseX, my, x, y, width);
            case GUERRES -> guerres.render(graphics, mouseX, my, x, y, width);
            case DONJONS -> donjons.render(graphics, mouseX, my, x, y, width);
            case VILLES -> villes.render(graphics, mouseX, my, x, y, width);
            case JOUEURS -> joueurs.render(graphics, mouseX, my, x, y, width);
            case ECONOMIE -> economie.render(graphics, mouseX, my, x, y, width);
            case JOURNAL -> journal.render(graphics, mouseX, my, x, y, width);
            case SERVEUR -> serveur.render(graphics, mouseX, my, x, y, width);
        };
        graphics.disableScissor();
        for (final EditBox field : fields)
        {
            if (!field.visible && field.isFocused())
            {
                setFocused(null);
            }
        }
        contentHeight = end + scroll - top;
        if (contentHeight > bottom - top)
        {
            final int track = bottom - top;
            final int thumb = Math.max(12, track * track / contentHeight);
            final int thumbY = top + (track - thumb) * scroll / Math.max(1, contentHeight - track);
            graphics.fill(x + width + 2, top, x + width + 4, bottom, Palette.PAPER_DARK);
            graphics.fill(x + width + 2, thumbY, x + width + 4, thumbY + thumb, Palette.RULE);
        }

        if (result != null)
        {
            final Ui.State state = result.ok() ? Ui.State.OK : Ui.State.BAD;
            final int sy = bottom + 3;
            Ui.plate(graphics, x, sy, x + width, sy + strip - 3, result.ok() ? Palette.GREEN_SOFT : Palette.RED_SOFT, result.ok() ? Palette.GREEN : Palette.RED,
              result.ok() ? Palette.GREEN_SOFT : Palette.RED_SOFT);
            graphics.fill(x + 5, sy + 6, x + 9, sy + 10, result.ok() ? Palette.GREEN : Palette.RED);
            int ty = sy + 4;
            for (final FormattedCharSequence line : lines)
            {
                graphics.drawString(font, line, x + 13, ty, state == Ui.State.OK ? Palette.INK : Palette.RED, false);
                ty += 10;
            }
        }

        if (hint != null)
        {
            graphics.renderTooltip(font, font.split(Component.literal(hint), 220), mouseX, mouseY);
        }
    }

    private void renderNav(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int x = x0 + 5;
        final int width = navW() - 8;
        graphics.fill(x0 + navW(), y0 + HEADER + 3, x0 + navW() + 1, y0 + h - 4, Palette.RULE);
        int y = y0 + HEADER + 5;
        for (final Page p : Page.values())
        {
            final boolean on = p == page;
            final boolean over = !on && Ui.inside(mouseX, mouseY, x, y, width, Ui.NAV_ROW);
            Ui.navItem(graphics, font, x, y, width, p.icon, p.label, on, over);
            // A rail draws no label: named for the PlayDriver, which clicks by name
            PlayDriver.seen("onglet " + p.label, x, y, width, Ui.NAV_ROW, !on);
            if (!on)
            {
                hits.add(new Hit(x, y, width, Ui.NAV_ROW, () -> show(p)));
            }
            y += Ui.NAV_ROW + 1;
        }
    }

    // --- Pieces for the pages ---

    Font font()
    {
        return font;
    }

    String fitText(final String text, final int width)
    {
        return fit(text, width);
    }

    /** A click target in the body: only its visible part counts. */
    void addHit(final int x, final int y, final int width, final int height, final Runnable action)
    {
        final int hitTop = Math.max(y, viewTop);
        final int hitBottom = Math.min(y + height, viewBottom);
        if (hitBottom > hitTop)
        {
            hits.add(new Hit(x, hitTop, width, hitBottom - hitTop, action));
        }
    }

    boolean over(final int mouseX, final int mouseY, final int x, final int y, final int width, final int height)
    {
        return Ui.inside(mouseX, mouseY, x, y, width, height);
    }

    int buttonW(final String label)
    {
        return font.width(label) + 12;
    }

    /** A plain button; grey and explaining itself on hover when not enabled. Returns its width. */
    int button(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final String label, final Ui.ButtonStyle style,
      final boolean enabled, @Nullable final String why, final Runnable action)
    {
        final int width = buttonW(label);
        final boolean over = over(mouseX, mouseY, x, y, width, BH);
        Ui.button(graphics, font, x, y, width, BH, label, style, enabled, over);
        if (enabled)
        {
            addHit(x, y, width, BH, action);
        }
        if (over && why != null)
        {
            hint = why;
        }
        return width;
    }

    int confirmW(final String label, final String armedLabel)
    {
        return Math.max(font.width(label), font.width(armedLabel)) + 12;
    }

    /**
     * An irreversible button: the first click arms it, red, reading {@code armedLabel}; the second runs the action. As wide
     * as the longer of its two labels, so it does not jump under the mouse. Returns its width.
     */
    int confirm(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final String key, final String label,
      final String armedLabel, final Ui.ButtonStyle style, final boolean enabled, @Nullable final String why, final Runnable action)
    {
        final int width = confirmW(label, armedLabel);
        final boolean armed = enabled && confirm.armed(key);
        final boolean over = over(mouseX, mouseY, x, y, width, BH);
        if (armed)
        {
            Ui.solidButton(graphics, font, x, y, width, BH, armedLabel, Ui.State.BAD, over);
        }
        else
        {
            Ui.button(graphics, font, x, y, width, BH, label, style, enabled, over);
        }
        if (enabled)
        {
            addHit(x, y, width, BH, () -> {
                if (armed)
                {
                    action.run();
                }
                else
                {
                    confirm.arm(key);
                }
            });
        }
        if (over)
        {
            hint = armed ? "Sans second clic, le bouton se désarme seul." : why;
        }
        return width;
    }

    int pricedW(final String verb, final String figure)
    {
        return Math.max(font.width(verb), font.width("Confirmer")) + 4 + 9 + 2 + font.width(figure) + 12;
    }

    /**
     * A gift button, its amount inside it as an icon and a figure (« Donner ● 500 »), never the unit's name; two clicks
     * like every irreversible action. Returns its width.
     */
    int priced(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final String key, final String verb,
      final Glyph glyph, final String figure, final boolean enabled, @Nullable final String why, final Runnable action)
    {
        final int width = pricedW(verb, figure);
        final boolean armed = enabled && confirm.armed(key);
        final boolean over = over(mouseX, mouseY, x, y, width, BH);
        final String shown = armed ? "Confirmer" : verb;
        final int fill;
        final int ink;
        if (!enabled)
        {
            fill = Palette.PAPER_DARK;
            ink = Palette.MUTED;
        }
        else if (armed)
        {
            fill = Palette.RED;
            ink = Palette.WHITE;
        }
        else
        {
            fill = over ? Palette.GREEN_HOVER : Palette.GREEN;
            ink = Palette.GREEN_TEXT;
        }
        PlayDriver.seen(shown, x, y, width, BH, enabled);
        Ui.plate(graphics, x, y, x + width, y + BH, fill, Palette.EDGE, enabled && !armed ? Palette.GREEN_LIGHT : fill);
        if (armed && over)
        {
            graphics.renderOutline(x + 1, y + 1, width - 2, BH - 2, Palette.WHITE);
        }
        final int inner = font.width(shown) + 4 + 9 + 2 + font.width(figure);
        int cx = x + (width - inner) / 2;
        graphics.drawString(font, shown, cx, y + 3, ink, false);
        cx += font.width(shown) + 4;
        glyph.draw(graphics, cx, y + 2);
        cx += 11;
        graphics.drawString(font, figure, cx, y + 3, ink, false);
        if (enabled)
        {
            addHit(x, y, width, BH, () -> {
                if (armed)
                {
                    action.run();
                }
                else
                {
                    confirm.arm(key);
                }
            });
        }
        if (over)
        {
            hint = armed ? "Sans second clic, le bouton se désarme seul." : why;
        }
        return width;
    }

    /** Choices side by side, the current one in green; returns the total width. */
    int segmented(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final List<String> labels, final int current,
      final java.util.function.IntConsumer choose)
    {
        int bx = x;
        for (int i = 0; i < labels.size(); i++)
        {
            final String label = labels.get(i);
            final int bw = font.width(label) + 10;
            final boolean on = i == current;
            final boolean over = over(mouseX, mouseY, bx, y, bw, BH);
            if (on)
            {
                Ui.plate(graphics, bx, y, bx + bw, y + BH, Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            }
            else
            {
                Ui.plate(graphics, bx, y, bx + bw, y + BH, over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
            }
            graphics.drawString(font, label, bx + 5, y + 3, on ? Palette.GREEN_TEXT : Palette.INK, false);
            PlayDriver.seen(label, bx, y, bw, BH, !on);
            if (!on)
            {
                final int index = i;
                addHit(bx, y, bw, BH, () -> choose.accept(index));
            }
            bx += bw - 1;
        }
        return bx - x;
    }

    int segmentedW(final List<String> labels)
    {
        int width = 1;
        for (final String label : labels)
        {
            width += font.width(label) + 9;
        }
        return width;
    }

    /** A section title with a rule under it; returns the y below. */
    int section(final GuiGraphics graphics, final int x, final int y, final int width, final String title)
    {
        graphics.drawString(font, Component.literal(fit(title, width)).withStyle(ChatFormatting.BOLD), x, y, Palette.INK, false);
        graphics.fill(x, y + 10, x + width, y + 11, Palette.RULE);
        return y + 15;
    }

    /** A sentence in muted ink, wrapped; returns the y below it. */
    int note(final GuiGraphics graphics, final String text, final int x, final int y, final int width)
    {
        return Ui.wrapped(graphics, font, Component.literal(text), x, y, width, Palette.MUTED, 10);
    }

    int noteHeight(final String text, final int width)
    {
        return font.split(Component.literal(text), width).size() * 10;
    }

    /** Puts a text field here for this frame, and draws it. */
    void place(final GuiGraphics graphics, final EditBox field, final int x, final int y, final int width, final int mouseX, final int mouseY)
    {
        field.setX(x);
        field.setY(y);
        field.setWidth(width);
        field.visible = y + 12 > viewTop && y < viewBottom;
        field.render(graphics, mouseX, mouseY, 0);
    }

    /**
     * Buttons laid out left to right, going to the next line when the next one would not fit.
     */
    static final class Flow
    {
        private final int left;
        private final int right;
        private int x;
        private int y;

        Flow(final int left, final int y, final int width)
        {
            this.left = left;
            this.right = left + width;
            this.x = left;
            this.y = y;
        }

        /** Where a button this wide goes. */
        int place(final int width)
        {
            if (x > left && x + width > right)
            {
                x = left;
                y += BH + GAP;
            }
            final int at = x;
            x += width + GAP;
            return at;
        }

        int y()
        {
            return y;
        }

        /** The y under the last line. */
        int bottom()
        {
            return y + BH;
        }
    }

    // --- The town picker shared by the pages that act on one town ---

    /**
     * « Ville : [name ▾] »; unfolded, the list of every town follows it, two columns when wide. Returns the y below.
     */
    int villePicker(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final Runnable chosen)
    {
        final AdminVillesPayload.VilleRow current = ClientAdmin.villeChoisie();
        final String lead = "Ville : ";
        graphics.drawString(font, lead, x, y + 3, Palette.MUTED, false);
        final int cx = x + font.width(lead);
        if (current == null)
        {
            graphics.drawString(font, fit("aucune ville sur ce serveur", width - font.width(lead)), cx, y + 3, Palette.INK, false);
            return y + BH + GAP;
        }
        final String name = fit(current.nom(), width - font.width(lead) - 22) + (pickerOpen ? "  ▴" : "  ▾");
        final int cw = font.width(name) + 10;
        final boolean over = over(mouseX, mouseY, cx, y, cw, BH);
        Ui.plate(graphics, cx, y, cx + cw, y + BH, over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.SELECTED, Palette.PAPER_LIGHT);
        graphics.drawString(font, name, cx + 5, y + 3, Palette.INK, false);
        PlayDriver.seen("ville ▾", cx, y, cw, BH, true);
        addHit(cx, y, cw, BH, () -> {
            pickerOpen = !pickerOpen;
            openPicker = "";
        });
        if (over)
        {
            hint = pickerOpen ? "Replier la liste" : "Choisir une autre ville";
        }
        int ny = y + BH + GAP;
        if (!pickerOpen || ClientAdmin.villes == null)
        {
            return ny;
        }
        final List<AdminVillesPayload.VilleRow> rows = ClientAdmin.villes.villes();
        final int columns = width >= 300 ? 2 : 1;
        final int cellW = (width - (columns - 1) * GAP) / columns;
        for (int i = 0; i < rows.size(); i++)
        {
            final AdminVillesPayload.VilleRow row = rows.get(i);
            final int rx = x + (i % columns) * (cellW + GAP);
            final int ry = ny + (i / columns) * 13;
            final boolean on = row.id() == ClientAdmin.ville;
            final boolean rowOver = over(mouseX, mouseY, rx, ry, cellW, 12);
            if (on || rowOver)
            {
                Ui.plate(graphics, rx, ry, rx + cellW, ry + 12, on ? Palette.LEATHER : Palette.CARD_HOVER, on ? Palette.EDGE : Palette.RULE,
                  on ? Palette.LEATHER_LIGHT : Palette.CARD_HOVER);
            }
            final String shown = fit(row.nom(), cellW - 8);
            graphics.drawString(font, shown, rx + 4, ry + 2, on ? Palette.GOLD_TEXT : Palette.INK, false);
            PlayDriver.seen("ville : " + row.nom(), rx, ry, cellW, 12, true);
            if (rowOver && !shown.equals(row.nom()))
            {
                hint = row.nom();
            }
            addHit(rx, ry, cellW, 12, () -> {
                ClientAdmin.ville = row.id();
                pickerOpen = false;
                chosen.run();
            });
        }
        return ny + (rows.size() + columns - 1) / columns * 13 + GAP;
    }

    /**
     * « lead [name ▾] » over a list of {@code labels}; unfolded, the list follows, two columns when wide. Only one such
     * picker is open at a time, named by {@code key}. Returns the y below.
     */
    int picker(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String lead, final String key,
      final List<String> labels, final int current, final java.util.function.IntConsumer choose)
    {
        graphics.drawString(font, lead, x, y + 3, Palette.MUTED, false);
        final int cx = x + font.width(lead);
        if (labels.isEmpty() || current < 0)
        {
            graphics.drawString(font, fit("aucun", width - font.width(lead)), cx, y + 3, Palette.INK, false);
            return y + BH + GAP;
        }
        final boolean open = key.equals(openPicker);
        final String name = fit(labels.get(current), width - font.width(lead) - 22) + (open ? "  ▴" : "  ▾");
        final int cw = font.width(name) + 10;
        final boolean over = over(mouseX, mouseY, cx, y, cw, BH);
        Ui.plate(graphics, cx, y, cx + cw, y + BH, over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.SELECTED, Palette.PAPER_LIGHT);
        graphics.drawString(font, name, cx + 5, y + 3, Palette.INK, false);
        PlayDriver.seen(key + " ▾", cx, y, cw, BH, true);
        addHit(cx, y, cw, BH, () -> {
            openPicker = open ? "" : key;
            pickerOpen = false;
        });
        if (over && open)
        {
            hint = "Replier la liste";
        }
        final int ny = y + BH + GAP;
        if (!open)
        {
            return ny;
        }
        final int columns = width >= 300 ? 2 : 1;
        final int cellW = (width - (columns - 1) * GAP) / columns;
        for (int i = 0; i < labels.size(); i++)
        {
            final int rx = x + (i % columns) * (cellW + GAP);
            final int ry = ny + (i / columns) * 13;
            final boolean on = i == current;
            final boolean rowOver = over(mouseX, mouseY, rx, ry, cellW, 12);
            if (on || rowOver)
            {
                Ui.plate(graphics, rx, ry, rx + cellW, ry + 12, on ? Palette.LEATHER : Palette.CARD_HOVER, on ? Palette.EDGE : Palette.RULE,
                  on ? Palette.LEATHER_LIGHT : Palette.CARD_HOVER);
            }
            final String shown = fit(labels.get(i), cellW - 8);
            graphics.drawString(font, shown, rx + 4, ry + 2, on ? Palette.GOLD_TEXT : Palette.INK, false);
            PlayDriver.seen(key + " : " + labels.get(i), rx, ry, cellW, 12, true);
            if (rowOver && !shown.equals(labels.get(i)))
            {
                hint = labels.get(i);
            }
            final int index = i;
            addHit(rx, ry, cellW, 12, () -> {
                openPicker = "";
                choose.accept(index);
            });
        }
        return ny + (labels.size() + columns - 1) / columns * 13 + GAP;
    }

    // --- Input ---

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        for (final EditBox field : fields)
        {
            if (field.visible && field.isMouseOver(mouseX, mouseY))
            {
                confirm.disarm();
                setFocused(field);
                return field.mouseClicked(mouseX, mouseY, 0);
            }
        }
        setFocused(null);
        for (final Hit hit : List.copyOf(hits))
        {
            if (Ui.inside(mouseX, mouseY, hit.x(), hit.y(), hit.width(), hit.height()))
            {
                final long now = net.minecraft.Util.getMillis();
                final boolean again = lastHit != null && lastHit.x() == hit.x() && lastHit.y() == hit.y() && lastHit.width() == hit.width()
                                        && now - lastHitAt < DOUBLE_CLICK_MS;
                lastHit = hit;
                lastHitAt = now;
                if (again)
                {
                    return true;
                }
                // A click anywhere else disarms the armed button; its own action re-arms or acts
                confirm.disarm();
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                hit.action().run();
                return true;
            }
        }
        confirm.disarm();
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        scroll -= (int) (scrollY * 12);
        return true;
    }

    /**
     * Captures only (UiShot {@code admin} targets): opens a page on made-up data. Variants: {@code plein} (long lists),
     * {@code vide}, {@code bas} (scrolled to the bottom), {@code confirmer} (an irreversible button armed),
     * {@code erreur} (the last action refused), {@code pause} (the game paused), {@code annonce} (an announcement typed),
     * {@code liste} (the town picker unfolded), {@code hud} (no window, the pause plate on the HUD).
     */
    public static void openForUiShot(final String page, final String variant)
    {
        final net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        ClientAdmin.fake("vide".equals(variant));
        if ("pause".equals(variant) || "hud".equals(variant))
        {
            ClientAdmin.fakePause();
        }
        if ("erreur".equals(variant))
        {
            ClientAdmin.fakeError();
        }
        if ("hud".equals(variant))
        {
            mc.setScreen(null);
            return;
        }
        final AdminScreen screen = on(Page.valueOf(page.toUpperCase(java.util.Locale.ROOT)));
        screen.refresh = 1;
        mc.setScreen(screen);
        switch (variant)
        {
            case "bas" -> screen.scroll = 100_000;
            case "confirmer-don" ->
            {
                screen.scroll = 100_000;
                screen.confirm.armForCapture("don-caisses");
            }
            case "liste" ->
            {
                switch (screen.page)
                {
                    case GUERRES -> screen.openPicker = "defenseur";
                    case JOUEURS -> screen.openPicker = "joueur";
                    default ->
                    {
                        screen.pickerOpen = true;
                        screen.scroll = screen.page == Page.VILLES ? 0 : 175;
                    }
                }
            }
            case "annonce" ->
            {
                screen.annonceTitre.setValue("Grande foire à la cité ce soir");
                screen.annonceTexte.setValue("Rendez-vous sur la place du marché à 21 h : tournoi de tir, boutiques à moitié prix et remise des prix par l'Intendance.");
                screen.annonceTitre.moveCursorToStart(false);
                screen.annonceTexte.moveCursorToStart(false);
            }
            case "confirmer" ->
            {
                screen.confirm.armForCapture(switch (screen.page)
                {
                    case TESTS -> "dime";
                    case ARENE -> "arene-fermer";
                    case DONJONS -> "vider-donjon_1";
                    case SERVEUR -> "pause";
                    default -> "guerre-1-2-0";
                });
            }
            default ->
            {
            }
        }
    }

    /** Whether the screen shown is the admin window, for the captures' wait. */
    public static boolean isOpen(final net.minecraft.client.gui.screens.Screen screen)
    {
        return screen instanceof AdminScreen;
    }

    /** Captures only: the body scrolled this far down. */
    void scrollForCapture(final int pixels)
    {
        scroll = pixels;
    }
}
