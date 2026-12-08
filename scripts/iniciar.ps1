# Levanta todo el sistema en segundo plano: los 3 servicios Java y la web.
# Uso (desde la raíz del repositorio):
#   powershell -ExecutionPolicy Bypass -File scripts\iniciar.ps1              # arranca
#   powershell -ExecutionPolicy Bypass -File scripts\iniciar.ps1 -Reiniciar   # borra los datos demo y arranca de cero
param([switch]$Reiniciar)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not (Test-Path '.env')) {
    Write-Host 'Falta el archivo .env. Copie .env.example a .env y complete JWT_SECRET, SYSTEM_PASSWORD y SEED_PASSWORD.' -ForegroundColor Red
    exit 1
}

$ports = 8080, 8081, 8082, 5173
$busy = $ports | Where-Object { Get-NetTCPConnection -LocalPort $_ -State Listen -ErrorAction SilentlyContinue }
if ($busy) {
    Write-Host "Ya hay algo escuchando en: $($busy -join ', '). Ejecute scripts\detener.ps1 primero." -ForegroundColor Yellow
    exit 1
}

$services = 'pos-api', 'inventory-middleware', 'rappi-mock-api'
$missing = $services | Where-Object { -not (Test-Path "services/$_/target/$_-0.1.0-SNAPSHOT.jar") }
if ($missing) {
    Write-Host 'Compilando los servicios (mvn package, sin pruebas)...'
    & mvn -q -DskipTests package
    if ($LASTEXITCODE -ne 0) { Write-Host 'Falló la compilación.' -ForegroundColor Red; exit 1 }
}

if (-not (Test-Path 'apps/web/node_modules')) {
    Write-Host 'Instalando dependencias de la web (npm install)...'
    Push-Location apps/web; & npm install --no-audit --no-fund; Pop-Location
}

if ($Reiniciar -and (Test-Path 'data')) {
    Write-Host 'Borrando los datos demo (carpeta data/)...'
    Remove-Item -Recurse -Force data
}

New-Item -ItemType Directory -Force logs | Out-Null

foreach ($s in $services) {
    Start-Process java -ArgumentList '-jar', "services/$s/target/$s-0.1.0-SNAPSHOT.jar" `
        -WindowStyle Hidden -RedirectStandardOutput "logs/$s.log" -RedirectStandardError "logs/$s.err.log"
}
Start-Process cmd -ArgumentList '/c', 'npx vite --port 5173 --strictPort' -WorkingDirectory "$root/apps/web" `
    -WindowStyle Hidden -RedirectStandardOutput 'logs/web.log' -RedirectStandardError 'logs/web.err.log'

Write-Host 'Esperando a que los servicios respondan' -NoNewline
$deadline = (Get-Date).AddMinutes(3)
do {
    Start-Sleep -Seconds 2
    Write-Host '.' -NoNewline
    $up = 0
    foreach ($p in 8080, 8081, 8082) {
        try { if ((Invoke-RestMethod "http://localhost:$p/actuator/health" -TimeoutSec 2).status -eq 'UP') { $up++ } } catch { }
    }
    $web = [bool](Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue)
} until (($up -eq 3 -and $web) -or (Get-Date) -gt $deadline)
Write-Host ''

if ($up -ne 3 -or -not $web) {
    Write-Host 'Algún servicio no arrancó a tiempo. Revise la carpeta logs/.' -ForegroundColor Red
    exit 1
}

Write-Host ''
Write-Host 'Sistema en marcha:' -ForegroundColor Green
Write-Host '  Web (comercio)      http://localhost:5173'
Write-Host '  Tienda en línea     http://localhost:5173/tienda'
Write-Host '  Swagger pos-api     http://localhost:8080/swagger-ui.html'
Write-Host '  Swagger middleware  http://localhost:8081/swagger-ui.html'
Write-Host '  Swagger simulador   http://localhost:8082/swagger-ui.html'
Write-Host ''
Write-Host 'Usuarios demo: admin, admin.bodega, vendedor, operador (contraseña: SEED_PASSWORD del .env).'
Write-Host 'Para apagar: powershell -ExecutionPolicy Bypass -File scripts\detener.ps1'
