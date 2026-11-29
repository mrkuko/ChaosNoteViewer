#include "ClipboardImage.h"

#include <QBuffer>
#include <QClipboard>
#include <QGuiApplication>
#include <QImage>
#include <QMimeData>
#include <QPainter>

bool ClipboardImage::available() const
{
    const QMimeData *data = QGuiApplication::clipboard()->mimeData();
    return data && data->hasImage() && data->text().trimmed().isEmpty();
}

static QByteArray encode(const QImage &image, const char *format, int quality)
{
    QByteArray bytes;
    QBuffer buffer(&bytes);
    buffer.open(QIODevice::WriteOnly);
    image.save(&buffer, format, quality);
    return bytes;
}

QString ClipboardImage::dataUrl(int maxSide, int maxChars) const
{
    if (!available())
        return {};
    QImage image = qvariant_cast<QImage>(QGuiApplication::clipboard()->mimeData()->imageData());
    if (image.isNull())
        return {};

    // base64 makes 4 characters of every 3 bytes, the prefix is short
    const qsizetype budget = (qsizetype(maxChars) - 32) / 4 * 3;
    int side = qMin(maxSide, qMax(image.width(), image.height()));
    while (side >= 64) {
        const QImage scaled = qMax(image.width(), image.height()) > side
            ? image.scaled(side, side, Qt::KeepAspectRatio, Qt::SmoothTransformation)
            : image;
        // PNG keeps screenshots of text sharp; a photo is much smaller as JPEG (no transparency, so it gets a
        // white background)
        QByteArray bytes = encode(scaled, "PNG", -1);
        QString mime = QStringLiteral("image/png");
        if (bytes.size() > budget) {
            QImage flat(scaled.size(), QImage::Format_RGB32);
            flat.fill(Qt::white);
            {
                QPainter painter(&flat);
                painter.drawImage(0, 0, scaled);
            }
            for (int quality : {85, 70}) {
                bytes = encode(flat, "JPEG", quality);
                mime = QStringLiteral("image/jpeg");
                if (bytes.size() <= budget)
                    break;
            }
        }
        if (bytes.size() <= budget)
            return QStringLiteral("data:") + mime + QStringLiteral(";base64,") + QString::fromLatin1(bytes.toBase64());
        side = side * 3 / 4;
    }
    return {};
}
