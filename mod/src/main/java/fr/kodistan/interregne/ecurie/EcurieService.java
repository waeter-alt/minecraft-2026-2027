package fr.kodistan.interregne.ecurie;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * The imperial stables' three vendors: the horse dealer sells the horses, the stable-master keeps the boxes outside the door,
 * the saddler sells what a horse wears and eats.
 */
public final class EcurieService
{
    private EcurieService()
    {
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Enregistrement
    {
        private Enregistrement()
        {
        }

        @SubscribeEvent
        public static void onCommonSetup(final FMLCommonSetupEvent event)
        {
            event.enqueueWork(() -> {
                ShopBehaviour.register(Ecuries.MARCHAND, fenetre(EcurieStatePayload.Ecran.ACHAT));
                ShopBehaviour.register(Ecuries.PALEFRENIER, fenetre(EcurieStatePayload.Ecran.BOX));
                ShopBehaviour.register(SudShops.STABLE, new Sellier());
            });
        }
    }

    private static ShopBehaviour fenetre(final EcurieStatePayload.Ecran ecran)
    {
        return new Gardien(ecran);
    }

    private record Gardien(EcurieStatePayload.Ecran ecran) implements ShopBehaviour
    {
        @Override
        public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
        {
            if (ecran == EcurieStatePayload.Ecran.ACHAT)
            {
                PremierCheval.parle(player);
            }
            envoyer(player, ecran, vendor.getId(), null, null);
            return true;
        }
    }

    /** His catalogue, each article with what it does for a horse. */
    private static final class Sellier implements ShopBehaviour
    {
        private static final Map<String, String> UTILITE = Map.of(
          "horse_hooves_gear", "Chutes deux fois moins graves, et marche sur la poudreuse.",
          "horse_medkit_gear", "Soigne ton cheval sous la moitié de sa vie. Sert une fois.",
          "horse_stabilizer_gear", "Ton cheval plane au lieu de tomber : 2 min de vol.",
          "canister", "Rend 80 % de son vol au harnais, sur une enclume.",
          "hay_block", "Rend 10 cœurs à ton cheval.",
          "carrot", "Rend 1 cœur et demi à ton cheval.",
          "apple", "Rend 1 cœur et demi à ton cheval.");

        private static final String CHARRETTE = "Se fixe à la selle améliorée : ton cheval la tire, avec des places et un coffre. Attelle-la chez le palefrenier "
          + "avant de partir. Un cheval attelé ne vient pas quand tu siffles : dételle-le d'abord.";

        @Override
        public String detail(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            // Both carts are the same item: their type tells them apart
            final EcurieStatePayload.Charrette charrette = EcurieStatePayload.Charrette.de(offer.item());
            if (charrette != EcurieStatePayload.Charrette.AUCUNE)
            {
                return charrette == EcurieStatePayload.Charrette.CHARIOT ? CHARRETTE + " Réservé aux chevaux de trait." : CHARRETTE;
            }
            return offer.item().isEnchanted() ? "Il gèle l'eau sous ses sabots : ton cheval traverse les rivières."
                     : UTILITE.getOrDefault(BuiltInRegistries.ITEM.getKey(offer.item().getItem()).getPath(), "");
        }
    }

    public static void registerPayloads(final PayloadRegistrar r)
    {
        r.playToServer(EcurieActionPayload.TYPE, EcurieActionPayload.STREAM_CODEC, EcurieService::onAction);
        r.playToServer(EcurieOuvrirPayload.TYPE, EcurieOuvrirPayload.STREAM_CODEC, EcurieService::onOuvrir);
        Net.toClient(r, EcurieStatePayload.TYPE, EcurieStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.ecurie.EcurieClient.receive(p));
        Net.toClient(r, EcurieExpositionPayload.TYPE, EcurieExpositionPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.ecurie.ExpositionClient.receive(p));
        Net.toClient(r, PremierChevalPayload.TYPE, PremierChevalPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.tutorial.PremierChevalClient.receive(p));
    }

    public static void envoyer(final ServerPlayer player, final EcurieStatePayload.Ecran ecran, final int entity, @Nullable final UUID cible, @Nullable final String refus)
    {
        PacketDistributor.sendToPlayer(player, etat(player, ecran, entity, cible, refus));
    }

    public static EcurieStatePayload etat(final ServerPlayer player, final EcurieStatePayload.Ecran ecran, final int entity, @Nullable final UUID cible,
      @Nullable final String refus)
    {
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).de(player.getUUID());
        final long maintenant = player.server.overworld().getGameTime();
        final IColony ville = villeDe.apply(player.server, player.getUUID());
        final boolean enVille = entity == VILLE;
        final List<EcurieStatePayload.Vue> vues = new ArrayList<>();
        for (final Monture m : ecurie.montures)
        {
            // The horse that is out carries the truth: its bond grows as it is ridden, its gear may change by hand
            final AbstractHorse dehors = Montures.trouver(player.server, m);
            final Style style = dehors == null ? m.style : MontureEntites.style(dehors, m.style);
            vues.add(new EcurieStatePayload.Vue(m.id, m.race, style, dehors == null ? m.lien : MontureEntites.lien(dehors),
              new EcurieStatePayload.Repos((int) ((m.reste(maintenant) + 19) / 20), (int) (m.reposDuree / 20)), m.offert,
              Montures.disponible() && MontureEntites.trait(player.serverLevel(), m.race)));
        }
        return new EcurieStatePayload(ecran, entity, new EcurieStatePayload.Contexte(ecurie.cadeau, Montures.niveau(ville), enVille,
            ville == null ? Optional.empty() : Optional.of(ville.getColonyFlag() == null ? BannerPatternLayers.EMPTY : ville.getColonyFlag()), refus == null ? "" : refus),
          Optional.ofNullable(ecurie.active), Optional.ofNullable(cible), vues);
    }

