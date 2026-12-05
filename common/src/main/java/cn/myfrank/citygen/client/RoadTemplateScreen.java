package cn.myfrank.citygen.client;

import cn.myfrank.citygen.client.preview.BlockPreviewWidget;
import cn.myfrank.citygen.gui.GuiButton;
import cn.myfrank.citygen.gui.GuiLabel;
import cn.myfrank.citygen.gui.GuiLabelTextField;
import cn.myfrank.citygen.gui.GuiPanel;
import cn.myfrank.citygen.gui.GuiScreen;
import cn.myfrank.citygen.gui.GuiScrollablePanel;
import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.preview.PreviewScene;
import cn.myfrank.citygen.road.RoadBlockRole;
import cn.myfrank.citygen.road.RoadProfile;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

/** 道路模板工具 GUI：预览、道路材料语义和横截面/车道参数。 */
public class RoadTemplateScreen extends GuiScreen {
    private final BlockPos pos1;
    private final BlockPos pos2;
    private final List<RoadTemplateSummary> templates;
    private final PreviewScene scene;

    private final GuiLabelTextField nameField = new GuiLabelTextField(
            Component.translatable("gui.citygen.template.name"), 140, 18, Component.literal("my_road"));
    private final GuiLabelTextField typeField = new GuiLabelTextField(
            Component.translatable("gui.citygen.template.type"), 140, 18,
            Component.literal(RoadTemplateSummary.DEFAULT_ROAD_TYPE.toString()));

    // 用户按 Block registry id 指定各语义角色；空白角色保持 OTHER（全空时兼容旧模板，全部视为路面）。
    private final GuiLabelTextField surfaceBlockField = roleField("gui.citygen.template.role_surface");
    private final GuiLabelTextField sidewalkBlockField = roleField("gui.citygen.template.role_sidewalk");
    private final GuiLabelTextField curbBlockField = roleField("gui.citygen.template.role_curb");
    private final GuiLabelTextField markingBlockField = roleField("gui.citygen.template.role_marking");
    private final GuiLabelTextField decorationBlockField = roleField("gui.citygen.template.role_decoration");

    private final GuiLabelTextField carriagewayWidthField = numberField("gui.citygen.template.carriageway_width", "7");
    private final GuiLabelTextField sidewalkLeftWidthField = numberField("gui.citygen.template.sidewalk_left_width", "0");
    private final GuiLabelTextField sidewalkRightWidthField = numberField("gui.citygen.template.sidewalk_right_width", "0");
    private final GuiLabelTextField laneCountField = numberField("gui.citygen.template.lane_count", "2");
    private final GuiLabelTextField laneWidthField = numberField("gui.citygen.template.lane_width", "3");

    private GuiButton axisButton;
    private GuiScrollablePanel templateList;
    private BlockPreviewWidget preview;
    private Direction.Axis axis = Direction.Axis.X;

    public RoadTemplateScreen(BlockPos pos1, BlockPos pos2,
                              List<RoadTemplateSummary> templates, PreviewScene scene) {
        super(Component.translatable("gui.citygen.template.title"));
        this.pos1 = pos1;
        this.pos2 = pos2;
        this.templates = templates;
        this.scene = scene == null ? PreviewScene.empty() : scene;
        typeField.getTextField().setMaxLength(64);
        nameField.getTextField().setMaxLength(48);
        typeField.getTextField().setCursorToStart();
        nameField.getTextField().setCursorToStart();
        int selectedWidth = selectionWidth(axis);
        carriagewayWidthField.setText(Integer.toString(selectedWidth));
        int defaultLaneWidth = Math.max(1, Math.min(3, selectedWidth));
        laneWidthField.setText(Integer.toString(defaultLaneWidth));
        laneCountField.setText(Integer.toString(Math.max(1, selectedWidth / defaultLaneWidth)));
    }

    private static GuiLabelTextField roleField(String translationKey) {
        GuiLabelTextField field = new GuiLabelTextField(Component.translatable(translationKey), 115, 18,
                Component.empty());
        field.getTextField().setMaxLength(96);
        return field;
    }

    private static GuiLabelTextField numberField(String translationKey, String defaultValue) {
        GuiLabelTextField field = new GuiLabelTextField(Component.translatable(translationKey), 48, 18,
                Component.literal(defaultValue));
        field.getTextField().setMaxLength(4);
        field.getTextField().setNumberOnly(true);
        return field;
    }

    private int selectionWidth(Direction.Axis forAxis) {
        if (pos1 == null || pos2 == null) return 7;
        return Math.max(1, forAxis == Direction.Axis.X
                ? Math.abs(pos1.getZ() - pos2.getZ()) + 1
                : Math.abs(pos1.getX() - pos2.getX()) + 1);
    }

