package com.starskyxiii.collapsible_groups.viewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupsOnlyQueryTest {
	@Test
	void queriesWithoutModifiersShareTheNoMatchResult() {
		var noMatch = GroupsOnlyQuery.parse(null);
		assertFalse(noMatch.groupsOnly());
		for (String query : new String[] {"", "stone stairs", "@groupfoo", "@mygroup",
			"@collapsible_other", "x@group", "(@group)", "@group|@groups", "@minecraft"}) {
			assertSame(noMatch, GroupsOnlyQuery.parse(query), query);
		}
	}

	@Test
	void stripsOnlyExactModifiersAndNormalizesWhitespace() {
		for (String token : new String[] {"@GRouP", "@groups", "@Collapsible", "@collapsible_groups"}) {
			var parsed = GroupsOnlyQuery.parse(token);
			assertTrue(parsed.groupsOnly(), token);
			assertEquals("", parsed.strippedQuery(), token);
		}
		var parsed = GroupsOnlyQuery.parse(" \tStone @GROUP\n @minecraft  @Groups\tStairs @groupfoo ");
		assertTrue(parsed.groupsOnly());
		assertEquals("Stone @minecraft Stairs @groupfoo", parsed.strippedQuery());
	}
}
