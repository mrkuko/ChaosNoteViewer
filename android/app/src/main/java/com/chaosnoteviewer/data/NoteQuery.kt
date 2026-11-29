package com.chaosnoteviewer.data

import java.text.Collator
import java.time.LocalDate
import java.time.ZoneId

// Which notes the list shows and in what order. Same rules as the desktop AppController (matches, compare).

enum class NoteFilter(val label: String) {
    OPEN("Open"),
    COMPLETED("Completed"),
    ALL("All"),
    // open and overdue, or due within IMPORTANT_DAYS days (today included)
    IMPORTANT("Important"),
    // every note with the tag Idea (Tags.IDEA, compared without case), completed or not
    IDEAS("Ideas");

    companion object {
        const val IMPORTANT_DAYS = 3
    }
}

// The order of the list. OWN = your own order (drag to reorder); any other is a forced order and turns
// dragging off. Stored per device in sync_state as sort_field = ordinal, sort_desc = "1"/"0".
enum class SortField(val label: String, val ascending: String, val descending: String) {
    OWN("Your order", "", ""),
    NAME("Name", "A–Z", "Z–A"),
    DEADLINE("Deadline", "Closest first", "Furthest first"),
    CREATED("Date created", "Oldest first", "Newest first"),
    // Important only: notes due today or later, the closest first, then the overdue ones, the most recently missed
    // first (the longest overdue at the very bottom). No direction to flip. Anywhere else it is not valid.
    UPCOMING("Upcoming, then overdue", "", "");

    // choosing a field starts with its natural direction: A-Z, closest first, newest first
    val defaultDesc: Boolean get() = this == CREATED

    // the fields the sort menu offers in [filter], in menu order
    companion object {
        fun offeredIn(filter: NoteFilter): List<SortField> =
            if (filter == NoteFilter.IMPORTANT) listOf(UPCOMING, OWN, NAME, DEADLINE, CREATED)
            else listOf(OWN, NAME, DEADLINE, CREATED)
    }
}

object NoteQuery {
    const val DAY_MS = 86_400_000L

    // local midnight of today, the unit of due_date
    fun startOfToday(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun matches(n: NoteEntity, filter: NoteFilter, startOfToday: Long): Boolean = when (filter) {
        NoteFilter.OPEN -> !n.completed
        NoteFilter.COMPLETED -> n.completed
        NoteFilter.ALL -> true
        NoteFilter.IMPORTANT -> !n.completed && n.dueDate != null &&
            n.dueDate < startOfToday + NoteFilter.IMPORTANT_DAYS * DAY_MS
        NoteFilter.IDEAS -> Tags.has(NoteFields.parseTags(n.tags), Tags.IDEA)
    }

    // The tag filter on top of the view, like desktop AppController.matchesTags: a note needs all the chosen tags,
    // or with [invert] none of them. Nothing chosen = no filter. Compared without case.
    fun matchesTags(n: NoteEntity, chosen: List<String>, invert: Boolean): Boolean {
        if (chosen.isEmpty()) return true
        val have = NoteFields.parseTags(n.tags)
        return if (invert) chosen.none { Tags.has(have, it) } else chosen.all { Tags.has(have, it) }
    }

    // deadline day before today and still open
    fun isOverdue(n: NoteEntity, startOfToday: Long): Boolean =
        !n.completed && n.dueDate != null && n.dueDate < startOfToday

    // [notes] come in queue order (position). Notes without a deadline go last in both deadline
    // directions; ties keep your own order.
    fun shown(
        notes: List<NoteEntity>,
        filter: NoteFilter,
        sort: SortField,
        desc: Boolean,
        startOfToday: Long,
        collator: Collator = Collator.getInstance(),
        starredFirst: Boolean = false,
        tagFilter: List<String> = emptyList(),
        tagInvert: Boolean = false,
    ): List<NoteEntity> {
        val rows = notes.filter { matches(it, filter, startOfToday) && matchesTags(it, tagFilter, tagInvert) }
        // a stable partition after the sort: starred notes lead, each part keeps the chosen order
        fun lead(l: List<NoteEntity>) = if (starredFirst) l.sortedByDescending { it.starred } else l
        if (sort == SortField.OWN)
            return lead(rows)
        if (sort == SortField.UPCOMING) {
            // the stars lead inside each of the two parts, never across them
            val (late, soon) = rows.partition { isOverdue(it, startOfToday) }
            return lead(soon.sortedWith(compareBy<NoteEntity> { it.dueDate ?: Long.MAX_VALUE }.thenBy { it.position })) +
                lead(late.sortedWith(compareByDescending<NoteEntity> { it.dueDate }.thenBy { it.position }))
        }
        val dir = if (desc) -1 else 1
        val cmp = Comparator<NoteEntity> { a, b ->
            val d = when (sort) {
                SortField.NAME -> collator.compare(a.title, b.title) * dir
                SortField.DEADLINE -> when {
                    a.dueDate != null && b.dueDate != null -> a.dueDate.compareTo(b.dueDate) * dir
                    a.dueDate != null -> -1
                    b.dueDate != null -> 1
                    else -> 0
                }
                SortField.CREATED -> a.createdAt.compareTo(b.createdAt) * dir
                SortField.OWN, SortField.UPCOMING -> 0
            }
            if (d != 0) d else a.position.compareTo(b.position)
        }
        return lead(rows.sortedWith(cmp))
    }
}
