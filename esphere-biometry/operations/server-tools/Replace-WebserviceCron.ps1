# Run on the cloud server, under the account that normally runs Webservice Cron.
[CmdletBinding()]
param(
    [string]$EsphereHome = 'C:\esphere',
    [ValidateRange(1,65535)][int]$Port = 8181,
    [ValidateRange(30,3600)][int]$CopyTimeoutSeconds = 900,
    [switch]$Reprendre,
    [string]$JavaExe = "java.exe"
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$homeDir = (Resolve-Path -LiteralPath $EsphereHome).ProviderPath
$jar = Join-Path $homeDir 'esphere-webservice-cron.jar'

function Get-PortOwners {
    @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique)
}

function Get-ReadyJarHash {
    param([string]$Path)
    $stream = [IO.File]::Open($Path, 'Open', 'Read', 'Read')
    try {
        $zip = [System.IO.Compression.ZipFile]::OpenRead($Path)
        try {
            foreach ($entry in @('META-INF/MANIFEST.MF',
                    'BOOT-INF/classes/com/esphere/webservicecron/EsphereWebserviceCronApplication.class',
                    'BOOT-INF/classes/application-prod.yml')) {
                if ($null -eq $zip.GetEntry($entry)) { throw "JAR Webservice Cron incomplet : $entry" }
            }
        } finally { $zip.Dispose() }
        $stream.Position = 0
        $sha = [Security.Cryptography.SHA256]::Create()
        try { return ([BitConverter]::ToString($sha.ComputeHash($stream))).Replace('-', '') }
        finally { $sha.Dispose() }
    } finally { $stream.Dispose() }
}

