#include "Updater.h"

#include <QCoreApplication>
#include <QDir>
#include <QFileInfo>
#include <QNetworkAccessManager>
#include <QNetworkReply>
#include <QNetworkRequest>
#include <QProcess>
#include <QRegularExpression>
#include <QStandardPaths>
#include <QSysInfo>

#include <cstdio>

namespace {

const QString kWidgetDir = QStringLiteral("/usr/share/plasma/plasmoids/org.kde.plasma.chaosnoteviewer");

// The program that asks for the password and runs the package tool as root. CHAOS_UPDATER_ELEVATE overrides it
// (an empty value runs the tool directly), only for the tests in containers where there is no polkit.
QString elevateProgram()
{
    if (qEnvironmentVariableIsSet("CHAOS_UPDATER_ELEVATE"))
        return qEnvironmentVariable("CHAOS_UPDATER_ELEVATE");
    return QStringLiteral("pkexec");
}

bool hasProgram(const QString &name)
{
    return !QStandardPaths::findExecutable(name).isEmpty();
}

// the SHA-256 of `file` in a SHA256SUMS text, the same rule as core/updates (checksumOf)
QString checksumOf(const QByteArray &sums, const QString &file)
{
    static const QRegularExpression line(QStringLiteral("^([0-9A-Fa-f]{64}) [ *](.+?)\\r?$"));
    for (const QByteArray &raw : sums.split('\n')) {
        const auto m = line.match(QString::fromUtf8(raw));
        if (m.hasMatch() && m.captured(2) == file)
            return m.captured(1).toLower();
    }
    return {};
}

} // namespace

Updater::Updater(QObject *parent) : QObject(parent)
{
    m_program = QCoreApplication::applicationFilePath();
    m_appImage = qEnvironmentVariable("APPIMAGE");
    QFile marker(QCoreApplication::applicationDirPath() + QStringLiteral("/install-kind"));
    m_kind = kindOf(marker.open(QIODevice::ReadOnly) ? QString::fromUtf8(marker.readAll()) : QString(), m_appImage);
}

QString Updater::kindOf(const QString &marker, const QString &appImage)
{
#ifdef Q_OS_LINUX
    const QString kind = marker.trimmed();
    if (kind == QLatin1String("appimage"))
        return !appImage.isEmpty() && QFileInfo(appImage).isFile() ? kind : QString();
    const QString elevate = elevateProgram();
    if (!elevate.isEmpty() && !hasProgram(elevate))
        return {};
    if ((kind == QLatin1String("deb") && hasProgram(QStringLiteral("apt-get")))
        || (kind == QLatin1String("rpm") && hasProgram(QStringLiteral("dnf")))
        || (kind == QLatin1String("arch") && hasProgram(QStringLiteral("pacman"))))
        return kind;
#elif defined(Q_OS_WIN)
    Q_UNUSED(appImage)
    if (marker.trimmed() == QLatin1String("msi") && hasProgram(QStringLiteral("msiexec")))
        return QStringLiteral("msi");
#else
    Q_UNUSED(marker)
    Q_UNUSED(appImage)
#endif
    return {};
}

QString Updater::assetName(const QString &kind, const QString &version, const QString &cpu)
{
    const bool arm = cpu == QLatin1String("arm64") || cpu == QLatin1String("aarch64");
    if (!arm && cpu != QLatin1String("x86_64"))
        return {};
    if (kind == QLatin1String("deb"))
        return QStringLiteral("chaosnoteviewer_%1_%2.deb").arg(version, arm ? "arm64" : "amd64");
    if (kind == QLatin1String("rpm"))
        return QStringLiteral("chaosnoteviewer-%1-1.%2.rpm").arg(version, arm ? "aarch64" : "x86_64");
    if (kind == QLatin1String("arch"))
        return QStringLiteral("chaosnoteviewer-%1-1-%2.pkg.tar.zst").arg(version, arm ? "aarch64" : "x86_64");
    if (kind == QLatin1String("appimage"))
        return QStringLiteral("ChaosNoteViewer-%1-linux-%2.AppImage").arg(version, arm ? "aarch64" : "x86_64");
    if (kind == QLatin1String("msi") && !arm)
        return QStringLiteral("ChaosNoteViewer-%1-windows-x64.msi").arg(version);
    return {};
}

