/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.world.Dir;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public class Renderer3D {
    public final MeshBuilder lines;
    public final MeshBuilder triangles;
    private final RenderPipeline linesPipeline;
    private final RenderPipeline trianglesPipeline;

    public Renderer3D(RenderPipeline lines, RenderPipeline triangles) {
        this.lines = new MeshBuilder(lines);
        this.triangles = new MeshBuilder(triangles);
        this.linesPipeline = lines;
        this.trianglesPipeline = triangles;
    }

    public void begin() {
        lines.begin();
        triangles.begin();
    }

    public void render(PoseStack matrices) {
        MeshRenderer.begin()
            .attachments(Minecraft.getInstance().gameRenderer.mainRenderTarget())
            .pipeline(linesPipeline)
            .mesh(lines, matrices)
            .end();

        MeshRenderer.begin()
            .attachments(Minecraft.getInstance().gameRenderer.mainRenderTarget())
            .pipeline(trianglesPipeline)
            .mesh(triangles, matrices)
            .end();
    }

    // Gradient fills (rendering backbone; Config -> Rendering)

    private static double gradientStrength() {
        Config config = Config.get();
        if (config == null || !config.renderQuality.get().enabled() || !config.gradientFills.get()) return 0;
        return config.gradientStrength.get();
    }

    private static Color gradientColor(Color color, double brightness, double alphaScale) {
        return new Color(
            Math.min(255, (int) (color.r * brightness)),
            Math.min(255, (int) (color.g * brightness)),
            Math.min(255, (int) (color.b * brightness)),
            Math.min(255, (int) (color.a * alphaScale))
        );
    }

    /** Top-of-box gradient color: brighter and slightly more opaque. */
    private static Color gradientTop(Color color, double strength) {
        if (strength <= 0) return color;
        return gradientColor(color, 1 + 0.35 * strength, 1 + 0.25 * strength);
    }

    /** Bottom-of-box gradient color: darker and more transparent. */
    private static Color gradientBottom(Color color, double strength) {
        if (strength <= 0) return color;
        return gradientColor(color, 1 - 0.35 * strength, 1 - 0.55 * strength);
    }

    // Lines

    public void line(double x1, double y1, double z1, double x2, double y2, double z2, Color color1, Color color2) {
        lines.ensureLineCapacity();

        lines.line(
            lines.vec3(x1, y1, z1).color(color1).next(),
            lines.vec3(x2, y2, z2).color(color2).next()
        );
    }

    public void line(double x1, double y1, double z1, double x2, double y2, double z2, Color color) {
        line(x1, y1, z1, x2, y2, z2, color, color);
    }

    /**
     * Camera-facing thick line (rendering backbone): a gradient quad whose
     * world width scales with distance so thickness stays roughly constant
     * on screen, an optional wider low-alpha glow quad behind it, and the
     * stock anti-aliased line as a crisp core. thickness is in approximate
     * screen pixels. Used by Tracers; falls back to a plain line when the
     * geometry degenerates (line pointing straight at the camera).
     */
    public void thickLine(double x1, double y1, double z1, double x2, double y2, double z2,
                          Color color1, Color color2, double thickness, boolean glow, double glowStrength) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();

        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6 || thickness <= 1) {
            line(x1, y1, z1, x2, y2, z2, color1, color2);
            return;
        }
        dx /= length; dy /= length; dz /= length;

        // Side vector = direction x view direction, at the midpoint.
        double mx = (x1 + x2) / 2 - camera.x, my = (y1 + y2) / 2 - camera.y, mz = (z1 + z2) / 2 - camera.z;
        double mLength = Math.sqrt(mx * mx + my * my + mz * mz);
        if (mLength < 1e-6) {
            line(x1, y1, z1, x2, y2, z2, color1, color2);
            return;
        }
        mx /= mLength; my /= mLength; mz /= mLength;

        double sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        double sLength = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sLength < 1e-6) {
            line(x1, y1, z1, x2, y2, z2, color1, color2);
            return;
        }
        sx /= sLength; sy /= sLength; sz /= sLength;

        double dist1 = Math.sqrt(Math.pow(x1 - camera.x, 2) + Math.pow(y1 - camera.y, 2) + Math.pow(z1 - camera.z, 2));
        double dist2 = Math.sqrt(Math.pow(x2 - camera.x, 2) + Math.pow(y2 - camera.y, 2) + Math.pow(z2 - camera.z, 2));
        // ~0.0012 world units per pixel per block of distance keeps the
        // on-screen thickness roughly constant across distances.
        double half1 = thickness * 0.0006 * Math.max(dist1, 1);
        double half2 = thickness * 0.0006 * Math.max(dist2, 1);

        if (glow && glowStrength > 0) {
            Color glow1 = new Color(color1.r, color1.g, color1.b, (int) (color1.a * 0.25 * glowStrength));
            Color glow2 = new Color(color2.r, color2.g, color2.b, (int) (color2.a * 0.25 * glowStrength));
            double g1 = half1 * 3, g2 = half2 * 3;
            quad(x1 - sx * g1, y1 - sy * g1, z1 - sz * g1,
                 x1 + sx * g1, y1 + sy * g1, z1 + sz * g1,
                 x2 + sx * g2, y2 + sy * g2, z2 + sz * g2,
                 x2 - sx * g2, y2 - sy * g2, z2 - sz * g2,
                 glow1, glow2, glow2, glow1);
        }

        quad(x1 - sx * half1, y1 - sy * half1, z1 - sz * half1,
             x1 + sx * half1, y1 + sy * half1, z1 + sz * half1,
             x2 + sx * half2, y2 + sy * half2, z2 + sz * half2,
             x2 - sx * half2, y2 - sy * half2, z2 - sz * half2,
             color1, color2, color2, color1);

        line(x1, y1, z1, x2, y2, z2, color1, color2);
    }

    @SuppressWarnings("Duplicates")
    public void boxLines(double x1, double y1, double z1, double x2, double y2, double z2, Color color, int excludeDir) {
        lines.ensureCapacity(8, 24);

        int blb = lines.vec3(x1, y1, z1).color(color).next();
        int blf = lines.vec3(x1, y1, z2).color(color).next();
        int brb = lines.vec3(x2, y1, z1).color(color).next();
        int brf = lines.vec3(x2, y1, z2).color(color).next();
        int tlb = lines.vec3(x1, y2, z1).color(color).next();
        int tlf = lines.vec3(x1, y2, z2).color(color).next();
        int trb = lines.vec3(x2, y2, z1).color(color).next();
        int trf = lines.vec3(x2, y2, z2).color(color).next();

        if (excludeDir == 0) {
            // Bottom to top
            lines.line(blb, tlb);
            lines.line(blf, tlf);
            lines.line(brb, trb);
            lines.line(brf, trf);

            // Bottom loop
            lines.line(blb, blf);
            lines.line(brb, brf);
            lines.line(blb, brb);
            lines.line(blf, brf);

            // Top loop
            lines.line(tlb, tlf);
            lines.line(trb, trf);
            lines.line(tlb, trb);
            lines.line(tlf, trf);
        } else {
            // Bottom to top
            if (Dir.isNot(excludeDir, Dir.WEST) && Dir.isNot(excludeDir, Dir.NORTH)) lines.line(blb, tlb);
            if (Dir.isNot(excludeDir, Dir.WEST) && Dir.isNot(excludeDir, Dir.SOUTH)) lines.line(blf, tlf);
            if (Dir.isNot(excludeDir, Dir.EAST) && Dir.isNot(excludeDir, Dir.NORTH)) lines.line(brb, trb);
            if (Dir.isNot(excludeDir, Dir.EAST) && Dir.isNot(excludeDir, Dir.SOUTH)) lines.line(brf, trf);

            // Bottom loop
            if (Dir.isNot(excludeDir, Dir.WEST) && Dir.isNot(excludeDir, Dir.DOWN)) lines.line(blb, blf);
            if (Dir.isNot(excludeDir, Dir.EAST) && Dir.isNot(excludeDir, Dir.DOWN)) lines.line(brb, brf);
            if (Dir.isNot(excludeDir, Dir.NORTH) && Dir.isNot(excludeDir, Dir.DOWN)) lines.line(blb, brb);
            if (Dir.isNot(excludeDir, Dir.SOUTH) && Dir.isNot(excludeDir, Dir.DOWN)) lines.line(blf, brf);

            // Top loop
            if (Dir.isNot(excludeDir, Dir.WEST) && Dir.isNot(excludeDir, Dir.UP)) lines.line(tlb, tlf);
            if (Dir.isNot(excludeDir, Dir.EAST) && Dir.isNot(excludeDir, Dir.UP)) lines.line(trb, trf);
            if (Dir.isNot(excludeDir, Dir.NORTH) && Dir.isNot(excludeDir, Dir.UP)) lines.line(tlb, trb);
            if (Dir.isNot(excludeDir, Dir.SOUTH) && Dir.isNot(excludeDir, Dir.UP)) lines.line(tlf, trf);
        }
    }

    public void blockLines(int x, int y, int z, Color color, int excludeDir) {
        boxLines(x, y, z, x + 1, y + 1, z + 1, color, excludeDir);
    }

    // Quads

    public void quad(double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3, double x4, double y4, double z4, Color topLeft, Color topRight, Color bottomRight, Color bottomLeft) {
        triangles.ensureQuadCapacity();

        triangles.quad(
            triangles.vec3(x1, y1, z1).color(bottomLeft).next(),
            triangles.vec3(x2, y2, z2).color(topLeft).next(),
            triangles.vec3(x3, y3, z3).color(topRight).next(),
            triangles.vec3(x4, y4, z4).color(bottomRight).next()
        );
    }

    public void quad(double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3, double x4, double y4, double z4, Color color) {
        quad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, color, color, color, color);
    }

    public void quadVertical(double x1, double y1, double z1, double x2, double y2, double z2, Color color) {
        double strength = gradientStrength();
        if (strength <= 0) {
            quad(x1, y1, z1, x1, y2, z1, x2, y2, z2, x2, y1, z2, color);
        } else {
            gradientQuadVertical(x1, y1, z1, x2, y2, z2, gradientTop(color, strength), gradientBottom(color, strength));
        }
    }

    public void quadHorizontal(double x1, double y, double z1, double x2, double z2, Color color) {
        quad(x1, y, z1, x1, y, z2, x2, y, z2, x2, y, z1, color);
    }

    public void gradientQuadVertical(double x1, double y1, double z1, double x2, double y2, double z2, Color topColor, Color bottomColor) {
        quad(x1, y1, z1, x1, y2, z1, x2, y2, z2, x2, y1, z2, topColor, topColor, bottomColor, bottomColor);
    }

    // Sides

    @SuppressWarnings("Duplicates")
    public void side(double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3, double x4, double y4, double z4, Color sideColor, Color lineColor, ShapeMode mode) {
        if (mode.lines()) {
            lines.ensureCapacity(4, 8);

            int i1 = lines.vec3(x1, y1, z1).color(lineColor).next();
            int i2 = lines.vec3(x2, y2, z2).color(lineColor).next();
            int i3 = lines.vec3(x3, y3, z3).color(lineColor).next();
            int i4 = lines.vec3(x4, y4, z4).color(lineColor).next();

            lines.line(i1, i2);
            lines.line(i2, i3);
            lines.line(i3, i4);
            lines.line(i4, i1);
        }

        if (mode.sides()) {
            quad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, sideColor);
        }
    }

    public void sideVertical(double x1, double y1, double z1, double x2, double y2, double z2, Color sideColor, Color lineColor, ShapeMode mode) {
        side(x1, y1, z1, x1, y2, z1, x2, y2, z2, x2, y1, z2, sideColor, lineColor, mode);
    }

    public void sideHorizontal(double x1, double y, double z1, double x2, double z2, Color sideColor, Color lineColor, ShapeMode mode) {
        side(x1, y, z1, x1, y, z2, x2, y, z2, x2, y, z1, sideColor, lineColor, mode);
    }

    // Boxes

    @SuppressWarnings("Duplicates")
    public void boxSides(double x1, double y1, double z1, double x2, double y2, double z2, Color color, int excludeDir) {
        triangles.ensureCapacity(8, 36);

        double strength = gradientStrength();
        Color bottom = gradientBottom(color, strength);
        Color top = gradientTop(color, strength);

        int blb = triangles.vec3(x1, y1, z1).color(bottom).next();
        int blf = triangles.vec3(x1, y1, z2).color(bottom).next();
        int brb = triangles.vec3(x2, y1, z1).color(bottom).next();
        int brf = triangles.vec3(x2, y1, z2).color(bottom).next();
        int tlb = triangles.vec3(x1, y2, z1).color(top).next();
        int tlf = triangles.vec3(x1, y2, z2).color(top).next();
        int trb = triangles.vec3(x2, y2, z1).color(top).next();
        int trf = triangles.vec3(x2, y2, z2).color(top).next();

        if (excludeDir == 0) {
            // Bottom to top
            triangles.quad(blb, blf, tlf, tlb);
            triangles.quad(brb, trb, trf, brf);
            triangles.quad(blb, tlb, trb, brb);
            triangles.quad(blf, brf, trf, tlf);

            // Bottom
            triangles.quad(blb, brb, brf, blf);

            // Top
            triangles.quad(tlb, tlf, trf, trb);
        } else {
            // Bottom to top
            if (Dir.isNot(excludeDir, Dir.WEST)) triangles.quad(blb, blf, tlf, tlb);
            if (Dir.isNot(excludeDir, Dir.EAST)) triangles.quad(brb, trb, trf, brf);
            if (Dir.isNot(excludeDir, Dir.NORTH)) triangles.quad(blb, tlb, trb, brb);
            if (Dir.isNot(excludeDir, Dir.SOUTH)) triangles.quad(blf, brf, trf, tlf);

            // Bottom
            if (Dir.isNot(excludeDir, Dir.DOWN)) triangles.quad(blb, brb, brf, blf);

            // Top
            if (Dir.isNot(excludeDir, Dir.UP)) triangles.quad(tlb, tlf, trf, trb);
        }
    }

    public void blockSides(int x, int y, int z, Color color, int excludeDir) {
        boxSides(x, y, z, x + 1, y + 1, z + 1, color, excludeDir);
    }

    public void box(double x1, double y1, double z1, double x2, double y2, double z2, Color sideColor, Color lineColor, ShapeMode mode, int excludeDir) {
        if (mode.lines()) boxLines(x1, y1, z1, x2, y2, z2, lineColor, excludeDir);
        if (mode.sides()) boxSides(x1, y1, z1, x2, y2, z2, sideColor, excludeDir);
    }

    public void box(BlockPos pos, Color sideColor, Color lineColor, ShapeMode mode, int excludeDir) {
        if (mode.lines())
            boxLines(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1, lineColor, excludeDir);
        if (mode.sides())
            boxSides(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1, sideColor, excludeDir);
    }

    public void box(AABB box, Color sideColor, Color lineColor, ShapeMode mode, int excludeDir) {
        if (mode.lines()) boxLines(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, lineColor, excludeDir);
        if (mode.sides()) boxSides(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, sideColor, excludeDir);
    }
}
