
# Moyeotalk Windows Build Script

$ErrorActionPreference = "Stop"

# Move to project directory
Set-Location $PSScriptRoot

Write-Host "================================" -ForegroundColor Cyan
Write-Host "       MOYEOTALK BUILD"
Write-Host "================================" -ForegroundColor Cyan

# Create output directory
New-Item -ItemType Directory -Force -Path "bin" | Out-Null

# Find Java source files
$sources = @(Get-ChildItem -Path "src" -Recurse -Filter "*.java" -File)

if ($sources.Count -eq 0) {
    Write-Host "No Java source files found." -ForegroundColor Red
    exit 1
}

Write-Host "[1/2] Compiling Java source files..."

# Compile Java source files
javac --release 17 -encoding UTF-8 -d bin $sources.FullName

if ($LASTEXITCODE -ne 0) {
    Write-Host "Build failed." -ForegroundColor Red
    exit 1
}

Write-Host "[2/2] Copying image resources..."

# Copy game and emoticon resources
$destination = "bin\kr\ac\moyeotalk\client\art"

New-Item -ItemType Directory -Force -Path $destination | Out-Null

Copy-Item `
    -Path "src\kr\ac\moyeotalk\client\art\*" `
    -Destination $destination `
    -Recurse -Force

Write-Host ""
Write-Host "================================" -ForegroundColor Green
Write-Host "       BUILD SUCCESS"
Write-Host "================================" -ForegroundColor Green

Write-Host ""
Write-Host "Start server:"
Write-Host "java -cp bin kr.ac.moyeotalk.server.ChatServer"

Write-Host ""
Write-Host "Start client:"
Write-Host "java -cp bin kr.ac.moyeotalk.client.ui.LoginFrame"
