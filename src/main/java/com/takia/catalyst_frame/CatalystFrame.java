package com.takia.catalyst_frame;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(CatalystFrame.MODID)
public class CatalystFrame {
    public static final String MODID = "catalyst_frame";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);

    // 地图上显示的颜色：0xE4B763（占用原版预留的空闲 ID 62）
    public static final MapColor CATALYST_FRAME_MAP_COLOR = new MapColor(62, 0xE4B763);

    // 触媒框架：无方向性
    public static final RegistryObject<Block> FAN_CATALYST_FRAME = BLOCKS.register("fan_catalyst_frame", () -> new FrameBlock(frameProperties(), FrameShapes.FRAME));
    public static final RegistryObject<BlockItem> FAN_CATALYST_FRAME_ITEM = ITEMS.register("fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 小型触媒框架：无方向性
    public static final RegistryObject<Block> SMALL_FAN_CATALYST_FRAME = BLOCKS.register("small_fan_catalyst_frame", () -> new FrameBlock(frameProperties(), FrameShapes.SMALL_FRAME));
    public static final RegistryObject<BlockItem> SMALL_FAN_CATALYST_FRAME_ITEM = ITEMS.register("small_fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(SMALL_FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 幽灵触媒框架：与触媒框架同尺寸，但碰撞箱为空，实体可以自由穿过
    public static final RegistryObject<Block> BODILESS_FAN_CATALYST_FRAME = BLOCKS.register("bodiless_fan_catalyst_frame",
            () -> new FrameBlock(frameProperties(), FrameShapes.FRAME, false));
    public static final RegistryObject<BlockItem> BODILESS_FAN_CATALYST_FRAME_ITEM = ITEMS.register("bodiless_fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(BODILESS_FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 触媒框架板：六个朝向，模型默认朝南
    public static final RegistryObject<FanCatalystFramePanelBlock> FAN_CATALYST_FRAME_PANEL = BLOCKS.register("fan_catalyst_frame_panel", () -> new FanCatalystFramePanelBlock(frameProperties()));
    public static final RegistryObject<BlockItem> FAN_CATALYST_FRAME_PANEL_ITEM = ITEMS.register("fan_catalyst_frame_panel",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME_PANEL.get(), new Item.Properties()));

    // 触媒框架管：沿 X/Y/Z 轴延伸，模型默认为 Y 轴方向
    public static final RegistryObject<FanCatalystFrameDuctBlock> FAN_CATALYST_FRAME_DUCT = BLOCKS.register("fan_catalyst_frame_duct", () -> new FanCatalystFrameDuctBlock(frameProperties()));
    public static final RegistryObject<BlockItem> FAN_CATALYST_FRAME_DUCT_ITEM = ITEMS.register("fan_catalyst_frame_duct",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME_DUCT.get(), new Item.Properties()));

    // 五种触媒框架共用同一个方块实体类型，用于保存内含的方块或流体
    public static final RegistryObject<BlockEntityType<CatalystFrameBlockEntity>> CATALYST_FRAME_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
            "catalyst_frame", () -> BlockEntityType.Builder.of(CatalystFrameBlockEntity::create,
                    FAN_CATALYST_FRAME.get(),
                    SMALL_FAN_CATALYST_FRAME.get(),
                    BODILESS_FAN_CATALYST_FRAME.get(),
                    FAN_CATALYST_FRAME_PANEL.get(),
                    FAN_CATALYST_FRAME_DUCT.get()).build(null));

    // 创造物品标签页“触媒框架”，位于战斗标签页之后
    public static final RegistryObject<CreativeModeTab> CATALYST_FRAME_TAB = CREATIVE_MODE_TABS.register("creative_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.catalyst_frame"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> FAN_CATALYST_FRAME_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(FAN_CATALYST_FRAME_ITEM.get());
                output.accept(SMALL_FAN_CATALYST_FRAME_ITEM.get());
                output.accept(FAN_CATALYST_FRAME_PANEL_ITEM.get());
                output.accept(FAN_CATALYST_FRAME_DUCT_ITEM.get());
                output.accept(BODILESS_FAN_CATALYST_FRAME_ITEM.get());
            }).build());

    private static BlockBehaviour.Properties frameProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(CATALYST_FRAME_MAP_COLOR)
                .sound(SoundType.METAL)
                .strength(1.0F, 6.0F)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    public CatalystFrame() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        // 数据包/标签重载后丢弃已探测的触媒标签，让框架重新按最新的鼓风机判定逻辑解析
        MinecraftForge.EVENT_BUS.addListener(CatalystFrame::onTagsUpdated);
        DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> CatalystFrameClient.init(modEventBus));
    }

    private static void onTagsUpdated(TagsUpdatedEvent event) {
        FanCatalystTags.invalidate();
    }
}