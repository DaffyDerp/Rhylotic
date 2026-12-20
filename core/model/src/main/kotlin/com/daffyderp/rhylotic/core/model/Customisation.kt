package com.daffyderp.rhylotic.core.model

/**
 * What a note card does when it is swiped one way (Settings → Customise). Pinning springs the card
 * back; Move opens the folder menu on the card; Trash moves it to the trash with Undo in the
 * snackbar; Nothing turns that direction off.
 */
enum class SwipeAction(val label: String, val short: String) {
    PIN("Pin or unpin", "Pin"),
    MOVE("Move to a folder", "Move"),
    TRASH("Move to the trash (with Undo)", "Trash"),
    NONE("Nothing", "Nothing"),
}

/** The launcher icon's look; each is an activity-alias in the app's manifest. */
enum class AppIconChoice(val label: String) {
    PAPER("Paper"),
    INK("Ink"),
    LAMPLIGHT("Lamplight"),
    FOREST("Forest"),
    OXBLOOD("Oxblood"),
}

/**
 * Everything the person has made their own. Lists and sets hold stable ids (enum names, tool ids),
 * so a tool or place added later still shows (at the end) and a removed one is ignored.
 */
data class Customisation(
    /** Theme name (a palette's name, "Paper") to the accent chosen for it; a theme not listed keeps its own. */
    val accents: Map<String, String> = emptyMap(),
    val appIcon: AppIconChoice = AppIconChoice.PAPER,
    val swipeRight: SwipeAction = SwipeAction.PIN,
    val swipeLeft: SwipeAction = SwipeAction.TRASH,
    /** The dock's places by name (Place.name), left to right; empty means the usual order. */
    val dockOrder: List<String> = emptyList(),
    /** The editor toolbar's tools by id, in the order chosen; tools not listed follow in their own order. */
    val toolbarOrder: List<String> = emptyList(),
    /** Tools taken off the editor toolbar. */
    val toolbarHidden: Set<String> = emptySet(),
    /** First-time hints already shown and dismissed. */
    val hintsSeen: Set<String> = emptySet(),
)

/**
 * Orders [all] by [order] (ids), then everything [order] doesn't name in its own order: so a
 * saved order survives new items being added and old ones going away.
 */
fun <T> arrangeBy(all: List<T>, order: List<String>, id: (T) -> String): List<T> {
    if (order.isEmpty()) return all
    val byId = all.associateBy(id)
    val placed = order.distinct().mapNotNull { byId[it] }
    return placed + all.filter { it !in placed }
}
