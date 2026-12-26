// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import dev.sortingpipes.menu.FilterLayout;
import dev.sortingpipes.menu.FilterMenu;
import dev.sortingpipes.menu.PatternView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Filter panel (0.10.2: every menu; 4-way and star since 0.10.1): a copper hub in the middle holds the redstone slot,
 * and each end of the piece gets a panel beside it, joined to the hub by a pipe (see {@link FilterLayout}). A panel:
 * label line (direction and role; page buttons at its right end), one row of 6 filter tiles for an exit or a grey strip
 * for an end without a filter, and the crafter pattern tile on its outer side. A blue cap where the pipe meets the row
 * marks a filtered exit; the extractor's hub has a funnel on its source side.
 */
public class FilterScreen extends AbstractContainerScreen<FilterMenu> {
	private static final int PANEL = 0xFFC6C6C6;
	private static final int PANEL_DARK = 0xFF555555;
	private static final int PANEL_LIGHT = 0xFFFFFFFF;
	private static final int SLOT_BG = 0xFF8B8B8B;
	private static final int SLOT_DARK = 0xFF373737;
	private static final int COPPER = 0xFFC46F3C;
	private static final int COPPER_DARK = 0xFF8C4A26;
	private static final int GREY_OUT = 0xC0505050;
	// Small page buttons in the style of the creative inventory's pager; the tooltip shows the page.
	private static final WidgetSprites BACK = new WidgetSprites(Identifier.fromNamespaceAndPath("sorting_pipes", "page_back"),
			Identifier.fromNamespaceAndPath("sorting_pipes", "page_back_highlighted"));
	private static final WidgetSprites FORWARD = new WidgetSprites(Identifier.fromNamespaceAndPath("sorting_pipes", "page_forward"),
			Identifier.fromNamespaceAndPath("sorting_pipes", "page_forward_highlighted"));
	private final java.util.List<ImageButton> pagers = new java.util.ArrayList<>();
	private final java.util.List<Integer> pagerArm = new java.util.ArrayList<>();
	private static final int TEXT = 0xFF404040;
	private static final int TEXT_DIM = 0xFF7A7A7A;

	private final FilterLayout layout;

	public FilterScreen(FilterMenu menu, Inventory inv, Component title) {
		super(menu, inv, title, menu.layout().width(), menu.layout().height());
		this.layout = menu.layout();
	}

	@Override
	protected void init() {
		super.init();
		titleLabelX = 8;
		titleLabelY = 6;
		inventoryLabelX = layout.invX();
		inventoryLabelY = layout.invY() - 11;
		for (int arm = 0; arm < layout.arms(); arm++) {
			if (!layout.isOut(arm)) {
				continue; // IN arms have no filter, so no paging
			}
			int x = leftPos + layout.pagerX(arm);
			int y = topPos + layout.pagerY(arm);
			int id = arm * 2;
			pagers.add(addRenderableWidget(new ImageButton(x, y, FilterLayout.PAGER, FilterLayout.PAGER, BACK, b -> click(id))));
			pagers.add(addRenderableWidget(new ImageButton(x + FilterLayout.PAGER + 2, y, FilterLayout.PAGER,
					FilterLayout.PAGER, FORWARD, b -> click(id + 1))));
			pagerArm.add(arm);
			pagerArm.add(arm);
		}
		updatePagers(); // from the start, not only from the first tick
	}

	/** Keep the page tooltips current ("Page 2/10"). */
	@Override
	protected void containerTick() {
		super.containerTick();
		updatePagers();
	}

