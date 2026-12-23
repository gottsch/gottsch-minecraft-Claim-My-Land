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
package mod.gottsch.neo.claimmyland.server.persist;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * What happened when a 2.x world was brought over. Kept in the world, so that it can be read later.
 *
 * @param source   the file it came from
 * @param parcels  how many parcels the file listed
 * @param imported how many of them are in the world now
 * @param estates  how many estates they belong to
 * @param warnings everything that was repaired, breaks a rule of v3, or could not be read
 *
 * @author Mark Gottschling on 12/22/2026
 */
public record ImportReport(String source, int parcels, int imported, int estates, List<String> warnings) {

    public static final Codec<ImportReport> CODEC = RecordCodecBuilder.create(it -> it.group(
            Codec.STRING.fieldOf("source").forGetter(ImportReport::source),
            Codec.INT.fieldOf("parcels").forGetter(ImportReport::parcels),
            Codec.INT.fieldOf("imported").forGetter(ImportReport::imported),
            Codec.INT.fieldOf("estates").forGetter(ImportReport::estates),
            Codec.STRING.listOf().fieldOf("warnings").forGetter(ImportReport::warnings)
    ).apply(it, ImportReport::new));

    public ImportReport {
        warnings = List.copyOf(warnings);
    }
}
