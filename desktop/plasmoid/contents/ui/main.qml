import QtQuick
import QtQuick.Layouts
import QtQuick.Controls as QQC2
import org.kde.plasma.plasmoid
import org.kde.plasma.components as PlasmaComponents3
import org.kde.kirigami as Kirigami
import org.kde.plasma.plasma5support as P5Support
import "Crypto.js" as Crypto
import "ImagePaste.js" as ImagePaste

PlasmoidItem {
    id: root

    Plasmoid.icon: "chaosnoteviewer"
    toolTipMainText: i18n("Chaos Note Viewer")

    // UI state of this launcher
    property bool settingsOpen: !ctl.setupSeen   // first run opens on the Firebase project setup
    property bool addOpen: false
    // the calendar of deadlines is shown instead of the notes list
    property bool calendarOpen: false
    // the tag filter (chips under the header) is open
    property bool tagBarOpen: false
    // The row is shown while it is open or while tags are chosen, so a filter is never on without being seen.
    // Closing it turns the filter off.
    readonly property bool tagBarShown: tagBarOpen || ctl.tagFilter.length > 0
    // deadline a new note starts with (the day chosen in the calendar), 0 = none
    property double newNoteDue: 0
    // the note being edited in the same page as "New note"; null = not editing
    property var editNote: null
    // number of notes the "delete all completed" confirmation is asking about; 0 = not asking
    property int confirmDeleteCount: 0
    // the note shown in the detail page ("" = none) and the note its delete confirmation asks about
    property string detailId: ""
    property string confirmNoteId: ""

    // Everything that is not Plasma-specific lives in the shared AppController.qml (notes, account,
    // encryption key, sync). This widget supplies the open/closed state and the source of random numbers.
    AppController {
        id: ctl
        active: root.expanded
        entropy: root.osRandom
        appVersion: Plasmoid.metaData.version
    }

    // QML has no secure random numbers: ask the operating system for n random bytes.
    property var randomWaiting: ({})
    property int randomCounter: 0
    P5Support.DataSource {
        id: randomSource
        engine: "executable"
        connectedSources: []
        onNewData: function (source, data) {
            disconnectSource(source)
            const done = root.randomWaiting[source]
            if (!done)
                return
            delete root.randomWaiting[source]
            const bytes = Crypto.fromHex(String(data.stdout || ""), done.length)
            if (bytes === null)
                done.callback({ code: "RANDOM", message: i18n("Could not get random numbers from the system (%1).", String(data.stderr || "").trim()) }, null)
            else
                done.callback(null, bytes)
        }
    }

    function osRandom(n, callback) {
        // the trailing comment only makes every command text unique, the engine runs a text once at a time
        const command = "head -c " + n + " /dev/urandom | od -An -tx1 | tr -d ' \\n' # " + (++randomCounter)
        randomWaiting[command] = { length: n, callback: callback }
        randomSource.connectSource(command)
    }

    // Note text as StyledText: escaped, with every http(s):// or www. address turned into a clickable link.
    function linkify(text) {
        const esc = String(text).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
        return esc.replace(/\b((?:https?:\/\/|www\.)[^\s<>"]*[^\s<>".,;:!?)\]'])/gi, function (url) {
            const href = /^www\./i.test(url) ? "https://" + url : url
            return "<a href=\"" + href + "\">" + url + "</a>"
        })
    }

    function copyText(text) {
        clipboard.text = text
        clipboard.selectAll()
        clipboard.copy()
    }
    TextEdit { id: clipboard; visible: false }

    compactRepresentation: MouseArea {
        id: compact
        activeFocusOnTab: true
        hoverEnabled: true
        onClicked: root.expanded = !root.expanded

        Kirigami.Icon {
            anchors.fill: parent
            source: "chaosnoteviewer"
            active: compact.containsMouse
        }
    }

    fullRepresentation: Item {
        Layout.minimumWidth: Kirigami.Units.gridUnit * 34
        Layout.preferredWidth: Kirigami.Units.gridUnit * 48
        Layout.minimumHeight: Kirigami.Units.gridUnit * 12
        Layout.preferredHeight: Kirigami.Units.gridUnit * 24

        ColumnLayout {
            anchors.fill: parent
            spacing: 0

            RowLayout {
                Layout.fillWidth: true
                Layout.fillHeight: true
                spacing: 0

                // ---- Side navigation: which notes the list shows, settings at the bottom ----
                ColumnLayout {
                    Layout.fillHeight: true
                    Layout.topMargin: Kirigami.Units.largeSpacing        // the scratch is taller than its button
                    Layout.bottomMargin: Kirigami.Units.smallSpacing
                    // no side margins: the buttons are as wide as the bar, nothing empty beside them
                    spacing: Kirigami.Units.largeSpacing

                    Repeater {
                        model: [
                            { icon: "compass", text: i18n("Open notes"), filter: 0 },
                            { icon: "exclamation", text: i18n("Important: overdue or due in the next %1 days", ctl.importantDays), filter: 3 },
                            { icon: "check", text: i18n("Completed"), filter: 1 }
                        ]
                        delegate: NavButton {
                            required property var modelData
                            iconName: modelData.icon
                            tip: modelData.text
                            // not checkable: a click would break the binding, the binding decides
                            checked: !root.settingsOpen && !root.calendarOpen && ctl.filter === modelData.filter
                            onClicked: {
                                root.settingsOpen = false
                                root.calendarOpen = false
                                ctl.filter = modelData.filter
                            }
                        }
                    }

                    NavButton {
                        iconName: "calendar"
                        tip: i18n("Calendar of deadlines")
                        checked: !root.settingsOpen && root.calendarOpen
                        onClicked: {
                            root.settingsOpen = false
                            root.calendarOpen = true
                        }
                    }

                    NavButton {
                        iconName: "bulb"
                        tip: i18n("Ideas: notes with the tag %1", ctl.ideaTag)
                        checked: !root.settingsOpen && !root.calendarOpen && ctl.filter === 4
                        onClicked: {
                            root.settingsOpen = false
                            root.calendarOpen = false
                            ctl.filter = 4
                        }
                    }

                    Item { Layout.fillHeight: true }

                    NavButton {
                        iconName: "gear"
                        tip: i18n("Settings")
                        checked: root.settingsOpen
                        onClicked: root.settingsOpen = true
                    }
                }

                Kirigami.Separator { Layout.fillHeight: true }

                ColumnLayout {
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    spacing: 0

                    // ---- Header ----
                    RowLayout {
                        Layout.fillWidth: true
                        Layout.margins: Kirigami.Units.smallSpacing
                        spacing: Kirigami.Units.smallSpacing

                        Kirigami.Heading {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.smallSpacing
                            level: 1
                            font.weight: 900
                            elide: Text.ElideRight
                            text: root.settingsOpen ? i18n("Settings")
                                : root.calendarOpen ? i18n("Calendar")
                                : [i18n("Open notes"), i18n("Completed"), i18n("All notes"), i18n("Important"), i18n("Ideas")][ctl.filter]
                        }
                        // on: starred notes come first, in front of the chosen order
                        NavButton {
                            visible: !root.settingsOpen && !root.calendarOpen
                            iconName: ctl.starredFirst ? "star-filled" : "star"
                            iconSize: Kirigami.Units.iconSizes.smallMedium
                            tip: ctl.starredFirst ? i18n("Starred notes first: on") : i18n("Starred notes first: off")
                            checked: ctl.starredFirst
                            onClicked: ctl.setStarredFirst(!ctl.starredFirst)
                        }
                        // choose tags to narrow the list: a note needs all the chosen ones
                        NavButton {
                            visible: !root.settingsOpen && !root.calendarOpen
                            iconName: "tag"
                            iconSize: Kirigami.Units.iconSizes.smallMedium
                            tip: ctl.tagFilter.length > 0 ? ctl.tagInvert ? i18n("Hiding tags: %1. Click to turn the filter off", ctl.tagFilter.join(", ")) : i18n("Filtered by tags: %1. Click to turn the filter off", ctl.tagFilter.join(", ")) : i18n("Filter by tags")
                            checked: root.tagBarShown
                            onClicked: {
                            if (root.tagBarShown) {
                                root.tagBarOpen = false
                                ctl.clearTagFilter()
                            } else {
                                root.tagBarOpen = true
                            }
                        }
                        }
                        NavButton {
                            id: sortButton
                            visible: !root.settingsOpen && !root.calendarOpen
                            iconName: "filter"
                            tip: ctl.sorted ? i18n("Sorted by %1", ctl.sortText) : i18n("Sort by")
                            checked: ctl.sorted
                            tipEnabled: !sortMenu.visible
                            onClicked: sortMenu.popup(sortButton, 0, sortButton.height)
                        }
                        NavButton {
                            visible: !root.settingsOpen && !root.calendarOpen && ctl.filter === 1 && ctl.shown.count > 0
                            iconName: "trash-red"
                            tip: i18n("Delete all completed notes")
                            onClicked: root.confirmDeleteCount = ctl.shown.count
                        }
                        NavButton {
                            visible: !root.settingsOpen
                            iconName: "plus"
                            tip: root.calendarOpen ? i18n("New note due on the chosen day") : i18n("New note")
                            onClicked: {
                                root.newNoteDue = root.calendarOpen ? calendarPage.selectedDay : 0
                                root.addOpen = true
                            }
                        }

                        PlasmaComponents3.Menu {
                            id: sortMenu
                            // step 1: what to sort by. The direction is step 2, the switch under the title.
                            width: Kirigami.Units.gridUnit * 18
                            // exists only in the important view, where it comes first
                            IconMenuItem {
                                visible: ctl.filter === 3
                                height: visible ? implicitHeight : 0
                                iconName: "calendar-alert"
                                text: i18n("Upcoming, then overdue")
                                checkable: true
                                checked: ctl.sortField === ctl.upcomingSort
                                onTriggered: {
                                    if (ctl.sortField !== ctl.upcomingSort)
                                        ctl.setSortField(ctl.upcomingSort)
                                    checked = Qt.binding(() => ctl.sortField === ctl.upcomingSort)
                                }
                            }
                            IconMenuItem {
                                iconName: "list"
                                text: i18n("Your order (drag to reorder)")
                                checkable: true
                                checked: ctl.sortField === 0
                                // the click toggles `checked` itself, put the binding back. Choosing the mode
                                // that is already on keeps its direction; a new one starts with its natural one.
                                onTriggered: {
                                    if (ctl.sortField !== 0)
                                        ctl.setSortField(0)
                                    checked = Qt.binding(() => ctl.sortField === 0)
                                }
                            }
                            IconMenuItem {
                                iconName: "sort-az"
                                text: i18n("Name")
                                checkable: true
                                checked: ctl.sortField === 1
                                // the click toggles `checked` itself, put the binding back. Choosing the mode
                                // that is already on keeps its direction; a new one starts with its natural one.
                                onTriggered: {
                                    if (ctl.sortField !== 1)
                                        ctl.setSortField(1)
                                    checked = Qt.binding(() => ctl.sortField === 1)
                                }
                            }
                            IconMenuItem {
                                iconName: "sort-deadline"
                                text: i18n("Deadline")
                                checkable: true
                                checked: ctl.sortField === 2
                                // the click toggles `checked` itself, put the binding back. Choosing the mode
                                // that is already on keeps its direction; a new one starts with its natural one.
                                onTriggered: {
                                    if (ctl.sortField !== 2)
                                        ctl.setSortField(2)
                                    checked = Qt.binding(() => ctl.sortField === 2)
                                }
                            }
                            IconMenuItem {
                                iconName: "sort-date"
                                text: i18n("Date created")
                                checkable: true
                                checked: ctl.sortField === 3
                                // the click toggles `checked` itself, put the binding back. Choosing the mode
                                // that is already on keeps its direction; a new one starts with its natural one.
                                onTriggered: {
                                    if (ctl.sortField !== 3)
                                        ctl.setSortField(3)
                                    checked = Qt.binding(() => ctl.sortField === 3)
                                }
                            }
                        }
                    }

                    // a forced order is on: say so, and offer the way back to your own order
                    RowLayout {
                        visible: !root.settingsOpen && !root.calendarOpen && ctl.sorted
                        Layout.fillWidth: true
                        Layout.leftMargin: Kirigami.Units.largeSpacing
                        Layout.rightMargin: Kirigami.Units.smallSpacing
                        spacing: Kirigami.Units.smallSpacing
                        PlasmaComponents3.Label {
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            opacity: 0.75
                            text: i18n("Sorted by %1:", ctl.sortFieldNames[ctl.sortField])
                        }
                        // step 2: the direction of the chosen mode (A-Z | Z-A, closest | furthest, newest | oldest)
                        Repeater {
                            model: ctl.sortHasDirection ? [false, true] : []
                            delegate: NavButton {
                                required property bool modelData
                                // Date created lists "newest first" first: that is its natural direction
                                readonly property bool desc: ctl.sortField === 3 ? !modelData : modelData
                                iconName: ctl.sortDirectionIcons[ctl.sortField][desc ? 1 : 0]
                                // the Name icons already read "A-Z" / "Z-A": no text next to them
                                label: ctl.sortField === 1 ? "" : i18n(ctl.sortDirectionNames[ctl.sortField][desc ? 1 : 0])
                                iconSize: ctl.sortField === 1 ? Kirigami.Units.iconSizes.medium : Kirigami.Units.iconSizes.smallMedium
                                wide: true
                                tip: i18n(ctl.sortDirectionNames[ctl.sortField][desc ? 1 : 0])
                                checked: ctl.sortDesc === desc
                                onClicked: ctl.sortDesc = desc
                            }
                        }
                        PlasmaComponents3.Label {
                            Layout.fillWidth: true
                            elide: Text.ElideRight
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            opacity: 0.6
                            text: i18n("dragging is off")
                        }
                        TextButton {
                            quiet: true
                            text: i18n("Your order")
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            onClicked: ctl.setSortField(0)
                        }
                    }

                    TagFilterBar {
                        visible: root.tagBarShown && !root.settingsOpen && !root.calendarOpen
                        Layout.fillWidth: true
                        Layout.leftMargin: Kirigami.Units.largeSpacing
                        Layout.rightMargin: Kirigami.Units.largeSpacing
                        Layout.bottomMargin: Kirigami.Units.smallSpacing
                        known: ctl.knownTags
                        selected: ctl.tagFilter
                        invert: ctl.tagInvert
                        accent: Kirigami.Theme.highlightColor
                        textColor: Kirigami.Theme.textColor
                        pointSize: Kirigami.Theme.smallFont.pointSize + 1
                        onToggled: tag => ctl.toggleTagFilter(tag)
                        onCleared: ctl.clearTagFilter()
                        onInvertToggled: on => ctl.tagInvert = on
                    }

                    Kirigami.Separator { Layout.fillWidth: true }

                    StackLayout {
                        Layout.fillWidth: true
                        Layout.fillHeight: true
                        currentIndex: root.settingsOpen ? 1 : root.calendarOpen ? 2 : 0

                        ListView {
                            id: list
                            clip: true
                            spacing: Kirigami.Units.smallSpacing
                            topMargin: Kirigami.Units.smallSpacing
                            bottomMargin: Kirigami.Units.smallSpacing
                            leftMargin: Kirigami.Units.smallSpacing
                            rightMargin: Kirigami.Units.smallSpacing
                            model: ctl.shown

                            // In upcoming-then-overdue order (important view) the overdue notes get a line with
                            // "Overdue" above them: below it is what should have been done already.
                            section.property: "group"
                            section.delegate: Item {
                                required property string section
                                width: ListView.view.width - ListView.view.leftMargin - ListView.view.rightMargin
                                height: section === "overdue" ? overdueLabel.implicitHeight + Kirigami.Units.largeSpacing * 1.5 : 0
                                visible: section === "overdue"

                                RowLayout {
                                    anchors.fill: parent
                                    anchors.topMargin: Kirigami.Units.smallSpacing
                                    spacing: Kirigami.Units.largeSpacing
                                    Rectangle { Layout.fillWidth: true; implicitHeight: 1; color: Qt.alpha(Kirigami.Theme.negativeTextColor, 0.6) }
                                    Image {
                                        source: Qt.resolvedUrl("icons/calendar-alert.png")
                                        sourceSize: Qt.size(Kirigami.Units.iconSizes.small * 2, Kirigami.Units.iconSizes.small * 2)
                                        smooth: true
                                        mipmap: true
                                        Layout.preferredWidth: Kirigami.Units.iconSizes.small
                                        Layout.preferredHeight: Kirigami.Units.iconSizes.small
                                    }
                                    PlasmaComponents3.Label {
                                        id: overdueLabel
                                        text: i18n("Overdue")
                                        color: Kirigami.Theme.negativeTextColor
                                        font.bold: true
                                        font.pointSize: Kirigami.Theme.smallFont.pointSize
                                    }
                                    Rectangle { Layout.fillWidth: true; implicitHeight: 1; color: Qt.alpha(Kirigami.Theme.negativeTextColor, 0.6) }
                                }
                            }


                            // Drag to reorder. While a card is dragged the other cards only slide out of its way
                            // (slot.shift); the models change once, when it is dropped.
                            property int dragFrom: -1       // row being dragged, -1 = none
                            property int dragTo: -1         // row it would land on if dropped now
                            property real dragHeight: 0     // space the dragged card takes, incl. spacing
                            property bool settling: false   // true while a drop is applied: cards jump instead of sliding
                            cacheBuffer: Kirigami.Units.gridUnit * 200   // keep every card alive so the drop row can be measured

                            // Row the dragged card would take, from where its centre is among the other cards.
                            function dropRow(slot, card) {
                                const centre = slot.y + card.y + card.height / 2
                                let row = 0
                                for (let i = 0; i < count; ++i) {
                                    if (i === dragFrom)
                                        continue
                                    const other = itemAtIndex(i)
                                    if (!other)
                                        row += i < dragFrom ? 1 : 0
                                    else if (other.y + other.height / 2 < centre)
                                        ++row
                                }
                                return row
                            }

                            PlasmaComponents3.Label {
                                anchors.centerIn: parent
                                visible: list.count === 0
                                horizontalAlignment: Text.AlignHCenter
                                opacity: 0.6
                                text: ctl.notes.count === 0 ? i18n("No notes yet.\nPress + to add one.")
                                    : ctl.filter === 3 ? i18n("Nothing urgent.\nOpen notes that are overdue or due in the next %1 days show up here.", ctl.importantDays)
                                    : ctl.tagFilter.length > 0 ? ctl.tagInvert ? i18n("Every note has one of the chosen tags.") : i18n("No note has all the chosen tags.")
                                    : ctl.filter === 4 ? i18n("No ideas yet.\nGive a note the tag %1 and it shows up here.", ctl.ideaTag)
                                    : i18n("Nothing here")
                            }

                            delegate: Item {
                                id: slot
                                width: ListView.view.width - ListView.view.leftMargin - ListView.view.rightMargin
                                height: card.height
                                z: drag.active ? 10 : 1

                                // how far this card slides while another one is dragged past it
                                property real shift: {
                                    const from = list.dragFrom, to = list.dragTo
                                    if (from < 0 || index === from)
                                        return 0
                                    if (from < to && index > from && index <= to)
                                        return -list.dragHeight
                                    if (from > to && index >= to && index < from)
                                        return list.dragHeight
                                    return 0
                                }
                                Behavior on shift {
                                    enabled: !list.settling
                                    NumberAnimation { duration: Kirigami.Units.shortDuration }
                                }

                                Rectangle {
                                    id: card
                                    width: slot.width
                                    height: row.implicitHeight + Kirigami.Units.largeSpacing * 2
                                    transform: Translate { y: slot.shift }
                                    radius: Kirigami.Units.cornerRadius
                                    color: hover.hovered
                                        ? Qt.alpha(Kirigami.Theme.highlightColor, 0.18)
                                        : Qt.alpha(Kirigami.Theme.textColor, 0.06)
                                    opacity: model.completed ? 0.55 : 1.0

                                    Behavior on color { ColorAnimation { duration: Kirigami.Units.shortDuration } }
                                    HoverHandler { id: hover }

                                    // a click on the card (not on a button or link, which sit above it) opens the note
                                    MouseArea {
                                        anchors.fill: parent
                                        onClicked: root.detailId = model.noteId
                                    }

                                    RowLayout {
                                        id: row
                                        anchors.fill: parent
                                        anchors.margins: Kirigami.Units.largeSpacing
                                        spacing: Kirigami.Units.largeSpacing

                                        ColumnLayout {
                                            Layout.fillWidth: true
                                            spacing: 2

                                            RowLayout {
                                                Layout.fillWidth: true
                                                spacing: Kirigami.Units.smallSpacing

                                                // a star in front of the title of a starred note
                                                Image {
                                                    visible: model.starred
                                                    source: Qt.resolvedUrl("icons/star-filled.png")
                                                    sourceSize: Qt.size(Kirigami.Units.iconSizes.small * 3, Kirigami.Units.iconSizes.small * 3)
                                                    smooth: true
                                                    mipmap: true
                                                    Layout.preferredWidth: Kirigami.Units.iconSizes.small * 1.1
                                                    Layout.preferredHeight: Kirigami.Units.iconSizes.small * 1.1
                                                }
                                                PlasmaComponents3.Label {
                                                    Layout.fillWidth: true
                                                    text: root.linkify(model.title)
                                                    textFormat: Text.StyledText
                                                    linkColor: Kirigami.Theme.linkColor
                                                    onLinkActivated: link => Qt.openUrlExternally(link)
                                                    HoverHandler { cursorShape: parent.hoveredLink !== "" ? Qt.PointingHandCursor : Qt.ArrowCursor }
                                                    font.bold: true
                                                    font.strikeout: model.completed
                                                    elide: Text.ElideRight
                                                }
                                            }
                                            // the description as Markdown, cut after a few lines (the whole text is in the detail)
                                            NoteBody {
                                                Layout.fillWidth: true
                                                visible: !empty
                                                preview: true
                                                maxLines: 4
                                                source: model.description
                                                linkify: root.linkify
                                                textColor: Kirigami.Theme.textColor
                                                linkColor: Kirigami.Theme.linkColor
                                                lineColor: Qt.alpha(Kirigami.Theme.textColor, 0.4)
                                                pointSize: Kirigami.Theme.smallFont.pointSize
                                                opacity: 0.7
                                            }
                                            // the first tags that fit on one line
                                            TagFlow {
                                                Layout.fillWidth: true
                                                Layout.topMargin: 2
                                                visible: model.tags !== "[]"
                                                oneLine: true
                                                tags: JSON.parse(model.tags)
                                                accent: Kirigami.Theme.highlightColor
                                                pointSize: Kirigami.Theme.smallFont.pointSize - 1
                                            }
                                            RowLayout {
                                                visible: model.dueDate > 0
                                                spacing: Kirigami.Units.smallSpacing

                                                // overdue = deadline day is before today and the note is still open
                                                readonly property bool overdue: !model.completed && model.dueDate < ctl.startOfToday()

                                                Image {
                                                    source: Qt.resolvedUrl("icons/" + (parent.overdue ? "calendar-alert" : "calendar") + ".png")
                                                    sourceSize: Qt.size(Kirigami.Units.iconSizes.small * 3, Kirigami.Units.iconSizes.small * 3)
                                                    smooth: true
                                                    mipmap: true
                                                    Layout.preferredWidth: Kirigami.Units.iconSizes.small * 1.25
                                                    Layout.preferredHeight: Kirigami.Units.iconSizes.small * 1.25
                                                }
                                                PlasmaComponents3.Label {
                                                    text: new Date(model.dueDate).toLocaleDateString(Qt.locale(), Locale.ShortFormat)
                                                    font.pointSize: Kirigami.Theme.smallFont.pointSize
                                                    color: parent.overdue ? Kirigami.Theme.negativeTextColor : Kirigami.Theme.textColor
                                                    opacity: parent.overdue ? 1 : 0.7
                                                }
                                            }
                                        }

                                        // Always occupies its space so the card doesn't jump when it appears.
                                        NavButton {
                                            Layout.alignment: Qt.AlignVCenter
                                            visible: model.missing
                                            iconName: "upload"
                                            iconSize: Kirigami.Units.iconSizes.smallMedium
                                            wide: false
                                            tip: i18n("Upload again")
                                            opacity: hover.hovered ? 1 : 0
                                            enabled: hover.hovered
                                            onClicked: ctl.reuploadNote(model.noteId)
                                        }

                                        // shown only while the pointer is on the note; a starred note keeps its star in the title
                                        NavButton {
                                            Layout.alignment: Qt.AlignVCenter
                                            iconName: model.starred ? "star-filled" : "star"
                                            iconSize: Kirigami.Units.iconSizes.smallMedium
                                            wide: false
                                            tip: model.starred ? i18n("Remove the star") : i18n("Mark as important (star)")
                                            opacity: hover.hovered ? 1 : 0
                                            enabled: hover.hovered
                                            onClicked: ctl.setStarred(model.noteId, !model.starred)
                                        }

                                        NavButton {
                                            Layout.alignment: Qt.AlignVCenter
                                            iconName: "trash-red"
                                            iconSize: Kirigami.Units.iconSizes.smallMedium
                                            wide: false
                                            tip: i18n("Delete")
                                            opacity: hover.hovered ? 1 : 0
                                            enabled: hover.hovered
                                            onClicked: ctl.removeNote(model.noteId)
                                        }

                                        NavButton {
                                            Layout.alignment: Qt.AlignVCenter
                                            iconName: "pencil"
                                            iconSize: Kirigami.Units.iconSizes.smallMedium
                                            wide: false
                                            tip: i18n("Edit")
                                            opacity: hover.hovered ? 1 : 0
                                            enabled: hover.hovered
                                            onClicked: root.editNote = { noteId: model.noteId, title: model.title,
                                                                         description: model.description, dueDate: model.dueDate }
                                        }

                                        // shown only while the pointer is on the note; completed notes are already
                                        // struck through and dimmed, so the button then reopens the note
                                        NavButton {
                                            Layout.alignment: Qt.AlignVCenter
                                            iconName: "check-double"
                                            iconSize: Kirigami.Units.iconSizes.smallMedium
                                            wide: false
                                            tip: model.completed ? i18n("Mark as not completed") : i18n("Mark as completed")
                                            opacity: hover.hovered ? 1 : 0
                                            enabled: hover.hovered
                                            onClicked: ctl.setCompleted(model.noteId, !model.completed)
                                        }
                                    }

                                    // red dot: this note was deleted from the cloud on another device
                                    Item {
                                        visible: model.missing
                                        anchors.top: parent.top
                                        anchors.right: parent.right
                                        width: Kirigami.Units.iconSizes.small
                                        height: width
                                        HoverHandler { id: dotHover }
                                        Rectangle {
                                            anchors.centerIn: parent
                                            width: Kirigami.Units.smallSpacing * 2
                                            height: width
                                            radius: width / 2
                                            color: Kirigami.Theme.negativeTextColor
                                        }
                                        PlasmaComponents3.ToolTip {
                                            visible: dotHover.hovered
                                            text: i18n("This note is no longer online (it was deleted on another device). Upload it again or delete it here.")
                                        }
                                    }

                                    onYChanged: {
                                        if (drag.active)
                                            list.dragTo = list.dropRow(slot, card)
                                    }

                                    DragHandler {
                                        id: drag
                                        enabled: !ctl.dragLocked
                                        target: card
                                        xAxis.enabled: false
                                        // may overhang the first/last card by half a row, so the ends can be reached
                                        yAxis.minimum: -slot.y - card.height / 2
                                        yAxis.maximum: list.contentHeight - slot.y - card.height / 2
                                        onActiveChanged: {
                                            const view = list
                                            if (active) {
                                                view.dragHeight = card.height + view.spacing
                                                view.dragFrom = index
                                                view.dragTo = index
                                            } else {
                                                const from = view.dragFrom, to = view.dragTo
                                                view.settling = true
                                                view.dragFrom = -1
                                                view.dragTo = -1
                                                ctl.dropNote(from, to)
                                                card.y = 0
                                                view.settling = false
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Settings. Real options arrive with the features they control. Scrolls: the setup QR code
                        // is taller than the popup.
                        PlasmaComponents3.ScrollView {
                        id: settingsScroll
                        contentWidth: availableWidth
                        clip: true
                        QQC2.ScrollBar.horizontal.policy: QQC2.ScrollBar.AlwaysOff

                        ColumnLayout {
                            width: settingsScroll.availableWidth
                            spacing: Kirigami.Units.largeSpacing

                        // ---- Firebase project (Web API key, project id): entered here, kept on this device ----
                        PlasmaComponents3.Label {
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            Layout.topMargin: Kirigami.Units.largeSpacing
                            font.bold: true
                            text: i18n("Firebase project")
                        }
                        ColumnLayout {
                            id: keyBox
                            // editing while there is no key yet (first run) or after pressing Edit
                            property bool editing: !ctl.configured
                        property string problem: ""
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            spacing: Kirigami.Units.smallSpacing

                            Connections {
                                target: ctl
                                function onConfiguredChanged() { keyBox.editing = !ctl.configured }
                            }

                            PlasmaComponents3.Label {
                                Layout.fillWidth: true
                                wrapMode: Text.Wrap
                                opacity: 0.7
                                text: keyBox.editing
                                    ? i18n("Needed to sign in and sync. Every user syncs through their own Firebase project: paste its Web API key and Project ID from the Firebase console (Project settings, General). Without them the notes stay on this device only.")
                                    : i18n("Project: %1, key …%2", ctl.projectId, ctl.apiKey.slice(-4))
                            }
                            PlasmaComponents3.TextField {
                                id: apiKeyField
                                Layout.fillWidth: true
                                visible: keyBox.editing
                                placeholderText: i18n("Web API key, or paste a setup code")
                                text: ctl.apiKey
                                onAccepted: projectField.forceActiveFocus()
                                // a setup code from another device (Copy setup code there) fills in the project and the key at once
                                onTextChanged: if (text.trim().toLowerCase().indexOf("chaosnote:setup?") === 0) {
                                    keyBox.problem = ctl.applySetupCode(text)
                                    if (keyBox.problem === "") keyBox.editing = false
                                }
                            }
                            PlasmaComponents3.TextField {
                                id: projectField
                                Layout.fillWidth: true
                                visible: keyBox.editing
                                placeholderText: i18n("Project ID")
                                text: ctl.projectId
                                onAccepted: saveKeyButton.clicked()
                            }
                            PlasmaComponents3.Label {
                                Layout.fillWidth: true
                                visible: keyBox.editing && keyBox.problem !== ""
                                wrapMode: Text.Wrap
                                color: "#e06c75"
                                text: keyBox.problem
                            }
                            RowLayout {
                                spacing: Kirigami.Units.smallSpacing
                                TextButton {
                                    id: saveKeyButton
                                    primary: true
                                    visible: keyBox.editing
                                    text: i18n("Save")
                                    enabled: apiKeyField.text.trim() !== "" && projectField.text.trim() !== ""
                                    onClicked: if (enabled) {
                                keyBox.problem = ctl.firebaseProblem(apiKeyField.text, projectField.text)
                                if (keyBox.problem === "") { ctl.setFirebase(apiKeyField.text, projectField.text); keyBox.editing = false }
                            }
                                }
                                TextButton {
                                    visible: keyBox.editing && ctl.configured
                                    text: i18n("Cancel")
                                    onClicked: { apiKeyField.text = ctl.apiKey; projectField.text = ctl.projectId; keyBox.problem = ""; keyBox.editing = false }
                                }
                                TextButton {
                                    visible: keyBox.editing && !ctl.configured && !ctl.setupSeen
                                    text: i18n("Skip for now")
                                    onClicked: { ctl.skipSetup(); root.settingsOpen = false }
                                }
                                TextButton {
                                    visible: !keyBox.editing
                                    text: i18n("Edit")
                                    onClicked: { apiKeyField.text = ctl.apiKey; projectField.text = ctl.projectId; keyBox.editing = true }
                                }
                            }
                        }


                            Kirigami.Heading {
                                Layout.margins: Kirigami.Units.largeSpacing
                                level: 4
                                text: i18n("Account")
                            }

                            // signed in
                            ColumnLayout {
                                visible: ctl.userEmail !== ""
                                Layout.fillWidth: true
                                Layout.leftMargin: Kirigami.Units.largeSpacing
                                Layout.rightMargin: Kirigami.Units.largeSpacing
                                spacing: Kirigami.Units.largeSpacing

                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    wrapMode: Text.Wrap
                                    text: i18n("Signed in as %1", ctl.userEmail)
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    wrapMode: Text.Wrap
                                    opacity: 0.7
                                    text: i18n("Your notes stay on this device when you sign out.")
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authInfo !== ""
                                    wrapMode: Text.Wrap
                                    color: Kirigami.Theme.positiveTextColor
                                    text: ctl.authInfo
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authError !== ""
                                    wrapMode: Text.Wrap
                                    color: Kirigami.Theme.negativeTextColor
                                    text: ctl.authError
                                }
                                // ---- encryption key of the cloud copy ----
                                ColumnLayout {
                                    Layout.fillWidth: true
                                    spacing: Kirigami.Units.smallSpacing

                                    Kirigami.Heading {
                                        level: 5
                                        text: i18n("Encryption key")
                                    }
                                    RowLayout {
                                        visible: ctl.keyBusy
                                        Layout.fillWidth: true
                                        spacing: Kirigami.Units.largeSpacing
                                        PlasmaComponents3.BusyIndicator {
                                            running: ctl.keyBusy
                                            Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                                            Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                        }
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            wrapMode: Text.Wrap
                                            text: i18n("Setting up encryption. Please keep this open, it is not finished yet.")
                                        }
                                    }
                                    RowLayout {
                                        visible: ctl.keyPhase === "" && !ctl.keyBusy
                                        Layout.fillWidth: true
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            wrapMode: Text.Wrap
                                            opacity: 0.7
                                            text: i18n("The encryption key is not checked yet, so nothing syncs.")
                                        }
                                        TextButton {
                                            text: i18n("Retry")
                                            onClicked: ctl.startKeyFlow()
                                        }
                                    }

                                    // a new key was made: show it, sync waits for the confirmation
                                    ColumnLayout {
                                        visible: ctl.keyPhase === "save"
                                        Layout.fillWidth: true
                                        spacing: Kirigami.Units.smallSpacing
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            wrapMode: Text.Wrap
                                            text: i18n("Your notes are encrypted on this device before they are uploaded. This is your key. Without it nobody, you included, can read the notes in the cloud. Store it somewhere safe, you need it to add another device. Sync starts when you confirm.")
                                        }
                                        // four fixed lines, never re-wrapped by the width of the window
                                        Rectangle {
                                            visible: !ctl.setupShown
                                            implicitWidth: keyBlockSave.implicitWidth + Kirigami.Units.largeSpacing * 2
                                            implicitHeight: keyBlockSave.implicitHeight + Kirigami.Units.largeSpacing * 2
                                            radius: Kirigami.Units.cornerRadius
                                            color: Qt.alpha(Kirigami.Theme.textColor, 0.08)
                                            TextEdit {
                                                id: keyBlockSave
                                                anchors.centerIn: parent
                                                readOnly: true
                                                selectByMouse: true
                                                wrapMode: TextEdit.NoWrap
                                                horizontalAlignment: TextEdit.AlignHCenter
                                                font.family: "monospace"
                                                font.bold: true
                                                font.pointSize: Kirigami.Theme.defaultFont.pointSize * 1.2
                                                color: Kirigami.Theme.textColor
                                                text: ctl.keyValue
                                            }
                                        }
                                        // for the phone's camera: the Firebase project and the key at once (SetupCode.js)
                                        QrImage {
                                            visible: ctl.setupShown
                                            implicitWidth: Kirigami.Units.gridUnit * 12
                                            text: ctl.setupCode
                                        }
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            visible: ctl.setupShown
                                            wrapMode: Text.Wrap
                                            opacity: 0.7
                                            text: i18n("Scan it with the phone app to set it up at once: the Firebase project and this key. You still sign in there with your password.")
                                        }
                                        RowLayout {
                                            TextButton {
                                                visible: ctl.setupCode !== ""
                                                text: ctl.setupShown ? i18n("Show key") : i18n("Show setup code")
                                                onClicked: ctl.toggleSetupShown()
                                            }
                                            TextButton {
                                                text: ctl.setupShown ? i18n("Copy setup code") : i18n("Copy key")
                                                onClicked: root.copyText(ctl.setupShown ? ctl.setupCode : ctl.keyText())
                                            }
                                            TextButton {
                                                primary: true
                                                text: i18n("I saved it")
                                                onClicked: ctl.confirmKey()
                                            }
                                        }
                                    }

                                    // the cloud has a key this device doesn't know
                                    ColumnLayout {
                                        visible: ctl.keyPhase === "enter"
                                        Layout.fillWidth: true
                                        spacing: Kirigami.Units.smallSpacing
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            wrapMode: Text.Wrap
                                            text: ctl.keyMismatch
                                                ? i18n("The key for this account was changed on another device. Enter the new key to sync again.")
                                                : i18n("The notes in the cloud are encrypted. Enter your encryption key to sync this device.")
                                        }
                                        PlasmaComponents3.TextField {
                                            id: keyField
                                            Layout.fillWidth: true
                                            placeholderText: i18n("XXXX-XXXX-XXXX-...")
                                            font.family: "monospace"
                                            enabled: !ctl.keyBusy
                                            onAccepted: ctl.submitKey(text)
                                            Connections {
                                                target: ctl
                                                function onKeyPhaseChanged() { keyField.text = "" }
                                            }
                                        }
                                        TextButton {
                                            primary: true
                                            text: i18n("Unlock")
                                            enabled: !ctl.keyBusy && keyField.text.trim() !== ""
                                            onClicked: ctl.submitKey(keyField.text)
                                        }
                                    }

                                    // key known: show or copy it on demand
                                    ColumnLayout {
                                        visible: ctl.keyPhase === "ready"
                                        Layout.fillWidth: true
                                        spacing: Kirigami.Units.smallSpacing
                                        RowLayout {
                                            TextButton {
                                                text: ctl.keyShown ? i18n("Hide key") : i18n("Show key")
                                                onClicked: ctl.toggleKeyShown()
                                            }
                                            TextButton {
                                                visible: ctl.setupCode !== ""
                                                text: ctl.setupShown ? i18n("Hide setup code") : i18n("Show setup code")
                                                onClicked: ctl.toggleSetupShown()
                                            }
                                            // copies what is shown, so nothing is copied unseen
                                            TextButton {
                                                visible: ctl.keyShown || ctl.setupShown
                                                text: ctl.setupShown ? i18n("Copy setup code") : i18n("Copy key")
                                                onClicked: root.copyText(ctl.setupShown ? ctl.setupCode : ctl.keyText())
                                            }
                                        }
                                        Rectangle {
                                            visible: ctl.keyShown
                                            implicitWidth: keyBlockReady.implicitWidth + Kirigami.Units.largeSpacing * 2
                                            implicitHeight: keyBlockReady.implicitHeight + Kirigami.Units.largeSpacing * 2
                                            radius: Kirigami.Units.cornerRadius
                                            color: Qt.alpha(Kirigami.Theme.textColor, 0.08)
                                            TextEdit {
                                                id: keyBlockReady
                                                anchors.centerIn: parent
                                                readOnly: true
                                                selectByMouse: true
                                                wrapMode: TextEdit.NoWrap
                                                horizontalAlignment: TextEdit.AlignHCenter
                                                font.family: "monospace"
                                                font.bold: true
                                                font.pointSize: Kirigami.Theme.defaultFont.pointSize * 1.2
                                                color: Kirigami.Theme.textColor
                                                text: ctl.keyValue
                                            }
                                        }
                                        QrImage {
                                            visible: ctl.setupShown
                                            implicitWidth: Kirigami.Units.gridUnit * 12
                                            text: ctl.setupCode
                                        }
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            visible: ctl.setupShown
                                            wrapMode: Text.Wrap
                                            opacity: 0.7
                                            text: i18n("Scan it with the phone app to set it up at once: the Firebase project and this key. You still sign in there with your password.")
                                        }
                                    }

                                    PlasmaComponents3.Label {
                                        Layout.fillWidth: true
                                        visible: ctl.keyError !== ""
                                        wrapMode: Text.Wrap
                                        color: Kirigami.Theme.negativeTextColor
                                        text: ctl.keyError
                                    }

                                    // lost key
                                    TextButton {
                                        visible: (ctl.keyPhase === "enter" || ctl.keyPhase === "ready") && !ctl.resetOpen
                                        text: ctl.keyPhase === "enter" ? i18n("Lost the key? Reset…") : i18n("Reset key…")
                                        enabled: !ctl.keyBusy
                                        onClicked: ctl.resetOpen = true
                                    }
                                    ColumnLayout {
                                        visible: ctl.resetOpen
                                        Layout.fillWidth: true
                                        spacing: Kirigami.Units.smallSpacing
                                        PlasmaComponents3.Label {
                                            Layout.fillWidth: true
                                            wrapMode: Text.Wrap
                                            color: Kirigami.Theme.negativeTextColor
                                            text: i18n("This deletes ALL notes from the cloud and creates a new key. The notes on this device stay and are uploaded again, encrypted with the new key. Notes that exist only in the cloud or only on other devices are gone from the cloud. Other devices will ask for the new key.")
                                        }
                                        RowLayout {
                                            TextButton {
                                                destructive: true
                                                text: i18n("Delete cloud notes and make a new key")
                                                enabled: !ctl.keyBusy
                                                onClicked: ctl.resetKey()
                                            }
                                            TextButton {
                                                text: i18n("Cancel")
                                                enabled: !ctl.keyBusy
                                                onClicked: ctl.resetOpen = false
                                            }
                                        }
                                    }
                                }

                                TextButton {
                                    text: i18n("Sign out")
                                    onClicked: ctl.signOut()
                                }
                            }

                            // signed in, email not verified yet
                            ColumnLayout {
                                visible: ctl.userEmail === "" && ctl.pending !== null
                                Layout.fillWidth: true
                                Layout.leftMargin: Kirigami.Units.largeSpacing
                                Layout.rightMargin: Kirigami.Units.largeSpacing
                                spacing: Kirigami.Units.largeSpacing

                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    wrapMode: Text.Wrap
                                    text: i18n("Verify your email: %1", ctl.pending ? ctl.pending.email : "")
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authInfo !== ""
                                    wrapMode: Text.Wrap
                                    opacity: 0.8
                                    text: ctl.authInfo
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authError !== ""
                                    wrapMode: Text.Wrap
                                    color: Kirigami.Theme.negativeTextColor
                                    text: ctl.authError
                                }
                                RowLayout {
                                    spacing: Kirigami.Units.smallSpacing

                                    TextButton {
                                        primary: true
                                        text: i18n("Continue")
                                        enabled: !ctl.authBusy
                                        onClicked: ctl.checkVerified()
                                    }
                                    TextButton {
                                        text: i18n("Resend email")
                                        enabled: !ctl.authBusy
                                        onClicked: ctl.resendVerification()
                                    }
                                    TextButton {
                                        text: i18n("Cancel")
                                        enabled: !ctl.authBusy
                                        onClicked: ctl.cancelPending()
                                    }
                                    PlasmaComponents3.BusyIndicator {
                                        running: ctl.authBusy
                                        visible: ctl.authBusy
                                        Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                                        Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                    }
                                }
                            }

                            // signed out
                            ColumnLayout {
                                visible: ctl.userEmail === "" && ctl.pending === null
                                Layout.fillWidth: true
                                Layout.leftMargin: Kirigami.Units.largeSpacing
                                Layout.rightMargin: Kirigami.Units.largeSpacing
                                spacing: Kirigami.Units.largeSpacing

                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    wrapMode: Text.Wrap
                                    opacity: 0.7
                                    text: ctl.configured
                                        ? i18n("Notes are stored on this device. Sign in to sync them between devices.")
                                        : i18n("Notes are stored on this device. Sign-in is not set up: enter your Firebase project above.")
                                }

                                PlasmaComponents3.TextField {
                                    id: emailField
                                    Layout.fillWidth: true
                                    visible: ctl.configured
                                    enabled: !ctl.authBusy
                                    placeholderText: i18n("Email")
                                    inputMethodHints: Qt.ImhEmailCharactersOnly
                                    onAccepted: passwordField.forceActiveFocus()
                                }
                                PlasmaComponents3.TextField {
                                    id: passwordField
                                    Layout.fillWidth: true
                                    visible: ctl.configured
                                    enabled: !ctl.authBusy
                                    placeholderText: i18n("Password")
                                    echoMode: TextInput.Password
                                    onAccepted: signInButton.clicked()
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authInfo !== ""
                                    wrapMode: Text.Wrap
                                    color: Kirigami.Theme.positiveTextColor
                                    text: ctl.authInfo
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    visible: ctl.authError !== ""
                                    wrapMode: Text.Wrap
                                    color: Kirigami.Theme.negativeTextColor
                                    text: ctl.authError
                                }
                                RowLayout {
                                    visible: ctl.configured
                                    spacing: Kirigami.Units.smallSpacing

                                    TextButton {
                                        id: signInButton
                                        primary: true
                                        text: i18n("Sign in")
                                        enabled: !ctl.authBusy && emailField.text.trim() !== "" && passwordField.text !== ""
                                        onClicked: {
                                            if (enabled)
                                                ctl.authenticate(false, emailField.text.trim(), passwordField.text)
                                        }
                                    }
                                    TextButton {
                                        text: i18n("Create account")
                                        enabled: signInButton.enabled
                                        onClicked: ctl.authenticate(true, emailField.text.trim(), passwordField.text)
                                    }
                                    TextButton {
                                        text: i18n("Forgot password?")
                                        enabled: !ctl.authBusy
                                        onClicked: ctl.resetPassword(emailField.text.trim())
                                    }
                                    PlasmaComponents3.BusyIndicator {
                                        running: ctl.authBusy
                                        visible: ctl.authBusy
                                        Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                                        Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                    }
                                }
                            }
                            Item { Layout.fillHeight: true }

                            // ---- Updates: the shared check for a newer release (core/updates/README.md) ----
                            Kirigami.Heading {
                                Layout.margins: Kirigami.Units.largeSpacing
                                Layout.bottomMargin: 0
                                level: 4
                                text: i18n("Updates")
                            }
                            ColumnLayout {
                                Layout.fillWidth: true
                                Layout.leftMargin: Kirigami.Units.largeSpacing
                                Layout.rightMargin: Kirigami.Units.largeSpacing
                                spacing: Kirigami.Units.smallSpacing

                                PlasmaComponents3.CheckBox {
                                    text: i18n("Check for a new version once a day")
                                    checked: ctl.updateCheck
                                    onToggled: ctl.setUpdateCheck(checked)
                                }
                                PlasmaComponents3.CheckBox {
                                    text: i18n("Include nightly builds")
                                    enabled: ctl.updateCheck
                                    checked: ctl.updateNightly
                                    onToggled: ctl.setUpdateNightly(checked)
                                }
                                PlasmaComponents3.Label {
                                    Layout.fillWidth: true
                                    wrapMode: Text.Wrap
                                    opacity: 0.7
                                    text: i18n("One request to GitHub. Nothing about you or your notes is sent.")
                                }
                                RowLayout {
                                    spacing: Kirigami.Units.smallSpacing
                                    TextButton {
                                        text: i18n("Check now")
                                        enabled: !ctl.updateBusy
                                        onClicked: ctl.checkUpdates(true)
                                    }
                                    PlasmaComponents3.BusyIndicator {
                                        running: ctl.updateBusy
                                        visible: ctl.updateBusy
                                        Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                                        Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                    }
                                    PlasmaComponents3.Label {
                                        Layout.fillWidth: true
                                        wrapMode: Text.Wrap
                                        text: ctl.updateStatus === "newest" ? i18n("This is the newest version.")
                                            : ctl.updateStatus === "available" && ctl.update !== null ? i18n("Version %1 is available.", ctl.update.version)
                                            : ctl.updateStatus === "failed" ? i18n("Could not reach GitHub.")
                                            : ""
                                    }
                                }
                            }

                            // ---- the version of this widget (metadata.json) ----
                            PlasmaComponents3.Label {
                                Layout.fillWidth: true
                                Layout.leftMargin: Kirigami.Units.largeSpacing
                                Layout.rightMargin: Kirigami.Units.largeSpacing
                                Layout.bottomMargin: Kirigami.Units.largeSpacing
                                opacity: 0.7
                                text: i18n("Version %1", Plasmoid.metaData.version)
                            }

                            // the password never outlives a successful sign-in
                            Connections {
                                target: ctl
                                function onUserEmailChanged() {
                                    if (ctl.userEmail !== "")
                                        passwordField.text = ""
                                }
                                function onPendingChanged() {
                                    if (ctl.pending !== null)
                                        passwordField.text = ""
                                }
                            }
                        }
                        }

                        CalendarPage {
                            id: calendarPage
                            app: root
                            controller: ctl
                        }
                    }
                }
            }

            // ---- A newer version is out (the shared update check, see Settings) ----
            Kirigami.Separator { visible: ctl.updateShown; Layout.fillWidth: true }
            RowLayout {
                visible: ctl.updateShown
                Layout.fillWidth: true
                Layout.leftMargin: Kirigami.Units.largeSpacing
                Layout.rightMargin: Kirigami.Units.smallSpacing
                spacing: Kirigami.Units.smallSpacing
                PlasmaComponents3.Label {
                    Layout.fillWidth: true
                    elide: Text.ElideRight
                    color: Kirigami.Theme.highlightColor
                    text: i18n("Version %1 is available", ctl.updateShown ? ctl.update.version : "")
                }
                TextButton {
                    text: i18n("Open")
                    onClicked: Qt.openUrlExternally(ctl.update.url)
                }
                TextButton {
                    quiet: true
                    text: i18n("Later")
                    onClicked: ctl.dismissUpdate()
                }
            }

            // ---- Footer: account status ----
            Kirigami.Separator { Layout.fillWidth: true }

            RowLayout {
                Layout.fillWidth: true
                Layout.margins: Kirigami.Units.smallSpacing
                Layout.leftMargin: Kirigami.Units.largeSpacing
                spacing: Kirigami.Units.smallSpacing

                Rectangle {
                    width: Kirigami.Units.smallSpacing * 2
                    height: width
                    radius: width / 2
                    color: ctl.userEmail === "" ? Kirigami.Theme.disabledTextColor
                        : ctl.syncError !== "" ? Kirigami.Theme.negativeTextColor
                        : ctl.keyPhase === "save" || ctl.keyPhase === "enter" ? Kirigami.Theme.neutralTextColor
                        : Kirigami.Theme.positiveTextColor
                }
                PlasmaComponents3.Label {
                    Layout.fillWidth: true
                    elide: Text.ElideRight
                    font.pointSize: Kirigami.Theme.smallFont.pointSize
                    opacity: 0.8
                    text: ctl.userEmail !== "" ? (
                            ctl.syncError !== "" ? i18n("Sync failed: %1", ctl.syncError)
                            : ctl.keyPhase === "save" ? i18n("Confirm your encryption key in Settings to start syncing")
                            : ctl.keyPhase === "enter" ? i18n("Enter your encryption key in Settings to sync")
                            : ctl.syncing ? i18n("Syncing…")
                            : i18n("Signed in as %1", ctl.userEmail))
                        : ctl.pending !== null ? i18n("Waiting for email verification · local only")
                        : i18n("Not signed in · local only")
                    PlasmaComponents3.ToolTip {
                        visible: footerHover.hovered && ctl.syncError !== ""
                        text: ctl.syncError
                    }
                    HoverHandler { id: footerHover }
                }

                // Sync state, also for the automatic syncs. A click syncs now and the button shows the result.
                PlasmaComponents3.ToolButton {
                    id: syncButton
                    visible: ctl.userEmail !== ""
                    // "syncing" as shown: stays on for at least a second so a quick sync is still visible
                    property bool busy: ctl.syncing
                    Connections {
                        target: ctl
                        function onSyncingChanged() {
                            if (ctl.syncing) {
                                syncButton.busy = true
                                minSpin.restart()
                            } else if (!minSpin.running) {
                                syncButton.busy = false
                            }
                        }
                    }
                    Timer {
                        id: minSpin
                        interval: 1000
                        onTriggered: syncButton.busy = ctl.syncing
                    }
                    enabled: !busy
                    flat: true
                    // Synced blue, Syncing orange, Failed red
                    readonly property color stateColor: busy ? "#f5a97f" : ctl.syncError !== "" ? Kirigami.Theme.negativeTextColor : "#8aadf4"
                    readonly property string stateText: busy ? i18n("Syncing") : ctl.syncError !== "" ? i18n("Failed") : i18n("Synced")
                    onClicked: ctl.keyPhase === "" ? ctl.startKeyFlow() : ctl.syncNow()
                    Accessible.name: stateText

                    contentItem: Row {
                        spacing: Kirigami.Units.smallSpacing
                        Image {
                            id: syncIcon
                            anchors.verticalCenter: parent.verticalCenter
                            width: Kirigami.Units.iconSizes.smallMedium
                            height: width
                            source: Qt.resolvedUrl("icons/sync-arrows.png")
                            sourceSize: Qt.size(width * 2, width * 2)
                            smooth: true
                            mipmap: true
                            RotationAnimator on rotation {
                                id: spin
                                from: 0
                                to: 360
                                duration: 1000
                                loops: Animation.Infinite
                                running: syncButton.busy
                            }
                            // back upright when it stops
                            Connections {
                                target: syncButton
                                function onBusyChanged() { if (!syncButton.busy) syncIcon.rotation = 0 }
                            }
                        }
                        PlasmaComponents3.Label {
                            anchors.verticalCenter: parent.verticalCenter
                            text: syncButton.stateText
                            color: syncButton.stateColor
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                        }
                    }
                    PlasmaComponents3.ToolTip {
                        visible: syncButton.hovered
                        text: ctl.syncError !== "" ? ctl.syncError : i18n("Sync now")
                    }
                }
            }
        }

        // ---- Note details: a full-window page, opened by clicking a note ----
        Rectangle {
            id: detailOverlay
            anchors.fill: parent
            visible: root.detailId !== ""
            color: Kirigami.Theme.backgroundColor
            z: 8

            // the note, read again whenever the list changes (ctl.revision); null once it is gone
            readonly property var note: {
                ctl.revision
                const i = root.detailId === "" ? -1 : ctl.indexOfNote(root.detailId)
                return i < 0 ? null : ctl.notes.get(i)
            }
            onNoteChanged: if (visible && note === null) root.detailId = ""
            // its pictures, read again with the note
            readonly property var images: note === null ? ({}) : ctl.imagesOf(root.detailId)

            MouseArea { anchors.fill: parent }

            ColumnLayout {
                anchors.fill: parent
                spacing: 0

                RowLayout {
                    Layout.fillWidth: true
                    Layout.margins: Kirigami.Units.smallSpacing
                    spacing: Kirigami.Units.smallSpacing

                    TextButton {
                        quiet: true
                        leftPadding: Kirigami.Units.largeSpacing
                        rightPadding: Kirigami.Units.largeSpacing
                        text: "←"
                        onClicked: root.detailId = ""
                        PlasmaComponents3.ToolTip { text: i18n("Back") }
                    }
                    Kirigami.Heading {
                        Layout.fillWidth: true
                        Layout.leftMargin: Kirigami.Units.smallSpacing
                        level: 1
                        font.weight: 900
                        text: i18n("Note")
                    }
                    NavButton {
                        iconName: detailOverlay.note && detailOverlay.note.starred ? "star-filled" : "star"
                        iconSize: Kirigami.Units.iconSizes.smallMedium
                        wide: false
                        tip: detailOverlay.note && detailOverlay.note.starred ? i18n("Remove the star") : i18n("Mark as important (star)")
                        onClicked: ctl.setStarred(root.detailId, !detailOverlay.note.starred)
                    }
                    NavButton {
                        iconName: "check-double"
                        iconSize: Kirigami.Units.iconSizes.smallMedium
                        wide: false
                        tip: detailOverlay.note && detailOverlay.note.completed ? i18n("Mark as not completed") : i18n("Mark as completed")
                        onClicked: ctl.setCompleted(root.detailId, !detailOverlay.note.completed)
                    }
                    NavButton {
                        iconName: "pencil"
                        iconSize: Kirigami.Units.iconSizes.smallMedium
                        wide: false
                        tip: i18n("Edit")
                        onClicked: root.editNote = { noteId: root.detailId, title: detailOverlay.note.title,
                                                     description: detailOverlay.note.description, dueDate: detailOverlay.note.dueDate }
                    }
                    NavButton {
                        iconName: "trash-red"
                        iconSize: Kirigami.Units.iconSizes.smallMedium
                        wide: false
                        tip: i18n("Delete")
                        onClicked: root.confirmNoteId = root.detailId
                    }
                }

                Kirigami.Separator { Layout.fillWidth: true }

                PlasmaComponents3.ScrollView {
                    id: detailScroll
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    contentWidth: availableWidth

                    ColumnLayout {
                        width: detailScroll.availableWidth
                        spacing: Kirigami.Units.largeSpacing

                        SelectableText {
                            Layout.fillWidth: true
                            Layout.margins: Kirigami.Units.largeSpacing
                            Layout.bottomMargin: 0
                            font.pointSize: Kirigami.Theme.defaultFont.pointSize * 1.35
                            font.bold: true
                            font.strikeout: detailOverlay.note ? detailOverlay.note.completed : false
                            content: detailOverlay.note ? root.linkify(detailOverlay.note.title) : ""
                        }

                        // status, deadline and creation date
                        RowLayout {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            spacing: Kirigami.Units.smallSpacing
                            visible: detailOverlay.note !== null && detailOverlay.note.dueDate > 0
                            readonly property bool overdue: detailOverlay.note !== null && !detailOverlay.note.completed
                                                            && detailOverlay.note.dueDate < ctl.startOfToday()

                            Image {
                                source: Qt.resolvedUrl("icons/" + (parent.overdue ? "calendar-alert" : "calendar") + ".png")
                                sourceSize: Qt.size(Kirigami.Units.iconSizes.smallMedium * 2, Kirigami.Units.iconSizes.smallMedium * 2)
                                smooth: true
                                mipmap: true
                                Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                            }
                            SelectableText {
                                Layout.fillWidth: true
                                color: parent.overdue ? Kirigami.Theme.negativeTextColor : Kirigami.Theme.textColor
                                content: detailOverlay.note && detailOverlay.note.dueDate > 0
                                    ? i18n("Deadline: %1", new Date(detailOverlay.note.dueDate).toLocaleDateString(Qt.locale(), Locale.LongFormat))
                                    : ""
                            }
                        }
                        SelectableText {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            opacity: 0.7
                            content: detailOverlay.note
                                ? (detailOverlay.note.completed ? i18n("Completed") + " · " : "")
                                  + i18n("Created %1", new Date(detailOverlay.note.createdAt).toLocaleDateString(Qt.locale(), Locale.LongFormat))
                                : ""
                        }
                        // all the tags of the note
                        TagFlow {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            visible: detailOverlay.note !== null && detailOverlay.note.tags !== "[]"
                            tags: detailOverlay.note ? JSON.parse(detailOverlay.note.tags) : []
                            accent: Kirigami.Theme.highlightColor
                            pointSize: Kirigami.Theme.smallFont.pointSize
                        }

                        Kirigami.Separator { Layout.fillWidth: true }

                        // the whole description: text with links and Markdown images, line breaks kept
                        NoteBody {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            Layout.bottomMargin: Kirigami.Units.largeSpacing
                            visible: !empty
                            source: detailOverlay.note ? detailOverlay.note.description : ""
                            images: detailOverlay.images
                            linkify: root.linkify
                            lineColor: Qt.alpha(Kirigami.Theme.textColor, 0.4)
                        }
                        // room for more content in the future
                    }
                }
            }
        }

        // ---- New note: a full-window page on top of everything else in the popup ----
        Rectangle {
            id: addOverlay
            anchors.fill: parent
            visible: root.addOpen || root.editNote !== null
            color: Kirigami.Theme.backgroundColor
            z: 10

            property double due: 0

            readonly property bool editing: root.editNote !== null
            // the star of the note, saved with Save/Add
            property bool starred: false
            // the note's pictures by name, pasted ones added (ImagePaste.js), saved with Save/Add
            property var images: ({})

            function close() {
                root.addOpen = false
                root.editNote = null
                root.newNoteDue = 0
            }

            function submit() {
                const title = titleField.text.trim()
                if (title === "")
                    return
                tagEditor.commitPending()
                const description = descField.text.trim()
                const kept = ImagePaste.used(description, addOverlay.images)
                if (editing)
                    ctl.updateNote(root.editNote.noteId, title, description, due, addOverlay.starred, tagEditor.tags, kept)
                else
                    ctl.addNote(title, description, due, addOverlay.starred, tagEditor.tags, kept)
                close()
            }

            // Ctrl+V of a picture in the description: the picture joins the note's pictures under a short name and
            // the text gets ![img01.png](img01.png) (ImagePaste.js). Read from the clipboard by ClipboardImage.qml in
            // a few steps.
            function pasteImage() {
                pasteNotice.show(i18n("Adding the picture…"), false)
                clipboardImage.dataUrl(ImagePaste.MAX_SIDE, ImagePaste.MAX_IMAGE_CHARS, url => {
                    if (!addOverlay.visible)
                        return
                    if (url === "") {
                        pasteNotice.show(i18n("The picture could not be added (too large or unreadable)."), true)
                        return
                    }
                    const name = ImagePaste.nextName(addOverlay.images, url)
                    const more = Object.assign({}, addOverlay.images)
                    more[name] = url
                    if (!ImagePaste.fits(descField.text, more, name, url)) {
                        pasteNotice.show(i18n("The note is too large for another picture."), true)
                        return
                    }
                    addOverlay.images = more
                    ImagePaste.insertInto(descField, name)
                    pasteNotice.show("", false)
                })
            }

            ClipboardImage { id: clipboardImage }

            onVisibleChanged: if (visible) {
                pasteNotice.show("", false)
                titleField.text = editing ? root.editNote.title : ""
                descField.text = editing ? root.editNote.description : ""
                due = editing ? root.editNote.dueDate : root.newNoteDue
                starred = editing && ctl.isStarred(root.editNote.noteId)
                images = editing ? ctl.imagesOf(root.editNote.noteId) : {}
                tagEditor.reset(editing ? ctl.tagsOf(root.editNote.noteId) : [])
                calendar.showMonthOf(due)
                titleField.forceActiveFocus()
            }

            // swallow clicks so nothing underneath reacts
            MouseArea { anchors.fill: parent }

            ColumnLayout {
                anchors.fill: parent
                spacing: 0

                RowLayout {
                    Layout.fillWidth: true
                    Layout.margins: Kirigami.Units.smallSpacing
                    spacing: Kirigami.Units.smallSpacing

                    TextButton {
                        quiet: true
                        leftPadding: Kirigami.Units.largeSpacing
                        rightPadding: Kirigami.Units.largeSpacing
                        text: "←"
                        onClicked: addOverlay.close()
                        PlasmaComponents3.ToolTip { text: i18n("Cancel") }
                    }
                    Kirigami.Heading {
                        Layout.fillWidth: true
                        Layout.leftMargin: Kirigami.Units.smallSpacing
                        level: 3
                        text: addOverlay.editing ? i18n("Edit note") : i18n("New note")
                    }
                    NavButton {
                        iconName: addOverlay.starred ? "star-filled" : "star"
                        iconSize: Kirigami.Units.iconSizes.smallMedium
                        wide: false
                        tip: addOverlay.starred ? i18n("Remove the star") : i18n("Mark as important (star)")
                        onClicked: addOverlay.starred = !addOverlay.starred
                    }
                    TextButton {
                        primary: true
                        text: addOverlay.editing ? i18n("Save") : i18n("Add")
                        enabled: titleField.text.trim() !== ""
                        onClicked: addOverlay.submit()
                    }
                }

                Kirigami.Separator { Layout.fillWidth: true }

                PlasmaComponents3.ScrollView {
                    id: pageScroll
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    contentWidth: availableWidth

                    ColumnLayout {
                        width: pageScroll.availableWidth
                        spacing: Kirigami.Units.largeSpacing

                        PlasmaComponents3.TextField {
                            id: titleField
                            Layout.fillWidth: true
                            Layout.margins: Kirigami.Units.largeSpacing
                            Layout.bottomMargin: 0
                            placeholderText: i18n("Title")
                            onAccepted: descField.forceActiveFocus()
                            Keys.onEscapePressed: addOverlay.close()
                        }
                        PlasmaComponents3.TextArea {
                            id: descField
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            Layout.preferredHeight: Kirigami.Units.gridUnit * 5
                            placeholderText: i18n("Description (optional)")
                            wrapMode: TextEdit.Wrap
                            Keys.onEscapePressed: addOverlay.close()
                            Keys.onPressed: event => {
                                if ((event.key === Qt.Key_Return || event.key === Qt.Key_Enter)
                                        && (event.modifiers & Qt.ControlModifier)) {
                                    addOverlay.submit()
                                    event.accepted = true
                                } else if (event.matches(StandardKey.Paste) && clipboardImage.available()) {
                                    addOverlay.pasteImage()
                                    event.accepted = true
                                }
                            }
                        }
                        PlasmaComponents3.Label {
                            id: pasteNotice
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            Layout.topMargin: -Kirigami.Units.smallSpacing
                            visible: text !== ""
                            wrapMode: Text.Wrap
                            font.pointSize: Kirigami.Theme.smallFont.pointSize
                            opacity: 0.8
                            function show(message, error) {
                                text = message
                                color = error ? Kirigami.Theme.negativeTextColor : Kirigami.Theme.textColor
                                if (error)
                                    pasteNoticeTimer.restart()
                            }
                            Timer { id: pasteNoticeTimer; interval: 5000; onTriggered: pasteNotice.text = "" }
                        }

                        TagEditor {
                            id: tagEditor
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            noteId: addOverlay.editing ? root.editNote.noteId : ""
                            known: ctl.knownTags
                            usedElsewhere: ctl.tagUsedElsewhere
                            isValid: ctl.isValidTag
                            maxLength: ctl.tagMaxLength
                            accent: Kirigami.Theme.highlightColor
                            textColor: Kirigami.Theme.textColor
                            pointSize: Kirigami.Theme.defaultFont.pointSize
                        }

                        Kirigami.Separator { Layout.fillWidth: true }

                        RowLayout {
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            spacing: Kirigami.Units.smallSpacing

                            Image {
                                source: Qt.resolvedUrl("icons/calendar.png")
                                sourceSize: Qt.size(Kirigami.Units.iconSizes.smallMedium * 2, Kirigami.Units.iconSizes.smallMedium * 2)
                                smooth: true
                                mipmap: true
                                Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium
                                Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium
                            }
                            PlasmaComponents3.Label {
                                Layout.fillWidth: true
                                text: addOverlay.due > 0
                                    ? i18n("Deadline: %1", new Date(addOverlay.due).toLocaleDateString(Qt.locale(), Locale.LongFormat))
                                    : i18n("No deadline")
                                opacity: addOverlay.due > 0 ? 1 : 0.6
                                elide: Text.ElideRight
                            }
                            TextButton {
                                text: i18n("Today")
                                onClicked: {
                                    addOverlay.due = ctl.startOfToday()
                                    calendar.showMonthOf(addOverlay.due)
                                }
                            }
                            TextButton {
                                text: i18n("Clear")
                                enabled: addOverlay.due > 0
                                onClicked: addOverlay.due = 0
                            }
                        }

                        DeadlineCalendar {
                            id: calendar
                            Layout.fillWidth: true
                            Layout.leftMargin: Kirigami.Units.largeSpacing
                            Layout.rightMargin: Kirigami.Units.largeSpacing
                            Layout.bottomMargin: Kirigami.Units.largeSpacing
                            value: addOverlay.due
                            onPicked: ms => addOverlay.due = ms
                        }
                    }
                }
            }
        }

        // ---- "Are you sure?" for deleting all completed notes ----
        Rectangle {
            anchors.fill: parent
            visible: root.confirmDeleteCount > 0 || root.confirmNoteId !== ""
            color: Qt.alpha(Kirigami.Theme.backgroundColor, 0.85)
            z: 20

            // swallow clicks so nothing underneath reacts; a click outside the box cancels
            MouseArea {
                anchors.fill: parent
                onClicked: { root.confirmDeleteCount = 0; root.confirmNoteId = "" }
            }

            Rectangle {
                anchors.centerIn: parent
                width: Math.min(parent.width - Kirigami.Units.gridUnit * 2, Kirigami.Units.gridUnit * 20)
                height: box.implicitHeight + Kirigami.Units.largeSpacing * 2
                radius: Kirigami.Units.cornerRadius
                color: Kirigami.Theme.backgroundColor
                border.color: Qt.alpha(Kirigami.Theme.textColor, 0.25)
                MouseArea { anchors.fill: parent }

                ColumnLayout {
                    id: box
                    anchors.fill: parent
                    anchors.margins: Kirigami.Units.largeSpacing
                    spacing: Kirigami.Units.largeSpacing

                    Kirigami.Heading {
                        Layout.fillWidth: true
                        level: 3
                        text: i18n("Are you sure?")
                    }
                    PlasmaComponents3.Label {
                        Layout.fillWidth: true
                        wrapMode: Text.WordWrap
                        text: root.confirmNoteId !== ""
                            ? i18n("This note will be deleted. This cannot be undone.")
                            : i18np("Total of %1 completed note will be deleted. This cannot be undone.",
                                    "Total of %1 completed notes will be deleted. This cannot be undone.",
                                    root.confirmDeleteCount)
                    }
                    RowLayout {
                        Layout.fillWidth: true
                        spacing: Kirigami.Units.smallSpacing
                        Item { Layout.fillWidth: true }
                        TextButton {
                            text: i18n("Cancel")
                            onClicked: { root.confirmDeleteCount = 0; root.confirmNoteId = "" }
                        }
                        TextButton {
                            destructive: true
                            primary: true
                            text: root.confirmNoteId !== "" ? i18n("Delete") : i18n("Delete all")
                            onClicked: {
                                if (root.confirmNoteId !== "") {
                                    ctl.removeNote(root.confirmNoteId)
                                    root.detailId = ""
                                } else {
                                    ctl.removeCompleted()
                                }
                                root.confirmDeleteCount = 0
                                root.confirmNoteId = ""
                            }
                        }
                    }
                }
            }
        }
    }
}
