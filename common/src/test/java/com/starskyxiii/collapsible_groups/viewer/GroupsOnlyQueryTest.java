package com.starskyxiii.collapsible_groups.viewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroupsOnlyQueryTest {
	@Test void reusesNoMatchForOrdinaryQueriesAndNonExactTokens() {
		var noMatch = GroupsOnlyQuery.parse(null);
		assertFalse(noMatch.groupsOnly());
		assertSame(noMatch, GroupsOnlyQuery.parse(""));
		String ordinary = "  Iron   sword  ";
		assertSame(noMatch, GroupsOnlyQuery.parse(ordinary));
		assertSame(ordinary, noMatch.searchText(ordinary));
		for (String query : new String[]{"@groupfoo", "@mygroup", "@collapsible_other", "-@group",
			"word@group", "@group|iron", "\"@group\""}) {
			assertSame(noMatch, GroupsOnlyQuery.parse(query));
		}
	}

	@Test void recognizesAllAliasesAndNormalizesCombinedQueries() {
		for (String token : new String[]{"@GROUP", "@Groups", "@Collapsible", "@COLLAPSIBLE_GROUPS"}) {
			var parsed = GroupsOnlyQuery.parse(token);
			assertTrue(parsed.groupsOnly());
			assertEquals("", parsed.strippedQuery());
		}
		var parsed = GroupsOnlyQuery.parse("  Iron\t ore\n@GROUP  @minecraft  @collapsible_groups\t @groupfoo ");
		assertTrue(parsed.groupsOnly());
		assertEquals("Iron ore @minecraft @groupfoo", parsed.strippedQuery());
	}

	@Test void queryCacheReusesTheParseAndClearsItsMode() {
		var cache = new GroupsOnlyQuery.Cache();
		var parsed = cache.update("@group iron");
		assertSame(parsed, cache.update(new String("@group iron")));
		assertTrue(cache.groupsOnly("@group iron"));
		assertFalse(cache.groupsOnly(""));
		assertFalse(cache.update("").groupsOnly());
		assertFalse(cache.groupsOnly("@group iron"));
	}
}
