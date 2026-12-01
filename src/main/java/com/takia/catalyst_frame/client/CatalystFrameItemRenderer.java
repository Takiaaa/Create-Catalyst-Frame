package com.takia.catalyst_frame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.item.render.CustomRenderedItemModel;
import com.simibubi.create.foundation.item.render.CustomRenderedItemModelRenderer;
import com.simibubi.create.foundation.item.render.PartialItemModelRenderer;
import com.takia.catalyst_frame.CatalystFrame;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 触媒框架物品的渲染：先绘制框架本身，再复用方块实体渲染的内容物逻辑，
 * 使物品栏、手持与掉落物中的触媒框架也能看出内含的方块或流体。
 * 通过 Create 的自定义物品模型体系注册后，物品模型会被替换为可自定义渲染的包装模型。
 */
public class CatalystFrameItemRenderer extends CustomRenderedItemModelRenderer {
    /** 物品没有世界上下文，烈焰人动画使用固定的随机偏移 */
    private static final int ITEM_RENDER_SEED = 0;

    @Override
    protected void render(ItemStack stack, CustomRenderedItemModel model, PartialItemModelRenderer renderer,
            ItemDisplayContext transformType, PoseStack poseStack, MultiBufferSource bufferSource, int light,
            int overlay) {
        // 幽灵触媒框架的贴图带半透明像素，必须走半透明通道才能保留透光效果。
        // 半透明通道会写入深度，因此先画内含物、再画框架本体，玻璃才会以混合方式盖在内含物之上，
        // 这与世界中「方块实体先画、地形半透明层后画」的顺序一致；镂空框架则先画本体。
        boolean bodiless = stack.is(CatalystFrame.BODILESS_FAN_CATALYST_FRAME_ITEM.get());
        if (!bodiless) {
            renderer.render(model.getOriginalModel(), Sheets.cutoutBlockSheet(), light);
        }
        renderContent(stack, poseStack, bufferSource, light);
        if (bodiless) {
            renderer.render(model.getOriginalModel(), Sheets.translucentItemSheet(), light);
        }
    }

    /** 复用方块实体渲染的内容物逻辑，使物品栏、手持与掉落物中的触媒框架也能看出内含的方块或流体 */
    private static void renderContent(ItemStack stack, PoseStack poseStack, MultiBufferSource bufferSource, int light) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return;
        }
        float[][] cavities = CatalystFrameRenderer.cavityOf(blockItem.getBlock().defaultBlockState());
        if (cavities == null) {
            return;
        }
        RegistryAccess registries = registries();
        if (registries == null) {
            return;
        }
        BlockState content = CatalystFrameBlockEntity.getBlockContent(stack, registries);
        FluidStack fluid = CatalystFrameBlockEntity.getFluidContent(stack, registries);
        poseStack.pushPose();
        // 物品模型以方块中心为原点绘制，内含物渲染以方块角落为原点，因此需要先回退半格
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        CatalystFrameRenderer.renderContent(fluid, content, cavities, null, null, poseStack, bufferSource, light,
                ITEM_RENDER_SEED);
        poseStack.popPose();
    }

    /** 物品数据中的方块状态与流体都需要注册表才能解析，注册表取自当前世界 */
    private static RegistryAccess registries() {
        return Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.registryAccess();
    }
}