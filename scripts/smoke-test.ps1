<#
    Kiem thu toan bo endpoint cua phan-mem-cham-cong tren database that.

    Cach chay (mo PowerShell tai D:\phan-mem-cham-cong):
        .\scripts\smoke-test.ps1

    Tuy chon:
        .\scripts\smoke-test.ps1 -Year 2026 -Month 8
        .\scripts\smoke-test.ps1 -ReadOnly          # chi goi GET, khong ghi gi
        .\scripts\smoke-test.ps1 -BaseUrl http://localhost:8080

    Yeu cau: ung dung dang chay va ket noi duoc database.
    File nay CO Y viet khong dau de chay dung tren ca PowerShell 5.1 lan 7.
#>

[CmdletBinding()]
param(
    [string] $BaseUrl  = "http://localhost:8080",
    [string] $Username = "admin",
    [string] $Password = "Admin@123",
    [int]    $Year     = 2026,
    [int]    $Month    = 8,
    # Thang dung rieng de thu endpoint chot ky, tranh khoa nham thang dang lam viec.
    [int]    $LockMonth = 12,
    [switch] $ReadOnly
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$script:Results = New-Object System.Collections.ArrayList
$script:Token   = $null
$PeriodKey      = "{0:0000}-{1:00}" -f $Year, $Month

# ---------------------------------------------------------------- helpers

function Write-Section([string] $Title) {
    Write-Host ""
    Write-Host ("== " + $Title) -ForegroundColor Cyan
}

function Read-ErrorBody($ErrorRecord) {
    # PowerShell 7 dat than loi o ErrorDetails; 5.1 phai doc tu stream.
    if ($ErrorRecord.ErrorDetails -and $ErrorRecord.ErrorDetails.Message) {
        return $ErrorRecord.ErrorDetails.Message
    }
    try {
        $stream = $ErrorRecord.Exception.Response.GetResponseStream()
        $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
        return $reader.ReadToEnd()
    } catch {
        return ""
    }
}

function Invoke-Api {
    <#
        Goi mot endpoint va ghi ket qua vao bang tong ket.
        -Expect: danh sach ma HTTP duoc coi la DUNG cho ca nay.
        Tra ve object da parse tu JSON (hoac $null) de cac buoc sau dung tiep.
    #>
    param(
        [string]   $Name,
        [string]   $Method,
        [string]   $Path,
        [hashtable]$Body,
        [int[]]    $Expect = @(200),
        [switch]   $NoAuth,
        [string]   $Note = "",
        [int]      $TimeoutSec = 600
    )

    $uri     = $BaseUrl + $Path
    $headers = @{}
    if (-not $NoAuth -and $script:Token) {
        $headers["Authorization"] = "Bearer " + $script:Token
    }

    $reqArgs = @{
        Method          = $Method
        Uri             = $uri
        Headers         = $headers
        TimeoutSec      = $TimeoutSec
        UseBasicParsing = $true
    }
    if ($null -ne $Body) {
        $reqArgs["Body"]        = ($Body | ConvertTo-Json -Depth 8 -Compress)
        $reqArgs["ContentType"] = "application/json; charset=utf-8"
    }

    $code = -1
    $raw  = ""
    $ms   = 0
    $sw   = [System.Diagnostics.Stopwatch]::StartNew()
    try {
        $resp = Invoke-WebRequest @reqArgs
        $code = [int] $resp.StatusCode
        $raw  = $resp.Content
    } catch {
        if ($_.Exception.Response) {
            try { $code = [int] $_.Exception.Response.StatusCode } catch { $code = -1 }
            $raw = Read-ErrorBody $_
        } else {
            $raw = $_.Exception.Message
        }
    }
    $sw.Stop()
    $ms = [int] $sw.ElapsedMilliseconds

    $ok     = $Expect -contains $code
    $parsed = $null
    if ($raw) { try { $parsed = $raw | ConvertFrom-Json } catch { } }

    $excerpt = ($raw -replace "\s+", " ")
    if ($excerpt.Length -gt 160) { $excerpt = $excerpt.Substring(0, 160) + "..." }

    [void] $script:Results.Add([pscustomobject]@{
        Ket_qua = $(if ($ok) { "PASS" } else { "FAIL" })
        Ma      = $code
        Cho_doi = ($Expect -join "/")
        Method  = $Method
        Endpoint= $Path
        Ms      = $ms
        Ghi_chu = $Note
        Than    = $excerpt
    })

    $color = $(if ($ok) { "Green" } else { "Red" })
    $line  = "   {0,-4} {1,3}  {2,-6} {3}" -f $(if ($ok) { "PASS" } else { "FAIL" }), $code, $Method, $Path
    Write-Host $line -ForegroundColor $color
    if (-not $ok -and $excerpt) { Write-Host ("        -> " + $excerpt) -ForegroundColor DarkGray }

    return $parsed
}

# ---------------------------------------------------------------- 0. tien kiem

Write-Host ""
Write-Host "Kiem thu API phan-mem-cham-cong" -ForegroundColor White
Write-Host ("   dich       : " + $BaseUrl)
Write-Host ("   ky du lieu : " + $PeriodKey)
Write-Host ("   che do     : " + $(if ($ReadOnly) { "CHI DOC" } else { "DOC + GHI (khong chay simulation)" }))
Write-Host ("   PowerShell : " + $PSVersionTable.PSVersion)

Write-Section "0. Tien kiem"
$health = Invoke-Api -Name "health" -Method GET -Path "/actuator/health" -NoAuth `
                     -Note "ung dung con song khong"
if ($null -eq $health) {
    Write-Host ""
    Write-Host "Khong goi duoc $BaseUrl. Ung dung chua chay?" -ForegroundColor Red
    Write-Host "Khoi dong bang: mvn spring-boot:run" -ForegroundColor Yellow
    exit 2
}

# ---------------------------------------------------------------- 1. xac thuc

Write-Section "1. Xac thuc"

$login = Invoke-Api -Name "login" -Method POST -Path "/api/v1/auth/login" -NoAuth `
                    -Body @{ username = $Username; password = $Password; deviceInfo = "smoke-test" }
if ($null -eq $login -or -not $login.accessToken) {
    Write-Host ""
    Write-Host "Dang nhap that bai - dung tai day, cac buoc sau vo nghia." -ForegroundColor Red
    exit 3
}
$script:Token = $login.accessToken
$refreshToken = $login.refreshToken

$me = Invoke-Api -Name "me" -Method GET -Path "/api/v1/auth/me"
$myEmployeeId = $null
if ($me) { $myEmployeeId = $me.employeeId }

# Sai mat khau phai bi tu choi - kiem tra chinh duong tho.
Invoke-Api -Name "login sai" -Method POST -Path "/api/v1/auth/login" -NoAuth -Expect @(401) `
           -Body @{ username = $Username; password = "sai-mat-khau-hoan-toan" } `
           -Note "phai tu choi" | Out-Null

# Khong co token phai bi chan.
Invoke-Api -Name "khong token" -Method GET -Path "/api/v1/employee" -NoAuth -Expect @(401, 403) `
           -Note "phai chan" | Out-Null

# ---------------------------------------------------------------- 2. nhan vien

Write-Section "2. Nhan vien"

$page = Invoke-Api -Name "ds nhan vien" -Method GET -Path "/api/v1/employee?page=0&size=5"
$firstEmployeeId = $null
if ($page -and $page.data -and $page.data.Count -gt 0) {
    $firstEmployeeId = $page.data[0].id
}

Invoke-Api -Name "loc theo tu khoa" -Method GET -Path "/api/v1/employee?page=0&size=5&keyword=a&active=true" | Out-Null

if ($firstEmployeeId) {
    Invoke-Api -Name "chi tiet nv" -Method GET -Path ("/api/v1/employee/" + $firstEmployeeId) | Out-Null
} else {
    Write-Host "   BO QUA chi tiet nhan vien - danh sach rong" -ForegroundColor Yellow
}

Invoke-Api -Name "nv khong ton tai" -Method GET -Path "/api/v1/employee/99999999" -Expect @(404) `
           -Note "phai 404" | Out-Null

if (-not $ReadOnly) {
    $stamp = Get-Date -Format "MMddHHmmss"
    $newCode = "ST" + $stamp
    Invoke-Api -Name "tao nhan vien" -Method POST -Path "/api/v1/employee" -Expect @(201) `
               -Body @{
                   employeeCode = $newCode
                   fullName     = "Nhan vien kiem thu " + $stamp
                   gender       = "MALE"
                   hireDate     = "2026-01-01"
               } -Note ("ma " + $newCode) | Out-Null

    Invoke-Api -Name "than rong" -Method POST -Path "/api/v1/employee" -Expect @(400, 422) `
               -Body @{} -Note "phai bao thieu truong" | Out-Null
}

# ---------------------------------------------------------------- 3. bang cong

Write-Section "3. Bang cong"

$from = "{0:0000}-{1:00}-01" -f $Year, $Month
$to   = (Get-Date -Year $Year -Month $Month -Day 1).AddMonths(1).AddDays(-1).ToString("yyyy-MM-dd")

if ($firstEmployeeId) {
    Invoke-Api -Name "cong theo ngay" -Method GET `
               -Path ("/api/v1/timesheet/daily?employeeId=" + $firstEmployeeId + "&from=" + $from + "&to=" + $to) | Out-Null
}

# Tai khoan admin thuong khong gan ho so nhan vien -> 404 la DUNG.
$meExpect = @(200)
$meNote   = "tai khoan co gan nhan vien"
if (-not $myEmployeeId) { $meExpect = @(404); $meNote = "admin khong gan nhan vien -> 404 la dung" }
Invoke-Api -Name "cong cua toi" -Method GET -Expect $meExpect -Note $meNote `
           -Path ("/api/v1/timesheet/daily/me?from=" + $from + "&to=" + $to) | Out-Null

Invoke-Api -Name "vi pham" -Method GET `
           -Path ("/api/v1/timesheet/violations?from=" + $from + "&to=" + $to) | Out-Null

if (-not $ReadOnly -and $firstEmployeeId) {
    Invoke-Api -Name "tinh lai cong" -Method POST -Path "/api/v1/timesheet/_recalculate" `
               -Body @{ employeeIds = @($firstEmployeeId); from = $from; to = $to } | Out-Null
}

# ---------------------------------------------------------------- 4. job

Write-Section "4. Nhat ky job"

$jobs = Invoke-Api -Name "ds job" -Method GET -Path "/api/v1/job?page=0&size=5"
$firstJobId = $null
if ($jobs -and $jobs.data -and $jobs.data.Count -gt 0) { $firstJobId = $jobs.data[0].id }

Invoke-Api -Name "loc job theo trang thai" -Method GET -Path "/api/v1/job?page=0&size=5&status=SUCCESS" `
           -Note "loc bang enum - cho nay tung 500" | Out-Null

if ($firstJobId) {
    Invoke-Api -Name "chi tiet job" -Method GET -Path ("/api/v1/job/" + $firstJobId) | Out-Null
} else {
    Write-Host "   BO QUA chi tiet job - nhat ky rong" -ForegroundColor Yellow
}

# ---------------------------------------------------------------- 5. chay job

if (-not $ReadOnly) {
    Write-Section "5. Chay job (ghi that)"

    Invoke-Api -Name "tinh cong hang loat" -Method POST -Path "/api/v1/job/_recalculate-attendance" `
               -Body @{ from = $from; to = $to } | Out-Null

    Invoke-Api -Name "tong hop bang cong" -Method POST -Path "/api/v1/job/_build-timesheet-summary" `
               -Body @{ year = $Year; month = $Month } | Out-Null

    Invoke-Api -Name "tinh luong" -Method POST -Path "/api/v1/job/_calculate-payroll" `
               -Body @{ year = $Year; month = $Month } | Out-Null

    Invoke-Api -Name "dung bao cao thang" -Method POST -Path "/api/v1/job/_build-report" `
               -Body @{ year = $Year; month = $Month } | Out-Null

    Invoke-Api -Name "dung bao cao nam" -Method POST -Path "/api/v1/job/_build-report" `
               -Body @{ year = $Year } -Note "bo trong month = ca nam" | Out-Null

    Invoke-Api -Name "thieu month" -Method POST -Path "/api/v1/job/_build-timesheet-summary" `
               -Expect @(400, 422) -Body @{ year = $Year } -Note "phai doi month" | Out-Null

    Invoke-Api -Name "chuoi ca thang" -Method POST -Path "/api/v1/job/_run-month-pipeline" `
               -Body @{ year = $Year; month = $Month } -Note "nang, co the lau" | Out-Null

    Invoke-Api -Name "chot ky" -Method POST -Path "/api/v1/job/_lock-timesheet-period" `
               -Body @{ year = $Year; month = $LockMonth } `
               -Note ("chot thang " + $LockMonth + " - CO Y tranh thang dang lam viec") | Out-Null
} else {
    Write-Section "5. Chay job - BO QUA (che do chi doc)"
}

