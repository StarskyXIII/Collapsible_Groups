package com.starskyxiii.collapsible_groups.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class EmiProjectionCacheTest {
	@Test void twoIndexSidebarsKeepTheirOwnProjectionsAndSearchChangesStayLocal() {
		EmiProjectionController.Cache search = new EmiProjectionController.Cache();
		EmiProjectionController.Cache index = new EmiProjectionController.Cache();
		List<EmiIngredient> source = new ArrayList<>();
		var ready = ready(1, 3);
		AtomicInteger searchBuilds = new AtomicInteger();
		AtomicInteger indexBuilds = new AtomicInteger();
		var searchResult = search.project(source, true, "stone", false, ready, () -> result(searchBuilds));
		var indexResult = index.project(source, false, "", false, ready, () -> result(indexBuilds));
		for (int i = 0; i < 5; i++) {
			assertSame(searchResult, search.project(source, true, "stone", false, ready, () -> result(searchBuilds)));
			assertSame(indexResult, index.project(source, false, "", false, ready, () -> result(indexBuilds)));
		}
		assertNotSame(searchResult, search.project(source, true, "dirt", false, ready, () -> result(searchBuilds)));
		assertSame(indexResult, index.project(source, false, "", false, ready, () -> result(indexBuilds)));
		assertEquals(2, searchBuilds.get());
		assertEquals(1, indexBuilds.get());
	}

	@Test void groupsOnlyModeInvalidatesTheSameTextAndSource() {
		var cache = new EmiProjectionController.Cache();
		List<EmiIngredient> source = List.of();
		var ready = ready(1, 1);
		var builds = new AtomicInteger();
		var normal = cache.project(source, true, "@group", false, ready, () -> result(builds));
		var groups = cache.project(source, true, "@group", true, ready, () -> result(builds));
		assertNotSame(normal, groups);
		assertSame(groups, cache.project(source, true, "@group", true, ready, () -> result(builds)));
		assertNotSame(groups, cache.project(source, true, "@group", false, ready, () -> result(builds)));
		assertEquals(3, builds.get());
	}

	@Test void emptyAndLoneGroupQueriesRequestRepopulationOnlyOnRenderModeTransitions() {
		var search = new EmiIndexSearch();
		var cache = new EmiProjectionController.Cache();
		var repopulationFrames = new ArrayList<Integer>();
		var queries = List.of("", "", "@group", "@group", "", "");
		for (int frame = 0; frame < queries.size(); frame++) {
			String text = queries.get(frame);
			assertEquals("", search.prepare(text, () -> true));
			if (cache.renderedGroupsOnlyChanged(search.groupsOnly(text))) {
				repopulationFrames.add(frame);
			}
		}
		assertEquals(List.of(2, 4), repopulationFrames);
	}

	@Test void expansionInvalidationRebuildsEverySidebar() {
		EmiProjectionController.Cache left = new EmiProjectionController.Cache();
		EmiProjectionController.Cache right = new EmiProjectionController.Cache();
		List<EmiIngredient> source = new ArrayList<>();
		var ready = ready(1, 2);
		AtomicInteger builds = new AtomicInteger();
		left.project(source, false, "", false, ready, () -> result(builds));
		right.project(source, true, "stone", false, ready, () -> result(builds));
		EmiProjectionController.clearCache();
		left.project(source, false, "", false, ready, () -> result(builds));
		right.project(source, true, "stone", false, ready, () -> result(builds));
		assertEquals(4, builds.get());
	}

	@Test void sourceIdentityEpochAndIndexRevisionEachInvalidateProjection() {
		EmiProjectionController.Cache cache = new EmiProjectionController.Cache();
		List<EmiIngredient> first = new ArrayList<>();
		List<EmiIngredient> replacement = new ArrayList<>();
		AtomicInteger builds = new AtomicInteger();
		cache.project(first, true, "", false, ready(1, 1), () -> result(builds));
		cache.project(replacement, true, "", false, ready(1, 1), () -> result(builds));
		cache.project(replacement, true, "", false, ready(2, 1), () -> result(builds));
		cache.project(replacement, true, "", false, ready(2, 2), () -> result(builds));
		assertEquals(4, builds.get());
	}

	@Test void pendingBootstrapOrIndexFallbackIsNeverMemoized() {
		EmiProjectionController.Cache cache = new EmiProjectionController.Cache();
		List<EmiIngredient> source = new ArrayList<>();
		AtomicInteger builds = new AtomicInteger();
		var pending = new EmiViewerAdapter.ProjectionCacheKey(1, true, false, 1);
		cache.project(source, true, "", false, pending, () -> result(builds));
		cache.project(source, true, "", false, pending, () -> result(builds));
		var published = cache.project(source, true, "", false, ready(1, 2), () -> result(builds));
		assertSame(published, cache.project(source, true, "", false, ready(1, 2), () -> result(builds)));
		assertEquals(3, builds.get());
	}

	@Test void invalidationDuringBuildCannotPublishAReusableStaleProjection() {
		EmiProjectionController.Cache cache = new EmiProjectionController.Cache();
		List<EmiIngredient> source = new ArrayList<>();
		AtomicInteger builds = new AtomicInteger();
		cache.project(source, true, "", false, ready(1, 1), () -> {
			EmiProjectionController.clearCache();
			return result(builds);
		});
		cache.project(source, true, "", false, ready(1, 1), () -> result(builds));
		assertEquals(2, builds.get());
	}

	private static EmiViewerAdapter.ProjectionCacheKey ready(long epoch, long revision) {
		return new EmiViewerAdapter.ProjectionCacheKey(epoch, true, true, revision);
	}

	private static List<? extends EmiIngredient> result(AtomicInteger builds) {
		builds.incrementAndGet();
		return new ArrayList<>();
	}
}
