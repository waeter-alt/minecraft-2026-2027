package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientCrateStock;
import fr.kodistan.interregne.client.hut.recolte.RecolteGame;
import fr.kodistan.interregne.client.hut.recolte.RecolteScene;
import fr.kodistan.interregne.client.hut.recolte.RecolteSkins;
import fr.kodistan.interregne.client.hut.recolte.RecolteSounds;
import fr.kodistan.interregne.client.ui.FermetureEtape;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.DepotReserve;
import fr.kodistan.interregne.region.DepotTuning;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The Dépôt régional's body in its hut window: the reserve of the region's crate against its cap, and sending it to the
 * warehouse, plainly or after a game of La récolte for a bonus. The game plays right here, in place of the reserve card;
 * its result stays until the game's score expires, even when the window is closed and opened again. A second page lists
 * the crates the colony holds in its warehouse. The level and its upgrade are the hut window's.
 */
final class DepotBody implements HutBody
{
    private static final String CRATES = "caisses";
    private static final String HOW = "Attrape les ressources qui tombent pendant " + DepotTuning.GAME_SECONDS + " s : +" + DepotTuning.BONUS_PER_CATCH
      + " % de caisses par prise, jusqu'à +" + DepotTuning.BONUS_MAX + " %. Le jeu ne retire jamais de caisse.";

    @Nullable
    private static OpenComptoirPayload state;
    /** False for a UiShot preview: its fake data must not be replaced by the real server's answer. */
    private static boolean live = true;
    /** The next window's opening belongs to a UiShot preview: it keeps the fake data and asks the server nothing. */
    private static boolean previewOpening;
    private static int secondsLeft;
    private static int ticks;

    /** A finished game, kept until its score expires on the server: closing the window does not lose it. */
    private record Result(BlockPos depot, int caught, int missed, int best, long startMs)
    {
    }

    @Nullable
    private static Result last;
    /** The Dépôt whose last game expired unseen: its window says so until the next game. */
    @Nullable
    private static BlockPos expired;

    @Nullable
    private RecolteGame game;
    @Nullable
    private BlockPos gameDepot;
    private long gameStart;
    /** A UiShot freeze: the game is shown, never moved on. */
    private boolean frozen;
    private long lastFrame;
    @Nullable
    private Runnable pendingPreview;

    static void receive(final OpenComptoirPayload payload)
    {
        if (!live)
        {
            return;
        }
        state = payload;
        secondsLeft = payload.secondsLeft();
    }

    /**
     * Fake data that is never refreshed (UiShot); the next window opened keeps it.
     */
    static void preview(final OpenComptoirPayload payload)
    {
        state = payload;
        secondsLeft = payload.secondsLeft();
        live = false;
        previewOpening = true;
    }

    // --- What the hut window asks ---

    @Override
    public void opened(final IBuildingView building)
    {
        if (previewOpening)
        {
            previewOpening = false;
            return;
        }
        // A state from an earlier visit could be another Dépôt's or out of date: wait for the answer instead
        live = true;
        state = null;
        PacketDistributor.sendToServer(new RegionActionPayload(building.getPosition(), RegionActionPayload.COMPTOIR_OPEN, 0, 0));
    }

    @Override
    public List<Tab> tabs(final IBuildingView building)
    {
        return List.of(new Tab(CRATES, "Caisses", Icon.of(Crate.values()[0].stack(1))));
    }

    @Override
    public void tick(final IBuildingView building)
    {
        // UiShot's fake data stays still: its layout check gathers several frames, a moving timer overlapped itself there
        if (++ticks % 20 == 0 && secondsLeft > 0 && live)
        {
            secondsLeft--;
        }
    }

    @Override
    public boolean busy()
    {
        return game != null && game.state() != RecolteGame.State.IDLE;
    }

    /**
     * At GUI scale 4 the window's main column is too narrow for the game (Duncan, 2026-12-04): the game and its result
     * take the whole screen.
     */
    @Override
    public boolean fullscreen()
    {
        return busy() && net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() >= 4;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (game == null || frozen)
        {
            return false;
        }
        // Every click is the game's while it runs; the result ignores a stray click from its last seconds
        return game.running() || game.locked();
    }

