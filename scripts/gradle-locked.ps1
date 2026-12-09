<#
  Wrapper de Gradle con lock de build para este repo.

  MOTIVO: el monorepo comparte UN directorio backend/ y UNA base PostgreSQL.
  Si dos agentes corren gradlew a la vez, los reportes de test y los datos de
  la base se pisan. Este script adquiere un lock (directorio atomico) antes de
  ejecutar, libera al terminar y siempre carga los secrets desde el .env de la
  raiz (llegan SOLO por variables de entorno y sin defaults).

  USO (desde la raiz del repo):
      powershell -NoProfile -File scripts\gradle-locked.ps1 help --console=plain
      powershell -NoProfile -File scripts\gradle-locked.ps1 test --console=plain
      powershell -NoProfile -File scripts\gradle-locked.ps1 spotlessApply spotlessCheck --console=plain
#>
[CmdletBinding()]
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = 'Stop'
$repo       = Split-Path -Parent $PSScriptRoot
$lockDir    = Join-Path $repo 'backend\.build.lock'
$gradlew    = Join-Path $repo 'backend\gradlew.bat'
$envFile    = Join-Path $repo '.env'
$timeoutSec = 1800   # esperar el lock hasta 30 min

if (-not $GradleArgs -or $GradleArgs.Count -eq 0) {
    Write-Error 'Faltan argumentos de Gradle. Ej: scripts\gradle-locked.ps1 test --console=plain'
    exit 2
}

# --- 1. Lock de build (directorio = adquisicion atomica) -------------------
$deadline = (Get-Date).AddSeconds($timeoutSec)
while ($true) {
    try {
        New-Item -ItemType Directory -Path $lockDir -ErrorAction Stop | Out-Null
        break
    } catch {
        if ((Get-Date) -gt $deadline) {
            Write-Error "Timeout ($timeoutSec s) esperando el lock de build en $lockDir"
            exit 99
        }
        Start-Sleep -Seconds 3
    }
}
Set-Content -Path (Join-Path $lockDir 'owner.txt') -Value "$PID @ $(Get-Date -Format o)"

# --- 2. Secrets desde el .env de la raiz (sin defaults hardcodeados) -------
if (Test-Path $envFile) {
    foreach ($line in Get-Content $envFile) {
        if ($line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            Set-Item -Path "env:$($Matches[1])" -Value $Matches[2]
        }
    }
} else {
    Write-Warning "No se encontro $envFile - los tests fallaran si DB_URL no esta seteada"
}

# --- 3. Gradle con los args recibidos --------------------------------------
Push-Location (Join-Path $repo 'backend')
try {
    & $gradlew @GradleArgs
    $code = $LASTEXITCODE
} finally {
    Pop-Location
    Remove-Item -Recurse -Force $lockDir -ErrorAction SilentlyContinue
}

exit $code
