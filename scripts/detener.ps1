# Apaga lo que levantó scripts\iniciar.ps1: los procesos que escuchan en los puertos del sistema.
# Uso: powershell -ExecutionPolicy Bypass -File scripts\detener.ps1

$ports = @{ 8080 = 'pos-api'; 8081 = 'inventory-middleware'; 8082 = 'rappi-mock-api'; 5173 = 'web' }
foreach ($port in $ports.Keys | Sort-Object) {
    $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if (-not $conns) { Write-Host "$($ports[$port]) ($port): no estaba encendido"; continue }
    foreach ($procId in ($conns.OwningProcess | Sort-Object -Unique)) {
        try {
            Stop-Process -Id $procId -Force -ErrorAction Stop
            Write-Host "$($ports[$port]) ($port): detenido"
        } catch {
            Write-Host "$($ports[$port]) ($port): no se pudo detener el proceso $procId" -ForegroundColor Yellow
        }
    }
}
