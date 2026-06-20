package com.example.enterprisedocumentstorageandsharingplatform.repository;

import com.example.enterprisedocumentstorageandsharingplatform.entity.FileVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FileVersionRepository extends JpaRepository<FileVersion, Integer> {

    List<FileVersion> findByFileIdOrderByVersionNumberDesc(Integer fileId);

    long countByFileId(Integer fileId);

    @Query("select max(v.versionNumber) from FileVersion v where v.fileId = :fileId")
    Integer findMaxVersionNumber(@Param("fileId") Integer fileId);
}