	private void updatePagers() {
		for (int i = 0; i < pagers.size(); i++) {
			pagers.get(i).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(
					"sorting_pipes.menu.page", menu.page(pagerArm.get(i)) + 1, FilterLayout.PAGES)));
		}
	}

	private void click(int id) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gameMode != null) {
			mc.gameMode.handleInventoryButtonClick(menu.containerId, id);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		int mouseX = g.mouseX(), mouseY = g.mouseY(); // 26.4: the mouse comes with the graphics
		int x0 = leftPos;
		int y0 = topPos;
		int w = imageWidth;
		int h = imageHeight;
		// Panel with a bevelled edge.
		g.fill(x0, y0, x0 + w, y0 + h, PANEL_DARK);
		g.fill(x0, y0, x0 + w - 1, y0 + h - 1, PANEL_LIGHT);
		g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + h - 1, PANEL);

		drawHub(g, x0, y0);
		for (int arm = 0; arm < layout.arms(); arm++) {
			if (layout.isOut(arm)) {
				drawToggle(g, x0 + layout.toggleX(arm), y0 + layout.toggleY(arm), menu.isBlock(arm), toggleAt(mouseX, mouseY) == arm);
			}
		}
		drawUpgradeSlot(g, x0 + layout.upgradeX(), y0 + layout.upgradeY());
		for (int p = 0; p < layout.panels(); p++) {
			int gx = x0 + layout.gridX(p);
			int gy = y0 + layout.gridY(p);
			if (layout.panelFilter(p)) {
				drawGrid(g, gx, gy, false);
			} else {
				drawStrip(g, gx, gy, layout.rowW());
				if (layout.pipe()) { // a copper arrow along the flow: into the hub on the in end, away on the out end
					drawArrow(g, gx + layout.rowW() / 2, gy + 9, layout.leftSide(p) == layout.panelIn(p));
				}
			}
		}
		// Crafter pattern per exit that feeds a crafter: a copper-framed display tile.
		for (int p = 0; p < layout.patterns(); p++) {
			int status = menu.patternStatus(p);
			if (status != PatternView.NONE) {
				drawPatternSlot(g, x0 + layout.patternX(p), y0 + layout.patternY(p), status);
			}
		}
		// Contents column beside the inventory: what's in the section now, as a short pipe items flow down through.
		drawContentsPipe(g, x0, y0);
		// One slot per item the section holds at its copper stage; the rest of the column is solid pipe.
		for (int i = 0; i < PipeNodeBlockEntity.CAPACITY; i++) {
			int sx = x0 + layout.contentsX();
			int sy = y0 + layout.contentsY(i);
			if (menu.slots.get(menu.contentsStart() + i).isActive()) {
				slot(g, sx, sy, false);
			} else {
				g.fill(sx + 1, sy, sx + 17, sy + 18, COPPER_DARK);
				g.fill(sx + 3, sy, sx + 15, sy + 18, COPPER);
			}
		}
		// Player inventory slots.
		for (int row = 0; row < 4; row++) {
			int yy = y0 + layout.invY() + (row == 3 ? 58 : row * 18);
			for (int col = 0; col < 9; col++) {
				slot(g, x0 + layout.invX() + col * 18, yy, false);
			}
		}
	}

	/** Exit number of arm slot {@code arm} (1 = first in the round-robin), or 0 for an IN arm. */
	private int exitNumber(int arm) {
		if (!layout.isOut(arm)) {
			return 0;
		}
		int n = 0;
		for (int i = 0; i <= arm; i++) {
			n += layout.isOut(i) ? 1 : 0;
		}
		return n;
	}

	/** The panel whose label line is under the mouse (left of its page buttons), or -1. */
	private int labelAt(double mouseX, double mouseY) {
		for (int p = 0; p < layout.panels(); p++) {
			int x = leftPos + layout.gridX(p);
			int y = topPos + layout.armTop(p);
			int w = layout.panelFilter(p) ? layout.toggleX(p) - layout.gridX(p) - 2 : layout.rowW();
			if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + FilterLayout.LABEL - 1) {
				return p;
			}
		}
		return -1;
	}

	/**
	 * The hub (holding the redstone slot) and a pipe from it to each panel: straight out of the hub's side for a panel
	 * level with it, otherwise up / down out of the hub's top or bottom (left panels on the left half, right panels on
	 * the right) and then across. Extractor: a funnel on the hub's source side. A filtered exit gets a blue cap where
	 * its pipe meets the row.
	 */
	private void drawHub(GuiGraphicsExtractor g, int x0, int y0) {
		int cx = x0 + layout.hubX();
		int cy = y0 + layout.hubY();
		for (int pass = 0; pass < 2; pass++) {
			int col = pass == 0 ? COPPER_DARK : COPPER;
			int half = pass == 0 ? 3 : 2;
			for (int p = 0; p < layout.panels(); p++) {
				boolean left = layout.leftSide(p);
				int end = x0 + (left ? layout.gridX(p) + layout.rowW() : layout.gridX(p)); // the row's inner edge
				int py = y0 + layout.gridY(p) + FilterLayout.SLOT / 2;
				if (py == cy) {
					g.fill(Math.min(end, cx), py - half, Math.max(end, cx), py + half, col);
				} else {
					int vx = cx + (left ? -7 : 7);
					g.fill(vx - half, Math.min(py, cy) - half, vx + half, Math.max(py, cy) + half, col);
					g.fill(Math.min(end, vx - half), py - half, Math.max(end, vx + half), py + half, col);
				}
			}
			if (layout.extractor()) { // funnel: widening from the hub towards the source panel
				int from = x0 + layout.gridX(1) + layout.rowW();
				for (int x = from; x < cx - 11; x++) {
					int hh = 3 + (cx - 11 - x) * 6 / Math.max(1, cx - 11 - from) + (pass == 0 ? 1 : 0);
					g.fill(x, cy - hh, x + 1, cy + hh, col);
				}
			}
		}
		g.fill(cx - 12, cy - 12, cx + 12, cy + 12, COPPER_DARK); // hub: a copper frame around the redstone slot
		g.fill(cx - 11, cy - 11, cx + 11, cy + 11, COPPER);
		for (int arm = 0; arm < layout.arms(); arm++) {
			if (layout.isOut(arm) && menu.hasFilter(arm)) {
				int x = x0 + (layout.leftSide(arm) ? layout.gridX(arm) + layout.rowW() : layout.gridX(arm) - 2);
				int y = y0 + layout.gridY(arm);
				g.fill(x, y, x + 2, y + FilterLayout.SLOT, menu.isBlock(arm) ? FILTER_PURPLE : FILTER_BLUE);
			}
		}
	}

	/** An end without a filter: a sunken grey strip in the row's place (its note or arrow is drawn on top). */
	private static void drawStrip(GuiGraphicsExtractor g, int x, int y, int w) {
		g.fill(x, y, x + w, y + 18, SLOT_DARK);
		g.fill(x + 1, y + 1, x + w, y + 18, PANEL_LIGHT);
		g.fill(x + 1, y + 1, x + w - 1, y + 17, 0xFFAAAAAA);
	}

	/** A small copper arrow centred on (cx, cy), pointing right or left: shaft and a triangular head, outlined. */
	private static void drawArrow(GuiGraphicsExtractor g, int cx, int cy, boolean right) {
		int dir = right ? 1 : -1;
		for (int[] c : new int[][]{{COPPER_DARK, 1}, {COPPER, 0}}) {
			int o = c[1];
			int tip = cx + dir * 8;
			int back = cx - dir * 10;
			int neck = tip - dir * 5;
			g.fill(Math.min(back, neck) - o, cy - 2 - o, Math.max(back, neck) + o, cy + 2 + o, c[0]);
			for (int i = 0; i <= 6 + o; i++) { // head: columns shrinking towards the tip
				int x = tip - dir * i;
				int hh = i;
				g.fill(Math.min(x, x + dir), cy - hh, Math.max(x, x + dir), cy + hh + 1, c[0]);
			}
		}
	}

	private static final int FILTER_BLUE = 0xFF509CFF;
	private static final int FILTER_PURPLE = 0xFFC85AF0;

	/** The exit arm whose Allow / Block toggle is under the mouse, or -1. */
	private int toggleAt(double mouseX, double mouseY) {
		for (int arm = 0; arm < layout.arms(); arm++) {
			int x = leftPos + layout.toggleX(arm);
			int y = topPos + layout.toggleY(arm);
			if (layout.isOut(arm) && mouseX >= x && mouseX < x + FilterLayout.PAGER && mouseY >= y && mouseY < y + FilterLayout.PAGER) {
				return arm;
			}
		}
		return -1;
	}

	/** Allow / Block toggle (drawn here): a small button with a blue tick (Allow) or a purple no-entry sign (Block). */
	private static void drawToggle(GuiGraphicsExtractor g, int x, int y, boolean block, boolean hovered) {
		g.fill(x, y, x + 10, y + 10, hovered ? PANEL_LIGHT : SLOT_DARK);
		g.fill(x + 1, y + 1, x + 9, y + 9, hovered ? 0xFFE2E2E2 : 0xFFB8B8B8);
		bitmap(g, x + 1, y + 1, block ? NO_ENTRY : TICK, block ? 0xFF8C28B4 : 0xFF1E5AC8);
	}

	private static final String[] TICK = {
			"........",
			".......#",
			"......##",
			"#....##.",
			"##..##..",
			".####...",
			"..##....",
			"........"};
	private static final String[] NO_ENTRY = {
			"..####..",
			".#....#.",
			"#....#.#",
			"#...#..#",
			"#..#...#",
			"#.#....#",
			".#....#.",
			"..####.."};

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		int arm = toggleAt(event.x(), event.y());
		if (arm >= 0) {
			click(FilterMenu.TOGGLE + arm);
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f, 0.25f));
			return true;
		}
		// Page buttons before the slots: 26.4 groups the slots into one widget that takes every click inside its bounds, and
		// the buttons below the first row are inside them (0.10.15).
		for (ImageButton pager : pagers) {
			if (pager.mouseClicked(event, doubleClick)) {
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	/**
	 * A crafter-pattern tile: copper frame (it's information about the exit, not a slot to fill). No pattern yet: a
	 * dim question mark. A pattern that makes nothing: a red "nothing" sign (ring and slash), drawn here.
	 */
	private static void drawPatternSlot(GuiGraphicsExtractor g, int x, int y, int status) {
		g.fill(x - 2, y - 2, x + 20, y + 20, COPPER_DARK);
		g.fill(x - 1, y - 1, x + 19, y + 19, COPPER);
		slot(g, x, y, false);
		if (status == PatternView.NO_PATTERN) {
			bitmap(g, x + 6, y + 5, QUESTION, 0xFF5A5A5A);
		} else if (status == PatternView.INVALID) {
			bitmap(g, x + 3, y + 3, NOTHING, 0xFFB02020);
		}
	}

	private static final String[] QUESTION = {
			".###.",
			"#...#",
			"....#",
			"...#.",
			"..#..",
			"..#..",
			".....",
			"..#.."};
	private static final String[] NOTHING = {
			"....####....",
			"..##....##..",
			".#.......##.",
			".#......#.#.",
			"#......#...#",
			"#.....#....#",
			"#....#.....#",
			"#...#......#",
			".#.#......#.",
			".##.......#.",
			"..##....##..",
			"....####...."};

	/** Draws a small pixel picture ('#' = a pixel of {@code colour}). */
	private static void bitmap(GuiGraphicsExtractor g, int x, int y, String[] rows, int colour) {
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length(); c++) {
				if (rows[r].charAt(c) == '#') {
					g.fill(x + c, y + r, x + c + 1, y + r + 1, colour);
				}
			}
		}
	}

	/** Crafter-pattern tiles: the result's own tooltip plus what it is, or why there's nothing to show. */
	/** 26.4: no tooltip hook on container screens any more; our tooltips are set after the rest of the frame. */
	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		extraTooltips(g, g.mouseX(), g.mouseY());
	}

	private void extraTooltips(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		net.minecraft.world.inventory.Slot hoveredSlot = getHoveredSlot() == null ? null : getHoveredSlot().slot();
		if (overContentsPipe(mouseX, mouseY) && menu.getCarried().isEmpty()) {
			g.setTooltipForNextFrame(font, List.of(Component.translatable("sorting_pipes.menu.contents"),
					Component.translatable("sorting_pipes.menu.contents.hint").withStyle(ChatFormatting.GRAY)),
					java.util.Optional.empty(), mouseX, mouseY);
			return;
		}
		int toggle = toggleAt(mouseX, mouseY);
		if (toggle >= 0 && menu.getCarried().isEmpty()) {
			boolean block = menu.isBlock(toggle);
			String who = layout.extractor() ? ".extractor" : "";
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatable("sorting_pipes.menu.mode." + (block ? "block" : "allow") + who)
					.withStyle(block ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.BLUE));
			if (!menu.hasFilter(toggle)) {
				lines.add(Component.translatable("sorting_pipes.menu.mode.empty").withStyle(ChatFormatting.GRAY));
			}
			lines.add(Component.translatable("sorting_pipes.menu.mode.switch_to_" + (block ? "allow" : "block"))
					.withStyle(ChatFormatting.DARK_GRAY));
			g.setTooltipForNextFrame(font, lines, java.util.Optional.empty(), mouseX, mouseY);
			return;
		}
		int tab = labelAt(mouseX, mouseY);
		if (tab >= 0 && menu.getCarried().isEmpty()) {
			List<Component> lines = new ArrayList<>();
			lines.add(armName(tab));
			if (layout.panelFilter(tab) && menu.hasFilter(tab)) {
				lines.add(menu.isBlock(tab) ? Component.translatable("sorting_pipes.menu.arm.blocking").withStyle(ChatFormatting.LIGHT_PURPLE)
						: Component.translatable("sorting_pipes.menu.arm.filtered").withStyle(ChatFormatting.BLUE));
			}
			if (tab < layout.patterns() && menu.patternStatus(tab) != PatternView.NONE) {
				lines.add(Component.translatable("sorting_pipes.menu.arm.crafter").withStyle(ChatFormatting.GOLD));
			}
			if (layout.panelIn(tab)) {
				lines.add(Component.translatable(layout.extractor() ? "sorting_pipes.menu.arm.funnel_note"
						: "sorting_pipes.menu.arm.in_note").withStyle(ChatFormatting.GRAY));
			}
			g.setTooltipForNextFrame(font, lines, java.util.Optional.empty(), mouseX, mouseY);
			return;
		}
		if (hoveredSlot instanceof FilterMenu.PatternSlot && menu.getCarried().isEmpty()) {
			int p = (hoveredSlot.index - menu.patternStart());
			int status = menu.patternStatus(p);
			List<Component> lines = new ArrayList<>();
			ItemStack result = hoveredSlot.getItem();
			switch (status) {
				case PatternView.OK -> {
					lines.addAll(getTooltipFromItem(net.minecraft.client.Minecraft.getInstance(), result));
					lines.add(Component.translatable("sorting_pipes.menu.pattern").withStyle(ChatFormatting.GOLD));
					addIngredients(lines, p);
					lines.add(Component.translatable("sorting_pipes.menu.pattern.change").withStyle(ChatFormatting.DARK_GRAY));
				}
				case PatternView.INVALID -> {
					lines.add(Component.translatable("sorting_pipes.menu.pattern.invalid").withStyle(ChatFormatting.RED));
					addIngredients(lines, p);
					lines.add(Component.translatable("sorting_pipes.menu.pattern.change").withStyle(ChatFormatting.DARK_GRAY));
				}
				default -> {
					lines.add(Component.translatable("sorting_pipes.menu.pattern.none").withStyle(ChatFormatting.GOLD));
					lines.add(Component.translatable("sorting_pipes.menu.pattern.none.1").withStyle(ChatFormatting.GRAY));
					lines.add(Component.translatable("sorting_pipes.menu.pattern.none.2").withStyle(ChatFormatting.GRAY));
				}
			}
			g.setTooltipForNextFrame(font, lines, status == PatternView.OK ? result.getTooltipImage() : java.util.Optional.empty(),
					mouseX, mouseY);
			return;
		}
	}

	/** "Pattern:", one line per item (letter, count, name), then the 3x3 grid in those letters (dot = locked / unused). */
	private void addIngredients(List<Component> lines, int p) {
		Map<Item, Integer> counts = new LinkedHashMap<>();
		for (int i = 1; i <= 9; i++) {
			ItemStack s = menu.patternItem(p, i);
			if (!s.isEmpty()) {
				counts.merge(s.getItem(), 1, Integer::sum);
			}
		}
		lines.add(Component.translatable("sorting_pipes.menu.pattern.ingredients").withStyle(ChatFormatting.GRAY));
		List<Item> order = new ArrayList<>(counts.keySet());
		for (int k = 0; k < order.size(); k++) {
			lines.add(Component.translatable("sorting_pipes.menu.pattern.ingredient", String.valueOf((char) ('A' + k)),
					counts.get(order.get(k)), new ItemStack(order.get(k)).getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		for (int row = 0; row < 3; row++) {
			StringBuilder sb = new StringBuilder("  ");
			for (int col = 0; col < 3; col++) {
				ItemStack s = menu.patternItem(p, 1 + row * 3 + col);
				sb.append(s.isEmpty() ? '\u00b7' : (char) ('A' + order.indexOf(s.getItem()))).append(' ');
			}
			lines.add(Component.literal(sb.toString()).withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	/**
	 * Panel p's name: "North · exit 2" / "Down · in" (T, 4-way, star), "East · exit" / "West · funnel" (extractor),
	 * "East · out" / "West · in" (pipe).
	 */
	private Component armName(int p) {
		Component dir = Component.translatable("sorting_pipes.menu.dir." + Direction.values()[layout.dir(p)].getSerializedName());
		if (layout.extractor()) {
			return Component.translatable(p == 0 ? "sorting_pipes.menu.arm.exit" : "sorting_pipes.menu.arm.funnel", dir);
		}
		if (layout.pipe()) {
			return Component.translatable(p == 0 ? "sorting_pipes.menu.arm.pipe_out" : "sorting_pipes.menu.arm.in", dir);
		}
		int n = exitNumber(p);
		return n > 0 ? Component.translatable("sorting_pipes.menu.arm.out", dir, n)
				: Component.translatable("sorting_pipes.menu.arm.in", dir);
	}

	/**
	 * The contents column as a length of pipe (drawn here): copper casing along both sides, a pipe start above (a flange
	 * with a dark opening, items come in) and an outlet below (items leave), each with a small chevron pointing down.
	 */
	private void drawContentsPipe(GuiGraphicsExtractor g, int x0, int y0) {
		int cx = x0 + layout.contentsX();
		int top = y0 + layout.invY();
		int bottom = y0 + layout.stubBottomY();
		g.fill(cx - 2, top, cx, bottom, COPPER_DARK); // casing
		g.fill(cx - 1, top, cx, bottom, COPPER);
		g.fill(cx + 18, top, cx + 20, bottom, COPPER_DARK);
		g.fill(cx + 18, top, cx + 19, bottom, COPPER);
		int sx = x0 + layout.stubX();
		int w = FilterLayout.STUB_W;
		int st = y0 + layout.stubTopY();
		g.fill(sx, st, sx + w, st + 3, COPPER_DARK); // start: flange with an opening
		g.fill(sx + 1, st + 1, sx + w - 1, st + 2, COPPER);
		g.fill(sx + 4, st + 1, sx + w - 4, st + 2, SLOT_DARK);
		g.fill(sx + 2, st + 3, sx + w - 2, top, COPPER_DARK); // body down to the column
		g.fill(sx + 3, st + 3, sx + w - 3, top, COPPER);
		chevron(g, sx + w / 2, st + 4);
		int body = bottom + FilterLayout.STUB_BOTTOM_H - 3;
		g.fill(sx + 2, bottom, sx + w - 2, body, COPPER_DARK); // outlet: body, then a flange with the opening below
		g.fill(sx + 3, bottom, sx + w - 3, body, COPPER);
		chevron(g, sx + w / 2, bottom + 1);
		g.fill(sx, body, sx + w, body + 3, COPPER_DARK);
		g.fill(sx + 1, body, sx + w - 1, body + 2, COPPER);
		g.fill(sx + 4, body + 1, sx + w - 4, body + 2, SLOT_DARK);
	}

	/** A 5 x 3 downward chevron in dark copper, centred on x. */
	private static void chevron(GuiGraphicsExtractor g, int x, int y) {
		for (int r = 0; r < 3; r++) {
			g.fill(x - 3 + r, y + r, x - 2 + r, y + r + 1, COPPER_DARK);
			g.fill(x + 2 - r, y + r, x + 3 - r, y + r + 1, COPPER_DARK);
		}
	}

	/** Is the mouse over the contents pipe (its start, outlet or casing; the slots show their items' tooltips)? */
	private boolean overContentsPipe(double mouseX, double mouseY) {
		double x = mouseX - leftPos;
		double y = mouseY - topPos;
		int sx = layout.stubX();
		int cx = layout.contentsX();
		boolean stubs = x >= sx && x < sx + FilterLayout.STUB_W
				&& ((y >= layout.stubTopY() && y < layout.invY())
				|| (y >= layout.stubBottomY() && y < layout.stubBottomY() + FilterLayout.STUB_BOTTOM_H));
		boolean casing = y >= layout.invY() && y < layout.stubBottomY()
				&& ((x >= cx - 2 && x < cx) || (x >= cx + 18 && x < cx + 20));
		return stubs || casing;
	}

	/** The upgrade slot; a faint red tint while empty shows that redstone dust goes here. */
	private void drawUpgradeSlot(GuiGraphicsExtractor g, int x, int y) {
		slot(g, x, y, false);
		if (menu.slots.get(layout.arms() * FilterLayout.PER_PAGE).getItem().isEmpty()) {
			g.fill(x + 1, y + 1, x + 17, y + 17, 0x40C81E1E);
		}
	}

	private void drawGrid(GuiGraphicsExtractor g, int x, int y, boolean greyed) {
		for (int i = 0; i < FilterLayout.PER_PAGE; i++) {
			slot(g, x + (i % FilterLayout.COLS) * FilterLayout.SLOT, y + (i / FilterLayout.COLS) * FilterLayout.SLOT, greyed);
		}
	}

	private static void slot(GuiGraphicsExtractor g, int x, int y, boolean greyed) {
		g.fill(x, y, x + 18, y + 18, SLOT_DARK);
		g.fill(x + 1, y + 1, x + 18, y + 18, PANEL_LIGHT);
		g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
		if (greyed) {
			g.fill(x, y, x + 18, y + 18, GREY_OUT);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g) {
		super.extractLabels(g); // title + "Inventory"
		int mouseX = g.mouseX(), mouseY = g.mouseY();
		// Each panel's label line: "North · exit 2" (in ends dimmed); strips without a filter say why (not the pipe's).
		for (int p = 0; p < layout.panels(); p++) {
			boolean in = layout.panelIn(p);
			g.text(font, armName(p), layout.gridX(p) + 1, layout.armTop(p) + 1, in ? TEXT_DIM : TEXT, false);
			if (in && !layout.pipe()) {
				Component note = Component.translatable(layout.extractor() ? "sorting_pipes.menu.arm.funnel_row"
						: "sorting_pipes.menu.arm.in_row");
				g.text(font, note, layout.gridX(p) + (layout.rowW() - font.width(note)) / 2, layout.gridY(p) + 5, TEXT_DIM, false);
			}
		}
		// Extractor with nothing in its filter: say so inside the empty row (gone once something's added).
		if (layout.extractor() && !menu.hasFilter(0)) {
			Component none = Component.translatable("sorting_pipes.menu.no_filter");
			g.text(font, none, layout.gridX(0) + (layout.rowW() - font.width(none)) / 2, layout.gridY(0) + 5, TEXT_DIM, false);
		}
	}
}
