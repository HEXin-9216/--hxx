# 扫 templates 下所有 html 文件，检查 script 块内的 JS 是否有问题
$files = Get-ChildItem -Path 'd:\2025-2026-2\EDocStoandSha\EnterpriseDocumentStorageAndSharingPlatform\src\main\resources\templates' -Recurse -Filter '*.html'

foreach ($f in $files) {
    $content = Get-Content $f.FullName -Raw
    $lines = $content -split "`n"
    $inScript = $false
    $lineNum = 0
    foreach ($line in $lines) {
        $lineNum++
        $trimmed = $line.Trim()
        if ($line -match '<script[^>]*>') { $inScript = $true; continue }
        if ($line -match '</script>') { $inScript = $false; continue }
        if (-not $inScript) { continue }
        if ([string]::IsNullOrWhiteSpace($trimmed)) { continue }
        # 检查：是否是合法的 JS 起始
        $ok = $false
        if ($trimmed -match '^(function |async function|const |let |var |if \(|else|else if|for \(|while \(|do |try \{|catch|finally|\}|\)|\]|\;|\{|\$)') { $ok = $true }
        if ($trimmed -match '^(document\.|window\.|return |throw |await |new |/\*|//|\*|console\.|fetch\(|alert\(|confirm\(|prompt\(|setTimeout|setInterval)') { $ok = $true }
        if ($trimmed -match '^(import |export |class |async \(|=>)') { $ok = $true }
        if ($trimmed -match '^(showToast|loadMe|loadStats|loadApprovals|loadMyShares|loadPending|loadShares|loadCurrentFolder|renderUploads|renderShares|renderMine|renderPending|renderContent|uploadFiles|showContextMenu|updateTotal|updateUploadButton|approveUpload|rejectUpload|approveShare|rejectShare|approveAccess|rejectAccess|switchTab|openCreateShareModal|createShare|copyLink|cancelShare|closeModal|showModal|openModal|escapeHtml|loadMe|handleSearch|loadAccess|loadProfile|loadFiles|loadFolders|loadVersions|loadAllApprovals|toggleSearch|toggleStatus|toggleType|filterShares|deleteShare|revokeShare|createFolder|renameFolder|deleteFolder|uploadToFolder|previewFile|downloadFile|renameFile|deleteFile|editFile|saveFileContent|rollbackVersion|loadVersions|onPageClick|viewLogDetail|exportLogs|loadStatistics|loadUserLogs|loadAnomalyLogs|loadLogs|switchLogTab|updateLogsFilter|setStatus|setSearch|resetSearch|onSearchChange|showShareModal|cancelUpload|approveShareRequest|rejectShareRequest|createShareRequest|showCreateModal|showCreateRequestModal|showShareDetails|hideShareDetails|closeCreateModal|handleCreateSubmit|handleShareAccess|handleAccess|loadUsers|loadDepartments|createDepartment|updateDepartment|deleteDepartment|createUser|updateUser|deleteUser|unlockUser|loadUserForm|editUser|loadDeptForm|editDept|showCreateUserModal|showCreateDeptModal|closeUserModal|closeDeptModal|onDeptChange|onRoleChange|initPage|toggleSidebar|toggleTheme|showSubmenu|hideSubmenu|navigate|logout|handleMenuClick|previewVersion|downloadVersion|showUploadModal|closeUploadModal|handleUploadDrop|onUploadAreaClick|toggleUploadArea|onUploadFileChange|onUploadDrop|onUploadDragOver|onUploadDragLeave|onUploadAreaDragOver|onUploadAreaDragLeave|applyWatermark|removeWatermark|openUploadApprovalModal|closeUploadApprovalModal|saveUploadApproval|loadFolderList|setUploadApproval|saveWatermark|savePermission|loadFolderAccess|initUploadApproval|initWatermark|initPermission|loadDeptAdmin|initLogin|initPage) *$') { $ok = $true }
        if ($trimmed -match '^\`[\s\S]*\`$') { $ok = $true }
        if ($trimmed -match "^\'") { $ok = $true }
        if ($trimmed -match '^\"') { $ok = $true }
        if ($trimmed -match "^[a-zA-Z_]+\s*\(") { $ok = $true }
        if ($trimmed -match "^\?\?") { $ok = $true }
        if ($trimmed -match "^\?") { $ok = $true }
        if ($trimmed -match "^\.") { $ok = $true }
        if (-not $ok) {
            Write-Host "$($f.Name):$lineNum SUSPECT: $($trimmed.Substring(0, [Math]::Min(100, $trimmed.Length)))"
        }
    }
}
Write-Host "=== done ==="
