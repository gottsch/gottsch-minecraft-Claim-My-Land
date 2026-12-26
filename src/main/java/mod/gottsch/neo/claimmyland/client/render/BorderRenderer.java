/*
 * This file is part of Claim My Land.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
 *
 * Claim My Land is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Claim My Land is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Claim My Land.  If not, see <http://www.gnu.org/licenses/lgpl>.
 *
 */
package mod.gottsch.neo.claimmyland.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.client.render.BorderLines.Line;
import mod.gottsch.neo.claimmyland.client.render.BorderScene.Border;
import mod.gottsch.neo.claimmyland.client.render.BorderScene.Fill;
import mod.gottsch.neo.claimmyland.client.render.BorderScene.Rim;
import mod.gottsch.neo.claimmyland.client.render.FloorTiles.Tile;
import mod.gottsch.neo.claimmyland.core.claim.Face;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Draws borders. The lines around the player are kept on the graphics card, and are only worked out again
 * when something has changed or the player has moved a little.
 *
 * <p>Lines go before water and other translucent blocks, which then lie in front of them where they should.
 * Floors go after them, or water below a floor would be drawn over it.
 *
 * @author Mark Gottschling on 12/23/2026
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, value = Dist.CLIENT)
public final class BorderRenderer {

    /** In blocks. How far the player may move before the lines around them are worked out again. */
    private static final double STEP = 2;
    private static final float ALPHA = 0.9f;
    private static final float FILL_ALPHA = 0.45f;
    /** Corners and the bottom are dashed where something is in front of them, up to this distance in blocks. */
    private static final double DASH_RANGE = 96;
    private static final float DASH_ALPHA = 0.75f;

    /** Lines have the thickness of a beam, so that they get thinner with distance like everything else... */
    private static final float BEAM = 0.02f;
    /** ...but from here on, in blocks, only a thin line that never gets thinner is left. */
    private static final double BEAM_RANGE = 48;
    /** Brings a floor this much closer to the eye, or it would flicker on the ground. It stays in its place. */
    private static final float LIFT = 1 - 1 / 512f;

