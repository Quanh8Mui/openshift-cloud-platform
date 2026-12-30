param(
    [Parameter(Mandatory = $true, HelpMessage = "Ten tai khoan moi (vi du: dev-shop)")]
    [string]$Username,

    [Parameter(Mandatory = $true, HelpMessage = "Mat khau (vi du: Shop@2026)")]
    [string]$Password,

    [Parameter(Mandatory = $false, HelpMessage = "Ten Project rieng muon tao va cap quyen edit (tuy chon, vi du: tenant-shop)")]
    [string]$Project = ""
)

$ErrorActionPreference = "Stop"

Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host " TAO / CAP NHAT TAI KHOAN NGUOI THUE TRONG HTPASSWD_PROVIDER" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan

# 1. Kiem tra quyen kubeadmin tren oc CLI
$currentUser = (oc whoami 2>$null)
if ($currentUser -ne "kubeadmin") {
    Write-Host "[LOI] Hien tai oc CLI dang dang nhap la '$currentUser'." -ForegroundColor Red
    Write-Host "Hay dang nhap quyen kubeadmin truoc khi tao user:" -ForegroundColor Yellow
    Write-Host "  oc login https://api.crc.testing:6443 -u kubeadmin -p 4IzBF-bIjuj-MktMP-QNLt5" -ForegroundColor Yellow
    exit 1
}

# 2. Sinh ma bam bcrypt ($2y$...) chuan OpenShift HTPasswd
Write-Host "`n[1/3] Dang ma hoa mat khau chuan bcrypt cho user '$Username'..." -ForegroundColor Yellow
$oauthPod = oc get pods -n openshift-authentication --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}'
$rawHash = ($Password | oc exec -i -n openshift-authentication $oauthPod -- python3 -c "import sys,crypt; print(crypt.crypt(sys.stdin.read().strip(), crypt.mksalt(crypt.METHOD_BLOWFISH, rounds=1024)))").Trim()
$bcryptHash = '$2y$' + $rawHash.Substring(4)

if (-not $bcryptHash.StartsWith('$2y$')) {
    throw "Khong tao duoc ma bam bcrypt hop le: $bcryptHash"
}
$newEntry = "${Username}:${bcryptHash}"
Write-Host "  [OK] Da sinh ma bam bcrypt thanh cong." -ForegroundColor Green

# 3. Cap nhat Secret htpass-secret trong openshift-config (giu nguyen cac user cu)
Write-Host "`n[2/3] Dang cap nhat Secret 'htpass-secret' trong openshift-config..." -ForegroundColor Yellow
$b64 = oc get secret htpass-secret -n openshift-config -o jsonpath='{.data.htpasswd}'
$existingText = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64)).Trim()
$lines = @()
$replaced = $false

foreach ($line in ($existingText -split "`r?`n")) {
    if ([string]::IsNullOrWhiteSpace($line)) { continue }
    if ($line.StartsWith("${Username}:")) {
        $lines += $newEntry
        $replaced = $true
    } else {
        $lines += $line
    }
}
if (-not $replaced) {
    $lines += $newEntry
}

$finalContent = ($lines -join "`n") + "`n"
$updatedB64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($finalContent))
$patchJson = "{`"data`":{`"htpasswd`":`"$updatedB64`"}}"
$tmpPatch = [System.IO.Path]::GetTempFileName()
[System.IO.File]::WriteAllText($tmpPatch, $patchJson)
oc patch secret htpass-secret -n openshift-config --type=merge --patch-file="$tmpPatch" | Out-Null
Remove-Item $tmpPatch -Force -ErrorAction SilentlyContinue

if ($replaced) {
    Write-Host "  [OK] Da cap nhat mat khau moi cho user '$Username'." -ForegroundColor Green
} else {
    Write-Host "  [OK] Da them user moi '$Username' vao htpasswd_provider." -ForegroundColor Green
}

# 4. Tuy chon tao Project va gan quyen edit (RBAC)
if (-not [string]::IsNullOrWhiteSpace($Project)) {
    Write-Host "`n[3/3] Dang thiet lap Project '$Project' va gan quyen 'edit' cho '$Username'..." -ForegroundColor Yellow
    $projExists = oc get project $Project --ignore-not-found -o name
    if (-not $projExists) {
        oc adm new-project $Project --display-name="Tenant Space - $Project" | Out-Null
        Write-Host "  [OK] Da tao Project moi '$Project'." -ForegroundColor Green
    } else {
        Write-Host "  [INFO] Project '$Project' da ton tai, giu nguyen Project." -ForegroundColor Cyan
    }
    oc adm policy add-role-to-user edit $Username -n $Project | Out-Null
    Write-Host "  [OK] Da cap quyen 'edit' cho '$Username' tren Project '$Project'." -ForegroundColor Green
} else {
    Write-Host "`n[3/3] Bo qua buoc gan Project (chua truyen tham so -Project)." -ForegroundColor Cyan
}

Write-Host "`n==================================================================" -ForegroundColor Green
Write-Host " HOAN TAT! Doi khoang 15-20 giay de OpenShift OAuth dong bo." -ForegroundColor Green
Write-Host "  -> Cong dang nhap Web Console : htpasswd_provider" -ForegroundColor Green
Write-Host "  -> Tai khoan                  : $Username" -ForegroundColor Green
Write-Host "  -> Mat khau                   : $Password" -ForegroundColor Green
if ($Project) {
    Write-Host "  -> Project duoc phan quyen    : $Project (Role: edit)" -ForegroundColor Green
}
Write-Host "==================================================================" -ForegroundColor Green
