param(
    [switch]$UseSavedDatabasePassword
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $projectRoot "backend"
$envPath = Join-Path $projectRoot ".env"
$defaultDatabaseUrl = "jdbc:mysql://localhost:3306/lifevault?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$mavenVersion = "3.10.2"
$mavenSha512 = "a24007fbf26eb885de8ba07c54fa05bb12e97082d16bfcd37283708b9db60232768435a0165ef0ed7c1309af843c11bf797f9959b9ca0a7343b055a165d8761c"

function Read-EnvFile {
    param([string]$Path)

    $result = @{}
    if (-not (Test-Path -LiteralPath $Path)) {
        return $result
    }

    foreach ($rawLine in [System.IO.File]::ReadAllLines($Path)) {
        $line = $rawLine.Trim()
        if (-not $line -or $line.StartsWith("#")) {
            continue
        }
        $separator = $line.IndexOf("=")
        if ($separator -lt 1) {
            continue
        }
        $key = $line.Substring(0, $separator).Trim()
        $value = $line.Substring($separator + 1).Trim()
        if ($value.Length -ge 2 -and $value.StartsWith('"') -and $value.EndsWith('"')) {
            $value = $value.Substring(1, $value.Length - 2)
        } elseif ($value.Length -ge 2 -and $value.StartsWith("'") -and $value.EndsWith("'")) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        $result[$key] = $value
    }
    return $result
}

function Set-EnvValue {
    param(
        [System.Collections.Generic.List[string]]$Lines,
        [string]$Name,
        [string]$Value
    )

    $pattern = '^\s*' + [regex]::Escape($Name) + '\s*='
    for ($index = 0; $index -lt $Lines.Count; $index++) {
        if ($Lines[$index] -match $pattern) {
            $Lines[$index] = "$Name=$Value"
            return
        }
    }
    $Lines.Add("$Name=$Value")
}

function New-Base64Key {
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $bytes = New-Object byte[] 32
    try {
        $random.GetBytes($bytes)
        return [Convert]::ToBase64String($bytes)
    } finally {
        [Array]::Clear($bytes, 0, $bytes.Length)
        $random.Dispose()
    }
}

function Get-MavenCommand {
    $installedMaven = Get-Command mvn -ErrorAction SilentlyContinue
    if ($installedMaven) {
        return $installedMaven.Source
    }

    $toolsRoot = Join-Path $env:LOCALAPPDATA "LIFEVault\tools"
    $mavenHome = Join-Path $toolsRoot "apache-maven-$mavenVersion"
    $mavenCommand = Join-Path $mavenHome "bin\mvn.cmd"
    if (Test-Path -LiteralPath $mavenCommand) {
        return $mavenCommand
    }

    New-Item -ItemType Directory -Path $toolsRoot -Force | Out-Null
    $archive = Join-Path $toolsRoot "apache-maven-$mavenVersion-bin.zip"
    if (-not (Test-Path -LiteralPath $archive)) {
        Write-Host "Maven is not installed; downloading a checksum-verified portable Maven $mavenVersion..."
        curl.exe -fsSL --max-time 180 "https://dlcdn.apache.org/maven/maven-3/$mavenVersion/binaries/apache-maven-$mavenVersion-bin.zip" -o $archive
        if ($LASTEXITCODE -ne 0) {
            throw "Could not download Maven. Install Maven 3.9+ and rerun this script."
        }
    }

    $actualHash = (Get-FileHash -LiteralPath $archive -Algorithm SHA512).Hash.ToLowerInvariant()
    if ($actualHash -ne $mavenSha512) {
        Remove-Item -LiteralPath $archive -Force
        throw "The Maven archive checksum did not match Apache's published checksum."
    }

    Expand-Archive -LiteralPath $archive -DestinationPath $toolsRoot -Force
    if (-not (Test-Path -LiteralPath $mavenCommand)) {
        throw "The verified Maven archive did not contain the expected executable."
    }
    return $mavenCommand
}

if (-not (Test-Path -LiteralPath $envPath)) {
    $examplePath = Join-Path $projectRoot ".env.example"
    if (-not (Test-Path -LiteralPath $examplePath)) {
        throw "The project .env.example file is missing."
    }
    Copy-Item -LiteralPath $examplePath -Destination $envPath
}

$config = Read-EnvFile -Path $envPath
$lines = New-Object 'System.Collections.Generic.List[string]'
foreach ($line in [System.IO.File]::ReadAllLines($envPath)) {
    $lines.Add($line)
}

$databaseUrl = [string]$config["DB_URL"]
if ([string]::IsNullOrWhiteSpace($databaseUrl) -or $databaseUrl -match "replace|placeholder") {
    $databaseUrl = $defaultDatabaseUrl
    Set-EnvValue -Lines $lines -Name "DB_URL" -Value $databaseUrl
}
$databaseMatch = [regex]::Match($databaseUrl, '^jdbc:mysql://(?:\[[^]]+\]|[^/:?]+)(?::\d+)?/([^?]+)')
if (-not $databaseMatch.Success) {
    throw "DB_URL must be a MySQL JDBC URL, for example jdbc:mysql://localhost:3306/lifevault."
}
$databaseName = $databaseMatch.Groups[1].Value

$username = [string]$config["DB_USERNAME"]
if ([string]::IsNullOrWhiteSpace($username) -or $username -match "replace|placeholder") {
    $username = Read-Host "MySQL application username [lifevault_app]"
    if ([string]::IsNullOrWhiteSpace($username)) {
        $username = "lifevault_app"
    }
    Set-EnvValue -Lines $lines -Name "DB_USERNAME" -Value $username
}

foreach ($keyName in @("LIFEVAULT_JWT_SECRET", "LIFEVAULT_ENCRYPTION_MASTER_KEY")) {
    $currentValue = [string]$config[$keyName]
    if ([string]::IsNullOrWhiteSpace($currentValue) -or $currentValue -match "replace|placeholder") {
        Set-EnvValue -Lines $lines -Name $keyName -Value (New-Base64Key)
    }
}
if ([string]::IsNullOrWhiteSpace([string]$config["LIFEVAULT_AUTH_COOKIE_SECURE"])) {
    Set-EnvValue -Lines $lines -Name "LIFEVAULT_AUTH_COOKIE_SECURE" -Value "false"
}

[System.IO.File]::WriteAllLines($envPath, $lines, (New-Object System.Text.UTF8Encoding($false)))

$passwordSecure = $null
$passwordPointer = [IntPtr]::Zero
$databasePassword = $null
try {
    if ($UseSavedDatabasePassword) {
        $credentialPath = Join-Path $env:LOCALAPPDATA "LIFEVault\credentials\mysql-password.dpapi"
        if (-not (Test-Path -LiteralPath $credentialPath)) {
            throw "The encrypted MySQL password is not configured. Start LIFEVault from its desktop shortcut to set it up."
        }
        $protectedPassword = [System.IO.File]::ReadAllText($credentialPath)
        try {
            $passwordSecure = ConvertTo-SecureString -String $protectedPassword
        } catch {
            Remove-Item -LiteralPath $credentialPath -Force -ErrorAction SilentlyContinue
            throw "Windows could not decrypt the saved MySQL password. Double-click the desktop shortcut again to set it up."
        }
    } else {
        $passwordSecure = Read-Host "MySQL application-account password (input is hidden)" -AsSecureString
    }

    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($passwordSecure)
    $databasePassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    if ([string]::IsNullOrWhiteSpace($databasePassword)) {
        throw "A non-empty MySQL application-account password is required."
    }

    $mysqlClient = Join-Path $env:ProgramFiles "MySQL\MySQL Server 8.4\bin\mysql.exe"
    if (-not (Test-Path -LiteralPath $mysqlClient)) {
        throw "MySQL command-line client was not found at the standard MySQL 8.4 location."
    }

    $env:MYSQL_PWD = $databasePassword
    $mysqlArguments = @(
        "--protocol=tcp",
        "--connect-timeout=8",
        "--host=localhost",
        "--user=$username",
        "--database=$databaseName",
        "--batch",
        "--skip-column-names",
        "-e",
        "SELECT DATABASE(), VERSION(), CURRENT_USER();"
    )
    $mysqlOutput = & $mysqlClient @mysqlArguments 2>&1
    $mysqlExitCode = $LASTEXITCODE
    Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    if ($mysqlExitCode -ne 0) {
        if ($UseSavedDatabasePassword) {
            $credentialPath = Join-Path $env:LOCALAPPDATA "LIFEVault\credentials\mysql-password.dpapi"
            Remove-Item -LiteralPath $credentialPath -Force -ErrorAction SilentlyContinue
        }
        $safeOutput = ($mysqlOutput | ForEach-Object { $_.ToString() } | Where-Object { $_ -notmatch '(?i)password|using a password' }) -join [Environment]::NewLine
        throw "MySQL could not authenticate this application account or open '$databaseName'. Confirm its password and schema-scoped privileges. MySQL said: $safeOutput"
    }
    Write-Host "MySQL connection verified for database '$databaseName'."

    $env:MYSQL_PWD = $databasePassword
    try {
        $mysqlArguments = @(
            "--protocol=tcp",
            "--connect-timeout=8",
            "--host=localhost",
            "--user=$username",
            "--database=$databaseName",
            "--batch",
            "--skip-column-names"
        )
        $historyTableCount = & $mysqlClient @mysqlArguments -e `
            "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'flyway_schema_history';"
        if ($LASTEXITCODE -ne 0) {
            throw "Could not inspect Flyway migration history in '$databaseName'."
        }

        if ([int]($historyTableCount | Select-Object -Last 1) -gt 0) {
            $failedMigrationRows = @(& $mysqlClient @mysqlArguments -e `
                "SELECT CONCAT(COALESCE(version, 'NULL'), '|', description) FROM flyway_schema_history WHERE success = 0;")
            if ($LASTEXITCODE -ne 0) {
                throw "Could not read failed Flyway migrations in '$databaseName'."
            }
            $failedMigrationRows = @($failedMigrationRows | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
            if ($failedMigrationRows.Count -gt 0) {
                if ($failedMigrationRows.Count -ne 1 -or $failedMigrationRows[0] -notmatch '^1\|initial schema$') {
                    throw "Flyway has failed migration records ($($failedMigrationRows -join '; ')). No automatic repair was attempted."
                }

                Write-Warning "Flyway has one failed V1 migration. Existing tables and data will be preserved; the updated V1 migration uses CREATE TABLE IF NOT EXISTS."
                $repairConfirmation = Read-Host "Type REPAIR to remove only the failed V1 history record and retry the schema migration"
                if ($repairConfirmation -cne "REPAIR") {
                    throw "Startup cancelled. No database changes were made."
                }

                & $mysqlClient @mysqlArguments -e `
                    "DELETE FROM flyway_schema_history WHERE version = '1' AND description = 'initial schema' AND success = 0;"
                if ($LASTEXITCODE -ne 0) {
                    throw "Could not clear the failed V1 migration record. No application tables were dropped."
                }
                Write-Host "Failed V1 history record cleared. Flyway will retry and create only missing tables."
            }
        }
    } finally {
        Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    }

    $env:DB_URL = $databaseUrl
    $env:DB_USERNAME = $username
    $env:DB_PASSWORD = $databasePassword
    $runtimeConfig = Read-EnvFile -Path $envPath
    $env:LIFEVAULT_JWT_SECRET = $runtimeConfig["LIFEVAULT_JWT_SECRET"]
    $env:LIFEVAULT_ENCRYPTION_MASTER_KEY = $runtimeConfig["LIFEVAULT_ENCRYPTION_MASTER_KEY"]
    $env:LIFEVAULT_AUTH_COOKIE_SECURE = "false"
    if ($runtimeConfig["LIFEVAULT_STORAGE_ROOT"]) {
        $env:LIFEVAULT_STORAGE_ROOT = $runtimeConfig["LIFEVAULT_STORAGE_ROOT"]
    }

    $maven = Get-MavenCommand
    Write-Host "Starting LIFEVault. Flyway will apply pending migrations; open http://localhost:8081 when Spring Boot starts."
    Push-Location $backendRoot
    try {
        & $maven -B -ntp spring-boot:run
        if ($LASTEXITCODE -ne 0) {
            throw "Spring Boot stopped with exit code $LASTEXITCODE."
        }
    } finally {
        Pop-Location
    }
} finally {
    Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    Remove-Item Env:\DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:\LIFEVAULT_JWT_SECRET -ErrorAction SilentlyContinue
    Remove-Item Env:\LIFEVAULT_ENCRYPTION_MASTER_KEY -ErrorAction SilentlyContinue
    if ($passwordPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
    if ($passwordSecure) {
        $passwordSecure.Dispose()
    }
    $databasePassword = $null
}
