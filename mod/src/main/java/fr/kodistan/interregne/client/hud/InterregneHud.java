package fr.kodistan.interregne.client.hud;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.hut.ClientDiplomacy;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.zone.PanneauZone;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.world.effect.MobEffects;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * The always-visible score in the top-right corner: the Influence of the player's colony (a purple star, Humankind style)
 * and the Couronnes carried, each with a short floating "+5" / "-5" when it changes.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class InterregneHud
{
    private static final ResourceLocation INFLUENCE_ICON = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");
    private static final ResourceLocation COIN_ICON      = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_coin.png");
    private static final ResourceLocation BANK_ICON      = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_bank.png");
    private static final ResourceLocation REGION_ICON    = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_region.png");
    private static final ResourceLocation WAR_ICON       = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_war.png");
    private static final ResourceLocation PURSE_ICON     = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_purse.png");
    private static final ResourceLocation DIPLOMACY_ICON = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_diplomacy.png");
    private static final ResourceLocation SKILL_TREE_ICON = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_skilltree.png");
    /** Puffish Skills' "Open Skill Tree" mapping, which the RPG Series Skill Tree mod uses. */
    private static final String SKILL_TREE_KEY = "key.puffish_skills.open";
    private static final int MAX_KEY_WIDTH = 52;

    private static final int PAPER       = 0xFFE9D8A6;
    private static final int PAPER_EDGE  = 0xFF4A2E16;
    private static final int PAPER_LIGHT = 0xFFFFF4D2;
    private static final int INK         = 0xFF4A2A10;
    private static final int TAB         = 14;
    private static final int TAB_ICON    = 10;
    private static final int TAB_GAP     = 2;

    private static final int PURPLE = 0xFFB27CFF;
    private static final int GOLD   = 0xFFFFC940;
    private static final int GAIN   = 0xFF7CFF8A;
    private static final int LOSS   = 0xFFFF6B6B;

    private static final int LEATHER        = 0xE05C3A21;
    private static final int LEATHER_EDGE   = 0xFF2E1B0E;
    private static final int LEATHER_LIGHT  = 0xFF7A5232;
    private static final int VELVET         = 0xE02E1A52;
    private static final int VELVET_EDGE    = 0xFF140A28;
    private static final int VELVET_LIGHT   = 0xFF4E3282;

    private static final int STAR_ICON   = 11;
    private static final int COIN_ICON_SIZE = 14;
    private static final int PILL        = 18;
    private static final double SCREEN_SIZE = 1.95;
    private static final int MARGIN      = 6;
    private static final int LINE        = 21;
    private static final long FLOAT_MS   = 1800;
    private static final String MIN_WIDTH_SAMPLE = "00 000";

    private static long influence;
    private static int influenceColony = -1;

    /**
     * The Influence of the player's colony as last heard from the server (0 without a colony).
     */
    public static long influence()
    {
        if (fr.kodistan.interregne.client.dev.DevOverrides.influence != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.influence;
        }
        return influence;
    }
    private static long influenceDelta;
    private static long influenceChangedAt;

    /**
     * The colony whose Influence {@link #influence()} shows, -1 without a colony: a screen showing that colony reads the live value.
     */
    public static int influenceColony()
    {
        return influenceColony;
    }

    private static long bank;
    private static long regional;
    private static boolean walletKnown;

    private static long gold = -1;
    private static long goldDelta;
    private static long goldChangedAt;

    @Nullable
    private static KeyMapping skillTreeKey;
    private static boolean skillTreeKnown;

    /** What the counters top right show, each with its own place on screen. */
    public enum Compteur
    {
        INFLUENCE, OR, IMPERIALE, REGIONALE, BOURSE
    }

    /** Where each counter was drawn last, {x, y, width, height} on the interface's grid; empty while they are hidden. */
    private static final java.util.Map<Compteur, int[]> ZONES = new java.util.EnumMap<>(Compteur.class);

    private InterregneHud()
    {
    }

    @Nullable
    public static int[] zone(final Compteur compteur)
    {
        return ZONES.get(compteur);
    }

    /** All the counters together at the last frame, {left, top, right, bottom}, or null while they are hidden. */
    @Nullable
    public static int[] compteurs()
    {
        if (ZONES.isEmpty())
        {
            return null;
        }
        return new int[] {ZONES.values().stream().mapToInt(z -> z[0]).min().getAsInt(), ZONES.values().stream().mapToInt(z -> z[1]).min().getAsInt(),
          ZONES.values().stream().mapToInt(z -> z[0] + z[2]).max().getAsInt(), basCompteurs()};
    }

    /** The row under the counters and the crates' plate at the last frame, 0 while they are hidden. */
    private static int basCompteurs()
    {
        int bas = basCaisses;
        for (final int[] each : ZONES.values())
        {
            bas = Math.max(bas, each[1] + each[3]);
        }
        return bas;
    }

    private static int basCaisses;

    /** Where the game's effect icons are drawn, {left, top, right, bottom}, or null without any: the good ones in the first row, the others under. */
    @Nullable
    public static int[] effets(final Minecraft minecraft, final int width)
    {
        int bons = 0;
        int mauvais = 0;
        for (final net.minecraft.world.effect.MobEffectInstance each : minecraft.player == null ? java.util.List.<net.minecraft.world.effect.MobEffectInstance>of() : minecraft.player.getActiveEffects())
        {
            if (each.showIcon())
            {
                if (each.getEffect().value().isBeneficial())
                {
                    bons++;
                }
                else
                {
                    mauvais++;
                }
            }
        }
        if (bons + mauvais == 0)
        {
            return null;
        }
        final int haut = basCompteurs();
        return new int[] {width - 25 * Math.max(bons, mauvais), haut + (bons > 0 ? 1 : 27), width, haut + (mauvais > 0 ? 51 : 25)};
    }

    /** Where the key tabs of the right edge were drawn last, {left, top, right, bottom}, or null without any. */
    @Nullable
    private static int[] onglets;
    /** The G key's tab alone, same grid, or null: where the Intendance's banner flies. */
    @Nullable
    private static int[] ongletG;

    @Nullable
    static int[] ongletG()
    {
        return ongletG;
    }

    /** The size of the counters and tabs: the same on screen as at GUI scale 2. */
    static float echelle(final Minecraft minecraft)
    {
        final double guiScale = minecraft.getWindow().getGuiScale();
        return guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
    }

    @Nullable
    public static int[] onglets()
    {
        return onglets;
    }

    private static void zone(final Compteur compteur, final float scale, final int x, final int y, final int width, final int height)
    {
        final int x0 = (int) Math.floor(x * scale);
        final int y0 = (int) Math.floor(y * scale);
        ZONES.put(compteur, new int[] {x0, y0, (int) Math.ceil((x + width) * scale) - x0, (int) Math.ceil((y + height) * scale) - y0});
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "score"), InterregneHud::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "key_hints"), InterregneHud::renderKeyHints);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "crates"), InterregneHud::renderCrates);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "panneau_zone"), PanneauZone::render);
        // The game draws its effect icons in the corner the counters hold: they go under them
        event.wrapLayer(VanillaGuiLayers.EFFECTS, couche -> (graphics, delta) ->
        {
            graphics.pose().pushPose();
            graphics.pose().translate(0, basCompteurs(), 0);
            couche.render(graphics, delta);
            graphics.pose().popPose();
        });
    }

    /**
     * Called when the server sends the player's Imperial Bank and regional treasury balances.
     */
    public static void setWallet(final long bankBalance, final long regionalBalance)
    {
        if (!walletKnown)
        {
            // The first balances are not a gain: no floating "+N"
            walletKnown = true;
            gold = -1;
        }
        bank = bankBalance;
        regional = regionalBalance;
    }

    /**
     * Called when the server sends the Influence of the player's colony.
     */
    public static void setInfluence(final long value, final long delta, final int colony)
    {
        influenceColony = colony;
        influence = value;
        if (delta != 0)
        {
            influenceDelta = delta;
            influenceChangedAt = net.minecraft.Util.getMillis();
        }
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        ZONES.clear();
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()
            || fr.kodistan.interregne.client.arena.ClientArena.inArena())
        {
            return;
        }
        // Gold and Influence belong to a town: nothing to show before he founds or joins one (conception 4, moment 1)
        if (DevOverrides.treasury == null && !fr.kodistan.interregne.client.colony.VilleJoueur.aUneVille())
        {
            return;
        }

        final long carried = Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
        final long total = carried + bank + regional;
        if (gold >= 0 && total != gold)
        {
            goldDelta = total - gold;
            goldChangedAt = net.minecraft.Util.getMillis();
        }
        gold = total;

        final Font font = minecraft.font;
        // Same size on screen as at GUI scale 2: 65 % at scale 3, smaller still above, anchored top-right
        final double guiScale = minecraft.getWindow().getGuiScale();
        final float scale = guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);
        final int right = (int) (graphics.guiWidth() / scale) - MARGIN;
        final String influenceText = Wallet.format(influence);
        final String goldText = Wallet.format(gold);
        final String[] tabs = {compact(bank), compact(regional), compact(carried)};
        int tabWidth = 0;
        for (final String tab : tabs)
        {
            tabWidth = Math.max(tabWidth, 3 + TAB_ICON + 2 + font.width(tab) + 3);
        }
        final int plateWidth = 3 * tabWidth + 2 * TAB_GAP;
        final int textWidth = Math.max(Math.max(font.width(MIN_WIDTH_SAMPLE), plateWidth - 28), Math.max(font.width(influenceText), font.width(goldText)));
        drawLine(graphics, font, right, MARGIN, textWidth, INFLUENCE_ICON, STAR_ICON, VELVET, VELVET_EDGE, VELVET_LIGHT,
          influenceText, PURPLE, influenceDelta, influenceChangedAt);

        // The three papers slide out from under the leather wallet: Imperial Bank, regional treasury, carried
        final int goldY = MARGIN + LINE;
        final int left = right - (textWidth + 28);
        final int width = (right - left - 2 * TAB_GAP) / 3;
        final ResourceLocation[] icons = {BANK_ICON, REGION_ICON, PURSE_ICON};
        final Compteur[] papers = {Compteur.IMPERIALE, Compteur.REGIONALE, Compteur.BOURSE};
        zone(Compteur.INFLUENCE, scale, left, MARGIN, right - left, PILL);
        zone(Compteur.OR, scale, left, goldY, right - left, PILL);
        for (int i = 0; i < 3; i++)
        {
            final int x = left + i * (width + TAB_GAP);
            final int top = goldY + PILL - 3;
            roundedPlate(graphics, x, top, x + width, top + TAB, PAPER, PAPER_EDGE, PAPER_LIGHT);
            // Its top slides under the leather: only what shows
            zone(papers[i], scale, x, goldY + PILL, width, TAB - 3);
            final int textW = font.width(tabs[i]);
            final int contentX = x + (width - (TAB_ICON + 2 + textW)) / 2;
            graphics.blit(icons[i], contentX, top + 3, TAB_ICON, TAB_ICON, 0, 0, 16, 16, 16, 16);
            graphics.drawString(font, tabs[i], contentX + TAB_ICON + 2, top + 4, INK, false);
        }
        drawLine(graphics, font, right, goldY, textWidth, COIN_ICON, COIN_ICON_SIZE, LEATHER, LEATHER_EDGE, LEATHER_LIGHT,
          goldText, GOLD, goldDelta, goldChangedAt);

        graphics.pose().popPose();
    }

    /**
     * One right-aligned plate (velvet for Influence, leather for gold): floating change, value, then the icon at the edge.
     */
    private static void drawLine(
      final GuiGraphics graphics,
      final Font font,
      final int right,
      final int y,
      final int textWidth,
      final ResourceLocation icon,
      final int size,
      final int fill,
      final int edge,
      final int light,
      final String value,
      final int color,
      final long change,
      final long changedAt)
    {
        final int slot = right - 4 - COIN_ICON_SIZE;
        final int textRight = slot - 4;
        final int textX = textRight - font.width(value);
        final int left = textRight - textWidth - 6;
        roundedPlate(graphics, left, y, right, y + PILL, fill, edge, light);

        graphics.blit(icon, slot + (COIN_ICON_SIZE - size) / 2, y + (PILL - size) / 2, size, size, 0, 0, 16, 16, 16, 16);
        final int textY = y + (PILL - font.lineHeight) / 2 + 1;
        graphics.drawString(font, value, textX, textY, color, true);

        final long age = net.minecraft.Util.getMillis() - changedAt;
        if (change != 0 && age < FLOAT_MS)
        {
            final float fade = 1.0F - (float) age / FLOAT_MS;
            final int alpha = Math.max(8, (int) (fade * 255)) << 24;
            final String text = (change > 0 ? "+" : "−") + Wallet.format(Math.abs(change));
            final int rise = (int) ((1.0F - fade) * 6);
            graphics.drawString(font, text, left - 4 - font.width(text), textY - rise, ((change > 0 ? GAIN : LOSS) & 0xFFFFFF) | alpha, true);
        }
    }

    /**
     * Short amounts for the small papers: 950, 5,7k, 12k, 1,2M.
     */
    /** Couronnes carried in the main inventory. */
    public static long carried()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (fr.kodistan.interregne.client.dev.DevOverrides.purse != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.purse;
        }
        return minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
    }

    /** The player's Imperial Bank balance, as last heard from the server. */
    public static long bank()
    {
        if (DevOverrides.bank != null || DevOverrides.purse != null)
        {
            return DevOverrides.bank == null ? 0 : DevOverrides.bank;
        }
        return bank;
    }

    /** What pays for a purchase in the imperial city, by the server's own rule. */
    public static fr.kodistan.interregne.economy.CitePurse citePurse()
    {
        return new fr.kodistan.interregne.economy.CitePurse(carried(), bank());
    }

    /** The Imperial Bank's icon, as on the counters. */
    public static void bankIcon(final GuiGraphics graphics, final int x, final int y, final int size)
    {
        graphics.blit(BANK_ICON, x, y, size, size, 0, 0, 16, 16, 16, 16);
    }

    /** The player's colony's regional treasury, as last heard from the server. */
    public static long regional()
    {
        return regional;
    }

    public static String compact(final long value)
    {
        if (value < 1_000)
        {
            return Long.toString(value);
        }
        if (value < 1_000_000)
        {
            return value < 10_000 ? String.format(java.util.Locale.FRANCE, "%.1fk", value / 1_000.0) : (value / 1_000) + "k";
        }
        return value < 10_000_000 ? String.format(java.util.Locale.FRANCE, "%.1fM", value / 1_000_000.0) : (value / 1_000_000) + "M";
    }

    /**
     * Crates are heavy: while the player carries some, a small paper under the wallet shows how many, in red once they
     * slow the player down. Nothing at all without crates. Whether they slow is read from the effect itself: the weight
     * settings are the server's.
     */
    private static void renderCrates(final GuiGraphics graphics, final DeltaTracker delta)
    {
        basCaisses = 0;
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()
            || fr.kodistan.interregne.client.arena.ClientArena.inArena())
        {
            return;
        }
        final boolean fake = DevOverrides.crates != null;
        final int carried = fake ? DevOverrides.crates : CrateStores.countAll(new PlayerMainInvWrapper(minecraft.player.getInventory()));
        if (carried <= 0)
        {
            return;
        }
        final boolean slowed = fake || minecraft.player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
        final Font font = minecraft.font;
        final double guiScale = minecraft.getWindow().getGuiScale();
        final float scale = guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);
        final int right = (int) (graphics.guiWidth() / scale) - MARGIN;
        // Just under the three papers of the wallet
        final int top = MARGIN + LINE + PILL - 3 + TAB + 3;
        final String count = Integer.toString(carried);
        final int width = 3 + TAB_ICON + 2 + font.width(count) + 3;
        basCaisses = (int) Math.ceil((top + TAB) * scale);
        final int left = right - width;
        roundedPlate(graphics, left, top, right, top + TAB, PAPER, PAPER_EDGE, PAPER_LIGHT);
        graphics.pose().pushPose();
        graphics.pose().translate(left + 3, top + 2, 0);
        graphics.pose().scale(TAB_ICON / 16F, TAB_ICON / 16F, 1);
        graphics.renderItem(Crate.BOIS.stack(1), 0, 0);
        graphics.pose().popPose();
        graphics.drawString(font, count, left + 3 + TAB_ICON + 2, top + 4, slowed ? LOSS : INK, false);
        graphics.pose().popPose();
    }

    /**
     * Key reminders glued to the right edge of the screen: Diplomacy (the sealed declaration while the player's colony
     * is at war, the time before the troops arrive under it) and, just under it, the Skill Tree of the RPG mods when one is installed.
     * Neither key is a Minecraft habit, so they are always shown, with the key the player really bound.
     */
    private static void renderKeyHints(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        onglets = null;
        ongletG = null;
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()
            || fr.kodistan.interregne.client.arena.ClientArena.inArena())
        {
            return;
        }
        final Font font = minecraft.font;
        // While the level-up badge (points to spend) sits beside the hotbar, it carries the K key: no second tab
        // K waits with the level-ups the tutorial holds back; G, for a town to talk for (naif-3, 003: G before founding)
        final KeyMapping skillTree = fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud.badgeVisible()
                                     || fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauHud.retenu() ? null : skillTreeKey(minecraft);
        final IColonyView ville = DiplomacyKey.playerColony(minecraft) instanceof IColonyView view && view.getTownHall() != null ? view : null;
        final boolean diplomacy = ville != null;
        final String[] keys = new String[(diplomacy ? 1 : 0) + (skillTree == null ? 0 : 1)];
        if (keys.length == 0)
        {
            return;
        }
        final ResourceLocation[] icons = new ResourceLocation[keys.length];
        if (diplomacy)
        {
            keys[0] = keyLabel(font, DiplomacyKey.MAPPING);
            icons[0] = atWar(minecraft) ? WAR_ICON : DIPLOMACY_ICON;
        }
        if (skillTree != null)
        {
            keys[keys.length - 1] = keyLabel(font, skillTree);
            icons[keys.length - 1] = SKILL_TREE_ICON;
        }

        final double guiScale = minecraft.getWindow().getGuiScale();
        final float scale = guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);
        final int screenRight = (int) Math.ceil(graphics.guiWidth() / scale);
        final int middle = (int) (graphics.guiHeight() / scale) / 2;

        // One width for every tab, so the stack stays flush against the edge
        int keyWidth = 11;
        for (final String key : keys)
        {
            keyWidth = Math.max(keyWidth, font.width(key) + 5);
        }
        final int width = 4 + keyWidth + 1 + 16 + 2;
        final String arriveeTroupes = diplomacy ? arriveeTroupes(ville.getID()) : null;
        final int height = 20;
        final int horlogeH = arriveeTroupes == null ? 0 : 10;
        final int pile = keys.length * height + (keys.length - 1) * TAB_GAP + horlogeH;
        final int left = screenRight - width;
        int top = middle - pile / 2;
        onglets = new int[] {(int) Math.floor(left * scale), (int) Math.floor(top * scale), graphics.guiWidth(),
          (int) Math.ceil((top + pile) * scale)};
        // The Intendance's banner lands on the G tab: it swells, then settles
        final float arrivee = AlertesHud.depuisArrivee();
        final float gonfle = diplomacy && arrivee >= 0 ? 1 + Math.max(0, 0.45F - arrivee * 1.6F) : 1;
        if (diplomacy)
        {
            ongletG = new int[] {(int) Math.floor(left * scale), (int) Math.floor(top * scale), graphics.guiWidth(), (int) Math.ceil((top + height + horlogeH) * scale)};
        }
        for (int i = 0; i < keys.length; i++)
        {
            final boolean ongletDeG = diplomacy && i == 0;
            final int hauteur = height + (ongletDeG ? horlogeH : 0);
            if (ongletDeG)
            {
                graphics.pose().pushPose();
                gonfler(graphics, gonfle, (left + screenRight) / 2F, top + hauteur / 2F);
            }
            // Two pixels past the edge: the right rounded corners fall off-screen and the tab looks glued to the border
            roundedPlate(graphics, left, top, screenRight + 2, top + hauteur, PAPER, PAPER_EDGE, PAPER_LIGHT);
            if (ongletDeG && arriveeTroupes != null)
            {
                graphics.drawString(font, arriveeTroupes, (left + screenRight + 1 - font.width(arriveeTroupes)) / 2, top + 19, 0xFFA32D2D, false);
            }
            keycap(graphics, font, left + 4, top + 4, keyWidth, keys[i]);
            graphics.blit(icons[i], left + 4 + keyWidth + 1, top + 2, 16, 16, 0, 0, 16, 16, 16, 16);
            if (ongletDeG)
            {
                if (arrivee >= 0 && arrivee < 1)
                {
                    AlertesHud.cadre(graphics, left, top, screenRight + 2, top + hauteur, Dessin.alpha(0xFFFFCF4A, (float) Math.sin(arrivee * 3) * 0.5F));
                }
                graphics.pose().popPose();
            }
            top += hauteur + TAB_GAP;
        }
        graphics.pose().popPose();
        if (diplomacy)
        {
            pastille(graphics, font, AlertesHud.pastille(ville), gonfle);
        }
    }

    private static void gonfler(final GuiGraphics graphics, final float zoom, final float cx, final float cy)
    {
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().scale(zoom, zoom, 1);
        graphics.pose().translate(-cx, -cy, 0);
    }

    /** The red figure on the corner of the G tab: what waits at the Intendance. Full size, as the text of the game. */
    private static void pastille(final GuiGraphics graphics, final Font font, final int nombre, final float zoom)
    {
        if (nombre <= 0 || ongletG == null)
        {
            return;
        }
        final String texte = AlertesTextes.pastille(nombre);
        final int w = font.width(texte) + 5;
        // Grows to the left: « 9+ » would hide the key otherwise
        final int x = ongletG[0] + 5 - w;
        final int y = ongletG[1] - 5;
        graphics.pose().pushPose();
        gonfler(graphics, zoom, (ongletG[0] + ongletG[2]) / 2F, (ongletG[1] + ongletG[3]) / 2F);
        graphics.fill(x, y, x + w, y + 11, 0xFF6E1010);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 10, 0xFFC82424);
        graphics.drawString(font, texte, x + 3, y + 2, 0xFFFFFFFF, false);
        graphics.pose().popPose();
        // The markers laid over the world keep off the badge too
        onglets = new int[] {Math.min(onglets[0], x), Math.min(onglets[1], y), onglets[2], onglets[3]};
    }

    /**
     * The Skill Tree key of the RPG mods (Puffish Skills, which Skill Tree builds on), looked up by name in the
     * player's own key mappings so a rebind follows; null when no such mod is installed.
     */
    @Nullable
    private static KeyMapping skillTreeKey(final Minecraft minecraft)
    {
        if (!skillTreeKnown)
        {
            skillTreeKnown = true;
            for (final KeyMapping mapping : minecraft.options.keyMappings)
            {
                if (SKILL_TREE_KEY.equals(mapping.getName()))
                {
                    skillTreeKey = mapping;
                    break;
                }
            }
        }
        return skillTreeKey;
    }

    /**
     * What goes on the keycap: the key name, a dash when unbound, cut short rather than overflowing the tab.
     */
    static String keyLabel(final Font font, final KeyMapping mapping)
    {
        if (mapping.isUnbound())
        {
            return "-";
        }
        return font.plainSubstrByWidth(mapping.getTranslatedKeyMessage().getString(), MAX_KEY_WIDTH);
    }

    /** The time before the next troops of a war of this town arrive, « 2:41 », or null when none are on their way. */
    @Nullable
    private static String arriveeTroupes(final int ville)
    {
        final DiplomacySyncPayload diplomacy = ClientDiplomacy.of(ville);
        final int secondes = diplomacy == null ? -1 : diplomacy.entries().stream()
          .filter(e -> e.etat() == DiplomacySyncPayload.Etat.MARCHE && e.arrivee() != DiplomacySyncPayload.ATTEND_LE_JOUEUR)
          .mapToInt(e -> ClientDiplomacy.avantArrivee(ville, e)).min().orElse(-1);
        return secondes < 0 ? null : secondes / 60 + ":" + String.format("%02d", secondes % 60);
    }

    private static boolean atWar(final Minecraft minecraft)
    {
        if (DevOverrides.war)
        {
            return true;
        }
        final IColony colony = DiplomacyKey.playerColony(minecraft);
        final DiplomacySyncPayload diplomacy = colony == null ? null : ClientDiplomacy.of(colony.getID());
        if (diplomacy == null)
        {
            return false;
        }
        for (final DiplomacySyncPayload.Entry entry : diplomacy.entries())
        {
            if (entry.etat().guerre())
            {
                return true;
            }
        }
        return false;
    }

    /**
     * A small stone keycap: dark outline with cut corners, light face, darker bottom lip, the key name in the middle.
     */
    static void keycap(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final String key)
    {
        final int height = 12;
        graphics.drawManaged(() -> {
            graphics.fill(x + 1, y, x + width - 1, y + height, 0xFF1E1E1E);
            graphics.fill(x, y + 1, x + width, y + height - 1, 0xFF1E1E1E);
            graphics.fill(x + 1, y + 1, x + width - 1, y + height - 3, 0xFFD6D6D6);
            graphics.fill(x + 1, y + height - 3, x + width - 1, y + height - 1, 0xFF8C8C8C);
            graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0xFFF4F4F4);
        });
        graphics.drawString(font, key, x + (width - font.width(key) + 1) / 2, y + 2, 0xFF2A2A2A, false);
    }

    /**
     * A plate with pixel-rounded corners (radius 2), a dark outline and a light top edge. Its eight rectangles leave in one draw:
     * each on its own, the plates of the HUD and of a screen took up to a tenth of the frame.
     */
    public static void roundedPlate(final GuiGraphics graphics, final int left, final int top, final int right, final int bottom, final int fill, final int edge, final int light)
    {
        graphics.drawManaged(() -> {
            graphics.fill(left + 2, top, right - 2, top + 1, edge);
            graphics.fill(left + 1, top + 1, right - 1, top + 2, edge);
            graphics.fill(left, top + 2, right, bottom - 2, edge);
            graphics.fill(left + 1, bottom - 2, right - 1, bottom - 1, edge);
            graphics.fill(left + 2, bottom - 1, right - 2, bottom, edge);

            graphics.fill(left + 2, top + 1, right - 2, top + 2, light);
            graphics.fill(left + 1, top + 2, right - 1, bottom - 2, fill);
            graphics.fill(left + 2, bottom - 2, right - 2, bottom - 1, fill);
        });
    }
}
