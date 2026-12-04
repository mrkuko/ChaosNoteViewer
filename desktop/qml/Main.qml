import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
// Not used here: NoteStore.js imports it via ".import", which windeployqt does not scan.
// Declaring it in a .qml file makes windeployqt ship the module on Windows.
import QtQuick.LocalStorage

// The tray app's popup. Same screens as the Plasma widget (plasmoid/contents/ui/main.qml): side navigation,
// notes list with sort, new/edit/detail pages, settings, sync state in the footer. All app logic is in the
// shared AppController, reached through TrayController.
ApplicationWindow {
    id: root
    width: 560
    height: 560
    visible: false
    title: "Chaos Note Viewer"
    flags: Qt.Tool | Qt.FramelessWindowHint | Qt.WindowStaysOnTopHint

    // Popup closes as soon as it loses focus; main.cpp reads the hide time
    // to tell "tray click that dismissed it" from "tray click to open it".
    onActiveChanged: if (!active) hide()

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
    property alias ctl: tray

    TrayController {
        id: tray
        active: root.visible
    }

    function copyText(text) {
        clipboard.text = text
        clipboard.selectAll()
        clipboard.copy()
    }
    TextEdit { id: clipboard; visible: false }

    // ---- Installing updates (src/Updater.cpp): a package or AppImage updates itself, other copies only link ----
    Updater { id: updater }
    readonly property bool selfUpdate: updater.kind !== ""
    // the release the shared check offers, unless "Later" hid it: downloaded in the background right away
    readonly property var offeredUpdate: ctl.updateShown ? ctl.update : null
    onOfferedUpdateChanged: if (offeredUpdate !== null && selfUpdate) updater.prepare(offeredUpdate)
    Component.onCompleted: if (offeredUpdate !== null && selfUpdate) updater.prepare(offeredUpdate)
    // "Update" pressed while a sync runs: the install waits until it is done
    property bool updateWaiting: false
    function startUpdate() {
        if (ctl.syncing) {
            updateWaiting = true
            return
        }
        updater.install()
    }
    Connections {
        target: ctl
        function onSyncingChanged() {
            if (!ctl.syncing && root.updateWaiting) {
                root.updateWaiting = false
                updater.install()
            }
        }
    }

    // the Basic style takes all its colors from the palette
    palette {
        window: Theme.bg
        windowText: Theme.text
        base: Theme.bgDark
        text: Theme.text
        button: Theme.border
        buttonText: Theme.text
        highlight: Theme.highlight
        highlightedText: Theme.bgDark
        mid: Theme.border
        dark: Theme.border
        light: Theme.text
        placeholderText: Qt.alpha(Theme.text, 0.5)
        toolTipBase: Theme.bgDark
        toolTipText: Theme.text
        link: Theme.link
    }

    background: Rectangle {
        color: Theme.bg
        border.color: Theme.border
    }

    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 1
        spacing: 0

        RowLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 0

            // ---- Side navigation: which notes the list shows, settings at the bottom ----
            ColumnLayout {
                Layout.fillHeight: true
                Layout.topMargin: Theme.large        // the scratch is taller than its button
                Layout.bottomMargin: Theme.small
                spacing: Theme.large

                Repeater {
                    model: [
                        { icon: "compass", text: qsTr("Open notes"), filter: 0 },
                        { icon: "exclamation", text: qsTr("Important: overdue or due in the next %1 days").arg(ctl.importantDays), filter: 3 },
                        { icon: "check", text: qsTr("Completed"), filter: 1 }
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
                    tip: qsTr("Calendar of deadlines")
                    checked: !root.settingsOpen && root.calendarOpen
                    onClicked: {
                        root.settingsOpen = false
                        root.calendarOpen = true
                    }
                }

                NavButton {
                    iconName: "bulb"
                    tip: qsTr("Ideas: notes with the tag %1").arg(ctl.ideaTag)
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
                    tip: qsTr("Settings")
                    checked: root.settingsOpen
                    onClicked: root.settingsOpen = true
                }
            }

            Rectangle { Layout.fillHeight: true; implicitWidth: 1; color: Theme.border }

            ColumnLayout {
                Layout.fillWidth: true
                Layout.fillHeight: true
                spacing: 0

                // ---- Header ----
                RowLayout {
                    Layout.fillWidth: true
                    Layout.margins: Theme.small
                    spacing: Theme.small

                    Label {
                        Layout.fillWidth: true
                        Layout.leftMargin: Theme.small
                        font.pointSize: 15
                        font.weight: Font.Black
                        elide: Text.ElideRight
                        text: root.settingsOpen ? qsTr("Settings")
                            : root.calendarOpen ? qsTr("Calendar")
                            : [qsTr("Open notes"), qsTr("Completed"), qsTr("All notes"), qsTr("Important"), qsTr("Ideas")][ctl.filter]
                    }
                    // on: starred notes come first, in front of the chosen order
                    NavButton {
                        visible: !root.settingsOpen && !root.calendarOpen
                        iconName: ctl.starredFirst ? "star-filled" : "star"
                        iconSize: Theme.iconMedium
                        tip: ctl.starredFirst ? qsTr("Starred notes first: on") : qsTr("Starred notes first: off")
                        checked: ctl.starredFirst
                        onClicked: ctl.setStarredFirst(!ctl.starredFirst)
                    }
                    // choose tags to narrow the list: a note needs all the chosen ones
                    NavButton {
                        visible: !root.settingsOpen && !root.calendarOpen
                        iconName: "tag"
                        iconSize: Theme.iconMedium
                        tip: ctl.tagFilter.length > 0 ? (ctl.tagInvert ? qsTr("Hiding tags: %1. Click to turn the filter off") : qsTr("Filtered by tags: %1. Click to turn the filter off")).arg(ctl.tagFilter.join(", ")) : qsTr("Filter by tags")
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
                        tip: ctl.sorted ? qsTr("Sorted by %1").arg(ctl.sortText) : qsTr("Sort by")
                        checked: ctl.sorted
                        tipEnabled: !sortMenu.visible
                        onClicked: sortMenu.popup(sortButton, 0, sortButton.height)
                    }
                    NavButton {
                        visible: !root.settingsOpen && !root.calendarOpen && ctl.filter === 1 && ctl.shown.count > 0
                        iconName: "trash-red"
                        tip: qsTr("Delete all completed notes")
                        onClicked: root.confirmDeleteCount = ctl.shown.count
                    }
                    NavButton {
                        visible: !root.settingsOpen
                        iconName: "plus"
                        tip: root.calendarOpen ? qsTr("New note due on the chosen day") : qsTr("New note")
                        onClicked: {
                            root.newNoteDue = root.calendarOpen ? calendarPage.selectedDay : 0
                            root.addOpen = true
                        }
                    }

                    // step 1: what to sort by. The direction is step 2, the switch under the title.
                    Menu {
                        id: sortMenu
                        width: 260
                        Repeater {
                            // upcoming-then-overdue exists only in the important view, where it comes first
                            model: (ctl.filter === 3 ? [{ field: ctl.upcomingSort, text: qsTr("Upcoming, then overdue"), icon: "calendar-alert" }] : []).concat([
                                { field: 0, text: qsTr("Your order (drag to reorder)"), icon: "list" },
                                { field: 1, text: qsTr("Name"), icon: "sort-az" },
                                { field: 2, text: qsTr("Deadline"), icon: "sort-deadline" },
                                { field: 3, text: qsTr("Date created"), icon: "sort-date" }
                            ])
                            delegate: MenuItem {
                                required property var modelData
                                text: modelData.text
                                icon.source: Qt.resolvedUrl("../icons/" + modelData.icon + ".png")
                                icon.color: "transparent"      // keep the chalk colors
                                checkable: true
                                checked: ctl.sortField === modelData.field
                                // the click toggles `checked` itself, put the binding back. Choosing the mode
                                // that is already on keeps its direction; a new one starts with its natural one.
                                onTriggered: {
                                    if (ctl.sortField !== modelData.field)
                                        ctl.setSortField(modelData.field)
                                    checked = Qt.binding(() => ctl.sortField === modelData.field)
                                }
                            }
                        }
                    }
                }

                // a forced order is on: say so, and offer the way back to your own order
                RowLayout {
                    visible: !root.settingsOpen && !root.calendarOpen && ctl.sorted
                    Layout.fillWidth: true
                    Layout.leftMargin: Theme.large
                    Layout.rightMargin: Theme.small
                    spacing: Theme.small
                    Label {
                        font.pointSize: Theme.smallFont
                        opacity: 0.75
                        text: qsTr("Sorted by %1:").arg(ctl.sortFieldNames[ctl.sortField])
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
                            label: ctl.sortField === 1 ? "" : qsTr(ctl.sortDirectionNames[ctl.sortField][desc ? 1 : 0])
                            iconSize: ctl.sortField === 1 ? Theme.iconNav : Theme.iconMedium
                            wide: true
                            tip: qsTr(ctl.sortDirectionNames[ctl.sortField][desc ? 1 : 0])
                            checked: ctl.sortDesc === desc
                            onClicked: ctl.sortDesc = desc
                        }
                    }
                    Label {
                        Layout.fillWidth: true
                        elide: Text.ElideRight
                        font.pointSize: Theme.smallFont
                        opacity: 0.6
                        text: qsTr("dragging is off")
                    }
                    TextButton {
                        quiet: true
                        text: qsTr("Your order")
                        font.pointSize: Theme.smallFont
                        onClicked: ctl.setSortField(0)
                    }
                }

                TagFilterBar {
                    visible: root.tagBarShown && !root.settingsOpen && !root.calendarOpen
                    Layout.fillWidth: true
                    Layout.leftMargin: Theme.large
                    Layout.rightMargin: Theme.large
                    Layout.bottomMargin: Theme.small
                    known: ctl.knownTags
                    selected: ctl.tagFilter
                    invert: ctl.tagInvert
                    accent: Theme.accent
                    textColor: Theme.text
                    pointSize: Theme.smallFont + 1
                    onToggled: tag => ctl.toggleTagFilter(tag)
                    onCleared: ctl.clearTagFilter()
                    onInvertToggled: on => ctl.tagInvert = on
                }

                Rectangle { Layout.fillWidth: true; implicitHeight: 1; color: Theme.border }

                StackLayout {
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    currentIndex: root.settingsOpen ? 1 : root.calendarOpen ? 2 : 0

                    NotesList { app: root }
                    SettingsPage { app: root }
                    CalendarPage { id: calendarPage; app: root }
                }
            }
        }

        // ---- A newer version is out (the shared update check, see Settings) ----
        // A copy that updates itself shows it once the download is ready (or failed), the others at once with a link.
        Rectangle { visible: updateBar.visible; Layout.fillWidth: true; implicitHeight: 1; color: Theme.border }
        RowLayout {
            id: updateBar
            readonly property bool canInstall: root.selfUpdate && updater.state === "ready"
            readonly property bool failed: root.selfUpdate && updater.state === "failed"
            visible: ctl.updateShown && (!root.selfUpdate || canInstall || failed)
            Layout.fillWidth: true
            Layout.leftMargin: Theme.large
            Layout.rightMargin: Theme.small
            spacing: Theme.small
            Label {
                Layout.fillWidth: true
                elide: Text.ElideRight
                color: updateBar.failed ? Theme.negative : Theme.accent
                text: !ctl.updateShown ? ""
                    : updateBar.canInstall ? qsTr("Version %1 is ready to install").arg(ctl.update.version)
                    : updateBar.failed ? qsTr("Version %1: %2").arg(ctl.update.version).arg(updater.error)
                    : qsTr("Version %1 is available").arg(ctl.update.version)
                ToolTip.visible: updateBar.failed && failedHover.hovered
                ToolTip.text: updater.error
                HoverHandler { id: failedHover }
            }
            TextButton {
                visible: updateBar.canInstall
                primary: true
                text: qsTr("Update")
                onClicked: root.startUpdate()
            }
            TextButton {
                visible: !updateBar.canInstall
                text: qsTr("Open")
                onClicked: Qt.openUrlExternally(ctl.update.url)
            }
            TextButton {
                quiet: true
                text: qsTr("Later")
                onClicked: ctl.dismissUpdate()
            }
        }

        // ---- Footer: account status and sync state ----
        Rectangle { Layout.fillWidth: true; implicitHeight: 1; color: Theme.border }

        RowLayout {
            Layout.fillWidth: true
            Layout.margins: Theme.small
            Layout.leftMargin: Theme.large
            spacing: Theme.small

            Rectangle {
                width: Theme.small * 2
                height: width
                radius: width / 2
                color: ctl.userEmail === "" ? Qt.alpha(Theme.text, 0.4)
                    : ctl.syncError !== "" ? Theme.negative
                    : ctl.keyPhase === "save" || ctl.keyPhase === "enter" ? Theme.neutral
                    : Theme.positive
            }
            Label {
                Layout.fillWidth: true
                elide: Text.ElideRight
                font.pointSize: Theme.smallFont
                opacity: 0.8
                text: ctl.userEmail !== "" ? (
                        ctl.syncError !== "" ? qsTr("Sync failed: %1").arg(ctl.syncError)
                        : ctl.keyPhase === "save" ? qsTr("Confirm your encryption key in Settings to start syncing")
                        : ctl.keyPhase === "enter" ? qsTr("Enter your encryption key in Settings to sync")
                        : ctl.syncing ? qsTr("Syncing…")
                        : qsTr("Signed in as %1").arg(ctl.userEmail))
                    : ctl.pending !== null ? qsTr("Waiting for email verification · local only")
                    : qsTr("Not signed in · local only")
                ToolTip.visible: footerHover.hovered && ctl.syncError !== ""
                ToolTip.text: ctl.syncError
                HoverHandler { id: footerHover }
            }

            // Sync state, also for the automatic syncs. A click syncs now and the button shows the result.
            ToolButton {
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
                // Synced blue, Syncing orange, Failed red
                readonly property color stateColor: busy ? Theme.neutral : ctl.syncError !== "" ? Theme.negative : Theme.highlight
                readonly property string stateText: busy ? qsTr("Syncing") : ctl.syncError !== "" ? qsTr("Failed") : qsTr("Synced")
                onClicked: ctl.keyPhase === "" ? ctl.startKeyFlow() : ctl.syncNow()
                Accessible.name: stateText
                background: Item {}

                contentItem: Row {
                    spacing: Theme.small
                    Image {
                        id: syncIcon
                        anchors.verticalCenter: parent.verticalCenter
                        width: Theme.iconMedium
                        height: width
                        source: Qt.resolvedUrl("../icons/sync-arrows.png")
                        sourceSize: Qt.size(width * 2, width * 2)
                        smooth: true
                        mipmap: true
                        RotationAnimator on rotation {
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
                    Label {
                        anchors.verticalCenter: parent.verticalCenter
                        text: syncButton.stateText
                        color: syncButton.stateColor
                        font.pointSize: Theme.smallFont
                    }
                }
                ToolTip.visible: hovered
                ToolTip.delay: 500
                ToolTip.text: ctl.syncError !== "" ? ctl.syncError : qsTr("Sync now")
            }
        }
    }

    // full-window pages on top of everything else, the last one is the topmost
    DetailPage { anchors.fill: parent; app: root; z: 8 }
    EditPage { anchors.fill: parent; app: root; z: 10 }
    ConfirmBox { anchors.fill: parent; app: root; z: 20 }

    // While an update installs the app is frozen: the program and its libraries are being replaced on disk, so
    // nothing new may be opened until the restart. A failed install unfreezes it again (the bar shows why).
    Rectangle {
        anchors.fill: parent
        z: 30
        visible: root.updateWaiting || updater.state === "installing" || updater.state === "done"
        color: Theme.bg
        MouseArea { anchors.fill: parent; hoverEnabled: true; acceptedButtons: Qt.AllButtons; onWheel: wheel => wheel.accepted = true }

        ColumnLayout {
            anchors.centerIn: parent
            width: parent.width - Theme.large * 4
            spacing: Theme.large

            BusyIndicator {
                Layout.alignment: Qt.AlignHCenter
                running: updater.state !== "done"
                visible: running
            }
            Label {
                Layout.fillWidth: true
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.Wrap
                font.pointSize: 12
                text: root.updateWaiting ? qsTr("Finishing the sync…")
                    : updater.state === "done" && updater.kind === "msi" ? qsTr("Version %1 is ready to install. The app closes, the Windows installer updates it and starts it again.").arg(updater.version)
                    : updater.state === "done" ? qsTr("Version %1 is installed.").arg(updater.version)
                    : qsTr("Installing version %1…").arg(updater.version)
            }
            Label {
                Layout.fillWidth: true
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.Wrap
                opacity: 0.7
                visible: updater.state === "installing" && updater.kind !== "appimage" && updater.kind !== "msi"
                text: qsTr("Your system asks for your password.")
            }
            TextButton {
                Layout.alignment: Qt.AlignHCenter
                visible: updater.state === "done"
                primary: true
                text: updater.kind === "msi" ? qsTr("Install and restart") : qsTr("Click to restart")
                onClicked: updater.restart()
            }
            Label {
                Layout.fillWidth: true
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.Wrap
                opacity: 0.7
                visible: updater.state === "done" && updater.packagedWidget
                text: qsTr("The Plasma widget was updated too. Plasma loads it at the next login, or now:")
            }
            TextButton {
                Layout.alignment: Qt.AlignHCenter
                visible: updater.state === "done" && updater.packagedWidget
                text: qsTr("Restart Plasma")
                onClicked: updater.restartPlasma()
            }
        }
    }
}