# ---------------------------------------------------------------- 6. bao cao

Write-Section "6. Bao cao"

Invoke-Api -Name "bc chuyen can" -Method GET `
           -Path ("/api/v1/report/attendance?page=0&size=10&periodType=MONTH&periodKey=" + $PeriodKey) `
           -Note "loc bang enum" | Out-Null

Invoke-Api -Name "bc luong" -Method GET `
           -Path ("/api/v1/report/payroll?page=0&size=10&periodType=MONTH&periodKey=" + $PeriodKey) | Out-Null

Invoke-Api -Name "bc theo cap cong ty" -Method GET `
           -Path ("/api/v1/report/attendance?page=0&size=10&scopeType=COMPANY&periodType=MONTH&periodKey=" + $PeriodKey) | Out-Null

Invoke-Api -Name "chuyen can cong ty" -Method GET `
           -Path ("/api/v1/report/attendance/company/" + $PeriodKey) | Out-Null

Invoke-Api -Name "luong cong ty" -Method GET `
           -Path ("/api/v1/report/payroll/company/" + $PeriodKey) | Out-Null

Invoke-Api -Name "chuyen can phong ban" -Method GET `
           -Path ("/api/v1/report/attendance/department/" + $PeriodKey) | Out-Null

Invoke-Api -Name "bang xep hang di muon" -Method GET `
           -Path ("/api/v1/report/attendance/late-ranking/" + $PeriodKey + "?page=0&size=10") `
           -Note "cho nay tung 500 vi @Query loc enum" | Out-Null

Invoke-Api -Name "ky khong ton tai" -Method GET -Expect @(404) `
           -Path "/api/v1/report/attendance/company/1900-01" -Note "phai 404" | Out-Null

