package com.daffyderp.rhylotic.core.model

/**
 * Libraries 2's collection starters, generated from the legacy bundle by
 * tools/extract_collections.js (regenerate rather than edit by hand).
 */
object CollectionStarters {
    data class StarterField(val name: String, val type: String, val options: List<ChoiceOption> = emptyList(), val max: Int? = null, val currency: String? = null, val calc: Calc? = null, val format: String? = null, val hidden: Boolean = false)
    data class StarterView(val type: String, val name: String, val board: String? = null, val date: String? = null)
    data class Starter(val id: String, val name: String, val icon: String, val item: String, val items: String, val fields: List<StarterField>, val views: List<StarterView>, val description: String = "")

    val all: List<Starter> = listOf(
        Starter("books", "Books", "book", "book", "books",
            fields = listOf(StarterField("Cover", "picture"), StarterField("Author", "text"), StarterField("Status", "choice", options = listOf(ChoiceOption("Want to read", 2), ChoiceOption("Reading", 4), ChoiceOption("Finished", 1), ChoiceOption("Stopped", 6))), StarterField("Rating", "rating"), StarterField("Genre", "choices", options = listOf(ChoiceOption("Fiction", 7), ChoiceOption("Non-fiction", 5), ChoiceOption("Fantasy", 3), ChoiceOption("Mystery", 6), ChoiceOption("Science fiction", 10), ChoiceOption("Biography", 0), ChoiceOption("History", 9))), StarterField("Pages", "number"), StarterField("Progress", "progress"), StarterField("Finished on", "date"), StarterField("ISBN", "text", hidden = true)),
            views = listOf(StarterView("gallery", "All books"), StarterView("board", "By status", board = "Status"), StarterView("table", "Table"))),
        Starter("recipes", "Recipes", "recipe", "recipe", "recipes",
            fields = listOf(StarterField("Photo", "picture"), StarterField("Course", "choice", options = listOf(ChoiceOption("Breakfast", 4), ChoiceOption("Main", 0), ChoiceOption("Side", 1), ChoiceOption("Dessert", 3), ChoiceOption("Snack", 9), ChoiceOption("Drink", 5))), StarterField("Cuisine", "choice", options = listOf(ChoiceOption("Italian", 6), ChoiceOption("Mexican", 0), ChoiceOption("Asian", 3), ChoiceOption("American", 2), ChoiceOption("Indian", 4), ChoiceOption("Mediterranean", 5), ChoiceOption("Other", 11))), StarterField("Total time (min)", "number"), StarterField("Servings", "number"), StarterField("Rating", "rating"), StarterField("Tried it", "yesno"), StarterField("Source", "url")),
            views = listOf(StarterView("gallery", "All recipes"), StarterView("board", "By course", board = "Course"), StarterView("table", "Table"))),
        Starter("games", "Games", "game", "game", "games",
            fields = listOf(StarterField("Cover", "picture"), StarterField("Platform", "choices", options = listOf(ChoiceOption("PC", 2), ChoiceOption("Switch", 6), ChoiceOption("PlayStation", 10), ChoiceOption("Xbox", 1), ChoiceOption("Phone", 4))), StarterField("Status", "choice", options = listOf(ChoiceOption("Backlog", 2), ChoiceOption("Playing", 4), ChoiceOption("Finished", 1), ChoiceOption("Dropped", 6))), StarterField("Rating", "rating"), StarterField("Genre", "choices", options = listOf(ChoiceOption("Action", 6), ChoiceOption("Adventure", 0), ChoiceOption("RPG", 7), ChoiceOption("Puzzle", 5), ChoiceOption("Strategy", 9), ChoiceOption("Sports", 1), ChoiceOption("Indie", 3))), StarterField("Hours played", "number"), StarterField("Finished on", "date")),
            views = listOf(StarterView("gallery", "All games"), StarterView("board", "By status", board = "Status"), StarterView("table", "Table"))),
        Starter("movies", "Movies and shows", "film", "movie or show", "movies and shows",
            fields = listOf(StarterField("Poster", "picture"), StarterField("Type", "choice", options = listOf(ChoiceOption("Movie", 2), ChoiceOption("Show", 7), ChoiceOption("Documentary", 5))), StarterField("Status", "choice", options = listOf(ChoiceOption("Want to watch", 2), ChoiceOption("Watching", 4), ChoiceOption("Watched", 1), ChoiceOption("Stopped", 6))), StarterField("Rating", "rating"), StarterField("Genre", "choices", options = listOf(ChoiceOption("Drama", 7), ChoiceOption("Comedy", 4), ChoiceOption("Action", 6), ChoiceOption("Thriller", 11), ChoiceOption("Sci-fi", 10), ChoiceOption("Animation", 3), ChoiceOption("Horror", 0))), StarterField("Year", "number"), StarterField("Watched on", "date"), StarterField("Where to watch", "text")),
            views = listOf(StarterView("gallery", "All"), StarterView("board", "By status", board = "Status"), StarterView("table", "Table"))),
        Starter("music", "Music", "music", "album", "albums",
            fields = listOf(StarterField("Cover", "picture"), StarterField("Artist", "text"), StarterField("Type", "choice", options = listOf(ChoiceOption("Album", 2), ChoiceOption("EP", 5), ChoiceOption("Single", 4), ChoiceOption("Playlist", 3))), StarterField("Genre", "choices", options = listOf(ChoiceOption("Rock", 6), ChoiceOption("Pop", 3), ChoiceOption("Jazz", 9), ChoiceOption("Classical", 7), ChoiceOption("Hip-hop", 0), ChoiceOption("Electronic", 10), ChoiceOption("Folk", 1))), StarterField("Year", "number"), StarterField("Rating", "rating"), StarterField("Listened", "yesno"), StarterField("Link", "url")),
            views = listOf(StarterView("gallery", "All music"), StarterView("table", "Table"))),
        Starter("places", "Places", "pin", "place", "places",
            fields = listOf(StarterField("Photo", "picture"), StarterField("Type", "choice", options = listOf(ChoiceOption("City", 2), ChoiceOption("Park", 1), ChoiceOption("Museum", 7), ChoiceOption("Beach", 5), ChoiceOption("Shop", 4), ChoiceOption("Other", 11))), StarterField("Status", "choice", options = listOf(ChoiceOption("Want to go", 2), ChoiceOption("Been", 1))), StarterField("Address", "text"), StarterField("Visited on", "date"), StarterField("Rating", "rating"), StarterField("Link", "url")),
            views = listOf(StarterView("gallery", "All places"), StarterView("board", "Want to go and been", board = "Status"), StarterView("table", "Table"))),
        Starter("restaurants", "Restaurants", "food", "restaurant", "restaurants",
            fields = listOf(StarterField("Photo", "picture"), StarterField("Cuisine", "choice", options = listOf(ChoiceOption("Italian", 6), ChoiceOption("Mexican", 0), ChoiceOption("Japanese", 3), ChoiceOption("Chinese", 9), ChoiceOption("Indian", 4), ChoiceOption("American", 2), ChoiceOption("Cafe", 11))), StarterField("Price", "choice", options = listOf(ChoiceOption("\$", 1), ChoiceOption("\$\$", 4), ChoiceOption("\$\$\$", 0), ChoiceOption("\$\$\$\$", 6))), StarterField("Status", "choice", options = listOf(ChoiceOption("Want to try", 2), ChoiceOption("Been", 1), ChoiceOption("Favorite", 3))), StarterField("Rating", "rating"), StarterField("Neighborhood", "text"), StarterField("Last visit", "date"), StarterField("Link", "url")),
            views = listOf(StarterView("gallery", "All restaurants"), StarterView("board", "By status", board = "Status"), StarterView("table", "Table"))),
        Starter("wishlist", "Wishlist", "gift", "wish", "wishes",
            fields = listOf(StarterField("Picture", "picture"), StarterField("Price", "money"), StarterField("Priority", "choice", options = listOf(ChoiceOption("High", 6), ChoiceOption("Medium", 4), ChoiceOption("Low", 1))), StarterField("Store", "text"), StarterField("Got it", "yesno"), StarterField("Link", "url")),
            views = listOf(StarterView("gallery", "Wishlist"), StarterView("board", "By priority", board = "Priority"), StarterView("table", "Table"))),
        Starter("purchases", "Purchases", "receipt", "purchase", "purchases",
            fields = listOf(StarterField("Price", "money"), StarterField("Quantity", "number"), StarterField("Total", "calc", calc = Calc("product", fields = listOf("Price", "Quantity")), format = "money"), StarterField("Category", "choice", options = listOf(ChoiceOption("Home", 2), ChoiceOption("Food", 1), ChoiceOption("Clothes", 3), ChoiceOption("Tech", 10), ChoiceOption("Fun", 4), ChoiceOption("Health", 5), ChoiceOption("Other", 11))), StarterField("Store", "text"), StarterField("Bought on", "date"), StarterField("Warranty until", "date"), StarterField("Receipt", "file")),
            views = listOf(StarterView("table", "Table"), StarterView("list", "List"), StarterView("calendar", "By date", date = "Bought on"))),
        Starter("plants", "Plants", "leaf", "plant", "plants",
            fields = listOf(StarterField("Photo", "picture"), StarterField("Location", "choice", options = listOf(ChoiceOption("Living room", 2), ChoiceOption("Bedroom", 7), ChoiceOption("Kitchen", 4), ChoiceOption("Office", 10), ChoiceOption("Outside", 1))), StarterField("Light", "choice", options = listOf(ChoiceOption("Low", 9), ChoiceOption("Medium", 4), ChoiceOption("Bright", 0))), StarterField("Water every (days)", "number"), StarterField("Last watered", "date"), StarterField("Days since watering", "calc", calc = Calc("daysSince", a = "Last watered"), format = "days"), StarterField("Health", "choice", options = listOf(ChoiceOption("Thriving", 1), ChoiceOption("Okay", 4), ChoiceOption("Struggling", 6)))),
            views = listOf(StarterView("gallery", "All plants"), StarterView("table", "Table"))),
        Starter("contacts", "Contacts", "person", "contact", "contacts",
            fields = listOf(StarterField("Photo", "picture"), StarterField("Phone", "text"), StarterField("Email", "text"), StarterField("Birthday", "date"), StarterField("Company", "text"), StarterField("Group", "choices", options = listOf(ChoiceOption("Family", 6), ChoiceOption("Friends", 2), ChoiceOption("Work", 9))), StarterField("Last talked", "date"), StarterField("Days since we talked", "calc", calc = Calc("daysSince", a = "Last talked"), format = "days")),
            views = listOf(StarterView("list", "Everyone"), StarterView("table", "Table"))),
        Starter("courses", "Courses", "school", "course", "courses",
            fields = listOf(StarterField("Provider", "text"), StarterField("Status", "choice", options = listOf(ChoiceOption("Planned", 2), ChoiceOption("In progress", 4), ChoiceOption("Done", 1))), StarterField("Progress", "progress"), StarterField("Dates", "daterange"), StarterField("Cost", "money"), StarterField("Grade", "text"), StarterField("Link", "url"), StarterField("Certificate", "file")),
            views = listOf(StarterView("list", "All courses"), StarterView("board", "By status", board = "Status"), StarterView("table", "Table"))),
        Starter("blank", "Blank", "grid", "item", "items",
            fields = listOf(),
            views = listOf(StarterView("list", "List"), StarterView("table", "Table"))),
    )

