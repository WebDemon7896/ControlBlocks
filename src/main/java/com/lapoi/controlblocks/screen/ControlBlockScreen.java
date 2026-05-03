package com.lapoi.controlblocks.screen;

import com.lapoi.controlblocks.network.ModNetwork;
import com.lapoi.controlblocks.network.SaveModePacket;
import com.lapoi.controlblocks.network.SaveScriptPacket;
import com.lapoi.controlblocks.script.ExecutionMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

public class ControlBlockScreen extends Screen
{
    private final BlockPos blockPos;
    private EditBox nameField;
    private EditBox tickField;
    private String currentCode;
    private ExecutionMode currentMode;
    private int repeatInterval;
    private String currentName;

    private static final int CONTENT_WIDTH  = 300;
    private static final int ELEMENT_HEIGHT = 20;
    private static final int GAP            = 6;
    private static final int BUTTON_SMALL   = 20;

    // total height is fixed so layout doesn't shift when switching modes
    private static final int TOTAL_HEIGHT =
            BUTTON_SMALL + GAP
                    + ELEMENT_HEIGHT + GAP
                    + ELEMENT_HEIGHT + GAP * 2
                    + ELEMENT_HEIGHT + GAP
                    + ELEMENT_HEIGHT + GAP
                    + ELEMENT_HEIGHT;

    public ControlBlockScreen(BlockPos blockPos, String currentCode, ExecutionMode mode, int repeatInterval, String blockName)
    {
        super(Component.literal("Control Block"));
        this.blockPos       = blockPos;
        this.currentCode    = currentCode;
        this.currentMode    = mode;
        this.repeatInterval = repeatInterval;
        this.currentName    = blockName == null ? "Untitled ControlBlock" : blockName;
    }

    @Override
    protected void init()
    {
        int cx = this.width / 2;
        int startY = (this.height - TOTAL_HEIGHT) / 2;
        int y = startY;

        // top bar
        this.addRenderableWidget(Button.builder(Component.literal("💾"), b -> save())
                .bounds(cx - CONTENT_WIDTH / 2, y, BUTTON_SMALL, BUTTON_SMALL).build());

        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(cx - CONTENT_WIDTH / 2 + BUTTON_SMALL + 4, y, BUTTON_SMALL, BUTTON_SMALL).build());

        this.addRenderableWidget(Button.builder(Component.literal("ⓘ"), b ->
                        net.minecraft.Util.getPlatform().openUri("https://control-blocks-mod.gitbook.io/control-blocks-mod-docs/"))
                .bounds(cx + CONTENT_WIDTH / 2 - BUTTON_SMALL, y, BUTTON_SMALL, BUTTON_SMALL).build());

        y += BUTTON_SMALL + GAP;
        y += ELEMENT_HEIGHT + GAP; // title space — drawn in render()

        // block name field
        nameField = new EditBox(this.font, cx - CONTENT_WIDTH / 2, y, CONTENT_WIDTH, ELEMENT_HEIGHT,
                Component.literal("Block Name"));
        nameField.setMaxLength(64);
        nameField.setValue(currentName);
        this.addRenderableWidget(nameField);
        y += ELEMENT_HEIGHT + GAP * 2;

        // edit code button
        final int editY = y;
        this.addRenderableWidget(Button.builder(Component.literal("[>_] Edit Code"), b -> {
            saveName();
            net.minecraft.client.Minecraft.getInstance().setScreen(
                    new ControlBlockCodeScreen(blockPos, currentCode, currentMode, repeatInterval, currentName));
        }).bounds(cx - CONTENT_WIDTH / 2, editY, CONTENT_WIDTH, ELEMENT_HEIGHT).build());
        y += ELEMENT_HEIGHT + GAP;

        // mode selector
        int modeW = CONTENT_WIDTH / 3;
        final int modeY = y;

        this.addRenderableWidget(Button.builder(
                Component.literal(currentMode == ExecutionMode.PULSE ? "[Pulse]" : "Pulse"), b -> {
                    currentMode = ExecutionMode.PULSE;
                    rebuildWidgets();
                }).bounds(cx - CONTENT_WIDTH / 2, modeY, modeW, ELEMENT_HEIGHT).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(currentMode == ExecutionMode.REPEAT ? "[Repeat]" : "Repeat"), b -> {
                    currentMode = ExecutionMode.REPEAT;
                    rebuildWidgets();
                }).bounds(cx - CONTENT_WIDTH / 2 + modeW, modeY, modeW, ELEMENT_HEIGHT).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(currentMode == ExecutionMode.REDSTONE ? "[Redstone]" : "Redstone"), b -> {
                    currentMode = ExecutionMode.REDSTONE;
                    rebuildWidgets();
                }).bounds(cx - CONTENT_WIDTH / 2 + modeW * 2, modeY, modeW, ELEMENT_HEIGHT).build());

        y += ELEMENT_HEIGHT + GAP;

        // tick field — hidden for Pulse mode but always reserves space
        int labelW = this.font.width("Ticks: ") + 4;
        tickField = new EditBox(this.font,
                cx - CONTENT_WIDTH / 2 + labelW, y,
                CONTENT_WIDTH - labelW, ELEMENT_HEIGHT,
                Component.literal("Ticks"));
        tickField.setMaxLength(6);
        tickField.setValue(String.valueOf(repeatInterval));
        tickField.setFilter(s -> s.isEmpty() || s.matches("[0-9]+"));

        boolean showTick = currentMode != ExecutionMode.PULSE;
        tickField.setEditable(showTick);
        tickField.setVisible(showTick);
        this.addRenderableWidget(tickField);
    }

    @Override
    protected void rebuildWidgets()
    {
        saveName();
        if (tickField != null) repeatInterval = parseTickField();
        this.clearWidgets();
        this.init();
    }

    private void saveName()
    {
        if (nameField != null) currentName = nameField.getValue();
    }

    private int parseTickField()
    {
        if (tickField == null) return repeatInterval;
        try { return Math.max(1, Math.min(72000, Integer.parseInt(tickField.getValue()))); }
        catch (NumberFormatException e) { return repeatInterval; }
    }

    private void save()
    {
        saveName();
        if (tickField != null) repeatInterval = parseTickField();
        ModNetwork.CHANNEL.sendToServer(new SaveScriptPacket(blockPos, currentCode, currentName));
        ModNetwork.CHANNEL.sendToServer(new SaveModePacket(blockPos, currentMode, repeatInterval));
        this.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        this.renderBackground(graphics);

        int cx = this.width / 2;
        int startY = (this.height - TOTAL_HEIGHT) / 2;

        int titleY = startY + BUTTON_SMALL + GAP;
        graphics.drawCenteredString(this.font, "Control Block", cx, titleY + 6, 0xFFFFFF);

        if (currentMode != ExecutionMode.PULSE)
        {
            int tickY = startY + BUTTON_SMALL + GAP
                    + ELEMENT_HEIGHT + GAP
                    + ELEMENT_HEIGHT + GAP * 2
                    + ELEMENT_HEIGHT + GAP
                    + ELEMENT_HEIGHT + GAP;
            graphics.drawString(this.font, "Ticks:", cx - CONTENT_WIDTH / 2, tickY + 6, 0xAAAAAA);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}