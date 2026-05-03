package com.lapoi.controlblocks.screen;

import com.lapoi.controlblocks.ControlBlocksMod;
import com.lapoi.controlblocks.block.ControlBlock;
import com.lapoi.controlblocks.network.ModNetwork;
import com.lapoi.controlblocks.network.SaveModePacket;
import com.lapoi.controlblocks.network.SaveScriptPacket;
import com.lapoi.controlblocks.script.ExecutionMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

import javax.naming.ldap.Control;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ControlBlockCodeScreen extends Screen
{
    private final BlockPos blockPos;
    private final ExecutionMode mode;
    private final int repeatInterval;
    private final String blockName;

    private List<String> lines = new ArrayList<>();

    private int cursorLine = 0;
    private int cursorCol  = 0;
    private int selectLine = -1;
    private int selectCol  = -1;
    private int scrollOffset = 0;
    private boolean isDragging = false;

    private static final int PADDING        = 10;
    private static final int LINE_HEIGHT    = 12;
    private static final int LINE_NUM_WIDTH = 40;
    private static final int EDITOR_Y       = 35;

    private static final int COL_BACKGROUND  = 0xFF1E1E1E;
    private static final int COL_EDITOR_BG   = 0xFF252526;
    private static final int COL_LINE_NUM    = 0xFF858585;
    private static final int COL_CURSOR      = 0xFFFFFFFF;
    private static final int COL_CURRENT_LN  = 0xFF2A2A2A;
    private static final int COL_SELECTION   = 0x664488FF;

    // syntax highlight colors
    private static final int COL_DEFAULT    = 0xFFD4D4D4; // white-ish
    private static final int COL_KEYWORD    = 0xFFC678DD; // vivid purple
    private static final int COL_FUNCTION   = 0xFF61AFEF; // sky-blue
    private static final int COL_STRING     = 0xFF98C379; // soft-green
    private static final int COL_NUMBER     = 0xFFFCA23D; // orange
    private static final int COL_COMMENT    = 0xFF808080; // gray
    private static final int COL_OPERATOR   = 0xFF6DC8D6; // teal/cyan

    private static final Set<String> KEYWORDS = Set.of(
            "var", "if", "elseif", "else", "end", "then", "true", "false",
            "while", "for", "function", "return"
    );
    private static final Set<String> FUNCTIONS = Set.of(
            "log", "run", "randint", "round", "abs", "outpower", "inpower", "get"
    );
    private static final Set<String> GET_KEYS = Set.of(
            "time", "weather", "players", "light", "biome", "block",
            "player.health", "player.food", "player.air", "player.level",
            "player.x", "player.y", "player.z", "player.name", "player.gamemode"
    );
    private static final String OPERATORS = "+-*/=<>!.";

    public ControlBlockCodeScreen(BlockPos blockPos, String currentCode, ExecutionMode mode, int repeatInterval, String blockName)
    {
        super(Component.literal("ControlScript Editor"));
        this.blockPos  = blockPos;
        this.mode      = mode;
        this.repeatInterval = repeatInterval;
        this.blockName = blockName == null ? "" : blockName;

        if (currentCode == null || currentCode.isEmpty()) { lines.add(""); }
        else { for (String l : currentCode.replace("\r", "").split("\n", -1)) lines.add(l); }
    }

    @Override
    protected void init()
    {
        this.addRenderableWidget(Button.builder(Component.literal("💾"), b -> save())
                .bounds(this.width - 56, 5, 20, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.onClose())
                .bounds(this.width - 30, 5, 20, 20).build());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (button == 0 && isInEditor(mouseX, mouseY))
        {
            positionCursorFromMouse(mouseX, mouseY);
            selectLine = cursorLine;
            selectCol  = cursorCol;
            isDragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy)
    {
        if (button == 0 && isDragging) { positionCursorFromMouse(mouseX, mouseY); return true; }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        if (button == 0) isDragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta)
    {
        scrollOffset = Math.max(0, scrollOffset - (int) delta);
        return true;
    }

    private boolean isInEditor(double mx, double my)
    {
        return mx >= PADDING && mx <= this.width - PADDING && my >= EDITOR_Y;
    }

    private void positionCursorFromMouse(double mx, double my)
    {
        int editorX = PADDING + LINE_NUM_WIDTH;
        int visIdx = (int)((my - EDITOR_Y) / LINE_HEIGHT);
        int lineIdx = Math.max(0, Math.min(lines.size() - 1, visIdx + scrollOffset));
        cursorLine = lineIdx;
        String line = lines.get(lineIdx);
        int col = 0, bestDist = Integer.MAX_VALUE;
        for (int i = 0; i <= line.length(); i++)
        {
            int charX = editorX + this.font.width(line.substring(0, i));
            int dist = Math.abs((int) mx - charX);
            if (dist < bestDist) { bestDist = dist; col = i; }
        }
        cursorCol = col;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        boolean ctrl  = (modifiers & 2) != 0;
        boolean shift = (modifiers & 1) != 0;

        if (ctrl && keyCode == 67) { doCopy();  return true; }
        if (ctrl && keyCode == 88) { doCut();   return true; }
        if (ctrl && keyCode == 86) { doPaste(); return true; }
        if (ctrl && keyCode == 65) { doSelectAll(); return true; }

        if (keyCode == 263) { if (!shift) clearSelection(); else startSelectionIfNeeded(); if (cursorCol > 0) cursorCol--; else if (cursorLine > 0) { cursorLine--; cursorCol = lines.get(cursorLine).length(); } return true; }
        if (keyCode == 262) { if (!shift) clearSelection(); else startSelectionIfNeeded(); if (cursorCol < lines.get(cursorLine).length()) cursorCol++; else if (cursorLine < lines.size() - 1) { cursorLine++; cursorCol = 0; } return true; }
        if (keyCode == 265) { if (!shift) clearSelection(); else startSelectionIfNeeded(); if (cursorLine > 0) { cursorLine--; cursorCol = Math.min(cursorCol, lines.get(cursorLine).length()); } return true; }
        if (keyCode == 264) { if (!shift) clearSelection(); else startSelectionIfNeeded(); if (cursorLine < lines.size() - 1) { cursorLine++; cursorCol = Math.min(cursorCol, lines.get(cursorLine).length()); } return true; }

        if (keyCode == 258) { deleteSelection(); String line = lines.get(cursorLine); lines.set(cursorLine, line.substring(0, cursorCol) + "    " + line.substring(cursorCol)); cursorCol += 4; return true; }

        if (keyCode == 257 || keyCode == 335) { deleteSelection(); String cur = lines.get(cursorLine); lines.set(cursorLine, cur.substring(0, cursorCol)); cursorLine++; lines.add(cursorLine, cur.substring(cursorCol)); cursorCol = 0; return true; }

        if (keyCode == 259)
        {
            if (hasSelection()) { deleteSelection(); return true; }
            if (cursorCol > 0) { String line = lines.get(cursorLine); lines.set(cursorLine, line.substring(0, cursorCol - 1) + line.substring(cursorCol)); cursorCol--; }
            else if (cursorLine > 0) { String cur = lines.remove(cursorLine); cursorLine--; cursorCol = lines.get(cursorLine).length(); lines.set(cursorLine, lines.get(cursorLine) + cur); }
            return true;
        }

        if (keyCode == 261)
        {
            if (hasSelection()) { deleteSelection(); return true; }
            String line = lines.get(cursorLine);
            if (cursorCol < line.length()) lines.set(cursorLine, line.substring(0, cursorCol) + line.substring(cursorCol + 1));
            else if (cursorLine < lines.size() - 1) lines.set(cursorLine, line + lines.remove(cursorLine + 1));
            return true;
        }

        if (keyCode == 32) { deleteSelection(); String line = lines.get(cursorLine); lines.set(cursorLine, line.substring(0, cursorCol) + " " + line.substring(cursorCol)); cursorCol++; return true; }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers)
    {
        if (c == ' ') return true;
        deleteSelection();
        String line = lines.get(cursorLine);
        lines.set(cursorLine, line.substring(0, cursorCol) + c + line.substring(cursorCol));
        cursorCol++;
        return true;
    }

    private boolean hasSelection() { return selectLine != -1 && (selectLine != cursorLine || selectCol != cursorCol); }
    private void clearSelection()  { selectLine = -1; selectCol = -1; }
    private void startSelectionIfNeeded() { if (selectLine == -1) { selectLine = cursorLine; selectCol = cursorCol; } }
    private void doSelectAll() { selectLine = 0; selectCol = 0; cursorLine = lines.size() - 1; cursorCol = lines.get(cursorLine).length(); }

    private int[] getOrderedSelection()
    {
        int sl = selectLine, sc = selectCol, el = cursorLine, ec = cursorCol;
        if (sl > el || (sl == el && sc > ec)) return new int[]{el, ec, sl, sc};
        return new int[]{sl, sc, el, ec};
    }

    private String getSelectedText()
    {
        if (!hasSelection()) return "";
        int[] s = getOrderedSelection();
        int sl = s[0], sc = s[1], el = s[2], ec = s[3];
        if (sl == el) return lines.get(sl).substring(sc, ec);
        StringBuilder sb = new StringBuilder(lines.get(sl).substring(sc));
        for (int i = sl + 1; i < el; i++) sb.append("\n").append(lines.get(i));
        sb.append("\n").append(lines.get(el), 0, ec);
        return sb.toString();
    }

    private void deleteSelection()
    {
        if (!hasSelection()) return;
        int[] s = getOrderedSelection();
        int sl = s[0], sc = s[1], el = s[2], ec = s[3];
        String startPart = lines.get(sl).substring(0, sc);
        String endLine   = lines.get(el);
        String endPart   = ec <= endLine.length() ? endLine.substring(ec) : "";
        for (int i = el; i > sl; i--) lines.remove(i);
        lines.set(sl, startPart + endPart);
        cursorLine = sl; cursorCol = sc;
        clearSelection();
    }

    private void doCopy() { net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(hasSelection() ? getSelectedText() : lines.get(cursorLine)); }

    private void doCut()
    {
        if (!hasSelection()) { net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(lines.get(cursorLine)); lines.set(cursorLine, ""); cursorCol = 0; return; }
        doCopy(); deleteSelection();
    }

    private void doPaste()
    {
        String clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
        if (clip == null || clip.isEmpty()) return;
        clip = clip.replace("\r", "");
        deleteSelection();
        String[] pasted = clip.split("\n", -1);
        if (pasted.length == 1)
        {
            String line = lines.get(cursorLine);
            lines.set(cursorLine, line.substring(0, cursorCol) + pasted[0] + line.substring(cursorCol));
            cursorCol += pasted[0].length();
        }
        else
        {
            String before = lines.get(cursorLine).substring(0, cursorCol);
            String after  = lines.get(cursorLine).substring(cursorCol);
            lines.set(cursorLine, before + pasted[0]);
            for (int i = 1; i < pasted.length - 1; i++) lines.add(cursorLine + i, pasted[i]);
            int last = cursorLine + pasted.length - 1;
            lines.add(last, pasted[pasted.length - 1] + after);
            cursorLine = last;
            cursorCol  = pasted[pasted.length - 1].length();
        }
    }

    // draws one line with syntax highlighting
    private void drawHighlightedLine(GuiGraphics graphics, String line, int x, int y)
    {
        int i = 0;
        int drawX = x;

        while (i < line.length())
        {
            char c = line.charAt(i);

            // single-line comment
            if (c == '-' && i + 1 < line.length() && line.charAt(i + 1) == '-')
            {
                graphics.drawString(this.font, line.substring(i), drawX, y, COL_COMMENT, false);
                return;
            }

            // string literal
            if (c == '"')
            {
                int end = i + 1;
                while (end < line.length() && line.charAt(end) != '"') end++;
                if (end < line.length()) end++;
                String tok = line.substring(i, end);
                graphics.drawString(this.font, tok, drawX, y, COL_STRING, false);
                drawX += this.font.width(tok);
                i = end;
                continue;
            }

            // number
            if (Character.isDigit(c) || (c == '-' && i + 1 < line.length() && Character.isDigit(line.charAt(i + 1)) && (i == 0 || !Character.isLetterOrDigit(line.charAt(i - 1)))))
            {
                int end = i;
                if (line.charAt(end) == '-') end++;
                while (end < line.length() && (Character.isDigit(line.charAt(end)) || line.charAt(end) == '.')) end++;
                String tok = line.substring(i, end);
                graphics.drawString(this.font, tok, drawX, y, COL_NUMBER, false);
                drawX += this.font.width(tok);
                i = end;
                continue;
            }

            // identifier / keyword / function
            if (Character.isLetter(c) || c == '_' || c == '@')
            {
                int end = i;
                while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_' || line.charAt(end) == ':' || (line.charAt(end) == '.' && end + 1 < line.length() && Character.isLetter(line.charAt(end + 1))))) end++;
                String tok = line.substring(i, end);
                int color;
                if (KEYWORDS.contains(tok))       color = COL_KEYWORD;
                else if (FUNCTIONS.contains(tok)) color = COL_FUNCTION;
                else if (GET_KEYS.contains(tok))  color = COL_STRING;
                else                              color = COL_DEFAULT;
                graphics.drawString(this.font, tok, drawX, y, color, false);
                drawX += this.font.width(tok);
                i = end;
                continue;
            }

            // operator
            if (OPERATORS.indexOf(c) >= 0)
            {
                int end = i;
                while (end < line.length() && OPERATORS.indexOf(line.charAt(end)) >= 0) end++;
                String tok = line.substring(i, end);
                graphics.drawString(this.font, tok, drawX, y, COL_OPERATOR, false);
                drawX += this.font.width(tok);
                i = end;
                continue;
            }

            // default: single char
            String tok = String.valueOf(c);
            graphics.drawString(this.font, tok, drawX, y, COL_DEFAULT, false);
            drawX += this.font.width(tok);
            i++;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        graphics.fill(0, 0, this.width, this.height, COL_BACKGROUND);

        int editorX      = PADDING + LINE_NUM_WIDTH;
        int editorHeight = this.height - EDITOR_Y - PADDING;
        int visibleLines = editorHeight / LINE_HEIGHT;

        // auto-scroll to keep cursor visible
        if (cursorLine < scrollOffset) scrollOffset = cursorLine;
        if (cursorLine >= scrollOffset + visibleLines) scrollOffset = cursorLine - visibleLines + 1;

        String title = blockName.isEmpty() ? "ControlScript Editor" : blockName;
        graphics.drawString(this.font, title, PADDING, 10, 0xFFFFFF);
        graphics.fill(PADDING, EDITOR_Y, this.width - PADDING, this.height - PADDING, COL_EDITOR_BG);

        int[] sel = hasSelection() ? getOrderedSelection() : null;

        for (int i = 0; i < visibleLines; i++)
        {
            int lineIdx = i + scrollOffset;
            if (lineIdx >= lines.size()) break;

            int y = EDITOR_Y + i * LINE_HEIGHT;
            String lineText = lines.get(lineIdx);

            if (lineIdx == cursorLine)
                graphics.fill(PADDING, y, this.width - PADDING, y + LINE_HEIGHT, COL_CURRENT_LN);

            // selection highlight
            if (sel != null)
            {
                int sl = sel[0], sc = sel[1], el = sel[2], ec = sel[3];
                if (lineIdx >= sl && lineIdx <= el)
                {
                    int selStartCol = Math.min((lineIdx == sl) ? sc : 0,               lineText.length());
                    int selEndCol   = Math.min((lineIdx == el) ? ec : lineText.length(), lineText.length());
                    int selX1 = editorX + this.font.width(lineText.substring(0, selStartCol));
                    int selX2 = editorX + this.font.width(lineText.substring(0, selEndCol));
                    if (selX2 > selX1) graphics.fill(selX1, y, selX2, y + LINE_HEIGHT, COL_SELECTION);
                }
            }

            // line number
            graphics.drawString(this.font, String.valueOf(lineIdx + 1), PADDING + 2, y + 2, COL_LINE_NUM, false);

            // syntax highlighted text
            drawHighlightedLine(graphics, lineText, editorX, y + 2);

            // cursor
            if (lineIdx == cursorLine)
            {
                int cursorX = editorX + this.font.width(lineText.substring(0, Math.min(cursorCol, lineText.length())));
                graphics.fill(cursorX, y + 1, cursorX + 1, y + LINE_HEIGHT - 1, COL_CURSOR);
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void save()
    {
        String script = String.join("\n", lines);
        if (script.length() > ControlBlocksMod.MAX_SCRIPT_LENGTH) {
            if (ControlBlocksMod.DO_COPY_BEFORE_CRASH) {
                doSelectAll();
                doCopy();
            }
            this.onClose();
            if (ControlBlocksMod.DO_COPY_BEFORE_CRASH) {
                Component.literal("[ControlBlock] ℹ️ Info: Script copied.");
            }
            Component.literal("[ControlBlocks] ❌ Error: Script Length is too big. Limit: " + ControlBlocksMod.MAX_SCRIPT_LENGTH + ", Script Length: " + script.length() + ". Please reduce your script length.");
        } else {
            ModNetwork.CHANNEL.sendToServer(new SaveScriptPacket(blockPos, script, blockName));
            ModNetwork.CHANNEL.sendToServer(new SaveModePacket(blockPos, mode, repeatInterval));
            this.onClose();
        }
    }

    @Override public boolean isPauseScreen()    { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
}