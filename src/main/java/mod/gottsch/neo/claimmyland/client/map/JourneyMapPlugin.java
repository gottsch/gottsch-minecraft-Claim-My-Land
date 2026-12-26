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
package mod.gottsch.neo.claimmyland.client.map;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Shows claims on JourneyMap. Only JourneyMap itself loads this class, so nothing else may mention it: the
 * map is optional, and it can also be installed on a server.
 *
 * @author Mark Gottschling on 12/23/2026
 */
@OnlyIn(Dist.CLIENT)
@journeymap.api.v2.common.JourneyMapPlugin(apiVersion = "2.0.0-1.21.1-SNAPSHOT")
public class JourneyMapPlugin implements IClientPlugin {

    @Override
    public String getModId() {
        return ClaimMyLand.MOD_ID;
    }

    @Override
    public void initialize(IClientAPI api) {
        ClaimMapOverlays overlays = new ClaimMapOverlays(api);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> overlays.tick());
        ClientEventRegistry.DISPLAY_UPDATE_EVENT.subscribe(getModId(), event -> overlays.restore());
        ClientEventRegistry.FULLSCREEN_MAP_MOVE_EVENT.subscribe(getModId(), event -> {
            BlockPos pos = event.getLocation();
            ClaimMapTooltip.hover(event.getLevel().location().toString(), pos.getX(), pos.getZ());
        });
    }
}
