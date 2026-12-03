// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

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
 * Filter panel. T piece: the run's two arms left/right of a copper hub, the branch arm below it, each with a
 * 3x2 ghost grid and page buttons; the IN arm shows an arrow instead. Extractor: one grid. 4-way and star: a hub diagram
 * with a tab per arm (exit number, or "in"; blue edge = filtered, gold corner = feeds a crafter); clicking a tab shows
 * that arm's grid, pager and crafter pattern beside the diagram.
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
			pagers.add(addRenderableWidget(new ImageButton(x, y + FilterLayout.PAGER + 2, FilterLayout.PAGER, FilterLayout.PAGER,
					FORWARD, b -> click(id + 1))));
			pagerArm.add(arm);
			pagerArm.add(arm);
		}
		updatePagers(); // from the start, not only from the first tick
	}

	/** Keep the page tooltips current ("Page 2/10"); on a 4-way or star piece only the selected arm's pager shows. */
	@Override
	protected void containerTick() {
		super.containerTick();
		updatePagers();
	}

	private void updatePagers() {
		for (int i = 0; i < pagers.size(); i++) {
			pagers.get(i).visible = !layout.junction() || pagerArm.get(i) == menu.selected();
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
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x0 = leftPos;
		int y0 = topPos;
		int w = imageWidth;
		int h = imageHeight;
		// Panel with a bevelled edge.
		g.fill(x0, y0, x0 + w, y0 + h, PANEL_DARK);
		g.fill(x0, y0, x0 + w - 1, y0 + h - 1, PANEL_LIGHT);
		g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + h - 1, PANEL);

		if (layout.mode() == FilterLayout.T) {
			drawPipes(g, x0, y0);
		} else if (layout.junction()) {
			drawHub(g, x0, y0);
		} else if (layout.pipe()) {
			int my = y0 + layout.upgradeY() + 9;
			g.fill(x0 + 20, my - 3, x0 + layout.width() - 20, my + 3, COPPER_DARK);
			g.fill(x0 + 20, my - 2, x0 + layout.width() - 20, my + 2, COPPER);
		}
		drawUpgradeSlot(g, x0 + layout.upgradeX(), y0 + layout.upgradeY());
		for (int arm = 0; arm < layout.arms(); arm++) {
			int gx = x0 + layout.gridX(arm);
			int gy = y0 + layout.gridY(arm);
			if (layout.junction()) {
				if (arm == menu.selected() && layout.isOut(arm)) {
					drawGrid(g, gx, gy, false); // an IN arm: a note instead (extractLabels)
				}
			} else if (layout.isOut(arm)) {
				drawGrid(g, gx, gy, false);
			} else {
				drawInputArrow(g, gx, gy, arm);
			}
		}
		// Crafter pattern per exit that feeds a crafter: a copper-framed display tile.
		for (int p = 0; p < layout.patterns(); p++) {
			int status = menu.patternStatus(p);
			if (status != PatternView.NONE && (!layout.junction() || p == menu.selected())) {
				drawPatternSlot(g, x0 + layout.patternX(p), y0 + layout.patternY(p), status);
			}
		}
		// Contents row: what's in the section now.
		for (int i = 0; i < 4; i++) {
			slot(g, x0 + layout.contentsX() + i * 18, y0 + layout.contentsY(), false);
		}
		// Player inventory slots.
		for (int row = 0; row < 4; row++) {
			int yy = y0 + layout.invY() + (row == 3 ? 58 : row * 18);
			for (int col = 0; col < 9; col++) {
				slot(g, x0 + layout.invX() + col * 18, yy, false);
			}
		}
	}

	/** Copper run between the left and right grids, a hub in the middle, and the branch going down. */
	private void drawPipes(GuiGraphicsExtractor g, int x0, int y0) {
		int midY = y0 + layout.gridY(0) + FilterLayout.GRID_H / 2;
		int left = x0 + layout.gridX(1) + FilterLayout.GRID_W;
		int right = x0 + layout.gridX(0);
		int cx = x0 + layout.width() / 2;
		// Slim pipe (6 px) and a small hub (12 px); each arm only spans the gap it needs.
		g.fill(left, midY - 3, right, midY + 3, COPPER_DARK);
		g.fill(left, midY - 2, right, midY + 2, COPPER);
		int branchTop = y0 + layout.gridY(2);
		g.fill(cx - 3, midY, cx + 3, branchTop, COPPER_DARK);
		g.fill(cx - 2, midY, cx + 2, branchTop, COPPER);
		g.fill(cx - 12, midY - 12, cx + 12, midY + 12, COPPER_DARK); // hub: a copper frame around the redstone slot
		g.fill(cx - 11, midY - 11, cx + 11, midY + 11, COPPER);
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

	/** The arm under the mouse on the hub diagram, or -1. */
	private int tabAt(double mouseX, double mouseY) {
		if (!layout.junction()) {
			return -1;
		}
		for (int arm = 0; arm < layout.arms(); arm++) {
			int x = leftPos + layout.tabX(arm);
			int y = topPos + layout.tabY(arm);
			if (mouseX >= x && mouseX < x + FilterLayout.TAB && mouseY >= y && mouseY < y + FilterLayout.TAB) {
				return arm;
			}
		}
		return -1;
	}

	/**
	 * 4-way / star: copper arms from a hub (holding the redstone slot) out to a tab per arm, each where its arm points
	 * (north and south as diagonals into / out of the screen). OUT tabs are copper, IN tabs grey; the selected tab has
	 * a white outline, a filtered exit a blue edge, an exit into a crafter a gold corner.
	 */
	private void drawHub(GuiGraphicsExtractor g, int x0, int y0) {
		int cx = x0 + FilterLayout.HUB_X;
		int cy = y0 + FilterLayout.HUB_Y;
		for (int pass = 0; pass < 2; pass++) {
			int col = pass == 0 ? COPPER_DARK : COPPER;
			int half = pass == 0 ? 3 : 2;
			for (int arm = 0; arm < layout.arms(); arm++) {
				int tx = x0 + layout.tabX(arm) + FilterLayout.TAB / 2;
				int ty = y0 + layout.tabY(arm) + FilterLayout.TAB / 2;
				int steps = Math.max(Math.abs(tx - cx), Math.abs(ty - cy));
				for (int t = 0; t <= steps; t++) { // a straight or 45-degree run of small squares
					int px = cx + Integer.signum(tx - cx) * Math.min(t, Math.abs(tx - cx));
					int py = cy + Integer.signum(ty - cy) * Math.min(t, Math.abs(ty - cy));
					g.fill(px - half, py - half, px + half, py + half, col);
				}
			}
		}
		g.fill(cx - 12, cy - 12, cx + 12, cy + 12, COPPER_DARK); // hub: a copper frame around the redstone slot
		g.fill(cx - 11, cy - 11, cx + 11, cy + 11, COPPER);
		for (int arm = 0; arm < layout.arms(); arm++) {
			int x = x0 + layout.tabX(arm);
			int y = y0 + layout.tabY(arm);
			int s = FilterLayout.TAB;
			if (arm == menu.selected()) {
				g.fill(x - 2, y - 2, x + s + 2, y + s + 2, PANEL_LIGHT);
			}
			g.fill(x, y, x + s, y + s, layout.isOut(arm) ? COPPER_DARK : SLOT_DARK);
			g.fill(x + 1, y + 1, x + s - 1, y + s - 1, layout.isOut(arm) ? COPPER : SLOT_BG);
			if (layout.isOut(arm) && menu.hasFilter(arm)) {
				g.fill(x + 1, y + s - 3, x + s - 1, y + s - 1, FILTER_BLUE);
			}
			if (menu.patternStatus(arm) != PatternView.NONE) {
				g.fill(x + s - 4, y + 1, x + s - 1, y + 4, CRAFTER_GOLD);
			}
		}
	}

	private static final int FILTER_BLUE = 0xFF509CFF;
	private static final int CRAFTER_GOLD = 0xFFFFC832;

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		int arm = tabAt(event.x(), event.y());
		if (arm >= 0) {
			if (arm != menu.selected()) {
				click(FilterMenu.SELECT + arm);
			}
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
					net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	/**
	 * IN arm: instead of a filter grid, a copper arrow in the grid's place pointing towards the hub
	 * (left arm points right, right arm points left, branch points up).
	 */
	private static void drawInputArrow(GuiGraphicsExtractor g, int x, int y, int arm) {
		int cx = x + FilterLayout.GRID_W / 2;
		int cy = y + FilterLayout.GRID_H / 2;
		int shaft = 14;
		int head = 9;
		for (int[] c : new int[][]{{COPPER_DARK, 1}, {COPPER, 0}}) {
			int col = c[0];
			int o = c[1]; // the dark pass is drawn 1 px bigger as an outline
			switch (arm) {
				case 1 -> { // pointing right (+x)
					g.fill(cx - shaft - o, cy - 3 - o, cx + o, cy + 3 + o, col);
					for (int i = 0; i <= head + o; i++) {
						g.fill(cx + i - o, cy - head + i - o, cx + i + 1, cy + head - i + 1 + o, col);
					}
				}
				case 0 -> { // pointing left (-x)
					g.fill(cx - o, cy - 3 - o, cx + shaft + o, cy + 3 + o, col);
					for (int i = 0; i <= head + o; i++) {
						g.fill(cx - i - 1, cy - head + i - o, cx - i + o, cy + head - i + 1 + o, col);
					}
				}
				default -> { // pointing up (-y)
					g.fill(cx - 3 - o, cy - o, cx + 3 + o, cy + shaft / 2 + 4 + o, col);
					for (int i = 0; i <= head + o; i++) {
						g.fill(cx - head + i - o, cy - i - 1, cx + head - i + 1 + o, cy - i + o, col);
					}
				}
			}
		}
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
	@Override
	protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int tab = tabAt(mouseX, mouseY);
		if (tab >= 0 && menu.getCarried().isEmpty()) {
			List<Component> lines = new ArrayList<>();
			lines.add(armName(tab));
			if (layout.isOut(tab) && menu.hasFilter(tab)) {
				lines.add(Component.translatable("sorting_pipes.menu.arm.filtered").withStyle(ChatFormatting.BLUE));
			}
			if (menu.patternStatus(tab) != PatternView.NONE) {
				lines.add(Component.translatable("sorting_pipes.menu.arm.crafter").withStyle(ChatFormatting.GOLD));
			}
			if (tab != menu.selected()) {
				lines.add(Component.translatable("sorting_pipes.menu.arm.select").withStyle(ChatFormatting.DARK_GRAY));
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
					lines.addAll(getTooltipFromContainerItem(result));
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
		super.extractTooltip(g, mouseX, mouseY);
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

	/** "North · exit 2" / "Down · in" for arm slot {@code arm}. */
	private Component armName(int arm) {
		Component dir = Component.translatable("sorting_pipes.menu.dir." + Direction.values()[layout.dir(arm)].getSerializedName());
		int n = exitNumber(arm);
		return n > 0 ? Component.translatable("sorting_pipes.menu.arm.out", dir, n)
				: Component.translatable("sorting_pipes.menu.arm.in", dir);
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
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		super.extractLabels(g, mouseX, mouseY); // title + "Inventory"
		Component contents = Component.translatable("sorting_pipes.menu.contents");
		g.text(font, contents, layout.contentsX() - font.width(contents) - 5, layout.contentsY() + 5, TEXT, false);
		if (layout.junction()) {
			// Tab labels: exit number, or "in"; then the selected arm's name above its grid.
			for (int arm = 0; arm < layout.arms(); arm++) {
				int n = exitNumber(arm);
				Component label = n > 0 ? Component.literal(String.valueOf(n)) : Component.translatable("sorting_pipes.menu.arm.in_tab");
				int lx = layout.tabX(arm) + (FilterLayout.TAB - font.width(label)) / 2;
				g.text(font, label, lx, layout.tabY(arm) + 3, n > 0 ? 0xFFFFFFFF : TEXT, n > 0);
			}
			int sel = menu.selected();
			g.text(font, armName(sel), layout.gridX(sel), layout.gridY(sel) - 11, TEXT, false);
			if (!layout.isOut(sel)) {
				Component note = Component.translatable("sorting_pipes.menu.arm.in_note");
				g.text(font, note, layout.gridX(sel), layout.gridY(sel) + 6, TEXT_DIM, false);
				Component note2 = Component.translatable("sorting_pipes.menu.arm.in_note2");
				g.text(font, note2, layout.gridX(sel), layout.gridY(sel) + 17, TEXT_DIM, false);
			}
		}
		// Extractor with nothing in its filter: say so inside the empty grid (gone once something's added).
		if (layout.extractor() && !menu.hasFilter(0)) {
			Component none = Component.translatable("sorting_pipes.menu.no_filter");
			g.text(font, none, layout.gridX(0) + (FilterLayout.GRID_W - font.width(none)) / 2,
					layout.gridY(0) + FilterLayout.GRID_H / 2 - 4, TEXT_DIM, false);
		}
	}
}