    @Override
    public boolean escape()
    {
        // Only a game in progress is stopped; a finished one keeps its result and lets the window close, like ✕
        if (game != null && game.running() && !frozen)
        {
            discard();
            return true;
        }
        return false;
    }

    @Override
    public void removed()
    {
        RecolteSounds.clear();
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
        // A finished game is in last: the next window shows it again
        game = null;
    }

    @Nullable
    @Override
    public List<String> upgradeGains(final IBuildingView building, final int target)
    {
        final OpenComptoirPayload depot = state;
        if (depot == null || !depot.comptoir().equals(building.getPosition()) || target != depot.level() + 1 || depot.nextReserve() < 0)
        {
            return null;
        }
        final List<String> gains = new ArrayList<>();
        gains.add("+ Réserve " + depot.nextReserve() + " caisses");
        if (depot.nextSeconds() > 0)
        {
            gains.add("+ 1 caisse / " + BuildCosts.formatSeconds(depot.nextSeconds()));
        }
        return gains;
    }

    /**
     * Stops the game and forgets its result (Escape during a game, « Retour », cashed, played again).
     */
    private void discard()
    {
        RecolteSounds.clear();
        if (game != null)
        {
            game.abort();
        }
        last = null;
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
        final BlockPos pos = building.getPosition();
        if (busy() && !frozen && (!tab.isEmpty() || !pos.equals(gameDepot)))
        {
            // Left the page or another Dépôt's window: a game does not go on unseen (a finished one comes back with the page)
            if (game.running())
            {
                discard();
            }
            else
            {
                RecolteSounds.clear();
                game.abort();
            }
        }
        expire();
        if (tab.isEmpty())
        {
            restore(pos);
        }
        final OpenComptoirPayload depot = state;
        if (depot == null || !depot.comptoir().equals(pos))
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        if (CRATES.equals(tab))
        {
            return crates(kit, graphics, x, y, width);
        }
        return busy() ? playing(kit, graphics, mouseX, mouseY, depot, x, y, width) : reserve(kit, graphics, mouseX, mouseY, depot, x, y, width);
    }

    /**
     * A finished game whose score the server no longer takes is dropped, and the window says so.
     */
    private void expire()
    {
        final Result result = last;
        if (result != null && Util.getMillis() - result.startMs() > DepotTuning.GAME_MAX_MS)
        {
            last = null;
            expired = result.depot();
            if (game != null && !frozen && game.state() == RecolteGame.State.DONE)
            {
                game.abort();
            }
        }
    }

    /**
     * Shows again the result of this Dépôt's last game, when the window was closed on it.
     */
    private void restore(final BlockPos pos)
    {
        final Result result = last;
        if (busy() || result == null || !result.depot().equals(pos))
        {
            return;
        }
        game = new RecolteGame(new Random());
        game.freeze(RecolteGame.State.DONE, result.caught(), result.missed(), result.best(), 0, DepotTuning.GAME_SECONDS, RecolteGame.heapHeight(result.caught()));
        gameDepot = pos;
        gameStart = result.startMs();
        frozen = false;
        lastFrame = 0;
    }

