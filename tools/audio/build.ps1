# Rebuilds all music and sound effects of the app.
#   -Vsco    folder with the VSCO 2 Community Edition samples (CC0, github.com/sgossner/VSCO-2-CE)
#   -Kenney  folder with the Kenney impact, RPG and interface sound packs (CC0, ogg files)
#   -Work    folder for intermediate wav files
# Needs Python with numpy, and Blender (its audio library is the encoder).
param(
    [Parameter(Mandatory)] [string]$Vsco,
    [Parameter(Mandatory)] [string]$Kenney,
    [Parameter(Mandatory)] [string]$Work,
    [string]$Blender = "$env:USERPROFILE\Tools\blender-5.2.5\blender-5.2.5-windows-x64\blender.exe",
    [switch]$EncodeOnly
)
$here = $PSScriptRoot
$assets = Join-Path $here "..\..\app\src\main\assets"
function Convert-Sound { & $Blender --background --factory-startup --python "$here\convert.py" -- @args 2>&1 | Select-String "converted|rror" }

if (-not $EncodeOnly) {
    Convert-Sound wav $Kenney "$Work\kenney"
    python -I "$here\effects.py" $Vsco "$Work\kenney" "$Work\out"
    python -I "$here\compose.py" $Vsco "$Work\out\music"
}
foreach ($f in "sfx", "music") {
    New-Item -ItemType Directory -Force "$assets\$f" | Out-Null
    Get-ChildItem "$assets\$f" -Filter *.ogg | Remove-Item
}
Convert-Sound ogg "$Work\out\sfx" "$assets\sfx" 128000
Convert-Sound ogg "$Work\out\music" "$assets\music" 112000

# The exact loop lengths: every wav carries 4096 spare frames for the encoder.
$index = Get-ChildItem "$Work\out\music" -Filter *.wav | ForEach-Object { "$($_.BaseName) $(($_.Length - 44) / 4 - 4096)" }
[IO.File]::WriteAllText((Join-Path (Resolve-Path "$assets\music") "index.txt"), ($index -join "`n") + "`n")
