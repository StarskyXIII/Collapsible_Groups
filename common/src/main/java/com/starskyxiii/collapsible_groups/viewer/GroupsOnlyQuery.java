package com.starskyxiii.collapsible_groups.viewer;

import java.util.Objects;

/** The groups-only modifier shared by viewer search integrations. */
public record GroupsOnlyQuery(boolean groupsOnly, String strippedQuery) {
	private static final GroupsOnlyQuery NO_MATCH = new GroupsOnlyQuery(false, null);

	public static GroupsOnlyQuery parse(String query) {
		if (query == null || query.indexOf('@') < 0) return NO_MATCH;

		StringBuilder stripped = null;
		for (int start = 0; start < query.length();) {
			if (Character.isWhitespace(query.charAt(start))) {
				start++;
				continue;
			}
			int end = start + 1;
			while (end < query.length() && !Character.isWhitespace(query.charAt(end))) end++;
			if (isModifier(query, start, end)) {
				if (stripped == null) {
					stripped = new StringBuilder(query.length());
					appendNormalizedPrefix(stripped, query, start);
				}
			} else if (stripped != null) {
				if (!stripped.isEmpty()) stripped.append(' ');
				stripped.append(query, start, end);
			}
			start = end;
		}
		return stripped == null ? NO_MATCH : new GroupsOnlyQuery(true, stripped.toString());
	}

	private static boolean isModifier(String query, int start, int end) {
		String token = switch (end - start) {
			case 6 -> "@group";
			case 7 -> "@groups";
			case 12 -> "@collapsible";
			case 19 -> "@collapsible_groups";
			default -> null;
		};
		return token != null && query.regionMatches(true, start, token, 0, token.length());
	}

	private static void appendNormalizedPrefix(StringBuilder stripped, String query, int end) {
		boolean space = false;
		for (int i = 0; i < end; i++) {
			char c = query.charAt(i);
			if (Character.isWhitespace(c)) {
				space = !stripped.isEmpty();
			} else {
				if (space) stripped.append(' ');
				space = false;
				stripped.append(c);
			}
		}
	}

	public String searchText(String original) {
		return groupsOnly ? strippedQuery : original;
	}

	/** Parse when a viewer submits a changed query. Layout and rendering can read the cached result. */
	public static final class Cache {
		private String text;
		private GroupsOnlyQuery parsed = NO_MATCH;

		public GroupsOnlyQuery update(String query) {
			if (!Objects.equals(text, query)) {
				parsed = parse(query);
				text = query;
			}
			return parsed;
		}

		public GroupsOnlyQuery current() {
			return parsed;
		}

		public boolean groupsOnly(String query) {
			return parsed.groupsOnly() && Objects.equals(text, query);
		}
	}
}