    private int reserve(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final OpenComptoirPayload depot, final int x, int y,
      final int width)
    {
        final Crate crate = Crate.byId(depot.region());
        if (crate == null)
        {
            return y + Ui.banner(graphics, kit.font(), x, y, width, Ui.State.WAIT, "En attente", "la région n'est pas encore attribuée") + 21;
        }
        final String region = crate.regionName().isEmpty() ? "" : " · " + crate.regionName().toUpperCase(Locale.ROOT);
        final int top = y;
        final boolean full = depot.stock() >= depot.reserve();
        y = kit.hero(graphics, x, y, width, crate.stack(1), "RÉSERVE" + region, depot.stock() + " / " + depot.reserve() + (depot.reserve() > 1 ? " caisses" : " caisse"),
          full ? "Réserve pleine" : "Prochaine dans " + BuildCosts.formatSeconds(secondsLeft));
        kit.heroGauge(graphics, x, top, width, depot.stock(), depot.reserve());
        kit.anchor(Anchors.DEPOT_RESERVE, x, top, width, y - 6 - top);
        if (full)
        {
            y = kit.note(graphics, x + 2, y, width - 4, "Production arrêtée : encaisse la réserve pour la relancer.", Palette.AMBER_TEXT) + 4;
        }
        y = spoils(kit, graphics, mouseX, mouseY, depot, x, y, width);
        if (depot.comptoir().equals(expired))
        {
            y = kit.note(graphics, x + 2, y, width - 4, "Ta dernière partie a expiré : rejoue pour un bonus.", Palette.MUTED) + 4;
        }

        // Récolter (the game, then its result cashes) | Encaisser sans jouer
        final int total = total(depot);
        final Estimate plain = estimate(depot, crate, 0);
        final String why = whyNot(depot, total);
        final String playWhy = playWhy(depot, total);
        final Runnable play = () -> play(depot.comptoir(), crate);
        if (why == null)
        {
            final String n = String.valueOf(plain.sent());
            final String partly = plain.base() < total ? "\n" + partly(depot, total, plain) : "";
            // Same geometry as BodyKit.buttonPair: « Encaisser » is its second button
            final int cashW = kit.font().width("Encaisser " + n) + 16;
            kit.anchor(Anchors.DEPOT_CASH, x + width - cashW, y, cashW, 20);
            y = kit.buttonPair(graphics, mouseX, mouseY, x, y, width, List.of("Récolter"), playWhy == null, playWhy != null ? playWhy : HOW, play,
              "Encaisser " + n, "Envoie " + crates(plain.sent()) + " à l'entrepôt, sans bonus." + partly,
              () -> {
                  // The tutorial's first cash closes the window, once the reserve shows what left; « Prendre » never does
                  FermetureEtape.armer(Parcours.RECOLTE);
                  PacketDistributor.sendToServer(new RegionActionPayload(depot.comptoir(), RegionActionPayload.COMPTOIR_CASH, 0, 0));
              }, Anchors.DEPOT_HARVEST);
        }
        else
        {
            // Both greyed: the reason, short, in place of « Encaisser »; the hover says more
            final String motif = shortWhy(depot, total);
            final Font font = kit.font();
            final int sw = font.width(motif) + 16;
            final int mw = width - sw - 4;
            kit.bigButton(graphics, mouseX, mouseY, x, y, mw, "Récolter", playWhy == null, playWhy != null ? playWhy : HOW + "\n" + why, play, Anchors.DEPOT_HARVEST);
            final int sx = x + mw + 4;
            kit.anchor(Anchors.DEPOT_CASH, sx, y, sw, 20);
            final boolean over = Ui.inside(mouseX, mouseY, sx, y, sw, 20);
            Ui.button(graphics, font, sx, y, sw, 20, motif, Ui.ButtonStyle.SECONDARY, false, over);
            if (over)
            {
                kit.hint(why);
            }
            y += 25;
        }

        // Into the inventory, as before La récolte: the reserve only, on the spot, no bonus, even during an assault
        final int reserve = Math.max(0, depot.stock());
        kit.button(graphics, mouseX, mouseY, x, y, reserve > 0 ? "Prendre " + reserve : "Prendre", Ui.ButtonStyle.SECONDARY, reserve > 0,
          reserve > 0 ? "Met " + crates(reserve) + " de la réserve dans ton inventaire, sans bonus. À moins de 8 blocs du Dépôt." : "La réserve est vide.",
          () -> PacketDistributor.sendToServer(new RegionActionPayload(depot.comptoir(), RegionActionPayload.COMPTOIR_TAKE, 0, 0)));
        y += 18;
        final String rhythm = top(depot) ? "Niveau maximal · une caisse toutes les " + BuildCosts.formatSeconds(depot.seconds())
          : "Niveau " + (depot.level() + 1) + " : une caisse toutes les " + BuildCosts.formatSeconds(depot.nextSeconds()) + " (au lieu de "
            + BuildCosts.formatSeconds(depot.seconds()) + ")";
        return kit.note(graphics, x + 2, y + 2, width - 4, rhythm, Palette.MUTED) + 4;
    }

