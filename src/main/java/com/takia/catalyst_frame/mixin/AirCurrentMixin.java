package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.takia.catalyst_frame.CatalystFrameBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 让鼓风机的气流在遇到触媒框架时使用框架内含物对应的处理类型，
 * 而不是直接检测框架方块自身的标签。
 */
@Mixin(AirCurrent.class)
public abstract class AirCurrentMixin {
    @Redirect(method = { "rebuild", "findAffectedHandlers" }, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;getAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;"))
    private static FanProcessingType catalystFrame$getProcessingType(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof CatalystFrameBlockEntity frame) {
            FanProcessingType type = frame.getProcessingType();
            if (type != null) {
                return type;
            }
        }
        return FanProcessingType.getAt(level, pos);
    }
}