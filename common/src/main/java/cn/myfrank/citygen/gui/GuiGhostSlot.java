package cn.myfrank.citygen.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** An 18x18 material selector driven by the screen's Ghost Inventory cursor. */
public final class GuiGhostSlot extends GuiControl {
    public static final int SLOT_SIZE = 18;
    private GuiScreen owner;
    private ItemStack stack = ItemStack.EMPTY;

    public GuiGhostSlot(GuiScreen owner) {
        super(0, 0, SLOT_SIZE, SLOT_SIZE);
        this.owner = owner;
    }

    public void setOwner(GuiScreen owner) {
        this.owner = owner;
    }

    public boolean ownerCursorAvailable() {
        return owner != null && !owner.getCursorStack().isEmpty();
    }

    public ItemStack cursorStack() {
        return owner == null ? ItemStack.EMPTY : owner.getCursorStack();
    }

    public String blockId() {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return "";
        return BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()).toString();
    }

    public ItemStack getStack() {
        return stack.copy();
    }

    public void setStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) {
            this.stack = ItemStack.EMPTY;
            return;
        }
        this.stack = stack.copy();
        this.stack.setCount(1);
    }

    public void setBlock(ResourceLocation id) {
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            stack = ItemStack.EMPTY;
            return;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block.asItem() instanceof BlockItem) setStack(new ItemStack(block.asItem()));
        else stack = ItemStack.EMPTY;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!isVisible()) return;
        boolean hovered = isMouseOver(mouseX, mouseY);
        graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, hovered ? 0xFFFFFFFF : 0xFF8B8B8B);
        graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, 0xFF222222);
        if (!stack.isEmpty()) graphics.renderItem(stack, x + 1, y + 1);
        if (hovered) {
            graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, 0x55FFFFFF);
            if (!stack.isEmpty()) graphics.renderTooltip(Minecraft.getInstance().font, stack, mouseX, mouseY);
            else graphics.renderTooltip(Minecraft.getInstance().font,
                    Component.translatable("gui.citygen.template.slot_hint"), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isVisible() || !isMouseOver(mouseX, mouseY)) return false;
        ItemStack selected = owner == null ? ItemStack.EMPTY : owner.getCursorStack();
        if (!selected.isEmpty() && selected.getItem() instanceof BlockItem) {
            // Match StationBuilder's GhostSlot: keep the cursor so one pick can populate many roles.
            setStack(selected);
        } else if (button == 1 || button == 2) {
            stack = ItemStack.EMPTY;
        } else if (button == 0) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("gui.citygen.template.select_from_ghost_inventory"), true);
            }
        }
        return true;
    }
}
