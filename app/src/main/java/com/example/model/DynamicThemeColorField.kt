package com.example.model

enum class DynamicThemeColorField(
    val group: String,
    val label: String,
    val read: (DynamicThemeConfigModel) -> String,
    val write: (DynamicThemeConfigModel, String) -> DynamicThemeConfigModel
) {
    SETS_BACKGROUND("Sets Cards", "Background", { it.setsBgColorHex }, { c, v -> c.copy(setsBgColorHex = v) }),
    SETS_BORDER("Sets Cards", "Border", { it.setsBorderColorHex }, { c, v -> c.copy(setsBorderColorHex = v) }),
    SETS_TEXT("Sets Cards", "Text", { it.setsTextColorHex }, { c, v -> c.copy(setsTextColorHex = v) }),
    SETS_BADGE_BACKGROUND("Sets Cards", "Badge background", { it.setsBadgeBgColorHex }, { c, v -> c.copy(setsBadgeBgColorHex = v) }),

    SUBTOPICS_BACKGROUND("Subtopics Cards", "Background", { it.subtopicsBgColorHex }, { c, v -> c.copy(subtopicsBgColorHex = v) }),
    SUBTOPICS_BORDER("Subtopics Cards", "Border", { it.subtopicsBorderColorHex }, { c, v -> c.copy(subtopicsBorderColorHex = v) }),
    SUBTOPICS_TITLE("Subtopics Cards", "Title", { it.subtopicsTitleColorHex }, { c, v -> c.copy(subtopicsTitleColorHex = v) }),
    SUBTOPICS_SUBTITLE("Subtopics Cards", "Subtitle", { it.subtopicsSubtitleColorHex }, { c, v -> c.copy(subtopicsSubtitleColorHex = v) }),
    SUBTOPICS_PROGRESS_TRACK("Subtopics Cards", "Progress track", { it.subtopicsProgressBarTrackColorHex }, { c, v -> c.copy(subtopicsProgressBarTrackColorHex = v) }),
    SUBTOPICS_PROGRESS_FILL("Subtopics Cards", "Progress fill", { it.subtopicsProgressBarFillColorHex }, { c, v -> c.copy(subtopicsProgressBarFillColorHex = v) }),
    SUBTOPICS_STATUS_BADGE("Subtopics Cards", "Status badge", { it.subtopicsStatusBadgeColorHex }, { c, v -> c.copy(subtopicsStatusBadgeColorHex = v) }),
    SUBTOPICS_ACTION_BUTTON("Subtopics Cards", "Action button", { it.subtopicsButtonColorHex }, { c, v -> c.copy(subtopicsButtonColorHex = v) }),

    MONTHLY_BACKGROUND("Monthly Cards", "Background", { it.monthlyCardBgColorHex }, { c, v -> c.copy(monthlyCardBgColorHex = v) }),
    MONTHLY_BORDER("Monthly Cards", "Border", { it.monthlyCardBorderColorHex }, { c, v -> c.copy(monthlyCardBorderColorHex = v) }),
    MONTHLY_TITLE("Monthly Cards", "Title", { it.monthlyCardTitleColorHex }, { c, v -> c.copy(monthlyCardTitleColorHex = v) }),
    MONTHLY_BADGE("Monthly Cards", "Badge", { it.monthlyCardBadgeColorHex }, { c, v -> c.copy(monthlyCardBadgeColorHex = v) })
}
