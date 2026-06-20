package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileRepository;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FolderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FolderService {

    private final FileRepository fileRepository;
    private final FolderRepository folderRepository;
    private final FileVersionService fileVersionService;
    private final RecycleBinService recycleBinService;

    @Value("${app.storage.path:./storage}")
    private String storagePath;

    @Transactional(readOnly = true)
    public List<Folder> getChildren(Integer parentFolderId) {
        if (parentFolderId == null) {
            return folderRepository.findRootFolders();
        }
        return folderRepository.findByParentFolderIdAndIsPersonalFalse(parentFolderId);
    }

    @Transactional(readOnly = true)
    public Folder getFolder(Integer id) {
        return folderRepository.findById(id)
                .orElseThrow(() -> new FolderNotFoundException("文件夹不存在"));
    }

    @Transactional
    public Folder create(String name, Integer parentFolderId, Integer departmentId, Integer ownerUserId, Boolean isPersonal) {
        Folder folder = new Folder();
        folder.setName(name);
        folder.setParentFolderId(parentFolderId);
        folder.setDepartmentId(departmentId);
        folder.setOwnerUserId(ownerUserId);
        folder.setIsPersonal(isPersonal != null ? isPersonal : false);
        folder.setRequiresUploadApproval(isPersonal == null || !isPersonal);
        return folderRepository.save(folder);
    }

    @Transactional
    public Folder rename(Integer id, String name) {
        Folder folder = getFolder(id);
        folder.setName(name);
        folder.setUpdatedAt(LocalDateTime.now());
        return folderRepository.save(folder);
    }

    /**
     * 更新文件夹的"上传需审批"标记
     */
    @Transactional
    public Folder updateUploadApproval(Integer id, boolean requiresUploadApproval) {
        Folder folder = getFolder(id);
        folder.setRequiresUploadApproval(requiresUploadApproval);
        folder.setUpdatedAt(LocalDateTime.now());
        return folderRepository.save(folder);
    }

    /**
     * 更新文件夹的水印设置
     */
    @Transactional
    public Folder updateWatermark(Integer id, boolean enabled, String watermarkText) {
        Folder folder = getFolder(id);
        folder.setWatermarkEnabled(enabled);
        folder.setWatermarkText(enabled ? watermarkText : null);
        folder.setUpdatedAt(LocalDateTime.now());
        return folderRepository.save(folder);
    }

    @Transactional
    public void delete(Integer id, Integer deletedBy) {
        Folder folder = getFolder(id);

        List<Integer> childFolderIds = new ArrayList<>();
        collectChildFolderIds(id, childFolderIds);
        childFolderIds.add(id);

        for (Integer folderId : childFolderIds) {
            List<File> files = fileRepository.findByFolderIdAndIsDeletedFalse(folderId);
            for (File file : files) {
                if (recycleBinService != null) {
                    recycleBinService.addFileToRecycleBin(file.getId(), deletedBy);
                }
                file.setIsDeleted(true);
                file.setUpdatedAt(LocalDateTime.now());
                fileRepository.save(file);

                try {
                    Path path = Paths.get(file.getStoragePath());
                    if (Files.exists(path)) {
                        Files.delete(path);
                    }
                } catch (IOException ignored) {}
            }
        }

        if (recycleBinService != null) {
            recycleBinService.addFolderToRecycleBin(id, deletedBy);
        }

        for (Integer folderId : childFolderIds) {
            if (!folderId.equals(id)) {
                folderRepository.deleteByIdDirect(folderId);
            }
        }
        folderRepository.deleteByIdDirect(id);
    }

    @Transactional(readOnly = true)
    public boolean exists(Integer id) {
        return folderRepository.existsById(id);
    }

    @Transactional(readOnly = true)
    public List<Folder> getAllFolders() {
        return folderRepository.findAllNonPersonal();
    }

    @Transactional(readOnly = true)
    public List<Folder> getUserFolders(Integer userId) {
        return folderRepository.findByOwnerUserIdAndIsPersonalTrue(userId);
    }

    @Transactional(readOnly = true)
    public List<Folder> getUserFolderChildren(Integer userId, Integer parentFolderId) {
        if (parentFolderId == null) {
            return folderRepository.findByOwnerUserIdAndIsPersonalTrueAndParentFolderIdIsNull(userId);
        }
        return folderRepository.findByOwnerUserIdAndIsPersonalTrueAndParentFolderId(userId, parentFolderId);
    }

    @Transactional(readOnly = true)
    public List<Folder> getAllUserFolders(Integer userId) {
        return folderRepository.findByOwnerUserIdAndIsPersonalTrue(userId);
    }

    @Transactional(readOnly = true)
    public List<Folder> getSubFolders(Integer parentFolderId) {
        return folderRepository.findByParentFolderIdAndIsPersonalFalse(parentFolderId);
    }

    // 获取所有根文件夹
    @Transactional(readOnly = true)
    public List<Folder> getAllRootFolders() {
        return folderRepository.findAllRootFolders();
    }

    // 获取某部门的根文件夹（员工端）
    @Transactional(readOnly = true)
    public List<Folder> getDepartmentRootFolders(Integer departmentId) {
        if (departmentId == null) return List.of();
        return folderRepository.findRootFoldersByDepartmentIdAndNotPersonal(departmentId);
    }

    // 获取指定父文件夹下的所有子文件夹
    @Transactional(readOnly = true)
    public List<Folder> getAllSubFolders(Integer parentFolderId) {
        return folderRepository.findAllByParentFolderId(parentFolderId);
    }

    // 获取所有文件夹
    @Transactional(readOnly = true)
    public List<Folder> getAllFoldersIncludingPersonal() {
        return folderRepository.findAllFolders();
    }

    private void collectChildFolderIds(Integer parentId, List<Integer> ids) {
        List<Folder> children = folderRepository.findByParentFolderIdAndIsPersonal(parentId, false);
        for (Folder child : children) {
            ids.add(child.getId());
            collectChildFolderIds(child.getId(), ids);
        }
    }
}
