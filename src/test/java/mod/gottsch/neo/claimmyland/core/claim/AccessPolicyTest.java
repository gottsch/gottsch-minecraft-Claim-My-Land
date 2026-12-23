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
package mod.gottsch.neo.claimmyland.core.claim;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.CAT;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.estate;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Which rule counts for what visitors may use.
 *
 * @author Mark Gottschling on 12/23/2026
 */
class AccessPolicyTest {

    private static Visitors door(AccessPolicy policy) {
        return policy.visitors(AccessKind.BLOCK, "a:oak_door", Set.of("a:doors", "a:wooden")::contains,
                AccessGroup.DOORS);
    }

    @Test
    void theMostExactRuleCounts() {
        AccessPolicy policy = AccessPolicy.NONE;
        assertEquals(Visitors.NOBODY, door(policy));
        policy = policy.withGroup(AccessGroup.DOORS, Visitors.EVERYONE);
        assertEquals(Visitors.EVERYONE, door(policy));
        policy = policy.withException(AccessKind.BLOCK, "#a:doors", Visitors.CITIZENS);
        assertEquals(Visitors.CITIZENS, door(policy));
        // it has both tags. One that forbids is not undone by another that allows
        policy = policy.withException(AccessKind.BLOCK, "#a:wooden", Visitors.NOBODY);
        assertEquals(Visitors.NOBODY, door(policy));
        policy = policy.withException(AccessKind.BLOCK, "a:oak_door", Visitors.EVERYONE);
        assertEquals(Visitors.EVERYONE, door(policy));
        policy = policy.withException(AccessKind.BLOCK, "a:oak_door", null);
        assertEquals(Visitors.NOBODY, door(policy));
    }

    @Test
    void otherThingsAreNotAffected() {
        AccessPolicy policy = AccessPolicy.NONE.withGroup(AccessGroup.STORAGE, Visitors.EVERYONE)
                .withException(AccessKind.BLOCK, "#a:chests", Visitors.EVERYONE)
                .withException(AccessKind.BLOCK, "a:doors", Visitors.EVERYONE)
                .withException(AccessKind.ITEM, "a:oak_door", Visitors.EVERYONE);
        assertEquals(Visitors.NOBODY, door(policy));
        assertEquals(Visitors.NOBODY, policy.visitors(AccessKind.ITEM, "a:stick", tag -> false, null));
        assertEquals(Visitors.EVERYONE, policy.visitors(AccessKind.ITEM, "a:oak_door", tag -> false, null));
    }

    @Test
    void whatIsSetBackIsAsIfItWasNeverSet() {
        AccessPolicy policy = AccessPolicy.startingFor(EstateType.NATION);
        BlockSpot spot = new BlockSpot("a:b", 1, 2, 3);
        assertEquals(policy, policy.withGroup(AccessGroup.DOORS, Visitors.CITIZENS)
                .withGroup(AccessGroup.DOORS, Visitors.NOBODY));
        assertEquals(policy, policy.withException(AccessKind.ITEM, "a:b", Visitors.NOBODY)
                .withException(AccessKind.ITEM, "a:b", null));
        assertEquals(policy, policy.withBlock(spot, new BlockException("a:b", AccessGroup.OTHER, Visitors.NOBODY))
                .withBlock(spot, null));
    }

    @Test
    void visitorsAreCitizensOrNot() {
        assertFalse(Visitors.NOBODY.include(true));
        assertTrue(Visitors.CITIZENS.include(true));
        assertFalse(Visitors.CITIZENS.include(false));
        assertTrue(Visitors.EVERYONE.include(false));
    }

