package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.ServiceStatePayload;
import fr.kodistan.interregne.cite.services.Services;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The name of the build wand as a server without any client class writes it (R12): with the naming mixin among the client
 * ones, the auction house said « Vendu : 1 × Build Tool ».
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SceptreTests
{
    private static final String NOM = "Sceptre de bâtisseur";

    private SceptreTests()
    {
    }

    private static ItemStack sceptre()
    {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold")));
    }

    private static void egal(final Object attendu, final Object lu, final String quoi)
    {
        if (!attendu.equals(lu))
        {
            throw new GameTestAssertException(quoi + " : « " + lu + " » au lieu de « " + attendu + " »");
        }
    }

    @GameTest(template = "empty")
    public static void sceptre_nomme_par_le_serveur(final GameTestHelper helper)
    {
        egal(true, FMLEnvironment.dist.isDedicatedServer(), "serveur dédié (sinon les mixins client cachent le défaut)");
        final ItemStack sceptre = sceptre();
        egal(NOM, sceptre.getHoverName().getString(), "nom de la pile");
        egal("[" + NOM + "]", sceptre.getDisplayName().getString(), "nom dans le chat");
        egal(NOM, sceptre.getItem().getDescription().getString(), "nom de l'objet");
        egal(NOM, new ItemEntity(helper.getLevel(), 0, 0, 0, sceptre).getName().getString(), "nom de l'entité au sol");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sceptre_a_l_hotel_des_ventes(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        final ShopkeeperEntity vendeur = ShopEntities.VENDEUR.get().create(level);
        vendeur.setVendor("commissaire_priseur");
        vendeur.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(vendeur);

        final List<ServiceStatePayload> recus = new ArrayList<>();
        final ServerPlayer joueur = joueur(level, recus);
        joueur.moveTo(pos.getX() + 1.5, pos.getY(), pos.getZ() + 0.5);
        joueur.getInventory().setItem(0, sceptre());

        Services.open(joueur, vendeur, null, true);
        egal(List.of(NOM), recus.getLast().second().stream().map(ServiceStatePayload.Row::title).toList(), "objets à vendre");

        Services.onAction(new ServiceActionPayload(vendeur.getId(), ServiceActionPayload.SELL_SLOT, 0, Appraisal.total(sceptre())), contexte(joueur));
        final String vendu = recus.getLast().notice();
        egal(true, vendu.startsWith("Vendu : 1 × " + NOM + " pour "), "message de vente « " + vendu + " »");
        helper.succeed();
    }

    /** A player whose auction house windows land in the list. */
    private static ServerPlayer joueur(final ServerLevel level, final List<ServiceStatePayload> recus)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "vendeur_sceptre"), false);
        final ServerPlayer joueur = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, joueur, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                if (packet instanceof final ClientboundCustomPayloadPacket custom && custom.payload() instanceof final ServiceStatePayload etat)
                {
                    recus.add(etat);
                }
            }
        };
        return joueur;
    }

    private static IPayloadContext contexte(final ServerPlayer joueur)
    {
        return (IPayloadContext) Proxy.newProxyInstance(SceptreTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return joueur;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
