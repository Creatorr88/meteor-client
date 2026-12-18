/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.utils.render.postprocess;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import meteordevelopment.meteorclient.MixinPlugin;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.jspecify.annotations.NonNull;

import java.nio.ByteBuffer;

public class OutlineUniforms {
    private static final int UNIFORM_SIZE = new Std140SizeCalculator()
        .putInt()
        .putFloat()
        .putInt()
        .putFloat()
        .putFloat()
        .putFloat()
        .get();

    private static final DynamicGpuDataStorage<Data> STORAGE = new DynamicGpuDataStorageMapped<>("Meteor - Outline UBO", UNIFORM_SIZE, GpuBuffer.USAGE_UNIFORM, 16);

    public static void flipFrame() {
        STORAGE.endFrame();
    }

    public static GpuBufferSlice write(int width, float fillOpacity, int shapeMode, float glowMultiplier) {
        // Rendering backbone: central quality preset caps the outline search
        // radius (performance) and feeds glow softness + gradient strength
        // into the outline shader. Quality Off = stock behaviour.
        Config config = Config.get();
        float softness = 0;
        float gradient = 0;
        if (config != null && config.renderQuality.get().enabled()) {
            width = Math.min(width, config.renderQuality.get().outlineWidthCap);
            // Iris shader packs already run a heavy post chain; cap the
            // outline search radius so the glow stays cheap alongside them.
            if (MixinPlugin.isIrisPresent && RenderUtils.isShaderPackInUse()) width = Math.min(width, 4);
            softness = config.glowSoftness.get().floatValue();
            if (config.gradientFills.get()) gradient = config.gradientStrength.get().floatValue();
        }
        return STORAGE.writeData(new Data(width, fillOpacity, shapeMode, glowMultiplier, softness, gradient));
    }

    private record Data(int width, float fillOpacity, int shapeMode,
                        float glowMultiplier, float softness, float gradient) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer)
                .putInt(width)
                .putFloat(fillOpacity)
                .putInt(shapeMode)
                .putFloat(glowMultiplier)
                .putFloat(softness)
                .putFloat(gradient);
        }
    }
}
