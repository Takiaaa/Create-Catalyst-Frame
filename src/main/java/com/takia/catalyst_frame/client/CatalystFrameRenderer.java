package com.takia.catalyst_frame.client;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerRenderer;
import com.takia.catalyst_frame.CatalystFrame;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;
import com.takia.catalyst_frame.FanCatalystFrameDuctBlock;
import com.takia.catalyst_frame.FanCatalystFramePanelBlock;

import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 触媒框架的内含物渲染：内含物按空腔在三个轴上的尺寸分别缩放后绘制在框架内部的空腔中。
 * 一个框架可以有多个空腔（例如管的四面薄壁各有一片空腔），内含物会在每个空腔中各画一份。
 * 空腔尺寸取自各模型的空腔边界，坐标系为方块内部 0~1 相对坐标。
 * 内含物的绘制逻辑同时供方块实体渲染与物品（物品栏中的触媒框架）渲染复用。
 */
public class CatalystFrameRenderer implements BlockEntityRenderer<CatalystFrameBlockEntity> {
    /** 触媒框架空腔：[2,2,2]~[14,14,14] */
    private static final float[][] FRAME_CAVITY = { box(2.0F, 2.0F, 2.0F, 14.0F, 14.0F, 14.0F) };

    /** 小型触媒框架空腔：[3,3,3]~[13,13,13] */
    private static final float[][] SMALL_FRAME_CAVITY = { box(3.0F, 3.0F, 3.0F, 13.0F, 13.0F, 13.0F) };

    /**
     * 触媒框架板空腔：[2,2,0.9]~[14,14,1.1]。
     * 板体只有 2 像素厚，空腔是夹在板体正中的薄片，内含物需要沿 Z 轴压扁才能填满。
     */
    private static final float[] PANEL_BOX = box(2.0F, 2.0F, 0.9F, 14.0F, 14.0F, 1.1F);

    private static final float[][] PANEL_CAVITY = { PANEL_BOX };

    /**
     * 触媒框架管由四面 2 像素厚的薄壁围成方管，因此它的空腔相当于 4 块触媒框架板的空腔：
     * 每一面薄壁各取一片与板相同的薄片空腔，贴在各自薄壁的中层，内含物在四面分别按各自方向压扁。
     */
    private static final float[][] DUCT_CAVITY = {
            PANEL_BOX,
            box(2.0F, 2.0F, 14.9F, 14.0F, 14.0F, 15.1F),
            box(0.9F, 2.0F, 2.0F, 1.1F, 14.0F, 14.0F),
            box(14.9F, 2.0F, 2.0F, 15.1F, 14.0F, 14.0F),
    };

    /** 方块 → 方块实体类型缓存（值可为 null，用 {@code containsKey} 区分“未查过”与“查过但没有”） */
    private static final Map<Block, BlockEntityType<?>> BLOCK_ENTITY_TYPES = new HashMap<>();

