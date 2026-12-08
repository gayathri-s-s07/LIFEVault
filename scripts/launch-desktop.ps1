$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $projectRoot "backend"
$startScript = Join-Path $PSScriptRoot "start-local.ps1"
$credentialDirectory = Join-Path $env:LOCALAPPDATA "LIFEVault\credentials"
$credentialPath = Join-Path $credentialDirectory "mysql-password.dpapi"
$logDirectory = Join-Path $env:LOCALAPPDATA "LIFEVault\logs"
$appUrl = "http://localhost:8081/"
$chromePaths = @(
    (Join-Path $env:ProgramFiles "Google\Chrome\Application\chrome.exe"),
    (Join-Path ${env:ProgramFiles(x86)} "Google\Chrome\Application\chrome.exe")
)
$edgePaths = @(
    (Join-Path $env:ProgramFiles "Microsoft\Edge\Application\msedge.exe"),
    (Join-Path ${env:ProgramFiles(x86)} "Microsoft\Edge\Application\msedge.exe")
)
$launcherMutex = New-Object System.Threading.Mutex($false, "Global\LIFEVaultDesktopLauncher")
$ownsMutex = $false

function Show-LaunchError {
    param([string]$Message)

    Add-Type -AssemblyName System.Windows.Forms
    [System.Windows.Forms.MessageBox]::Show(
        $Message,
        "LIFEVault",
        [System.Windows.Forms.MessageBoxButtons]::OK,
        [System.Windows.Forms.MessageBoxIcon]::Error
    ) | Out-Null
}

function Test-LifeVaultReady {
    try {
        $response = Invoke-WebRequest -Uri ($appUrl + "index.html") -UseBasicParsing -TimeoutSec 2
        if ($response.StatusCode -ne 200 -or
            $response.Content -notmatch '<title>\s*LIFEVault' -or
            $response.Content -notmatch 'id="auth-view"' -or
            $response.Content -notmatch 'id="vault-view"') {
            return $false
        }

        foreach ($asset in @("styles.css", "app.js")) {
            $assetResponse = Invoke-WebRequest -Uri ($appUrl + $asset) -UseBasicParsing -TimeoutSec 2
            if ($assetResponse.StatusCode -ne 200 -or [string]::IsNullOrWhiteSpace($assetResponse.Content)) {
                return $false
            }
        }
        return $true
    } catch {
        return $false
    }
}

function Test-BackendPortListening {
    return [bool](Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1)
}

function Wait-ForLifeVault {
    param([int]$TimeoutSeconds = 300)

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-LifeVaultReady) {
            return $true
        }
        Start-Sleep -Seconds 2
    }
    return (Test-LifeVaultReady)
}

function Open-LifeVault {
    $browserPath = $edgePaths | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -First 1
    if (-not $browserPath) {
        $browserPath = $chromePaths | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -First 1
    }

    if ($browserPath) {
        Start-Process -FilePath $browserPath `
            -ArgumentList @("--new-window", $appUrl, "--start-maximized") `
            -WindowStyle Normal
    } else {
        Start-Process $appUrl -WindowStyle Normal
    }
}

function Save-DatabasePassword {
    Add-Type -AssemblyName System.Windows.Forms

    $form = New-Object System.Windows.Forms.Form
    $form.Text = "LIFEVault first-time setup"
    $form.Width = 430
    $form.Height = 180
    $form.StartPosition = "CenterScreen"
    $form.FormBorderStyle = [System.Windows.Forms.FormBorderStyle]::FixedDialog
    $form.MaximizeBox = $false
    $form.MinimizeBox = $false

    $label = New-Object System.Windows.Forms.Label
    $label.Text = "Enter the MySQL application-account password. It will be encrypted for your Windows account."
    $label.Left = 16
    $label.Top = 16
    $label.Width = 380
    $label.Height = 38

    $passwordBox = New-Object System.Windows.Forms.TextBox
    $passwordBox.Left = 16
    $passwordBox.Top = 60
    $passwordBox.Width = 380
    $passwordBox.UseSystemPasswordChar = $true

    $saveButton = New-Object System.Windows.Forms.Button
    $saveButton.Text = "Continue"
    $saveButton.Left = 310
    $saveButton.Top = 96
    $saveButton.Width = 86
    $saveButton.DialogResult = [System.Windows.Forms.DialogResult]::OK

    $form.Controls.AddRange(@($label, $passwordBox, $saveButton))
    $form.AcceptButton = $saveButton
    $form.Add_Shown({ $passwordBox.Focus() })
    $result = $form.ShowDialog()
    if ($result -ne [System.Windows.Forms.DialogResult]::OK -or [string]::IsNullOrWhiteSpace($passwordBox.Text)) {
        $passwordBox.Clear()
        $form.Dispose()
        throw "LIFEVault startup was cancelled because no database password was provided."
    }

    $passwordSecure = ConvertTo-SecureString -String $passwordBox.Text -AsPlainText -Force
    $passwordBox.Clear()
    $form.Dispose()

    New-Item -ItemType Directory -Path $credentialDirectory -Force | Out-Null
    $encryptedPassword = ConvertFrom-SecureString -SecureString $passwordSecure
    [System.IO.File]::WriteAllText($credentialPath, $encryptedPassword)
    $passwordSecure.Dispose()
}

try {
    try {
        $ownsMutex = $launcherMutex.WaitOne(0)
    } catch [System.Threading.AbandonedMutexException] {
        $ownsMutex = $true
    }

    if (-not $ownsMutex) {
        if (-not (Wait-ForLifeVault)) {
            throw "LIFEVault is still starting. Wait a moment, then double-click the shortcut again."
        }
        Open-LifeVault
        return
    }

    if (-not (Test-LifeVaultReady)) {
        $mysqlService = Get-Service -Name "MySQL84" -ErrorAction SilentlyContinue
        if (-not $mysqlService -or $mysqlService.Status -ne "Running") {
            throw "The MySQL84 service is not running. Start the MySQL84 service, then double-click LIFEVault again."
        }

        if (-not (Test-Path -LiteralPath $credentialPath)) {
            Save-DatabasePassword
        }

        New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
        $logName = "backend-" + (Get-Date -Format "yyyyMMdd-HHmmss")
        $stdoutPath = Join-Path $logDirectory "$logName.log"
        $stderrPath = Join-Path $logDirectory "$logName-error.log"
        $backendProcess = $null
        if (-not (Test-BackendPortListening)) {
            $powershellPath = Join-Path $PSHOME "powershell.exe"
            $arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$startScript`" -UseSavedDatabasePassword"
            $backendProcess = Start-Process -FilePath $powershellPath `
                -ArgumentList $arguments `
                -WorkingDirectory $backendRoot `
                -WindowStyle Hidden `
                -RedirectStandardOutput $stdoutPath `
                -RedirectStandardError $stderrPath `
                -PassThru
        }

        if (-not (Wait-ForLifeVault)) {
            if ($backendProcess -and $backendProcess.HasExited) {
                throw "LIFEVault stopped during startup. Check '$stdoutPath' and '$stderrPath'."
            }
            throw "LIFEVault is not responding yet. Check the startup logs in '$logDirectory', then double-click the shortcut again."
        }
    }

    Open-LifeVault
} catch {
    Show-LaunchError -Message $_.Exception.Message
} finally {
    if ($ownsMutex) {
        $launcherMutex.ReleaseMutex()
    }
    $launcherMutex.Dispose()
}
