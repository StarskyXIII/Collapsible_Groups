package com.starskyxiii.collapsible_groups.viewer;

/** Recognizes the groups-only modifier without changing ordinary viewer searches. */
public record GroupsOnlyQuery(boolean groupsOnly, String strippedQuery) {
	private static final GroupsOnlyQuery NO_MATCH = new GroupsOnlyQuery(false, null);

	public static GroupsOnlyQuery parse(String query) {
		if (query == null || query.indexOf('@') < 0) return NO_MATCH;

		int start = 0;
		while ((start = skipWhitespace(query, start)) < query.length()) {
			int end = tokenEnd(query, start);
			if (isModifier(query, start, end)) {
				return new GroupsOnlyQuery(true, stripModifiers(query));
			}
			start = end;
		}
		return NO_MATCH;
	}

	private static String stripModifiers(String query) {
		StringBuilder stripped = new StringBuilder(query.length());
		int start = 0;
		while ((start = skipWhitespace(query, start)) < query.length()) {
			int end = tokenEnd(query, start);
			if (!isModifier(query, start, end)) {
				if (!stripped.isEmpty()) stripped.append(' ');
				stripped.append(query, start, end);
			}
			start = end;
		}
		return stripped.toString();
	}

	private static int skipWhitespace(String query, int offset) {
		while (offset < query.length() && Character.isWhitespace(query.charAt(offset))) offset++;
		return offset;
	}

	private static int tokenEnd(String query, int offset) {
		while (offset < query.length() && !Character.isWhitespace(query.charAt(offset))) offset++;
		return offset;
	}

	private static boolean isModifier(String query, int start, int end) {
		if (query.charAt(start) != '@') return false;
		String modifier = switch (end - start) {
			case 6 -> "@group";
			case 7 -> "@groups";
			case 12 -> "@collapsible";
			case 19 -> "@collapsible_groups";
			default -> null;
		};
		return modifier != null && query.regionMatches(true, start, modifier, 0, modifier.length());
	}
}
