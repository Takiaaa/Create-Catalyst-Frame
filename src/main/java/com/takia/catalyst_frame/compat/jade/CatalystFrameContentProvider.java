package com.takia.catalyst_frame.compat.jade;

import com.takia.catalyst_frame.CatalystFrameBlockEntity;
import com.takia.catalyst_frame.CatalystFrameBlockItem;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * 在 Jade 抬头显示中显示触媒框架内含物的名称，样式与物品工具提示一致（颜色由语言文件控制）。
 */
public class CatalystFrameContentProvider implements IBlockComponentProvider {
    public static final CatalystFrameContentProvider INSTANCE = new CatalystFrameContentProvider();

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof CatalystFrameBlockEntity frame)) {
            return;
        }
        Component content = frame.getContentName();
        if (content != null) {
            tooltip.add(CatalystFrameBlockItem.contentLine(content));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return CatalystFrameJadePlugin.CONTENT;
    }
}