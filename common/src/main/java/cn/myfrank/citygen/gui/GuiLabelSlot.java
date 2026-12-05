package cn.myfrank.citygen.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Label + GhostSlot composite, following StationBuilder's GuiLabelSlot layout pattern. */
public final class GuiLabelSlot extends GuiPanel {
    private static final int GAP = 3;
    private static final int SLOT_SIZE = GuiGhostSlot.SLOT_SIZE;

    private final Component fullLabel;
    private final GuiLabel label;
    private final GuiGhostSlot ghostSlot;
    private int requestedWidth;

    public GuiLabelSlot(Component label, int width) {
        super(width, 22);
        this.fullLabel = label;
        this.label = new GuiLabel(label);
        this.ghostSlot = new GuiGhostSlot(null);
        setDirection(PanelDirection.HORIZONTAL);
        setMajorAlign(MajorAlignMode.START);
        setCrossAlign(CrossAlignMode.CENTER);
        setGap(GAP);
        setPadding(0);
        setBackgroundVisible(true);
        setBorderVisible(true);
        addControl(this.label);
        addControl(this.ghostSlot);
        setControlWidth(width);
    }

    public void setOwner(GuiScreen owner) {
        ghostSlot.setOwner(owner);
    }

    public void setControlWidth(int width) {
        requestedWidth = Math.max(SLOT_SIZE + GAP + 4, width);
        this.w = requestedWidth;
        int labelWidth = Math.max(0, requestedWidth - SLOT_SIZE - GAP - 4);
        // Keep the translatable Component instead of snapshotting getString() into a
        // literal. The label therefore follows the active language after resource reloads.
        label.setText(fullLabel);
        label.setMaxWidth(labelWidth);
        this.h = Math.max(22, label.getHeight() + 4);
    }

    public String blockId() {
        return ghostSlot.blockId();
    }

    public ItemStack getStack() {
        return ghostSlot.getStack();
    }

    public void setStack(ItemStack stack) {
        ghostSlot.setStack(stack);
    }

    public void setBlock(ResourceLocation id) {
        ghostSlot.setBlock(id);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(Minecraft.getInstance().font, fullLabel, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isVisible() || !isMouseOver(mouseX, mouseY)) return false;
        // The complete LabelSlot row is clickable; this keeps the icon cell easy to hit
        // without making the slot spill outside the scissor-clipped column.
        if (button == 1 || button == 2) {
            ghostSlot.setStack(ItemStack.EMPTY);
            return true;
        }
        if (button == 0 && ghostSlot.ownerCursorAvailable()) {
            ghostSlot.setStack(ghostSlot.cursorStack());
            return true;
        }
        if (button == 0) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("gui.citygen.template.select_from_ghost_inventory"), true);
            }
        }
        return true;
    }
}
