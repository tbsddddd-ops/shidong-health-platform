$path = Join-Path (Split-Path -Parent $PSScriptRoot) "work\credentials\admin-credential.clixml"
if (-not (Test-Path -LiteralPath $path)) { throw "未找到管理员加密凭据：$path" }
$credential = Import-Clixml -LiteralPath $path
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($credential.password)
try { $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
Write-Host "用户名：$($credential.username)"
Write-Host "密码：$plain"
Write-Host "更新时间：$($credential.updatedAt)"
