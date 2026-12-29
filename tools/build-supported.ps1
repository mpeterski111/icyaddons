$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$releaseDir = Join-Path $projectRoot 'releases'
New-Item -ItemType Directory -Force -Path $releaseDir | Out-Null
$stageDir = Join-Path $projectRoot ('.gradle\slate-release-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stageDir | Out-Null
$checked = @()

$targets = @(
    @{
        Minecraft = '26.2'
        Fabric = '0.161.0+26.2'
        Cloth = '26.2.155'
        ModMenu = '20.0.0'
        Placeholder = '3.1.0-beta.1+26.2'
    },
    @{
        Minecraft = '26.3'
        Fabric = '0.168.0+26.3'
        Cloth = '26.3.159'
        ModMenu = '21.0.0'
        Placeholder = '3.2.0+26.3'
    }
)

foreach ($target in $targets) {
    & (Join-Path $projectRoot 'gradlew.bat') clean build `
        -p $projectRoot `
        "-Pminecraft_version=$($target.Minecraft)" `
        "-Pminecraft_dependency=$($target.Minecraft)" `
        "-Pfabric_version=$($target.Fabric)" `
        "-Pcloth_config_version=$($target.Cloth)" `
        "-Pmodmenu_version=$($target.ModMenu)" `
        "-Ptext_placeholder_version=$($target.Placeholder)" `
        --no-daemon --no-problems-report --max-workers=2

    if ($LASTEXITCODE -ne 0) {
        throw "Minecraft $($target.Minecraft) build failed with exit code $LASTEXITCODE"
    }

    $jars = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'build\libs') -File `
        -Filter "icyaddons-mc$($target.Minecraft)-*.jar" |
        Where-Object Name -NotLike '*-sources.jar')
    if ($jars.Count -ne 1) {
        throw "Expected one release JAR for Minecraft $($target.Minecraft)"
    }
    Copy-Item -LiteralPath $jars[0].FullName -Destination $stageDir -Force
    $checked += $jars[0].Name
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$releaseVersion = $null
foreach ($name in $checked) {
    $archive = [IO.Compression.ZipFile]::OpenRead((Join-Path $stageDir $name))
    try {
        $reader = [IO.StreamReader]::new($archive.GetEntry('fabric.mod.json').Open())
        try { $metadata = $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }
        if ($null -eq $releaseVersion) { $releaseVersion = $metadata.version }
        if ($releaseVersion -ne $metadata.version -or $name -ne "icyaddons-mc$($metadata.depends.minecraft)-$releaseVersion.jar") {
            throw "Release filename and metadata mismatch: $name"
        }
        foreach ($nested in $metadata.jars) {
            if ($null -eq $archive.GetEntry($nested.file)) { throw "Missing nested dependency $($nested.file)" }
        }
    } finally { $archive.Dispose() }
}

# Publish the pair only after both targets pass. The release directory contains just these checked JARs.
foreach ($name in $checked) { Copy-Item -LiteralPath (Join-Path $stageDir $name) -Destination $releaseDir -Force }
Get-ChildItem -LiteralPath $releaseDir -File -Filter '*.jar' |
    Where-Object { ($_.Name -like 'slate-mc*.jar' -or $_.Name -like 'icyaddons-mc*.jar') -and $_.Name -notin $checked } |
    ForEach-Object { Remove-Item -LiteralPath $_.FullName }

Write-Host "Built supported releases in $releaseDir"