if ($Reprendre) {
    $owners = @(Get-PortOwners)
    if ($owners.Count) { throw "Port $Port occupé par le(s) PID $($owners -join ', '). Aucun démarrage effectué." }
    $null = Get-ReadyJarHash $jar
    $javaPath = (Get-Command $JavaExe -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
    $javaArgs = '-jar "{0}" --spring.profiles.active=prod --server.port={1}' -f $jar, $Port
    $backup = 'les fichiers .jar.bak-* déjà présents dans ' + $homeDir
} else {
$owners = @(Get-PortOwners)
if ($owners.Count -eq 0) {
    throw "Port $Port libre. Copiez le nouveau JAR, puis lancez ce script avec -Reprendre."
}
if ($owners.Count -ne 1) { throw "Plusieurs PID sur le port ${Port} : $($owners -join ', '). Aucun arrêt effectué." }
$oldPid = $owners[0]
$old = Get-CimInstance Win32_Process -Filter "ProcessId=$oldPid"
if (!$old -or $old.Name -notmatch '^javaw?\.exe$' -or !$old.CommandLine -or !$old.ExecutablePath) {
    throw "Le processus du port $Port n'est pas un Java identifiable."
}
# Refuse a Windows service or service wrapper; it must be restarted via its own service manager.
$servicePids = @(Get-CimInstance Win32_Service -Filter "State='Running'" | Select-Object -ExpandProperty ProcessId)
$ancestor = $old
for ($i = 0; $ancestor -and $i -lt 12; $i++) {
    if ($servicePids -contains $ancestor.ProcessId) {
        throw "Instance gérée par un service Windows. Utilisez le gestionnaire de ce service."
    }
    $parent = Get-CimInstance Win32_Process -Filter "ProcessId=$($ancestor.ParentProcessId)"
    if (!$parent -or $parent.CreationDate -gt $ancestor.CreationDate) { break }
    $ancestor = $parent
}
$m = [regex]::Match($old.CommandLine, '^\s*(?:"[^"]+"|\S+)\s+(?<args>.+)$')
if (!$m.Success) { throw 'Commande Java illisible.' }
$javaArgs = $m.Groups['args'].Value
$argJar = [regex]::Match($javaArgs, '(?i)(?:^|\s)-jar\s+(?:"(?<path>[^"]+)"|(?<path>[^\s"]+))')
if (!$argJar.Success) { throw 'La commande ne lance pas un JAR.' }
$jarArg = $argJar.Groups['path'].Value
if ([IO.Path]::GetFileName($jarArg) -ine 'esphere-webservice-cron.jar' -or
        [IO.Path]::GetFullPath([IO.Path]::Combine($homeDir, $jarArg)) -ine $jar) {
    throw "Le JAR du processus n'est pas celui attendu : $jar"
}

$backup = "$jar.bak-$(Get-Date -Format 'yyyyMMdd-HHmmss-fff')"
$oldHash = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash
Copy-Item -LiteralPath $jar -Destination $backup
if ((Get-FileHash -LiteralPath $backup -Algorithm SHA256).Hash -ne $oldHash) {
    throw 'La copie de sauvegarde ne correspond pas au JAR en place.'
}

Write-Host "PID $oldPid sur le port $Port. Fichier à remplacer : $jar"
Write-Host "Sauvegarde : $backup"
$confirmation = Read-Host "Tapez OUI pour arrêter cette instance et attendre le nouveau JAR"
if (([string]$confirmation).Trim() -ine 'OUI') { Write-Host 'Opération annulée.'; return }
$current = Get-CimInstance Win32_Process -Filter "ProcessId=$oldPid"
if (!$current -or $current.CreationDate -ne $old.CreationDate -or @(Get-PortOwners) -notcontains $oldPid) {
    throw 'Le processus a changé depuis la vérification. Relancez le script.'
}
Write-Host "Arrêt du Webservice Cron (PID $oldPid)..."
$processus = Get-Process -Id $oldPid -ErrorAction Stop
try {
    # Conserver le handle du processus d'origine, même si Windows réutilise son PID.
    $null = $processus.Handle
    $verification = Get-CimInstance Win32_Process -Filter "ProcessId=$oldPid"
    if (!$verification -or $verification.CreationDate -ne $old.CreationDate) {
        throw "Le PID a changé avant la demande d’arrêt."
    }
    if (!$processus.HasExited) { $processus.Kill() }
    if (!$processus.WaitForExit(30000)) {
        throw "Java ne s’est pas terminé dans les 30 secondes."
    }
} catch {
    $portActuel = @(Get-PortOwners) -join ', '
    if (!$portActuel) { $portActuel = 'aucun' }
    throw "Arrêt non confirmé pour le PID ${oldPid} : $($_.Exception.Message) PID en écoute sur le port ${Port} : $portActuel. Ne remplacez pas le JAR. Sauvegarde : $backup"
} finally {
    $processus.Dispose()
}
if (@(Get-PortOwners).Count) { throw "Le PID $oldPid est arrêté, mais le port $Port est repris par le(s) PID $(@(Get-PortOwners) -join ', '). Vérifiez si un service ou une tâche relance automatiquement le cron. Ne remplacez pas le JAR pour le moment." }

Write-Host "Instance arrêtée. Copiez le nouveau fichier sous le nom : $jar"
$limite = [DateTime]::UtcNow.AddSeconds($CopyTimeoutSeconds)
$previousHash = $null
$ready = $false
do {
    $newHash = $null
    try { $newHash = Get-ReadyJarHash $jar } catch [System.IO.IOException] {}
    catch { if ($_.Exception.InnerException -isnot [System.IO.IOException]) { Write-Verbose $_.Exception.Message } }
    if ($newHash -and $newHash -ne $oldHash -and $newHash -eq $previousHash) { $ready = $true; break }
    $previousHash = $newHash
    Start-Sleep -Seconds 2
} while ([DateTime]::UtcNow -lt $limite)

if (!$ready) { throw "Aucun nouveau JAR complet reçu. Instance arrêtée ; sauvegarde : $backup" }
if (@(Get-PortOwners).Count) { throw "Le port $Port n'est plus libre. Aucun redémarrage effectué." }

$javaPath = $old.ExecutablePath
}
if (@(Get-PortOwners).Count) { throw "Port $Port occupé. Aucun démarrage effectué." }

$logs = Join-Path $homeDir 'logs'
New-Item -ItemType Directory -Path $logs -Force | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$stdout = Join-Path $logs "cron-$stamp.out.log"
$stderr = Join-Path $logs "cron-$stamp.err.log"
$new = Start-Process -FilePath $javaPath -ArgumentList $javaArgs -WorkingDirectory $homeDir `
    -RedirectStandardOutput $stdout -RedirectStandardError $stderr -WindowStyle Hidden -PassThru

Write-Host "Nouveau PID : $($new.Id). Vérification du démarrage..."
$limite = [DateTime]::UtcNow.AddSeconds(120)
do {
    $new.Refresh()
    if ($new.HasExited) { throw "Le nouveau processus s'est arrêté. Consultez $stdout et $stderr. Sauvegarde : $backup" }
    if (@(Get-PortOwners) -contains $new.Id) {
        try {
            $r = Invoke-RestMethod -Uri "http://127.0.0.1:${Port}/actuator/health" -TimeoutSec 3
            if ($r.status -eq 'UP') {
                Write-Host "Webservice Cron démarré. Port $Port, santé UP. Journal : $stdout"
                return
            }
        } catch { Write-Verbose $_.Exception.Message }
    }
    Start-Sleep -Seconds 2
} while ([DateTime]::UtcNow -lt $limite)
throw "Santé UP non confirmée. Consultez $stdout et $stderr. Sauvegarde : $backup"
