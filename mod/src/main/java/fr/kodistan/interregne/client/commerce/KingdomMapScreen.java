package fr.kodistan.interregne.client.commerce;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.render.worldevent.HighlightManager;
import com.minecolonies.core.client.render.worldevent.highlightmanager.CitizenRenderData;
import com.minecolonies.core.colony.buildings.views.LivingBuildingView;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.carte.Pinceau;
import fr.kodistan.interregne.client.carte.Relief;
import fr.kodistan.interregne.client.carte.Traces;
import fr.kodistan.interregne.client.ecurie.ExpositionClient;
import fr.kodistan.interregne.client.hut.CitizenBits;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.client.hut.HubBuildingsPage;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.Malus;
import fr.kodistan.interregne.commerce.MapRequestPayload;
import fr.kodistan.interregne.commerce.MapStatePayload;
import fr.kodistan.interregne.commerce.MapTracesPayload;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The kingdom map, the only map of the game: the terrain in relief ({@link Relief}), and over it the towns and their borders,
 * the imperial city and its Entrepôts, the trade roads and the caravans walking them right now, the same for every player;
 * from close, the buildings and the people of one's own town. Drag to move, wheel to zoom. The server refreshes it once a
 * second while it is open.
 */
public final class KingdomMapScreen extends ParchmentScreen
{
    private static final int[] COLONY_COLORS = {0xFFA32D2D, 0xFF3A7BD5, 0xFF3B6D11, 0xFF9B4DCA, 0xFFC08A1E, 0xFF1F8A8A, 0xFF8A4B2A, 0xFF5C5C5C};
    private static final int[] SCALE_BARS = {50, 100, 250, 500, 1000, 2500, 5000, 10000, 25000};
    private static final double MIN_SCALE = 0.01;
    private static final double MAX_SCALE = 6.0;
    /** A town filling the map, opened from its town hall. */
    private static final double TOWN_SCALE = 1.5;
    /** From this close on, the buildings of one's town show, then its people. */
    private static final double SCALE_BATIMENTS = 0.9;
    private static final double SCALE_HABITANTS = 1.4;
    private static final int STRIP = 16;
    /** The least a first view spans, in blocks: one town alone is framed with its surroundings, not as a full-screen square. */
    private static final int MIN_SPAN = 400;

    private static final int PLAQUE = 0xE61C120A;
    private static final int CONTOUR = 0xFF2B1A0C;
    private static final int OR_ROUTE = 0xFFE8B850;
    private static final int OR_CARAVANE = 0xFFF2B430;
    private static final int TEXTE_CARAVANE = 0xFFFFE08A;
    private static final int TEXTE_CITE = 0xFFFFB9A5;
    private static final ResourceLocation ECURIE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/carte/ecurie.png");

    private MapStatePayload data;
    /** Null while live: {@link Traces} holds the server's. */
    @Nullable
    private MapTracesPayload tracesFactices;
    /** Where each caravan stood before the last answer, to walk it from there. */
    private final Map<Long, double[]> avant = new HashMap<>();
    private long recu;
    /** False for the UiShot preview: its fake data must not be replaced by the real server's answer. */
    private boolean live = true;
    private boolean fitted;
    private boolean dragging;
    private int ticks;

    private double centerX;
    private double centerY = 64;
    private double centerZ;
    /** Pixels per block. */
    private double scale = 0.2;
    private Relief.Vue vue = Relief.Vue.aPlat(scale);
    private boolean enRelief;

    private int mapX;
    private int mapY;
    private int mapW;
    private int mapH;

    /** What the mouse is over, the last thing drawn there winning. */
    @Nullable
    private List<Component> survol;
    @Nullable
    private ICitizenDataView habitantSurvole;
    private int sourisX;
    private int sourisY;

    /** The whole kingdom. */
    public KingdomMapScreen(@Nullable final Screen parent)
    {
        super(Component.literal("Carte du royaume"), parent);
        this.data = new MapStatePayload(List.of(), List.of(), List.of());
        request();
    }

    /** The same map, opened on a town. */
    public KingdomMapScreen(@Nullable final Screen parent, final BlockPos ville)
    {
        this(parent);
        centerX = ville.getX();
        centerY = ville.getY();
        centerZ = ville.getZ();
        scale = TOWN_SCALE;
        fitted = true;
    }

