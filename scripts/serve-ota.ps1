param(
    [int]$Port = 8765,
    [string]$RootDir = ""
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($RootDir)) {
    $RootDir = Join-Path (Split-Path -Parent $PSScriptRoot) "app\build\outputs\apk\debug"
}
$RootDir = (Resolve-Path $RootDir).Path

$lanIps = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
    Where-Object {
        $_.IPAddress -notlike "127.*" -and
        $_.IPAddress -notlike "169.254.*" -and
        $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL|Hyper-V|Bluetooth"
    } |
    Select-Object -ExpandProperty IPAddress -Unique

if (-not $lanIps) {
    $lanIps = @("127.0.0.1")
}

Write-Host ""
Write-Host "============================================================" -ForegroundColor Cyan
Write-Host "  拾刻 局域网 OTA 在线更新服务已启动（无需管理员权限）" -ForegroundColor Green
Write-Host "  静态目录: $RootDir" -ForegroundColor Gray
Write-Host "  请在手机端「拾刻 -> 设置 -> 应用在线更新 -> 自定义 JSON」填入：" -ForegroundColor Yellow
foreach ($ip in $lanIps) {
    Write-Host "    http://${ip}:${Port}/update.json" -ForegroundColor White
}
Write-Host "  按 Ctrl+C 停止服务" -ForegroundColor Gray
Write-Host "============================================================" -ForegroundColor Cyan
Write-Host ""

$listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Any, $Port)
$listener.Start()

try {
    while ($true) {
        if (-not $listener.Pending()) {
            Start-Sleep -Milliseconds 50
            continue
        }
        $client = $listener.AcceptTcpClient()
        try {
            $client.ReceiveTimeout = 10000
            $client.SendTimeout = 60000
            $stream = $client.GetStream()
            $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::ASCII, $false, 4096, $true)
            $requestLine = $reader.ReadLine()
            if ([string]::IsNullOrWhiteSpace($requestLine)) { continue }
            while ($true) {
                $hdr = $reader.ReadLine()
                if ([string]::IsNullOrEmpty($hdr)) { break }
            }

            $parts = $requestLine.Split(' ')
            $rawTarget = if ($parts.Length -ge 2) { $parts[1] } else { "/" }
            $rawPath = $rawTarget.Split('?')[0].TrimStart('/')
            if ([string]::IsNullOrWhiteSpace($rawPath)) { $rawPath = "update.json" }
            $decodedName = [System.Uri]::UnescapeDataString($rawPath)
            $safeName = [System.IO.Path]::GetFileName($decodedName)
            $fullPath = Join-Path $RootDir $safeName

            if (Test-Path -LiteralPath $fullPath -PathType Leaf) {
                $fileInfo = Get-Item -LiteralPath $fullPath
                $contentType = switch ($fileInfo.Extension.ToLowerInvariant()) {
                    ".json" { "application/json; charset=utf-8" }
                    ".apk"  { "application/vnd.android.package-archive" }
                    default { "application/octet-stream" }
                }
                $headerStr = "HTTP/1.1 200 OK`r`nContent-Type: $contentType`r`nContent-Length: $($fileInfo.Length)`r`nCache-Control: no-cache`r`nConnection: close`r`n`r`n"
                $headerBytes = [System.Text.Encoding]::ASCII.GetBytes($headerStr)
                $stream.Write($headerBytes, 0, $headerBytes.Length)

                $fs = [System.IO.File]::OpenRead($fullPath)
                try {
                    $buf = New-Object byte[] 65536
                    while (($n = $fs.Read($buf, 0, $buf.Length)) -gt 0) {
                        $stream.Write($buf, 0, $n)
                    }
                    $stream.Flush()
                } finally {
                    $fs.Dispose()
                }
                Write-Host "[$(Get-Date -Format 'HH:mm:ss')] 200 $safeName ($($fileInfo.Length) bytes)" -ForegroundColor Green
            } else {
                $notFoundBody = [System.Text.Encoding]::UTF8.GetBytes("Not Found: $safeName")
                $headerStr = "HTTP/1.1 404 Not Found`r`nContent-Type: text/plain; charset=utf-8`r`nContent-Length: $($notFoundBody.Length)`r`nConnection: close`r`n`r`n"
                $headerBytes = [System.Text.Encoding]::ASCII.GetBytes($headerStr)
                $stream.Write($headerBytes, 0, $headerBytes.Length)
                $stream.Write($notFoundBody, 0, $notFoundBody.Length)
                $stream.Flush()
                Write-Host "[$(Get-Date -Format 'HH:mm:ss')] 404 $safeName" -ForegroundColor DarkYellow
            }
        } catch {
            Write-Host "[$(Get-Date -Format 'HH:mm:ss')] ERR $($_.Exception.Message)" -ForegroundColor Red
        } finally {
            $client.Close()
        }
    }
} finally {
    $listener.Stop()
}
