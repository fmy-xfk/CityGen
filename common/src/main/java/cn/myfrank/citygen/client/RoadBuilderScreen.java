package cn.myfrank.citygen.client;

import cn.myfrank.citygen.gui.GuiButton;
import cn.myfrank.citygen.gui.GuiLabel;
import cn.myfrank.citygen.gui.GuiPanel;
import cn.myfrank.citygen.gui.GuiScreen;
import cn.myfrank.citygen.gui.GuiScrollablePanel;
import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 道路建设工具 GUI：选择要铺的模板（模板里同时记录了道路类型与延伸方向）。
 */
public class RoadBuilderScreen extends GuiScreen {
    private final List<RoadTemplateSummary> templates;
    private final String currentTemplate;
    private final BlockPos start;

    private final GuiScrollablePanel templateList = new GuiScrollablePanel(240, 120);

    public RoadBuilderScreen(List<RoadTemplateSummary> templates, String currentTemplate, BlockPos start) {
        super(Component.translatable("gui.citygen.road.title"));
        this.templates = templates;
        this.currentTemplate = currentTemplate;
        this.start = start;
    }

    @Override
    protected void initControls() {
        rootPanel.setDirection(GuiPanel.PanelDirection.VERTICAL);
        rootPanel.setGap(4);
        rootPanel.setPadding(12);

        rootPanel.addControl(new GuiLabel(
                Component.translatable("gui.citygen.road.title").withStyle(ChatFormatting.GOLD)));
        rootPanel.addControl(new GuiLabel(Component.translatable("gui.citygen.road.current",
                currentTemplate == null || currentTemplate.isEmpty() ? "-" : currentTemplate)));
        rootPanel.addControl(new GuiLabel(Component.translatable("gui.citygen.road.start",
                start == null ? "-" : start.toShortString())));

        templateList.clearControls();
        templateList.setDirection(GuiPanel.PanelDirection.VERTICAL);
        templateList.setGap(2);
        templateList.setPadding(3);
        if (templates.isEmpty()) {
            templateList.addControl(new GuiLabel(Component.translatable("gui.citygen.template.none")));
        } else {
            for (RoadTemplateSummary summary : templates) {
                boolean selected = summary.name().equalsIgnoreCase(currentTemplate);
                Component label = Component.literal((selected ? "* " : "  ") + summary.name()
                        + "  " + summary.length() + "x" + summary.width()
                        + "  " + summary.roadType());
                templateList.addControl(new GuiButton(label, button -> {
                    CityGenNetwork.sendToServer(CityGenNetwork.SELECT_TEMPLATE,
                            CityGenNetwork.buf(buf -> buf.writeUtf(summary.name())));
                    onClose();
                }, 226, 16));
            }
        }
        rootPanel.addControl(templateList);

        rootPanel.addControl(new GuiButton(Component.translatable("gui.citygen.road.clear_start"), button -> {
            CityGenNetwork.sendToServer(CityGenNetwork.CLEAR_START, CityGenNetwork.buf(buf -> {
            }));
            onClose();
        }, 180, 18));

        rootPanel.addControl(new GuiButton(Component.translatable("gui.citygen.done"), button -> onClose(), 180, 18));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
