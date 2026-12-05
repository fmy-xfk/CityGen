package cn.myfrank.citygen.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * A read-only 36-slot view of the player's inventory, modeled after StationBuilder's
 * GhostInventory. Left-click copies a block item to the screen's ghost cursor; it never
 * moves or consumes the real inventory stack. Clicking again or right/middle-clicking clears it.
 */
public final class GuiGhostInventory extends GuiControl {
    private static final int COLUMNS = 9;
    private static final int ROWS = 4;
    private static final int SLOT = 18;
    private final GuiScreen owner;

    public GuiGhostInventory(GuiScreen owner) {
        super(0, 0, 172, 80);
        this.owner = owner;
    }

    public void setControlWidth(int width) {
        // 9 columns need 162px. Keep StationBuilder's 172px default, but allow the
        // horizontal padding to collapse on very narrow screens instead of clipping slots.
        this.w = Math.max(COLUMNS * SLOT, Math.min(172, width));
    }

    private int slotX(int index) {
        int horizontalPadding = Math.max(0, (w - COLUMNS * SLOT) / 2);
        return x + horizontalPadding + (index % COLUMNS) * SLOT;
    }

    private int slotY(int index) {
        // Match vanilla inventory presentation: three main-inventory rows, then hotbar.
        return y + (index < 9 ? 58 : (index / 9 - 1) * SLOT);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!isVisible()) return;
        Minecraft minecraft = Minecraft.getInstance();
        Inventory inventory = minecraft.player == null ? null : minecraft.player.getInventory();

        graphics.fill(x, y, x + w, y + h, 0xEE161616);
        graphics.renderOutline(x, y, w, h, 0xFF999999);
        ItemStack tooltipStack = ItemStack.EMPTY;

        for (int index = 0; index < 36; index++) {
            int sx = slotX(index);
            int sy = slotY(index);
            boolean hovered = mouseX >= sx && mouseX < sx + SLOT
                    && mouseY >= sy && mouseY < sy + SLOT;

            ItemStack stack = inventory == null ? ItemStack.EMPTY : inventory.getItem(index);
            ItemStack selected = owner.getCursorStack();
            boolean selectedItem = !selected.isEmpty() && !stack.isEmpty()
                    && selected.getItem() == stack.getItem();
            int border = hovered || selectedItem ? 0xFFFFD45A : 0xFF8B8B8B;
            graphics.fill(sx, sy, sx + SLOT, sy + SLOT, border);
            graphics.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1,
                    selectedItem ? 0xFF66552D : hovered ? 0xFF454545 : 0xFF242424);
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, sx + 1, sy + 1);
                graphics.renderItemDecorations(minecraft.font, stack, sx + 1, sy + 1);
                if (hovered) tooltipStack = stack;
            }
        }

        if (!tooltipStack.isEmpty()) graphics.renderTooltip(minecraft.font, tooltipStack, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isVisible() || !isMouseOver(mouseX, mouseY)) return false;
        if (button == 1 || button == 2) {
            owner.clearCursorStack();
            return true;
        }
        if (button != 0) return true;

        int clickedIndex = -1;
        for (int index = 0; index < 36; index++) {
            int sx = slotX(index);
            int sy = slotY(index);
            if (mouseX >= sx && mouseX < sx + SLOT && mouseY >= sy && mouseY < sy + SLOT) {
                clickedIndex = index;
                break;
            }
        }
        if (clickedIndex == -1) return true;

        // Like StationBuilder, left-click toggles the ghost cursor: pick up if empty,
        // otherwise clear it. The selected stack remains in the real player inventory.
        if (!owner.getCursorStack().isEmpty()) {
            owner.clearCursorStack();
            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return true;
        ItemStack stack = minecraft.player.getInventory().getItem(clickedIndex);
        if (stack.isEmpty()) return true;
        if (stack.getItem() instanceof BlockItem) {
            owner.setCursorStack(stack);
        } else {
            minecraft.player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "gui.citygen.template.ghost_inventory_block_only", stack.getHoverName()), true);
        }
        return true;
    }
}
