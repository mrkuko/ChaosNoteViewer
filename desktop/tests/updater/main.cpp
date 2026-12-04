// Test driver for src/Updater.cpp: the same code the tray app uses to install updates, without the app around it.
// Used by .github/workflows/test-windows-update.yml, and by hand in Linux containers (see desktop/README.md).
//
//   updtest VERSION DIR   offers VERSION with the release files in DIR (as file:// URLs, DIR holds SHA256SUMS), installs
//                         it as soon as the download is checked and, for an MSI, restarts like "Install and restart".
//                         It reads install-kind next to itself, like the app. Exit 0 done, 1 failed, 3 nothing to do.
//   updtest               (started again by Updater::restart) writes updtest-restarted.txt into the temp folder.
#include <QCoreApplication>
#include <QDir>
#include <QFile>
#include <QStandardPaths>
#include <QSysInfo>
#include <QUrl>
#include <cstdio>

#include "Updater.h"

int main(int argc, char **argv)
{
    QCoreApplication app(argc, argv);
    if (argc < 3) {
        QFile mark(QStandardPaths::writableLocation(QStandardPaths::TempLocation) + QStringLiteral("/updtest-restarted.txt"));
        if (!mark.open(QIODevice::WriteOnly))
            return 1;
        mark.write(QCoreApplication::applicationFilePath().toUtf8());
        return 0;
    }
    const QString version = QString::fromLocal8Bit(argv[1]);
    const QDir dir(QString::fromLocal8Bit(argv[2]));

    Updater updater;
    std::printf("kind=%s asset=%s\n", qPrintable(updater.kind()),
                qPrintable(Updater::assetName(updater.kind(), version, QSysInfo::currentCpuArchitecture())));
    QVariantList assets;
    for (const QString &f : dir.entryList(QDir::Files))
        assets.append(QVariantMap{{QStringLiteral("name"), f},
                                  {QStringLiteral("url"), QUrl::fromLocalFile(dir.absoluteFilePath(f)).toString()}});
    QObject::connect(&updater, &Updater::stateChanged, &app, [&] {
        std::printf("state=%s %s\n", qPrintable(updater.state()), qPrintable(updater.error()));
        std::fflush(stdout);
        if (updater.state() == QLatin1String("ready"))
            updater.install();
        else if (updater.state() == QLatin1String("done") && updater.kind() == QLatin1String("msi"))
            updater.restart();
        else if (updater.state() == QLatin1String("done"))
            app.exit(0);
        else if (updater.state() == QLatin1String("failed"))
            app.exit(1);
    });
    updater.prepare(QVariantMap{{QStringLiteral("version"), version}, {QStringLiteral("assets"), assets}});
    if (updater.state().isEmpty())
        return 3;
    return app.exec();
}
