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
import journeymap.api.v2.client.display.Context;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.model.MapPolygon;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.model.TextProperties;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.client.claim.ClientPreview;
import mod.gottsch.neo.claimmyland.client.render.BorderColors;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Area;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The areas on JourneyMap. They have the same outlines as the borders in the world.
 *
 * @author Mark Gottschling on 12/23/2026
 */
final class ClaimMapOverlays {

    /** In ticks. How often the areas on the minimap are looked after. */
    private static final int INTERVAL = 20;
    /** The map is flat, but JourneyMap counts the height when it decides what is near the player. */
    private static final int HEIGHT = 64;
    private static final int RELINQUISHED = 0x555555;

    /**
     * Everything that the look of an estate depends on.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    private record Look(int revision, boolean isInTheWay, int gap, boolean hasLabels) {
    }

    /**
     * @author Mark Gottschling on 12/23/2026
     */
    private record Shown(Look look, List<PolygonOverlay> overlays) {
    }

    private final IClientAPI api;
    private final Map<UUID, Shown> estates = new HashMap<>();
    private List<PolygonOverlay> previews = List.of();
    private ClientClaims claims;
    private int version;
    private boolean hasLabels;
    private int ticks;

    ClaimMapOverlays(IClientAPI api) {
        this.api = api;
    }

    void tick() {
        ClientClaims now = ClientClaims.get();
        boolean labels = Config.CLIENT.rendering.showMapLabels.get();
        if (claims != now || version != now.version() || hasLabels != labels) {
            claims = now;
            version = now.version();
            hasLabels = labels;
            update();
        }
        if (++ticks % INTERVAL == 0) {
            keepNear();
        }
    }

    /** JourneyMap forgets all areas with every world. */
    void restore() {
        all().stream().filter(overlay -> !api.exists(overlay)).forEach(this::show);
    }

    private List<PolygonOverlay> all() {
        List<PolygonOverlay> all = new ArrayList<>(previews);
        estates.values().forEach(shown -> all.addAll(shown.overlays));
        return all;
    }

    private void show(PolygonOverlay overlay) {
        try {
            api.show(overlay);
        } catch (Exception e) {
            ClaimMyLand.LOGGER.warn("JourneyMap does not show an area", e);
        }
    }

    private void update() {
        Set<UUID> inTheWay = new HashSet<>();
        claims.previews().forEach(preview -> inTheWay.addAll(preview.inTheWay()));
        Set<UUID> gone = new HashSet<>(estates.keySet());
        for (EstateInfo info : claims.estates()) {
            Estate estate = info.estate();
            gone.remove(estate.id());
            Look look = new Look(estate.revision(), inTheWay.contains(estate.id()),
                    claims.isKnown() ? claims.settings().buffer(estate.type()) : 0, hasLabels);
            Shown shown = estates.get(estate.id());
            if (shown == null || !shown.look.equals(look)) {
                remove(shown);
                shown = new Shown(look, build(info, look));
                shown.overlays.forEach(this::show);
                estates.put(estate.id(), shown);
            }
        }
        gone.forEach(id -> remove(estates.remove(id)));

        previews.forEach(api::remove);
        previews = claims.previews().stream().flatMap(preview -> build(preview).stream()).toList();
        previews.forEach(this::show);
        keepNear();
    }

    private void remove(Shown shown) {
        if (shown != null) {
            shown.overlays.forEach(api::remove);
        }
    }

    // ------------------------------------------------------------------ what an area looks like

    private static List<PolygonOverlay> build(EstateInfo info, Look look) {
        Estate estate = info.estate();
        Player player = Minecraft.getInstance().player;
        int rgb = look.isInTheWay ? BorderColors.IN_THE_WAY
                : BorderColors.of(estate.type(), player != null && player.getUUID().equals(estate.ownerId()));
        ShapeProperties shape = shape(rgb, 0.2f, 0.8f, estate.type() == EstateType.NATION ? 4 : 2);
        if (estate.relinquished()) {
            shape.setFillColor(RELINQUISHED).setFillOpacity(0.4f).setStrokeWidth(3);
        }
        Map<String, List<Parcel>> byDimension = new LinkedHashMap<>();
        estate.parcels().forEach(parcel ->
                byDimension.computeIfAbsent(parcel.dimension(), key -> new ArrayList<>()).add(parcel));

        List<PolygonOverlay> overlays = new ArrayList<>();
        byDimension.forEach((dimension, parcels) -> {
            List<Area> areas = outline(parcels, 0).areas();
            // one label is enough for an estate, so the largest area gets it
            Area largest = Collections.max(areas, Comparator.comparingLong(area -> Math.abs(area.hull().signedArea())));
            for (Area area : areas) {
                String label = look.hasLabels && area == largest ? label(estate) : null;
                overlays.add(overlay(dimension, area, shape, order(estate.type()), rgb, label,
                        Context.UI.Fullscreen, Context.UI.Webmap, Context.UI.Minimap));
            }
            addGap(overlays, dimension, parcels, look.gap, look.isInTheWay ? rgb : BorderColors.GAP);
        });
        return overlays;
    }

