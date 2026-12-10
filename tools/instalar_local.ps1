# Compila guitab y lo deja instalado en %LOCALAPPDATA%\Programs\guitab (el que abre el atajo).
#   powershell -ExecutionPolicy Bypass -File tools\instalar_local.ps1 [-SinCompilar] [-Abrir]
param([switch]$SinCompilar, [switch]$Abrir)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$destino = Join-Path $env:LOCALAPPDATA 'Programs\guitab'
Set-Location $raiz

if (-not (Test-Path 'nn\chordnet.onnx')) { py tools\bajar_nn.py; if ($LASTEXITCODE) { throw 'No se ha podido bajar el modelo' } }

# guitab abierto bloquea los archivos
Get-Process guitab -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Milliseconds 800

if (-not $SinCompilar) {
    py -3.14 -m PyInstaller --noconfirm --windowed --onedir --name guitab --icon guitab.ico --add-data "index.html;." --add-data "nn;nn" app.py | Out-Null
    if ($LASTEXITCODE) { throw 'PyInstaller ha fallado' }
    Remove-Item -Recurse -Force build, guitab.spec -ErrorAction SilentlyContinue
}

robocopy (Join-Path $raiz 'dist\guitab') $destino /MIR /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "No se ha podido copiar (robocopy $LASTEXITCODE)" }
$v = (git -C $raiz log -1 --format='%h %cd' --date=format:'%d/%m %H:%M' 2>$null)
Set-Content -Path (Join-Path $destino 'version.txt') -Value "commit $v, instalado $(Get-Date -Format 'dd/MM HH:mm')" -Encoding utf8
"guitab instalado en $destino ($v)"
if ($Abrir) { Start-Process (Join-Path $destino 'guitab.exe') -WorkingDirectory $destino }
