import QtQuick
import org.kde.kquickcontrolsaddons as KQuickAddons

// The widget's copy of the tray app's C++ ClipboardImage (src/ClipboardImage.cpp): a picture on the clipboard
// as a data URL for Ctrl+V in the note text. A widget can't bring C++, so the picture goes through Qt Quick:
// QImageItem draws the clipboard picture at the wanted size, grabToImage turns that into an image URL, a Canvas
// draws it and toDataURL() gives the PNG. Every step is asynchronous, so dataUrl() answers through a callback.
// The picture is shrunk until the data URL is at most maxChars long.
// The item takes no space and shows nothing, it only has to be in the window so the grab can render.
Item {
    id: clip

    width: 0
    height: 0
    clip: true

    property var _done: null
    property int _maxChars: 0
    property int _side: 0
    property var _grab: null      // keeps the grab result (and its URL) alive until the canvas has it
    property string _url: ""
    property bool _waiting: false   // a paint of the current try is still to be read

    KQuickAddons.Clipboard { id: clipboard }

    function _hasImage() {
        const formats = clipboard.formats
        for (let i = 0; i < formats.length; i++) {
            const f = String(formats[i])
            if (f.startsWith("image/") || f === "application/x-qt-image")
                return true
        }
        return false
    }

    // true when the clipboard holds a picture and no text (text wins, e.g. a cell copied from a spreadsheet
    // comes with a picture of itself)
    function available() {
        if (!_hasImage())
            return false
        const text = clipboard.contentFormat("text/plain")
        return !text || String(text).trim() === ""
    }

    // done(dataUrl): "data:image/png;base64,...", or "" when there is no picture or it can't be made small enough
    function dataUrl(maxSide, maxChars, done) {
        if (_done !== null || !available()) {
            done("")
            return
        }
        // any "image/..." format gives the clipboard's picture as a QImage, whatever its own format is
        picture.image = clipboard.contentFormat("image/png")
        if (picture.null || picture.nativeWidth <= 0 || picture.nativeHeight <= 0) {
            done("")
            return
        }
        _done = done
        _maxChars = maxChars
        _side = Math.min(maxSide, Math.max(picture.nativeWidth, picture.nativeHeight))
        _step()
    }

    function _finish(url) {
        const done = _done
        _done = null
        _grab = null
        _waiting = false
        _url = ""
        picture.image = undefined
        done(url)
    }

    // one try at the current size
    function _step() {
        if (_side < 64) {
            _finish("")
            return
        }
        const scale = Math.min(1, _side / Math.max(picture.nativeWidth, picture.nativeHeight))
        const w = Math.max(1, Math.round(picture.nativeWidth * scale))
        const h = Math.max(1, Math.round(picture.nativeHeight * scale))
        picture.width = w
        picture.height = h
        canvas.width = w
        canvas.height = h
        const ok = picture.grabToImage(result => {
            if (_url !== "")
                canvas.unloadImage(_url)
            _grab = result
            _url = String(result.url)
            _waiting = true
            canvas.loadImage(_url)
            if (canvas.isImageLoaded(_url))
                canvas.requestPaint()
        }, Qt.size(w, h))
        if (!ok)
            _finish("")
    }

    function _read() {
        if (_done === null)
            return
        const url = canvas.toDataURL("image/png")
        if (url.length <= _maxChars && url.startsWith("data:image/png")) {
            _finish(url)
        } else {
            _side = Math.floor(_side * 3 / 4)
            _step()
        }
    }

    KQuickAddons.QImageItem {
        id: picture
        smooth: true
        fillMode: KQuickAddons.QImageItem.Stretch
    }

    Canvas {
        id: canvas
        // painted in the GUI thread, so toDataURL() after the paint sees it
        renderStrategy: Canvas.Immediate
        renderTarget: Canvas.Image

        onImageLoaded: if (clip._url !== "" && isImageLoaded(clip._url)) requestPaint()
        onPaint: {
            if (clip._url === "" || !isImageLoaded(clip._url))
                return
            const ctx = getContext("2d")
            ctx.clearRect(0, 0, width, height)
            ctx.drawImage(clip._url, 0, 0, width, height)
        }
        // read once per try, outside of the paint (toDataURL() inside it paints again)
        onPainted: if (clip._waiting) {
            clip._waiting = false
            Qt.callLater(clip._read)
        }
    }
}
