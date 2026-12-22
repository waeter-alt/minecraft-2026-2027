package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.hut.filons.FilonsAim;
import fr.kodistan.interregne.client.hut.filons.FilonsGame;
import fr.kodistan.interregne.client.hut.filons.FilonsMouse;
import fr.kodistan.interregne.client.hut.filons.FilonsScene;
import fr.kodistan.interregne.client.hut.filons.FilonsSettings;
import fr.kodistan.interregne.client.hut.filons.FilonsSounds;
import fr.kodistan.interregne.client.ui.FermetureEtape;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.ParchmentField;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.Malus;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.economy.mine.MineStock;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.network.MineActionPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The Mine à couronnes' body in its hut window: the gold waiting in the mine against its cap, what it extracts per hour
 * (slowed down by a hungry or sick miner), and collecting it into the colony treasury, plainly or after a game of Les
 * filons for a bonus. The game plays right here, in place of the stock card; its aim settings (Valorant sensitivity and
 * DPI) are the « Réglages » page. The hut window keeps its own state, miner and requests under the overview; the figures
 * come with the building's view, synced by MineColonies.
 */
final class MineBody implements HutBody
{
    private static final String SETTINGS = "reglages";
    private static final String HOW = "Les filons : trois pépites toujours dans la paroi, chaque pépite cassée en fait venir une autre. Casse-en le plus possible en "
      + MineTuning.GAME_SECONDS + " secondes : +" + MineTuning.BONUS_PER_HIT + " % d'or par pépite au ramassage, jusqu'à +" + MineTuning.BONUS_MAX
      + " %. Le jeu ne retire jamais d'or.";

    @Nullable
    private FilonsGame game;
    /** The mine the game is played at: another mine's window starts afresh. */
    @Nullable
    private BlockPos gameMine;
    /** A UiShot freeze: the game is shown, never moved on; with the Valorant crosshair or not. */
    private boolean frozen;
    private boolean previewAim;
    private long lastFrame;
    /** Where the Valorant crosshair points, degrees. */
    private double aimYaw;
    private double aimPitch;
    /** The scene's rectangle in the last frame, for clicks with the normal cursor. */
    private int sceneX;
    private int sceneY;
    private int sceneW;
    private int sceneH;

    /** A UiShot freeze to show from the next window's first frame (the window it replaces lets go of the last one). */
    @Nullable
    private Runnable pendingPreview;

    @Nullable
    private EditBox sensField;
    @Nullable
    private EditBox dpiField;

    // --- What the hut window asks ---

    @Override
    public List<Tab> tabs(final IBuildingView building)
    {
        return building.getBuildingLevel() < 1 ? List.of() : List.of(new Tab(SETTINGS, "Réglages", Icon.module("settings")));
    }

    @Override
    public boolean keepsWorkers()
    {
        return !busy();
    }

    @Override
    public boolean busy()
    {
        return game != null && game.state() != FilonsGame.State.IDLE;
    }

    @Override
    public boolean capturing()
    {
        return FilonsMouse.captured();
    }

    @Override
    public List<String> upgradeGains(final IBuildingView building, final int target)
    {
        return List.of("+ Extraction " + Wallet.format(MineTuning.ratePerHour(target)) + " /h",
          "+ Contient " + Wallet.format(MineTuning.stockCap(target)));
    }

