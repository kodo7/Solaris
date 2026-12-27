# Publishes the client to players: the "Publish release" button in IntelliJ, or .\updater\publish.ps1
#
# Builds the committed code, adds a version to the "release" branch and pushes it together with main.
# It shows what is new and asks before anything is pushed; -Yes skips the question.
# Your build.xml is used as it is; your build, classes and lib folders are not touched.
#
# -Local <folder> writes the release into that folder instead and pushes nothing. Serve it with
#   jwebserver -d <full path of the folder> -p 8000
# then unzip its Solaris.zip into an empty folder and run there:
#   .\Launcher.bat --source http://127.0.0.1:8000/ --no-launch
param([string]$Local, [switch]$Yes)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false

# How the launcher starts the game.
$launch = '-Xms1G -Xmx1G -jar haven.jar 187.4.209.18'

# Everything players get, besides launcher.jar: what it is here = what it is in their client folder.
# build/ is what build.xml makes. Nothing that is not listed is ever published.
$files = [ordered]@{
    'build/haven.jar'      = 'haven.jar'
    'build/game-res.jar'   = 'game-res.jar'
    'build/haven-res.jar'  = 'haven-res.jar'
    'build/jogl.jar'       = 'jogl.jar'
    'build/gluegen-rt.jar' = 'gluegen-rt.jar'
    'build/jnlp.jar'       = 'jnlp.jar'
    'build/jogg.jar'       = 'jogg.jar'
    'build/jorbis.jar'     = 'jorbis.jar'
    'build/js-14.jar'      = 'js-14.jar'
    'build/gluegen-rt.dll' = 'gluegen-rt.dll'
    'build/jogl.dll'       = 'jogl.dll'
    'build/jogl_awt.dll'   = 'jogl_awt.dll'
    'build/jogl_cg.dll'    = 'jogl_cg.dll'
    'build/res/'           = 'res/'
    # The launcher only adds missing files here; it never replaces a player's.
    'etc/needed/alerts/'   = 'alerts/'
}

function Assert-Ok([string]$What) {
    if ($LASTEXITCODE -ne 0) { throw "$What failed (exit code $LASTEXITCODE)." }
}

function Find-JavaTool([string]$Name) {
    if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\$Name.exe")) { return "$env:JAVA_HOME\bin\$Name.exe" }
    return (Get-Command $Name).Source
}

$javac = Find-JavaTool javac
$jar = Find-JavaTool jar
$java = Find-JavaTool java
$ant = (Get-Command ant -ErrorAction SilentlyContinue).Source
if (-not $ant) { $ant = if ($env:ANT_HOME) { "$env:ANT_HOME\bin\ant.bat" } else { 'C:\ant\bin\ant.bat' } }

