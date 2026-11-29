#pragma once

#include <QObject>
#include <QString>
#include <QtQml/qqmlregistration.h>

// A picture on the clipboard (a screenshot, "Copy image" in a browser) as a data URL, so Ctrl+V in the note text
// can put it into the note as ![image](data:image/...;base64,...). QML can't read clipboard images on its own.
// The picture is shrunk until it fits a size budget: it travels inside the encrypted note, and a Firestore
// document holds at most 1 MiB.
class ClipboardImage : public QObject
{
    Q_OBJECT
    QML_ELEMENT
    QML_SINGLETON

public:
    explicit ClipboardImage(QObject *parent = nullptr) : QObject(parent) {}

    // true when the clipboard holds a picture and no text (text wins, e.g. a cell copied from a spreadsheet
    // comes with a picture of itself)
    Q_INVOKABLE bool available() const;

    // the picture as "data:image/png;base64,..." or "data:image/jpeg;base64,...", at most maxChars long;
    // an empty string when there is no picture or it can't be made small enough
    Q_INVOKABLE QString dataUrl(int maxSide, int maxChars) const;
};