    /**
     * The pillaged crates, outside the cap, in one line; each type on hover.
     */
    private static int spoils(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final OpenComptoirPayload depot, final int x, int y,
      final int width)
    {
        final int pillaged = spoilTotal(depot);
        if (pillaged <= 0)
        {
            return y;
        }
        final int line = y;
        y = kit.note(graphics, x + 2, y, width - 4, "+ " + crates(pillaged) + " pillées, hors plafond", Palette.INK) + 4;
        if (mouseY >= line && mouseY < y && mouseX >= x && mouseX < x + width)
        {
            final StringBuilder detail = new StringBuilder("Butin d'assaut, encaissé avec la réserve :");
            final Crate[] types = Crate.values();
            for (int i = 0; i < depot.spoils().length && i < types.length; i++)
            {
                if (depot.spoils()[i] > 0)
                {
                    detail.append("\n").append(types[i].count(depot.spoils()[i]));
                }
            }
            kit.hint(detail.toString());
        }
        return y;
    }

    private static boolean top(final OpenComptoirPayload depot)
    {
        return depot.nextSeconds() <= 0 || depot.nextReserve() < 0;
    }

    private static int spoilTotal(final OpenComptoirPayload depot)
    {
        int sum = 0;
        for (final int spoil : depot.spoils())
        {
            sum += Math.max(0, spoil);
        }
        return sum;
    }

    private static int total(final OpenComptoirPayload depot)
    {
        return Math.max(0, depot.stock()) + spoilTotal(depot);
    }

    private static String crates(final int n)
    {
        return n + (n > 1 ? " caisses" : " caisse");
    }

    /**
     * Why nothing can be cashed now, in full; null when it can.
     */
    @Nullable
    private static String whyNot(final OpenComptoirPayload depot, final int total)
    {
        if (depot.assault() && !DepotTuning.CASH_DURING_ASSAULT)
        {
            return "Assaut en cours : les caisses restent dans la réserve jusqu'à la fin de l'assaut.";
        }
        if (total <= 0)
        {
            return "La réserve est vide : une caisse toutes les " + BuildCosts.formatSeconds(depot.seconds()) + ".";
        }
        if (depot.warehouse() == OpenComptoirPayload.WAREHOUSE_NONE)
        {
            return "Pas d'entrepôt : les caisses attendent dans la réserve.";
        }
        if (depot.warehouse() == OpenComptoirPayload.WAREHOUSE_UNLOADED)
        {
            return "Reviens dans " + depot.colonyName() + " pour récolter ou encaisser : les caisses attendent dans la réserve.";
        }
        if (depot.room() <= 0)
        {
            return "L'entrepôt est plein : les caisses attendent dans la réserve. Fais de la place dans ses étagères.";
        }
        return null;
    }

    /**
     * The same reason in a few words, for the greyed button.
     */
    private static String shortWhy(final OpenComptoirPayload depot, final int total)
    {
        return depot.assault() && !DepotTuning.CASH_DURING_ASSAULT ? "Assaut en cours"
          : total <= 0 ? "Réserve vide"
            : depot.warehouse() == OpenComptoirPayload.WAREHOUSE_NONE ? "Pas d'entrepôt"
              : depot.warehouse() == OpenComptoirPayload.WAREHOUSE_UNLOADED ? "Hors de la ville"
                : "Entrepôt plein";
    }

    /**
     * Why a game cannot start; null when it can. The same reasons as cashing, a warehouse out of reach included: its score
     * lasts {@link DepotTuning#GAME_MAX_MS}, too short to come back into the colony, so a game there would be lost.
     */
    @Nullable
    private static String playWhy(final OpenComptoirPayload depot, final int total)
    {
        return whyNot(depot, total);
    }