    /**
     * What the player does at a vendor or at the town's Écurie; then the horses shown in the town's boxes follow
     * ({@link EcurieVille}), whatever the action changed.
     */
    public static void onAction(final EcurieActionPayload p, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player && agir(player, p))
        {
            EcurieVille.envoyer(player);
        }
    }

    /**
     * True if the action was taken up (done or refused with a reason), false if the packet was dropped. The payload's handler,
     * open for the GameTests that play a click.
     */
    public static boolean agir(final ServerPlayer player, final EcurieActionPayload p)
    {
        if (player.isDeadOrDying() || player.isSpectator())
        {
            return false;
        }
        if (p.entity() == VILLE)
        {
            if (DoubleAchat.repete(player, "ecurie ville " + p.action() + " " + p.monture()))
            {
                return false;
            }
            actionVille(player, p);
            return true;
        }
        if (!(player.serverLevel().getEntity(p.entity()) instanceof ShopkeeperEntity vendor)
              || !vendor.isAlive() || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return false;
        }
        final boolean gardien = Ecuries.PALEFRENIER.equals(vendor.vendor());
        if (!gardien && !Ecuries.MARCHAND.equals(vendor.vendor()) || DoubleAchat.repete(player, "ecurie " + p.action() + " " + p.monture() + " " + p.race()))
        {
            return false;
        }
        String refus = null;
        switch (p.action())
        {
            case ACHETER -> {
                final Race race = Race.de(p.race());
                if (gardien || race == null)
                {
                    return false;
                }
                final Montures.Achat achat = Montures.acheter(player, race, p.style(), p.cout());
                envoyer(player, achat.monture() == null ? EcurieStatePayload.Ecran.MAJ : EcurieStatePayload.Ecran.ARRIVEE, vendor.getId(),
                  achat.monture() == null ? null : achat.monture().id, achat.refus());
                return true;
            }
            case PARTIR, ATTELER -> {
                final Direction rue = rue(vendor);
                final EcurieStatePayload.Charrette charrette = charrette(p);
                if (charrette == null)
                {
                    return false;
                }
                refus = Montures.partir(player, p.monture(), horse -> rue == null ? null : placeLibre(player, horse, devant(vendor, rue), rue),
                  rue == null ? player.getYRot() : rue.toYRot(), charrette, p.cout());
                if (refus == null)
                {
                    player.closeContainer();
                    return true;
                }
            }
            case CHOISIR -> refus = Montures.choisir(player, p.monture());
            case STYLE -> refus = Montures.changerStyle(player, p.monture(), p.style(), p.cout());
            case SOIGNER -> refus = Montures.soigner(player, p.monture());
            case REVENDRE -> refus = gardien ? Montures.revendre(player, p.monture()) : null;
            case RANGER -> {
                return false;
            }
        }
        envoyer(player, EcurieStatePayload.Ecran.MAJ, vendor.getId(), p.monture(), refus);
        return true;
    }

    /** The cart a departure asks for: none for PARTIR, the payload's for ATTELER; null for an unknown one. */
    @Nullable
    private static EcurieStatePayload.Charrette charrette(final EcurieActionPayload p)
    {
        if (p.action() != EcurieActionPayload.Action.ATTELER)
        {
            return EcurieStatePayload.Charrette.AUCUNE;
        }
        final EcurieStatePayload.Charrette c = EcurieStatePayload.Charrette.de(p.race());
        return c == EcurieStatePayload.Charrette.AUCUNE ? null : c;
    }

    // ------------------------------------------------------------------------------------------------ At the town's Écurie

    /**
     * The entity id the boxes' window carries at the player's own town's Écurie: no vendor there, and never an entity's id
     * (those are positive).
     */
    public static final int VILLE = -0xEC;
    /** Blocks around the Écurie's footprint within which its boxes open and its horses leave. */
    public static final int PORTEE = 4;
    public static final String LOIN = "Approche-toi de ton écurie.";
    public static final String BOUCHEE = "Pas de place devant ton écurie pour sortir ton cheval.";
    private static final String SORTIE_IMPOSSIBLE = "Ton cheval ne peut pas sortir ici.";

    /** The town a player is a member of. The GameTest server has no town: its tests put a stand-in here, and put this back. */
    public static BiFunction<MinecraftServer, UUID, IColony> villeDe = Membership::colonyOf;

    public static void onOuvrir(final EcurieOuvrirPayload p, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            ouvrir(player, p.hutte());
        }
    }

    /**
     * Opens the boxes of the Écurie whose hut block is at {@code hutte}, at the level it is built to: only to a member of its
     * town, if it is built, and if the player stands at it. False, and nothing sent, otherwise.
     */
    public static boolean ouvrir(final ServerPlayer player, final BlockPos hutte)
    {
        if (player.isDeadOrDying() || player.isSpectator() || ecurieAPortee(player, hutte) == null)
        {
            return false;
        }
        envoyer(player, EcurieStatePayload.Ecran.BOX, VILLE, null, null);
        return true;
    }

    /**
     * What the player does in the boxes of his town's Écurie: the same as at the stable-master's, but no purchase and no sale,
     * and putting the horse that is out away. Checked at every action like the vendor's reach: from the town's hub the sheet
     * opens from afar, and a horse let out anywhere would get round the whistle's refusals (arena, assault).
     *
     * @return why nothing was done, or null.
     */
    @Nullable
    public static String actionVille(final ServerPlayer player, final EcurieActionPayload p)
    {
        final IBuilding ecurie = ecurieAPortee(player, null);
        String refus = ecurie == null ? LOIN : null;
        if (refus == null)
        {
            switch (p.action())
            {
                case PARTIR, ATTELER -> {
                    final EcurieStatePayload.Charrette charrette = charrette(p);
                    refus = charrette == null ? "Charrette inconnue." : partirEnVille(player, p.monture(), ecurie, charrette, p.cout());
                    if (refus == null)
                    {
                        player.closeContainer();
                        return null;
                    }
                }
                case CHOISIR -> refus = Montures.choisir(player, p.monture());
                case STYLE -> refus = Montures.changerStyle(player, p.monture(), p.style(), p.cout());
                case SOIGNER -> refus = Montures.soigner(player, p.monture());
                case RANGER -> refus = Montures.ranger(player);
                case ACHETER, REVENDRE -> refus = "Ça se fait aux écuries de la cité.";
            }
        }
        envoyer(player, EcurieStatePayload.Ecran.MAJ, VILLE, p.monture(), refus);
        return refus;
    }

    /**
     * Leaves in the saddle on the free spot nearest the Écurie's way out, facing the street; the spot is found before the
     * horse is taken out, and there is no other place to fall back on: beside the player would be inside the barn. Freshly shod
     * from {@link Ecuries#NIVEAU_FERRE}.
     */
    @Nullable
    private static String partirEnVille(final ServerPlayer player, final UUID id, final IBuilding ecurie, final EcurieStatePayload.Charrette charrette, final int vu)
    {
        final EcurieData.Ecurie data = EcurieData.get(player.server).trouver(player.getUUID());
        final Monture monture = data == null ? null : data.monture(id);
        final EcurieAncres.Ancre sortie = EcurieAncres.sortie();
        if (monture == null)
        {
            return Montures.choisir(player, id);
        }
        // A horse of its breed for its size only: never put in the world
        final AbstractHorse gabarit = sortie == null ? null : MontureEntites.creer(player.serverLevel(), monture.race);
        if (gabarit == null)
        {
            return SORTIE_IMPOSSIBLE;
        }
        final EcurieAncres.Pose pose = EcurieAncres.monde(ecurie.getPosition(), ecurie.getRotationMirror(), sortie);
        final Direction rue = Direction.fromYRot(pose.lacet());
        final Vec3 place = placeLibre(player, gabarit, BlockPos.containing(pose.pos()), rue);
        gabarit.discard();
        if (place == null)
        {
            return BOUCHEE;
        }
        final String refus = Montures.partir(player, id, horse -> place, rue.toYRot(), charrette, vu);
        if (refus == null && ecurie.getBuildingLevel() >= Ecuries.NIVEAU_FERRE)
        {
            final AbstractHorse horse = Montures.trouver(player.server, monture);
            if (horse != null)
            {
                Montures.ferrer(horse);
            }
        }
        return refus;
    }

    /**
     * The Écurie of the player's town, built (level 1 or more), whose footprint grown by {@link #PORTEE} holds the player;
     * the one whose hut block is at {@code hutte} if given. Null if there is none.
     */
    @Nullable
    public static IBuilding ecurieAPortee(final ServerPlayer player, @Nullable final BlockPos hutte)
    {
        final IColony ville = villeDe.apply(player.server, player.getUUID());
        if (ville == null || !player.level().dimension().equals(ville.getDimension()))
        {
            return null;
        }
        IBuilding meilleure = null;
        for (final IBuilding building : ville.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType() == EcurieHutte.ENTRY.get() && building.getBuildingLevel() >= 1
                  && (hutte == null || hutte.equals(building.getPosition())) && emprise(building).inflate(PORTEE).contains(player.position())
                  && (meilleure == null || building.getBuildingLevel() > meilleure.getBuildingLevel()))
            {
                meilleure = building;
            }
        }
        return meilleure;
    }

    /** The blocks the building stands on, its hut block alone if its corners are not known. */
    private static AABB emprise(final IBuilding building)
    {
        final Tuple<BlockPos, BlockPos> coins = building.getCorners();
        final BlockPos a = coins == null || coins.getA() == null ? building.getPosition() : coins.getA();
        final BlockPos b = coins == null || coins.getB() == null ? building.getPosition() : coins.getB();
        return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
          Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    // ------------------------------------------------------------------------------------------------ The way out

    /** The side of the stables that gives on the street, or null away from the city's stables. */
    @Nullable
    private static Direction rue(final ShopkeeperEntity vendor)
    {
        final String[] key = vendor.citeKey().split("/");
        final CitePlan plan = CitePlan.load();
        final CitePlan.Element ecuries = key.length == 3 ? plan.element(key[1]) : null;
        return ecuries == null ? null : Site.entrance(plan, ecuries);
    }

    /**
     * The street in front of the stables, in the wicket's lane: 14 blocks ahead of the dealer, 10 of the stable-master. Their
     * marker's cell is the landmark: the NPC editor may have moved them.
     */
    private static BlockPos devant(final ShopkeeperEntity vendor, final Direction rue)
    {
        final Vec3 marker = vendor.citeBase() != null ? vendor.citeBase() : vendor.position();
        final boolean dehors = Ecuries.PALEFRENIER.equals(vendor.vendor());
        return BlockPos.containing(marker).relative(rue.getClockWise(), dehors ? 1 : 4).relative(rue, dehors ? 10 : 14);
    }

    /** The free spot nearest {@code front} where a horse and its rider stand on dry, solid ground; null if there is none. */
    @Nullable
    private static Vec3 placeLibre(final ServerPlayer player, final AbstractHorse horse, final BlockPos front, final Direction street)
    {
        final List<int[]> offsets = new ArrayList<>();
        for (int ahead = -1; ahead <= 4; ahead++)
        {
            for (int side = -6; side <= 6; side++)
            {
                offsets.add(new int[] {ahead, side});
            }
        }
        offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        final ServerLevel level = player.serverLevel();
        for (final int[] o : offsets)
        {
            final BlockPos column = front.relative(street, o[0]).relative(street.getClockWise(), o[1]);
            // The highest block within a few steps of the marker is the ground: under a canopy or in a wall, it is refused
            for (int dy = 2; dy >= -3; dy--)
            {
                final BlockPos floor = column.offset(0, dy, 0);
                final VoxelShape shape = level.getBlockState(floor).getCollisionShape(level, floor);
                if (shape.isEmpty())
                {
                    continue;
                }
                final Vec3 spot = new Vec3(floor.getX() + 0.5, floor.getY() + shape.max(Direction.Axis.Y), floor.getZ() + 0.5);
                final AABB room = horse.getDimensions(horse.getPose()).makeBoundingBox(spot).expandTowards(0, 1.5, 0);
                if (dy < 2 && level.noCollision(horse, room) && !level.containsAnyLiquid(room.expandTowards(0, -1, 0))
                      && level.getEntitiesOfClass(LivingEntity.class, room, e -> e != horse && e != player && e != player.getVehicle()).isEmpty())
                {
                    return spot;
                }
                break;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ The dealer and the stable-master in older cities

    /**
     * A city built before the horse dealer or the stable-master gets them without being built again: when the saddler loads and
     * one of them was never placed, he appears on the cell the plan gives him (or where the NPC editor moved him).
     */
    @EventBusSubscriber(modid = InterregneMod.MODID)
    public static final class Marchand
    {
        private Marchand()
        {
        }

        @SubscribeEvent
        public static void onJoin(final EntityJoinLevelEvent event)
        {
            if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ShopkeeperEntity vendor && SudShops.STABLE.equals(vendor.vendor())
                  && vendor.citeKey().endsWith("/" + SudShops.STABLE) && vendor.citeBase() != null)
            {
                level.getServer().execute(() -> {
                    poserMarchand(level, vendor);
                    poserPalefrenier(level, vendor);
                });
            }
        }

        @SubscribeEvent
        public static void onCommands(final RegisterCommandsEvent event)
        {
            event.getDispatcher().register(Commands.literal("interregne").then(Commands.literal("ecurie").requires(s -> s.hasPermission(2))
              .then(Commands.literal("cadeau").then(Commands.argument("joueur", EntityArgument.player()).executes(c -> {
                  final ServerPlayer player = EntityArgument.getPlayer(c, "joueur");
                  final boolean donne = Montures.offrirPremier(player);
                  c.getSource().sendSuccess(() -> Component.literal(player.getGameProfile().getName()
                    + (donne ? " : premier cheval offert chez le marchand de chevaux." : " a déjà eu son cheval offert.")), true);
                  return donne ? 1 : 0;
              })))
              .then(Commands.literal("donner").then(Commands.argument("joueur", EntityArgument.player())
                .then(Commands.argument("race", StringArgumentType.word())
                  .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Race.values()).map(r -> r.name().toLowerCase(java.util.Locale.ROOT)), b))
                  .executes(c -> donner(c.getSource(), EntityArgument.getPlayer(c, "joueur"), StringArgumentType.getString(c, "race"), 1))
                  .then(Commands.argument("n", IntegerArgumentType.integer(1, Ecuries.PLACES_MAX))
                    .executes(c -> donner(c.getSource(), EntityArgument.getPlayer(c, "joueur"), StringArgumentType.getString(c, "race"),
                      IntegerArgumentType.getInteger(c, "n")))))))
              .then(Commands.literal("atteler").then(Commands.argument("joueur", EntityArgument.player())
                .then(Commands.argument("charrette", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(new String[] {"charrette", "chariot"}, b))
                  .executes(c -> atteler(c.getSource(), EntityArgument.getPlayer(c, "joueur"), StringArgumentType.getString(c, "charrette"))))))
              .then(Commands.literal("repos").then(Commands.argument("joueur", EntityArgument.player())
                .then(Commands.argument("secondes", IntegerArgumentType.integer(0, 3600)).executes(c -> {
                    final ServerPlayer player = EntityArgument.getPlayer(c, "joueur");
                    final int secondes = IntegerArgumentType.getInteger(c, "secondes");
                    final boolean fait = Montures.reposer(player, secondes);
                    c.getSource().sendSuccess(() -> Component.literal(fait ? "Sa monture se repose " + Ecuries.duree(secondes) + "." : "Pas de monture."), true);
                    return fait ? 1 : 0;
                }))))));
        }
    }

    /**
     * {@code /interregne ecurie donner <joueur> <race> [n]}: n horses of that breed, free, in the player's boxes, as far as
     * their places go. For the tests (eight horses in a level 5 Écurie); operators only.
     */
    private static int donner(final CommandSourceStack source, final ServerPlayer player, final String nom, final int n)
    {
        final Race race = Race.de(nom.toUpperCase(java.util.Locale.ROOT));
        if (race == null)
        {
            source.sendFailure(Component.literal("Race inconnue : " + nom + "."));
            return 0;
        }
        int donnes = 0;
        String refus = null;
        while (donnes < n && refus == null)
        {
            final Montures.Achat don = Montures.donner(player, race);
            refus = don.refus();
            donnes += don.monture() == null ? 0 : 1;
        }
        final int fait = donnes;
        final String pourquoi = refus;
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " : " + fait + " × " + race.nom + (pourquoi == null ? "." : " (" + pourquoi + ")")), true);
        if (fait > 0)
        {
            EcurieVille.envoyer(player);
        }
        return fait;
    }

    /**
     * {@code /interregne ecurie atteler <joueur> charrette|chariot}: the player's mount leaves beside them, hitched, the cart
     * given for free. For the pictures in game; operators only. The click goes through {@link #agir}.
     */
    private static int atteler(final CommandSourceStack source, final ServerPlayer player, final String nom)
    {
        final EcurieStatePayload.Charrette charrette = switch (nom.toLowerCase(java.util.Locale.ROOT))
        {
            case "charrette" -> EcurieStatePayload.Charrette.CHARRETTE;
            case "chariot" -> EcurieStatePayload.Charrette.CHARIOT;
            default -> null;
        };
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).trouver(player.getUUID());
        final Monture monture = ecurie == null ? null : ecurie.active();
        String refus = charrette == null ? "Charrette inconnue : " + nom + " (charrette ou chariot)." : monture == null ? "Pas de monture." : !Montures.disponible() ? "Pas de mod de chevaux." : null;
        if (refus == null)
        {
            final net.minecraft.world.item.ItemStack objet = MontureEntites.objet(charrette);
            if (!player.getInventory().add(objet))
            {
                refus = "Inventaire plein.";
            }
            else
            {
                refus = Montures.partir(player, monture.id, horse -> null, player.getYRot(), charrette, 0);
                if (refus != null)
                {
                    // The free cart does not stay: only what the player had before
                    player.getInventory().clearOrCountMatchingItems(s -> net.minecraft.world.item.ItemStack.isSameItemSameComponents(s, objet), 1, player.inventoryMenu.getCraftSlots());
                }
            }
        }
        final String pourquoi = refus;
        if (pourquoi != null)
        {
            source.sendFailure(Component.literal(pourquoi));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + " part attelé : " + charrette.nom + "."), true);
        EcurieVille.envoyer(player);
        return 1;
    }

    /** Across the lobby, eight blocks in front of the saddler. */
    public static void poserMarchand(final ServerLevel level, final ShopkeeperEntity sellier)
    {
        final Direction face = Direction.fromYRot(sellier.citeBaseYaw());
        poser(level, sellier, Ecuries.MARCHAND, face, 8, 0, face.getOpposite());
    }

    /** Outside, beside the door, looking at the street: on the right of the saddler, whose counter runs along the lobby. */
    public static void poserPalefrenier(final ServerLevel level, final ShopkeeperEntity sellier)
    {
        final Direction face = Direction.fromYRot(sellier.citeBaseYaw());
        poser(level, sellier, Ecuries.PALEFRENIER, face, 5, 4, face.getClockWise());
    }

    private static void poser(final ServerLevel level, final ShopkeeperEntity sellier, final String id, final Direction face, final int devant, final int droite,
      final Direction regard)
    {
        final String cle = sellier.citeKey().substring(0, sellier.citeKey().lastIndexOf('/') + 1) + id;
        final CiteSpawns spawns = CiteSpawns.get(level.getServer());
        final Vec3 base = sellier.citeBase();
        if (sellier.isRemoved() || base == null || spawns.known(cle))
        {
            return;
        }
        final BlockPos pos = BlockPos.containing(base).relative(face, devant).relative(face.getClockWise(), droite);
        spawns.apply(level, new Marker(Marker.Kind.PNJ, pos.getX(), pos.getY(), pos.getZ(), regard, id, cle), pos);
    }
}
