package com.starskyxiii.collapsible_groups.viewer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GroupsOnlyQueryTest {
	@Test void normalSearchReusesNoMatch() {
		var noMatch = GroupsOnlyQuery.parse(null);
		assertFalse(noMatch.groupsOnly());
		for (String query : List.of("", "oak wood", "@create", "@groupfoo", "@mygroup",
			"@collapsible_other", "@collapsible_groups_extra", "wood@group", "-@group", "@group|wood")) {
			assertSame(noMatch, GroupsOnlyQuery.parse(query), query);
		}
	}

	@Test void stripsOnlyExactCaseInsensitiveTokensAndNormalizesWhitespace() {
		for (String token : List.of("@group", "@GROUPS", "@Collapsible", "@collapsible_groups")) {
			assertEquals(new GroupsOnlyQuery(true, ""), GroupsOnlyQuery.parse(token));
			assertEquals(new GroupsOnlyQuery(true, "wood @create @groupfoo"),
				GroupsOnlyQuery.parse("\t" + token + "  wood\n@group\t@create @groupfoo "));
		}
		assertEquals(new GroupsOnlyQuery(true, "wood"), GroupsOnlyQuery.parse("wood @collapsible"));
	}

	@Test void retainsTheResultUntilTheTextChanges() {
		var cache = new GroupsOnlyQuery.Cache();
		var active = cache.update("@group wood");
		assertSame(active, cache.update(new String("@group wood")));
		assertFalse(cache.update("wood").groupsOnly());
	}
}
