# Tạo deploy/.env với mật khẩu và khóa ngẫu nhiên. File đã có thì chỉ thêm khóa còn thiếu, không đổi khóa cũ.
$target = Join-Path $PSScriptRoot '.env'

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
function New-Bytes([int]$count) { $bytes = New-Object byte[] $count; $rng.GetBytes($bytes); return ,$bytes }
function New-Hex([int]$count) { return -join ((New-Bytes $count) | ForEach-Object { $_.ToString('x2') }) }

$defaults = [ordered]@{
    ORACLE_PASSWORD            = "P$(New-Hex 12)"
    PAYHUB_OWNER_PASSWORD      = "P$(New-Hex 12)"
    PAYHUB_APP_PASSWORD        = "P$(New-Hex 12)"
    PAYHUB_JWT_SECRET          = New-Hex 32
    PAYHUB_DATA_KEY            = [Convert]::ToBase64String((New-Bytes 32))
    PAYHUB_BANK_API_KEY        = New-Hex 32
    PAYHUB_BANK_WEBHOOK_SECRET = New-Hex 32
}

$lines = @()
if (Test-Path $target) { $lines = @([System.IO.File]::ReadAllLines($target)) }
$added = @($defaults.Keys | Where-Object { $name = $_; -not ($lines | Where-Object { $_ -match "^$name=." }) })
if ($added.Count -eq 0) { Write-Host "$target da du khoa."; exit 0 }

$lines = @($lines | Where-Object { $line = $_; -not ($added | Where-Object { $line -match "^$_=\s*$" }) })
$lines += $added | ForEach-Object { "$_=$($defaults[$_])" }
[System.IO.File]::WriteAllLines($target, $lines)
Write-Host "Da ghi $($added -join ', ') vao $target"
