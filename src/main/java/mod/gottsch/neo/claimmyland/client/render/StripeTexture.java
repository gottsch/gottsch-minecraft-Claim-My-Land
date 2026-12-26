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

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

/**
 * The stripes of a floor. Unlike a sprite in the block atlas, one quad can repeat them over many blocks. They
 * blend into one even colour in the distance, where they would flicker otherwise.
 *
 * @author Mark Gottschling on 12/23/2026
 */
final class StripeTexture extends SimpleTexture {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "border_stripes");
    private static final ResourceLocation FILE =
            ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "textures/block/buffer_block.png");
    /** From 16 pixels down to 1. */
    private static final int MIP_LEVELS = 4;

    private StripeTexture() {
        super(FILE);
    }

    static void use() {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        if (textures.getTexture(ID, null) == null) {
            textures.register(ID, new StripeTexture());
        }
        RenderSystem.setShaderTexture(0, ID);
    }

    /** Also when the player changes their resource packs. */
    @Override
    public void load(ResourceManager resources) throws IOException {
        super.load(resources);
        if (RenderSystem.isOnRenderThreadOrInit()) {
            addMipLevels();
        } else {
            RenderSystem.recordRenderCall(this::addMipLevels);
        }
    }

    private void addMipLevels() {
        bind();
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, MIP_LEVELS);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, MIP_LEVELS);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        setFilter(false, true);
    }
}
