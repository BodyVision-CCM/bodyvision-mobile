<#
.SYNOPSIS
    Déroule un scénario de la séance de mesure de SCRUM-41 sur l'appareil branché.

.DESCRIPTION
    Automatise exactement les étapes du protocole de docs/plan-s5.md, section
    « Protocole sur appareil », et rien de plus : vérification de l'appareil, tampon de journal à
    16 Mo, arrêt forcé, journal vidé, relance de l'application, puis capture de l'étiquette de
    mesure pendant 10 min 30 s.

    Ce que le script ne fait pas, et ne doit pas faire :
    - il n'appuie sur aucun bouton de l'écran (aucun `adb shell input`) : c'est la personne devant
      la caméra qui mène le scénario ;
    - il ne décide rien du relevé. Il affiche la première et la dernière ligne, et signale les
      colonnes d'anomalie ; le dépouillement se fait sur le fichier, pas sur cet affichage ;
    - il n'écrit jamais dans le dépôt.

    Encodage : les fichiers de journal sont écrits par `adb` lui-même, par redirection de sa sortie
    standard. PowerShell ne les transcode donc à aucun moment, et ils sont en UTF-8 comme ce
    qu'`adb` produit. C'est voulu : `Out-File` sans `-Encoding` donne de l'UTF-16 sous Windows
    PowerShell, et un relevé en UTF-16 ne se relit pas avec les outils habituels.

.PARAMETER Scenario
    Le numéro du scénario du protocole, de 1 à 5.

.PARAMETER DurationSeconds
    Durée de capture. Le défaut, 630 s, est la valeur du protocole : 10 minutes de mesure plus les
    30 secondes de chauffe ML Kit qui en sont exclues. À ne réduire que pour un essai à blanc du
    script — un relevé fait sur une autre durée n'est pas un relevé du protocole.

.PARAMETER OutputDirectory
    Où écrire les journaux. Par défaut « Documents\bodyvision\scrum-41 », donc hors du dépôt.

.EXAMPLE
    .\scripts\mesure-debit.ps1 -Scenario 1
#>

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 5)]
    [int] $Scenario,

    [ValidateRange(60, 3600)]
    [int] $DurationSeconds = 630,

    # `$env:USERPROFILE\Documents` et non `GetFolderPath('MyDocuments')` : ce dernier suit la
    # redirection OneDrive du dossier Documents, donc il résolvait vers OneDrive au lieu du chemin
    # voulu. Vérifié sur cette machine le 27/11/2026.
    [string] $OutputDirectory = (Join-Path $env:USERPROFILE 'Documents\bodyvision\scrum-41')
)

$ErrorActionPreference = 'Stop'

$PackageName = 'fr.upjv.bodyvision'
$MeasurementTag = 'BvThroughput'
$RecordingTag = 'TelemetryRecording'

# Les 30 premières secondes sont de la chauffe ML Kit : le script ne les retire pas du fichier, il
# annonce seulement le moment où les lignes passent en `phase=mesure`.
$WarmupSeconds = 30

# --------------------------------------------------------------------------------------------------
# Les cinq scénarios du protocole. Le texte est celui qu'on lit pendant l'essai, donc il dit quoi
# faire et ce qui invaliderait le relevé — pas ce que le scénario cherche à prouver.
# --------------------------------------------------------------------------------------------------

