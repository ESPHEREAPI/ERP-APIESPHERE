$ErrorActionPreference = 'Stop'
$root = 'E:\zenithe\Biometrie\code_source_verification\samples\SecuVerif'
$backup = Join-Path $root ('session-backup-' + (Get-Date -Format yyyyMMddHHmmss))
New-Item -ItemType Directory -Path $backup | Out-Null
function ReadSource($name) { [IO.File]::ReadAllText((Join-Path $root $name)) }
function SaveSource($name,$text) {
    Copy-Item -LiteralPath (Join-Path $root $name) -Destination (Join-Path $backup $name)
    [IO.File]::WriteAllText((Join-Path $root $name),$text,[Text.UTF8Encoding]::new($true))
}
$login=ReadSource 'Login.vb'
$start=$login.IndexOf('    Private Sub TenterConnexion(')
$end=$login.IndexOf('    End Sub',$start)+('    End Sub').Length
if($start -lt 0){throw 'Login method not found'}
$method=@'
    Private Async Sub TenterConnexion(ByVal loginVal As String, ByVal passVal As String)
        If isConnecting Then Return
        If String.IsNullOrWhiteSpace(loginVal) OrElse String.IsNullOrWhiteSpace(passVal) Then
            AfficherErreur(Lang.T("err_fields_required"))
            Return
        End If
        isConnecting = True
        VariablesGlobales.ClearSession()
        btnConnect.Enabled = False
        btnCancel.Enabled = False
        loginBox.Enabled = False
        passeBox.Enabled = False
        cboLangue.Enabled = False
        lblError.Visible = False
        btnConnect.Text = Lang.T("login_connecting")
        progressBar.Visible = True
        Dim opened As Boolean = False
        Try
            Dim urlLogin As String = serveur.TrimEnd("/"c) & "/auth/login"
            Dim jsonBody As String = JsonConvert.SerializeObject(New With {.login = loginVal, .password = passVal})
            Dim responseStr As String = Await System.Threading.Tasks.Task.Run(Function() HttpHelper.PostJson(urlLogin, jsonBody))
            Dim data As JObject = JObject.Parse(responseStr)
            Dim token As String = CStr(data("token"))
            If String.IsNullOrWhiteSpace(token) Then
                AfficherErreur(Lang.T("err_connection_failed"))
                Return
            End If
            VariablesGlobales.jwtToken = token
            VariablesGlobales.logintxt = loginVal
            Main.Show()
            If Not Main.SessionReady Then
                Main.ReleaseSession()
                Main.Dispose()
                Throw New InvalidOperationException("Main initialization failed")
            End If
            SauvegarderCredentials(loginVal, passVal)
            opened = True
            passeBox.Clear()
            Me.Hide()
        Catch ex As WebException
            VariablesGlobales.LogFailure("login-network", ex)
            If ex.Status = WebExceptionStatus.Timeout Then
                AfficherErreur(Lang.T("err_timeout"))
            ElseIf ex.Status = WebExceptionStatus.SecureChannelFailure OrElse ex.Status = WebExceptionStatus.TrustFailure Then
                AfficherErreur(Lang.T("err_ssl"))
            Else
                AfficherErreur(Lang.T("err_connection_failed"))
            End If
            If ex.Response IsNot Nothing Then ex.Response.Close()
        Catch ex As Exception
            VariablesGlobales.LogFailure("login-main", ex)
            AfficherErreur(Lang.T("err_unknown"))
        Finally
            If Not opened Then VariablesGlobales.ClearSession()
            ResetUI()
        End Try
    End Sub

    Private Sub Login_FormClosing(sender As Object, e As FormClosingEventArgs) Handles MyBase.FormClosing
        If isConnecting Then e.Cancel = True
    End Sub

    Public Sub PrepareForLogin()
        VariablesGlobales.ClearSession()
        passeBox.Clear()
        chkShowPass.Checked = False
        ResetUI()
        AppliquerLangue()
    End Sub