    private void setAxis(Direction.Axis newAxis) {
        if (axis != newAxis) {
            int oldWidth = selectionWidth(axis);
            int newWidth = selectionWidth(newAxis);
            boolean defaultProfile = positiveInt(carriagewayWidthField.getText(), -1) == oldWidth
                    && nonNegativeInt(sidewalkLeftWidthField.getText(), -1) == 0
                    && nonNegativeInt(sidewalkRightWidthField.getText(), -1) == 0;
            int oldDefaultLaneWidth = Math.max(1, Math.min(3, oldWidth));
            int oldDefaultLaneCount = Math.max(1, oldWidth / oldDefaultLaneWidth);
            boolean defaultLanes = positiveInt(laneWidthField.getText(), -1) == oldDefaultLaneWidth
                    && positiveInt(laneCountField.getText(), -1) == oldDefaultLaneCount;
            if (defaultProfile) carriagewayWidthField.setText(Integer.toString(newWidth));
            if (defaultLanes) {
                int newDefaultLaneWidth = Math.max(1, Math.min(3, newWidth));
                laneWidthField.setText(Integer.toString(newDefaultLaneWidth));
                laneCountField.setText(Integer.toString(Math.max(1, newWidth / newDefaultLaneWidth)));
            }
        }
        axis = newAxis;
        if (axisButton != null) {
            axisButton.setMessage(Component.translatable(
                    "gui.citygen.template.axis", axis.getName().toUpperCase()));
        }
        if (preview != null) preview.setAxis(axis);
    }

    private void loadTemplate(RoadTemplateSummary summary) {
        setAxis(summary.axis());
        nameField.setText(summary.name());
        typeField.setText(summary.roadType().toString());
        surfaceBlockField.setText(blockForRole(summary.blockRoles(), RoadBlockRole.ROAD_SURFACE));
        sidewalkBlockField.setText(blockForRole(summary.blockRoles(), RoadBlockRole.SIDEWALK));
        curbBlockField.setText(blockForRole(summary.blockRoles(), RoadBlockRole.CURB));
        markingBlockField.setText(blockForRole(summary.blockRoles(), RoadBlockRole.ROAD_MARKING));
        decorationBlockField.setText(blockForRole(summary.blockRoles(), RoadBlockRole.DECORATION));
        RoadProfile profile = summary.profile();
        carriagewayWidthField.setText(Integer.toString(profile.carriagewayWidth()));
        sidewalkLeftWidthField.setText(Integer.toString(profile.sidewalkLeftWidth()));
        sidewalkRightWidthField.setText(Integer.toString(profile.sidewalkRightWidth()));
        laneCountField.setText(Integer.toString(profile.laneCount()));
        laneWidthField.setText(Integer.toString((int) Math.round(profile.laneWidth())));
    }

    private static String blockForRole(Map<ResourceLocation, RoadBlockRole> roles, RoadBlockRole wanted) {
        return roles.entrySet().stream()
                .filter(entry -> entry.getValue() == wanted)
                .map(entry -> entry.getKey().toString())
                .collect(java.util.stream.Collectors.joining(", "));
    }

