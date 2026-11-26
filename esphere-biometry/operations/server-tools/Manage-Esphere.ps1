# Compatible Windows PowerShell 5.1. Run beside esphere-config.ps1.
[CmdletBinding()]
param(
    [ValidateSet('Start','Restart','Status','Monitor','Logs','LogWindows','Port8080')]
    [string]$Action = 'Status',
    [string]$Service = '',
    [string[]]$AllowedIisSites = @(),
    [int]$StartupTimeoutSeconds = 300,
    [switch]$UseGatewayHttps
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'esphere-config.ps1')
$targets = @($Services | Where-Object { !$Service -or $_.Name -eq $Service })
if (!$targets.Count) { throw "Service inconnu: $Service" }
New-Item -ItemType Directory -Path $EsphereLogs -Force | Out-Null

function Audit([string]$Message) {
    $line = '{0:o} {1}' -f (Get-Date), $Message
    Add-Content -LiteralPath (Join-Path $EsphereLogs 'operations.log') -Value $line
    Write-Host $line
}
function Listeners($s) {
    @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
        Where-Object LocalPort -eq $s.Port |
        Select-Object -ExpandProperty OwningProcess -Unique)
}
function OwnedProcesses($s) {
    $path = [IO.Path]::GetFullPath((Join-Path $EsphereHome $s.Jar))
    # Match the actual -jar argument, not an arbitrary substring or a stale PID.
    $pattern = '(?i)(?:^|\s)-jar\s+(?:"' + [regex]::Escape($path) +
        '"|' + [regex]::Escape($path) + ')(?=\s|$)'
    @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
        Where-Object { $_.CommandLine -match $pattern })
}
function RelativeListeners($s) {
    $owners = @(Listeners $s)
    $pattern = '(?i)(?:^|\s)-jar\s+"?\.\\+' + [regex]::Escape($s.Jar) + '"?(?=\s|$)'
    @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
        Where-Object { $_.ProcessId -in $owners -and $_.CommandLine -match $pattern })
}
function Health($s) {
    $scheme = 'http'
    if ($s.Name -eq 'Gateway' -and $UseGatewayHttps) { $scheme = 'https' }
    try {
        $h = Invoke-RestMethod -Uri "${scheme}://127.0.0.1:$($s.Port)/actuator/health" -TimeoutSec 3
        if ($h -is [byte[]]) { $h = [Text.Encoding]::UTF8.GetString($h) }
        if ($h -is [string]) { $h = $h | ConvertFrom-Json }
        if ($h.status) { return [string]$h.status }
        return 'UNKNOWN'
    } catch {
        if ($_.Exception.Response) {
            return "HTTP_$([int]$_.Exception.Response.StatusCode)"
        }
        return 'UNVERIFIED'
    }
}
function FreeGatewayPort {
    $gateway = $Services | Where-Object Name -eq 'Gateway'
    $owners = @(Listeners $gateway)
    if (!$owners.Count) { return }
    if (@($owners | Where-Object { $_ -ne 4 }).Count) {
        throw "8080 occupe par PID $($owners -join ','). Aucun processus inconnu ne sera termine."
    }
    Import-Module WebAdministration -ErrorAction Stop
    $sites = @(Get-Website | Where-Object {
        $_.State -eq 'Started' -and
        @($_.Bindings.Collection | Where-Object { $_.bindingInformation -match ':8080:' }).Count
    })
    if (!$sites.Count) { throw 'PID 4 sur 8080 sans site IIS identifie. Examiner netsh http show servicestate.' }
    $unauthorized = @($sites | Where-Object { $_.Name -notin $AllowedIisSites })
    if ($unauthorized.Count) {
        throw "Sites IIS a autoriser explicitement avec -AllowedIisSites: $($unauthorized.Name -join ', '). Aucun site arrete."
    }
    foreach ($site in $sites) {
        Stop-Website -Name $site.Name
        Audit "Site IIS arrete: $($site.Name). Retablissement: Start-Website -Name '$($site.Name)'"
    }
    Start-Sleep -Seconds 2
    if (@(Listeners $gateway).Count) { throw '8080 reste occupe. Aucun arret global IIS/HTTP effectue.' }
}
function StartOne($s) {
    $jar = Join-Path $EsphereHome $s.Jar
    $java = Join-Path $s.Java 'bin\java.exe'
    if (!(Test-Path -LiteralPath $jar)) { throw "JAR absent: $jar" }
    if (!(Test-Path -LiteralPath $java)) { throw "Java absent: $java" }
    $owned = @(OwnedProcesses $s)
    if ($owned.Count -gt 1) { throw "Plusieurs processus pour $($s.Name); intervention requise." }
    $listeners = @(Listeners $s)
    if ($owned.Count -and $listeners -contains $owned[0].ProcessId) {
        Audit "$($s.Name) deja en ecoute, sante=$(Health $s)"
        return
    }
    if ($owned.Count) { throw "$($s.Name) existe mais n'ecoute pas; verifier ses logs." }
    if ($listeners.Count) {
        if ($s.Name -eq 'Gateway') { FreeGatewayPort }
        else { throw "Port $($s.Port) occupe par $($listeners -join ',')" }
    }
    $windowsService = Get-Service -Name "Esphere-$($s.Name)" -ErrorAction SilentlyContinue
    if ($windowsService) {
        # Never create an unmanaged second JVM beside NSSM.
        Start-Service -Name $windowsService.Name
    } else {
        foreach ($suffix in @('log','err.log')) {
            $log = Join-Path $EsphereLogs "$($s.Name).$suffix"
            if (Test-Path -LiteralPath $log) {
                Move-Item -LiteralPath $log -Destination "$log.$(Get-Date -Format yyyyMMddHHmmssfff).bak"
            }
        }
        $argsText = "$JvmOpts -Dserver.port=$($s.Port)"
        if ($s.Name -eq 'Gateway' -and !$UseGatewayHttps) { $argsText += ' -Dserver.ssl.enabled=false' }
        $argsText += ' -jar "' + $jar + '" --spring.profiles.active=prod'
        $p = Start-Process -FilePath $java -ArgumentList $argsText -WorkingDirectory $EsphereHome `
            -RedirectStandardOutput (Join-Path $EsphereLogs "$($s.Name).log") `
            -RedirectStandardError (Join-Path $EsphereLogs "$($s.Name).err.log") `
            -WindowStyle Hidden -PassThru
        Audit "$($s.Name) lancement PID=$($p.Id)"
    }
    $deadline = (Get-Date).AddSeconds($StartupTimeoutSeconds)
    do {
        Start-Sleep -Seconds 2
        $owned = @(OwnedProcesses $s)
        if (!$owned.Count) { continue }
        $listeners = @(Listeners $s)
        if (($listeners -contains $owned[0].ProcessId) -and (Health $s) -eq 'UP') {
            Audit "$($s.Name) READY port=$($s.Port)"
            return
        }
    } while ((Get-Date) -lt $deadline)
    throw "$($s.Name): sante UP non confirmee dans le delai. Consulter stdout/stderr; aucun autre service ne sera lance."
}
function Rows {
    foreach ($s in $targets) {
        $owned = @(OwnedProcesses $s)
        $relative = @(RelativeListeners $s)
        $listeners = @(Listeners $s)
        $state = 'STOPPED'
        if ($owned.Count) { $state = 'STARTING' }
        if ($listeners.Count) {
            $state = 'PORT_CONFLICT'
            if (@($owned | Where-Object { $_.ProcessId -in $listeners }).Count) { $state = 'LISTENING' }
            elseif ($relative.Count) { $state = 'RELATIVE_PATH' }
        }
        $health = '-'
        if ($state -in @('LISTENING','RELATIVE_PATH')) { $health = Health $s }
        if (!$owned.Count -and $relative.Count) { $owned = $relative }
        $ram = 0
        foreach ($proc in $owned) { $ram += [double]$proc.WorkingSetSize / 1MB }
        [pscustomobject]@{
            Service=$s.Name; State=$state; Health=$health; Port=$s.Port
            PID=($owned.ProcessId -join ','); PortOwner=($listeners -join ',')
            RAM_MB=[math]::Round($ram)
        }
    }
}
function OpenLogs($s) {
    Start-Process powershell.exe -ArgumentList @('-NoProfile','-NoExit','-ExecutionPolicy','Bypass',
        '-File',"`"$PSCommandPath`"",'-Action','Logs','-Service',"`"$($s.Name)`"")
}
switch ($Action) {
    'Port8080' {
        Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
            Where-Object LocalPort -eq 8080 | Format-Table -AutoSize
        & netsh http show servicestate view=requestq
    }
    'Start' { foreach ($s in $targets) { StartOne $s } }
    'Restart' {
        foreach ($s in $targets) {
            $ws = Get-Service -Name "Esphere-$($s.Name)" -ErrorAction SilentlyContinue
            if ($ws) { Stop-Service -Name $ws.Name -ErrorAction Stop; $ws.WaitForStatus('Stopped',[TimeSpan]::FromSeconds(60)) }
            else {
                foreach ($proc in @(OwnedProcesses $s)) {
                    # Recheck immediately before stopping to reduce PID reuse risk.
                    if (@(OwnedProcesses $s).ProcessId -contains $proc.ProcessId) {
                        Stop-Process -Id $proc.ProcessId -ErrorAction Stop
                        Wait-Process -Id $proc.ProcessId -Timeout 30 -ErrorAction SilentlyContinue
                        Audit "$($s.Name) arrete PID=$($proc.ProcessId)"
                    }
                }
            }
            StartOne $s
        }
    }
    'Status' { Rows | Format-Table -AutoSize }
    'Monitor' {
        while ($true) {
            $snapshot = @(Rows)
            Clear-Host
            Write-Host "ESPHERE $(Get-Date -Format s) - Ctrl+C pour quitter"
            $snapshot | Format-Table -AutoSize
            $snapshot | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $EsphereLogs 'monitor-latest.json') -Encoding UTF8
            Start-Sleep -Seconds 10
        }
    }
    'LogWindows' { foreach ($s in $targets) { OpenLogs $s } }
    'Logs' {
        if (!$Service) { throw 'Preciser -Service.' }
        $Host.UI.RawUI.WindowTitle = "ESPHERE - $Service - logs"
        # Read both streams; reopening on every cycle handles files replaced at restart.
        $positions = @{}
        while ($true) {
            foreach ($suffix in @('log','err.log')) {
                $path = Join-Path $EsphereLogs "$Service.$suffix"
                if (!(Test-Path -LiteralPath $path)) { continue }
                $stream = [IO.File]::Open($path,'Open','Read','ReadWrite')
                try {
                    $key = (Get-Item -LiteralPath $path).CreationTimeUtc.Ticks
                    if (!$positions.ContainsKey($path) -or $positions[$path].Key -ne $key -or $stream.Length -lt $positions[$path].Offset) {
                        Get-Content -LiteralPath $path -Tail 40
                        $positions[$path] = @{Key=$key; Offset=$stream.Length}
                    } else {
                        [void]$stream.Seek($positions[$path].Offset,'Begin')
                        $reader = New-Object IO.StreamReader($stream)
                        $newText = $reader.ReadToEnd()
                        if ($newText) { Write-Host "[$suffix] $newText" }
                        $positions[$path].Offset = $stream.Position
                        $reader.Dispose()
                    }
                } finally { $stream.Dispose() }
            }
            Start-Sleep -Seconds 1
        }
    }
}
