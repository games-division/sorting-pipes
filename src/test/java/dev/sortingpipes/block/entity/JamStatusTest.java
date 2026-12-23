// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import dev.sortingpipes.block.PipeStatus;
import dev.sortingpipes.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** README "Jams and colours": amber shows a real jam, without flickering (every colour change redraws the area). */
class JamStatusTest {
	private PipeNodeBlockEntity be;

	@BeforeAll
	static void start() {
		TestGame.start();
	}

	@BeforeEach
	void piece() {
		be = new PipeNodeBlockEntity(BlockPos.ZERO, ModBlocks.COPPER_PIPE.defaultBlockState());
	}

	/** One step per letter: S = full and stuck, m = not. Returns the colour after each: J = amber, - = plain. */
	private String steps(String in) {
		StringBuilder out = new StringBuilder();
		for (char c : in.toCharArray()) {
			be.setStatus(be.jamStatus(c == 'S'));
			out.append(be.runStatus() == PipeStatus.JAMMED ? 'J' : '-');
		}
		return out.toString();
	}

	@Test
	void waitingEveryOtherStepIsNormalFlow() {
		assertEquals("----------", steps("SmSmSmSmSm"));
	}

	@Test
	void stuckTwoStepsInARowIsAJam() {
		assertEquals("-JJJ", steps("SSSS"));
	}

	@Test
	void amberGoesOnceItFlowsAgain() {
		assertEquals("-JJJJJ--", steps("SSmmmmmm"));
	}

	@Test
	void amberGoesEvenIfItThenWaitsEveryOtherStep() {
		assertTrue(steps("SSSmSmSmSmSmSm").endsWith("-----"));
	}

	@Test
	void aSlowExitKeepsAFullLineSteadilyAmber() {
		assertEquals("-JJJJJJJJJJJJJJ", steps("SSSSmmSSSmmSSSm"));
	}

	@Test
	void aPieceOnlySleepsOnceItsColourIsFinal() {
		steps("S");
		assertFalse(be.jamSettled(true), "stuck for one step: could still turn amber");
		steps("S");
		assertTrue(be.jamSettled(true));
		steps("m");
		assertFalse(be.jamSettled(false), "amber that is about to go");
		steps("mmmm");
		assertTrue(be.jamSettled(false));
	}
}
