$hostsPath = "C:\Windows\System32\drivers\etc\hosts"
$content = [System.IO.File]::ReadAllText($hostsPath)

$entries = @(
    "100.88.13.67 gara-web-route-tenant-gara.apps-crc.testing",
    "100.88.13.67 guest-nginx-route-tenant-demo.apps-crc.testing"
)

$linesToAdd = @()
foreach ($entry in $entries) {
    $domain = ($entry -split '\s+')[1]
    if ($content -notmatch [regex]::Escape($domain)) {
        $linesToAdd += $entry
    }
}

if ($linesToAdd.Count -gt 0) {
    $prefix = if ($content.EndsWith("`n")) { "" } else { "`r`n" }
    $appendText = $prefix + ($linesToAdd -join "`r`n") + "`r`n"
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::AppendAllText($hostsPath, $appendText, $utf8NoBom)
}

ipconfig /flushdns | Out-Null