    /**
     * What cashing would send, as the server works it out ({@link DepotReserve#cash}): the reserve with its carried
     * thousandths, then the spoils without, in the room left. An estimate: the server's message gives what was stored.
     */
    private record Estimate(int base, int sent, int bonus, int carry)
    {
    }

    private static Estimate estimate(final OpenComptoirPayload depot, @Nullable final Crate crate, final int percent)
    {
        int room = depot.warehouse() == OpenComptoirPayload.WAREHOUSE_READY ? Math.max(0, depot.room()) : 0;
        int base = 0;
        int sent = 0;
        int bonus = 0;
        int carry = depot.carryMilli();
        if (crate != null && depot.stock() > 0)
        {
            final DepotReserve.Cash own = DepotReserve.cash(depot.stock(), depot.carryMilli(), percent, room);
            base += own.base();
            sent += own.sent();
            bonus += own.bonus();
            carry = own.carry();
            room -= own.sent();
        }
        for (final int spoil : depot.spoils())
        {
            if (spoil > 0)
            {
                final DepotReserve.Cash taken = DepotReserve.cash(spoil, 0, percent, Math.max(0, room));
                base += taken.base();
                sent += taken.sent();
                bonus += taken.bonus();
                room -= taken.sent();
            }
        }
        return new Estimate(base, sent, bonus, carry);
    }

    private static String partly(final OpenComptoirPayload depot, final int total, final Estimate estimate)
    {
        final int left = total - estimate.base();
        return "L'entrepôt ne prend que " + crates(depot.room()) + " : " + crates(left) + (left > 1 ? " restent" : " reste") + " dans la réserve.";
    }

    private void play(final BlockPos depot, final Crate crate)
    {
        if (game == null)
        {
            game = new RecolteGame(new Random());
        }
        RecolteSounds.clear();
        frozen = false;
        gameDepot = depot;
        lastFrame = 0;
        last = null;
        if (depot.equals(expired))
        {
            expired = null;
        }
        game.setSpark(RecolteSkins.of(crate).spark());
        game.start();
        gameStart = Util.getMillis();
        PacketDistributor.sendToServer(new RegionActionPayload(depot, RegionActionPayload.COMPTOIR_GAME_START, 0, 0));
    }

    /**
     * The game in place of the reserve card; under it, how to stop, or the result's cash and replay.
     */
    private int playing(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final OpenComptoirPayload depot, final int x, int y,
      final int width)
    {
        final RecolteGame shown = game;
        final Crate crate = Crate.byId(depot.region());
        final int sceneH = RecolteScene.height(width);
        if (!frozen)
        {
            if (shown.running())
            {
                shown.moveTo(RecolteScene.sceneX(mouseX, x, width));
            }
            step(shown, depot.comptoir());
            RecolteSounds.pump(shown);
        }
        RecolteScene.render(graphics, kit.font(), shown, crate, x, y, width, sceneH);
        y += sceneH + 5;

        if (shown.running())
        {
            return kit.note(graphics, x + 2, y, width - 4, "La caisse suit la souris : attrape les ressources · Échap pour arrêter.", Palette.MUTED) + 4;
        }

        // The result: cash the reserve with the bonus, or play again
        final int total = total(depot);
        final int percent = shown.bonusPercent();
        final Estimate cash = estimate(depot, crate, percent);
        final String why = whyNot(depot, total);
        final List<String> labels;
        if (why != null)
        {
            labels = List.of(shortWhy(depot, total));
        }
        else if (cash.bonus() > 0)
        {
            labels = List.of("Encaisser " + cash.base() + " + " + cash.bonus() + " caisses", "Encaisser " + cash.base() + " + " + cash.bonus(),
              cash.base() + " + " + cash.bonus());
        }
        else
        {
            labels = List.of("Encaisser " + crates(cash.sent()), "Encaisser " + cash.sent(), String.valueOf(cash.sent()));
        }
        final StringBuilder detail = new StringBuilder();
        detail.append(cash.base()).append(" de la réserve");
        if (cash.bonus() > 0)
        {
            detail.append(" et ").append(cash.bonus()).append(" de bonus (+").append(percent).append(" %)");
        }
        detail.append(cash.sent() > 1 ? " partent" : " part").append(" à l'entrepôt");
        if (cash.carry() > 0)
        {
            detail.append(" ; ").append(String.format(Locale.FRANCE, "%.2f", cash.carry() / (double) DepotTuning.MILLI)).append(" reporté à la prochaine collecte");
        }
        detail.append(".");
        if (cash.base() < total)
        {
            detail.append("\n").append(partly(depot, total, cash));
        }
        y = kit.buttonPair(graphics, mouseX, mouseY, x, y, width, labels, why == null && !shown.locked(), why != null ? why : detail.toString(), () -> {
            FermetureEtape.armer(Parcours.RECOLTE);
            PacketDistributor.sendToServer(new RegionActionPayload(depot.comptoir(), RegionActionPayload.COMPTOIR_CASH_BONUS, shown.missed(), shown.caught()));
            discard();
        }, "Rejouer", playWhy(depot, total) != null ? playWhy(depot, total) : HOW, () -> {
            if (playWhy(depot, total) == null && crate != null)
            {
                play(depot.comptoir(), crate);
            }
        }, Anchors.DEPOT_BONUS);
        kit.button(graphics, mouseX, mouseY, x, y, "Retour", Ui.ButtonStyle.SECONDARY, true, "Revenir à la réserve sans encaisser : le bonus est perdu.", this::discard);
        return y + 20;
    }

