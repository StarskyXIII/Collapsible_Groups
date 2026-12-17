package com.starskyxiii.collapsible_groups.viewer;

import java.util.Objects;

/** Extracts the groups-only modifier from an ingredient viewer search. */
public record GroupsOnlyQuery(boolean groupsOnly, String strippedQuery) {
	private static final GroupsOnlyQuery NO_MATCH = new GroupsOnlyQuery(false, "");

	public static GroupsOnlyQuery parse(String query) {
		if (query == null || query.indexOf('@') < 0) return NO_MATCH;

		for (int start = query.indexOf('@'); start >= 0; start = query.indexOf('@', start + 1)) {
			if (start > 0 && !Character.isWhitespace(query.charAt(start - 1))) continue;
			int end = tokenEnd(query, start);
			if (isModifier(query, start, end - start)) return stripModifiers(query);
		}
		return NO_MATCH;
	}

	private static GroupsOnlyQuery stripModifiers(String query) {
		StringBuilder remaining = new StringBuilder(query.length());
		int end = 0;
		while (end < query.length()) {
			int start = end;
			while (start < query.length() && Character.isWhitespace(query.charAt(start))) start++;
			end = tokenEnd(query, start);
			if (start == end) break;

			if (!isModifier(query, start, end - start)) {
				if (!remaining.isEmpty()) remaining.append(' ');
				remaining.append(query, start, end);
			}
		}
		return new GroupsOnlyQuery(true, remaining.toString());
	}

	private static int tokenEnd(String query, int start) {
		int end = start;
		while (end < query.length() && !Character.isWhitespace(query.charAt(end))) end++;
		return end;
	}

	private static boolean isModifier(String query, int start, int length) {
		String modifier = switch (length) {
			case 6 -> "@group";
			case 7 -> "@groups";
			case 12 -> "@collapsible";
			case 19 -> "@collapsible_groups";
			default -> null;
		};
		return modifier != null && query.regionMatches(true, start, modifier, 0, length);
	}

	/** Updated at search invalidation or dispatch, and read without parsing during projection. */
	public static final class Cache {
		private String text;
		private GroupsOnlyQuery current = NO_MATCH;

		public GroupsOnlyQuery update(String query) {
			if (!Objects.equals(text, query)) {
				current = parse(query);
				text = query;
			}
			return current;
		}

		public GroupsOnlyQuery current() {
			return current;
		}
	}
}
