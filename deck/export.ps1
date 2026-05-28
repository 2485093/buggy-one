param(
    [string]$Pptx = "BuggyCode-Pitch.pptx",
    [string]$OutDir = "."
)

$pptxAbs = (Resolve-Path $Pptx).Path
$outAbs  = (Resolve-Path $OutDir).Path

# Clean stale renders
Get-ChildItem -Path $outAbs -Filter "slide-*.jpg" -ErrorAction SilentlyContinue | Remove-Item -Force

# PowerPoint COM
$ppt = New-Object -ComObject PowerPoint.Application
# Some Office builds don't allow .Visible = $false; tolerate
try { $ppt.Visible = [Microsoft.Office.Core.MsoTriState]::msoFalse } catch {}
$pres = $ppt.Presentations.Open($pptxAbs, $true, $true, $false)

$count = $pres.Slides.Count
$pad = if ($count -ge 10) { 2 } else { 1 }

for ($i = 1; $i -le $count; $i++) {
    $idx = "{0:D$pad}" -f $i
    $jpgPath = Join-Path $outAbs ("slide-$idx.jpg")
    # Export at ~1600x900 for QA detail
    $pres.Slides.Item($i).Export($jpgPath, "JPG", 1600, 900)
    "wrote: $jpgPath"
}

$pres.Close()
$ppt.Quit()
[System.Runtime.Interopservices.Marshal]::ReleaseComObject($pres) | Out-Null
[System.Runtime.Interopservices.Marshal]::ReleaseComObject($ppt)  | Out-Null
[GC]::Collect()
[GC]::WaitForPendingFinalizers()

Get-ChildItem -Path $outAbs -Filter "slide-*.jpg" | Select-Object FullName, @{N='KB';E={[math]::Round($_.Length/1KB,1)}}
