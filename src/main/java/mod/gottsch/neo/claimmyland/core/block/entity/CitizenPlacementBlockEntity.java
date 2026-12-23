package mod.gottsch.neo.claimmyland.core.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * @author Mark Gottschling on Oct 18, 2204
 */
public class CitizenPlacementBlockEntity extends PlacementBlockEntity {

    public CitizenPlacementBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CITIZEN_PLACEMENT_ENTITY_TYPE.get(), pos, state);
    }
}