    @Override
    public void widgets(final Font font, final Consumer<EditBox> add)
    {
        final double sens = FilonsSettings.sensitivity();
        final int dpi = FilonsSettings.dpi();
        sensField = new ParchmentField(font, 0, 0, 48, 12, Component.literal("ex. 0,4"));
        sensField.setMaxLength(6);
        sensField.setFilter(text -> text.matches("[0-9]{0,2}([.,][0-9]{0,3})?"));
        sensField.setValue(sens > 0 ? decimal(sens) : "");
        sensField.setResponder(text -> {
            final double typed = FilonsSettings.parseSensitivity(text);
            if (typed > 0 || text.isBlank())
            {
                FilonsSettings.setSensitivity(typed);
            }
        });
        dpiField = new ParchmentField(font, 0, 0, 48, 12, Component.literal("ex. 800"));
        dpiField.setMaxLength(5);
        dpiField.setFilter(text -> text.matches("[0-9]{0,5}"));
        dpiField.setValue(dpi > 0 ? String.valueOf(dpi) : "");
        dpiField.setResponder(text -> {
            final int typed = FilonsSettings.parseDpi(text);
            if (typed > 0 || text.isBlank())
            {
                FilonsSettings.setDpi(typed);
            }
        });
        sensField.visible = false;
        dpiField.visible = false;
        add.accept(sensField);
        add.accept(dpiField);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        unfocus(sensField, mouseX, mouseY);
        unfocus(dpiField, mouseX, mouseY);
        if (game == null || frozen)
        {
            return false;
        }
        if (game.running())
        {
            // Every click is the game's while it runs: a miss beside the scene must not buy an upgrade or leave the page
            if (button == 0 && game.state() == FilonsGame.State.PLAY)
            {
                final boolean hit = FilonsMouse.captured() ? game.shoot(aimYaw, aimPitch)
                  : Ui.inside(mouseX, mouseY, sceneX, sceneY, sceneW, sceneH)
                    && game.shootAt((mouseX - sceneX) * FilonsAim.WIDTH / sceneW, (mouseY - sceneY) * FilonsAim.HEIGHT / sceneH);
                if (hit)
                {
                    FilonsSounds.nugget();
                }
            }
            return true;
        }
        // The result ignores a stray click from the game's last shots
        return game.locked();
    }

    private static void unfocus(@Nullable final EditBox field, final double mouseX, final double mouseY)
    {
        if (field != null && !field.isMouseOver(mouseX, mouseY))
        {
            field.setFocused(false);
        }
    }

    @Override
    public boolean escape()
    {
        if (busy() && !frozen)
        {
            stop();
            return true;
        }
        return false;
    }

    @Override
    public void removed()
    {
        if (frozen)
        {
            // A UiShot freeze lasts one window
            game = null;
            frozen = false;
        }
        else if (game != null && game.running())
        {
            game.abort();
        }
        FilonsMouse.release();
    }

    private void stop()
    {
        FilonsMouse.release();
        if (game != null)
        {
            game.abort();
        }
    }

