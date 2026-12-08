package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.takia.catalyst_frame.FanCatalystTags;
import com.tterrag.registrate.util.entry.BlockEntry;

import net.minecraft.world.level.block.state.BlockState;

/**
 * 部分处理类型（如 Fluid Logistics 的雪傀儡冷冻室）不使用标签，而是在 {@code isValidAt} 中
 * 通过 {@link BlockEntry#has(BlockState)} 直接比对方块。探测时框架会把探测位置伪装成待判定的方块，
 * 因此这里只在比对成功（返回真）时记录，避免把判定逻辑中顺带查询的其它方块误当成触媒。
 */
@Mixin(BlockEntry.class)
public abstract class BlockEntryMixin {
    @Shadow(remap = false)
    public abstract BlockState getDefaultState();

    @Inject(method = "has", at = @At("RETURN"), remap = false)
    private void catalystFrame$recordComparedBlock(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            FanCatalystTags.recordBlock(this.getDefaultState().getBlock());
        }
    }
}