bool Updater::packagedWidget() const
{
    return m_kind != QLatin1String("appimage") && !m_kind.isEmpty() && QFileInfo::exists(kWidgetDir);
}

void Updater::setState(const QString &state, const QString &error)
{
    m_state = state;
    m_error = error;
    emit stateChanged();
}

QString Updater::downloadDir() const
{
    return QStandardPaths::writableLocation(QStandardPaths::CacheLocation) + QStringLiteral("/updates");
}

QString Updater::filePath() const
{
    return downloadDir() + QLatin1Char('/') + m_asset;
}

void Updater::prepare(const QVariantMap &update)
{
    if (m_kind.isEmpty() || m_state == QLatin1String("installing") || m_state == QLatin1String("done"))
        return;
    const QString version = update.value(QStringLiteral("version")).toString();
    const QString asset = assetName(m_kind, version, QSysInfo::currentCpuArchitecture());
    if (asset.isEmpty() || (asset == m_asset && (m_state == QLatin1String("downloading") || m_state == QLatin1String("ready"))))
        return;

    QString fileUrl, sumsUrl;
    for (const QVariant &a : update.value(QStringLiteral("assets")).toList()) {
        const QVariantMap m = a.toMap();
        const QString name = m.value(QStringLiteral("name")).toString();
        if (name == asset)
            fileUrl = m.value(QStringLiteral("url")).toString();
        else if (name == QLatin1String("SHA256SUMS"))
            sumsUrl = m.value(QStringLiteral("url")).toString();
    }
    if (m_reply)
        m_reply->abort();
    m_version = version;
    m_asset = asset;
    m_expected.clear();
    if (fileUrl.isEmpty() || sumsUrl.isEmpty()) {
        setState(QStringLiteral("failed"), tr("The release has no %1.").arg(fileUrl.isEmpty() ? asset : QStringLiteral("SHA256SUMS")));
        return;
    }
    // only this download is kept, older ones go
    QDir dir(downloadDir());
    dir.mkpath(QStringLiteral("."));
    for (const QString &old : dir.entryList(QDir::Files))
        if (old != asset)
            dir.remove(old);
    setState(QStringLiteral("downloading"));
    fetchSums(sumsUrl, fileUrl);
}

void Updater::fetchSums(const QString &sumsUrl, const QString &fileUrl)
{
    if (!m_net) {
        m_net = new QNetworkAccessManager(this);
        m_net->setTransferTimeout(60000);
    }
    QNetworkReply *reply = m_net->get(QNetworkRequest(QUrl(sumsUrl)));
    m_reply = reply;
    connect(reply, &QNetworkReply::finished, this, [this, reply, fileUrl] {
        reply->deleteLater();
        if (m_reply != reply)
            return;
        m_reply = nullptr;
        if (reply->error() != QNetworkReply::NoError) {
            setState(QStringLiteral("failed"), tr("Could not download the update."));
            return;
        }
        m_expected = checksumOf(reply->readAll(), m_asset);
        if (m_expected.isEmpty()) {
            setState(QStringLiteral("failed"), tr("SHA256SUMS of the release does not list %1.").arg(m_asset));
            return;
        }
        // downloaded on an earlier run already
        QFile done(filePath());
        if (done.open(QIODevice::ReadOnly)) {
            QCryptographicHash hash(QCryptographicHash::Sha256);
            hash.addData(&done);
            if (QString::fromLatin1(hash.result().toHex()) == m_expected) {
                setState(QStringLiteral("ready"));
                return;
            }
        }
        fetchFile(fileUrl);
    });
}

