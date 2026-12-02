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
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * 道路模板工具 GUI：左边是选区的真实方块预览和延伸轴，右边是已有模板列表与保存操作。
 */
public class RoadTemplateScreen extends GuiScreen {
    private final BlockPos pos1;
    private final BlockPos pos2;
    private final List<RoadTemplateSummary> templates;
    private final PreviewScene scene;

    private final GuiLabelTextField nameField =
            new GuiLabelTextField(Component.translatable("gui.citygen.template.name"), 140, 18,
                    Component.literal("my_road"));
    private final GuiLabelTextField typeField =
            new GuiLabelTextField(Component.translatable("gui.citygen.template.type"), 140, 18,
                    Component.literal(RoadTemplateSummary.DEFAULT_ROAD_TYPE.toString()));

    private GuiButton axisButton;
    private GuiScrollablePanel templateList;
    private BlockPreviewWidget preview;

    private Direction.Axis axis = Direction.Axis.X;

    public RoadTemplateScreen(BlockPos pos1, BlockPos pos2, List<RoadTemplateSummary> templates, PreviewScene scene) {
        super(Component.translatable("gui.citygen.template.title"));
        this.pos1 = pos1;
        this.pos2 = pos2;
        this.templates = templates;
        this.scene = scene == null ? PreviewScene.empty() : scene;
        typeField.getTextField().setMaxLength(64);
        nameField.getTextField().setMaxLength(48);
        typeField.getTextField().setCursorToStart();
        nameField.getTextField().setCursorToStart();
    }

    private void setAxis(Direction.Axis newAxis) {
        axis = newAxis;
        if (axisButton != null) {
            axisButton.setMessage(Component.translatable(
                    "gui.citygen.template.axis", axis.getName().toUpperCase()));
        }
        if (preview != null) {
            preview.setAxis(axis);
        }
    }

    private void loadTemplate(RoadTemplateSummary summary) {
        nameField.setText(summary.name());
        typeField.setText(summary.roadType().toString());
        setAxis(summary.axis());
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

        left.addControl(new GuiLabel(
                Component.translatable("gui.citygen.template.title").withStyle(ChatFormatting.GOLD)));
        left.addControl(new GuiLabel(Component.translatable("gui.citygen.template.pos1",
                pos1 == null ? "-" : pos1.toShortString(),
                pos2 == null ? "-" : pos2.toShortString())));
        left.addControl(new GuiLabel(
                Component.translatable("gui.citygen.template.preview").withStyle(ChatFormatting.GRAY)));

        if (preview != null) {
            preview.dispose();
        }
        preview = new BlockPreviewWidget(columnWidth, 96);        preview.setScene(scene);
        preview.setAxis(axis);
        left.addControl(preview);

        axisButton = new GuiButton(Component.translatable(
                "gui.citygen.template.axis", axis.getName().toUpperCase()),
                button -> setAxis(axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X),
                columnWidth, 18);
        left.addControl(axisButton);
        left.addControl(nameField);
        left.addControl(typeField);

        right.addControl(new GuiLabel(
                Component.translatable("gui.citygen.template.existing").withStyle(ChatFormatting.GRAY)));

        templateList = new GuiScrollablePanel(columnWidth, 120);
        templateList.setDirection(GuiPanel.PanelDirection.VERTICAL);
        templateList.setGap(2);
        templateList.setPadding(3);
        if (templates.isEmpty()) {
            templateList.addControl(new GuiLabel(Component.translatable("gui.citygen.template.none")));
        } else {
            for (RoadTemplateSummary summary : templates) {
                templateList.addControl(new GuiButton(
                        Component.literal(summary.name() + "  " + summary.length() + "x" + summary.width()
                                + "  " + summary.axis().getName().toUpperCase()
                                + "  " + summary.roadType()),
                        button -> loadTemplate(summary), columnWidth - 12, 15));
            }
        }
        right.addControl(templateList);

        right.addControl(saveButton(columnWidth));

        right.addControl(new GuiButton(Component.translatable("gui.citygen.done"), button -> onClose(), columnWidth, 18));

        rootPanel.addControl(left);
        rootPanel.addControl(right);
    }

    private GuiButton saveButton(int width) {
        GuiButton button = new GuiButton(Component.translatable("gui.citygen.template.save"), pressed -> {
            if (pos1 == null || pos2 == null) {
                return;
            }
            String name = nameField.getText().trim();
            ResourceLocation type = ResourceLocation.tryParse(typeField.getText().trim());
            if (type == null) {
                type = RoadTemplateSummary.DEFAULT_ROAD_TYPE;
            }
            final String axisName = axis == Direction.Axis.X ? "x" : "z";
            final String typeName = type.toString();
            final BlockPos from = pos1;
            final BlockPos to = pos2;
            CityGenNetwork.sendToServer(CityGenNetwork.SAVE_TEMPLATE, CityGenNetwork.buf(buf -> {
                buf.writeUtf(name);
                buf.writeUtf(axisName);
                buf.writeUtf(typeName);
                buf.writeBlockPos(from);
                buf.writeBlockPos(to);
            }));
            onClose();
        }, width, 18);
        button.setActive(pos1 != null && pos2 != null);
        return button;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        if (preview != null) {
            preview.dispose();
        }
        super.removed();
    }
}
