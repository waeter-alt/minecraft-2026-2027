package fr.kodistan.interregne.ecurie;

import com.minecolonies.api.colony.IColony;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

        @Override
        public String detail(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
        {
            return offer.item().isEnchanted() ? "Il gèle l'eau sous ses sabots : ton cheval traverse les rivières."
                     : UTILITE.getOrDefault(BuiltInRegistries.ITEM.getKey(offer.item().getItem()).getPath(), "");
        }
    }

    public static void registerPayloads(final PayloadRegistrar r)
    {
        r.playToServer(EcurieActionPayload.TYPE, EcurieActionPayload.STREAM_CODEC, EcurieService::onAction);
        Net.toClient(r, EcurieStatePayload.TYPE, EcurieStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.ecurie.EcurieClient.receive(p));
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
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        final List<EcurieStatePayload.Vue> vues = new ArrayList<>();
        for (final Monture m : ecurie.montures)
        {
            // The horse that is out carries the truth: its bond grows as it is ridden, its gear may change by hand
            final AbstractHorse dehors = Montures.trouver(player.server, m);
            final Style style = dehors == null ? m.style : MontureEntites.style(dehors, m.style);
            vues.add(new EcurieStatePayload.Vue(m.id, m.race, style, dehors == null ? m.lien : MontureEntites.lien(dehors),
              new EcurieStatePayload.Repos((int) ((m.reste(maintenant) + 19) / 20), (int) (m.reposDuree / 20)), m.offert));
        }
        return new EcurieStatePayload(ecran, entity, new EcurieStatePayload.Contexte(ecurie.cadeau, Montures.niveauEcurie(player), false,
            ville == null ? Optional.empty() : Optional.of(ville.getColonyFlag() == null ? BannerPatternLayers.EMPTY : ville.getColonyFlag()), refus == null ? "" : refus),
          Optional.ofNullable(ecurie.active), Optional.ofNullable(cible), vues);
    }

    public static void onAction(final EcurieActionPayload p, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player) || player.isDeadOrDying() || player.isSpectator()
              || !(player.serverLevel().getEntity(p.entity()) instanceof ShopkeeperEntity vendor)
              || !vendor.isAlive() || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return;
        }
        final boolean gardien = Ecuries.PALEFRENIER.equals(vendor.vendor());
        if (!gardien && !Ecuries.MARCHAND.equals(vendor.vendor()) || DoubleAchat.repete(player, "ecurie " + p.action() + " " + p.monture() + " " + p.race()))
        {
            return;
        }
        String refus = null;
        switch (p.action())
        {
            case ACHETER -> {
                final Race race = Race.de(p.race());
                if (gardien || race == null)
                {
                    return;
                }
                final Montures.Achat achat = Montures.acheter(player, race, p.style(), p.cout());
                envoyer(player, achat.monture() == null ? EcurieStatePayload.Ecran.MAJ : EcurieStatePayload.Ecran.ARRIVEE, vendor.getId(),
                  achat.monture() == null ? null : achat.monture().id, achat.refus());
                return;
            }
            case PARTIR -> {
                final Direction rue = rue(vendor);
                refus = Montures.partir(player, p.monture(), horse -> rue == null ? null : placeLibre(player, horse, devant(vendor, rue), rue),
                  rue == null ? player.getYRot() : rue.toYRot());
                if (refus == null)
                {
                    player.closeContainer();
                    return;
                }
            }
            case CHOISIR -> refus = Montures.choisir(player, p.monture());
            case STYLE -> refus = Montures.changerStyle(player, p.monture(), p.style(), p.cout());
            case SOIGNER -> refus = Montures.soigner(player, p.monture());
            case REVENDRE -> refus = gardien ? Montures.revendre(player, p.monture()) : null;
        }
        envoyer(player, EcurieStatePayload.Ecran.MAJ, vendor.getId(), p.monture(), refus);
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
