package mod.gottsch.neo.claimmyland.core.item;

import mod.gottsch.neo.claimmyland.core.block.ModBlocks;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.gottschcore.spatial.Box;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 *
 * @author Mark Gottschling on Sep 14, 2024
 *
 */
public class PlayerDeed extends Deed {

    public PlayerDeed(Properties properties, Box defaultSize) {
        super(properties, ParcelType.PLAYER, defaultSize);
    }

    @Override
    public Block getFoundationStone() {
        return ModBlocks.PLAYER_FOUNDATION_STONE.get();
    }

    @Override
    public void appendUsageHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(LangUtil.tooltip("player_deed.usage")).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal(LangUtil.NEWLINE));
    }
}
