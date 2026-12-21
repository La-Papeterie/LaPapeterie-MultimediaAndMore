package com.minephone;

import com.minephone.item.PhoneItem;
import com.minephone.item.SimCardItem;
import com.minephone.network.Net;
import com.minephone.server.CallManager;
import com.minephone.server.ServerPhone;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.minephone.reg.DeferredRegister;
import com.minephone.reg.RegistryObject;
import java.util.ArrayList;
import java.util.List;

public class MinePhone implements net.fabricmc.api.ModInitializer {
    public static final String MODID = "multimedia";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.ITEM, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** Coloris de l'iPhone : identifiant, nom affiché, couleur (pour l'OS). */
    public static final String[][] COLORS = {
            {"bordeaux", "Bordeaux", "6E2A33"},
            {"noir", "Titane noir", "2B2C30"},
            {"argent", "Titane naturel", "B9B4AA"},
            {"bleu", "Bleu océan", "2F4A66"},
            {"rose", "Rose", "E7B8BE"},
    };

    public static final List<RegistryObject<Item>> PHONES = new ArrayList<>();
    static {
        for (String[] c : COLORS) {
            int color = Integer.parseInt(c[2], 16);
            PHONES.add(ITEMS.register("iphone_" + c[0], () -> new PhoneItem(new Item.Properties().stacksTo(1), c[1], color)));
        }
    }

    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS = DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK, MODID);
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE, MODID);

    /** Ordinateur : chaque élément est un bloc à part. */
    public static final java.util.Map<com.minephone.block.ComputerBlock.Kind, RegistryObject<net.minecraft.world.level.block.Block>> PC =
            new java.util.EnumMap<>(com.minephone.block.ComputerBlock.Kind.class);
    static {
        for (var k : new com.minephone.block.ComputerBlock.Kind[]{com.minephone.block.ComputerBlock.Kind.LAPTOP}) {
            String id = "pc_" + k.name().toLowerCase();
            RegistryObject<net.minecraft.world.level.block.Block> b = BLOCKS.register(id, () -> new com.minephone.block.ComputerBlock(
                    net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                            .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY).strength(1f)
                            .sound(net.minecraft.world.level.block.SoundType.METAL).noOcclusion(), k));
            PC.put(k, b);
            ITEMS.register(id, () -> new net.minecraft.world.item.BlockItem(b.get(), new Item.Properties()));
        }
    }

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.minephone.block.ComputerBlockEntity>> COMPUTER_BE =
            BLOCK_ENTITIES.register("computer", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    com.minephone.block.ComputerBlockEntity::new,
                    PC.get(com.minephone.block.ComputerBlock.Kind.LAPTOP).get()).build(null));

    public static final RegistryObject<net.minecraft.world.level.block.Block> BOX = BLOCKS.register("box_internet",
            () -> new com.minephone.block.BoxBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.SNOW).strength(1f).noOcclusion()));
    public static final RegistryObject<Item> BOX_ITEM = ITEMS.register("box_internet",
            () -> new net.minecraft.world.item.BlockItem(BOX.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.minephone.block.BoxBlockEntity>> BOX_BE =
            BLOCK_ENTITIES.register("box_internet", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    com.minephone.block.BoxBlockEntity::new, BOX.get()).build(null));

    public static final RegistryObject<Item> ID_CARD = ITEMS.register("carte_identite",
            () -> new com.minephone.item.IdCardItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> LICENSE = ITEMS.register("permis_conduire",
            () -> new com.minephone.item.LicenseItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<net.minecraft.world.level.block.Block> PRINTER = BLOCKS.register("imprimante",
            () -> new com.minephone.block.PrinterBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_GRAY).strength(1f).noOcclusion()));
    public static final RegistryObject<Item> PRINTER_ITEM = ITEMS.register("imprimante",
            () -> new net.minecraft.world.item.BlockItem(PRINTER.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.minephone.block.PrinterBlock.Entity>> PRINTER_BE =
            BLOCK_ENTITIES.register("imprimante", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    com.minephone.block.PrinterBlock.Entity::new, PRINTER.get()).build(null));
    public static final RegistryObject<Item> PRINT_PAGE = ITEMS.register("feuille_imprimee",
            () -> new com.minephone.item.PrintedItem(new Item.Properties().stacksTo(1), false));
    public static final RegistryObject<Item> PRINT_PHOTO = ITEMS.register("photo_imprimee",
            () -> new com.minephone.item.PrintedItem(new Item.Properties().stacksTo(1), true));

    public static final RegistryObject<net.minecraft.world.level.block.Block> FRAME = BLOCKS.register("cadre_photo",
            () -> new com.minephone.block.PhotoFrameBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD).strength(0.5f).noOcclusion().noCollission()));
    public static final RegistryObject<Item> FRAME_ITEM = ITEMS.register("cadre_photo",
            () -> new net.minecraft.world.item.BlockItem(FRAME.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.minephone.block.PhotoFrameBlock.Entity>> FRAME_BE =
            BLOCK_ENTITIES.register("cadre_photo", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                    com.minephone.block.PhotoFrameBlock.Entity::new, FRAME.get()).build(null));
    public static final RegistryObject<Item> ALBUM = ITEMS.register("album_photo",
            () -> new com.minephone.item.PhotoAlbumItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> ZONE_TOOL = ITEMS.register("zone_meteo",
            () -> new com.minephone.item.ZoneToolItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ROAD_TOOL = ITEMS.register("outil_voirie",
            () -> new com.minephone.item.RoadToolItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ADDRESS_TOOL = ITEMS.register("outil_adresse",
            () -> new com.minephone.item.AddressToolItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<net.minecraft.world.level.block.Block> SPEAKER = BLOCKS.register("enceinte_bluetooth",
            () -> new com.minephone.block.SpeakerBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK).strength(1f).noOcclusion().lightLevel(st -> st.getValue(com.minephone.block.SpeakerBlock.ON) ? 4 : 0)));
    public static final RegistryObject<Item> SPEAKER_ITEM = ITEMS.register("enceinte_bluetooth",
            () -> new net.minecraft.world.item.BlockItem(SPEAKER.get(), new Item.Properties()));
    public static final RegistryObject<Item> AIRPODS = ITEMS.register("airpods", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SIM = ITEMS.register("sim_card", () -> new SimCardItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
            .title(Component.literal("MinePhone"))
            .icon(() -> new ItemStack(PHONES.get(0).get()))
            .displayItems((p, out) -> {
                for (var ph : PHONES) out.accept(ph.get());
                out.accept(SIM.get());
                for (var b : PC.values()) out.accept(b.get());
                out.accept(BOX_ITEM.get());
                out.accept(PRINTER_ITEM.get());
                out.accept(FRAME_ITEM.get());
                out.accept(ALBUM.get());
                out.accept(ZONE_TOOL.get());
                out.accept(ROAD_TOOL.get());
                out.accept(ADDRESS_TOOL.get());
                out.accept(SPEAKER_ITEM.get());
                out.accept(AIRPODS.get());
            }).build());

    @Override
    public void onInitialize() {
        com.minephone.skills.Skills.init(); // blocs et objets des compétences, avant l'enregistrement
        BLOCKS.register();
        BLOCK_ENTITIES.register();
        ITEMS.register();
        TABS.register();
        Net.register();
        com.minephone.skills.ServerSkills.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            CallManager.tick(s);
            com.minephone.server.ServerPermit.tick(s);
            com.minephone.server.ServerSpeaker.tick(s);
            com.minephone.server.ServerVideo.tick(s);
            com.minephone.server.ServerTorch.tick(s);
            com.minephone.server.ServerRoads.tick(s);
            com.minephone.server.ServerJobs.tick(s);
            com.minephone.skills.ServerSkills.tick(s);
        });
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((d, ctx, env) -> commands(d));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(s -> com.minephone.server.ServerTorch.stopAll());
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(MinePhone::prefecture);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> {
            var p = h.player;
            com.minephone.server.ServerPermit.refreshCards(p);
            com.minephone.server.ServerWeather.send(p);
            com.minephone.server.ServerGps.send(p);
            com.minephone.server.ServerLumi.send(p);
            com.minephone.server.ServerAirPods.sendAll(p);
            com.minephone.compat.Names.of(p);
            com.minephone.server.ServerJobs.join(p);
            com.minephone.skills.ServerSkills.join(p);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> logout(h.player));
    }

    private static int giveSim(net.minecraft.commands.CommandSourceStack src, String num, net.minecraft.server.level.ServerPlayer to) {
        num = num.replaceAll("\\D", "");
        var sim = com.minephone.server.PhoneData.get(src.getServer()).sim(num);
        if (sim == null) {
            src.sendFailure(Component.literal("Aucune ligne n'a le numéro " + num));
            return 0;
        }
        var stack = new net.minecraft.world.item.ItemStack(SIM.get());
        var tag = sim.copy();
        tag.putString("num", num);
        stack.setTag(tag);
        if (!to.getInventory().add(stack)) to.drop(stack, false);
        String n = num;
        src.sendSuccess(() -> Component.literal("Carte SIM " + com.minephone.item.SimCardItem.format(n) + " donnée à " + to.getGameProfile().getName()), true);
        return 1;
    }

    /** /creditcraft donner <joueur> <montant> : pour tester la banque en attendant le mod d'économie. */
    private static void commands(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> d) {
        businessCommands(d);
        d.register(net.minecraft.commands.Commands.literal("multimedia")
                .requires(src -> src.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("mail")
                        .then(net.minecraft.commands.Commands.argument("adresse", com.mojang.brigadier.arguments.StringArgumentType.string())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                        com.minephone.server.ServerMail.emails(c.getSource().getServer()).stream().map(m -> "\"" + m + "\""), b))
                                .then(net.minecraft.commands.Commands.argument("categorie", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"agent", "banquier", "particulier"}, b))
                                        .executes(c -> {
                                            String email = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "adresse");
                                            String cat = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "categorie");
                                            String role = cat.equals("agent") || cat.equals("banquier") ? cat : "";
                                            boolean ok = com.minephone.server.ServerMail.setRole(c.getSource().getServer(), email, role);
                                            c.getSource().sendSuccess(() -> Component.literal(ok ? email + " → " + (role.isEmpty() ? "particulier" : role)
                                                    : "Adresse inconnue : " + email), true);
                                            return ok ? 1 : 0;
                                        }))))
                .then(net.minecraft.commands.Commands.literal("pro")
                        .then(net.minecraft.commands.Commands.argument("joueur", net.minecraft.commands.arguments.EntityArgument.player())
                                .then(net.minecraft.commands.Commands.argument("role", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"agent", "banquier", "aucun"}, b))
                                        .executes(c -> {
                                            var target = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "joueur");
                                            String role = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "role");
                                            if (!role.equals("agent") && !role.equals("banquier")) role = "";
                                            com.minephone.server.ServerMail.grant(c.getSource().getServer(), target.getUUID(), role);
                                            String r = role;
                                            c.getSource().sendSuccess(() -> Component.literal(target.getGameProfile().getName() + " : "
                                                    + (r.isEmpty() ? "plus de compte pro" : "peut créer un compte pro « " + r + " »")), true);
                                            return 1;
                                        }))))
                // /minephone sim <numéro> [joueur] : redonne une carte SIM déjà attribuée (téléphone perdu…).
                .then(net.minecraft.commands.Commands.literal("sim")
                        .then(net.minecraft.commands.Commands.argument("numero", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                        com.minephone.server.PhoneData.get(c.getSource().getServer()).sims.getAllKeys(), b))
                                .executes(c -> giveSim(c.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "numero"),
                                        c.getSource().getPlayerOrException()))
                                .then(net.minecraft.commands.Commands.argument("joueur", net.minecraft.commands.arguments.EntityArgument.player())
                                        .executes(c -> giveSim(c.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "numero"),
                                                net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "joueur"))))))
                // /minephone revoquer <joueur> : même effet que « Révoquer » sur Info.gouv.
                .then(net.minecraft.commands.Commands.literal("revoquer")
                        .then(net.minecraft.commands.Commands.argument("joueur", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                .executes(c -> {
                                    int n = 0;
                                    for (var gp : net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(c, "joueur")) {
                                        com.minephone.server.People.revoke(c.getSource().getServer(), gp.getId());
                                        String name = gp.getName();
                                        c.getSource().sendSuccess(() -> Component.literal("Identité de " + name + " révoquée : données supprimées"), true);
                                        n++;
                                    }
                                    return n;
                                }))));
        d.register(net.minecraft.commands.Commands.literal("creditcraft")
                .requires(src -> src.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("donner")
                        .then(net.minecraft.commands.Commands.argument("joueur", net.minecraft.commands.arguments.EntityArgument.player())
                                .then(net.minecraft.commands.Commands.argument("montant", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg())
                                        .executes(c -> {
                                            var target = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "joueur");
                                            long cents = Math.round(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "montant") * 100);
                                            com.minephone.api.Economy.deposit(c.getSource().getServer(), target.getUUID(), cents, "Dépôt administrateur");
                                            c.getSource().sendSuccess(() -> Component.literal("Compte crédité : " + com.minephone.server.ServerEco.money(cents)), true);
                                            return 1;
                                        }))))
                .then(net.minecraft.commands.Commands.literal("amende")
                        .then(net.minecraft.commands.Commands.argument("joueur", net.minecraft.commands.arguments.EntityArgument.player())
                                .then(net.minecraft.commands.Commands.argument("montant", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0))
                                        .then(net.minecraft.commands.Commands.argument("motif", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                                .executes(c -> {
                                                    var target = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "joueur");
                                                    long cents = Math.round(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "montant") * 100);
                                                    com.minephone.api.Economy.addFine(c.getSource().getServer(), target.getUUID(),
                                                            com.mojang.brigadier.arguments.StringArgumentType.getString(c, "motif"), cents,
                                                            c.getSource().getTextName());
                                                    c.getSource().sendSuccess(() -> Component.literal("Amende ajoutée"), true);
                                                    return 1;
                                                }))))));
    }

    /** /minebusiness mairie ajouter|retirer <joueur> : rôle « mairie » (valide les demandes d'entreprise). */
    private static void businessCommands(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> disp) {
        var player = net.minecraft.commands.arguments.EntityArgument.player();
        disp.register(net.minecraft.commands.Commands.literal("minebusiness")
                .requires(src -> src.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("mairie")
                        .then(net.minecraft.commands.Commands.literal("ajouter")
                                .then(net.minecraft.commands.Commands.argument("joueur", player).executes(c -> mairie(c, true))))
                        .then(net.minecraft.commands.Commands.literal("retirer")
                                .then(net.minecraft.commands.Commands.argument("joueur", player).executes(c -> mairie(c, false))))));
    }

    private static int mairie(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c, boolean on)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var target = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "joueur");
        boolean changed = com.minephone.server.ServerBusiness.setMairie(c.getSource().getServer(), target.getUUID(), on);
        c.getSource().sendSuccess(() -> Component.literal(target.getGameProfile().getName()
                + (on ? (changed ? " a maintenant le rôle mairie" : " avait déjà le rôle mairie")
                : (changed ? " n'a plus le rôle mairie" : " n'avait pas le rôle mairie"))), true);
        com.minephone.server.ServerBusiness.sync(target);
        return 1;
    }

    /** Borne de préfecture (carte grise) : permis valide obligatoire. */
    private static net.minecraft.world.InteractionResult prefecture(net.minecraft.world.entity.player.Player pl, net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide || !(pl instanceof net.minecraft.server.level.ServerPlayer p)) return net.minecraft.world.InteractionResult.PASS;
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(hit.getBlockPos()).getBlock());
        if (!id.getNamespace().equals("lapapeterie_vehicules") || !id.getPath().equals("borne_prefecture")) return net.minecraft.world.InteractionResult.PASS;
        if (p.hasPermissions(2) || com.minephone.server.ServerPermit.valid(p.server, p.getUUID())) return net.minecraft.world.InteractionResult.PASS;
        p.displayClientMessage(Component.literal("Permis de conduire valide obligatoire pour la carte grise (ants.gouv.fr)")
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        return net.minecraft.world.InteractionResult.FAIL;
    }

    private static void logout(net.minecraft.server.level.ServerPlayer sp) {
        CallManager.playerLeft(sp.getUUID(), sp.getServer());
        com.minephone.server.ServerAirPods.left(sp);
        ServerPhone.playerLeft(sp.getUUID());
        com.minephone.server.ServerMail.playerLeft(sp.getUUID());
        com.minephone.server.ServerApps.playerLeft(sp.getUUID());
        com.minephone.server.Devices.forget(sp.getUUID());
        com.minephone.server.ServerVideo.playerLeft(sp.getUUID());
        com.minephone.server.ServerTorch.playerLeft(sp.getUUID());
    }
}
