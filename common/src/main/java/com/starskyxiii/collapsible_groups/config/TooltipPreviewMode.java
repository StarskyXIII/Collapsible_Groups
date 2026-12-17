package com.starskyxiii.collapsible_groups.config;

public enum TooltipPreviewMode {
    ALWAYS,
    SHIFT,
    NEVER;

    public static final String CONFIG_KEY = "tooltipPreviewMode";

    public boolean showsPreview(boolean expanded, boolean shiftDown) {
        return !expanded && (this == ALWAYS || this == SHIFT && shiftDown);
    }
}
