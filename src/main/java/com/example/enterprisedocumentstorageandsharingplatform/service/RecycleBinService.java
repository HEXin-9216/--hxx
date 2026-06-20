package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.*;
import com.example.enterprisedocumentstorageandsharingplatform.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RecycleBinService {

    private final RecycleBinRepository recycleBinRepository;
    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;

    @org.springframework.beans.factory.annotation.Value("${app.storage.path:./storage}")
    private String storagePath;

    @Transactional(readOnly = true)
    public List<RecycleBin> findAll() {
        return recycleBinRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<RecycleBin> findByType(RecycleBin.ResourceType type) {
        return recycleBinRepository.findByResourceType(type);
    }

    @Transactional(readOnly = true)
    public List<RecycleBin> search(String keyword) {
        return recycleBinRepository.searchByPath(keyword);
    }

    @Transactional
    public void addFileToRecycleBin(Integer fileId, Integer deletedBy) {
        File file = fileRepository.findById(fileId).orElse(null);
        if (file == null) return;

        String originalPath = buildFilePath(file);

        RecycleBin record = new RecycleBin();
        record.setResourceType(RecycleBin.ResourceType.file);
        record.setResourceId(fileId);
        record.setOriginalPath(originalPath);
        record.setDeletedBy(deletedBy);
        record.setRestoreScope(RecycleBin.RestoreScope.global);
        recycleBinRepository.save(record);
    }

    @Transactional
    public void addFolderToRecycleBin(Integer folderId, Integer deletedBy) {
        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) return;

        String originalPath = buildFolderPath(folder);

        RecycleBin record = new RecycleBin();
        record.setResourceType(RecycleBin.ResourceType.folder);
        record.setResourceId(folderId);
        record.setOriginalPath(originalPath);
        record.setDeletedBy(deletedBy);
        record.setRestoreScope(RecycleBin.RestoreScope.global);
        recycleBinRepository.save(record);
    }

    @Transactional
    public void restore(Integer recycleId) {
        RecycleBin record = recycleBinRepository.findById(recycleId)
                .orElseThrow(() -> new IllegalArgumentException("回收站记录不存在"));

        if (record.getResourceType() == RecycleBin.ResourceType.file) {
            restoreFile(record);
        } else {
            restoreFolder(record);
        }

        recycleBinRepository.deleteByIdDirect(recycleId);
    }

    private void restoreFile(RecycleBin record) {
        File file = fileRepository.findById(record.getResourceId()).orElse(null);
        if (file == null) return;

        Path storagePath_ = Paths.get(file.getStoragePath());
        if (!Files.exists(storagePath_)) {
            System.err.println("警告：文件物理存储不存在，ID=" + record.getResourceId() + "，仍恢复数据库记录");
        }

        file.setIsDeleted(false);
        file.setUpdatedAt(java.time.LocalDateTime.now());
        fileRepository.save(file);
    }

    private void restoreFolder(RecycleBin record) {
        Folder folder = folderRepository.findById(record.getResourceId()).orElse(null);
        if (folder == null) return;

        folder.setUpdatedAt(java.time.LocalDateTime.now());
        folderRepository.save(folder);
    }

    @Transactional
    public void permanentlyDelete(Integer recycleId) {
        RecycleBin record = recycleBinRepository.findById(recycleId)
                .orElseThrow(() -> new IllegalArgumentException("回收站记录不存在"));

        if (record.getResourceType() == RecycleBin.ResourceType.file) {
            permanentlyDeleteFile(record);
        } else {
            permanentlyDeleteFolder(record);
        }

        recycleBinRepository.deleteByIdDirect(recycleId);
    }

    private void permanentlyDeleteFile(RecycleBin record) {
        File file = fileRepository.findById(record.getResourceId()).orElse(null);
        if (file == null) return;

        try {
            Path path = Paths.get(file.getStoragePath());
            if (Files.exists(path)) {
                Files.delete(path);
            }
        } catch (IOException e) {
            System.err.println("物理文件删除失败: " + e.getMessage());
        }

        fileRepository.delete(file);
    }

    private void permanentlyDeleteFolder(RecycleBin record) {
        folderRepository.deleteByIdDirect(record.getResourceId());
    }

    @Transactional
    public int emptyAll() {
        List<RecycleBin> all = recycleBinRepository.findAll();
        int count = 0;
        for (RecycleBin record : all) {
            try {
                permanentlyDelete(record.getId());
                count++;
            } catch (Exception e) {
                System.err.println("清空回收站失败 (id=" + record.getId() + "): " + e.getMessage());
            }
        }
        return count;
    }

    public void batchRestore(List<Integer> recycleIds) {
        for (Integer id : recycleIds) {
            try {
                restore(id);
            } catch (Exception e) {
                System.err.println("批量恢复失败 (id=" + id + "): " + e.getMessage());
            }
        }
    }

    public void batchPermanentlyDelete(List<Integer> recycleIds) {
        for (Integer id : recycleIds) {
            try {
                permanentlyDelete(id);
            } catch (Exception e) {
                System.err.println("批量删除失败 (id=" + id + "): " + e.getMessage());
            }
        }
    }

    private String buildFilePath(File file) {
        StringBuilder path = new StringBuilder("/files");
        Folder folder = folderRepository.findById(file.getFolderId()).orElse(null);
        if (folder != null) {
            path.append("/").append(buildFolderChain(folder));
        }
        path.append("/").append(file.getName());
        return path.toString();
    }

    private String buildFolderPath(Folder folder) {
        return "/files/" + buildFolderChain(folder);
    }

    private String buildFolderChain(Folder folder) {
        StringBuilder chain = new StringBuilder(folder.getName());
        Integer parentId = folder.getParentFolderId();
        while (parentId != null) {
            Folder parent = folderRepository.findById(parentId).orElse(null);
            if (parent == null) break;
            chain.insert(0, parent.getName() + "/");
            parentId = parent.getParentFolderId();
        }
        return chain.toString();
    }

    @Transactional(readOnly = true)
    public long count() {
        return recycleBinRepository.count();
    }
}