$Scenarios = @{
    1 = [pscustomobject] @{
        Titre     = 'Personne cadrée en trois-quarts, caméra arrière'
        Consignes = @(
            'Place-toi en trois-quarts, à deux ou trois mètres, entièrement dans le cadre.',
            'Enchaîne des squats lents et continus pendant les dix minutes.',
            "N'enregistre pas : ce scénario est la référence en capture seule."
        )
        AvecEnregistrement = $false
    }
    2 = [pscustomobject] @{
        Titre     = 'Personne cadrée, avec enregistrement'
        Consignes = @(
            'Même cadrage et mêmes squats que le scénario 1.',
            'Appuie sur « Démarrer » dès que tu es en place.',
            "Une série s'arrête TOUTE SEULE à 900 images, soit environ 90 secondes : surveille",
            "l'indicateur « ● Enregistrement », et relance dès qu'il disparaît. Six ou sept séries",
            'sur les dix minutes.',
            'Les fenêtres à cheval sur un démarrage comptent rec=x et sont écartées des agrégats :',
            "c'est normal, ne cherche pas à les éviter."
        )
        AvecEnregistrement = $true
    }
    3 = [pscustomobject] @{
        Titre     = 'Pièce vide, lumière normale'
        Consignes = @(
            "Pose le téléphone sur un support, cadrant la pièce, et SORS du cadre.",
            "Personne ne doit entrer dans le cadre pendant les dix minutes, même une seconde.",
            'Garde la lumière de la pièce telle quelle, et note-la.',
            "Aucun seuil de débit sur ce scénario : ce qu'on veut, c'est l'expliquer."
        )
        AvecEnregistrement = $false
    }
    4 = [pscustomobject] @{
        Titre     = 'Pièce vide, faible lumière'
        Consignes = @(
            'Même installation que le scénario 3, téléphone sur son support, personne dans le cadre.',
            'Volets fermés et lumière éteinte.',
            "Ne pointe jamais une source de lumière — lampe, écran, fenêtre : l'exposition",
            "automatique s'ajusterait sur elle et l'essai ne vaudrait plus rien.",
            "Aucun seuil de débit non plus : c'est la plage ae et fdur_ms qui comptent."
        )
        AvecEnregistrement = $false
    }
    5 = [pscustomobject] @{
        Titre     = 'Personne cadrée, caméra frontale'
        Consignes = @(
            'BASCULE EN CAMÉRA FRONTALE DANS LES DIX PREMIÈRES SECONDES.',
            "L'objectif choisi ne survit pas à l'arrêt forcé — il vit dans l'état sauvegardé, qui",
            "meurt avec le processus — donc l'application redémarre toujours sur la caméra arrière.",
            "Bascule pendant la chauffe : la bascule relie la caméra sans recréer le détecteur, donc",
            "elle ne relance pas les 30 secondes, et toute la phase de mesure sera en frontale.",
            'Ensuite, même cadrage et mêmes squats que le scénario 1.'
        )
        AvecEnregistrement = $false
    }
}

# --------------------------------------------------------------------------------------------------
# Outils
# --------------------------------------------------------------------------------------------------

function Resolve-Adb {
    # `adb` d'abord s'il est dans le PATH, sinon l'emplacement du SDK, jamais un chemin propre à une
    # machine écrit en dur : c'est la règle déjà suivie par le README.
    $command = Get-Command -Name 'adb' -CommandType Application -ErrorAction SilentlyContinue
    if ($null -ne $command) {
        return $command.Source
    }

    $fromSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
    if (Test-Path -LiteralPath $fromSdk) {
        return $fromSdk
    }

    throw "adb est introuvable : ni dans le PATH, ni dans $fromSdk."
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory = $true)] [string[]] $Arguments,
        [string] $Because
    )

    $output = & $script:AdbPath @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "adb $($Arguments -join ' ') a échoué (code $LASTEXITCODE) — $Because`n$output"
    }
    return $output
}

function Assert-SinglePhysicalDevice {
    $lines = Invoke-Adb -Arguments @('devices') -Because "appareil impossible à énumérer"

    $broken = @($lines | Where-Object { $_ -match '^\S+\s+(unauthorized|offline)\s*$' })
    if ($broken.Count -gt 0) {
        throw "Appareil présent mais inutilisable : $($broken -join ' / '). Débloque l'écran et accepte le débogage USB."
    }

    $ready = @($lines | Where-Object { $_ -match '^\S+\s+device\s*$' })
    if ($ready.Count -eq 0) {
        throw "Aucun appareil branché. Un relevé sans appareil physique ne vaut rien."
    }
    if ($ready.Count -gt 1) {
        throw "Plusieurs appareils branchés ($($ready.Count)) : adb ne saurait pas lequel mesurer. N'en laisse qu'un."
    }

    $serial = ($ready[0] -split '\s+')[0]
    if ($serial -like 'emulator-*') {
        # Règle du projet : pas de vraie caméra, pas le bon GPU, pas de gestion thermique.
        throw "L'appareil $serial est un émulateur. Une mesure de performance sur émulateur ne prouve rien."
    }

    $model = (Invoke-Adb -Arguments @('shell', 'getprop', 'ro.product.model') -Because "modèle illisible") -join ''
    return [pscustomobject] @{ Serial = $serial; Model = $model.Trim() }
}

