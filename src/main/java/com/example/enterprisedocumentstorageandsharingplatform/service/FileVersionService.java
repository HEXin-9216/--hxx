package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.entity.FileVersion;
import com.example.enterprisedocumentstorageandsharingplatform.repository.FileVersionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FileVersionService {

    private final FileVersionRepository fileVersionRepository;

    @Transactional
    public FileVersion save(FileVersion version) {
        return fileVersionRepository.save(version);
    }

    @Transactional(readOnly = true)
    public List<FileVersion> findByFileId(Integer fileId) {
        return fileVersionRepository.findByFileIdOrderByVersionNumberDesc(fileId);
    }

    @Transactional(readOnly = true)
    public long countByFileId(Integer fileId) {
        return fileVersionRepository.countByFileId(fileId);
    }

    @Transactional(readOnly = true)
    public FileVersion getVersion(Integer id) {
        return fileVersionRepository.findById(id)
                .orElseThrow(() -> new FileVersionNotFoundException("版本不存在"));
    }
}
