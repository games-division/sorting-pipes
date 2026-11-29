// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

import dev.sortingpipes.menu.FilterLayout;
import dev.sortingpipes.menu.FilterMenu;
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
 * 4x4 ghost grid and page buttons; the IN arm is greyed out. Extractor: one grid.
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
	}

	/** Keep the page tooltips current ("Page 2/10"). */
	@Override
	protected void containerTick() {
		super.containerTick();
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

		if (!layout.extractor()) {
			drawPipes(g, x0, y0);
		}
		for (int arm = 0; arm < layout.arms(); arm++) {
			drawGrid(g, x0 + layout.gridX(arm), y0 + layout.gridY(arm), !layout.isOut(arm));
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
		g.fill(cx - 6, midY - 6, cx + 6, midY + 6, COPPER_DARK);
		g.fill(cx - 5, midY - 5, cx + 5, midY + 5, COPPER);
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
		int order = 0;
		for (int arm = 0; arm < layout.arms(); arm++) {
			boolean out = layout.isOut(arm);
			if (out) {
				order++;
			}
			Component label;
			if (layout.extractor()) {
				label = Component.translatable("sorting_pipes.menu.pull_all");
			} else {
				Component dir = Component.translatable("sorting_pipes.dir." + Direction.from3DDataValue(
						layout.dir(arm)).getSerializedName());
				label = out
						? Component.translatable("sorting_pipes.menu.arm", dir, Component.literal("•".repeat(order)))
						: Component.translatable("sorting_pipes.menu.arm", dir, Component.translatable("sorting_pipes.menu.no_filter"));
			}
			int colour = out ? TEXT : TEXT_DIM;
			if (!layout.extractor() && arm == 2) {
				// Branch arm: label to the left of its grid, so the copper branch pipe above stays clear.
				g.text(font, label, layout.gridX(arm) - 4 - font.width(label), layout.gridY(arm) + FilterLayout.GRID_H / 2 - 4, colour, false);
			} else {
				g.text(font, label, layout.gridX(arm) + (FilterLayout.GRID_W - font.width(label)) / 2, layout.gridY(arm) - 10, colour, false);
			}
		}
	}
}
