package com.takia.catalyst_frame.compat.jade;

import com.takia.catalyst_frame.FanCatalystFrameDuctBlock;
import com.takia.catalyst_frame.FanCatalystFramePanelBlock;
import com.takia.catalyst_frame.FrameBlock;

import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade 集成入口：Jade 扫描到 {@link WailaPlugin} 注解后自动加载，无需额外配置。
 */
@WailaPlugin(CatalystFrameJadePlugin.MODID)
public class CatalystFrameJadePlugin implements IWailaPlugin {
    public static final String MODID = "catalyst_frame";

    /** 内含物提示的提供者 ID */
    public static final ResourceLocation CONTENT = ResourceLocation.fromNamespaceAndPath(MODID, "content");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(CatalystFrameContentProvider.INSTANCE, FrameBlock.class);
        registration.registerBlockComponent(CatalystFrameContentProvider.INSTANCE, FanCatalystFramePanelBlock.class);
        registration.registerBlockComponent(CatalystFrameContentProvider.INSTANCE, FanCatalystFrameDuctBlock.class);
    }
}