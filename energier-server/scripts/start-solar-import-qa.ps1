param(
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$DataDirectory = (Join-Path $env:LOCALAPPDATA 'Temp/opencode'),
    [int]$Port = 8081
)
$ErrorActionPreference = 'Stop'
if (-not $JavaHome) {
    $jdk = Get-ChildItem (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '21\.' } | Select-Object -First 1
    if ($jdk) { $JavaHome = $jdk.FullName }
}
if (-not $JavaHome) { throw 'Set JAVA_HOME to JDK 17/21, or pass -JavaHome.' }
$env:JAVA_HOME = $JavaHome
[System.IO.Directory]::CreateDirectory($DataDirectory) | Out-Null
$database = (Join-Path $DataDirectory 'solar-import-qa-db').Replace('\', '/')
# Never read the project's real local database credentials.
$env:SPRING_CONFIG_IMPORT = 'optional:file:./no-solar-qa-local-config.yml'
$env:SPRING_DATASOURCE_URL = "jdbc:h2:file:$database;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;NON_KEYWORDS=VALUE"
$env:SPRING_DATASOURCE_DRIVER_CLASS_NAME = 'org.h2.Driver'
$env:SPRING_DATASOURCE_USERNAME = 'sa'
$env:SPRING_DATASOURCE_PASSWORD = 'local-solar-qa-only'
$env:SPRING_JPA_DATABASE = 'H2'
$env:SPRING_JPA_DATABASE_PLATFORM = 'org.hibernate.dialect.H2Dialect'
$env:SPRING_JPA_SHOW_SQL = 'false'
# Test-only signing material, never use it on a real deployment.
$env:JWT_SECRET = 'c29sYXItaW1wb3J0LXFhLWxvY2FsLW9ubHktbm90LXByb2R1Y3Rpb24='
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = [string]$Port
Push-Location (Split-Path $PSScriptRoot -Parent)
try { & .\gradlew.bat -I (Join-Path $PSScriptRoot 'solar-qa.init.gradle') solarQaServer --console=plain }
finally { Pop-Location }
