package cn.myfrank.citygen.items;

import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 道路模板工具：框选一块区域并保存为道路模板，同时指定延伸方向与道路类型。
 *
 * <ul>
 *   <li>右键：依次设置两个角点（第三次点击重新开始）</li>
 *   <li>潜行 + 右键：打开 GUI，选择/编辑已有模板或保存新模板</li>
 * </ul>
 */
public class RoadTemplateItem extends Item {
    private static final String POS1 = "roadTemplatePos1";
    private static final String POS2 = "roadTemplatePos2";

    public RoadTemplateItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BlockPos getPos1(ItemStack stack) {
        return readPos(stack, POS1);
    }

    @Nullable
    public static BlockPos getPos2(ItemStack stack) {
        return readPos(stack, POS2);
    }

    private static BlockPos readPos(ItemStack stack, String key) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(key)) {
            return null;
        }
        return BlockPos.of(tag.getLong(key));
    }

    private static void writePos(ItemStack stack, String key, @Nullable BlockPos pos) {
        CompoundTag tag = stack.getOrCreateTag();
        if (pos == null) {
            tag.remove(key);
        } else {
            tag.putLong(key, pos.asLong());
        }
    }

    public static void clearSelection(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.remove(POS1);
            tag.remove(POS2);
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                RoadToolActions.openTemplateScreen(serverPlayer, getPos1(stack), getPos2(stack));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            BlockPos pos = context.getClickedPos();
            BlockPos pos1 = getPos1(stack);
            BlockPos pos2 = getPos2(stack);
            if (pos1 == null) {
                writePos(stack, POS1, pos);
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.citygen.template.corner1", pos.toShortString()), false);
            } else if (pos2 == null) {
                writePos(stack, POS2, pos);
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.citygen.template.corner2", pos.toShortString()), false);
            } else {
                writePos(stack, POS1, pos);
                writePos(stack, POS2, null);
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.citygen.template.corner1", pos.toShortString()), false);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                RoadToolActions.openTemplateScreen(serverPlayer, getPos1(stack), getPos2(stack));
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.citygen.road_template.line1"));
        tooltip.add(Component.translatable("tooltip.citygen.road_template.line2"));
        BlockPos pos1 = getPos1(stack);
        BlockPos pos2 = getPos2(stack);
        if (pos1 != null) {
            tooltip.add(Component.translatable("tooltip.citygen.template.pos1", pos1.toShortString())
                    .withStyle(ChatFormatting.GREEN));
        }
        if (pos2 != null) {
            tooltip.add(Component.translatable("tooltip.citygen.template.pos2", pos2.toShortString())
                    .withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("tooltip.citygen.template.default_type",
                RoadTemplateSummary.DEFAULT_ROAD_TYPE.toString()).withStyle(ChatFormatting.GRAY));
    }
}
