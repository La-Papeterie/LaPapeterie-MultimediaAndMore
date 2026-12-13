package com.cinematv;

import com.cinematv.block.ScreenBlock;
import com.cinematv.block.ScreenBlockEntity;
import com.cinematv.block.ClubDeviceBlock;
import com.cinematv.block.ClubDeviceBlockEntity;
import com.cinematv.block.DecorBlock;
import com.cinematv.block.StageLightBlock;
import java.util.EnumMap;
import java.util.Map;
import com.cinematv.block.StageLightBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import com.cinematv.network.ModNetwork;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import com.cinematv.reg.DeferredRegister;
import com.cinematv.reg.RegistryObject;

public class CinemaTV implements net.fabricmc.api.ModInitializer {
    public static final String MODID = "multimedia";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.ITEM, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE, MODID);

    public static final RegistryObject<Block> SCREEN = BLOCKS.register("screen",
            () -> new ScreenBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final RegistryObject<Item> SCREEN_ITEM = ITEMS.register("screen",
            () -> new BlockItem(SCREEN.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<ScreenBlockEntity>> SCREEN_BE = BLOCK_ENTITIES.register("screen",
            () -> BlockEntityType.Builder.of(ScreenBlockEntity::new,
                    java.util.stream.Stream.concat(java.util.stream.Stream.of(SCREEN, CinemaTV.TV, CinemaTV.TV_WALL), CinemaTV.TV_MORE.stream())
                            .map(RegistryObject::get).toArray(Block[]::new)).build(null));

    public static final RegistryObject<Block> TV = BLOCKS.register("tv", () -> new com.cinematv.block.TvBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f).sound(SoundType.METAL).noOcclusion(), false));
    public static final RegistryObject<Item> TV_ITEM = ITEMS.register("tv", () -> new BlockItem(TV.get(), new Item.Properties()));
    public static final RegistryObject<Block> TV_WALL = BLOCKS.register("tv_wall", () -> new com.cinematv.block.TvBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f).sound(SoundType.METAL).noOcclusion(), true));
    public static final RegistryObject<Item> TV_WALL_ITEM = ITEMS.register("tv_wall", () -> new BlockItem(TV_WALL.get(), new Item.Properties()));
    /** Autres télés : petite, grande, écran plat (sur pied + murale). Modèles : tools/gen_tv.py */
    public static final java.util.List<RegistryObject<Block>> TV_MORE = new java.util.ArrayList<>();
    public static final java.util.List<RegistryObject<Item>> TV_MORE_ITEMS = new java.util.ArrayList<>();

    static {
        Object[][] tvs = {{"tv_small", 0.75f, false}, {"tv_large", 1.5f, false}, {"tv_flat", 1.25f, true}};
        for (Object[] t : tvs) for (boolean wall : new boolean[]{false, true}) {
            String id = t[0] + (wall ? "_wall" : "");
            RegistryObject<Block> b = BLOCKS.register(id, () -> new com.cinematv.block.TvBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f).sound(SoundType.METAL).noOcclusion(),
                    wall, (Float) t[1], (Boolean) t[2]));
            TV_MORE.add(b);
            TV_MORE_ITEMS.add(ITEMS.register(id, () -> new BlockItem(b.get(), new Item.Properties())));
        }
    }

    public static final RegistryObject<Item> REMOTE = ITEMS.register("remote",
            () -> new com.cinematv.item.RemoteItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Block> VIDEO_SCREEN = BLOCKS.register("video_screen",
            () -> new com.cinematv.block.VideoScreenBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(1.5f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> VIDEO_SCREEN_ITEM = ITEMS.register("video_screen",
            () -> new BlockItem(VIDEO_SCREEN.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.cinematv.block.VideoScreenBlockEntity>> VIDEO_SCREEN_BE =
            BLOCK_ENTITIES.register("video_screen", () -> BlockEntityType.Builder.of(
                    com.cinematv.block.VideoScreenBlockEntity::new, VIDEO_SCREEN.get()).build(null));

    public static final RegistryObject<Block> STAGE_LIGHT = BLOCKS.register("stage_light",
            () -> new StageLightBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final RegistryObject<Item> STAGE_LIGHT_ITEM = ITEMS.register("stage_light",
            () -> new BlockItem(STAGE_LIGHT.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<StageLightBlockEntity>> STAGE_LIGHT_BE = BLOCK_ENTITIES.register("stage_light",
            () -> BlockEntityType.Builder.of(StageLightBlockEntity::new, STAGE_LIGHT.get()).build(null));

    /** Appareils de boîte de nuit : un bloc + un item par type. */
    public static final Map<ClubDeviceBlock.Kind, RegistryObject<Block>> CLUB_BLOCKS = new EnumMap<>(ClubDeviceBlock.Kind.class);
    public static final Map<ClubDeviceBlock.Kind, RegistryObject<Item>> CLUB_ITEMS = new EnumMap<>(ClubDeviceBlock.Kind.class);

    static {
        for (ClubDeviceBlock.Kind kind : ClubDeviceBlock.Kind.values()) {
            RegistryObject<Block> block = BLOCKS.register(kind.id, () -> {
                var props = BlockBehaviour.Properties.of()
                        .mapColor(MapColor.COLOR_BLACK)
                        .strength(1.5f)
                        .sound(SoundType.METAL)
                        .lightLevel(st -> kind == ClubDeviceBlock.Kind.LED_FLOOR ? 6
                                : kind == ClubDeviceBlock.Kind.NEON_TUBE && st.getValue(StageLightBlock.POWERED) ? 13 : 0)
                        .noOcclusion();
                // Comptoir : se raccorde en angle aux comptoirs voisins
                return kind == ClubDeviceBlock.Kind.BAR_COUNTER ? new com.cinematv.block.BarCounterBlock(kind, props) : new ClubDeviceBlock(kind, props);
            });
            CLUB_BLOCKS.put(kind, block);
            CLUB_ITEMS.put(kind, ITEMS.register(kind.id, () -> new BlockItem(block.get(), new Item.Properties())));
        }
    }

    /** Variantes du comptoir de bar (même comportement, autres matériaux). */
    public static final String[] BAR_VARIANTS = {"marble", "marble_black", "light", "industrial", "lounge"};
    public static final java.util.List<RegistryObject<Block>> BAR_VARIANT_BLOCKS = new java.util.ArrayList<>();
    public static final java.util.List<RegistryObject<Item>> BAR_VARIANT_ITEMS = new java.util.ArrayList<>();

    static {
        for (String v : BAR_VARIANTS) {
            RegistryObject<Block> block = BLOCKS.register("bar_counter_" + v, () -> new com.cinematv.block.BarCounterBlock(
                    ClubDeviceBlock.Kind.BAR_COUNTER, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                            .strength(1.5f).sound(v.startsWith("marble") ? SoundType.STONE : SoundType.WOOD).noOcclusion()));
            BAR_VARIANT_BLOCKS.add(block);
            BAR_VARIANT_ITEMS.add(ITEMS.register("bar_counter_" + v, () -> new BlockItem(block.get(), new Item.Properties())));
        }
    }

    /** Décor du bar (sans logique). */
    public static final Map<DecorBlock.Kind, RegistryObject<Item>> DECOR_ITEMS = new EnumMap<>(DecorBlock.Kind.class);

    static {
        for (DecorBlock.Kind kind : DecorBlock.Kind.values()) {
            RegistryObject<Block> block = BLOCKS.register(kind.id, () -> kind == DecorBlock.Kind.POLE
                    ? new com.cinematv.block.PoleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.8f)
                            .sound(SoundType.METAL).noOcclusion().lightLevel(st -> st.getValue(com.cinematv.block.PoleBlock.BOTTOM) ? 7 : 0))
                    : kind == DecorBlock.Kind.VIP_SOFA || kind == DecorBlock.Kind.VIP_SOFA_END
                    ? new com.cinematv.block.VipSofaBlock(kind, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8f)
                            .sound(SoundType.WOOL).noOcclusion())
                    : new DecorBlock(kind,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.WOOD)
                            .strength(0.8f)
                            .sound(switch (kind) {
                                case BAR_STOOL, POLE, SINK -> SoundType.METAL;
                                case VIP_SOFA, VIP_SOFA_END, CINEMA_SEAT -> SoundType.WOOL;
                                case WOOD_SLATS, WOOD_SLATS_DARK, VIP_TABLE, WINE_RACK -> SoundType.WOOD;
                                case URINAL, TOILET -> SoundType.STONE;
                                default -> SoundType.GLASS;
                            })
                            .noOcclusion()));
            DECOR_ITEMS.put(kind, ITEMS.register(kind.id, () -> new BlockItem(block.get(), new Item.Properties())));
        }
    }

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<ClubDeviceBlockEntity>> CLUB_BE = BLOCK_ENTITIES.register("club_device",
            () -> BlockEntityType.Builder.of(ClubDeviceBlockEntity::new,
                    java.util.stream.Stream.concat(CLUB_BLOCKS.values().stream(), BAR_VARIANT_BLOCKS.stream())
                            .map(RegistryObject::get).toArray(Block[]::new)).build(null));

    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE, MODID);

    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.cinematv.entity.SeatEntity>> SEAT =
            ENTITIES.register("seat", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.cinematv.entity.SeatEntity>of(com.cinematv.entity.SeatEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.01f, 0.01f).noSummon().clientTrackingRange(10).build("seat"));

    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.cinematv.entity.ClubNpc>> CLUB_NPC =
            ENTITIES.register("club_npc", () -> net.minecraft.world.entity.EntityType.Builder
                    .<com.cinematv.entity.ClubNpc>of(com.cinematv.entity.ClubNpc::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.6f, 1.8f).clientTrackingRange(10).build("club_npc"));
    public static final RegistryObject<Item> BARMAN_SPAWN = ITEMS.register("barman",
            () -> new com.cinematv.item.NpcSpawnItem(com.cinematv.entity.ClubNpc.BARMAN, new Item.Properties()));
    public static final RegistryObject<Item> DANCER_SPAWN = ITEMS.register("dancer",
            () -> new com.cinematv.item.NpcSpawnItem(com.cinematv.entity.ClubNpc.DANCER, new Item.Properties()));

    public static final RegistryObject<Item> CONFIG_TOOL = ITEMS.register("config_tool",
            () -> new com.cinematv.item.ConfigToolItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ENTRY_TICKET = ITEMS.register("entry_ticket",
            () -> new com.cinematv.item.TicketItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SUB_CARD = ITEMS.register("subscription_card",
            () -> new com.cinematv.item.SubscriptionCardItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Block> TICKET_MACHINE = BLOCKS.register("ticket_machine",
            () -> new com.cinematv.block.TicketMachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3f).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 6)));
    public static final RegistryObject<Item> TICKET_MACHINE_ITEM = ITEMS.register("ticket_machine",
            () -> new BlockItem(TICKET_MACHINE.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.cinematv.block.TicketMachineBlockEntity>> TICKET_MACHINE_BE =
            BLOCK_ENTITIES.register("ticket_machine", () -> BlockEntityType.Builder.of(
                    com.cinematv.block.TicketMachineBlockEntity::new, TICKET_MACHINE.get()).build(null));
    public static final RegistryObject<Block> TICKET_SCANNER = BLOCKS.register("ticket_scanner",
            () -> new com.cinematv.block.TicketScannerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(s -> s.getValue(com.cinematv.block.TicketScannerBlock.POWERED) ? 9 : 3)));
    public static final RegistryObject<Item> TICKET_SCANNER_ITEM = ITEMS.register("ticket_scanner",
            () -> new BlockItem(TICKET_SCANNER.get(), new Item.Properties()));
    public static final RegistryObject<Item> MICROPHONE = ITEMS.register("microphone",
            () -> new com.cinematv.item.MicrophoneItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEADSET = ITEMS.register("headset",
            () -> new com.cinematv.item.HeadsetItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Block> MIC_STAND = BLOCKS.register("mic_stand",
            () -> new com.cinematv.block.MicStandBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(1f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> MIC_STAND_ITEM = ITEMS.register("mic_stand",
            () -> new BlockItem(MIC_STAND.get(), new Item.Properties()));
    public static final RegistryObject<Item> SOUND_TOOL = ITEMS.register("sound_tool",
            () -> new com.cinematv.item.SoundToolItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Block> TRUSS = BLOCKS.register("truss", () -> new com.cinematv.block.TrussBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> TRUSS_ITEM = ITEMS.register("truss",
            () -> new BlockItem(TRUSS.get(), new Item.Properties()));
    public static final RegistryObject<Block> TRUSS_JUNCTION = BLOCKS.register("truss_junction", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> TRUSS_JUNCTION_ITEM = ITEMS.register("truss_junction",
            () -> new BlockItem(TRUSS_JUNCTION.get(), new Item.Properties()));

    public static final RegistryObject<Block> VENT_DUCT = BLOCKS.register("vent_duct", () -> new com.cinematv.block.DuctBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> VENT_DUCT_ITEM = ITEMS.register("vent_duct",
            () -> new BlockItem(VENT_DUCT.get(), new Item.Properties()));
    public static final RegistryObject<Block> POLISHED_CONCRETE = BLOCKS.register("polished_concrete", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.8f).requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> POLISHED_CONCRETE_ITEM = ITEMS.register("polished_concrete",
            () -> new BlockItem(POLISHED_CONCRETE.get(), new Item.Properties()));
    public static final RegistryObject<Block> POLISHED_CONCRETE_SLAB = BLOCKS.register("polished_concrete_slab",
            () -> new net.minecraft.world.level.block.SlabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.8f)));
    public static final RegistryObject<Item> POLISHED_CONCRETE_SLAB_ITEM = ITEMS.register("polished_concrete_slab",
            () -> new BlockItem(POLISHED_CONCRETE_SLAB.get(), new Item.Properties()));

    // ---------- Bar : bouteilles, verres, ivresse ----------
    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT, MODID);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> DRUNK = EFFECTS.register("drunk", com.cinematv.drink.Drunk.Effect::new);
    public static final Map<com.cinematv.drink.Drink, RegistryObject<Item>> BOTTLES = new java.util.LinkedHashMap<>();
    static {
        for (com.cinematv.drink.Drink d : com.cinematv.drink.Drink.values())
            BOTTLES.put(d, ITEMS.register("bottle_" + d.id, () -> new com.cinematv.drink.BottleItem(d, new Item.Properties())));
    }
    public static final RegistryObject<Block> GLASS = BLOCKS.register("drink_glass", () -> new com.cinematv.drink.GlassBlock(
            BlockBehaviour.Properties.of().strength(0.2f).sound(SoundType.GLASS).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));
    public static final RegistryObject<Item> GLASS_ITEM = ITEMS.register("drink_glass",
            () -> new com.cinematv.drink.GlassItem(GLASS.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> FLUTE_ITEM = ITEMS.register("champagne_flute",
            () -> new com.cinematv.drink.GlassItem(GLASS.get(), new Item.Properties().stacksTo(16), true));
    public static final RegistryObject<BlockEntityType<com.cinematv.drink.GlassBlockEntity>> GLASS_BE = BLOCK_ENTITIES.register("drink_glass",
            () -> BlockEntityType.Builder.of(com.cinematv.drink.GlassBlockEntity::new, GLASS.get()).build(null));

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("tv", () -> net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
            .title(Component.translatable("itemGroup.cinematv"))
            .icon(() -> new ItemStack(SCREEN_ITEM.get()))
            .displayItems((params, out) -> {
                out.accept(SCREEN_ITEM.get());
                out.accept(TV_ITEM.get());
                out.accept(TV_WALL_ITEM.get());
                TV_MORE_ITEMS.forEach(i -> out.accept(i.get()));
                out.accept(REMOTE.get());
                out.accept(VIDEO_SCREEN_ITEM.get());
                out.accept(CONFIG_TOOL.get());
                out.accept(SOUND_TOOL.get());
                out.accept(MICROPHONE.get());
                out.accept(MIC_STAND_ITEM.get());
                out.accept(HEADSET.get());
                out.accept(TICKET_MACHINE_ITEM.get());
                out.accept(TICKET_SCANNER_ITEM.get());
                out.accept(BARMAN_SPAWN.get());
                out.accept(DANCER_SPAWN.get());
                out.accept(ENTRY_TICKET.get());
                out.accept(SUB_CARD.get());
                out.accept(TRUSS_ITEM.get());
                out.accept(TRUSS_JUNCTION_ITEM.get());
                out.accept(VENT_DUCT_ITEM.get());
                out.accept(POLISHED_CONCRETE_ITEM.get());
                out.accept(POLISHED_CONCRETE_SLAB_ITEM.get());
                out.accept(STAGE_LIGHT_ITEM.get());
                CLUB_ITEMS.values().forEach(i -> out.accept(i.get()));
                BAR_VARIANT_ITEMS.forEach(i -> out.accept(i.get()));
                DECOR_ITEMS.values().forEach(i -> out.accept(i.get()));
                out.accept(GLASS_ITEM.get());
                out.accept(FLUTE_ITEM.get());
                BOTTLES.values().forEach(i -> out.accept(i.get()));
            })
            .build());

    @Override
    public void onInitialize() {
        BLOCKS.register();
        ITEMS.register();
        BLOCK_ENTITIES.register();
        TABS.register();
        EFFECTS.register();
        ENTITIES.register();
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(CLUB_NPC.get(), com.cinematv.entity.ClubNpc.attributes());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(com.cinematv.media.MediaStore::setServer);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            com.cinematv.media.MediaStore.tick();
            com.cinematv.compat.MicRouter.tick(server);
            com.cinematv.shop.Subscriptions.tick(server);
            for (var pl : server.getPlayerList().getPlayers()) com.cinematv.drink.Bladder.tick(pl);
        });

        ClientConfig.SPEC.load("cinematv-client.properties");
        DrunkConfig.SPEC.load("cinematv-common.properties");
        ModNetwork.register();
        // PNJ habillés et coiffés par PersoManager s'il est présent
        com.cinematv.compat.Perso.registerProvider(e -> e instanceof com.cinematv.entity.ClubNpc n ? n.look() : null);
    }

}
