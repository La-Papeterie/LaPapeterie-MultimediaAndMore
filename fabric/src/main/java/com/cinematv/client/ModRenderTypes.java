package com.cinematv.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Lumière additive comme RenderType.lightning(), mais SANS écriture dans le tampon de profondeur :
 * un faisceau ne masque plus les joueurs ni les entités qui passent derrière.
 */
public final class ModRenderTypes extends RenderType {
    private static final RenderType GLOW = create("cinematv_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            1536, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setWriteMaskState(COLOR_WRITE)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setOutputState(WEATHER_TARGET)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    public static RenderType glow() {
        return GLOW;
    }

    private ModRenderTypes(String name, VertexFormat fmt, VertexFormat.Mode mode, int size, boolean crumb, boolean sort,
                           Runnable setup, Runnable clear) {
        super(name, fmt, mode, size, crumb, sort, setup, clear);
    }
}
