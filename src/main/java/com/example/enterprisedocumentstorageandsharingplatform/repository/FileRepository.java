package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.File;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FileRepository extends JpaRepository<File, Integer> {

    List<File> findByFolderIdAndIsDeletedFalse(Integer folderId);

    List<File> findByUploadUserIdAndIsDeletedFalse(Integer uploadUserId);

    List<File> findByCurrentVersionId(Integer versionId);

    // 获取所有未删除的文件（全局文件）
    @Query("SELECT f FROM File f WHERE f.isDeleted = false")
    List<File> findAllActive();

    // 获取所有未删除且不在任何文件夹中的文件
    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND (f.folderId IS NULL OR f.folderId = 0)")
    List<File> findRootFiles();

    @Modifying
    @Query("update File f set f.isDeleted = true, f.updatedAt = CURRENT_TIMESTAMP where f.id = :id")
    int softDelete(@Param("id") Integer id);

    @Modifying
    @Query("update File f set f.currentVersionId = :versionId, f.updatedAt = CURRENT_TIMESTAMP where f.id = :id")
    int updateCurrentVersion(@Param("id") Integer id, @Param("versionId") Integer versionId);

    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY f.updatedAt DESC")
    List<File> searchByName(@Param("keyword") String keyword);

    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%')) AND f.folderId = :folderId ORDER BY f.updatedAt DESC")
    List<File> searchByNameAndFolder(@Param("keyword") String keyword, @Param("folderId") Integer folderId);

    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%')) AND f.uploadUserId = :userId ORDER BY f.updatedAt DESC")
    List<File> searchByNameAndUser(@Param("keyword") String keyword, @Param("userId") Integer userId);

    // ===== 部门管理员专用查询 =====
    // 获取本部门所有未删除的文件（通过文件所在文件夹的departmentId匹配）
    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND f.folderId IN :folderIds ORDER BY f.updatedAt DESC")
    List<File> findByDepartmentFolderIds(@Param("folderIds") List<Integer> folderIds);

    // 在本部门文件夹范围内搜索文件
    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND LOWER(f.name) LIKE LOWER(CONCAT('%', :keyword, '%')) AND f.folderId IN :folderIds ORDER BY f.updatedAt DESC")
    List<File> searchByNameInDepartment(@Param("keyword") String keyword, @Param("folderIds") List<Integer> folderIds);

    // 按上传用户ID查本部门文件
    @Query("SELECT f FROM File f WHERE f.isDeleted = false AND f.uploadUserId = :userId AND f.folderId IN :folderIds ORDER BY f.updatedAt DESC")
    List<File> findByUploadUserIdAndDepartmentFolders(@Param("userId") Integer userId, @Param("folderIds") List<Integer> folderIds);

}
