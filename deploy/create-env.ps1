# Tạo deploy/.env với mật khẩu và khóa ngẫu nhiên. Không ghi đè file đã có.
$target = Join-Path $PSScriptRoot '.env'
if (Test-Path $target) { Write-Host "Da co $target, khong tao lai."; exit 0 }

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
function New-Bytes([int]$count) { $bytes = New-Object byte[] $count; $rng.GetBytes($bytes); return ,$bytes }
function New-Hex([int]$count) { return -join ((New-Bytes $count) | ForEach-Object { $_.ToString('x2') }) }

$lines = @(
    "ORACLE_PASSWORD=P$(New-Hex 12)"
    "PAYHUB_OWNER_PASSWORD=P$(New-Hex 12)"
    "PAYHUB_APP_PASSWORD=P$(New-Hex 12)"
    "PAYHUB_JWT_SECRET=$(New-Hex 32)"
    "PAYHUB_DATA_KEY=$([Convert]::ToBase64String((New-Bytes 32)))"
)
[System.IO.File]::WriteAllLines($target, $lines)
Write-Host "Da tao $target"
