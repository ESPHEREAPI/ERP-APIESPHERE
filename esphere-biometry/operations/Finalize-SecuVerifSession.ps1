$ErrorActionPreference = 'Stop'
$root = 'E:\zenithe\Biometrie\code_source_verification\samples\SecuVerif'
$backup = Join-Path $root ('session-finalize-backup-' + (Get-Date -Format yyyyMMddHHmmss))
New-Item -ItemType Directory -Path $backup | Out-Null
foreach ($name in @('Login.vb','Main.vb','VariablesGlobales.vb','Lang.vb')) {
    Copy-Item -LiteralPath (Join-Path $root $name) -Destination $backup
}
$encoding = New-Object System.Text.UTF8Encoding($true)
$path = Join-Path $root 'Login.vb'
$s = [IO.File]::ReadAllText($path)
$s = $s.Replace('        Dim opened As Boolean = False', "        Dim opened As Boolean = False`r`n        Dim mainWindow As Main = Nothing`r`n        Dim openingMain As Boolean = False")
$start = $s.IndexOf('            Main.Show()')
$end = $s.IndexOf('            SauvegarderCredentials', $start)
if ($start -lt 0 -or $end -lt 0) { throw 'Expected login block missing' }
$replacement = @'
            openingMain = True
            mainWindow = Main
            mainWindow.Show()
            If Not mainWindow.SessionReady Then
                Throw New InvalidOperationException("Main initialization failed")
            End If
'@
$s = $s.Substring(0,$start) + $replacement + "`r`n" + $s.Substring($end)
$s = $s.Replace('            Else' + "`r`n" + '                AfficherErreur(Lang.T("err_connection_failed"))', '            ElseIf TypeOf ex.Response Is HttpWebResponse AndAlso (DirectCast(ex.Response, HttpWebResponse).StatusCode = HttpStatusCode.Unauthorized OrElse DirectCast(ex.Response, HttpWebResponse).StatusCode = HttpStatusCode.Forbidden) Then' + "`r`n" + '                AfficherErreur(Lang.T("err_connection_failed"))' + "`r`n" + '            Else' + "`r`n" + '                AfficherErreur(Lang.T("err_server_unreachable"))')
$s = $s.Replace('            AfficherErreur(Lang.T("err_unknown"))', '            AfficherErreur(Lang.T(If(openingMain, "err_main_initialization", "err_unknown")))')
$s = $s.Replace('            If Not opened Then VariablesGlobales.ClearSession()', @'
            If Not opened Then
                VariablesGlobales.ClearSession()
                If mainWindow IsNot Nothing AndAlso Not mainWindow.IsDisposed Then
                    mainWindow.ReleaseSession()
                    mainWindow.Dispose()
                End If
            End If
'@)
$s = $s.Replace('        lblError.Visible = True' + "`r`n" + '        ResetUI()', '        lblError.Visible = True')
[IO.File]::WriteAllText($path,$s,$encoding)
$path = Join-Path $root 'VariablesGlobales.vb'
$s = [IO.File]::ReadAllText($path).Replace('Dim folder = IO.Path.Combine', 'Dim folder As String = IO.Path.Combine')
[IO.File]::WriteAllText($path,$s,$encoding)
$path = Join-Path $root 'Main.vb'
$s = [IO.File]::ReadAllText($path).Replace('Dim returnToLogin = endingSession','Dim returnToLogin As Boolean = endingSession')
$s = $s.Replace('                            Application.Exit()', '                            Throw New InvalidOperationException("Invalid reader configuration")')
[IO.File]::WriteAllText($path,$s,$encoding)
$path = Join-Path $root 'Lang.vb'
$s = [IO.File]::ReadAllText($path).Replace('        Add("footer",', '        Add("err_main_initialization", "Impossible d''ouvrir la fenêtre principale. Vérifiez le lecteur et sa configuration, puis réessayez.", "Unable to open the main window. Check the reader and its configuration, then try again.")' + "`r`n" + '        Add("footer",')
[IO.File]::WriteAllText($path,$s,$encoding)
Write-Output "Backup: $backup"
