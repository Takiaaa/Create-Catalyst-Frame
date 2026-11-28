package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.takia.catalyst_frame.FanCatalystTags;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * 触媒探测期间把探测位置伪装成待判定的方块，使依赖 {@code level.getBlockState} 的判定逻辑
 * 能在世界外“看到”框架内含物；方块实体始终为空，避免探测触发区块生成或真实方块实体查询。
 * 非探测期间直接返回原版逻辑。
 */
@Mixin(Level.class)
public abstract class LevelMixin {
    /**
     * 这几个方法在游戏里调用量极大，因此每个注入点只做一次 {@link FanCatalystTags#probe()} 读取：
     * 它既是探测开关（未探测时为 null），也直接给出伪装数据，省掉一次 volatile 读取与空判断。
     */
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void catalystFrame$probeBlockState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        FanCatalystTags.Probe probe = FanCatalystTags.probe();
        if (probe != null && probe.pos().equals(pos)) {
            cir.setReturnValue(probe.state());
        }
    }

    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void catalystFrame$probeFluidState(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        FanCatalystTags.Probe probe = FanCatalystTags.probe();
        if (probe != null && probe.pos().equals(pos)) {
            cir.setReturnValue(probe.fluidState());
        }
    }

    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void catalystFrame$probeBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        FanCatalystTags.Probe probe = FanCatalystTags.probe();
        if (probe != null && probe.pos().equals(pos)) {
            cir.setReturnValue(null);
        }
    }
}