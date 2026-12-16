<#
  为大语言模型接口准备 JVM 信任库。
  背景：本机运行的健康饮食平台使用 JDK/JRE 自带 cacerts 做 TLS 校验，
        若该 JDK 版本较旧，cacerts 里没有新签发机构的根证书，
        Java 访问 HTTPS 接口会报 PKIX path building failed。
  做法：以该 JDK 自带 cacerts 为底，把目标站点证书链中的 CA 证书（含根证书）
        导入一份信任库副本，供启动参数 -Djavax.net.ssl.trustStore 使用。
        只新增目标站点证书链上的公开 CA，不关闭任何证书校验。
  用法：powershell -File scripts\llm-truststore.ps1 -LlmHost api.deepseek.com
#>
param(
  [Parameter(Mandatory = $true)][string]$LlmHost,
  [int]$Port = 443,
  [string]$Store = "",
  [string]$Java = "",
  [switch]$Force
)

$ErrorActionPreference = "Stop"

function Resolve-JavaHome {
  param([string]$Explicit)
  $javaExe = $Explicit
  if ([string]::IsNullOrWhiteSpace($javaExe)) {
    $javaExe = (Get-Command java.exe -ErrorAction SilentlyContinue).Source
  }
  if (-not $javaExe) { throw "未找到 java.exe，请用 -Java 指定 JDK/JRE 中的 java.exe 路径。" }
  $line = & $javaExe -XshowSettings:properties -version 2>&1 |
    Select-String -Pattern "^\s*java\.home\s*=" | Select-Object -First 1
  if (-not $line) { throw "无法从 $javaExe 解析 java.home。" }
  return ($line.ToString().Split("=", 2)[1].Trim())
}

$javaHome = Resolve-JavaHome -Explicit $Java
$cacerts = Join-Path $javaHome "lib\security\cacerts"
$keytool = Join-Path $javaHome "bin\keytool.exe"
if (-not (Test-Path -LiteralPath $cacerts)) { throw "未找到 $cacerts" }
if (-not (Test-Path -LiteralPath $keytool)) { throw "未找到 $keytool" }

if ([string]::IsNullOrWhiteSpace($Store)) {
  $Store = Join-Path (Join-Path $env:LOCALAPPDATA "biyesheji") "llm-truststore.jks"
}
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $Store) | Out-Null
if ($Force -or -not (Test-Path -LiteralPath $Store)) {
  Copy-Item -LiteralPath $cacerts -Destination $Store -Force
  Write-Host "信任库已基于 $cacerts 初始化：$Store"
}

$client = New-Object System.Net.Sockets.TcpClient
$tempCert = Join-Path (Split-Path -Parent $Store) "llm-chain.cer"
try {
  $client.Connect($LlmHost, $Port)
  $ssl = New-Object System.Net.Security.SslStream($client.GetStream(), $false, ({ $true }))
  $ssl.AuthenticateAsClient($LlmHost)
  $leaf = New-Object System.Security.Cryptography.X509Certificates.X509Certificate2($ssl.RemoteCertificate)
  $chain = New-Object System.Security.Cryptography.X509Certificates.X509Chain
  $chain.ChainPolicy.RevocationMode = "NoCheck"
  [void]$chain.Build($leaf)

  $added = 0
  foreach ($element in $chain.ChainElements) {
    $cert = $element.Certificate
    if ($cert.Thumbprint -eq $leaf.Thumbprint) { continue }
    Export-Certificate -Cert $cert -FilePath $tempCert -Type CERT | Out-Null
    $alias = "ca-" + $cert.Thumbprint.ToLower()
    & $keytool -importcert -noprompt -alias $alias -file $tempCert -keystore $Store -storepass changeit -storetype JKS *> $null
    if ($LASTEXITCODE -eq 0) {
      $added++
      Write-Host ("已导入 CA：" + $cert.Subject)
    } else {
      Write-Host ("信任库中已存在，跳过：" + $cert.Subject)
    }
  }
  Write-Host "信任库就绪：$Store（本次新增 $added 个 CA）"
} finally {
  $client.Close()
  Remove-Item -LiteralPath $tempCert -ErrorAction SilentlyContinue
}

Write-Output $Store