function Start-LogcatCapture {
    param(
        [Parameter(Mandatory = $true)] [string[]] $Tags,
        [Parameter(Mandatory = $true)] [string] $Path
    )

    # La sortie d'adb va directement dans le fichier : PowerShell ne la transcode pas, donc le
    # fichier est en UTF-8 et non en UTF-16.
    $arguments = @('logcat', '-s') + $Tags
    return Start-Process -FilePath $script:AdbPath -ArgumentList $arguments -RedirectStandardOutput $Path -NoNewWindow -PassThru
}

function Stop-LogcatCapture {
    param([System.Diagnostics.Process] $Capture)

    if ($null -eq $Capture) { return }
    if (-not $Capture.HasExited) {
        Stop-Process -Id $Capture.Id -Force -ErrorAction SilentlyContinue
    }
    # Le temps que le fichier soit refermé avant qu'on le relise.
    Wait-Process -Id $Capture.Id -Timeout 10 -ErrorAction SilentlyContinue
}

function Get-Field {
    param([string] $Line, [string] $Name)

    $match = [regex]::Match($Line, "(?:^|\s)$Name=(\S+)")
    if ($match.Success) {
        return $match.Groups[1].Value
    }
    return $null
}

# --------------------------------------------------------------------------------------------------
# Préparation
# --------------------------------------------------------------------------------------------------

$plan = $Scenarios[$Scenario]
$script:AdbPath = Resolve-Adb

