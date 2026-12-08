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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(CatalystFrame.MODID)
public class CatalystFrame {
    public static final String MODID = "catalyst_frame";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    // 地图上显示的颜色：0xE4B763（占用原版预留的空闲 ID 62）
    public static final MapColor CATALYST_FRAME_MAP_COLOR = new MapColor(62, 0xE4B763);

    // 触媒框架：无方向性
    public static final DeferredBlock<Block> FAN_CATALYST_FRAME = BLOCKS.register("fan_catalyst_frame", () -> new FrameBlock(frameProperties(), FrameShapes.FRAME));
    public static final DeferredItem<BlockItem> FAN_CATALYST_FRAME_ITEM = ITEMS.register("fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 小型触媒框架：无方向性
    public static final DeferredBlock<Block> SMALL_FAN_CATALYST_FRAME = BLOCKS.register("small_fan_catalyst_frame", () -> new FrameBlock(frameProperties(), FrameShapes.SMALL_FRAME));
    public static final DeferredItem<BlockItem> SMALL_FAN_CATALYST_FRAME_ITEM = ITEMS.register("small_fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(SMALL_FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 幽灵触媒框架：与触媒框架同尺寸，但碰撞箱为空，实体可以自由穿过
    public static final DeferredBlock<Block> BODILESS_FAN_CATALYST_FRAME = BLOCKS.register("bodiless_fan_catalyst_frame",
            () -> new FrameBlock(frameProperties(), FrameShapes.FRAME, false));
    public static final DeferredItem<BlockItem> BODILESS_FAN_CATALYST_FRAME_ITEM = ITEMS.register("bodiless_fan_catalyst_frame",
            () -> new CatalystFrameBlockItem(BODILESS_FAN_CATALYST_FRAME.get(), new Item.Properties()));

    // 触媒框架板：六个朝向，模型默认朝南
    public static final DeferredBlock<FanCatalystFramePanelBlock> FAN_CATALYST_FRAME_PANEL = BLOCKS.register("fan_catalyst_frame_panel", () -> new FanCatalystFramePanelBlock(frameProperties()));
    public static final DeferredItem<BlockItem> FAN_CATALYST_FRAME_PANEL_ITEM = ITEMS.register("fan_catalyst_frame_panel",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME_PANEL.get(), new Item.Properties()));

    // 触媒框架管：沿 X/Y/Z 轴延伸，模型默认为 Y 轴方向
    public static final DeferredBlock<FanCatalystFrameDuctBlock> FAN_CATALYST_FRAME_DUCT = BLOCKS.register("fan_catalyst_frame_duct", () -> new FanCatalystFrameDuctBlock(frameProperties()));
    public static final DeferredItem<BlockItem> FAN_CATALYST_FRAME_DUCT_ITEM = ITEMS.register("fan_catalyst_frame_duct",
            () -> new CatalystFrameBlockItem(FAN_CATALYST_FRAME_DUCT.get(), new Item.Properties()));

    // 五种触媒框架共用同一个方块实体类型，用于保存内含的方块或流体
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CatalystFrameBlockEntity>> CATALYST_FRAME_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
            "catalyst_frame", () -> BlockEntityType.Builder.of(CatalystFrameBlockEntity::create,
                    FAN_CATALYST_FRAME.get(),
                    SMALL_FAN_CATALYST_FRAME.get(),
                    BODILESS_FAN_CATALYST_FRAME.get(),
                    FAN_CATALYST_FRAME_PANEL.get(),
                    FAN_CATALYST_FRAME_DUCT.get()).build(null));

    // 创造物品标签页“触媒框架”，位于战斗标签页之后
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CATALYST_FRAME_TAB = CREATIVE_MODE_TABS.register("creative_tab", () -> CreativeModeTab.builder()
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

    public CatalystFrame(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        // 数据包/标签重载后丢弃已探测的触媒标签，让框架重新按最新的鼓风机判定逻辑解析
        NeoForge.EVENT_BUS.addListener(CatalystFrame::onTagsUpdated);
    }

    private static void onTagsUpdated(TagsUpdatedEvent event) {
        FanCatalystTags.invalidate();
    }
}