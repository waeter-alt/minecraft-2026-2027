package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.cite.palais.GardesPalais;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The portal hall as it stands in the world: the gate of dungeon 4 in a city made before the hall had it, and the text
 * floating before each portal (Duncan, 2026-12-24).
 * <p>
 * Duncan's city world is locked against generation (CiteLock), so nothing here comes from the "pnj" layer: the hall is
 * found from the city's zone and its arena portal, once its chunks are loaded. The gate is drawn once, over its own bay
 * only: once its text is known ({@link CiteSpawns}), the bay is never touched again. The texts follow the state of the
 * portals and cite_portails.json (/reload included); one that was killed comes back.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PortailsEnPlace
{
    private static final String ELEMENT = "eglise_et_clocher_portails";
    private static final int PERIODE = 20;
    /** The middle of the arena's surface, in the church's frame. */
    private static final int ARENE_X = 6;
    private static final int ARENE_Z = 16;

    private static final int OR = 0xFFD25A;
    private static final int VIOLET = 0xF3E6FF;
    private static final int BLANC = 0xFFFFFF;
    private static final int GRIS = 0xC4C4C4;
    private static final int AMBRE = 0xFFB347;
    private static final int ROUGE = 0xFF7A6B;

    /** The hall of the open world, null until found; and the text last written on each display this session. */
    @Nullable
    private static Salle salle;
    private static boolean sansCite;
    private static final Map<UUID, Component> ECRITS = new HashMap<>();

    /** @param plan the world seen in plan coordinates; @param site the church's plot, in its own frame. */
    private record Salle(ServerLevel level, WorldCanvas plan, Site site)
    {
        BlockPos monde(final int x, final int h, final int z)
        {
            return plan.toWorld(site.frame().x(x, z), site.y() + h, site.frame().z(x, z));
        }
    }

    private PortailsEnPlace()
    {
    }

    public static String cle(final PortalDefs.Def def)
    {
        return "portails/texte-" + def.id();
    }

    /** Another world may open next in the same game. */
    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        oublier();
    }

    /** Forgets the hall found (tests, another world). */
    public static void oublier()
    {
        salle = null;
        sansCite = false;
        ECRITS.clear();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % PERIODE != 11 || sansCite)
        {
            return;
        }
        if (salle == null)
        {
            final CityZone zone = Empire.get(server).cityZone();
            if (zone == null || zone.walls().isEmpty())
            {
                return;
            }
            final CitePlan plan = CitePlan.load();
            final double[] fontaine = GardesPalais.fontaine(plan, zone);
            final ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(zone.dimension())));
            if (fontaine == null || level == null)
            {
                sansCite = true;
                return;
            }
            salle = chercher(level, plan, (int) Math.round(fontaine[0]), (int) Math.round(fontaine[1]));
        }
        if (salle != null)
        {
            tenir(salle);
        }
    }

    /** The church's plot in the plan, drawn through {@code canvas} (plan coordinates). */
    public static Site eglise(final CitePlan plan, final Canvas canvas)
    {
        return Site.of(plan, (x, z) -> 0, plan.elements.stream().filter(e -> e.id().equals(ELEMENT)).findFirst().orElseThrow(), canvas, Eglise.CATHEDRALE);
    }

    /**
     * Sets the hall up around this fountain, if it is there and loaded: what the server does every second.
     */
    public static boolean installer(final ServerLevel level, final int fx, final int fz)
    {
        final Salle trouvee = chercher(level, CitePlan.load(), fx, fz);
        if (trouvee != null)
        {
            tenir(trouvee);
        }
        return trouvee != null;
    }

    /** The hall, its height read from the arena's surface (a test world sits lower than the plan); null while not loaded or absent. */
    @Nullable
    private static Salle chercher(final ServerLevel level, final CitePlan plan, final int fx, final int fz)
    {
        final Site site = eglise(plan, new MemoryCanvas());
        final int x = fx + site.frame().x(ARENE_X, ARENE_Z);
        final int z = fz + site.frame().z(ARENE_X, ARENE_Z);
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return null;
        }
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++)
        {
            final BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.getBlock() instanceof PortalBlock && s.getValue(PortalBlock.PORTAIL) == PortalDefs.byId(PortalDefs.ARENA).index())
            {
                return new Salle(level, new WorldCanvas(level, fx, y - (site.y() + SalleDesPortails.FLOOR + 1), fz), site);
            }
        }
        return null;
    }

    private static void tenir(final Salle salle)
    {
        final CiteSpawns spawns = CiteSpawns.get(salle.level().getServer());
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final Place place = place(def);
            final BlockPos pos = salle.monde(place.x(), SalleDesPortails.FLOOR + 1, place.z());
            // Entities load after their chunk: a text not there before that is only late, not missing
            if (!salle.level().hasChunkAt(pos) || !salle.level().areEntitiesLoaded(ChunkPos.asLong(pos)))
            {
                continue;
            }
            final UUID id = spawns.entity(cle(def));
            if (id == null && def.dungeon())
            {
                poserPorte(salle, def);
            }
            if (id != null && salle.level().getEntity(id) instanceof Display.TextDisplay texte)
            {
                ecrire(salle, def, texte);
            }
            else if (spawns.apply(salle.level(), Marker.animal(pos.getX(), pos.getY(), pos.getZ(), "minecraft:text_display", cle(def)), pos)
                       instanceof Display.TextDisplay texte)
            {
                ecrire(salle, def, texte);
            }
        }
    }

    /** Draws a dungeon's gate over its bay when the world's hall was made without it; nothing outside the bay changes. */
    private static void poserPorte(final Salle salle, final PortalDefs.Def def)
    {
        final int jamb = SalleDesPortails.jamb(def);
        if (salle.level().getBlockState(salle.monde(20, SalleDesPortails.FLOOR + 1, jamb + 2)).getBlock() instanceof PortalBlock)
        {
            return;
        }
        final MemoryCanvas dessin = new MemoryCanvas();
        new SalleDesPortails(new Ctx(eglise(CitePlan.load(), dessin))).dungeonGate(def);
        final int[] poses = {0};
        dessin.forEach((x, y, z, s) -> {
            // Same block, other state: a post of the hall already joined to its neighbours, left as it is
            if (!salle.plan().get(x, y, z).is(s.getBlock()))
            {
                salle.plan().set(x, y, z, s);
                poses[0]++;
            }
        });
        InterregneMod.LOGGER.info("Cité : le portail {} est posé dans la salle des portails, en {} ({} blocs)", def.id(),
          salle.monde(20, SalleDesPortails.FLOOR + 1, jamb + 2).toShortString(), poses[0]);
    }

    // --- the texts -----------------------------------------------------------------------------------------------

    /**
     * Where a portal's text floats, in the church's frame. The dungeons' stand in one line along their wall: in front of the
     * lintels, high enough that from the stair each one shows above the next, low enough to pass under the hall's lanterns. The arena's is lower, under
     * the lanterns that would hide its end. Both far enough from the wall to turn toward the player without entering it.
     *
     * @param avance  how far from the middle of its cell, toward the east wall;
     * @param bas     the bottom of the text above the floor block;
     * @param largeur where a long name wraps, in pixels.
     */
    private record Place(int x, int z, double avance, double bas, float echelle, int largeur)
    {
    }

    private static Place place(final PortalDefs.Def def)
    {
        return def.dungeon() ? new Place(18, SalleDesPortails.jamb(def) + 2, -0.9, 5.7, 1.5f, 90) : new Place(9, ARENE_Z, 0.2, 5.4, 1.6f, 200);
    }

    /**
     * What a portal's text says: its name, then what decides whether to walk in — the arena open now, or why the portal
     * leads nowhere yet. An open dungeon needs no second line.
     */
    public static Component texte(final MinecraftServer server, final PortalDefs.Def def)
    {
        final MutableComponent texte = Component.literal(PortalConfig.name(def)).withStyle(Style.EMPTY.withColor(def.dungeon() ? VIOLET : OR).withBold(true));
        final ArenaDefinition arene = def.dungeon() ? null : PortalService.shownArena();
        return switch (PortalService.status(server, def))
        {
            case PortalStatePayload.ACTIVE -> arene == null ? texte : ligne(texte, arene.name(), BLANC);
            case PortalStatePayload.SOON -> ligne(texte, "Bientôt", GRIS);
            case PortalStatePayload.PREPARING -> ligne(texte, "En préparation", AMBRE);
            case PortalStatePayload.CLOSED -> ligne(texte, "Fermée", GRIS);
            default -> ligne(texte, "Indisponible", ROUGE);
        };
    }

    private static Component ligne(final MutableComponent texte, final String ligne, final int couleur)
    {
        return texte.append(Component.literal("\n" + ligne).withStyle(Style.EMPTY.withColor(couleur).withBold(false)));
    }

    private static void ecrire(final Salle salle, final PortalDefs.Def def, final Display.TextDisplay display)
    {
        final Component texte = texte(salle.level().getServer(), def);
        if (texte.equals(ECRITS.put(display.getUUID(), texte)))
        {
            return;
        }
        final Place place = place(def);
        final CompoundTag tag = new CompoundTag();
        display.saveWithoutId(tag);
        tag.putString("text", Component.Serializer.toJson(texte, salle.level().registryAccess()));
        tag.putInt("line_width", place.largeur());
        tag.putInt("background", 0xA0000000);
        tag.putBoolean("shadow", true);
        tag.putString("alignment", "center");
        tag.putString("billboard", "vertical");
        tag.putFloat("view_range", 0.75f);
        final CompoundTag lumiere = new CompoundTag();
        lumiere.putInt("sky", 15);
        lumiere.putInt("block", 15);
        tag.put("brightness", lumiere);
        final CompoundTag transformation = new CompoundTag();
        transformation.put("left_rotation", floats(0, 0, 0, 1));
        transformation.put("right_rotation", floats(0, 0, 0, 1));
        transformation.put("translation", floats(0, 0, 0));
        transformation.put("scale", floats(place.echelle(), place.echelle(), place.echelle()));
        tag.put("transformation", transformation);
        display.load(tag);
        final BlockPos sol = salle.monde(place.x(), SalleDesPortails.FLOOR, place.z());
        final Direction est = salle.site().frame().toParent(Direction.EAST);
        display.moveTo(sol.getX() + 0.5 + est.getStepX() * place.avance(), sol.getY() + place.bas(), sol.getZ() + 0.5 + est.getStepZ() * place.avance(), 0, 0);
    }

    private static ListTag floats(final float... values)
    {
        final ListTag list = new ListTag();
        for (final float v : values)
        {
            list.add(FloatTag.valueOf(v));
        }
        return list;
    }
}
