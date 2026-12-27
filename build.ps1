<#
  build.ps1 - Builds Enterprise IT Service & Operations Management System (EITSOM)
  Pure HTML + CSS + JavaScript + Java Servlets + JDBC + MySQL (Tomcat 10.1.63).
  NO JSP, NO Spring Boot, NO Hibernate, NO Maven.

  Steps:
    1. Compiles all Java sources (--release 17) -> build\classes
    2. Copies src\main\java\db.properties -> build\classes\db.properties
    3. Packages src\main\webapp\ + build\classes\ -> dist\Enterprise_IT_Service_Management_System.war
    4. Optionally copies WAR to Tomcat webapps (-DeployToTomcat)
#>

param(
    [string]$TomcatHome = "C:\tools and software\apache-tomcat-10.1.63-windows-x64\apache-tomcat-10.1.63",
    [string]$JavaHome = "C:\Program Files\Java\jdk-21.0.11",
    [switch]$DeployToTomcat
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectRoot

$Javac = Join-Path $JavaHome "bin\javac.exe"
$JarTool = Join-Path $JavaHome "bin\jar.exe"
$ServletApi = Join-Path $TomcatHome "lib\servlet-api.jar"
$MysqlJar = Join-Path $ProjectRoot "src\main\webapp\WEB-INF\lib\mysql-connector-j-8.3.0.jar"
$ClassesDir = Join-Path $ProjectRoot "build\classes"
$DistDir = Join-Path $ProjectRoot "dist"
$WarStage = Join-Path $DistDir "war_stage"
$WarFile = Join-Path $DistDir "Enterprise_IT_Service_Management_System.war"

if (!(Test-Path $Javac)) { throw "javac not found at $Javac. Pass -JavaHome <path>." }
if (!(Test-Path $ServletApi)) { throw "servlet-api.jar not found at $ServletApi. Pass -TomcatHome <path>." }
if (!(Test-Path $MysqlJar)) { throw "mysql-connector-j-8.3.0.jar not found at $MysqlJar." }

Write-Host "[1/3] Compiling Java backend (--release 17, Servlets + JDBC)..." -ForegroundColor Cyan
if (Test-Path $ClassesDir) { Remove-Item $ClassesDir -Recurse -Force }
New-Item -ItemType Directory -Path $ClassesDir -Force | Out-Null

$JavaSources = Get-ChildItem -Path "src\main\java" -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName
& $Javac --release 17 -encoding UTF-8 -cp "$ServletApi;$MysqlJar" -d $ClassesDir $JavaSources
if ($LASTEXITCODE -ne 0) { throw "Java compilation failed." }
Copy-Item "src\main\java\db.properties" "$ClassesDir\db.properties" -Force
Write-Host "      Compiled $($JavaSources.Count) Java source files." -ForegroundColor Green

Write-Host "[2/3] Packaging WAR archive (HTML/CSS/JS + compiled Servlets)..." -ForegroundColor Cyan
if (Test-Path $WarStage) { Remove-Item $WarStage -Recurse -Force }
New-Item -ItemType Directory -Path "$WarStage\WEB-INF\classes" -Force | Out-Null
Copy-Item "src\main\webapp\*" $WarStage -Recurse -Force
Copy-Item "$ClassesDir\*" "$WarStage\WEB-INF\classes" -Recurse -Force
# Exclude old leftover Vite React bundle directory if present
$oldAssets = Join-Path $WarStage "assets"
if (Test-Path $oldAssets) { Remove-Item $oldAssets -Recurse -Force }
& $JarTool -cf $WarFile -C $WarStage .
if ($LASTEXITCODE -ne 0) { throw "WAR packaging failed." }
Remove-Item $WarStage -Recurse -Force
Write-Host "      Created $WarFile" -ForegroundColor Green

if ($DeployToTomcat) {
    Write-Host "[3/3] Deploying WAR to Tomcat webapps..." -ForegroundColor Cyan
    $Webapps = Join-Path $TomcatHome "webapps"
    Copy-Item $WarFile $Webapps -Force
    Write-Host "      Deployed to $Webapps\Enterprise_IT_Service_Management_System.war" -ForegroundColor Green
} else {
    Write-Host "[3/3] Done! Refresh project (F5) in Eclipse and restart Tomcat 10.1." -ForegroundColor Green
}
