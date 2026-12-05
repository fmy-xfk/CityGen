package cn.myfrank.citygen.client;

import cn.myfrank.citygen.client.preview.BlockPreviewWidget;
import cn.myfrank.citygen.gui.GuiButton;
import cn.myfrank.citygen.gui.GuiLabel;
import cn.myfrank.citygen.gui.GuiLabelSlot;
import cn.myfrank.citygen.gui.GuiGhostInventory;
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

/** Road template GUI: preview, item-slot material roles and independent cross-section bands. */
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

    // Material choices are ItemStack slots; the user holds a block item and clicks the slot.
    private final GuiLabelSlot surfaceSlot = materialSlot("gui.citygen.template.role_surface");
    private final GuiLabelSlot bicycleLaneSlot = materialSlot("gui.citygen.template.role_bicycle_lane");
    private final GuiLabelSlot sidewalkSlot = materialSlot("gui.citygen.template.role_sidewalk");
    private final GuiLabelSlot curbSlot = materialSlot("gui.citygen.template.role_curb");
    private final GuiLabelSlot markingSlot = materialSlot("gui.citygen.template.role_marking_primary");
    private final GuiLabelSlot markingSlot2 = materialSlot("gui.citygen.template.role_marking_secondary");
    private final GuiLabelSlot markingSlot3 = materialSlot("gui.citygen.template.role_marking_tertiary");
    private final GuiLabelSlot decorationSlot = materialSlot("gui.citygen.template.role_decoration");

    private final GuiLabelTextField carriagewayWidthField = numberField("gui.citygen.template.carriageway_width", "7");
    private final GuiLabelTextField bicycleLaneLeftWidthField = numberField("gui.citygen.template.bicycle_lane_left_width", "0");
    private final GuiLabelTextField bicycleLaneRightWidthField = numberField("gui.citygen.template.bicycle_lane_right_width", "0");
    private final GuiLabelTextField sidewalkLeftWidthField = numberField("gui.citygen.template.sidewalk_left_width", "0");
    private final GuiLabelTextField sidewalkRightWidthField = numberField("gui.citygen.template.sidewalk_right_width", "0");
    private final GuiLabelTextField laneCountField = numberField("gui.citygen.template.lane_count", "2");
    private final GuiLabelTextField laneWidthField = numberField("gui.citygen.template.lane_width", "3");
    private final GuiLabelTextField markingWidthField = numberField("gui.citygen.template.marking_width", "1");

    private GuiButton axisButton;
    private GuiButton saveButtonWidget;
    private GuiLabel saveStatusLabel;
    private boolean savePending;
    private GuiScrollablePanel templateList;
    private GuiGhostInventory ghostInventory;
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

    private static GuiLabelSlot materialSlot(String translationKey) {
        // Actual width is set from the left scroll panel in initControls().
        return new GuiLabelSlot(Component.translatable(translationKey), 180);
    }

    private static GuiLabel wrappedLabel(String translationKey, int maxWidth) {
        GuiLabel label = new GuiLabel(Component.translatable(translationKey));
        label.setMaxWidth(maxWidth);
        return label;
    }

    private static GuiLabelTextField numberField(String translationKey, String defaultValue) {
        GuiLabelTextField field = new GuiLabelTextField(Component.translatable(translationKey), 42, 18,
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
                    && allZero(bicycleLaneLeftWidthField, bicycleLaneRightWidthField,
                    sidewalkLeftWidthField, sidewalkRightWidthField);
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
            axisButton.setMessage(Component.translatable("gui.citygen.template.axis", axis.getName().toUpperCase()));
        }
        if (preview != null) preview.setAxis(axis);
    }

    private static boolean allZero(GuiLabelTextField... fields) {
        for (GuiLabelTextField field : fields) {
            if (nonNegativeInt(field.getText(), -1) != 0) return false;
        }
        return true;
    }

    private void loadTemplate(RoadTemplateSummary summary) {
        setAxis(summary.axis());
        nameField.setText(summary.name());
        typeField.setText(summary.roadType().toString());
        surfaceSlot.setBlock(firstBlockForRole(summary.blockRoles(), RoadBlockRole.ROAD_SURFACE));
        bicycleLaneSlot.setBlock(firstBlockForRole(summary.blockRoles(), RoadBlockRole.BICYCLE_LANE));
        sidewalkSlot.setBlock(firstBlockForRole(summary.blockRoles(), RoadBlockRole.SIDEWALK));
        curbSlot.setBlock(firstBlockForRole(summary.blockRoles(), RoadBlockRole.CURB));
        List<ResourceLocation> markingBlocks = blocksForRole(summary.blockRoles(), RoadBlockRole.ROAD_MARKING);
        markingSlot.setBlock(markingBlocks.size() > 0 ? markingBlocks.get(0) : null);
        markingSlot2.setBlock(markingBlocks.size() > 1 ? markingBlocks.get(1) : null);
        markingSlot3.setBlock(markingBlocks.size() > 2 ? markingBlocks.get(2) : null);
        decorationSlot.setBlock(firstBlockForRole(summary.blockRoles(), RoadBlockRole.DECORATION));
        RoadProfile profile = summary.profile();
        carriagewayWidthField.setText(Integer.toString(profile.carriagewayWidth()));
        bicycleLaneLeftWidthField.setText(Integer.toString(profile.bicycleLaneLeftWidth()));
        bicycleLaneRightWidthField.setText(Integer.toString(profile.bicycleLaneRightWidth()));
        sidewalkLeftWidthField.setText(Integer.toString(profile.sidewalkLeftWidth()));
        sidewalkRightWidthField.setText(Integer.toString(profile.sidewalkRightWidth()));
        laneCountField.setText(Integer.toString(profile.laneCount()));
        laneWidthField.setText(Integer.toString((int) Math.round(profile.laneWidth())));
        markingWidthField.setText(Integer.toString(profile.markingWidth()));
    }

    private static ResourceLocation firstBlockForRole(Map<ResourceLocation, java.util.Set<RoadBlockRole>> roles,
                                                       RoadBlockRole wanted) {
        return blocksForRole(roles, wanted).stream().findFirst().orElse(null);
    }

    private static List<ResourceLocation> blocksForRole(Map<ResourceLocation, java.util.Set<RoadBlockRole>> roles,
                                                         RoadBlockRole wanted) {
        return roles.entrySet().stream()
                .filter(entry -> entry.getValue().contains(wanted))
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    protected void initControls() {
        rootPanel.setCrossAlign(GuiPanel.CrossAlignMode.START);
        rootPanel.setGap(8);
        rootPanel.setPadding(10);

        // The Ghost Inventory is a fixed 9x4 grid (172px wide, as in StationBuilder).
        // Two columns need at least 390 scaled pixels. Below that, stack the scroll panels
        // vertically so neither the inventory nor the LabelSlot item cells are clipped.
        boolean compactLayout = width < 390;
        int columnWidth;
        int leftHeight;
        int rightHeight;
        if (compactLayout) {
            rootPanel.setDirection(GuiPanel.PanelDirection.VERTICAL);
            columnWidth = Math.max(172, width - 20);
            int availableHeight = Math.max(300, height - 28);
            leftHeight = Math.max(170, (availableHeight * 52) / 100);
            rightHeight = Math.max(130, availableHeight - leftHeight);
        } else {
            rootPanel.setDirection(GuiPanel.PanelDirection.HORIZONTAL);
            int availableWidth = width - 20 - 8;
            columnWidth = Math.max(181, Math.min(300, availableWidth / 2));
            leftHeight = rightHeight = Math.max(160, height - 20);
        }
        // Parent panel has 3px padding on each side. Leave another 2px before its scissor edge.
        int contentWidth = Math.max(162, columnWidth - 8);
        for (GuiLabelSlot slot : new GuiLabelSlot[]{surfaceSlot, bicycleLaneSlot, sidewalkSlot, curbSlot,
                markingSlot, markingSlot2, markingSlot3, decorationSlot}) {
            slot.setOwner(this);
            slot.setControlWidth(contentWidth);
        }

        GuiScrollablePanel left = new GuiScrollablePanel(columnWidth, leftHeight);
        left.setDirection(GuiPanel.PanelDirection.VERTICAL);
        left.setGap(3);
        left.setPadding(3);
        left.setCrossAlign(GuiPanel.CrossAlignMode.START);

        GuiScrollablePanel right = new GuiScrollablePanel(columnWidth, rightHeight);
        right.setDirection(GuiPanel.PanelDirection.VERTICAL);
        right.setGap(3);
        right.setPadding(3);
        right.setCrossAlign(GuiPanel.CrossAlignMode.START);

        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.title")
                .withStyle(ChatFormatting.GOLD)));
        GuiLabel positionLabel = new GuiLabel(Component.translatable("gui.citygen.template.pos1",
                pos1 == null ? "-" : pos1.toShortString(), pos2 == null ? "-" : pos2.toShortString()));
        positionLabel.setMaxWidth(contentWidth);
        left.addControl(positionLabel);
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.preview")
                .withStyle(ChatFormatting.GRAY)));

        if (preview != null) preview.dispose();
        preview = new BlockPreviewWidget(columnWidth - 8, 82);
        preview.setScene(scene);
        preview.setAxis(axis);
        left.addControl(preview);

        axisButton = new GuiButton(Component.translatable(
                "gui.citygen.template.axis", axis.getName().toUpperCase()),
                button -> setAxis(axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X),
                columnWidth - 8, 18);
        left.addControl(axisButton);
        left.addControl(nameField);
        left.addControl(typeField);
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.roles")
                .withStyle(ChatFormatting.GRAY)));
        left.addControl(wrappedLabel("gui.citygen.template.slot_instructions", contentWidth));
        left.addControl(surfaceSlot);
        left.addControl(bicycleLaneSlot);
        left.addControl(sidewalkSlot);
        left.addControl(curbSlot);
        left.addControl(markingSlot);
        left.addControl(markingSlot2);
        left.addControl(markingSlot3);
        left.addControl(decorationSlot);

        // Keep the inventory at the top of its own panel and reserve its exact slot-grid size.
        // This mirrors StationBuilder's middle-properties + right-side GhostInventory layout.
        right.addControl(new GuiLabel(Component.translatable("gui.citygen.template.ghost_inventory")
                .withStyle(ChatFormatting.GRAY)));
        right.addControl(wrappedLabel("gui.citygen.template.ghost_inventory_instructions", contentWidth));
        ghostInventory = new GuiGhostInventory(this);
        ghostInventory.setControlWidth(Math.min(contentWidth, 172));
        right.addControl(ghostInventory);

        right.addControl(new GuiLabel(Component.translatable("gui.citygen.template.existing")
                .withStyle(ChatFormatting.GRAY)));
        templateList = new GuiScrollablePanel(columnWidth - 8, 86);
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
                        button -> loadTemplate(summary), columnWidth - 18, 15));
            }
        }
        right.addControl(templateList);
        right.addControl(new GuiLabel(Component.translatable("gui.citygen.template.profile")
                .withStyle(ChatFormatting.GRAY)));
        right.addControl(carriagewayWidthField);
        right.addControl(bicycleLaneLeftWidthField);
        right.addControl(bicycleLaneRightWidthField);
        right.addControl(sidewalkLeftWidthField);
        right.addControl(sidewalkRightWidthField);
        right.addControl(laneCountField);
        right.addControl(laneWidthField);
        right.addControl(markingWidthField);
        right.addControl(wrappedLabel("gui.citygen.template.width_note", contentWidth));
        saveStatusLabel = new GuiLabel(Component.empty());
        saveStatusLabel.setMaxWidth(columnWidth - 8);
        saveStatusLabel.setForeColor(0xFF7777);
        right.addControl(saveButton(columnWidth - 8));
        right.addControl(saveStatusLabel);
        right.addControl(new GuiButton(Component.translatable("gui.citygen.done"),
                button -> onClose(), columnWidth - 8, 18));

        rootPanel.addControl(left);
        rootPanel.addControl(right);
    }

    private GuiButton saveButton(int buttonWidth) {
        saveButtonWidget = new GuiButton(Component.translatable("gui.citygen.template.save"), pressed -> submitTemplate(),
                buttonWidth, 18);
        saveButtonWidget.setActive(pos1 != null && pos2 != null && !savePending);
        return saveButtonWidget;
    }

    private void submitTemplate() {
        if (savePending) return;
        if (pos1 == null || pos2 == null) {
            setSaveStatus(Component.translatable("message.citygen.template.selection_missing"), false);
            return;
        }

        String name = nameField.getText().trim();
        final String axisName = axis == Direction.Axis.X ? "x" : "z";
        final String typeName = typeField.getText().trim();
        final BlockPos from = pos1;
        final BlockPos to = pos2;
        final String surface = surfaceSlot.blockId();
        final String bicycleLane = bicycleLaneSlot.blockId();
        final String sidewalk = sidewalkSlot.blockId();
        final String curb = curbSlot.blockId();
        final String markingPrimary = markingSlot.blockId();
        final String markingSecondary = markingSlot2.blockId();
        final String markingTertiary = markingSlot3.blockId();
        final String decoration = decorationSlot.blockId();
        final int carriageway = positiveInt(carriagewayWidthField.getText(), selectionWidth(axis));
        final int bicycleLeft = nonNegativeInt(bicycleLaneLeftWidthField.getText(), 0);
        final int bicycleRight = nonNegativeInt(bicycleLaneRightWidthField.getText(), 0);
        final int leftSidewalk = nonNegativeInt(sidewalkLeftWidthField.getText(), 0);
        final int rightSidewalk = nonNegativeInt(sidewalkRightWidthField.getText(), 0);
        final int lanes = positiveInt(laneCountField.getText(), 2);
        final double laneWidth = positiveInt(laneWidthField.getText(), 3);
        final int markingWidth = positiveInt(markingWidthField.getText(), 1);

        savePending = true;
        if (saveButtonWidget != null) saveButtonWidget.setActive(false);
        setSaveStatus(Component.translatable("gui.citygen.template.saving"), true);
        CityGenNetwork.sendToServer(CityGenNetwork.SAVE_TEMPLATE, CityGenNetwork.buf(buf -> {
            buf.writeUtf(name);
            buf.writeUtf(axisName);
            buf.writeUtf(typeName);
            buf.writeBlockPos(from);
            buf.writeBlockPos(to);
            buf.writeUtf(surface);
            buf.writeUtf(bicycleLane);
            buf.writeUtf(sidewalk);
            buf.writeUtf(curb);
            buf.writeUtf(markingPrimary);
            buf.writeUtf(markingSecondary);
            buf.writeUtf(markingTertiary);
            buf.writeUtf(decoration);
            buf.writeInt(carriageway);
            buf.writeInt(bicycleLeft);
            buf.writeInt(bicycleRight);
            buf.writeInt(leftSidewalk);
            buf.writeInt(rightSidewalk);
            buf.writeInt(lanes);
            buf.writeDouble(laneWidth);
            buf.writeInt(markingWidth);
        }));
    }

    private void setSaveStatus(Component message, boolean pendingOrSuccess) {
        if (saveStatusLabel != null) {
            saveStatusLabel.setText(message);
            saveStatusLabel.setForeColor(pendingOrSuccess ? 0xE0D080 : 0xFF7777);
        }
    }

    /** Called when the server returns authoritative template validation. */
    public void handleSaveResult(boolean success, Component message) {
        savePending = false;
        if (success) {
            setSaveStatus(message, true);
            onClose();
            return;
        }
        setSaveStatus(message, false);
        if (saveButtonWidget != null) saveButtonWidget.setActive(true);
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
