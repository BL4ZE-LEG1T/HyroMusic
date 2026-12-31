# jpackage's installer removes the old version first and installs the new one afterwards. If that
# fails, no version is left. This turns the order around: the new version is installed over the old
# one, and only once Windows has completed that is the old one removed. A failed update then never
# touches the working version.
#
# Don't move the removal inside the installation instead (right after InstallInitialize): undoing it
# brings back the files of a per-user app but not Windows' records of it, and later updates then
# report success without replacing anything.
param([Parameter(Mandatory)][string]$Msi)
$ErrorActionPreference = 'Stop'
$installer = New-Object -ComObject WindowsInstaller.Installer
function Invoke-Com($target, $name, [object[]]$values) { $target.GetType().InvokeMember($name, 'InvokeMethod', $null, $target, $values) }
function Get-Com($target, $name, [object[]]$values) { $target.GetType().InvokeMember($name, 'GetProperty', $null, $target, $values) }
$db = Invoke-Com $installer 'OpenDatabase' @($Msi, 1)
function Invoke-Sql($sql) { $view = Invoke-Com $db 'OpenView' @($sql); [void](Invoke-Com $view 'Execute' @()); $row = $null; if ($sql -like 'SELECT*') { $row = Invoke-Com $view 'Fetch' @() }; [void](Invoke-Com $view 'Close' @()); $row }
function Get-Step($action, $column) { Get-Com (Invoke-Sql "SELECT ``$column`` FROM ``InstallExecuteSequence`` WHERE ``Action``='$action'") 'StringData' @([int]1) }

$end = [int](Get-Step 'InstallFinalize' 'Sequence')
[void](Invoke-Sql "UPDATE ``InstallExecuteSequence`` SET ``Sequence``=$($end + 1) WHERE ``Action``='RemoveExistingProducts'")
# On uninstall this step deletes the whole app folder. During an upgrade the new version is already there.
[void](Invoke-Sql "UPDATE ``InstallExecuteSequence`` SET ``Condition``='NOT UPGRADINGPRODUCTCODE' WHERE ``Action``='WixRemoveFoldersEx'")
# 1.0.0 and the first 1.1.0 were built without that condition: removing them after the update would take
# the new version with them. They read the folder from this value, so it is cleared first.
if (-not (Invoke-Sql "SELECT ``Name`` FROM ``_Tables`` WHERE ``Name``='RemoveRegistry'")) {
    [void](Invoke-Sql 'CREATE TABLE `RemoveRegistry` (`RemoveRegistry` CHAR(72) NOT NULL, `Root` SHORT NOT NULL, `Key` CHAR(255) NOT NULL LOCALIZABLE, `Name` CHAR(255) LOCALIZABLE, `Component_` CHAR(72) NOT NULL PRIMARY KEY `RemoveRegistry`)')
    $folderProperty = Get-Com (Invoke-Sql 'SELECT `Property` FROM `WixRemoveFolderEx`') 'StringData' @([int]1)
    $component = Get-Com (Invoke-Sql 'SELECT `Component_` FROM `WixRemoveFolderEx`') 'StringData' @([int]1)
    $key = Get-Com (Invoke-Sql 'SELECT `Key` FROM `RegLocator`') 'StringData' @([int]1)
    foreach ($old in '1.0.0', '1.1.0') {
        $oldKey = $key.Substring(0, $key.LastIndexOf('\') + 1) + $old
        [void](Invoke-Sql "INSERT INTO ``RemoveRegistry`` (``RemoveRegistry``,``Root``,``Key``,``Name``,``Component_``) VALUES ('forget$old',1,'$oldKey','$folderProperty','$component')")
    }
}
$properties = @{
    # Replaces every file, also those that look the same as the old version's.
    REINSTALLMODE = 'amus'
    # 1: no System Restore point (half a minute, and a failed update leaves the old version anyway).
    # 2: only counts the space for the files.
    MSIFASTINSTALL = '3'
}
foreach ($name in $properties.Keys) {
    if (-not (Invoke-Sql "SELECT ``Value`` FROM ``Property`` WHERE ``Property``='$name'")) {
        [void](Invoke-Sql "INSERT INTO ``Property`` (``Property``,``Value``) VALUES ('$name','$($properties[$name])')")
    }
}
# A rebuilt installer of the same version has to replace the earlier one. jpackage gives both the same
# product code, and Windows then refuses with "Another version of this product is already installed".
# So every build gets a code of its own, and "older versions" includes the same one (512).
[void](Invoke-Sql "UPDATE ``Property`` SET ``Value``='$([guid]::NewGuid().ToString('B').ToUpper())' WHERE ``Property``='ProductCode'")
$older = "FROM ``Upgrade`` WHERE ``ActionProperty``='JP_UPGRADABLE_FOUND'"
$attributes = [int](Get-Com (Invoke-Sql "SELECT ``Attributes`` $older") 'StringData' @([int]1))
if (-not ($attributes -band 512)) {
    # Windows doesn't allow changing this column, so the row is written again.
    $code = Get-Com (Invoke-Sql "SELECT ``UpgradeCode`` $older") 'StringData' @([int]1)
    $upTo = Get-Com (Invoke-Sql "SELECT ``VersionMax`` $older") 'StringData' @([int]1)
    [void](Invoke-Sql "DELETE $older")
    [void](Invoke-Sql "INSERT INTO ``Upgrade`` (``UpgradeCode``,``VersionMax``,``Attributes``,``ActionProperty``) VALUES ('$code','$upTo',$($attributes -bor 512),'JP_UPGRADABLE_FOUND')")
}
[void](Invoke-Com $db 'Commit' @())
if ([int](Get-Step 'RemoveExistingProducts' 'Sequence') -ne $end + 1 -or (Get-Step 'WixRemoveFoldersEx' 'Condition') -ne 'NOT UPGRADINGPRODUCTCODE' -or
    -not ([int](Get-Com (Invoke-Sql "SELECT ``Attributes`` $older") 'StringData' @([int]1)) -band 512)) {
    throw "The installer's upgrade steps could not be changed."
}
Write-Output "The old version is now removed last (step $($end + 1))."