    // --- Drawing ---

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      final int y, final int width)
    {
        if (pendingPreview != null)
        {
            pendingPreview.run();
            pendingPreview = null;
        }
        FilonsSounds.tick();
        final boolean settings = SETTINGS.equals(tab);
        if (sensField != null && dpiField != null)
        {
            sensField.visible = settings;
            dpiField.visible = settings;
        }
        // Not built yet: the hut window's own banner says so, under it
        if (!(building instanceof BuildingMineCouronnes.View mine) || building.getBuildingLevel() < 1)
        {
            return y;
        }
        if (busy() && !frozen && (!tab.isEmpty() || !building.getPosition().equals(gameMine)))
        {
            // Left the page or another mine's window: the game does not go on unseen
            stop();
        }
        if (settings)
        {
            return settings(kit, graphics, mouseX, mouseY, x, y, width);
        }
        if (busy())
        {
            return playing(kit, graphics, mouseX, mouseY, mine, x, y, width);
        }
        return overview(kit, graphics, mouseX, mouseY, mine, x, y, width);
    }

    private int overview(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final BuildingMineCouronnes.View mine, final int x, int y,
      final int width)
    {
        final long stock = mine.stock();
        final long cap = mine.cap();
        final int top = y;
        y = kit.heroCapped(graphics, x, y, width, "OR DANS LA MINE", stock, cap);
        kit.heroGauge(graphics, x, top, width, stock, cap);
        String timer = fullIn(mine, stock, cap);
        if (timer != null)
        {
            // Right of the card's title; shortened, then left out, when the card is too narrow for both
            final Font font = kit.font();
            final int free = width - 8 - 42 - font.width("OR DANS LA MINE") - 8;
            if (font.width(timer) > free)
            {
                timer = timer.replace("Pleine dans ", "");
            }
            if (font.width(timer) <= free)
            {
                final int tx = x + width - 8 - font.width(timer);
                graphics.drawString(font, timer, tx, top + 8, HERO_MUTED, false);
                if (stock < cap && mouseX >= tx && mouseX < x + width - 8 && mouseY >= top + 6 && mouseY < top + 18)
                {
                    kit.hint("La mine sera pleine dans " + timer.replace("Pleine dans ", "") + " au rythme actuel : ramassez avant, sinon elle s'arrête.");
                }
            }
        }

        y = production(kit, graphics, mouseX, mouseY, x, y, width, mine, stock >= cap);

        // Collecting is playing: the game opens, its result screen pays the stock and the bonus
        final long room = room(mine);
        final long amount = Math.min(stock, room);
        final String why = whyNot(mine, stock, room);
        final String partly = why == null && stock > room ? "Le trésor ne prend que " + BodyKit.couronnes(room) + " de plus : le reste attend dans la mine." : null;
        final String label = why == null ? "Ramasser " + BodyKit.couronnes(amount) : shortWhy(mine, stock, room);
        return kit.bigButton(graphics, mouseX, mouseY, x, y, width, label, why == null, why != null ? why : partly == null ? HOW : HOW + "\n" + partly,
          () -> play(mine.getPosition()), Anchors.MINE_PLAY) + 2;
    }

    private static final int HERO_MUTED = 0xFFD8BF8C;

    /**
     * Time left before the mine is full at its present pace (malus included); null when it is not filling.
     */
    @Nullable
    private static String fullIn(final BuildingMineCouronnes.View mine, final long stock, final long cap)
    {
        if (stock >= cap)
        {
            return "Pleine";
        }
        final double perHour = mine.ratePerHour() / Math.max(1.0, mine.slowdown());
        if (mine.ruined() || !mine.staffed() || perHour <= 0)
        {
            return null;
        }
        final long minutes = (long) Math.ceil((cap - stock) * 60.0 / perHour);
        final String left = minutes < 60 ? minutes + " min" : minutes / 60 + " h " + String.format("%02d", minutes % 60);
        return "Pleine dans " + left;
    }

    /**
     * The greyed button's own words for why nothing can be collected; the hover says more.
     */
    private static String shortWhy(final BuildingMineCouronnes.View mine, final long stock, final long room)
    {
        return !mine.bank() ? "Banque requise"
          : mine.assault() && !MineTuning.COLLECT_DURING_ASSAULT ? "Assaut en cours"
          : stock <= 0 ? "Rien à ramasser"
            : room <= 0 ? "Trésor plein" : "Rien à ramasser";
    }

    /**
     * The treasury's room for the mine's gold: none without a bank.
     */
    private static long room(final BuildingMineCouronnes.View mine)
    {
        return mine.bank() ? Math.max(0, mine.treasuryCapacity() - ClientTreasury.of(mine.getColony())) : 0;
    }

    @Nullable
    private static String whyNot(final BuildingMineCouronnes.View mine, final long stock, final long room)
    {
        return !mine.bank() ? "Construisez une Banque régionale : l'or de la mine se verse dans son trésor."
          : mine.assault() && !MineTuning.COLLECT_DURING_ASSAULT ? MineCollect.ASSAULT
          : stock <= 0 ? "La mine n'a encore rien extrait."
            : room <= 0 ? "Le trésor est plein : améliorez la banque, ou dépensez."
              : null;
    }

    private void play(final BlockPos mine)
    {
        if (game == null)
        {
            game = new FilonsGame(new Random(), FilonsSettings.record());
        }
        frozen = false;
        gameMine = mine;
        lastFrame = 0;
        aimYaw = 0;
        aimPitch = 0;
        game.start();
        if (FilonsSettings.aims())
        {
            FilonsMouse.capture();
        }
        PacketDistributor.sendToServer(new MineActionPayload(mine, MineActionPayload.GAME_START));
    }

    /**
     * The game in place of the stock card; under it, how to stop, or the result's collect and replay.
     */
    private int playing(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final BuildingMineCouronnes.View mine, final int x, int y,
      final int width)
    {
        final FilonsGame shown = game;
        if (!frozen)
        {
            step(shown);
        }
        sceneX = x;
        sceneY = y;
        sceneW = width;
        sceneH = FilonsScene.height(width);
        final boolean aiming = FilonsMouse.captured() || frozen && previewAim;
        FilonsScene.render(graphics, kit.font(), shown, sceneX, sceneY, sceneW, sceneH, aiming ? FilonsAim.project(aimYaw, aimPitch) : null);
        y += sceneH + 5;

        if (shown.running())
        {
            final String how = FilonsMouse.captured() ? "Souris capturée, visée façon Valorant · Échap pour arrêter."
              : "Clique les pépites · Échap pour arrêter. Règle ta sensibilité Valorant dans Réglages pour viser comme en jeu.";
            return kit.note(graphics, x + 2, y, width - 4, how, Palette.MUTED) + 4;
        }

        // The result: collect with the bonus, or play again
        final long stock = mine.stock();
        final long room = room(mine);
        final MineStock.Collect collect = MineStock.collect(stock * MineTuning.MILLI, room, shown.bonusPercent());
        final String why = whyNot(mine, stock, room);
        final List<String> labels = collect.base() <= 0 ? List.of("Rien à ramasser", "Rien")
          : collect.bonus() > 0 ? List.of("Ramasser " + Wallet.format(collect.base()) + " + " + Wallet.format(collect.bonus()) + " couronnes",
            "Ramasser " + Wallet.format(collect.base()) + " + " + Wallet.format(collect.bonus()), Wallet.format(collect.base()) + " + " + Wallet.format(collect.bonus()))
            : List.of("Ramasser " + BodyKit.couronnes(collect.base()), "Ramasser " + Wallet.format(collect.base()), Wallet.format(collect.base()));
        final String partly = why == null && collect.base() < stock
          ? "Le trésor ne prend que " + BodyKit.couronnes(room) + " de plus : " + BodyKit.couronnes(stock - collect.base()) + " restent dans la mine." : null;
        final String detail = collect.bonus() > 0 ? BodyKit.couronnes(collect.base()) + " de la mine, et " + BodyKit.couronnes(collect.bonus()) + " de bonus (+"
          + shown.bonusPercent() + " %) en plus." + (partly == null ? "" : "\n" + partly) : partly;
        y = kit.buttonPair(graphics, mouseX, mouseY, x, y, width, labels, why == null && !shown.locked(), why != null ? why : detail, () -> {
            // The tutorial's first collect closes the window, once the mine shows its gold gone; then banner, then the counters' tour
            FermetureEtape.armer(Parcours.FILONS);
            PacketDistributor.sendToServer(new MineActionPayload(mine.getPosition(), MineActionPayload.COLLECT_BONUS, shown.hits(), shown.shots()));
            stop();
        }, "Rejouer", HOW, () -> play(mine.getPosition()), Anchors.MINE_CASH);
        kit.button(graphics, mouseX, mouseY, x, y, "Retour", Ui.ButtonStyle.SECONDARY, true, "Revenir à la mine sans ramasser.", this::stop);
        return y + 20;
    }

    /**
     * Moves the game on by the time since the last frame, the crosshair by the mouse's counts; lets the mouse go when
     * the game ends or the window loses focus.
     */
    private void step(final FilonsGame shown)
    {
        final long now = Util.getMillis();
        final double dt = lastFrame == 0 ? 0 : (now - lastFrame) / 1000.0;
        lastFrame = now;
        if (FilonsMouse.captured())
        {
            if (!Minecraft.getInstance().isWindowActive())
            {
                stop();
                return;
            }
            final double[] moved = FilonsMouse.poll();
            final double[] aim = FilonsAim.turn(aimYaw, aimPitch, moved[0], moved[1], FilonsSettings.sensitivity());
            aimYaw = aim[0];
            aimPitch = aim[1];
        }
        if (shown.update(dt))
        {
            FilonsMouse.release();
            FilonsSounds.end();
            if (shown.newRecord())
            {
                FilonsSettings.setRecord(shown.record());
            }
        }
    }

    /**
     * A line: what the mine extracts now, or why it extracts nothing. A slowdown shows in red, explained on hover.
     */
    private static int production(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width,
      final BuildingMineCouronnes.View mine, final boolean full)
    {
        if (mine.ruined())
        {
            return kit.note(graphics, x + 2, y, width - 4, "En ruines depuis l'assaut : plus rien n'est extrait avant la reconstruction.", Palette.RED) + 5;
        }
        if (!mine.staffed())
        {
            return kit.note(graphics, x + 2, y, width - 4, "Aucun mineur : rien n'est extrait. Embauchez-en un ci-dessous.", Palette.RED) + 5;
        }
        if (full)
        {
            return kit.note(graphics, x + 2, y, width - 4, "Mine pleine : plus rien n'est extrait tant que l'or n'est pas ramassé.", Palette.AMBER_TEXT) + 5;
        }
        final int rate = mine.ratePerHour();
        final double slowdown = mine.slowdown();
        if (slowdown <= 1.0)
        {
            return kit.note(graphics, x + 2, y, width - 4, "Extrait " + BodyKit.couronnes(rate) + " par heure.", Palette.INK) + 5;
        }
        final int line = y;
        y = kit.note(graphics, x + 2, y, width - 4, "Extrait " + BodyKit.couronnes(Math.round(rate / slowdown)) + " par heure (" + Malus.percent(slowdown) + ")",
          Palette.RED) + 5;
        if (mouseY >= line && mouseY < y && mouseX >= x && mouseX < x + width)
        {
            kit.hint("Niveau " + mine.getBuildingLevel() + " : " + BodyKit.couronnes(rate) + " par heure.\nMineur affamé ou malade : " + Malus.times(slowdown)
                       + " moins vite (" + Malus.percent(slowdown) + ").\nNourrissez-le et soignez-le pour retrouver tout l'or.");
        }
        return y;
    }

    // --- Réglages: the aim, kept on this computer for this account ---

    private int settings(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final Font font = kit.font();
        Ui.label(graphics, font, "VISÉE DES FILONS", x + 2, y);
        y += 14;

        // Both fields on one line when they fit, one under the other otherwise
        final String sensLabel = "Sensibilité";
        final String dpiLabel = "DPI";
        final int labelW = Math.max(font.width(sensLabel), font.width(dpiLabel)) + 6;
        final int pairW = font.width(sensLabel) + 6 + 48 + 14 + font.width(dpiLabel) + 6 + 48;
        if (sensField != null && dpiField != null)
        {
            if (pairW <= width - 4)
            {
                graphics.drawString(font, sensLabel, x + 2, y + 2, Palette.INK, false);
                place(graphics, mouseX, mouseY, sensField, x + 2 + font.width(sensLabel) + 6, y);
                final int dx = x + 2 + font.width(sensLabel) + 6 + 48 + 14;
                graphics.drawString(font, dpiLabel, dx, y + 2, Palette.INK, false);
                place(graphics, mouseX, mouseY, dpiField, dx + font.width(dpiLabel) + 6, y);
                y += 17;
            }
            else
            {
                graphics.drawString(font, sensLabel, x + 2, y + 2, Palette.INK, false);
                place(graphics, mouseX, mouseY, sensField, x + 2 + labelW, y);
                y += 16;
                graphics.drawString(font, dpiLabel, x + 2, y + 2, Palette.INK, false);
                place(graphics, mouseX, mouseY, dpiField, x + 2 + labelW, y);
                y += 17;
            }
            final String error = !sensField.getValue().isBlank() && FilonsSettings.parseSensitivity(sensField.getValue()) <= 0
              ? "La sensibilité va de " + decimal(FilonsSettings.MIN_SENS) + " à " + decimal(FilonsSettings.MAX_SENS) + "."
              : !dpiField.getValue().isBlank() && FilonsSettings.parseDpi(dpiField.getValue()) <= 0
                ? "Le DPI va de " + Wallet.format(FilonsSettings.MIN_DPI) + " à " + Wallet.format(FilonsSettings.MAX_DPI) + "." : null;
            if (error != null)
            {
                y = kit.note(graphics, x + 2, y, width - 4, error, Palette.RED) + 3;
            }
        }

        final double sens = FilonsSettings.sensitivity();
        final int dpi = FilonsSettings.dpi();
        final String state = sens <= 0 ? "Non réglée : tu vises avec le curseur."
          : dpi <= 0 ? "Réglée : " + decimal(FilonsAim.degreesPerCount(sens)) + "° par point de souris. Ajoute ton DPI pour voir l'eDPI."
            : "eDPI " + Wallet.format(Math.round(FilonsAim.edpi(sens, dpi))) + " · " + decimal(Math.round(FilonsAim.cmPer360(sens, dpi) * 10) / 10.0) + " cm par tour complet.";
        y = kit.note(graphics, x + 2, y, width - 4, state, sens > 0 ? Palette.GREEN : Palette.MUTED) + 4;
        if (sens > 0)
        {
            kit.button(graphics, mouseX, mouseY, x + 2, y, "Viser au curseur", Ui.ButtonStyle.SECONDARY, true, "Efface la sensibilité et le DPI.", () -> {
                FilonsSettings.clearAim();
                if (sensField != null && dpiField != null)
                {
                    sensField.setValue("");
                    dpiField.setValue("");
                }
            });
            y += 18;
        }
        if (!FilonsMouse.rawSupported())
        {
            y = kit.note(graphics, x + 2, y, width - 4, "Mouvement brut de la souris indisponible sur cet ordinateur : l'accélération de Windows faussera un peu la "
              + "sensibilité.", Palette.RED) + 4;
        }

        y += 2;
        Ui.label(graphics, font, "RECORD", x + 2, y);
        y += 11;
        final int record = FilonsSettings.record();
        graphics.drawString(font, Component.literal(record > 0 ? record + (record > 1 ? " pépites" : " pépite") : "Pas encore joué").withStyle(ChatFormatting.BOLD),
          x + 2, y, Palette.INK, false);
        return y + 15;
    }

    private static void place(final GuiGraphics graphics, final int mouseX, final int mouseY, final EditBox field, final int x, final int y)
    {
        field.setX(x);
        field.setY(y);
        field.render(graphics, mouseX, mouseY, 0);
    }

    private static String decimal(final double value)
    {
        final String text = String.format(Locale.FRANCE, "%.3f", value);
        return text.replaceAll("0+$", "").replaceAll(",$", "");
    }

    // --- UiShot ---

    /**
     * Shows a frozen game: mid-play (with the crosshair when the aim is set) or its result.
     */
    void preview(final BlockPos mine, final FilonsGame.State state, final int hits, final int shots, final double time, final boolean newRecord, final boolean aim)
    {
        pendingPreview = () -> {
            game = new FilonsGame(new Random(7), newRecord ? 0 : hits + 6);
            game.freeze(state, hits, shots, time, newRecord);
            gameMine = mine;
            frozen = true;
            previewAim = aim;
            aimYaw = 12;
            aimPitch = -5;
        };
    }
}