# ---------------------------------------------------------------- 7. dang xuat

Write-Section "7. Dang xuat"

if (-not $ReadOnly -and $refreshToken) {
    $refreshed = Invoke-Api -Name "lam moi token" -Method POST -Path "/api/v1/auth/refresh" -NoAuth `
                            -Body @{ refreshToken = $refreshToken }
    if ($refreshed -and $refreshed.refreshToken) { $refreshToken = $refreshed.refreshToken }
    if ($refreshed -and $refreshed.accessToken)  { $script:Token = $refreshed.accessToken }

    Invoke-Api -Name "dang xuat" -Method POST -Path "/api/v1/auth/logout" -Expect @(200, 204) `
               -Body @{ refreshToken = $refreshToken } | Out-Null

    Invoke-Api -Name "dang xuat tat ca" -Method POST -Path "/api/v1/auth/logout-all" -Expect @(200, 204) | Out-Null
} else {
    Write-Host "   BO QUA - che do chi doc" -ForegroundColor Yellow
}

# ---------------------------------------------------------------- tong ket

Write-Host ""
Write-Host "================================================================" -ForegroundColor White
$script:Results | Format-Table Ket_qua, Ma, Cho_doi, Method, Endpoint, Ms, Ghi_chu -AutoSize

$pass = @($script:Results | Where-Object { $_.Ket_qua -eq "PASS" }).Count
$fail = @($script:Results | Where-Object { $_.Ket_qua -eq "FAIL" }).Count

Write-Host "================================================================" -ForegroundColor White
Write-Host ("TONG KET:  pass=" + $pass + "  fail=" + $fail + "  / " + $script:Results.Count + " ca") `
           -ForegroundColor $(if ($fail -eq 0) { "Green" } else { "Red" })

if ($fail -gt 0) {
    Write-Host ""
    Write-Host "Cac ca that bai:" -ForegroundColor Red
    $script:Results | Where-Object { $_.Ket_qua -eq "FAIL" } |
        ForEach-Object {
            Write-Host ("  " + $_.Method + " " + $_.Endpoint + "  -> " + $_.Ma + " (cho doi " + $_.Cho_doi + ")") -ForegroundColor Red
            if ($_.Than) { Write-Host ("      " + $_.Than) -ForegroundColor DarkGray }
        }
}
Write-Host "================================================================" -ForegroundColor White

exit $(if ($fail -eq 0) { 0 } else { 1 })
