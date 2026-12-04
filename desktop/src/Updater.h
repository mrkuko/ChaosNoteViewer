#pragma once

#include <QCryptographicHash>
#include <QFile>
#include <QObject>
#include <QString>
#include <QVariantMap>
#include <QtQml/qqmlregistration.h>

class QNetworkAccessManager;
class QNetworkReply;
class QProcess;

// Installs a newer release the same way this copy of the app was installed (core/updates/README.md). How it was
// installed is written at packaging time into the file install-kind next to the program (packaging/build-packages.sh,
// the AppImage step of the release workflow):
//   deb, rpm, arch   a Linux package: the new package of the same kind, installed with the system's package tool
//                    through pkexec (the system asks for the password)
//   appimage         the AppImage replaces itself (same path, the file is swapped in one step)
//   msi              Windows installer: Windows can't replace the running program, so "done" comes at once and
//                    restart() quits, runs the new MSI and starts the app again (packaging/windows/make-msi.ps1)
//   no file          portable tar.gz or zip, built from source: no install, the app only links to the release
// The shared update check (AppController.update) decides WHAT to offer, this class only fetches and installs it.
// prepare() downloads the file in the background and checks it against the release's SHA256SUMS. Only then the
// state becomes "ready" and the app offers "Update". install() runs the package tool, restart() starts the new
// version and quits this one.
class Updater : public QObject
{
    Q_OBJECT
    QML_ELEMENT

    Q_PROPERTY(QString kind READ kind CONSTANT)
    Q_PROPERTY(QString state READ state NOTIFY stateChanged)
    Q_PROPERTY(QString error READ error NOTIFY stateChanged)
    Q_PROPERTY(QString version READ version NOTIFY stateChanged)
    Q_PROPERTY(bool packagedWidget READ packagedWidget CONSTANT)

public:
    explicit Updater(QObject *parent = nullptr);

    // The kind this copy can update itself as: "deb", "rpm", "arch", "appimage", "msi" or "". marker is the content of
    // install-kind ("" without the file), appImage is $APPIMAGE (set by the AppImage runtime). A kind whose tools are
    // missing on this system (pkexec, apt-get, dnf, pacman) gives "".
    static QString kindOf(const QString &marker, const QString &appImage);
    // the release file for a kind, version ("0.3.0") and CPU (QSysInfo::currentCpuArchitecture()), "" when none
    static QString assetName(const QString &kind, const QString &version, const QString &cpu);
    // the PowerShell script restart() runs for an MSI: wait for process pid to end, install msi, start program
    static QString msiRestartScript(const QString &msi, const QString &program, qint64 pid, const QString &log);

    QString kind() const { return m_kind; }
    // "" nothing to do, "downloading", "ready" (downloaded and checked), "installing", "done" (restart to use it,
    // for an MSI: restart to install it), "failed" (error says why)
    QString state() const { return m_state; }
    QString error() const { return m_error; }
    QString version() const { return m_version; }
    // the Plasma widget came with the package (it needs a Plasma restart to load the new version)
    bool packagedWidget() const;

    // update = AppController.update: { tag, version, url, assets: [{ name, url }] }. Starts the download, or does
    // nothing when this kind of installation can't update itself or that version is already prepared.
    Q_INVOKABLE void prepare(const QVariantMap &update);
    Q_INVOKABLE void install();
    Q_INVOKABLE void restart();
    Q_INVOKABLE void restartPlasma();

signals:
    void stateChanged();

private:
    void setState(const QString &state, const QString &error = QString());
    void fetchSums(const QString &sumsUrl, const QString &fileUrl);
    void fetchFile(const QString &fileUrl);
    void finishFile();
    void installed(int exitCode);
    QString downloadDir() const;
    QString filePath() const;

    QString m_kind;
    QString m_program;      // the running program, kept from the start (it is replaced on disk by the update)
    QString m_appImage;
    QString m_state;
    QString m_error;
    QString m_version;
    QString m_asset;        // file name of the release asset
    QString m_expected;     // its SHA-256 from SHA256SUMS
    QNetworkAccessManager *m_net = nullptr;
    QNetworkReply *m_reply = nullptr;
    QFile m_part;
    QCryptographicHash m_hash{QCryptographicHash::Sha256};
    QProcess *m_process = nullptr;
};