    private static final BorderScene.Tracer TRACER = new BorderScene.Tracer();
    private static final Mesh BORDERS = new Mesh(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
    private static final Mesh BORDER_BEAMS = new Mesh(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    private static final Mesh CLAIMS = new Mesh(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
    private static final Mesh CLAIM_BEAMS = new Mesh(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    private static final Mesh DASHES = new Mesh(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
    private static final Mesh FILLS = new Mesh(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

    private static BorderScene scene = BorderScene.EMPTY;
    private static ClientClaims claims;
    private static int version;
    private static String dimension;
    /** From where the lines were worked out. Null if they have not been. */
    private static Vec3 origin;
    private static int range;

    private BorderRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            update(minecraft, event.getCamera().getPosition());
            drawLines(minecraft, view(event), event.getProjectionMatrix());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && origin != null) {
            drawFills(minecraft, view(event), event.getProjectionMatrix());
        }
    }

    private static Matrix4f view(RenderLevelStageEvent event) {
        Vec3 camera = event.getCamera().getPosition();
        return new Matrix4f(event.getModelViewMatrix()).translate((float) (origin.x - camera.x),
                (float) (origin.y - camera.y), (float) (origin.z - camera.z));
    }

    private static void drawLines(Minecraft minecraft, Matrix4f view, Matrix4f projection) {
        if (BORDERS.isEmpty() && CLAIMS.isEmpty()) {
            return;
        }
        float width = Math.max(1.25f, minecraft.getWindow().getWidth() / 1920f * 1.5f);
        // seen from low above the ground, the lower half of a line would be behind it and leave only dashes
        Matrix4f raised = new Matrix4f().translation(0, width / minecraft.getWindow().getHeight(), 0).mul(projection);
        // what is about to be claimed stands out by moving
        float pulse = 0.7f + 0.3f * Mth.sin(Util.getMillis() / 250f);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(width);
        if (Config.CLIENT.rendering.showDashedLines.get()) {
            // before the lines themselves, or those would count as something in front
            RenderSystem.depthFunc(GL11.GL_GREATER);
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            DASHES.draw(view, projection, 1);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
        }
        RenderSystem.setShader(GameRenderer::getRendertypeLightningShader);
        BORDER_BEAMS.draw(view, projection, 1);
        CLAIM_BEAMS.draw(view, projection, pulse);
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        BORDERS.draw(view, raised, 1);
        CLAIMS.draw(view, raised, pulse);

        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.lineWidth(1);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawFills(Minecraft minecraft, Matrix4f view, Matrix4f projection) {
        if (FILLS.isEmpty()) {
            return;
        }
        // Fabulous graphics keep water in a layer of its own, and a floor has to go on top of that
        RenderTarget layer = Minecraft.useShaderTransparency() ? minecraft.levelRenderer.getTranslucentTarget() : null;
        if (layer != null) {
            layer.bindWrite(false);
        }
        RenderSystem.enableBlend();
        // the layer has to remember how much of the water covers what is behind it
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        StripeTexture.use();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        FILLS.draw(new Matrix4f().scaling(LIFT).mul(view), projection, FILL_ALPHA);

        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        if (layer != null) {
            minecraft.getMainRenderTarget().bindWrite(false);
        }
    }

    private static void update(Minecraft minecraft, Vec3 camera) {
        ClientClaims now = ClientClaims.get();
        String here = Claims.dimension(minecraft.level);
        int blocks = Config.CLIENT.rendering.borderRenderRadius.get();
        boolean isChanged = claims != now || version != now.version() || !here.equals(dimension);
        if (isChanged) {
            claims = now;
            version = now.version();
            dimension = here;
            scene = TRACER.trace(now, here, minecraft.player.getUUID());
        }
        if (isChanged || origin == null || range != blocks || origin.distanceToSqr(camera) > STEP * STEP) {
            origin = camera;
            range = blocks;
            BorderLines around = new BorderLines(camera.x, camera.y, camera.z, blocks);
            // in this order, since each line is only drawn once
            fill(CLAIMS, CLAIM_BEAMS, around, scene.claims());
            fill(BORDERS, BORDER_BEAMS, around, scene.borders());
            BorderLines hidden = new BorderLines(camera.x, camera.y, camera.z, Math.min(blocks, DASH_RANGE));
            List<Line> dashes = new ArrayList<>();
            for (List<Border> borders : List.of(scene.claims(), scene.borders())) {
                borders.forEach(border -> dashes.addAll(hidden.addDashes(border.wireframe(), border.rgb(), DASH_ALPHA)));
            }
            DASHES.fill(builder -> dashes.forEach(line -> addLine(builder, line)));
            // the land itself ends here, and a floor without land looks odd
            int sight = Math.min(blocks, minecraft.options.getEffectiveRenderDistance() * 16);
            FILLS.fill(builder -> scene.fills().forEach(fill -> addFill(builder, fill, sight)));
        }
    }

    private static void fill(Mesh lines, Mesh beams, BorderLines around, List<Border> borders) {
        List<Line> all = new ArrayList<>();
        for (Border border : borders) {
            for (Rim rim : border.rims()) {
                all.addAll(around.add(rim.outline(), rim.y(), rim.rgb(), ALPHA));
            }
            all.addAll(around.add(border.wireframe(), border.rgb(), ALPHA));
        }
        lines.fill(builder -> all.forEach(line -> addLine(builder, line)));
        beams.fill(builder -> all.stream().filter(BorderRenderer::isClose).forEach(line -> addBeam(builder, line)));
    }

    private static boolean isClose(Line line) {
        double x = Mth.clamp(origin.x, line.x1(), line.x2()) - origin.x;
        double y = Mth.clamp(origin.y, line.y1(), line.y2()) - origin.y;
        double z = Mth.clamp(origin.z, line.z1(), line.z2()) - origin.z;
        return x * x + y * y + z * z < BEAM_RANGE * BEAM_RANGE;
    }

    // ------------------------------------------------------------------ vertices, all relative to the origin

    private static void addLine(BufferBuilder builder, Line line) {
        // the shader wants the direction of the line for its normal
        int dx = Integer.signum(line.x2() - line.x1());
        int dy = Integer.signum(line.y2() - line.y1());
        int dz = Integer.signum(line.z2() - line.z1());
        builder.addVertex((float) (line.x1() - origin.x), (float) (line.y1() - origin.y), (float) (line.z1() - origin.z))
                .setColor(argb(line.rgb(), line.startAlpha())).setNormal(dx, dy, dz);
        builder.addVertex((float) (line.x2() - origin.x), (float) (line.y2() - origin.y), (float) (line.z2() - origin.z))
                .setColor(argb(line.rgb(), line.endAlpha())).setNormal(dx, dy, dz);
    }

    private static void addBeam(BufferBuilder builder, Line line) {
        float x1 = (float) (line.x1() - origin.x) - BEAM;
        float y1 = (float) (line.y1() - origin.y) - BEAM;
        float z1 = (float) (line.z1() - origin.z) - BEAM;
        float x2 = (float) (line.x2() - origin.x) + BEAM;
        float y2 = (float) (line.y2() - origin.y) + BEAM;
        float z2 = (float) (line.z2() - origin.z) + BEAM;
        int argb = argb(line.rgb(), (line.startAlpha() + line.endAlpha()) / 2);
        if (line.x1() == line.x2()) {
            addQuad(builder, argb, x1, y1, z1, x1, y2, z1, x1, y2, z2, x1, y1, z2);
            addQuad(builder, argb, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
        }
        if (line.y1() == line.y2()) {
            addQuad(builder, argb, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
            addQuad(builder, argb, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2);
        }
        if (line.z1() == line.z2()) {
            addQuad(builder, argb, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1);
            addQuad(builder, argb, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
        }
    }

    private static void addQuad(BufferBuilder builder, int argb, float... corners) {
        for (int i = 0; i < 12; i += 3) {
            builder.addVertex(corners[i], corners[i + 1], corners[i + 2]).setColor(argb);
        }
    }

    private static void addFill(BufferBuilder builder, Fill fill, int sight) {
        Face face = fill.face();
        // the two coordinates in the plane, and the one at right angles to it
        double first = face.axis() == Face.Axis.X ? origin.z : origin.x;
        double second = face.axis() == Face.Axis.Y ? origin.z : origin.y;
        double away = face.at() - (face.axis() == Face.Axis.X ? origin.x : face.axis() == Face.Axis.Y ? origin.y : origin.z);
        if (Math.abs(away) >= sight) {
            return;
        }
        for (Tile tile : FloorTiles.of(face.sides(), first, second, Math.sqrt(sight * sight - away * away))) {
            addFillCorner(builder, fill, tile.x1(), tile.z1(), first, second, away, sight);
            addFillCorner(builder, fill, tile.x1(), tile.z2(), first, second, away, sight);
            addFillCorner(builder, fill, tile.x2(), tile.z2(), first, second, away, sight);
            addFillCorner(builder, fill, tile.x2(), tile.z1(), first, second, away, sight);
        }
    }

    /** @param first where the viewer is in the plane, as is second */
    private static void addFillCorner(BufferBuilder builder, Fill fill, int u, int v, double first, double second,
                                      double away, int sight) {
        double distance = Math.sqrt((u - first) * (u - first) + (v - second) * (v - second) + away * away);
        float a = (float) (u - first);
        float b = (float) (v - second);
        float c = (float) away;
        (switch (fill.face().axis()) {
            case X -> builder.addVertex(c, b, a);
            case Y -> builder.addVertex(a, c, b);
            case Z -> builder.addVertex(a, b, c);
        })
                // the stripes repeat in every block, and small numbers keep them sharp
                .setUv(u - Mth.floor(first), v - Mth.floor(second))
                .setColor(argb(fill.rgb(), (float) Mth.clamp((sight - distance) / (sight * 0.25), 0, 1)));
    }

    private static int argb(int rgb, float alpha) {
        return FastColor.ARGB32.color(Math.round(alpha * 255), rgb);
    }

    /**
     * Lines or areas on the graphics card, relative to {@link #origin}. The shaders take the distance for the fog
     * from there, which is why they have to be close to the camera.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    private static final class Mesh {
        private final VertexFormat.Mode mode;
        private final VertexFormat format;
        private VertexBuffer buffer;
        private boolean isEmpty = true;

        private Mesh(VertexFormat.Mode mode, VertexFormat format) {
            this.mode = mode;
            this.format = format;
        }

        private boolean isEmpty() {
            return isEmpty;
        }

        private void fill(Consumer<BufferBuilder> vertices) {
            BufferBuilder builder = Tesselator.getInstance().begin(mode, format);
            vertices.accept(builder);
            MeshData data = builder.build();
            isEmpty = data == null;
            if (isEmpty) {
                return;
            }
            if (buffer == null) {
                buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            buffer.bind();
            buffer.upload(data);
            VertexBuffer.unbind();
        }

        private void draw(Matrix4f view, Matrix4f projection, float alpha) {
            if (isEmpty) {
                return;
            }
            RenderSystem.setShaderColor(1, 1, 1, alpha);
            buffer.bind();
            buffer.drawWithShader(view, projection, RenderSystem.getShader());
            VertexBuffer.unbind();
        }
    }
}
