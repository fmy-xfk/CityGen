package cn.myfrank.citygen.items;

import cn.myfrank.citygen.CityGen;
import cn.myfrank.citygen.road.RoadBuilder;
import cn.myfrank.citygen.road.RoadMath;
import cn.myfrank.citygen.road.RoadTemplate;
import cn.myfrank.citygen.road.RoadTemplateManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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

import java.util.List;

/**
 * 道路建设工具：左键选起点、右键选终点并沿曲线平铺模板。
 *
 * <ul>
 *   <li>右键：第一次记录起点（同时记录玩家朝向作为起点切线），第二次以该点为终点建路</li>
 *   <li>潜行 + 右键：打开 GUI 选择道路模板</li>
 * </ul>
 */
public class RoadBuilderItem extends Item {
    public RoadBuilderItem(Properties properties) {
        super(properties);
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
                RoadToolActions.openRoadBuilderScreen(serverPlayer, RoadToolConfig.fromItem(stack));
            }
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        BlockPos clicked = context.getClickedPos();
        if (!level.getBlockState(clicked).canBeReplaced()) {
            clicked = clicked.relative(context.getClickedFace());
        }
        RoadToolConfig config = RoadToolConfig.fromItem(stack);
        if (config.templateName == null || config.templateName.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("message.citygen.road.no_template"), false);
            RoadToolActions.openRoadBuilderScreen(serverPlayer, config);
            return InteractionResult.SUCCESS;
        }
        RoadTemplate template = RoadTemplateManager.get(config.templateName).orElse(null);
        if (template == null) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.citygen.template.missing", config.templateName), false);
            return InteractionResult.SUCCESS;
        }

        if (!config.hasStart()) {
            config.start = clicked;
            config.startAngle = RoadMath.playerYawToAngle(player.getYRot());
            config.saveToItem(stack);
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.citygen.road.start_set", clicked.toShortString()), true);
            return InteractionResult.SUCCESS;
        }

        if (config.start.equals(clicked)) {
            serverPlayer.displayClientMessage(Component.translatable("message.citygen.road.same_point"), true);
            return InteractionResult.SUCCESS;
        }

        ServerLevel serverLevel = serverPlayer.serverLevel();
        float endAngle = RoadMath.playerYawToAngle(player.getYRot());
        RoadBuilder.Result result = RoadBuilder.build(
                serverLevel, template, config.start, config.startAngle, clicked, endAngle);

        // 连续建设：这一段终点直接成为下一段起点，并保留终点朝向作为下一段起点切线
        config.start = clicked;
        config.startAngle = endAngle;
        config.saveToItem(stack);

        serverPlayer.displayClientMessage(Component.translatable(
                "message.citygen.road.built_continue",
                result.segment().path().size(),
                result.sections(),
                result.blocks(),
                (int) Math.round(result.segment().length()),
                clicked.toShortString()), true);
        if (result.junctions() > 0) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.citygen.road.junction_filled", result.junctions(), result.junctionBlocks()), false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                RoadToolActions.openRoadBuilderScreen(serverPlayer, RoadToolConfig.fromItem(stack));
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.citygen.road_builder.line1"));
        tooltip.add(Component.translatable("tooltip.citygen.road_builder.line2"));
        tooltip.add(Component.translatable("tooltip.citygen.road_builder.line3"));
        tooltip.add(Component.translatable("tooltip.citygen.road_builder.stop",
                Component.keybind(CityGen.STOP_BUILDING_KEY)).withStyle(ChatFormatting.GRAY));
        RoadToolConfig config = RoadToolConfig.fromItem(stack);
        tooltip.add(Component.translatable("tooltip.citygen.road_builder.template",
                config.templateName == null || config.templateName.isEmpty() ? "-" : config.templateName)
                .withStyle(ChatFormatting.GOLD));
        if (config.hasStart()) {
            tooltip.add(Component.translatable("tooltip.citygen.road_builder.start",
                    config.start.toShortString()).withStyle(ChatFormatting.GREEN));
        }
    }
}