'@
$login=$login.Substring(0,$start)+$method+$login.Substring($end)
$login=$login.Replace('        ResetUI()'+"`r`n"+'    End Sub'+"`r`n"+"`r`n"+"    ' ── Réinitialiser UI", '    End Sub'+"`r`n`r`n"+"    ' ── Réinitialiser UI")
$login=$login.Replace('        btnConnect.Enabled = True',"        btnConnect.Enabled = True`r`n        btnCancel.Enabled = True`r`n        loginBox.Enabled = True`r`n        passeBox.Enabled = True`r`n        cboLangue.Enabled = True")
SaveSource 'Login.vb' $login
$global=ReadSource 'VariablesGlobales.vb'
$helpers=@'
    Public Shared Sub ClearSession()
        jwtToken = ""
        logintxt = ""
    End Sub

    Public Shared Sub LogFailure(stage As String, ex As Exception)
        Try
            Dim folder = IO.Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SecuVerif", "Logs")
            IO.Directory.CreateDirectory(folder)
            ' Deliberately exclude messages, HTTP bodies, credentials and biometric data.
            IO.File.AppendAllText(IO.Path.Combine(folder, "session-" & DateTime.Now.ToString("yyyyMMdd") & ".log"),
                DateTime.UtcNow.ToString("o") & " " & stage & " " & ex.GetType().FullName &
                " HResult=" & ex.HResult.ToString() & Environment.NewLine)
        Catch
            ' Logging must not prevent recovery of the login window.
        End Try
    End Sub
End Class
'@
SaveSource 'VariablesGlobales.vb' ($global.Replace('End Class',$helpers))
$main=ReadSource 'Main.vb'
$main=$main.Replace('Public Class Main',"Public Class Main`r`n    Public Property SessionReady As Boolean = False`r`n    Private endingSession As Boolean = False")
$start=$main.IndexOf('    Private Sub Main_Load(')
$end=$main.IndexOf('    End Sub',$start)
$load=$main.Substring($start,$end-$start)
$line=$load.IndexOf("`n")+1
$load=$load.Insert($line,"        Try`r`n")
$load=$load.Replace('        Login.Hide()', '        SessionReady = True')
$load += "        Catch ex As Exception`r`n            SessionReady = False`r`n            VariablesGlobales.LogFailure(""main-load"", ex)`r`n        End Try`r`n"
$main=$main.Substring(0,$start)+$load+$main.Substring($end)
$start=$main.IndexOf('    Private Sub btnExit_Click(')
$end=$main.IndexOf('    Private Sub telephoneInput_KeyPress',$start)
$logout=@'
    Public Sub ReleaseSession()
        endingSession = True
        SessionReady = False
        VariablesGlobales.ClearSession()
        logintxt = ""
        stridassur = "" : strnoms = "" : strmatricule = "" : strentreprise = ""
        strkey = "" : strnumpolice = "" : telephone = ""
        m_EnrollFIRText = "" : m_EnrollFIRTextCarte = "" : m_EnrollFIRTextServeur = "" : m_CaptureFIRText = ""
        Try
            If ManagEvent IsNot Nothing Then
                ManagEvent.Stop()
                ManagEvent.Dispose()
                ManagEvent = Nothing
            End If
        Catch ex As Exception
            VariablesGlobales.LogFailure("logout-watcher", ex)
        End Try
        Try
            If m_DeviceOpened Then m_SecuBSP.CloseDevice()
            m_DeviceOpened = False
            If hCard <> 0 Then ModWinsCard64.SCardDisconnect(hCard, ModWinsCard64.SCARD_UNPOWER_CARD)
            If hContext <> 0 Then ModWinsCard64.SCardReleaseContext(hContext)
            hCard = 0 : hContext = 0
        Catch ex As Exception
            VariablesGlobales.LogFailure("logout-reader", ex)
        End Try
    End Sub

    Private Sub btnExit_Click(sender As Object, e As EventArgs) Handles btnExit.Click
        ReleaseSession()
        Login.PrepareForLogin()
        Login.Show()
        Me.Close()
    End Sub

    Private Sub Main_FormClosed(sender As Object, e As FormClosedEventArgs) Handles MyBase.FormClosed
        Dim returnToLogin = endingSession
        ReleaseSession()
        If Not returnToLogin Then Application.Exit()
    End Sub

'@
$main=$main.Substring(0,$start)+$logout+$main.Substring($end)
$main=$main.Replace('        Handles ManagEvent.EventArrived',"        Handles ManagEvent.EventArrived`r`n        If endingSession OrElse IsDisposed OrElse Disposing Then Return")
SaveSource 'Main.vb' $main
Write-Output "Backup: $backup"
