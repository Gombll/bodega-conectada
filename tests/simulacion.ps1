# Simulacion del flujo principal (seccion 8 del informe) contra los 3 servicios en ejecucion.
#   Inicial 20/20 -> venta de 3 -> 17/17 -> caida + venta de 2 -> 15/17 (pendiente)
#   -> reconexion + reintento -> 15/15 -> pedido digital de 1 -> 14/14
# Uso:  powershell -ExecutionPolicy Bypass -File tests\simulacion.ps1 [-Password <SEED_PASSWORD>]
param(
    [string]$Pos = "http://localhost:8080",
    [string]$Middleware = "http://localhost:8081",
    [string]$Rappi = "http://localhost:8082",
    [string]$Password = "",
    [int]$TimeoutSeconds = 45
)
$ErrorActionPreference = "Stop"

if (-not $Password) {
    $envFile = Join-Path $PSScriptRoot "..\.env"
    if (Test-Path $envFile) {
        $line = Get-Content $envFile | Where-Object { $_ -like "SEED_PASSWORD=*" } | Select-Object -First 1
        if ($line) { $Password = $line.Substring("SEED_PASSWORD=".Length) }
    }
}
if (-not $Password) { throw "Indique -Password o defina SEED_PASSWORD en .env" }

function Invoke-Api($Method, $Url, $Token, $Body, $Headers = @{}) {
    $h = @{} + $Headers
    if ($Token) { $h["Authorization"] = "Bearer $Token" }
    $params = @{ Method = $Method; Uri = $Url; Headers = $h; ContentType = "application/json; charset=utf-8" }
    if ($null -ne $Body) { $params["Body"] = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 6 -Compress)) }
    Invoke-RestMethod @params
}

function Get-Token($User) {
    (Invoke-Api POST "$Pos/api/auth/login" $null @{ username = $User; password = $Password }).accessToken
}

function Get-PosStock($ProductId) { (Invoke-Api GET "$Pos/api/products/$ProductId" $script:admin $null).stock }

function Get-RappiStock($Sku) {
    try { (Invoke-Api GET "$Rappi/mock/catalog/1/$Sku" $null $null).stock } catch { $null }
}

function Wait-RappiStock($Sku, $Expected) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if ((Get-RappiStock $Sku) -eq $Expected) { return $true }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

function Get-LatestEvent($Sku) {
    $events = (Invoke-Api GET "$Pos/api/sync/events?size=200" $script:admin $null).content
    $events | Where-Object { $_.sku -eq $Sku } | Sort-Object createdAt -Descending | Select-Object -First 1
}

$rows = New-Object System.Collections.ArrayList
$failures = 0
function Add-Row($Operation, $Sku, $ProductId, $ExpectedPos, $ExpectedRappi, $State) {
    $posStock = Get-PosStock $ProductId
    $rappiStock = Get-RappiStock $Sku
    $ok = ($posStock -eq $ExpectedPos) -and ($rappiStock -eq $ExpectedRappi)
    if (-not $ok) { $script:failures++ }
    [void]$script:rows.Add([pscustomobject]@{
        Operacion = $Operation; "Stock POS" = $posStock; "Stock Rappi" = $rappiStock
        Estado = $State; Esperado = "$ExpectedPos/$ExpectedRappi"; OK = $(if ($ok) { "si" } else { "NO" })
    })
}

Write-Host "Verificando servicios..."
foreach ($u in @($Pos, $Middleware, $Rappi)) { Invoke-RestMethod "$u/actuator/health" | Out-Null }

$script:admin = Get-Token "admin.bodega"
$vendedor = Get-Token "vendedor"
Invoke-Api POST "$Rappi/mock/admin/outage" $null @{ enabled = $false } | Out-Null

# Producto nuevo para que la simulacion sea reproducible en cada ejecucion
$sku = "SIM-" + (Get-Date -Format "HHmmss")
$product = Invoke-Api POST "$Pos/api/products" $script:admin @{
    sku = $sku; name = "Producto simulacion $sku"; price = 3.50; initialStock = 20; lowStockThreshold = 5 }
$id = $product.id
Write-Host "Producto $sku (id $id) creado con stock 20"

# 1) Inicial
[void](Wait-RappiStock $sku 20)
Add-Row "Inicial" $sku $id 20 20 "Conectado"

# 2) Venta presencial de 3
Invoke-Api POST "$Pos/api/sales" $vendedor @{ items = @(@{ productId = $id; quantity = 3 }) } `
    @{ "Idempotency-Key" = [guid]::NewGuid().ToString() } | Out-Null
[void](Wait-RappiStock $sku 17)
Add-Row "Venta presencial de 3" $sku $id 17 17 "Sincronizado"

# 3) Desconexion + venta de 2
Invoke-Api POST "$Rappi/mock/admin/outage" $null @{ enabled = $true } | Out-Null
Invoke-Api POST "$Pos/api/sales" $vendedor @{ items = @(@{ productId = $id; quantity = 2 }) } `
    @{ "Idempotency-Key" = [guid]::NewGuid().ToString() } | Out-Null
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
do { Start-Sleep -Milliseconds 500; $ev = Get-LatestEvent $sku } while ($ev.status -ne "RETRYING" -and (Get-Date) -lt $deadline)
Add-Row "Desconexion y venta de 2" $sku $id 15 17 "Pendiente ($($ev.status))"

# 4) Reconexion + reintento manual (RF14)
Invoke-Api POST "$Rappi/mock/admin/outage" $null @{ enabled = $false } | Out-Null
Invoke-Api POST "$Pos/api/sync/retry/$($ev.id)" $script:admin $null | Out-Null
[void](Wait-RappiStock $sku 15)
$ev = Get-LatestEvent $sku
Add-Row "Reconexion y reintento" $sku $id 15 15 "Sincronizado ($($ev.status))"

# 5) Pedido digital de 1 desde el simulador
$order = Invoke-Api POST "$Rappi/mock/orders" $null @{ merchantId = 1; items = @(@{ sku = $sku; quantity = 1 }) }
[void](Wait-RappiStock $sku 14)
Add-Row "Pedido digital de 1" $sku $id 14 14 "Pedido $($order.status)"

$rows | Format-Table -AutoSize
$dash = Invoke-Api GET "$Pos/api/dashboard" $script:admin $null
Write-Host ("Sincronizacion: {0} SYNCED, {1} FAILED, {2} RETRYING, tasa de exito {3}%" -f `
    $dash.sync.synced, $dash.sync.failed, $dash.sync.retrying, $dash.sync.successRatePercent)

if ($failures -gt 0) { Write-Host "$failures paso(s) no coinciden con lo esperado" -ForegroundColor Red; exit 1 }
Write-Host "Simulacion completada: todos los pasos coinciden con la tabla del informe" -ForegroundColor Green
