# Run in PowerShell 7 on Windows. The administrator password is read locally, never passed in arguments.
[CmdletBinding()]
param(
    [string]$DatabaseHost = '127.0.0.1',
    [ValidateRange(1, 65535)][int]$DatabasePort = 3306,
    [ValidatePattern('^[A-Za-z][A-Za-z0-9_]{0,63}$')][string]$DatabaseName = 'cams',
    [string]$AdminUser = 'root',
    [string]$MySqlClient,
    [string]$ConfigFile,
    [string]$StatusFile
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$camsProject = Split-Path -Parent $PSScriptRoot
$camsConfigPath = if ($ConfigFile) { $ConfigFile } else { Join-Path $camsProject 'config/db.properties' }
$camsStatusPath = if ($StatusFile) { $StatusFile } else { Join-Path $camsProject 'config/local-setup-status.json' }
$camsJar = Join-Path $camsProject 'target/cams-jdbc.jar'
$camsAuthFile = $null
$camsSecurePassword = $null
$camsUtf8 = [System.Text.UTF8Encoding]::new($false)

function Set-PrivateFileAccess([string]$Path) {
    $identity = [System.Security.Principal.WindowsIdentity]::GetCurrent().User
    $acl = Get-Acl -LiteralPath $Path
    $acl.SetAccessRuleProtection($true, $false)
    foreach ($rule in @($acl.Access)) { [void]$acl.RemoveAccessRuleSpecific($rule) }
    $acl.SetOwner($identity)
    $acl.AddAccessRule([System.Security.AccessControl.FileSystemAccessRule]::new(
        $identity, [System.Security.AccessControl.FileSystemRights]::FullControl,
        [System.Security.AccessControl.AccessControlType]::Allow))
    Set-Acl -LiteralPath $Path -AclObject $acl
}

function Write-PrivateFile([string]$Path, [string]$Content) {
    [System.IO.File]::WriteAllText($Path, '', $camsUtf8)
    Set-PrivateFileAccess $Path
    [System.IO.File]::WriteAllText($Path, $Content, $camsUtf8)
}

function ConvertTo-MySqlOption([string]$Value) {
    return '"' + $Value.Replace('\', '\\').Replace('"', '\"').Replace("`r", '\r').Replace("`n", '\n') + '"'
}

function Invoke-DatabaseSql([string]$Sql) {
    $start = [System.Diagnostics.ProcessStartInfo]::new()
    $start.FileName = $MySqlClient
    foreach ($argument in @("--defaults-file=$camsAuthFile", '--protocol=TCP', '--batch',
            '--skip-column-names', '--default-character-set=utf8mb4', '--connect-timeout=5')) {
        [void]$start.ArgumentList.Add($argument)
    }
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    $start.StandardInputEncoding = $camsUtf8
    $start.StandardOutputEncoding = $camsUtf8
    $start.StandardErrorEncoding = $camsUtf8
    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $start
    try {
        [void]$process.Start()
        $outputTask = $process.StandardOutput.ReadToEndAsync()
        $errorTask = $process.StandardError.ReadToEndAsync()
        $process.StandardInput.WriteLine($Sql)
        $process.StandardInput.Close()
        $process.WaitForExit()
        $output = $outputTask.GetAwaiter().GetResult()
        $errorText = $errorTask.GetAwaiter().GetResult()
        if ($process.ExitCode -ne 0) {
            if ($errorText -match 'ERROR 1045') {
                throw 'MySQL 管理员认证失败，请确认本机输入的账号与密码。'
            }
            if ($errorText -match 'ERROR 200[23]') {
                throw '无法连接 MySQL，请检查服务状态、地址和端口。'
            }
            # Do not echo raw SQL errors: CREATE USER statements contain the generated application password.
            $code = if ($errorText -match 'ERROR ([0-9]+)') { $Matches[1] } else { '未知' }
            throw "数据库管理操作失败（错误码 $code）。未输出 SQL 或凭据。"
        }
        return $output.Trim()
    } finally { $process.Dispose() }
}

function Read-ProjectSql([string]$Name) {
    $file = Join-Path (Split-Path -Parent (Split-Path -Parent $camsProject)) ('04_数据库实现/' + $Name)
    # Keep the original submission scripts unchanged; use the database selected by this setup command.
    $lines = [System.IO.File]::ReadAllLines($file, $camsUtf8) |
        Where-Object { $_ -notmatch '^\s*(CREATE DATABASE\b|USE\s)' }
    return ($lines -join "`n")
}

try {
    Write-Host 'CAMS 本机配置：保留现有数据，不修改 MySQL 管理员密码。'
    if ($PSVersionTable.PSVersion.Major -lt 7) { throw '请用 PowerShell 7 运行此脚本（pwsh）。' }
    if ($DatabaseHost -match '[\r\n]' -or $AdminUser -match '[\r\n]') { throw '地址或账号格式无效。' }
    if (Test-Path -LiteralPath $camsConfigPath) {
        & java -jar $camsJar --config $camsConfigPath --check
        if ($LASTEXITCODE -eq 0) {
            Write-Host '已有本地配置可用，无需重新配置。'
            exit 0
        }
        throw '已有本地配置未通过连接检查。为避免覆盖，已停止；请先检查现有配置。'
    }
    if (-not (Test-Path -LiteralPath $camsJar)) { throw '请先在项目目录执行 mvn package。' }
    if ([string]::IsNullOrEmpty($MySqlClient)) {
        $command = Get-Command mysql.exe -ErrorAction SilentlyContinue
        if ($command) { $MySqlClient = $command.Source }
        else {
            $service = Get-CimInstance Win32_Service | Where-Object {
                $_.PathName -match 'mysqld\.exe' -and $_.State -eq 'Running'
            } | Select-Object -First 1
            if ($service -and $service.PathName -match '^"([^"]*mysqld\.exe)"') {
                $MySqlClient = Join-Path (Split-Path -Parent $Matches[1]) 'mysql.exe'
            }
        }
    }
    if (-not $MySqlClient -or -not (Test-Path -LiteralPath $MySqlClient)) {
        throw '未找到 MySQL 客户端，请通过 -MySqlClient 指定 mysql.exe 路径。'
    }
    $camsAuthFile = Join-Path ([System.IO.Path]::GetTempPath()) ('cams-setup-' + [guid]::NewGuid().ToString('N') + '.cnf')
    $camsSecurePassword = Read-Host "请输入 MySQL 管理员 $AdminUser 的密码（不显示，不上传）" -AsSecureString
    $camsPointer = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($camsSecurePassword)
    try {
        $camsPlainPassword = [System.Runtime.InteropServices.Marshal]::PtrToStringBSTR($camsPointer)
        $camsOptions = @('[client]', ('host=' + (ConvertTo-MySqlOption $DatabaseHost)),
            ('port=' + $DatabasePort), ('user=' + (ConvertTo-MySqlOption $AdminUser)),
            ('password=' + (ConvertTo-MySqlOption $camsPlainPassword))) -join "`n"
        Write-PrivateFile $camsAuthFile $camsOptions
    } finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($camsPointer)
        $camsPlainPassword = $null
        $camsOptions = $null
    }
    $camsVersion = Invoke-DatabaseSql 'SELECT VERSION();'
    Write-Host "管理员连接成功，MySQL $camsVersion。"
    $camsTableNames = Invoke-DatabaseSql "SELECT table_name FROM information_schema.tables WHERE table_schema = '$DatabaseName';"
    $camsTables = @($camsTableNames -split '\r?\n' | Where-Object { $_ })
    $camsExpected = @('student', 'teacher', 'course', 'teaching_class', 'enrollment')
    $camsCoreCount = @($camsTables | Where-Object { $_ -in $camsExpected }).Count
    if ($camsTables.Count -gt 0 -and $camsCoreCount -ne 5) {
        throw '目标库已包含其他表或部分 CAMS 表，为避免覆盖已停止。请选择一个空库名。'
    }
    if ($camsCoreCount -eq 0) {
        [void](Invoke-DatabaseSql "CREATE DATABASE IF NOT EXISTS ``$DatabaseName`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;")
        [void](Invoke-DatabaseSql ("USE ``$DatabaseName``;`n" + (Read-ProjectSql 'create_tables.sql')))
        Write-Host '五张业务表已创建。'
    } else { Write-Host '检测到已有五张业务表，保留原表。' }
    $camsPreflight = @(
        'SELECT student_no, student_name, admission_year FROM student LIMIT 0;',
        'SELECT teacher_no, teacher_name FROM teacher LIMIT 0;',
        'SELECT course_no, course_name, credits FROM course LIMIT 0;',
        'SELECT class_id, course_no, teacher_no, term_code, section_no, capacity FROM teaching_class LIMIT 0;',
        'SELECT student_no, class_id, enrolled_at, score FROM enrollment LIMIT 0;'
    ) -join "`n"
    [void](Invoke-DatabaseSql ("USE ``$DatabaseName``;`n" + $camsPreflight))
    $camsCounts = foreach ($table in $camsExpected) {
        [long](Invoke-DatabaseSql "SELECT COUNT(*) FROM ``$DatabaseName``.``$table``;")
    }
    if (@($camsCounts | Where-Object { $_ -gt 0 }).Count -eq 0) {
        [void](Invoke-DatabaseSql ("USE ``$DatabaseName``;`n" + (Read-ProjectSql 'insert_data.sql')))
        Write-Host '空库已导入课程演示数据。'
    } else { Write-Host '检测到现有业务数据，不重复导入或修改。' }
    $camsAppUser = 'cams_app_' + [guid]::NewGuid().ToString('N').Substring(0, 12)
    $camsRandom = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $camsBytes = [byte[]]::new(32)
        $camsRandom.GetBytes($camsBytes)
        $camsAppPassword = [Convert]::ToBase64String($camsBytes).TrimEnd('=').Replace('+', '-').Replace('/', '_') + 'Aa9!'
    } finally { $camsRandom.Dispose() }
    [void](Invoke-DatabaseSql "CREATE USER '$camsAppUser'@'localhost' IDENTIFIED BY '$camsAppPassword'; GRANT SELECT, INSERT, UPDATE, DELETE ON ``$DatabaseName``.* TO '$camsAppUser'@'localhost';")
    $camsUrl = "jdbc:mysql://${DatabaseHost}:$DatabasePort/${DatabaseName}?sslMode=PREFERRED&connectionTimeZone=LOCAL"
    $camsSettings = @('# Local credentials. Ignored by Git. Accessible only to the current Windows user.',
        ('db.url=' + $camsUrl), ('db.user=' + $camsAppUser), ('db.password=' + $camsAppPassword),
        'db.connectTimeout=5000', 'db.socketTimeout=15000') -join "`n"
    Write-PrivateFile $camsConfigPath $camsSettings
    $camsSettings = $null
    $camsAppPassword = $null
    & java -jar $camsJar --config $camsConfigPath --check
    if ($LASTEXITCODE -ne 0) { throw '运行账号连接检查失败，请检查终端中的 CAMS_DB_* 覆盖变量。' }
    $camsStatus = [ordered]@{ status = 'ready'; database = $DatabaseName; host = $DatabaseHost;
        port = $DatabasePort; user = $camsAppUser; mysqlVersion = $camsVersion }
    [System.IO.File]::WriteAllText($camsStatusPath, ($camsStatus | ConvertTo-Json), $camsUtf8)
    Write-Host '配置完成。可双击项目目录中的 run.cmd 启动。' -ForegroundColor Green
} catch {
    [System.IO.File]::WriteAllText($camsStatusPath,
        (@{ status = 'failed'; message = $_.Exception.Message } | ConvertTo-Json), $camsUtf8)
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
} finally {
    # Clear the administrator credential file even if setup fails; leave no root password on disk.
    if ($camsAuthFile -and (Test-Path -LiteralPath $camsAuthFile)) {
        [System.IO.File]::WriteAllText($camsAuthFile, '# Credential cleared after local setup.', $camsUtf8)
    }
    if ($null -ne $camsSecurePassword) { $camsSecurePassword.Dispose() }
}