    /**
     * Moves the game on by the time since the last frame; keeps its result once it ends.
     */
    private void step(final RecolteGame shown, final BlockPos depot)
    {
        final long now = Util.getMillis();
        final double dt = lastFrame == 0 ? 0 : (now - lastFrame) / 1000.0;
        lastFrame = now;
        if (shown.update(dt))
        {
            last = new Result(depot, shown.caught(), shown.missed(), shown.best(), gameStart);
        }
    }

    private static int crates(final BodyKit kit, final GuiGraphics graphics, final int x, int y, final int width)
    {
        Ui.label(graphics, kit.font(), "CAISSES À L'ENTREPÔT DE LA VILLE", x, y);
        y += 11;
        final Crate[] all = Crate.values();
        // One column when two would cut the names
        final int columns = width >= 250 ? 2 : 1;
        final int columnW = (width - 3) / columns;
        for (int i = 0; i < all.length; i++)
        {
            final int cx = x + (i % columns) * (columnW + 3);
            final int cy = y + (i / columns) * 20;
            Icon.of(all[i].stack(1)).draw(graphics, cx, cy, 16);
            kit.slot(cx, cy, 16, all[i].stack(1));
            graphics.drawString(kit.font(), kit.fit(all[i].displayName(), columnW - 50), cx + 20, cy + 4, Palette.INK, false);
            final String count = String.valueOf(ClientCrateStock.get(all[i]));
            graphics.drawString(kit.font(), Component.literal(count).withStyle(ChatFormatting.BOLD), cx + columnW - 4 - kit.font().width(count), cy + 4, Palette.INK, false);
        }
        return y + ((all.length + columns - 1) / columns) * 20;
    }

    // --- UiShot ---

    /**
     * Shows a frozen game of La récolte from the next window's first frame: countdown, mid-play or its result.
     */
    void preview(final BlockPos depot, final RecolteGame.State shown, final int caught, final int missed, final int best, final int streak, final double time,
      final double heap)
    {
        pendingPreview = () -> {
            game = new RecolteGame(new Random(7));
            final OpenComptoirPayload payload = state;
            final Crate crate = payload == null ? null : Crate.byId(payload.region());
            game.setSpark(RecolteSkins.of(crate).spark());
            game.freeze(shown, caught, missed, best, streak, time, heap);
            gameDepot = depot;
            gameStart = Util.getMillis();
            frozen = true;
        };
    }
}