    @Override
    protected void initControls() {
        rootPanel.setDirection(GuiPanel.PanelDirection.HORIZONTAL);
        rootPanel.setCrossAlign(GuiPanel.CrossAlignMode.START);
        rootPanel.setGap(8);
        rootPanel.setPadding(10);

        int columnWidth = Math.max(150, Math.min(220, (width - 20 - 8) / 2));
        int columnHeight = Math.max(160, height - 20);

        GuiPanel left = new GuiPanel(columnWidth, columnHeight);
        left.setDirection(GuiPanel.PanelDirection.VERTICAL);
        left.setGap(3);
        left.setPadding(0);

        GuiPanel right = new GuiPanel(columnWidth, columnHeight);
        right.setDirection(GuiPanel.PanelDirection.VERTICAL);
        right.setGap(3);
        right.setPadding(0);

        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.title")
                .withStyle(ChatFormatting.GOLD)));
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.pos1",
                pos1 == null ? "-" : pos1.toShortString(),
                pos2 == null ? "-" : pos2.toShortString())));
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.preview")
                .withStyle(ChatFormatting.GRAY)));

        if (preview != null) preview.dispose();
        preview = new BlockPreviewWidget(columnWidth, 82);
        preview.setScene(scene);
        preview.setAxis(axis);
        left.addControl(preview);

        axisButton = new GuiButton(Component.translatable(
                "gui.citygen.template.axis", axis.getName().toUpperCase()),
                button -> setAxis(axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X),
                columnWidth, 18);
        left.addControl(axisButton);
        left.addControl(nameField);
        left.addControl(typeField);
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.roles")
                .withStyle(ChatFormatting.GRAY)));
        left.addControl(surfaceBlockField);
        left.addControl(sidewalkBlockField);
        left.addControl(curbBlockField);
        left.addControl(markingBlockField);
        left.addControl(decorationBlockField);

        right.addControl(new GuiLabel(Component.translatable("gui.citygen.template.existing")
                .withStyle(ChatFormatting.GRAY)));
        templateList = new GuiScrollablePanel(columnWidth, 90);
        templateList.setDirection(GuiPanel.PanelDirection.VERTICAL);
        templateList.setGap(2);
        templateList.setPadding(3);
        if (templates.isEmpty()) {
            templateList.addControl(new GuiLabel(Component.translatable("gui.citygen.template.none")));
        } else {
            for (RoadTemplateSummary summary : templates) {
                templateList.addControl(new GuiButton(
                        Component.literal(summary.name() + "  " + summary.length() + "x" + summary.width()
                                + "  " + summary.axis().getName().toUpperCase() + "  " + summary.roadType()),
                        button -> loadTemplate(summary), columnWidth - 12, 15));
            }
        }
        right.addControl(templateList);
        right.addControl(new GuiLabel(Component.translatable("gui.citygen.template.profile")
                .withStyle(ChatFormatting.GRAY)));
        right.addControl(carriagewayWidthField);
        right.addControl(sidewalkLeftWidthField);
        right.addControl(sidewalkRightWidthField);
        right.addControl(laneCountField);
        right.addControl(laneWidthField);
        right.addControl(saveButton(columnWidth));
        right.addControl(new GuiButton(Component.translatable("gui.citygen.done"),
                button -> onClose(), columnWidth, 18));

        rootPanel.addControl(left);
        rootPanel.addControl(right);
    }

    private GuiButton saveButton(int buttonWidth) {
        GuiButton button = new GuiButton(Component.translatable("gui.citygen.template.save"), pressed -> {
            if (pos1 == null || pos2 == null) return;
            String name = nameField.getText().trim();
            ResourceLocation type = ResourceLocation.tryParse(typeField.getText().trim());
            if (type == null) type = RoadTemplateSummary.DEFAULT_ROAD_TYPE;
            final String axisName = axis == Direction.Axis.X ? "x" : "z";
            final String typeName = type.toString();
            final BlockPos from = pos1;
            final BlockPos to = pos2;
            final String surface = surfaceBlockField.getText().trim();
            final String sidewalk = sidewalkBlockField.getText().trim();
            final String curb = curbBlockField.getText().trim();
            final String marking = markingBlockField.getText().trim();
            final String decoration = decorationBlockField.getText().trim();
            final int carriageway = positiveInt(carriagewayWidthField.getText(), selectionWidth(axis));
            final int leftSidewalk = nonNegativeInt(sidewalkLeftWidthField.getText(), 0);
            final int rightSidewalk = nonNegativeInt(sidewalkRightWidthField.getText(), 0);
            final int lanes = positiveInt(laneCountField.getText(), 2);
            final double laneWidth = positiveInt(laneWidthField.getText(), 3);
            CityGenNetwork.sendToServer(CityGenNetwork.SAVE_TEMPLATE, CityGenNetwork.buf(buf -> {
                buf.writeUtf(name);
                buf.writeUtf(axisName);
                buf.writeUtf(typeName);
                buf.writeBlockPos(from);
                buf.writeBlockPos(to);
                buf.writeUtf(surface);
                buf.writeUtf(sidewalk);
                buf.writeUtf(curb);
                buf.writeUtf(marking);
                buf.writeUtf(decoration);
                buf.writeInt(carriageway);
                buf.writeInt(leftSidewalk);
                buf.writeInt(rightSidewalk);
                buf.writeInt(lanes);
                buf.writeDouble(laneWidth);
            }));
            onClose();
        }, buttonWidth, 18);
        button.setActive(pos1 != null && pos2 != null);
        return button;
    }

    private static int positiveInt(String value, int fallback) {
        try { return Math.max(1, Integer.parseInt(value)); }
        catch (NumberFormatException ignored) { return Math.max(1, fallback); }
    }

    private static int nonNegativeInt(String value, int fallback) {
        try { return Math.max(0, Integer.parseInt(value)); }
        catch (NumberFormatException ignored) { return Math.max(0, fallback); }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void removed() {
        if (preview != null) preview.dispose();
        super.removed();
    }
}
