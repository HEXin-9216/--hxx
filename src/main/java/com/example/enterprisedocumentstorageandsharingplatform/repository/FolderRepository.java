package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FolderRepository extends JpaRepository<Folder, Integer> {

    List<Folder> findByParentFolderIdAndIsPersonalFalse(Integer parentFolderId);

    @Query("SELECT f FROM Folder f WHERE f.parentFolderId IS NULL AND f.isPersonal = false")
    List<Folder> findRootFolders();

    @Query("SELECT f FROM Folder f WHERE f.isPersonal = false ORDER BY f.parentFolderId NULLS FIRST, f.name")
    List<Folder> findAllNonPersonal();

    // 获取所有根文件夹（全局和个人）
    @Query("SELECT f FROM Folder f WHERE f.parentFolderId IS NULL ORDER BY f.isPersonal, f.name")
    List<Folder> findAllRootFolders();

    // 获取指定父文件夹下的所有子文件夹（全局和个人）
    @Query("SELECT f FROM Folder f WHERE f.parentFolderId = :parentId ORDER BY f.isPersonal, f.name")
    List<Folder> findAllByParentFolderId(@Param("parentId") Integer parentFolderId);

    // 获取所有文件夹（全局和个人）
    @Query("SELECT f FROM Folder f ORDER BY f.parentFolderId NULLS FIRST, f.isPersonal, f.name")
    List<Folder> findAllFolders();

    List<Folder> findByParentFolderIdAndIsPersonal(Integer parentFolderId, Boolean isPersonal);

    List<Folder> findByDepartmentId(Integer departmentId);

    List<Folder> findByOwnerUserIdAndIsPersonalTrue(Integer ownerUserId);

    List<Folder> findByOwnerUserIdAndIsPersonalTrueAndParentFolderIdIsNull(Integer ownerUserId);

    List<Folder> findByOwnerUserIdAndIsPersonalTrueAndParentFolderId(Integer ownerUserId, Integer parentFolderId);

    @Modifying
    @Query("update Folder f set f.name = :name, f.updatedAt = CURRENT_TIMESTAMP where f.id = :id")
    int updateName(@Param("id") Integer id, @Param("name") String name);

    @Modifying
    @Query("delete from Folder f where f.id = :id")
    int deleteByIdDirect(@Param("id") Integer id);

    // ===== 部门管理员专用查询（纯 JPQL，兼容 H2） =====
    // 获取本部门根文件夹（不含员工个人文件夹）
    @Query("SELECT f FROM Folder f WHERE f.departmentId = :deptId AND f.parentFolderId IS NULL AND f.isPersonal = false ORDER BY f.name")
    List<Folder> findRootFoldersByDepartmentIdAndNotPersonal(@Param("deptId") Integer departmentId);

    // 获取本部门某父文件夹的直接子文件夹（不含员工个人文件夹）
    @Query("SELECT f FROM Folder f WHERE f.departmentId = :deptId AND f.parentFolderId = :parentId AND f.isPersonal = false ORDER BY f.name")
    List<Folder> findSubFoldersByDepartmentIdAndNotPersonal(@Param("deptId") Integer departmentId, @Param("parentId") Integer parentFolderId);

    // 获取本部门所有文件夹（一次性全量查出，递归在 Java 层完成，不含员工个人文件夹）
    @Query("SELECT f FROM Folder f WHERE f.departmentId = :deptId AND f.isPersonal = false ORDER BY f.parentFolderId NULLS FIRST, f.name")
    List<Folder> findAllFoldersByDepartmentIdAndNotPersonal(@Param("deptId") Integer departmentId);
}
