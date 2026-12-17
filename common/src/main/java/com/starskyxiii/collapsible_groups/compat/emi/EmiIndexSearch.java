package com.starskyxiii.collapsible_groups.compat.emi;

import com.starskyxiii.collapsible_groups.viewer.GroupsOnlyQuery;

import java.util.function.BooleanSupplier;

/** Connects EMI's search dispatch to the index projection without parsing during rendering. */
public final class EmiIndexSearch {
	public static final EmiIndexSearch INSTANCE = new EmiIndexSearch();

	private final GroupsOnlyQuery.Cache cache = new GroupsOnlyQuery.Cache();
	private volatile String groupsOnlyText;

	// Called under EmiSearch's search-worker lock, before the worker starts.
	public String prepare(String text, BooleanSupplier indexPanel) {
		GroupsOnlyQuery query = cache.update(text);
		boolean groupsOnly = query.groupsOnly() && indexPanel.getAsBoolean();
		groupsOnlyText = groupsOnly ? text : null;
		return groupsOnly ? query.strippedQuery() : text;
	}

	boolean groupsOnly(String text) {
		return text.equals(groupsOnlyText);
	}
}