# La comparaison se fait sur des chemins terminés par un séparateur, sinon un dossier voisin dont le
# nom commence comme celui du dépôt — « bodyvision-mobile-releves » — serait rejeté à tort.
$separator = [System.IO.Path]::DirectorySeparatorChar
$repositoryRoot = [System.IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot)).TrimEnd($separator) + $separator
$resolvedOutput = [System.IO.Path]::GetFullPath($OutputDirectory)
if (($resolvedOutput.TrimEnd($separator) + $separator).StartsWith($repositoryRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Le dossier de sortie est dans le dépôt ($resolvedOutput). Les relevés vivent ailleurs."
}
if (-not (Test-Path -LiteralPath $resolvedOutput)) {
    New-Item -ItemType Directory -Path $resolvedOutput -Force | Out-Null
}

Write-Host ''
Write-Host "SCRUM-41 — scénario $Scenario : $($plan.Titre)" -ForegroundColor Cyan
Write-Host ("=" * 78) -ForegroundColor Cyan

$device = Assert-SinglePhysicalDevice
Write-Host "Appareil   : $($device.Model) ($($device.Serial))" -ForegroundColor DarkGray
Write-Host "adb        : $script:AdbPath" -ForegroundColor DarkGray
Write-Host "Sortie     : $resolvedOutput" -ForegroundColor DarkGray

# 16 Mo : le tampon par défaut fait 256 Ko, le système émet deux lignes par image affichée, et la
# ligne cherchée est chassée avant d'être lue. C'est le piège de la séance du 17/11.
Invoke-Adb -Arguments @('logcat', '-G', '16M') -Because "tampon de journal non redimensionné" | Out-Null
Write-Host 'Tampon     : 16M' -ForegroundColor DarkGray

# L'ordre compte : arrêt forcé d'abord, pour repartir d'un agrégat vide et d'une chauffe neuve ;
# journal vidé ensuite, sinon les dernières lignes du scénario précédent se retrouvent dans
# celui-ci.
Invoke-Adb -Arguments @('shell', 'am', 'force-stop', $PackageName) -Because "application non arrêtée" | Out-Null
Invoke-Adb -Arguments @('logcat', '-c') -Because "journal non vidé" | Out-Null
Write-Host 'État       : application arrêtée, journal vidé' -ForegroundColor DarkGray

# `monkey` récite ses arguments sur la **sortie d'erreur**, qui échappe au `Out-Null` et salit
# l'affichage. La redirection est faite par le shell de l'appareil et non par PowerShell : sous
# Windows PowerShell, rediriger le flux d'erreur d'un exécutable natif enveloppe chaque ligne dans
# une erreur et, avec `$ErrorActionPreference = 'Stop'`, ferait lever un lancement qui a réussi.
# Le code de retour, lui, remonte intact : c'est lui qui dit si l'application a démarré.
$monkeyCommand = "monkey -p $PackageName -c android.intent.category.LAUNCHER 1 2>/dev/null"
Invoke-Adb -Arguments @('shell', $monkeyCommand) -Because "application non relancée" | Out-Null
Write-Host 'Lancement  : demandé' -ForegroundColor DarkGray

Write-Host ''
Write-Host 'CE QUE TU FAIS PENDANT CES DIX MINUTES' -ForegroundColor Yellow
Write-Host ('-' * 78) -ForegroundColor Yellow
foreach ($consigne in $plan.Consignes) {
    Write-Host "  $consigne" -ForegroundColor Yellow
}
Write-Host ''
Write-Host '  Rappels du protocole : téléphone froid au départ, rotation automatique active,' -ForegroundColor DarkYellow
Write-Host "  portrait, et l'écran ne doit pas s'éteindre." -ForegroundColor DarkYellow
Write-Host ''

# --------------------------------------------------------------------------------------------------
# Capture
# --------------------------------------------------------------------------------------------------

$startedAt = Get-Date
$stamp = $startedAt.ToString('yyyy-MM-dd-HHmm')
$throughputPath = Join-Path $resolvedOutput "scenario-$Scenario-$stamp-bvthroughput.log"
$recordingPath = Join-Path $resolvedOutput "scenario-$Scenario-$stamp-telemetryrecording.log"

$throughputCapture = $null
$recordingCapture = $null

try {
    $throughputCapture = Start-LogcatCapture -Tags @($MeasurementTag) -Path $throughputPath
    if ($plan.AvecEnregistrement) {
        # Dans un second fichier, pour garder le journal de mesure propre : c'est lui qui donne le
        # total des images reçues par chaque série.
        $recordingCapture = Start-LogcatCapture -Tags @($RecordingTag) -Path $recordingPath
    }

    $deadline = $startedAt.AddSeconds($DurationSeconds)
    $warmupEnd = $startedAt.AddSeconds($WarmupSeconds)
    $warmupAnnounced = $false

    Write-Host "Capture en cours jusqu'à $($deadline.ToString('HH:mm:ss')). Ctrl+C arrête tout." -ForegroundColor Green

    while ((Get-Date) -lt $deadline) {
        if ($throughputCapture.HasExited) {
            throw "La capture s'est arrêtée toute seule (adb a quitté avec le code $($throughputCapture.ExitCode)). Câble débranché ?"
        }

        if (-not $warmupAnnounced -and (Get-Date) -ge $warmupEnd) {
            $warmupAnnounced = $true
            Write-Host '  Chauffe ML Kit terminée : les lignes passent en phase=mesure.' -ForegroundColor Green
        }

        $remaining = [int]($deadline - (Get-Date)).TotalSeconds
        $done = $DurationSeconds - $remaining
        Write-Progress -Activity "Scénario $Scenario — $($plan.Titre)" `
            -Status "$([int]($done / 60)) min écoulées, $([int]($remaining / 60)) min restantes" `
            -SecondsRemaining $remaining `
            -PercentComplete ([Math]::Min(100, 100 * $done / $DurationSeconds))
        Start-Sleep -Seconds 5
    }

    Write-Progress -Activity "Scénario $Scenario" -Completed
} finally {
    Stop-LogcatCapture -Capture $throughputCapture
    Stop-LogcatCapture -Capture $recordingCapture
}

Write-Host ''
Write-Host 'Capture terminée.' -ForegroundColor Green
Write-Host "  $throughputPath"
if ($null -ne $recordingCapture) {
    Write-Host "  $recordingPath"
}

# --------------------------------------------------------------------------------------------------
# Premier coup d'œil. Le dépouillement se fait sur le fichier, pas ici.
# --------------------------------------------------------------------------------------------------

Write-Host ''
Write-Host 'PREMIER COUP D''ŒIL' -ForegroundColor Cyan
Write-Host ('-' * 78) -ForegroundColor Cyan

$lines = @(Get-Content -LiteralPath $throughputPath -Encoding UTF8 -ErrorAction SilentlyContinue)
$windows = @($lines | Where-Object { $_ -match 'phase=' })

if ($windows.Count -eq 0) {
    Write-Host "Aucune ligne de fenêtre dans le fichier." -ForegroundColor Red
    Write-Host "L'application a-t-elle bien démarré, avec la permission caméra accordée et l'aperçu à l'écran ?" -ForegroundColor Red
    Write-Host "La sonde n'écrit qu'à l'arrivée des images : sans aperçu, elle n'écrit rien." -ForegroundColor Red
    return
}

# Les deux lignes uniques qui nomment les threads : elles prouvent que le rappel de capture et
# l'analyse ne tournent pas sur le même thread.
foreach ($threadLine in @($lines | Where-Object { $_ -match 'sur le thread' })) {
    Write-Host $threadLine -ForegroundColor DarkGray
}

Write-Host "Fenêtres   : $($windows.Count)" -ForegroundColor DarkGray
Write-Host ''
Write-Host 'Première ligne :' -ForegroundColor Cyan
Write-Host "  $($windows[0])"
Write-Host 'Dernière ligne (elle porte les agrégats du run) :' -ForegroundColor Cyan
Write-Host "  $($windows[-1])"

$thermalAtStart = Get-Field -Line $windows[0] -Name 'thermal'
Write-Host ''
if ($thermalAtStart -eq 'NONE' -or $thermalAtStart -eq 'LIGHT') {
    Write-Host "Thermique de départ : $thermalAtStart" -ForegroundColor Green
} else {
    Write-Host "Thermique de départ : $thermalAtStart — le téléphone n'était pas froid, l'essai est à refaire après refroidissement." -ForegroundColor Red
}

$anomalies = @()
foreach ($line in $windows) {
    $gate = Get-Field -Line $line -Name 'drop_gate'
    $other = Get-Field -Line $line -Name 'drop_other'
    $failed = Get-Field -Line $line -Name 'fail'
    if ($gate -ne '0' -or $other -ne '0' -or $failed -ne '0') {
        $anomalies += $line
    }
}

if ($anomalies.Count -eq 0) {
    Write-Host 'Colonnes drop_gate, drop_other et fail : 0 partout.' -ForegroundColor Green
} else {
    Write-Host "$($anomalies.Count) fenêtre(s) avec une colonne d'anomalie non nulle :" -ForegroundColor Red
    foreach ($line in $anomalies) {
        Write-Host "  $line" -ForegroundColor Red
    }
    Write-Host ''
    Write-Host 'Le protocole demande alors de refaire ce scénario avec les étiquettes de diagnostic :' -ForegroundColor Red
    Write-Host "  adb logcat -s $MeasurementTag MlKitPoseSource CameraSessionBinder" -ForegroundColor Red
}

Write-Host ''
Write-Host 'Fichier(s) écrit(s). Le dépouillement se fait dessus, pas sur cet affichage.' -ForegroundColor Cyan
Write-Host ''