    private val reserved = setOf("title", "folder", "tags", "created", "updated", "favorite", "daily", "weekly", "monthly", "aliases")

    /** A field's front-matter key from its name, unique and never a reserved key (Libraries 2's JL). */
    fun keyFor(name: String, taken: Collection<String>): String {
        val base = name.replace(Regex("[:#\\[\\]{}|\"\n\r]+"), " ").replace(Regex("\\s+"), " ").trim().lowercase().ifEmpty { "field" }
        var k = if (base in reserved) "$base 2" else base
        var n = 2
        while (k in taken || k in reserved) k = "$base ${++n}"
        return k
    }

    /** Builds a collection from a starter the way Libraries 2's bh/XL/na did. */
    fun build(id: String): NoteCollection {
        val st = all.firstOrNull { it.id == id } ?: all.last()
        val fields = mutableListOf<CollectionField>()
        st.fields.forEachIndexed { i, f ->
            val type = FieldType.of(f.type)
            fields += CollectionField(
                id = "f${i + 1}", name = f.name, type = type, key = keyFor(f.name, fields.map { it.key }),
                options = f.options.map { it.copy(color = it.color % 12) },
                max = when (type) { FieldType.RATING -> f.max ?: 5; FieldType.PROGRESS -> f.max ?: 100; else -> null },
                currency = f.currency ?: "$",
                calc = f.calc, format = f.format ?: "number", hidden = f.hidden,
            )
        }
        // Calc fields refer to other fields by name in the starters; store keys.
        val byName = { r: String -> fields.firstOrNull { it.name.equals(r, true) || it.key == r }?.key }
        val resolved = fields.map { f -> f.calc?.let { c -> f.copy(calc = c.copy(fields = c.fields.mapNotNull(byName), a = c.a?.let { byName(it) ?: it }, b = c.b?.let { byName(it) ?: it })) } ?: f }
        val views = st.views.mapIndexedNotNull { i, v ->
            val board = v.board?.let { b -> resolved.firstOrNull { it.name == b && it.type == FieldType.CHOICE }?.id ?: return@mapIndexedNotNull null }
            val date = v.date?.let { d -> resolved.firstOrNull { it.name == d }?.id ?: return@mapIndexedNotNull null }
            view("v${i + 1}", ViewType.of(v.type), v.name, resolved, board, date)
        }.ifEmpty { listOf(view("v1", ViewType.LIST, "List", resolved)) }
        return NoteCollection(st.item, st.items, st.icon, st.id, resolved, views, views.first().id, deep = true)
    }

    fun view(id: String, type: ViewType, name: String, fields: List<CollectionField>, board: String? = null, date: String? = null): CollectionView {
        val picture = fields.firstOrNull { it.type == FieldType.PICTURE }?.id
        val plain = fields.filter { !it.hidden && it.type != FieldType.PICTURE && it.type !in setOf(FieldType.URL, FieldType.FILE, FieldType.NOTE) }
        return when (type) {
            ViewType.GALLERY, ViewType.LIST -> CollectionView(id, name, type, visible = plain.take(3).map { it.id }, cover = picture)
            ViewType.BOARD -> {
                val b = board ?: fields.firstOrNull { it.type == FieldType.CHOICE }?.id
                CollectionView(id, name, type, board = b, cover = picture,
                    visible = fields.filter { !it.hidden && it.id != b && it.type in setOf(FieldType.RATING, FieldType.TEXT, FieldType.NUMBER, FieldType.MONEY, FieldType.DATE) }.take(2).map { it.id })
            }
            ViewType.CALENDAR -> CollectionView(id, name, type, date = date ?: fields.firstOrNull { it.type == FieldType.DATE || it.type == FieldType.DATERANGE }?.id)
            ViewType.TABLE -> CollectionView(id, name, type, visible = null)
        }
    }
}
