package com.minephone.skills;

import com.minephone.reg.RegistryObject;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;

import static com.minephone.MinePhone.BLOCKS;
import static com.minephone.MinePhone.BLOCK_ENTITIES;
import static com.minephone.MinePhone.ITEMS;

/** Blocs et objets des compétences : salle de sport, toilettes, pupitre, livres de savoir, haltères. */
public final class Skills {
    private Skills() {}

    /** Onglets créatifs : « Compétence » (livres, école, besoins) et « Sport » (salle de sport). */
    public static final List<RegistryObject<Item>> SKILL_TAB = new ArrayList<>(), SPORT_TAB = new ArrayList<>();

    private static RegistryObject<Block> block(String id, List<RegistryObject<Item>> tab, java.util.function.Supplier<Block> b) {
        RegistryObject<Block> r = BLOCKS.register(id, b);
        tab.add(ITEMS.register(id, () -> new BlockItem(r.get(), new Item.Properties())));
        return r;
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(2f).noOcclusion();
    }

    public static final RegistryObject<Block> TREADMILL = block("tapis_de_course", SPORT_TAB, () -> new GymBlock(metal(), "treadmill"));
    public static final RegistryObject<Block> PUNCHING_BAG = block("sac_de_frappe", SPORT_TAB, () -> new GymBlock(metal(), "bag"));
    public static final RegistryObject<Block> PULLUP = block("barre_de_traction", SPORT_TAB, () -> new GymBlock(metal(), "pullup"));
    public static final RegistryObject<Block> TOILET = block("toilettes", SKILL_TAB,
            () -> new ToiletBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.5f).noOcclusion()));
    public static final RegistryObject<Block> DESK = block("pupitre", SKILL_TAB,
            () -> new DeskBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f).noOcclusion()));

    public static final RegistryObject<Block> BENCH = block("banc_de_musculation", SPORT_TAB, () -> new GymBlock(metal(), "bench"));
    public static final RegistryObject<Block> LED_HEX = block("panneau_led_hexagonal", SPORT_TAB, () -> new LightPanelBlock(light(), true));
    public static final RegistryObject<Block> LED_SPOT = block("spot_led", SPORT_TAB, () -> new LightPanelBlock(light(), false));

    private static BlockBehaviour.Properties light() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5f).noOcclusion().noCollission().lightLevel(st -> 15);
    }

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<GymBlock.Entity>> GYM_BE = BLOCK_ENTITIES.register("appareil_sport",
            () -> BlockEntityType.Builder.of(GymBlock.Entity::new, TREADMILL.get(), PUNCHING_BAG.get(), PULLUP.get(), BENCH.get()).build(null));

    public static final RegistryObject<Item> DUMBBELLS = item("halteres", SPORT_TAB, () -> new DumbbellItem(new Item.Properties().stacksTo(1)));

    /** id, titre, résumé. */
    public static final String[][] BOOKS = {
            {"livre_mathematiques", "Mathématiques", "Calcul, géométrie et logique."},
            {"livre_sciences", "Sciences", "Physique, chimie et biologie."},
            {"livre_histoire", "Histoire", "Des premiers villages aux grandes cités."},
            {"livre_geographie", "Géographie", "Biomes, climats et cartes du monde."},
            {"livre_litterature", "Littérature", "Grands romans et poèmes."},
            {"livre_langues", "Langues", "Apprendre à parler aux villageois."},
            {"livre_droit", "Droit", "Lois de la ville, droits et devoirs."},
            {"livre_economie", "Économie", "Argent, banque et commerce."},
            {"livre_informatique", "Informatique", "Ordinateurs, réseaux et programmation."},
            {"livre_medecine", "Médecine", "Le corps humain et les premiers secours."}};

    static {
        for (String[] b : BOOKS) item(b[0], SKILL_TAB, () -> new KnowledgeBookItem(new Item.Properties().stacksTo(1), b[1], b[2]));
    }

    private static RegistryObject<Item> item(String id, List<RegistryObject<Item>> tab, java.util.function.Supplier<Item> i) {
        RegistryObject<Item> r = ITEMS.register(id, i);
        tab.add(r);
        return r;
    }

    public static final RegistryObject<net.minecraft.world.item.CreativeModeTab> SKILL_GROUP = com.minephone.MinePhone.TABS.register("competence",
            () -> net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder().title(net.minecraft.network.chat.Component.literal("Compétence"))
                    .icon(() -> new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(new net.minecraft.resources.ResourceLocation("multimedia", "livre_sciences"))))
                    .displayItems((p, out) -> SKILL_TAB.forEach(i -> out.accept(i.get()))).build());
    public static final RegistryObject<net.minecraft.world.item.CreativeModeTab> SPORT_GROUP = com.minephone.MinePhone.TABS.register("sport",
            () -> net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder().title(net.minecraft.network.chat.Component.literal("Sport"))
                    .icon(() -> new net.minecraft.world.item.ItemStack(DUMBBELLS.get()))
                    .displayItems((p, out) -> SPORT_TAB.forEach(i -> out.accept(i.get()))).build());

    public static void init() {}
}