    @Test
    void whoIsACitizen() {
        TestWorld world = new TestWorld();
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(0, 0, 10, 10));
        Estate other = world.force(estate(EstateType.NATION, CAT, null, box(500, 0, 100, 100)));
        EstateView view = world.store;
        assertTrue(view.isCitizen(BOB, nation));
        assertTrue(view.isCitizen(BOB, zone));
        assertFalse(view.isCitizen(BOB, citizen), "a neighbour is only a visitor there");
        assertFalse(view.isCitizen(BOB, other));
        assertFalse(view.isCitizen(CAT, nation));
        assertFalse(view.isCitizen(ANN, nation), "a zone does not make its owner a citizen");
        world.force(citizen.withRelinquished(true));
        assertFalse(view.isCitizen(BOB, nation));
    }

    @Test
    void anExceptionIsForTheBlockItWasMadeFor() {
        BlockException shut = new BlockException("a:copper_door", AccessGroup.DOORS, Visitors.NOBODY);
        assertTrue(shut.isFor("a:copper_door", AccessGroup.DOORS));
        assertTrue(shut.isFor("a:exposed_copper_door", AccessGroup.DOORS), "it weathers");
        assertTrue(shut.isFor("a:copper_door", AccessGroup.OTHER), "a mod pack can move it");
        assertFalse(shut.isFor("a:lever", AccessGroup.BUTTONS));
    }

    @Test
    void landThatGoesTakesItsExceptionsAlong() {
        BlockException shut = new BlockException("a:b", AccessGroup.DOORS, Visitors.NOBODY);
        Parcel left = box(0, 0, 10, 10, 0, 50);
        Parcel right = box(10, 0, 10, 10, 0, 50);
        String dimension = left.dimension();
        BlockSpot kept = new BlockSpot(dimension, 9, 50, 9);
        BlockSpot gone = new BlockSpot(dimension, 10, 50, 9);
        Estate home = estate(EstateType.PERSONAL, ANN, null, left, right);
        home = home.withAccess(home.access().withBlock(kept, shut).withBlock(gone, shut)
                .withBlock(new BlockSpot(dimension, 9, 51, 9), shut).withBlock(new BlockSpot("a:other", 9, 50, 9), shut));
        assertEquals(Set.of(kept, gone), home.access().blocks().keySet());
        assertEquals(Set.of(kept), home.withParcels(List.of(left)).access().blocks().keySet());
        // and what comes back later does not find them again
        assertEquals(Set.of(kept), home.withParcels(List.of(left)).withParcels(List.of(left, right)).access().blocks()
                .keySet());
    }

    @Test
    void theServersStartingValuesAreRead() {
        AccessPolicy policy = AccessPolicy.startingWith(EstateType.NATION,
                List.of("doors=everyone", " Storage = CITIZENS ", "monsters=nobody"));
        assertEquals(AccessPolicy.NONE.withGroup(AccessGroup.DOORS, Visitors.EVERYONE)
                .withGroup(AccessGroup.STORAGE, Visitors.CITIZENS), policy);
        for (String wrong : List.of("", "doors", "doors=", "=everyone", "door=everyone", "doors=friends",
                "animals=citizens", "doors=everyone=nobody")) {
            assertFalse(AccessPolicy.isSetting(EstateType.NATION, wrong), wrong);
        }
        assertFalse(AccessPolicy.isSetting(EstateType.PERSONAL, "doors=citizens"));
        assertEquals(AccessPolicy.NONE, AccessPolicy.startingWith(EstateType.PERSONAL, List.of("doors=citizens", "?")));
    }

    @Test
    void whatANewEstateStartsWithMakesSense() {
        for (EstateType type : EstateType.values()) {
            AccessPolicy policy = AccessPolicy.startingFor(type);
            assertTrue(policy.isFitFor(type));
            assertEquals(Visitors.EVERYONE, policy.group(AccessGroup.ANIMALS));
            assertEquals(Visitors.EVERYONE, policy.group(AccessGroup.VILLAGERS));
            assertEquals(Visitors.NOBODY, policy.group(AccessGroup.MONSTERS));
            assertEquals(Visitors.NOBODY, policy.group(AccessGroup.STORAGE));
            assertEquals(type == EstateType.PARK ? Visitors.EVERYONE : Visitors.NOBODY,
                    policy.group(AccessGroup.DOORS));
        }
    }

    @Test
    void friendsAreCopiedWithoutTheSharedList() {
        UUID friend = UUID.randomUUID();
        AccessPolicy copy = AccessPolicy.NONE.withPlayers(Set.of(friend)).withFlag(EstateFlag.AUTO_WHITELIST, true)
                .withNationAccess(NationAccess.OPEN).forNewTenant(EstateType.ZONE);
        assertEquals(AccessPolicy.NONE.withPlayers(Set.of(friend)), copy);
    }
}
