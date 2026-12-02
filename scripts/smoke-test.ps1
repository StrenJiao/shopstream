param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
$stamp = Get-Date -Format "yyyyMMddHHmmss"
$productName = "Smoke Test Keyboard $stamp"

function Wait-Order {
    param([long]$OrderId, [string]$Expected, [int]$Seconds = 15)
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        Start-Sleep -Milliseconds 500
        $order = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/orders/$OrderId"
        if ($order.status -eq $Expected) { return $order }
    } while ((Get-Date) -lt $deadline)
    throw "Order $OrderId did not reach $Expected; last status was $($order.status)"
}

function Assert-Equal {
    param($Actual, $Expected, [string]$Message)
    if ($Actual -ne $Expected) {
        throw "$Message (expected '$Expected', got '$Actual')"
    }
    Write-Host "  PASS  $Message" -ForegroundColor Green
}

Write-Host "ShopStream smoke test against $BaseUrl" -ForegroundColor Cyan

$health = Invoke-RestMethod -Method Get -Uri "$BaseUrl/actuator/health"
Assert-Equal $health.status "UP" "gateway health is UP"

$productBody = @{
    name        = $productName
    description = "Created by smoke-test.ps1"
    category    = "test"
    price       = 49.90
    stock       = 10
} | ConvertTo-Json

$product = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/products" `
    -ContentType "application/json" -Body $productBody
Assert-Equal $product.stock 10 "product starts with stock 10"
$productId = $product.id

$orderBody = @{ items = @(@{ productId = $productId; quantity = 2 }) } | ConvertTo-Json -Depth 4
$order = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/orders" `
    -ContentType "application/json" -Body $orderBody
Assert-Equal $order.status "PENDING" "new order starts as PENDING"
$order = Wait-Order -OrderId $order.id -Expected "CONFIRMED"
Assert-Equal $order.status "CONFIRMED" "order becomes CONFIRMED asynchronously"

$after = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/products/$productId"
Assert-Equal $after.stock 8 "stock decreased from 10 to 8"

$rejectBody = @{ items = @(@{ productId = $productId; quantity = 999 }) } | ConvertTo-Json -Depth 4
$rejected = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/orders" `
    -ContentType "application/json" -Body $rejectBody
$rejected = Wait-Order -OrderId $rejected.id -Expected "REJECTED"
Assert-Equal $rejected.status "REJECTED" "oversized order becomes REJECTED"
$still = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/products/$productId"
Assert-Equal $still.stock 8 "rejected order did not change stock"

Start-Sleep -Seconds 2
$search = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/search?q=Smoke%20Test%20Keyboard"
$hits = @($search.content | Where-Object { [string]$_.id -eq [string]$productId })
Assert-Equal $hits.Count 1 "search finds the new product"

Invoke-RestMethod -Method Delete -Uri "$BaseUrl/api/carts/smoke" | Out-Null
Invoke-RestMethod -Method Delete -Uri "$BaseUrl/api/carts/smoke-bad" | Out-Null

$cartItem = @{ productId = $productId; quantity = 2 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/carts/smoke/items" `
    -ContentType "application/json" -Body $cartItem | Out-Null
$checkout = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/carts/smoke/checkout"
Assert-Equal $checkout.status "CONFIRMED" "cart checkout order is CONFIRMED"
Assert-Equal $checkout.cartCleared $true "cart is cleared after confirmation"

$badCart = @{ productId = $productId; quantity = 999 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/carts/smoke-bad/items" `
    -ContentType "application/json" -Body $badCart | Out-Null
$rejectedStatus = $null
try {
    Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/carts/smoke-bad/checkout" | Out-Null
} catch {
    $rejectedStatus = [int]$_.Exception.Response.StatusCode
}
Assert-Equal $rejectedStatus 409 "rejected checkout returns 409"
$kept = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/carts/smoke-bad"
Assert-Equal $kept.totalQuantity 999 "rejected checkout keeps the cart"

Write-Host ""
Write-Host "SMOKE TEST PASSED" -ForegroundColor Green
Write-Host "Product id: $productId"
Write-Host "Confirmed order id: $($order.id)"
Write-Host "Rejected order id: $($rejected.id)"
Write-Host "Search hits: $($search.totalElements)"
