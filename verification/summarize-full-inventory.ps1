param([Parameter(Mandatory=$true)][string]$RunDirectory)
$ErrorActionPreference = 'Stop'
$rows = Import-Csv (Join-Path $RunDirectory 'full-inventory-results.tsv') -Delimiter "`t"
$rows | Group-Object scenario | ForEach-Object {
    [pscustomobject]@{Scenario=$_.Name; Passed=@($_.Group | Where-Object result -eq PASS).Count; Failed=@($_.Group | Where-Object result -eq FAIL).Count}
} | Format-Table -AutoSize

function Add-Count($counts, $item, $amount) {
    if (!$counts.ContainsKey($item)) { $counts[$item] = 0 }
    $counts[$item] += [int]$amount
}
function Count-Items([string]$section, [bool]$includeGround) {
    $counts = @{}
    foreach ($match in [regex]::Matches($section, '(?m)^(?:\d+=|cursor=)(\d+) (minecraft:[a-z0-9_]+)')) {
        if ($match.Groups[2].Value -ne 'minecraft:air') { Add-Count $counts $match.Groups[2].Value $match.Groups[1].Value }
    }
    if ($includeGround) {
        $ground = [regex]::Match($section, '(?m)^ground=([^\r\n]+)').Groups[1].Value
        foreach ($match in [regex]::Matches($ground, '(minecraft:[a-z0-9_]+) / [^=,}]+=(\d+)')) {
            Add-Count $counts $match.Groups[1].Value $match.Groups[2].Value
        }
    }
    return $counts
}
foreach ($row in ($rows | Where-Object result -eq FAIL)) {
    $path = Join-Path $RunDirectory "$($row.round)-$($row.scenario)-failure.txt"
    $dump = Get-Content $path -Raw
    $parts = [regex]::Split($dump, '(?m)^(?:CLIENT|SERVER|EXPECTED)\r?$')
    if ($parts.Count -ne 4 -or [string]::IsNullOrWhiteSpace($parts[3])) {
        Write-Output "$($row.round)-$($row.scenario): no expected inventory captured (setup/action failure)"
        continue
    }
    $expected = Count-Items $parts[3] $false
    $server = Count-Items $parts[2] $true
    $clientInventory = [regex]::Matches($parts[1], '(?m)^(?:\d+=|cursor=)[^\r\n]+').Value
    $serverInventory = [regex]::Matches($parts[2], '(?m)^(?:\d+=|cursor=)[^\r\n]+').Value
    $mismatches = @(@($expected.Keys) + @($server.Keys) | Select-Object -Unique | Where-Object { $expected[$_] -ne $server[$_] })
    [pscustomobject]@{
        Case="$($row.round)-$($row.scenario)"
        ClientServerAgree=!(Compare-Object $clientInventory $serverInventory)
        ItemTypeTotalsConserved=($mismatches.Count -eq 0)
        Cursor=[regex]::Match($parts[2], '(?m)^cursor=([^\r\n]+)').Groups[1].Value
        QuantityMismatches=($mismatches -join ', ')
    } | Format-List
}
