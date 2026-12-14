package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 让触媒框架的内含物决定气流类型。
 *
 * <p>Create 中「某个位置属于哪种鼓风机处理类型」只有 {@code FanProcessingType#getAt} 这一个入口，
 * 原版鼓风机的气流重建与物流处理器查找都经由它查询。因此这里直接改写该方法本身，
 * 而不是逐个拦截调用点：任何走 {@code getAt} 的气流实现（包括第三方鼓风机自行构建气流段的情况）
 * 都会自动看到框架内含物的类型，无需对方额外适配。
 *
 * <p>目标是接口，因此 mixin 本身也必须是接口。
 */
@Mixin(FanProcessingType.class)
public interface FanProcessingTypeMixin {
    @Inject(method = "getAt", at = @At("HEAD"), cancellable = true)
    private static void catalystFrame$getAt(Level level, BlockPos pos, CallbackInfoReturnable<FanProcessingType> cir) {
        if (level.getBlockEntity(pos) instanceof CatalystFrameBlockEntity frame) {
            FanProcessingType type = frame.getProcessingType();
            if (type != null) {
                cir.setReturnValue(type);
            }
        }
    }
}
