# Script kiem tra nhanh toan bo he thong OpenShift sau khi khoi dong lai Laptop / PC
# Cach chay tren Laptop:
#   powershell -ExecutionPolicy Bypass -File docs\check-system-ready.ps1

$pcIp = "100.88.13.67"
Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host " KIEM TRA SUC KHOE HE THONG OPENSHIFT SAU KHI KHOI DONG LAI MAY" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan

# 1. Kiem tra ket noi mang Tailscale & Cong OpenShift tren may PC
Write-Host "`n[1/4] Kiem tra ket noi Tailscale toi may chu PC ($pcIp)..." -ForegroundColor Yellow
$apiTcp = New-Object System.Net.Sockets.TcpClient
$apiConnect = $apiTcp.BeginConnect($pcIp, 6443, $null, $null)
$apiOk = $apiConnect.AsyncWaitHandle.WaitOne(4000, $false) -and $apiTcp.Connected
$apiTcp.Close()

$httpsTcp = New-Object System.Net.Sockets.TcpClient
$httpsConnect = $httpsTcp.BeginConnect($pcIp, 443, $null, $null)
$httpsOk = $httpsConnect.AsyncWaitHandle.WaitOne(4000, $false) -and $httpsTcp.Connected
$httpsTcp.Close()

if (-not $apiOk) {
    Write-Host "  [LOI] Khong ket noi duoc cong 6443 tren $pcIp!" -ForegroundColor Red
    Write-Host "  -> Hay kiem tra tren may PC: (1) Tailscale da Connected chua, (2) Da chay 'crc start' chua, (3) Port forwarding da bat chua." -ForegroundColor Red
    exit 1
}
Write-Host "  [OK] Ket noi Tailscale thong suot (Port 6443: $apiOk, Port 443: $httpsOk)." -ForegroundColor Green

# 2. Kiem tra phien dang nhap oc & trang thai Node CRC
Write-Host "`n[2/4] Kiem tra phien dang nhap OpenShift & trang thai Node..." -ForegroundColor Yellow
$currentUser = oc whoami 2>$null
if ($LASTEXITCODE -ne 0 -or -not $currentUser) {
    Write-Host "  [CANH BAO] Phien dang nhap het han hoac API Server dang khoi dong. Hay chay: oc login https://api.crc.testing:6443 -u kubeadmin" -ForegroundColor Red
    exit 1
}
Write-Host "  [OK] Dang dang nhap voi tai khoan: $currentUser" -ForegroundColor Green
oc get nodes

# 3. Kiem tra Pods trong 2 Tenant
Write-Host "`n[3/4] Kiem tra trang thai cac Pod ung dung..." -ForegroundColor Yellow
Write-Host "  --- Project: tenant-gara ---" -ForegroundColor Cyan
oc get pods,hpa,pvc -n tenant-gara
Write-Host "`n  --- Project: tenant-demo ---" -ForegroundColor Cyan
oc get pods,resourcequota -n tenant-demo

# 4. Kiem tra truy cap thuc te HTTPS Website Gara
Write-Host "`n[4/4] Kiem tra phan hoi HTTPS Website Gara O to..." -ForegroundColor Yellow
$health = curl.exe -sk --max-time 8 "https://gara-web-route-tenant-gara.apps-crc.testing/healthz"
$services = curl.exe -sk --max-time 8 "https://gara-web-route-tenant-gara.apps-crc.testing/api/public/catalog/services"
if ($health -match '"status":"ok"' -and $services -match '"BD-50K"') {
    Write-Host "  [SAN SANG 100%] Website Frontend + Backend API + MySQL PVC deu hoat dong tot!" -ForegroundColor Green
    Write-Host "`n  -> Website Gara (.apps-crc) : https://gara-web-route-tenant-gara.apps-crc.testing" -ForegroundColor Green
    Write-Host "  -> Website Gara (nip.io)    : https://gara.$pcIp.nip.io" -ForegroundColor Green
    Write-Host "  -> Guest Demo (.apps-crc)   : https://guest-nginx-route-tenant-demo.apps-crc.testing" -ForegroundColor Green
    Write-Host "  -> Portfolio Web (nip.io)   : https://portfolio.$pcIp.nip.io" -ForegroundColor Green
    Write-Host "  -> OpenShift Web Console    : https://console-openshift-console.apps-crc.testing" -ForegroundColor Green
} else {
    Write-Host "  [DANG KHOI DONG] Cum moi bat nen cac Pod dang khoi dong (cho them 1-2 phut roi chay lai script nay)." -ForegroundColor Yellow
}