    private List<PolygonOverlay> build(ClientPreview preview) {
        int rgb = preview.isRefused() ? BorderColors.REFUSED : BorderColors.of(preview.type());
        List<Parcel> land = List.of(preview.land());
        List<PolygonOverlay> overlays = new ArrayList<>();
        for (Area area : outline(land, 0).areas()) {
            overlays.add(overlay(preview.land().dimension(), area, shape(rgb, 0.2f, 0.8f, 2), 1030, rgb, null,
                    Context.UI.Fullscreen, Context.UI.Webmap, Context.UI.Minimap));
        }
        addGap(overlays, preview.land().dimension(), land, claims.settings().buffer(preview.type()),
                preview.isRefused() ? rgb : BorderColors.GAP);
        return overlays;
    }

    private static void addGap(List<PolygonOverlay> overlays, String dimension, List<Parcel> parcels, int gap,
                               int rgb) {
        if (gap > 0) {
            for (Area area : outline(parcels, gap).areas()) {
                overlays.add(overlay(dimension, area, shape(rgb, 0, 0.5f, 1), 990, rgb, null,
                        Context.UI.Fullscreen, Context.UI.Webmap, Context.UI.Minimap));
            }
        }
    }

    private static Outline outline(List<Parcel> parcels, int gap) {
        ColumnSet.Builder columns = new ColumnSet.Builder();
        parcels.forEach(parcel -> columns.add(ColumnSet.of(parcel.footprint().inflate(gap))));
        return Outline.of(columns.build());
    }

    private static ShapeProperties shape(int rgb, float fill, float stroke, float width) {
        return new ShapeProperties().setFillColor(rgb).setFillOpacity(fill).setStrokeColor(rgb)
                .setStrokeOpacity(stroke).setStrokeWidth(width);
    }

    /** What lies inside something else is drawn later. */
    private static int order(EstateType type) {
        return switch (type) {
            case NATION -> 1000;
            case ZONE -> 1010;
            default -> 1020;
        };
    }

    private static PolygonOverlay overlay(String dimension, Area area, ShapeProperties shape, int order, int rgb,
                                          String label, Context.UI... uis) {
        PolygonOverlay overlay = new PolygonOverlay(ClaimMyLand.MOD_ID, ResourceKey.<Level>create(Registries.DIMENSION,
                ResourceLocation.parse(dimension)), shape, polygon(area.hull()),
                area.holes().stream().map(ClaimMapOverlays::polygon).toList());
        overlay.setActiveUIs(uis);
        overlay.setDisplayOrder(order);
        if (label != null) {
            overlay.setLabel(label).setTextProperties(
                    new TextProperties().setColor(rgb).setFontShadow(true).setActiveUIs(uis));
        }
        return overlay;
    }

    /** JourneyMap wants the corners the other way round. */
    private static MapPolygon polygon(Loop loop) {
        List<BlockPos> corners = new ArrayList<>();
        loop.corners().forEach(corner -> corners.add(new BlockPos(corner.x(), HEIGHT, corner.z())));
        Collections.reverse(corners);
        return new MapPolygon(corners);
    }

    /** Only the name, since more would cover a small parcel. The tooltip has the rest. */
    private static String label(Estate estate) {
        return estate.name() + (estate.relinquished() ? "\n(RELINQUISHED)" : "");
    }

    // ------------------------------------------------------------------ the minimap

    /**
     * The minimap leaves out an area whose first corner is far from the player, however close the rest of it
     * is. So the first one has to be the closest.
     */
    private void keepNear() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        BlockPos here = player.blockPosition().atY(HEIGHT);
        for (PolygonOverlay overlay : all()) {
            List<BlockPos> corners = overlay.getOuterArea().getPoints();
            if (!overlay.getActiveUIs().contains(Context.UI.Minimap)
                    || !overlay.getDimension().equals(player.level().dimension())) {
                continue;
            }
            int nearest = 0;
            for (int i = 1; i < corners.size(); i++) {
                if (corners.get(i).distSqr(here) < corners.get(nearest).distSqr(here)) {
                    nearest = i;
                }
            }
            if (nearest != 0) {
                List<BlockPos> turned = new ArrayList<>(corners);
                Collections.rotate(turned, -nearest);
                overlay.setOuterArea(new MapPolygon(turned));
                overlay.flagForRerender();
            }
        }
    }
}