void Updater::fetchFile(const QString &fileUrl)
{
    m_part.setFileName(filePath() + QStringLiteral(".part"));
    if (!m_part.open(QIODevice::WriteOnly | QIODevice::Truncate)) {
        setState(QStringLiteral("failed"), tr("Could not write %1.").arg(m_part.fileName()));
        return;
    }
    m_hash.reset();
    QNetworkReply *reply = m_net->get(QNetworkRequest(QUrl(fileUrl)));
    m_reply = reply;
    connect(reply, &QNetworkReply::readyRead, this, [this, reply] {
        if (m_reply != reply)
            return;
        const QByteArray chunk = reply->readAll();
        m_hash.addData(chunk);
        m_part.write(chunk);
    });
    connect(reply, &QNetworkReply::finished, this, [this, reply] {
        reply->deleteLater();
        if (m_reply != reply)
            return;
        m_reply = nullptr;
        const QByteArray rest = reply->readAll();
        m_hash.addData(rest);
        m_part.write(rest);
        m_part.close();
        if (reply->error() != QNetworkReply::NoError) {
            m_part.remove();
            setState(QStringLiteral("failed"), tr("Could not download the update."));
            return;
        }
        finishFile();
    });
}

void Updater::finishFile()
{
    if (QString::fromLatin1(m_hash.result().toHex()) != m_expected) {
        m_part.remove();
        setState(QStringLiteral("failed"), tr("The download is damaged (its checksum is wrong), nothing was installed."));
        return;
    }
    QFile::remove(filePath());
    if (!m_part.rename(filePath())) {
        setState(QStringLiteral("failed"), tr("Could not write %1.").arg(filePath()));
        return;
    }
    setState(QStringLiteral("ready"));
}

void Updater::install()
{
    if (m_state != QLatin1String("ready"))
        return;
    // Windows does not let a running program's files be replaced: the installer runs at the restart, see restart()
    if (m_kind == QLatin1String("msi")) {
        setState(QStringLiteral("done"));
        return;
    }
    setState(QStringLiteral("installing"));

    if (m_kind == QLatin1String("appimage")) {
        // a new file next to the AppImage, then renamed over it: the running copy keeps its open file, the next
        // start finds the new one, and an interrupted update never leaves half a file behind
        const QString next = QFileInfo(m_appImage).absolutePath() + QStringLiteral("/.ChaosNoteViewer-update.AppImage");
        QFile::remove(next);
        if (!QFile::copy(filePath(), next)) {
            setState(QStringLiteral("failed"), tr("Could not write next to %1. Download the new version by hand.").arg(m_appImage));
            return;
        }
        QFile::setPermissions(next, QFileInfo(m_appImage).permissions() | QFileDevice::ExeOwner | QFileDevice::ExeUser);
        if (std::rename(QFile::encodeName(next).constData(), QFile::encodeName(m_appImage).constData()) != 0) {
            QFile::remove(next);
            setState(QStringLiteral("failed"), tr("Could not replace %1. Download the new version by hand.").arg(m_appImage));
            return;
        }
        QFile::remove(filePath());
        setState(QStringLiteral("done"));
        return;
    }

    QStringList command;
    if (m_kind == QLatin1String("deb"))
        command = {QStringLiteral("apt-get"), QStringLiteral("install"), QStringLiteral("-y"), filePath()};
    else if (m_kind == QLatin1String("rpm"))
        command = {QStringLiteral("dnf"), QStringLiteral("install"), QStringLiteral("-y"), filePath()};
    else if (m_kind == QLatin1String("arch"))
        command = {QStringLiteral("pacman"), QStringLiteral("-U"), QStringLiteral("--noconfirm"), filePath()};
    else
        return;
    const QString elevate = elevateProgram();
    QString program = elevate;
    if (elevate.isEmpty())
        program = command.takeFirst();

    m_process = new QProcess(this);
    m_process->setProcessChannelMode(QProcess::MergedChannels);
    // nothing to read: a tool that waits for an answer on its input (dnf does, even with -y) would never finish
    m_process->setStandardInputFile(QProcess::nullDevice());
    // the package tool must not load this app's bundled libraries (an AppImage-style LD_LIBRARY_PATH)
    QProcessEnvironment env = QProcessEnvironment::systemEnvironment();
    env.remove(QStringLiteral("LD_LIBRARY_PATH"));
    m_process->setProcessEnvironment(env);
    connect(m_process, &QProcess::finished, this, [this](int exitCode, QProcess::ExitStatus status) {
        installed(status == QProcess::NormalExit ? exitCode : -1);
    });
    connect(m_process, &QProcess::errorOccurred, this, [this](QProcess::ProcessError e) {
        if (e == QProcess::FailedToStart)
            installed(-2);
    });
    m_process->start(program, command);
}

