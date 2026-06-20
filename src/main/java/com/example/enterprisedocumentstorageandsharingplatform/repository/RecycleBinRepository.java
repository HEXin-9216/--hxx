package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.RecycleBin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecycleBinRepository extends JpaRepository<RecycleBin, Integer> {

    List<RecycleBin> findAll();

    @Query("SELECT r FROM RecycleBin r WHERE r.resourceType = :type ORDER BY r.deletedTime DESC")
    List<RecycleBin> findByResourceType(@Param("type") RecycleBin.ResourceType type);

    @Query("SELECT r FROM RecycleBin r WHERE r.deletedBy = :userId ORDER BY r.deletedTime DESC")
    List<RecycleBin> findByDeletedBy(@Param("userId") Integer userId);

    @Query("SELECT r FROM RecycleBin r WHERE LOWER(r.originalPath) LIKE LOWER(CONCAT('%', :keyword, '%')) ORDER BY r.deletedTime DESC")
    List<RecycleBin> searchByPath(@Param("keyword") String keyword);

    @Modifying
    @Query("DELETE FROM RecycleBin r WHERE r.id = :id")
    int deleteByIdDirect(@Param("id") Integer id);

    @Modifying
    @Query("DELETE FROM RecycleBin r WHERE r.resourceType = :type AND r.resourceId = :resourceId")
    int deleteByResource(@Param("type") RecycleBin.ResourceType type, @Param("resourceId") Integer resourceId);
}
