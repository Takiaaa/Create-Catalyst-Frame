package com.takia.catalyst_frame;

import java.util.List;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import com.takia.catalyst_frame.client.CatalystFrameItemRenderer;

/**
 * 触媒框架类方块的物品形式：内含物随物品保存，并在工具提示中显示内含物名称。
 */
public class CatalystFrameBlockItem extends BlockItem {
    /** 内含物工具提示的语言键，参数为内含物的显示名称 */
    public static final String TOOLTIP_CONTENT = "tooltip.catalyst_frame.content";

    public CatalystFrameBlockItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    /**
     * 物品形式的内容物渲染：五种触媒框架物品使用同一个自定义渲染器实现。
     * {@link SimpleCustomRenderer#create} 同时将物品登记到 Create 的自定义物品模型体系中，
     * 使物品模型被替换为可供自定义渲染的包装模型。
     */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SimpleCustomRenderer.create(this, new CatalystFrameItemRenderer()));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        Component content = CatalystFrameBlockEntity.getContentName(stack);
        if (content != null) {
            tooltip.add(contentLine(content));
        }
    }

    /**
     * 内含物提示行：前缀的文字与颜色由语言文件控制，内含物名称统一为 §6 金色。
     * 名称无法由语言文件着色（§ 只在同一文本片段内生效，而 %s 参数是独立片段）。
     */
    public static Component contentLine(Component content) {
        return Component.translatable(TOOLTIP_CONTENT, content.copy().withStyle(ChatFormatting.GOLD));
    }

    /** 创造模式中键取方块时，把方块实体的内含物一并复制到物品上 */
    public static ItemStack withContent(ItemStack stack, BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof CatalystFrameBlockEntity frame) {
            frame.saveToItem(stack);
        }
        return stack;
    }

    /**
     * 中键取方块的物品栈：普通中键只取框架本体，潜行中键才把内含物一并复制到物品上，
     * 便于在创造模式中分别取得空框架与带内含物的框架。
     */
    public static ItemStack cloneStack(ItemStack stack, BlockGetter level, BlockPos pos, @Nullable Player player) {
        return player != null && player.isShiftKeyDown() ? withContent(stack, level, pos) : stack;
    }
}