void Updater::installed(int exitCode)
{
    const QString output = QString::fromLocal8Bit(m_process->readAll()).trimmed();
    m_process->deleteLater();
    m_process = nullptr;
    if (exitCode == 0) {
        QFile::remove(filePath());
        setState(QStringLiteral("done"));
        return;
    }
    // pkexec: 126 = the password dialog was dismissed (the update stays ready), 127 = not allowed
    const bool viaPkexec = !elevateProgram().isEmpty();
    if (viaPkexec && exitCode == 126) {
        setState(QStringLiteral("ready"));
        return;
    }
    const QString last = output.section(QLatin1Char('\n'), -1);
    setState(QStringLiteral("failed"),
             exitCode == -2 ? tr("Could not start %1.").arg(elevateProgram())
             : viaPkexec && exitCode == 127 ? tr("The system did not allow the installation.")
             : tr("The installation failed: %1").arg(last));
}

QString Updater::msiRestartScript(const QString &msi, const QString &program, qint64 pid, const QString &log)
{
    // single-quoted PowerShell strings: a ' is written twice. Windows paths can't contain ", so they are safe inside
    // the msiexec command line in double quotes.
    const auto quoted = [](QString text) { return QLatin1Char('\'') + text.replace(QLatin1Char('\''), QStringLiteral("''")) + QLatin1Char('\''); };
    const QString args = QStringLiteral("/i \"%1\" /passive /norestart /l*v \"%2\"").arg(msi, log);
    return QStringLiteral(
               "Wait-Process -Id %1 -Timeout 60 -ErrorAction SilentlyContinue\n"
               "$p = Start-Process -FilePath 'msiexec.exe' -ArgumentList %2 -Wait -PassThru\n"
               "Remove-Item -LiteralPath %3 -ErrorAction SilentlyContinue\n"
               "Start-Process -FilePath %4\n"
               "exit $p.ExitCode\n")
        .arg(QString::number(pid), quoted(args), quoted(msi), quoted(program));
}

void Updater::restart()
{
    if (m_kind == QLatin1String("msi")) {
        // a hidden PowerShell waits until this app has quit, runs the installer (progress bar only, no questions, no
        // administrator rights: the MSI is per user), deletes the download and starts the app again
        const QString script = msiRestartScript(QDir::toNativeSeparators(filePath()), QDir::toNativeSeparators(m_program),
                                                QCoreApplication::applicationPid(),
                                                QDir::toNativeSeparators(downloadDir() + QStringLiteral("/msiexec.log")));
        const QByteArray utf16(reinterpret_cast<const char *>(script.utf16()), script.size() * 2);
        if (QProcess::startDetached(QStringLiteral("powershell.exe"),
                                    {QStringLiteral("-NoProfile"), QStringLiteral("-NonInteractive"),
                                     QStringLiteral("-ExecutionPolicy"), QStringLiteral("Bypass"),
                                     QStringLiteral("-WindowStyle"), QStringLiteral("Hidden"),
                                     QStringLiteral("-EncodedCommand"), QString::fromLatin1(utf16.toBase64())}))
            QCoreApplication::quit();
        else
            setState(QStringLiteral("failed"), tr("Could not start the installer."));
        return;
    }
    const QString program = m_kind == QLatin1String("appimage") ? m_appImage : m_program;
    if (QProcess::startDetached(program, {}))
        QCoreApplication::quit();
    else
        setState(QStringLiteral("failed"), tr("Could not start %1, start it by hand.").arg(program));
}

void Updater::restartPlasma()
{
    QProcess::startDetached(QStringLiteral("systemctl"),
                            {QStringLiteral("--user"), QStringLiteral("restart"), QStringLiteral("plasma-plasmashell.service")});
}
