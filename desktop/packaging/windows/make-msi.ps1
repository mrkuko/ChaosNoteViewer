<#
.SYNOPSIS
  Builds the Windows installer ChaosNoteViewer-VERSION-windows-x64.msi from the folder windeployqt made.

.DESCRIPTION
  Writes Files.wxs (one component per file of AppDir, in the same folders) next to the output and builds it together
  with chaosnoteviewer.wxs. Needs WiX 5 (dotnet tool install --global wix --version 5.0.2).
  VERSION must be X.Y.Z (numbers only, as Windows Installer wants).

.EXAMPLE
  pwsh desktop\packaging\windows\make-msi.ps1 -Version 0.3.0 -AppDir dist-app -OutDir dist
#>
param(
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$AppDir,
    [string]$OutDir = 'dist'
)
$ErrorActionPreference = 'Stop'

if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw "Version must look like 1.2.3, not $Version" }
$AppDir = (Resolve-Path $AppDir).Path
if (-not (Test-Path (Join-Path $AppDir 'chaosnoteviewer.exe'))) { throw "$AppDir has no chaosnoteviewer.exe" }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$OutDir = (Resolve-Path $OutDir).Path
$here = $PSScriptRoot

# Files.wxs: the folder tree of AppDir under INSTALLFOLDER, one component per file (ids d1.., c1.., f1..)
$script:n = 0
$components = [System.Collections.Generic.List[string]]::new()
function Write-Folder([string]$dir, [System.Text.StringBuilder]$sb, [string]$indent) {
    foreach ($f in Get-ChildItem -LiteralPath $dir -File | Sort-Object Name) {
        $script:n++
        $components.Add("c$script:n")
        $src = [System.Security.SecurityElement]::Escape($f.FullName)
        [void]$sb.AppendLine("$indent<Component Id=`"c$script:n`"><File Id=`"f$script:n`" Source=`"$src`" KeyPath=`"yes`" /></Component>")
    }
    foreach ($d in Get-ChildItem -LiteralPath $dir -Directory | Sort-Object Name) {
        $script:n++
        $name = [System.Security.SecurityElement]::Escape($d.Name)
        [void]$sb.AppendLine("$indent<Directory Id=`"d$script:n`" Name=`"$name`">")
        Write-Folder $d.FullName $sb "$indent  "
        [void]$sb.AppendLine("$indent</Directory>")
    }
}
$tree = [System.Text.StringBuilder]::new()
Write-Folder $AppDir $tree '      '
# install-kind next to the program tells the app's updater (src/Updater.cpp) that this copy came from the MSI. It is
# not in AppDir: the portable zip made from the same folder has none.
$marker = Join-Path $OutDir 'install-kind'
[IO.File]::WriteAllText($marker, "msi`n")
$script:n++
$components.Add("c$script:n")
$markerSrc = [System.Security.SecurityElement]::Escape($marker)
[void]$tree.AppendLine("      <Component Id=`"c$script:n`"><File Id=`"f$script:n`" Source=`"$markerSrc`" Name=`"install-kind`" KeyPath=`"yes`" /></Component>")
$refs = ($components | ForEach-Object { "      <ComponentRef Id=`"$_`" />" }) -join "`n"
$files = Join-Path $OutDir 'Files.wxs'
@"
<Wix xmlns="http://wixtoolset.org/schemas/v4/wxs">
  <Fragment>
    <DirectoryRef Id="INSTALLFOLDER">
$($tree.ToString().TrimEnd())
    </DirectoryRef>
    <ComponentGroup Id="AppFiles">
$refs
    </ComponentGroup>
  </Fragment>
</Wix>
"@ | Set-Content -Encoding utf8 $files

$msi = Join-Path $OutDir "ChaosNoteViewer-$Version-windows-x64.msi"
$icon = (Resolve-Path ([IO.Path]::Combine($here, '..', '..', 'assets', 'chaosnoteviewer.ico'))).Path
$wix = Get-Command wix -ErrorAction SilentlyContinue
$wix = if ($wix) { $wix.Source } else { [IO.Path]::Combine($HOME, '.dotnet', 'tools', 'wix') }
& $wix build -arch x64 -d "Version=$Version" -d "Icon=$icon" (Join-Path $here 'chaosnoteviewer.wxs') $files -o $msi
if ($LASTEXITCODE -ne 0) { throw 'wix build failed' }
Remove-Item $files, $marker
Remove-Item -ErrorAction SilentlyContinue ([IO.Path]::ChangeExtension($msi, '.wixpdb'))
Write-Host $msi