    /** 以 1/16 方块为单位给出空腔范围，返回 [minX,minY,minZ,maxX,maxY,maxZ] 的 0~1 相对坐标 */
    private static float[] box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return new float[] { minX / 16.0F, minY / 16.0F, minZ / 16.0F, maxX / 16.0F, maxY / 16.0F, maxZ / 16.0F };
    }

    public CatalystFrameRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(CatalystFrameBlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float[][] cavities = cavityOf(blockEntity.getBlockState());
        if (cavities == null) {
            return;
        }
        poseStack.pushPose();
        // 板与管在 blockstate 中按朝向/轴向旋转，方块实体渲染器不感知该旋转，需要在此补上
        rotateToModel(blockEntity.getBlockState(), poseStack);
        renderContent(blockEntity.getFluidContent(), blockEntity.getBlockContent(), cavities, blockEntity.getLevel(),
                blockEntity.getBlockPos(), poseStack, bufferSource, packedLight, blockEntity.hashCode());
        poseStack.popPose();
    }

    /**
     * 框架空腔的范围，每个元素是 [minX,minY,minZ,maxX,maxY,maxZ] 的 0~1 相对坐标（模型默认朝向下的坐标）。
     * 返回的数组为共享常量，调用方不可修改；物品渲染与方块实体渲染共用该尺寸。
     */
    @Nullable
    public static float[][] cavityOf(BlockState frameState) {
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME.get())) {
            return FRAME_CAVITY;
        }
        if (frameState.is(CatalystFrame.SMALL_FAN_CATALYST_FRAME.get())) {
            return SMALL_FRAME_CAVITY;
        }
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME_PANEL.get())) {
            return PANEL_CAVITY;
        }
        if (frameState.is(CatalystFrame.FAN_CATALYST_FRAME_DUCT.get())) {
            return DUCT_CAVITY;
        }
        return null;
    }

    /**
     * 让渲染坐标系与模型对齐。板在 blockstate 中通过 facing 对应的 x/y 旋转对齐朝向（默认模型朝南），
     * 管通过 axis 对应的 x/y 旋转对齐轴向（默认模型沿 Y 轴），这里用同一组旋转绕方块中心转一次，
     * 空腔才会落在薄壁内部。旋转直接复用原版的 {@link BlockModelRotation}，与模型烘焙时的变换完全一致。
     */
    private static void rotateToModel(BlockState frameState, PoseStack poseStack) {
        int xDegrees = 0;
        int yDegrees = 0;
        if (frameState.getBlock() instanceof FanCatalystFramePanelBlock) {
            switch (frameState.getValue(FanCatalystFramePanelBlock.FACING)) {
                case NORTH -> yDegrees = 180;
                case EAST -> yDegrees = 270;
                case WEST -> yDegrees = 90;
                case UP -> xDegrees = 90;
                case DOWN -> xDegrees = 270;
                default -> {
                }
            }
        } else if (frameState.getBlock() instanceof FanCatalystFrameDuctBlock) {
            switch (frameState.getValue(RotatedPillarBlock.AXIS)) {
                case X -> {
                    xDegrees = 90;
                    yDegrees = 90;
                }
                case Z -> xDegrees = 90;
                default -> {
                }
            }
        }
        if (xDegrees == 0 && yDegrees == 0) {
            return;
        }
        BlockModelRotation rotation = BlockModelRotation.by(xDegrees, yDegrees);
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(rotation.getRotation().getLeftRotation());
        poseStack.translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * 在每个空腔中绘制一份内含物。
     * level 为世界上下文，pos 为方块位置；pos 为 null 表示物品渲染（例如物品栏），
     * 此时没有世界上下文可供逐面光照计算，内含方块退化为物品式的统一光照。
     */
    public static void renderContent(FluidStack fluid, @Nullable BlockState content, float[][] cavities,
            @Nullable Level level, @Nullable BlockPos pos, PoseStack poseStack, MultiBufferSource bufferSource,
            int packedLight, int seed) {
        if (!fluid.isEmpty()) {
            // 流体按静止流体的贴图绘制成与各空腔等大的方块，自带亮度与着色处理
            int light = lightOfFluid(fluid, level, pos, packedLight);
            for (float[] cavity : cavities) {
                NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(fluid, cavity[0], cavity[1], cavity[2],
                        cavity[3], cavity[4], cavity[5], bufferSource, poseStack, light, true, true);
            }
            return;
        }
        if (content == null || content.isAir()) {
            return;
        }
        int light = lightOfContent(content, level, pos, packedLight);
        for (float[] cavity : cavities) {
            poseStack.pushPose();
            // 内含方块按空腔在三个轴上的尺寸分别缩放（板的薄片空腔因此被压扁），再平移到空腔中心
            poseStack.translate((cavity[0] + cavity[3]) / 2.0F, (cavity[1] + cavity[4]) / 2.0F,
                    (cavity[2] + cavity[5]) / 2.0F);
            poseStack.scale(cavity[3] - cavity[0], cavity[4] - cavity[1], cavity[5] - cavity[2]);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            renderContentBlock(content, level, pos, poseStack, bufferSource, light);
            renderBlazeBurnerBlaze(content, level, poseStack, bufferSource, seed);
            poseStack.popPose();
        }
    }

    /**
     * 内含方块自身的亮度。直接复用原版的 {@link LevelRenderer#getLightColor}：
     * 它会把方块自身的发光等级并入方块光，营火、荧石这类自发光内容物才不会跟着框架所在位置的亮度一起变暗，
     * 否则在夜里看起来就像整块内容物都被罩在阴影里。物品渲染没有世界上下文，沿用物品统一光照。
     */
    private static int lightOfContent(BlockState content, @Nullable Level level, @Nullable BlockPos pos,
            int packedLight) {
        if (level == null || pos == null) {
            return packedLight;
        }
        return LevelRenderer.getLightColor(level, content, pos);
    }

    /** 流体内容物的亮度，同样要把流体自身的光照等级（例如岩浆 15）并入方块光 */
    private static int lightOfFluid(FluidStack fluid, @Nullable Level level, @Nullable BlockPos pos,
            int packedLight) {
        if (level == null || pos == null) {
            return packedLight;
        }
        int sky = level.getBrightness(LightLayer.SKY, pos);
        int block = Math.max(level.getBrightness(LightLayer.BLOCK, pos), fluid.getFluidType().getLightLevel(fluid));
        return LightTexture.pack(block, sky);
    }

    /**
     * 绘制内含方块。世界与物品统一走 {@link ModelBlockRenderer#renderModel}：
     * 该通道既不做环境光遮蔽，也不按面朝向做方向性明暗，内含物因此保持通体亮度。
     * 之前世界渲染用的 {@link ModelBlockRenderer#tesselateWithoutAO} 虽然关闭了环境光遮蔽，
     * 但内部仍会通过 {@code level.getShade} 把侧面与底面压暗，看起来就是一层阴影。
     */
    private static void renderContentBlock(BlockState content, @Nullable Level level, @Nullable BlockPos pos,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        if (content.getRenderShape() != RenderShape.MODEL) {
            renderBlockEntityContent(content, level, pos, poseStack, bufferSource, packedLight);
            return;
        }
        // 与 renderSingleBlock 一致地取方块染色，让草方块这类带 tint 的内容物颜色正确
        int tint = Minecraft.getInstance().getBlockColors().getColor(content, level, pos, 0);
        float red = (tint >> 16 & 0xFF) / 255.0F;
        float green = (tint >> 8 & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        ModelBlockRenderer modelRenderer = dispatcher.getModelRenderer();
        BakedModel model = dispatcher.getBlockModel(content);
        for (RenderType renderType : model.getRenderTypes(content, RandomSource.create(42L), ModelData.EMPTY)) {
            modelRenderer.renderModel(poseStack.last(),
                    bufferSource.getBuffer(RenderTypeHelper.getEntityRenderType(renderType, false)), content, model,
                    red, green, blue, packedLight, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, renderType);
        }
    }

    /**
     * 头颅、箱子、告示牌、床这类方块没有方块模型，外观完全由方块实体渲染器绘制
     * （渲染形状为 {@link RenderShape#INVISIBLE} 或 {@link RenderShape#ENTITYBLOCK_ANIMATED}）。
     * 这里按内含方块状态临时构造一个方块实体，交给原版渲染器绘制，内含物才不会是一片空白。
     * 只处理非 MODEL 形状：MODEL 形状的方块已有模型，再叠加方块实体渲染器会重复绘制，
     * 甚至把信标光束这类跨方块的效果画进框架里。
     */
    private static void renderBlockEntityContent(BlockState content, @Nullable Level level, @Nullable BlockPos pos,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        BlockEntityType<?> type = blockEntityTypeOf(content);
        if (type == null) {
            return;
        }
        BlockEntity blockEntity = type.create(pos != null ? pos : BlockPos.ZERO, content);
        if (blockEntity == null) {
            return;
        }
        if (level != null) {
            blockEntity.setLevel(level);
        }
        BlockEntityRenderer<BlockEntity> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher()
                .getRenderer(blockEntity);
        if (renderer == null) {
            return;
        }
        // 内含物没有真正的动画状态，部分进度统一取 0
        renderer.render(blockEntity, 0.0F, poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY);
    }

    /** 查找方块对应的方块实体类型，结果按方块缓存，避免每帧遍历注册表 */
    @Nullable
    private static BlockEntityType<?> blockEntityTypeOf(BlockState content) {
        Block block = content.getBlock();
        if (BLOCK_ENTITY_TYPES.containsKey(block)) {
            return BLOCK_ENTITY_TYPES.get(block);
        }
        BlockEntityType<?> found = null;
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            if (type.isValid(content)) {
                found = type;
                break;
            }
        }
        BLOCK_ENTITY_TYPES.put(block, found);
        return found;
    }

    /**
     * 烈焰人燃烧室的方块模型（blaze_cage.obj）只包含铁笼本体，其中的烈焰人由方块实体渲染器单独绘制。
     * 因此作为内容物时也要补上这一层，否则只会看到一个空笼子。
     */
    private static void renderBlazeBurnerBlaze(BlockState content, @Nullable Level level, PoseStack poseStack,
            MultiBufferSource bufferSource, int seed) {
        if (!(content.getBlock() instanceof BlazeBurnerBlock)) {
            return;
        }
        BlazeBurnerBlock.HeatLevel heatLevel = BlazeBurnerBlock.getHeatLevelOf(content);
        if (heatLevel == BlazeBurnerBlock.HeatLevel.NONE) {
            return;
        }
        // 直接复用 Create 自己的绘制逻辑，SMOULDERING 对应 BLAZE_INERT（蜷缩的烈焰人）模型
        BlazeBurnerRenderer.renderShared(poseStack, null, bufferSource, level, content, heatLevel, 0.0F, 0.0F,
                heatLevel.isAtLeast(BlazeBurnerBlock.HeatLevel.FADING), false, null, seed);
    }
}