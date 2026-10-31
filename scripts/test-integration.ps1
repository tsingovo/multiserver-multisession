$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$serverJar = Join-Path $projectRoot '.local\minecraft-server-1.21.11.jar'
$expectedSha1 = '64bb6d763bed0a9f1d632ec347938594144943ed'

New-Item -ItemType Directory -Force -Path (Split-Path $serverJar) | Out-Null
if (-not (Test-Path -LiteralPath $serverJar)) {
    Invoke-WebRequest -Uri "https://piston-data.mojang.com/v1/objects/$expectedSha1/server.jar" -OutFile $serverJar
}
if ((Get-FileHash -LiteralPath $serverJar -Algorithm SHA1).Hash -ne $expectedSha1) {
    throw "The cached Minecraft server JAR has an unexpected checksum: $serverJar"
}

Push-Location -LiteralPath $projectRoot
try {
    & .\gradlew.bat --console=plain build runClientGameTest
    if ($LASTEXITCODE -ne 0) { throw "Integration tests failed (exit $LASTEXITCODE). See build\run\clientGameTest\logs." }
} finally {
    Pop-Location
}