    /**
     * Shows fake colonies, roads and caravans that are never refreshed (UiShot).
     */
    public static KingdomMapScreen preview(final MapStatePayload data, final MapTracesPayload traces)
    {
        final KingdomMapScreen screen = new KingdomMapScreen(null);
        screen.data = data;
        screen.tracesFactices = traces;
        screen.live = false;
        return screen;
    }

    /**
     * The server's answer: shown when the map is open.
     */
    public static void receive(final MapStatePayload payload)
    {
        if (Minecraft.getInstance().screen instanceof KingdomMapScreen screen && screen.live)
        {
            final Map<Long, double[]> ici = new HashMap<>();
            screen.data.caravans().forEach(caravan -> ici.put(caravan.id(), screen.position(caravan)));
            screen.avant.clear();
            screen.avant.putAll(ici);
            screen.recu = System.nanoTime();
            screen.data = payload;
        }
    }

    private List<MapTracesPayload.Trace> traces()
    {
        return tracesFactices == null ? Traces.courant().traces() : tracesFactices.traces();
    }

    private void request()
    {
        if (live && Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new MapRequestPayload(Traces.courant().version()));
        }
    }

    @Override
    public void tick()
    {
        if (live && ++ticks % 20 == 0)
        {
            request();
        }
    }

    @Override
    public void removed()
    {
        super.removed();
        Relief.fermer();
    }

    /** As the parchment of a map: nothing is paid here. */
    @Override
    protected boolean showWallet()
    {
        return false;
    }

    @Override
    protected void init()
    {
        super.init();
        if (live && MapKey.townHallLevel(Minecraft.getInstance()) >= BuildingUnlocks.MAPS_LEVEL)
        {
            ClientTutorial.ouvrir(Parcours.CARTE);
        }
        mapX = x0 + 6;
        mapY = y0 + HEADER + 4;
        mapW = w - 12;
        mapH = h - HEADER - 4 - STRIP - 4;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (MapKey.MAPPING.matches(keyCode, scanCode))
        {
            onClose();
            return true;
        }
        if (keyCode == 268)
        {
            fitted = false;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------ view

    private double sx(final double worldX)
    {
        return mapX + mapW / 2.0 + (worldX - centerX) * vue.echelle();
    }

    private double sy(final double worldY, final double worldZ)
    {
        return mapY + mapH / 2.0 + (worldZ - centerZ) * vue.sud() + (worldY - centerY) * vue.dessus();
    }

    /**
     * Frames everything there is to see.
     */
    private void fit()
    {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        double sommeY = 0;
        int n = 0;
        for (final MapStatePayload.Colony colony : data.colonies())
        {
            minX = Math.min(minX, colony.x());
            maxX = Math.max(maxX, colony.x());
            minZ = Math.min(minZ, colony.z());
            maxZ = Math.max(maxZ, colony.z());
            sommeY += colony.y();
            n++;
        }
        for (final MapStatePayload.Place place : data.places())
        {
            minX = Math.min(minX, place.minX());
            maxX = Math.max(maxX, place.maxX());
            minZ = Math.min(minZ, place.minZ());
            maxZ = Math.max(maxZ, place.maxZ());
            sommeY += place.y();
            n++;
        }
        for (final MapStatePayload.Caravan caravan : data.caravans())
        {
            minX = Math.min(minX, caravan.x());
            maxX = Math.max(maxX, caravan.x());
            minZ = Math.min(minZ, caravan.z());
            maxZ = Math.max(maxZ, caravan.z());
        }
        centerX = (minX + maxX) / 2;
        centerY = n == 0 ? 64 : sommeY / n;
        centerZ = (minZ + maxZ) / 2;
        final double spanX = Math.max(MIN_SPAN, (maxX - minX) * 1.35);
        final double spanZ = Math.max(MIN_SPAN, (maxZ - minZ) * 1.35);
        scale = Math.clamp(Math.min(mapW / spanX, mapH / spanZ), MIN_SCALE, MAX_SCALE);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (!Ui.inside(mouseX, mouseY, mapX, mapY, mapW, mapH))
        {
            return false;
        }
        final double dx = mouseX - mapX - mapW / 2.0;
        final double dy = mouseY - mapY - mapH / 2.0;
        final double next = Math.clamp(scale * Math.pow(1.25, scrollY), MIN_SCALE, MAX_SCALE);
        // The block under the cursor stays under the cursor
        final double pente = vue.sud() / vue.echelle();
        centerX += dx / scale - dx / next;
        centerZ += (dy / scale - dy / next) / pente;
        scale = next;
        fitted = true;
        return true;
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        if (habitantSurvole != null)
        {
            HighlightManager.addHighlight("interregne_carte", "", new CitizenRenderData(habitantSurvole.getId(), Duration.ofSeconds(30)));
            Minecraft.getInstance().setScreen(null);
            return true;
        }
        dragging = Ui.inside(mouseX, mouseY, mapX, mapY, mapW, mapH);
        return dragging;
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (dragging && button == 0)
        {
            centerX -= dragX / vue.echelle();
            centerZ -= dragY / vue.sud();
            fitted = true;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // ------------------------------------------------------------------ drawing

    private static int colonyColor(final int id)
    {
        return COLONY_COLORS[Math.floorMod(id, COLONY_COLORS.length)];
    }

    /** The town's colour, light enough to be read on a dark plate and to stand out on grass. */
    private static int clair(final int color)
    {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8)
        {
            final int c = color >> shift & 0xFF;
            out = out << 8 | c + (255 - c) * 2 / 5;
        }
        return out;
    }

    /** Plates already placed this frame: one that would land on another is left out. */
    private final List<int[]> placed = new ArrayList<>();

    /**
     * A dark plate with this text, its middle at x, at the first of these heights where it hides no other one.
     *
     * @return whether it was drawn
     */
    private boolean plaque(final GuiGraphics graphics, final String text, final int milieu, final int color, @Nullable final List<Component> aide, final int... hauts)
    {
        final int width = font.width(text) + 6;
        if (width > mapW - 4)
        {
            return false;
        }
        final int left = Math.clamp(milieu - width / 2, mapX + 2, mapX + mapW - 2 - width);
        for (final int haut : hauts)
        {
            final int top = Math.clamp(haut, mapY + 2, mapY + mapH - 14);
            final int[] rect = {left, top, left + width, top + 12};
            if (placed.stream().noneMatch(o -> rect[0] < o[2] && rect[2] > o[0] && rect[1] < o[3] && rect[3] > o[1]))
            {
                placed.add(rect);
                graphics.fill(rect[0], rect[1], rect[2], rect[3], PLAQUE);
                graphics.drawString(font, text, left + 3, top + 2, color, false);
                survoler(rect[0], rect[1], width, 12, aide);
                return true;
            }
        }
        return false;
    }

    private boolean survoler(final double x, final double y, final double width, final double height, @Nullable final List<Component> aide)
    {
        final boolean dessus = aide != null && sourisX >= x && sourisX < x + width && sourisY >= y && sourisY < y + height
          && Ui.inside(sourisX, sourisY, mapX, mapY, mapW, mapH);
        if (dessus)
        {
            survol = aide;
            habitantSurvole = null;
        }
        return dessus;
    }

    private boolean visible(final double x, final double y, final int marge)
    {
        return x >= mapX - marge && x <= mapX + mapW + marge && y >= mapY - marge && y <= mapY + mapH + marge;
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        if (!fitted && !empty())
        {
            fit();
            fitted = true;
        }
        placed.clear();
        // The scale's corner: no name goes under it
        placed.add(new int[] {mapX, mapY + mapH - 16, mapX + 110, mapY + mapH});
        survol = null;
        habitantSurvole = null;
        sourisX = mouseX;
        sourisY = mouseY;
        graphics.fill(mapX - 1, mapY - 1, mapX + mapW + 1, mapY + mapH + 1, Palette.EDGE);
        final Relief.Vue relief = Relief.dessiner(graphics, mapX, mapY, mapW, mapH, centerX, centerY, centerZ, scale);
        enRelief = relief != null;
        vue = enRelief ? relief : Relief.Vue.aPlat(scale);
        scale = vue.echelle();
        if (!enRelief)
        {
            graphics.fill(mapX, mapY, mapX + mapW, mapY + mapH, Palette.PAPER_DARK);
        }
        graphics.enableScissor(mapX, mapY, mapX + mapW, mapY + mapH);
        if (!enRelief)
        {
            drawGrid(graphics);
        }
        final double[] joueur = joueur();
        if (joueur != null)
        {
            placed.add(new int[] {(int) joueur[0] - 7, (int) joueur[1] - 9, (int) joueur[0] + 8, (int) joueur[1] + 9});
        }
        drawTraces(graphics);
        drawPlaces(graphics);
        drawMaVille(graphics);
        drawColonies(graphics);
        drawCaravans(graphics);
        if (joueur != null)
        {
            final double angle = Math.toRadians(Minecraft.getInstance().player.getYRot() + 180);
            Pinceau.fleche(graphics, joueur[0], joueur[1], 9.5, angle, CONTOUR);
            Pinceau.fleche(graphics, joueur[0], joueur[1], 7, angle, Palette.WHITE);
        }
        graphics.disableScissor();
        drawScaleBar(graphics);
        drawStrip(graphics);
        if (empty() && !enRelief)
        {
            final String none = "Aucune ville connue pour l'instant.";
            graphics.drawString(font, none, mapX + (mapW - font.width(none)) / 2, mapY + mapH / 2 - 4, Palette.MUTED, false);
        }
        if (survol != null)
        {
            graphics.renderComponentTooltip(font, survol, mouseX, mouseY);
        }
    }

    private boolean empty()
    {
        return data.colonies().isEmpty() && data.places().isEmpty() && data.caravans().isEmpty();
    }

    private void drawGrid(final GuiGraphics graphics)
    {
        // A faint line every 100 blocks once it is far enough apart to read as a grid
        final int step = scale * 100 >= 18 ? 100 : scale * 500 >= 18 ? 500 : scale * 1000 >= 18 ? 1000 : 0;
        if (step == 0)
        {
            return;
        }
        final double left = centerX - mapW / 2.0 / scale;
        final double right = centerX + mapW / 2.0 / scale;
        final double top = centerZ - mapH / 2.0 / scale;
        final double bottom = centerZ + mapH / 2.0 / scale;
        for (long gx = (long) Math.floor(left / step) * step; gx <= right; gx += step)
        {
            final int px = (int) Math.round(sx(gx));
            graphics.fill(px, mapY, px + 1, mapY + mapH, 0x22B9976A);
        }
        for (long gz = (long) Math.floor(top / step) * step; gz <= bottom; gz += step)
        {
            final int py = (int) Math.round(sy(centerY, gz));
            graphics.fill(mapX, py, mapX + mapW, py + 1, 0x22B9976A);
        }
    }

    /** Borders and walls first, the roads over them. */
    private void drawTraces(final GuiGraphics graphics)
    {
        for (final MapTracesPayload.Trace trace : traces())
        {
            if (trace.genre() == MapTracesPayload.FRONTIERE)
            {
                trait(graphics, trace, 1.5, clair(colonyColor(trace.ville())));
            }
            else if (trace.genre() == MapTracesPayload.CITE)
            {
                trait(graphics, trace, 1.5, TEXTE_CITE);
            }
        }
        final double route = scale >= 0.4 ? 2.5 : 1.5;
        for (final MapTracesPayload.Trace trace : traces())
        {
            if (trace.genre() == MapTracesPayload.ROUTE)
            {
                trait(graphics, trace, route, OR_ROUTE);
            }
        }
    }

    private void trait(final GuiGraphics graphics, final MapTracesPayload.Trace trace, final double largeur, final int couleur)
    {
        final double[] points = new double[trace.points().length * 2];
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        // A road's points are the corners of its middle cells, a border's lie between two blocks already
        final double demi = trace.genre() == MapTracesPayload.ROUTE ? 0.5 : 0;
        for (int i = 0; i < trace.points().length; i++)
        {
            final int[] p = trace.points()[i];
            final double x = sx(p[0] + demi);
            final double y = sy(p[1], p[2] + demi);
            points[2 * i] = x;
            points[2 * i + 1] = y;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        if (maxX < mapX || minX > mapX + mapW || maxY < mapY || minY > mapY + mapH)
        {
            return;
        }
        Pinceau.ligne(graphics, points, largeur + 1.5, CONTOUR);
        Pinceau.ligne(graphics, points, largeur, couleur);
    }

    /** The highest and lowest points on screen of these lines, null when there is none. */
    @Nullable
    private double[] etendue(final int genre, final int ville)
    {
        double[] etendue = null;
        for (final MapTracesPayload.Trace trace : traces())
        {
            if (trace.genre() != genre || trace.ville() != ville)
            {
                continue;
            }
            for (final int[] p : trace.points())
            {
                final double x = sx(p[0]);
                final double y = sy(p[1], p[2]);
                etendue = etendue == null ? new double[] {x, y, x, y}
                            : new double[] {Math.min(etendue[0], x), Math.min(etendue[1], y), Math.max(etendue[2], x), Math.max(etendue[3], y)};
            }
        }
        return etendue;
    }

    /**
     * The imperial city by its name, its Entrepôts as gold markers.
     */
    private void drawPlaces(final GuiGraphics graphics)
    {
        for (final MapStatePayload.Place place : data.places())
        {
            final double x = sx(place.x());
            final double y = sy(place.y(), place.z());
            final String ou = place.name() + " (" + place.x() + ", " + place.z() + ")";
            if (place.kind() == MapStatePayload.CITE)
            {
                double[] murs = etendue(MapTracesPayload.CITE, 0);
                if (murs == null)
                {
                    murs = new double[] {sx(place.minX()), sy(place.y(), place.minZ()), sx(place.maxX()), sy(place.y(), place.maxZ())};
                }
                if (murs[2] >= mapX && murs[0] <= mapX + mapW && murs[3] >= mapY && murs[1] <= mapY + mapH)
                {
                    if (murs[2] - murs[0] < 10)
                    {
                        repere(graphics, x, y, 4, CONTOUR, Palette.RED);
                    }
                    plaque(graphics, place.name(), (int) x, TEXTE_CITE, List.of(Component.literal(ou)), (int) murs[3] + 5, (int) murs[1] - 14);
                }
            }
            else if (visible(x, y, 6))
            {
                repere(graphics, x, y, 3, CONTOUR, OR_CARAVANE);
                survoler(x - 5, y - 5, 11, 11, List.of(Component.literal(ou), Component.literal("Les caravanes vers l'Empire y livrent")));
            }
        }
    }

    /** A square of this half size with its edge. */
    private static void repere(final GuiGraphics graphics, final double x, final double y, final int demi, final int bord, final int fond)
    {
        final int px = (int) Math.round(x);
        final int py = (int) Math.round(y);
        graphics.fill(px - demi, py - demi, px + demi + 1, py + demi + 1, bord);
        graphics.fill(px - demi + 1, py - demi + 1, px + demi, py + demi, fond);
    }

    private void drawColonies(final GuiGraphics graphics)
    {
        for (final MapStatePayload.Colony colony : data.colonies())
        {
            final double x = sx(colony.x());
            final double y = sy(colony.y(), colony.z());
            double[] terres = etendue(MapTracesPayload.FRONTIERE, colony.id());
            if (terres == null || terres[2] - terres[0] < 12)
            {
                // Too small to be seen by its border
                if (visible(x, y, 8))
                {
                    repere(graphics, x, y, 4, CONTOUR, clair(colonyColor(colony.id())));
                }
                terres = new double[] {x - 5, y - 5, x + 5, y + 5};
            }
            if (terres[2] < mapX || terres[0] > mapX + mapW || terres[3] < mapY || terres[1] > mapY + mapH)
            {
                continue;
            }
            final List<Component> aide = List.of(Component.literal(colony.name() + " (" + colony.x() + ", " + colony.z() + ")"),
              Component.literal(colony.habitants() + (colony.habitants() > 1 ? " habitants" : " habitant")));
            plaque(graphics, Ui.fit(font, colony.name(), 110), (int) ((terres[0] + terres[2]) / 2), clair(clair(colonyColor(colony.id()))), aide, (int) terres[1] - 13,
              (int) terres[3] + 2);
        }
    }

    /**
     * From close, what is in one's own town: its buildings, its people, its stable (which shows from any distance).
     */
    private void drawMaVille(final GuiGraphics graphics)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final BlockPos ecurie = drawEcurie(graphics);
        if (!live || scale < SCALE_BATIMENTS || minecraft.level == null || minecraft.level.dimension() != Level.OVERWORLD
              || !(DiplomacyKey.playerColony(minecraft) instanceof IColonyView ville))
        {
            return;
        }
        for (final IBuildingView building : ville.getBuildings())
        {
            final BlockPos pos = building.getPosition();
            final double x = sx(pos.getX() + 0.5);
            final double y = sy(pos.getY(), pos.getZ() + 0.5);
            if (pos.equals(ecurie) || !visible(x, y, 8))
            {
                continue;
            }
            final float taille = (float) Math.clamp(scale * 0.45, 0.6, 1.0);
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(taille, taille, 1);
            graphics.renderItem(new ItemStack(building.getBuildingType().getBuildingBlock()), -8, -8);
            graphics.pose().popPose();
            if (survoler(x - 8 * taille, y - 8 * taille, 16 * taille, 16 * taille, List.of()))
            {
                survol = fiche(ville, building);
            }
        }
        if (scale < SCALE_HABITANTS)
        {
            return;
        }
        for (final ICitizenDataView habitant : ville.getCitizens().values())
        {
            final Entity entity = minecraft.level.getEntity(habitant.getEntityId());
            if (!(entity instanceof EntityCitizen))
            {
                continue;
            }
            final double x = sx(entity.getX());
            final double y = sy(entity.getY(), entity.getZ());
            if (!visible(x, y, 3))
            {
                continue;
            }
            final boolean faim = Malus.hungry(habitant.getSaturation());
            repere(graphics, x, y, 2, CONTOUR, habitant.isSick() ? 0xFFE04A3A : faim ? OR_CARAVANE : Palette.PAPER_LIGHT);
            if (survoler(x - 3, y - 3, 7, 7, List.of()))
            {
                final List<Component> aide = new ArrayList<>();
                aide.add(Component.literal(habitant.getName()));
                if (!habitant.getJob().isEmpty())
                {
                    aide.add(Component.literal(CitizenBits.jobName(habitant.getJob(), habitant.isFemale())));
                }
                if (habitant.isSick() || faim)
                {
                    aide.add(Component.literal(habitant.isSick() ? "Malade" : "Affamé"));
                }
                aide.add(Component.literal("Clic : le repérer en ville"));
                survol = aide;
                habitantSurvole = habitant;
            }
        }
    }

    private static List<Component> fiche(final IColonyView ville, final IBuildingView building)
    {
        final List<Component> aide = new ArrayList<>();
        aide.add(Component.literal(HubBuildingsPage.nameOf(building)));
        aide.add(Component.literal(building.getBuildingLevel() == 0 ? "En chantier" : "Niveau " + building.getBuildingLevel()));
        for (final int id : building instanceof LivingBuildingView home ? home.getResidents() : building.getAllAssignedCitizens())
        {
            final ICitizenDataView habitant = ville.getCitizen(id);
            if (habitant != null)
            {
                aide.add(Component.literal(habitant.getName()));
            }
        }
        return aide;
    }

    /** The stable of the player's town; returns where its hut is. */
    @Nullable
    private BlockPos drawEcurie(final GuiGraphics graphics)
    {
        final EcurieExpositionPayload ecurie = ExpositionClient.ecurie();
        if (!live || ecurie == null || ecurie.dimension() != Level.OVERWORLD)
        {
            return null;
        }
        final int x = (int) Math.round(sx(ecurie.hutte().getX() + 0.5));
        final int y = (int) Math.round(sy(ecurie.hutte().getY(), ecurie.hutte().getZ() + 0.5));
        if (visible(x, y, 8))
        {
            graphics.blit(ECURIE, x - 8, y - 8, 0, 0, 16, 16, 16, 16);
            survoler(x - 8, y - 8, 16, 16, List.of(Component.translatable("interregne.ecurie.carte.survol", ecurie.niveau())));
        }
        return ecurie.hutte();
    }

    /** {x, y, z}: a caravan walks from where the last answer left it to where this one puts it, for the second until the next. */
    private double[] position(final MapStatePayload.Caravan caravan)
    {
        final double[] de = avant.get(caravan.id());
        final double t = Math.clamp((System.nanoTime() - recu) / 1.0e9, 0, 1);
        return de == null ? new double[] {caravan.x(), caravan.y(), caravan.z()}
                 : new double[] {de[0] + (caravan.x() - de[0]) * t, de[1] + (caravan.y() - de[1]) * t, de[2] + (caravan.z() - de[2]) * t};
    }

    private void drawCaravans(final GuiGraphics graphics)
    {
        for (final MapStatePayload.Caravan caravan : data.caravans())
        {
            final double[] ou = position(caravan);
            final double x = sx(ou[0]);
            final double y = sy(ou[1], ou[2]);
            if (!visible(x, y, 8))
            {
                continue;
            }
            final double yaw = Math.toRadians(caravan.yaw());
            // Facing +Z (yaw 0) points down the map, -X (yaw 90) points left
            final double dx = -Math.sin(yaw);
            final double dy = Math.cos(yaw);
            Pinceau.fleche(graphics, x + dx * 9, y + dy * 9, 3.5, Math.atan2(dx, -dy), CONTOUR);
            repere(graphics, x, y, 5, CONTOUR, CONTOUR);
            repere(graphics, x, y, 4, caravan.fighting() ? Palette.RED : OR_CARAVANE, OR_CARAVANE);
            final List<Component> aide = new ArrayList<>();
            aide.add(Component.literal(caravan.label()));
            aide.add(Component.literal(caravan.percent() + " % du trajet"));
            if (caravan.escort() > 0)
            {
                aide.add(Component.literal("Escorte de palier " + caravan.escort() + (caravan.fighting() ? " : au combat" : "")));
            }
            survoler(x - 6, y - 6, 13, 13, aide);
            // On the map only what it carries; the full contract is in the tooltip
            final int colon = caravan.label().lastIndexOf(" : ");
            final String charge = colon < 0 ? caravan.label() : caravan.label().substring(colon + 3);
            final int cote = 9 + (font.width(charge) + 6) / 2;
            if (!plaque(graphics, charge, (int) x + cote, TEXTE_CARAVANE, aide, (int) y - 6))
            {
                plaque(graphics, charge, (int) x - cote, TEXTE_CARAVANE, aide, (int) y - 6, (int) y + 8, (int) y - 20);
            }
        }
    }

    /** Where the player is on the map: {x, y}, null when not on it. */
    @Nullable
    private double[] joueur()
    {
        final LocalPlayer joueur = Minecraft.getInstance().player;
        if (!live || joueur == null || joueur.level().dimension() != Level.OVERWORLD)
        {
            return null;
        }
        final double x = sx(joueur.getX());
        final double y = sy(joueur.getY(), joueur.getZ());
        return visible(x, y, 10) ? new double[] {x, y} : null;
    }

    private void drawScaleBar(final GuiGraphics graphics)
    {
        int blocks = SCALE_BARS[SCALE_BARS.length - 1];
        for (final int candidate : SCALE_BARS)
        {
            if (candidate * scale >= 40)
            {
                blocks = candidate;
                break;
            }
        }
        final int length = (int) Math.round(blocks * scale);
        final String text = blocks + " blocs";
        final int x = mapX + 6;
        final int y = mapY + mapH - 8;
        if (length < mapW / 2 - 20)
        {
            graphics.fill(x - 3, y - 6, x + length + font.width(text) + 7, y + 6, PLAQUE);
            graphics.fill(x, y, x + length, y + 1, Palette.PAPER_LIGHT);
            graphics.fill(x, y - 2, x + 1, y + 3, Palette.PAPER_LIGHT);
            graphics.fill(x + length - 1, y - 2, x + length, y + 3, Palette.PAPER_LIGHT);
            graphics.drawString(font, text, x + length + 4, y - 4, Palette.PAPER_LIGHT, false);
        }
    }

    private void drawStrip(final GuiGraphics graphics)
    {
        final int y = mapY + mapH + 5;
        final int villes = data.colonies().size();
        final int caravanes = data.caravans().size();
        final String compte = villes == 0 ? "" : villes + (villes > 1 ? " villes" : " ville")
          + (caravanes == 0 ? "" : " · " + caravanes + (caravanes > 1 ? " caravanes en route" : " caravane en route"));
        graphics.drawString(font, compte, mapX + 1, y, Palette.INK, false);
        final String hint = "Molette : zoom · Glisser : déplacer";
        if (font.width(hint) <= mapW - 14 - font.width(compte))
        {
            graphics.drawString(font, hint, mapX + mapW - 2 - font.width(hint), y, Palette.MUTED, false);
        }
    }
}
