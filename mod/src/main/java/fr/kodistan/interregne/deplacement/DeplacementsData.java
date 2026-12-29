package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Les déplacements déjà faits, numérotés, pour les joueurs qui n'étaient pas là : déconnectés, ou dans une autre dimension
 * (arène, donjon, cité). Chaque joueur porte le numéro du dernier déplacement vu, par dimension, une fois pour l'endroit où il
 * est et une fois pour son lit : le lit d'un joueur parti dans un donjon ne revient qu'à sa sortie.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DeplacementsData extends SavedData
{
    private static final String NOM = "interregne_deplacements";
    private static final String JOUEUR = "interregne_deplacements";
    private static final String DEFAUT = "defaut";
    private static final String POSITIONS = "positions";
    private static final String LITS = "lits";

    /** @param comblees trous de mine ou de carrière quittés : qui s'y trouvait est sous terre */
    private record Fait(int numero, ResourceKey<Level> dimension, Transformation transformation, List<BoundingBox> comblees)
    {
    }

    private int numero;
    private final List<Fait> faits = new ArrayList<>();

    public static DeplacementsData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(DeplacementsData::new, DeplacementsData::load), NOM);
    }

    public int numero()
    {
        return numero;
    }

    /** Le numéro du déplacement en cours, à écrire dans la copie de secours. */
    public int prochain()
    {
        return numero + 1;
    }

    /**
     * Note un déplacement et règle le lit des joueurs connectés. Leur position l'est par {@link Occupants#placer}.
     */
    public void enregistrer(final ServerLevel level, final Transformation t, final SousSol sousSol)
    {
        // Le numéro d'un déplacement annulé est repris par celui-ci
        effacerNote(level.getServer());
        numero++;
        faits.add(new Fait(numero, level.dimension(), t, List.copyOf(sousSol.anciennes())));
        setDirty();
        for (final ServerPlayer joueur : level.getServer().getPlayerList().getPlayers())
        {
            final CompoundTag vus = vus(joueur);
            if (joueur.level() == level)
            {
                vu(vus, POSITIONS, level.dimension(), numero);
            }
            final BlockPos lit = joueur.getRespawnPosition();
            if (lit == null || joueur.getRespawnDimension() == level.dimension())
            {
                deplacerLit(joueur, t);
                vu(vus, LITS, level.dimension(), numero);
            }
        }
    }

    private static void deplacerLit(final ServerPlayer joueur, final Transformation t)
    {
        final BlockPos lit = joueur.getRespawnPosition();
        if (lit != null && t.contient(lit))
        {
            joueur.setRespawnPosition(joueur.getRespawnDimension(), t.deplacer(lit), t.tourner(joueur.getRespawnAngle()), joueur.isRespawnForced(), false);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rattraper

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer joueur)
        {
            get(joueur.server).rattraper(joueur);
        }
    }

    /** Après la sortie d'un donjon, qui rend son lit au joueur par le même événement. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer joueur)
        {
            get(joueur.server).rattraper(joueur);
        }
    }

    /** Il réapparaît à une place d'aujourd'hui, pas à celle qu'il avait quittée. */
    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer joueur)
        {
            final DeplacementsData data = get(joueur.server);
            vu(data.vus(joueur), POSITIONS, joueur.level().dimension(), data.numero);
        }
    }

    /** Amène le joueur et son lit à l'état d'aujourd'hui. */
    void rattraper(final ServerPlayer joueur)
    {
        final CompoundTag vus = vus(joueur);
        final ResourceKey<Level> ici = joueur.level().dimension();
        final ResourceKey<Level> chezLui = joueur.getRespawnDimension();
        final int positionVue = vue(vus, POSITIONS, ici);
        final int litVu = vue(vus, LITS, chezLui);
        if (positionVue > numero || litVu > numero)
        {
            annuler(joueur, vus);
        }

        Vec3 position = joueur.position();
        float angle = joueur.getYRot();
        final List<BoundingBox> interdites = new ArrayList<>();
        boolean dehors = false;
        boolean touche = false;
        for (final Fait fait : faits)
        {
            if (fait.dimension() == ici && fait.numero() > positionVue)
            {
                final Transformation t = fait.transformation();
                final BlockPos pied = BlockPos.containing(position);
                if (fait.comblees().stream().anyMatch(b -> b.isInside(pied)))
                {
                    position = Vec3.atBottomCenterOf(t.nouvelleAncre());
                    dehors = true;
                    touche = true;
                }
                else if (t.contient(position))
                {
                    position = t.deplacer(position);
                    angle = t.tourner(angle);
                    dehors = false;
                    touche = true;
                }
                else if (t.empriseArrivee().isInside(pied))
                {
                    dehors = true;
                    touche = true;
                }
                interdites.add(t.empriseArrivee());
            }
            if (fait.dimension() == chezLui && fait.numero() > litVu)
            {
                deplacerLit(joueur, fait.transformation());
            }
        }
        if (!interdites.isEmpty())
        {
            poser(joueur, position, angle, touche, dehors, interdites);
        }
        vu(vus, POSITIONS, ici, numero);
        vu(vus, LITS, chezLui, numero);
    }

    private static void poser(final ServerPlayer joueur, final Vec3 position, final float angle, final boolean touche, final boolean dehors,
      final List<BoundingBox> interdites)
    {
        final ServerLevel level = joueur.serverLevel();
        if (joueur.isSpectator())
        {
            return;
        }
        if (dehors || !Occupants.tient(level, joueur, position))
        {
            joueur.stopRiding();
            Occupants.degager(level, joueur, position, interdites);
        }
        else if (touche)
        {
            joueur.stopRiding();
            Occupants.aller(level, joueur, position, angle);
        }
    }

    /**
     * Le serveur s'est coupé pendant un déplacement et le monde est revenu en arrière, pas ce joueur : l'hôte d'une partie solo
     * est lu avant la restauration.
     */
    private void annuler(final ServerPlayer joueur, final CompoundTag vus)
    {
        final Path monde = joueur.server.getWorldPath(LevelResource.ROOT);
        final CopieDeSecours.Note note = CopieDeSecours.note(monde);
        if (note != null)
        {
            final Transformation retour = note.transformation().inverse();
            if (joueur.level().dimension() == note.dimension() && vue(vus, POSITIONS, note.dimension()) >= note.numero())
            {
                final boolean dedans = retour.contient(joueur.position());
                poser(joueur, dedans ? retour.deplacer(joueur.position()) : joueur.position(), dedans ? retour.tourner(joueur.getYRot()) : joueur.getYRot(),
                  dedans, false, List.of(retour.empriseArrivee()));
            }
            if (joueur.getRespawnDimension() == note.dimension() && vue(vus, LITS, note.dimension()) >= note.numero())
            {
                deplacerLit(joueur, retour);
            }
            effacerNote(joueur.server);
        }
        for (final String quoi : List.of(POSITIONS, LITS))
        {
            final CompoundTag numeros = vus.getCompound(quoi);
            for (final String dimension : numeros.getAllKeys())
            {
                numeros.putInt(dimension, Math.min(numero, numeros.getInt(dimension)));
            }
            vus.put(quoi, numeros);
        }
        vus.putInt(DEFAUT, Math.min(numero, vus.getInt(DEFAUT)));
    }

    private static void effacerNote(final MinecraftServer server)
    {
        try
        {
            CopieDeSecours.effacerNote(server.getWorldPath(LevelResource.ROOT));
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Note de déplacement annulé impossible à effacer", e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ce que porte le joueur (gardé à la mort)

    private CompoundTag vus(final ServerPlayer joueur)
    {
        final CompoundTag racine = joueur.getPersistentData();
        if (!racine.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
        {
            racine.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        final CompoundTag garde = racine.getCompound(Player.PERSISTED_NBT_TAG);
        if (!garde.contains(JOUEUR, Tag.TAG_COMPOUND))
        {
            final CompoundTag vus = new CompoundTag();
            // Déjà venu, mais avant que les numéros existent : il a tout manqué. Un nouveau n'a rien manqué
            final boolean ancien = joueur.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) > 0;
            vus.putInt(DEFAUT, ancien ? 0 : numero);
            garde.put(JOUEUR, vus);
        }
        return garde.getCompound(JOUEUR);
    }

    private static int vue(final CompoundTag vus, final String quoi, final ResourceKey<Level> dimension)
    {
        final CompoundTag numeros = vus.getCompound(quoi);
        final String cle = dimension.location().toString();
        return numeros.contains(cle) ? numeros.getInt(cle) : vus.getInt(DEFAUT);
    }

    private static void vu(final CompoundTag vus, final String quoi, final ResourceKey<Level> dimension, final int numero)
    {
        final CompoundTag numeros = vus.getCompound(quoi);
        numeros.putInt(dimension.location().toString(), numero);
        vus.put(quoi, numeros);
    }

    // ---------------------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        tag.putInt("numero", numero);
        final ListTag liste = new ListTag();
        for (final Fait fait : faits)
        {
            final CompoundTag f = new CompoundTag();
            f.putInt("numero", fait.numero());
            f.putString("dimension", fait.dimension().location().toString());
            f.put("transformation", fait.transformation().ecrire());
            f.putIntArray("comblees", fait.comblees().stream().flatMapToInt(b -> java.util.stream.IntStream.of(b.minX(), b.minY(), b.minZ(), b.maxX(),
              b.maxY(), b.maxZ())).toArray());
            liste.add(f);
        }
        tag.put("faits", liste);
        return tag;
    }

    static DeplacementsData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final DeplacementsData data = new DeplacementsData();
        data.numero = tag.getInt("numero");
        for (final Tag t : tag.getList("faits", Tag.TAG_COMPOUND))
        {
            final CompoundTag f = (CompoundTag) t;
            final List<BoundingBox> comblees = new ArrayList<>();
            final int[] b = f.getIntArray("comblees");
            for (int i = 0; i + 5 < b.length; i += 6)
            {
                comblees.add(new BoundingBox(b[i], b[i + 1], b[i + 2], b[i + 3], b[i + 4], b[i + 5]));
            }
            data.faits.add(new Fait(f.getInt("numero"), ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(f.getString("dimension"))),
              Transformation.lire(f.getCompound("transformation")), comblees));
        }
        return data;
    }
}