if ($Local) { $Local = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Local) }
$work = Join-Path ([IO.Path]::GetTempPath()) ('solaris-publish-' + [guid]::NewGuid().ToString('N'))
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $branch = git rev-parse --abbrev-ref HEAD
    Assert-Ok 'git rev-parse'
    if ($branch -ne 'main') { throw "Publish from the main branch (you are on $branch)." }

    $changes = @(git status --porcelain --untracked-files=no)
    $changes += @(git status --porcelain --untracked-files=all -- src bundled res etc lib dll updater | Where-Object { $_.StartsWith('??') })
    $changes = @($changes | Where-Object { $_ -notmatch '^.. (build\.xml|Solaris\.iml)$' })
    if ($changes) { throw "Commit these first (or remove them):`n$($changes -join "`n")" }

    if (-not $Local) {
        git fetch --quiet origin main
        Assert-Ok 'git fetch'
        git merge-base --is-ancestor FETCH_HEAD HEAD
        if ($LASTEXITCODE -ne 0) { throw 'GitHub has commits on main that you do not have. Pull them first.' }
    }

    # What gets built is what main gets, even if you commit more while the question below waits.
    $built = git rev-parse HEAD
    Assert-Ok 'git rev-parse'

    # Build a fresh copy of the committed files, so that nothing else can slip in.
    $source = "$work\source"
    New-Item -ItemType Directory $source | Out-Null
    git checkout-index --all "--prefix=$($source.Replace('\', '/'))/"
    Assert-Ok 'git checkout-index'
    Copy-Item build.xml "$source\build.xml"

    $payload = "$work\payload"
    New-Item -ItemType Directory $payload | Out-Null
    Push-Location $source
    try {
        Write-Host 'Building the client...'
        & $ant -q -logfile "$work\ant.log"
        if ($LASTEXITCODE -ne 0) { Get-Content "$work\ant.log" }
        Assert-Ok 'The ant build'

        $unlisted = @(Get-ChildItem build | Where-Object { -not $files.Contains("build/$($_.Name)") -and -not $files.Contains("build/$($_.Name)/") })
        if ($unlisted) { throw "The build also makes $($unlisted.Name -join ', '): add it to the list in publish.ps1." }
        foreach ($from in $files.Keys) {
            $to = Join-Path $payload $files[$from]
            if ($from.EndsWith('/')) {
                if (-not (Test-Path "$from*")) { throw "Nothing to publish in $from" }
                New-Item -ItemType Directory $to -Force | Out-Null
                Copy-Item "$from*" $to -Recurse
            } else {
                Copy-Item $from $to
            }
        }

        Write-Host 'Building the launcher...'
        $tools = "$work\tools"
        $sources = @(Get-ChildItem updater\src\trevhaven\launcher\*.java | ForEach-Object FullName)
        & $javac --release 8 '-Xlint:-options' -encoding UTF-8 -d $tools $sources
        Assert-Ok 'javac'
        Copy-Item $tools "$work\launcher" -Recurse
        Remove-Item "$work\launcher\trevhaven\launcher\Publish*.class"
        Copy-Item etc\icon.png "$work\launcher\trevhaven\launcher\icon.png"
        & $jar --create --file "$payload\launcher.jar" --main-class trevhaven.launcher.Launcher -C "$work\launcher" .
        Assert-Ok 'jar'
    } finally { Pop-Location }

    # The release folder starts as what the release branch holds now.
    $release = if ($Local) { $Local } else { "$work\release" }
    New-Item -ItemType Directory $release -Force | Out-Null
    $parent = $null
    if (-not $Local) {
        $published = git ls-remote origin refs/heads/release
        Assert-Ok 'git ls-remote'
        $env:GIT_INDEX_FILE = "$work\index"
        if ($published) {
            git fetch --quiet origin release
            Assert-Ok 'git fetch'
            $parent = git rev-parse FETCH_HEAD
            git read-tree $parent
            Assert-Ok 'git read-tree'
            git -c core.autocrlf=false checkout-index --all "--prefix=$($release.Replace('\', '/'))/"
            Assert-Ok 'git checkout-index'
        }
    }

    $launchWords = $launch -split ' '
    & $java -cp "$work\tools" trevhaven.launcher.Publish $payload $release @launchWords
    if ($LASTEXITCODE -eq 3) { return }
    Assert-Ok 'Publish'
    if ($Local) {
        Write-Host "Written to $Local. Nothing was committed or pushed."
        return
    }

    # A release reaches every player, so show what is in it first.
    if (-not $Yes) {
        Write-Host ''
        $last = if ($parent) { [regex]::Match(((git log -1 --format=%b $parent) -join "`n"), 'Built from main ([0-9a-f]+)').Groups[1].Value }
        if ($last) {
            Write-Host 'New since the last release:'
            $new = @(git log --oneline --no-decorate "$last..$built")
            if (-not $new) { $new = @('(no new commits)') }
            $new | ForEach-Object { Write-Host "  $_" }
        } else {
            Write-Host 'This is the first release.'
        }
        Write-Host 'Publish to players? [y/N] ' -NoNewline
        if ("$(Read-Host)".Trim() -notmatch '^(y|yes)$') {
            Write-Host 'Not published.'
            return
        }
    }

    # Commit the folder to the release branch without checking that branch out.
    $gitDir = git rev-parse --absolute-git-dir
    git -C $release "--git-dir=$gitDir" "--work-tree=$release" -c core.autocrlf=false add --all --force .
    Assert-Ok 'git add'
    $tree = git write-tree
    Assert-Ok 'git write-tree'
    $version = (Get-Content "$release\latest.txt" -Raw).Trim()
    $commitArgs = @($tree, '-m', "Release $version", '-m', "Built from main $(git rev-parse --short $built)")
    if ($parent) { $commitArgs += '-p', $parent }
    $commit = git commit-tree @commitArgs
    Assert-Ok 'git commit-tree'
    git push --atomic origin "${built}:refs/heads/main" "${commit}:refs/heads/release"
    Assert-Ok 'git push'
    Write-Host "Published $version. Players get it within about 5 minutes."
    Write-Host 'New players download https://github.com/kodo7/Solaris/raw/release/Solaris.zip'
} finally {
    Remove-Item Env:GIT_INDEX_FILE -ErrorAction SilentlyContinue
    Pop-Location
    if (Test-Path $work) { Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue }
}
